package com.example.ui.specs;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.R;
import com.example.data.FormatUtils;
import com.example.data.HardwareSpecsCollector;
import com.example.data.SpecItem;
import com.example.data.SpecSection;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SpecsFragment extends Fragment {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private List<SpecSection> currentSections = new ArrayList<>();

    private SwipeRefreshLayout swipeRefresh;
    private TextView tvHeroDevice, tvHeroOs, tvHeroHzBadge, tvHeroCores, tvHeroRes, tvHeroBattery;
    private TextView tvHeroRam, tvHeroStorage, tvPaletteStatus;
    private LinearProgressIndicator progressRam, progressStorage;
    private LinearLayout paletteSwatchesRow, sectionsContainer;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_specs, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        swipeRefresh = view.findViewById(R.id.swipe_refresh);
        tvHeroDevice = view.findViewById(R.id.tv_hero_device);
        tvHeroOs = view.findViewById(R.id.tv_hero_os);
        tvHeroHzBadge = view.findViewById(R.id.tv_hero_hz_badge);
        tvHeroCores = view.findViewById(R.id.tv_hero_cores);
        tvHeroRes = view.findViewById(R.id.tv_hero_res);
        tvHeroBattery = view.findViewById(R.id.tv_hero_battery);
        tvHeroRam = view.findViewById(R.id.tv_hero_ram);
        tvHeroStorage = view.findViewById(R.id.tv_hero_storage);
        tvPaletteStatus = view.findViewById(R.id.tv_palette_status);
        progressRam = view.findViewById(R.id.progress_ram);
        progressStorage = view.findViewById(R.id.progress_storage);
        paletteSwatchesRow = view.findViewById(R.id.palette_swatches_row);
        sectionsContainer = view.findViewById(R.id.specs_sections_container);

        ImageButton btnRefresh = view.findViewById(R.id.btn_refresh_specs);
        ImageButton btnCopy = view.findViewById(R.id.btn_copy_report);
        ImageButton btnShare = view.findViewById(R.id.btn_share_report);

        btnRefresh.setOnClickListener(v -> loadSpecs());
        btnCopy.setOnClickListener(v -> copyReport());
        btnShare.setOnClickListener(v -> shareReport());
        swipeRefresh.setOnRefreshListener(this::loadSpecs);

        bindWallpaperPalette();
        loadSpecs();
    }

    private void bindWallpaperPalette() {
        Context ctx = requireContext();
        boolean dynamicActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        tvPaletteStatus.setText(dynamicActive
                ? getString(R.string.specs_palette_dynamic)
                : getString(R.string.specs_palette_fallback));

        paletteSwatchesRow.removeAllViews();
        int[] attrs = {
                com.google.android.material.R.attr.colorPrimary,
                com.google.android.material.R.attr.colorSecondary,
                com.google.android.material.R.attr.colorTertiary,
                com.google.android.material.R.attr.colorPrimaryContainer
        };
        String[] labels = {"Primary", "Secondary", "Tertiary", "Container"};

        for (int i = 0; i < attrs.length; i++) {
            int color = FormatUtils.resolveThemeColor(ctx, attrs[i]);
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            col.setLayoutParams(lp);

            View dot = new View(ctx);
            int size = FormatUtils.dpToPx(ctx, 28);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(size, size);
            dot.setLayoutParams(dotLp);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(color);
            bg.setStroke(FormatUtils.dpToPx(ctx, 1),
                    FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorOutlineVariant));
            dot.setBackground(bg);

            TextView name = new TextView(ctx);
            name.setText(labels[i]);
            name.setTextSize(10.5f);
            name.setTextColor(FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant));
            name.setPadding(0, FormatUtils.dpToPx(ctx, 4), 0, 0);

            TextView hex = new TextView(ctx);
            hex.setText(FormatUtils.toHexColor(color));
            hex.setTextSize(9.5f);
            hex.setTextAppearance(R.style.TextAppearance_MisiTools_Mono);
            hex.setTextColor(FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorOnSurface));

            col.addView(dot);
            col.addView(name);
            col.addView(hex);
            paletteSwatchesRow.addView(col);
        }
    }

    private void loadSpecs() {
        swipeRefresh.setRefreshing(true);
        Context appCtx = requireContext().getApplicationContext();
        executor.execute(() -> {
            HardwareSpecsCollector.HeroMetrics hero = HardwareSpecsCollector.collectHero(appCtx);
            List<SpecSection> sections = HardwareSpecsCollector.collectAllSections(appCtx);
            mainHandler.post(() -> {
                if (!isAdded()) return;
                bindHero(hero);
                currentSections = sections;
                renderSections(sections);
                swipeRefresh.setRefreshing(false);
            });
        });
    }

    private void bindHero(HardwareSpecsCollector.HeroMetrics m) {
        tvHeroDevice.setText(m.deviceTitle);
        tvHeroOs.setText(m.osSubtitle);
        tvHeroHzBadge.setText(String.format(Locale.US, "%.0f Hz", m.refreshRateHz));
        tvHeroCores.setText(String.valueOf(m.cpuCores));
        tvHeroRes.setText(m.resolutionText);
        if (m.batteryPercent >= 0) {
            tvHeroBattery.setText(m.batteryPercent + "%");
        } else {
            tvHeroBattery.setText("—");
        }

        if (m.ramTotalBytes > 0) {
            int pct = (int) Math.round((m.ramUsedBytes * 100.0) / m.ramTotalBytes);
            progressRam.setProgress(pct);
            tvHeroRam.setText(FormatUtils.formatBytes(m.ramUsedBytes) + " / " + FormatUtils.formatBytes(m.ramTotalBytes));
        }

        if (m.storageTotalBytes > 0) {
            int pct = (int) Math.round((m.storageUsedBytes * 100.0) / m.storageTotalBytes);
            progressStorage.setProgress(pct);
            tvHeroStorage.setText(FormatUtils.formatBytes(m.storageUsedBytes) + " / " + FormatUtils.formatBytes(m.storageTotalBytes));
        }
    }

    private void renderSections(List<SpecSection> sections) {
        sectionsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (SpecSection section : sections) {
            View card = inflater.inflate(R.layout.item_spec_section, sectionsContainer, false);
            View header = card.findViewById(R.id.section_header);
            ImageView icon = card.findViewById(R.id.section_icon);
            TextView title = card.findViewById(R.id.section_title);
            TextView summary = card.findViewById(R.id.section_summary);
            ImageView chevron = card.findViewById(R.id.section_chevron);
            View divider = card.findViewById(R.id.section_divider);
            LinearLayout itemsContainer = card.findViewById(R.id.section_items_container);

            icon.setImageResource(section.iconRes);
            title.setText(section.title);
            summary.setText(section.summary);

            for (SpecItem item : section.items) {
                View row = inflater.inflate(R.layout.item_spec_row, itemsContainer, false);
                ((TextView) row.findViewById(R.id.tv_spec_label)).setText(item.label);
                ((TextView) row.findViewById(R.id.tv_spec_value)).setText(item.value);
                itemsContainer.addView(row);
            }

            applyExpandedState(section.expanded, chevron, divider, itemsContainer, false);
            header.setOnClickListener(v -> {
                section.expanded = !section.expanded;
                applyExpandedState(section.expanded, chevron, divider, itemsContainer, true);
            });

            sectionsContainer.addView(card);
        }
    }

    private void applyExpandedState(boolean expanded, ImageView chevron, View divider,
                                    View itemsContainer, boolean animate) {
        float targetRotation = expanded ? 90f : 0f;
        if (animate) {
            chevron.animate().rotation(targetRotation).setDuration(180).start();
        } else {
            chevron.setRotation(targetRotation);
        }
        divider.setVisibility(expanded ? View.VISIBLE : View.GONE);
        itemsContainer.setVisibility(expanded ? View.VISIBLE : View.GONE);
    }

    private void copyReport() {
        if (currentSections.isEmpty()) return;
        String report = HardwareSpecsCollector.buildShareReport(requireContext(), currentSections);
        ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("MisiTools Hardware Report", report));
            Toast.makeText(requireContext(), R.string.specs_copied_toast, Toast.LENGTH_SHORT).show();
        }
    }

    private void shareReport() {
        if (currentSections.isEmpty()) return;
        String report = HardwareSpecsCollector.buildShareReport(requireContext(), currentSections);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, "MisiTools Hardware Report");
        intent.putExtra(Intent.EXTRA_TEXT, report);
        startActivity(Intent.createChooser(intent, getString(R.string.action_share_report)));
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
