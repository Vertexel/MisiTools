package com.example.data;

import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.input.InputManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.os.Build;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class InputCapabilitiesCollector {

    public static class TouchCapabilities {
        public String multiTouchTier;
        public int estimatedMaxFingers;
        public boolean hasStylusFeature;
        public int touchSlopPx;
        public int maxFlingVelocity;
        public int minFlingVelocity;
        public int longPressTimeoutMs;
        public int doubleTapTimeoutMs;
        public boolean hasAmplitudeHaptics;
    }

    public static class DeviceInputInfo {
        public int id;
        public String name;
        public String descriptor;
        public String sourcesText;
        public String keyboardType;
        public boolean isVirtual;
        public boolean hasVibrator;
        public List<SpecItem> motionRanges;
    }

    public static class SensorCapInfo {
        public Sensor sensor;
        public String name;
        public String typeName;
        public String vendor;
        public float maxRange;
        public float resolution;
        public float maxRateHz;
        public float powerMa;
        public boolean wakeUp;
    }

    public static TouchCapabilities collectTouchCapabilities(Context context) {
        TouchCapabilities tc = new TouchCapabilities();
        PackageManager pm = context.getPackageManager();
        if (pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_JAZZHAND)) {
            tc.multiTouchTier = "Jazzhand (5+ simultaneous fingers)";
            tc.estimatedMaxFingers = 5;
        } else if (pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT)) {
            tc.multiTouchTier = "Distinct (2+ independent fingers)";
            tc.estimatedMaxFingers = 2;
        } else if (pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH)) {
            tc.multiTouchTier = "Basic Multi-touch (2 fingers)";
            tc.estimatedMaxFingers = 2;
        } else if (pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
            tc.multiTouchTier = "Single-touch only";
            tc.estimatedMaxFingers = 1;
        } else {
            tc.multiTouchTier = "No touchscreen reported";
            tc.estimatedMaxFingers = 0;
        }
        tc.hasStylusFeature = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT);

        ViewConfiguration vc = ViewConfiguration.get(context);
        tc.touchSlopPx = vc.getScaledTouchSlop();
        tc.maxFlingVelocity = vc.getScaledMaximumFlingVelocity();
        tc.minFlingVelocity = vc.getScaledMinimumFlingVelocity();
        tc.longPressTimeoutMs = ViewConfiguration.getLongPressTimeout();
        tc.doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout();

        Vibrator vibrator = getDefaultVibrator(context);
        if (vibrator != null && vibrator.hasVibrator() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tc.hasAmplitudeHaptics = vibrator.hasAmplitudeControl();
        }
        return tc;
    }

    public static List<DeviceInputInfo> collectInputDevices(Context context) {
        List<DeviceInputInfo> result = new ArrayList<>();
        InputManager im = (InputManager) context.getSystemService(Context.INPUT_SERVICE);
        int[] ids = im != null ? im.getInputDeviceIds() : InputDevice.getDeviceIds();
        for (int id : ids) {
            InputDevice dev = im != null ? im.getInputDevice(id) : InputDevice.getDevice(id);
            if (dev == null) continue;
            DeviceInputInfo info = new DeviceInputInfo();
            info.id = dev.getId();
            info.name = dev.getName();
            info.descriptor = dev.getDescriptor();
            info.sourcesText = formatSources(dev.getSources());
            info.keyboardType = formatKeyboardType(dev.getKeyboardType());
            info.isVirtual = dev.isVirtual();
            info.hasVibrator = dev.getVibrator() != null && dev.getVibrator().hasVibrator();
            info.motionRanges = new ArrayList<>();
            List<InputDevice.MotionRange> ranges = dev.getMotionRanges();
            if (ranges != null) {
                for (InputDevice.MotionRange r : ranges) {
                    String axis = MotionEvent.axisToString(r.getAxis());
                    String rangeStr = String.format(Locale.US,
                            "%.2f to %.2f  (res %.4f, fuzz %.4f)",
                            r.getMin(), r.getMax(), r.getResolution(), r.getFuzz());
                    info.motionRanges.add(new SpecItem(axis, rangeStr));
                }
            }
            result.add(info);
        }
        return result;
    }

    public static List<SensorCapInfo> collectSensors(Context context) {
        List<SensorCapInfo> list = new ArrayList<>();
        SensorManager sm = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return list;
        for (Sensor s : sm.getSensorList(Sensor.TYPE_ALL)) {
            SensorCapInfo info = new SensorCapInfo();
            info.sensor = s;
            info.name = s.getName();
            info.typeName = mapSensorType(s);
            info.vendor = s.getVendor();
            info.maxRange = s.getMaximumRange();
            info.resolution = s.getResolution();
            info.maxRateHz = s.getMinDelay() > 0 ? 1_000_000f / s.getMinDelay() : 0f;
            info.powerMa = s.getPower();
            info.wakeUp = s.isWakeUpSensor();
            list.add(info);
        }
        return list;
    }

    public static List<SpecItem> collectAudioInputCapabilities(Context context) {
        List<SpecItem> items = new ArrayList<>();
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            String rate = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
            String frames = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
            String unprocessed = am.getProperty(AudioManager.PROPERTY_SUPPORT_MIC_NEAR_ULTRASOUND);
            String audioPro = context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUDIO_PRO)
                    ? "Supported" : "Standard";
            String lowLatency = context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY)
                    ? "Supported" : "Standard";
            items.add(new SpecItem("Native Sample Rate", rate != null ? rate + " Hz" : "Unknown"));
            items.add(new SpecItem("Frames / Buffer", frames != null ? frames + " frames" : "Unknown"));
            items.add(new SpecItem("Low-Latency Audio", lowLatency));
            items.add(new SpecItem("Pro Audio Tier", audioPro));
            if (unprocessed != null) {
                items.add(new SpecItem("Near-Ultrasound Mic", unprocessed));
            }
        }

        int[] candidateRates = {8000, 16000, 22050, 44100, 48000, 96000, 192000};
        List<String> validMono = new ArrayList<>();
        int maxHz = 0;
        for (int r : candidateRates) {
            int buf = AudioRecord.getMinBufferSize(r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (buf > 0) {
                validMono.add(r + " Hz");
                maxHz = r;
            }
        }
        items.add(new SpecItem("Max PCM Input Rate", maxHz > 0 ? maxHz + " Hz" : "Unavailable"));
        items.add(new SpecItem("Supported PCM Rates", validMono.isEmpty() ? "None detected" : String.join(", ", validMono)));

        int maxFloatBuf = AudioRecord.getMinBufferSize(48000, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
        items.add(new SpecItem("Stereo PCM Float (48kHz)", maxFloatBuf > 0 ? "Supported" : "Not reported"));

        Vibrator v = getDefaultVibrator(context);
        if (v != null && v.hasVibrator()) {
            String amp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && v.hasAmplitudeControl()
                    ? "Variable amplitude (255 levels)" : "Binary on/off";
            items.add(new SpecItem("Haptic Output", amp));
        } else {
            items.add(new SpecItem("Haptic Output", "None"));
        }
        return items;
    }

    private static Vibrator getDefaultVibrator(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            return vm != null ? vm.getDefaultVibrator() : null;
        }
        return (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
    }

    private static String formatKeyboardType(int type) {
        switch (type) {
            case InputDevice.KEYBOARD_TYPE_ALPHABETIC: return "Alphabetic";
            case InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC: return "Non-alphabetic";
            default: return "None";
        }
    }

    private static String formatSources(int sources) {
        List<String> list = new ArrayList<>();
        if ((sources & InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN) list.add("Touchscreen");
        if ((sources & InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS) list.add("Stylus");
        if ((sources & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) list.add("Keyboard");
        if ((sources & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD) list.add("D-Pad");
        if ((sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) list.add("Gamepad");
        if ((sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) list.add("Joystick");
        if ((sources & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) list.add("Mouse");
        if ((sources & InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD) list.add("Touchpad");
        if ((sources & InputDevice.SOURCE_TRACKBALL) == InputDevice.SOURCE_TRACKBALL) list.add("Trackball");
        if ((sources & InputDevice.SOURCE_ROTARY_ENCODER) == InputDevice.SOURCE_ROTARY_ENCODER) list.add("Rotary");
        return list.isEmpty() ? "Other (0x" + Integer.toHexString(sources) + ")" : String.join(", ", list);
    }

    private static String mapSensorType(Sensor s) {
        switch (s.getType()) {
            case Sensor.TYPE_ACCELEROMETER: return "Accelerometer";
            case Sensor.TYPE_GYROSCOPE: return "Gyroscope";
            case Sensor.TYPE_MAGNETIC_FIELD: return "Magnetometer";
            case Sensor.TYPE_LIGHT: return "Light";
            case Sensor.TYPE_PROXIMITY: return "Proximity";
            case Sensor.TYPE_PRESSURE: return "Barometer";
            case Sensor.TYPE_AMBIENT_TEMPERATURE: return "Ambient Temp";
            case Sensor.TYPE_RELATIVE_HUMIDITY: return "Humidity";
            case Sensor.TYPE_GRAVITY: return "Gravity";
            case Sensor.TYPE_LINEAR_ACCELERATION: return "Linear Accel";
            case Sensor.TYPE_ROTATION_VECTOR: return "Rotation Vector";
            case Sensor.TYPE_STEP_COUNTER: return "Step Counter";
            case Sensor.TYPE_STEP_DETECTOR: return "Step Detector";
            case Sensor.TYPE_HEART_RATE: return "Heart Rate";
            case Sensor.TYPE_HINGE_ANGLE: return "Hinge Angle";
            default:
                String str = s.getStringType();
                if (str != null && str.contains(".")) {
                    return str.substring(str.lastIndexOf('.') + 1).replace('_', ' ');
                }
                return "Sensor #" + s.getType();
        }
    }
}
