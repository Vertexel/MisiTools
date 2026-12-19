package com.example.ui.inputs;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.R;
import com.example.data.InputCapabilitiesCollector;
import com.example.data.SpecItem;
import com.example.ui.views.MultiTouchCanvasView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class InputsFragment extends Fragment implements SensorEventListener {

    private TextView tvTouchTier, tvActivePointers, tvPeakPointers, tvMaxPressure, tvMaxSize;
    private TextView tvSensorsHeader;
    private MultiTouchCanvasView touchCanvas;
    private LinearLayout touchThresholdsContainer, inputDevicesContainer, audioCapsContainer, sensorsContainer;
    private MaterialSwitch switchLiveSensors;

    private SensorManager sensorManager;
    private List<InputCapabilitiesCollector.SensorCapInfo> sensorCaps;
    private final Map<Integer, TextView> liveSensorViews = new HashMap<>();
    private final Map<Integer, Long> lastSensorUiUpdate = new HashMap<>();
    private boolean liveEnabled = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_inputs, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvTouchTier = view.findViewById(R.id.tv_touch_tier);
        tvActivePointers = view.findViewById(R.id.tv_active_pointers);
        tvPeakPointers = view.findViewById(R.id.tv_peak_pointers);
        tvMaxPressure = view.findViewById(R.id.tv_max_pressure);
        tvMaxSize = view.findViewById(R.id.tv_max_size);
        tvSensorsHeader = view.findViewById(R.id.tv_sensors_header);
        touchCanvas = view.findViewById(R.id.touch_canvas);
        touchThresholdsContainer = view.findViewById(R.id.touch_thresholds_container);
        inputDevicesContainer = view.findViewById(R.id.input_devices_container);
        audioCapsContainer = view.findViewById(R.id.audio_caps_container);
        sensorsContainer = view.findViewById(R.id.sensors_container);
        switchLiveSensors = view.findViewById(R.id.switch_live_sensors);
        ImageButton btnReset = view.findViewById(R.id.btn_reset_peak);

        touchCanvas.setTouchMetricsListener((active, peak, maxP, maxS) -> {
            tvActivePointers.setText(String.valueOf(active));
            tvPeakPointers.setText(String.valueOf(peak));
            tvMaxPressure.setText(String.format(Locale.US, "%.2f", maxP));
            tvMaxSize.setText(String.format(Locale.US, "%.2f", maxS));
        });
        btnReset.setOnClickListener(v -> touchCanvas.resetPeak());

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        bindAllCapabilities();

        switchLiveSensors.setOnCheckedChangeListener((btn, isChecked) -> {
            liveEnabled = isChecked;
            if (isChecked) {
                registerLiveSensors();
            } else {
                unregisterLiveSensors();
            }
        });
    }

    private void bindAllCapabilities() {
        Context ctx = requireContext();
        LayoutInflater inflater = LayoutInflater.from(ctx);

        // Touch capabilities
        InputCapabilitiesCollector.TouchCapabilities tc = InputCapabilitiesCollector.collectTouchCapabilities(ctx);
        tvTouchTier.setText(tc.multiTouchTier);
        touchThresholdsContainer.removeAllViews();
        addSpecRow(inflater, touchThresholdsContainer, "Touch Slop", tc.touchSlopPx + " px");
        addSpecRow(inflater, touchThresholdsContainer, "Max Fling Velocity", tc.maxFlingVelocity + " px/s");
        addSpecRow(inflater, touchThresholdsContainer, "Long Press Timeout", tc.longPressTimeoutMs + " ms");
        addSpecRow(inflater, touchThresholdsContainer, "Double-Tap Window", tc.doubleTapTimeoutMs + " ms");
        addSpecRow(inflater, touchThresholdsContainer, "Amplitude Haptics", tc.hasAmplitudeHaptics ? "Supported" : "Binary / None");

        // InputDevices with MotionRanges
        inputDevicesContainer.removeAllViews();
        List<InputCapabilitiesCollector.DeviceInputInfo> devices = InputCapabilitiesCollector.collectInputDevices(ctx);
        for (InputCapabilitiesCollector.DeviceInputInfo d : devices) {
            View card = inflater.inflate(R.layout.item_input_device, inputDevicesContainer, false);
            ((TextView) card.findViewById(R.id.tv_input_name)).setText(d.name);
            ((TextView) card.findViewById(R.id.tv_input_sources)).setText(d.sourcesText);
            ((TextView) card.findViewById(R.id.tv_input_badge)).setText(
                    (d.isVirtual ? "VIRTUAL" : "PHYSICAL") + " • ID " + d.id);
            LinearLayout ranges = card.findViewById(R.id.input_ranges_container);
            addSpecRow(inflater, ranges, "Keyboard Type", d.keyboardType);
            if (d.hasVibrator) {
                addSpecRow(inflater, ranges, "Force Feedback", "Yes");
            }
            for (SpecItem range : d.motionRanges) {
                addSpecRow(inflater, ranges, range.label, range.value);
            }
            inputDevicesContainer.addView(card);
        }

        // Audio input capabilities
        audioCapsContainer.removeAllViews();
        for (SpecItem item : InputCapabilitiesCollector.collectAudioInputCapabilities(ctx)) {
            addSpecRow(inflater, audioCapsContainer, item.label, item.value);
        }

        // Sensors max ranges
        sensorsContainer.removeAllViews();
        liveSensorViews.clear();
        sensorCaps = InputCapabilitiesCollector.collectSensors(ctx);
        tvSensorsHeader.setText(getString(R.string.inputs_sensors_title) + " (" + sensorCaps.size() + ")");
        for (InputCapabilitiesCollector.SensorCapInfo s : sensorCaps) {
            View card = inflater.inflate(R.layout.item_sensor_cap, sensorsContainer, false);
            ((TextView) card.findViewById(R.id.tv_sensor_type)).setText(s.typeName);
            ((TextView) card.findViewById(R.id.tv_sensor_rate)).setText(
                    s.maxRateHz > 0 ? String.format(Locale.US, "max %.0f Hz", s.maxRateHz) : "On-change");
            ((TextView) card.findViewById(R.id.tv_sensor_meta)).setText(
                    s.name + " • " + s.vendor + (s.wakeUp ? " • Wake-up" : ""));
            ((TextView) card.findViewById(R.id.tv_sensor_range)).setText(String.format(Locale.US,
                    "Max range: %.4g   Res: %.4g   Power: %.2f mA",
                    s.maxRange, s.resolution, s.powerMa));
            TextView tvLive = card.findViewById(R.id.tv_sensor_live);
            liveSensorViews.put(s.sensor.getType(), tvLive);
            sensorsContainer.addView(card);
        }
    }

    private void addSpecRow(LayoutInflater inflater, LinearLayout parent, String label, String value) {
        View row = inflater.inflate(R.layout.item_spec_row, parent, false);
        ((TextView) row.findViewById(R.id.tv_spec_label)).setText(label);
        ((TextView) row.findViewById(R.id.tv_spec_value)).setText(value);
        parent.addView(row);
    }

    private void registerLiveSensors() {
        if (sensorManager == null || sensorCaps == null) return;
        for (InputCapabilitiesCollector.SensorCapInfo info : sensorCaps) {
            TextView tv = liveSensorViews.get(info.sensor.getType());
            if (tv != null) {
                tv.setVisibility(View.VISIBLE);
                tv.setText("Waiting for reading…");
            }
            sensorManager.registerListener(this, info.sensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    private void unregisterLiveSensors() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        for (TextView tv : liveSensorViews.values()) {
            tv.setVisibility(View.GONE);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        int type = event.sensor.getType();
        long now = System.currentTimeMillis();
        Long prev = lastSensorUiUpdate.get(type);
        if (prev != null && now - prev < 150) return;
        lastSensorUiUpdate.put(type, now);

        TextView tv = liveSensorViews.get(type);
        if (tv == null) return;
        StringBuilder sb = new StringBuilder("Live: ");
        int count = Math.min(event.values.length, 4);
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(", ");
            sb.append(String.format(Locale.US, "%.3f", event.values[i]));
        }
        tv.setText(sb.toString());
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    public void onResume() {
        super.onResume();
        if (liveEnabled) registerLiveSensors();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (liveEnabled && sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }
}
