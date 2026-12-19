package com.example.data;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ConfigurationInfo;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.hardware.display.DisplayManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.util.Range;
import android.util.Size;
import android.util.SizeF;
import android.view.Display;

import com.example.R;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class HardwareSpecsCollector {

    public static class HeroMetrics {
        public String deviceTitle;
        public String osSubtitle;
        public long ramUsedBytes;
        public long ramTotalBytes;
        public long storageUsedBytes;
        public long storageTotalBytes;
        public int batteryPercent;
        public float batteryTempC;
        public boolean batteryCharging;
        public String batteryStatusText;
        public int cpuCores;
        public float refreshRateHz;
        public String resolutionText;
    }

    public static HeroMetrics collectHero(Context context) {
        HeroMetrics m = new HeroMetrics();
        m.deviceTitle = Build.MANUFACTURER.substring(0, 1).toUpperCase(Locale.US)
                + Build.MANUFACTURER.substring(1) + " " + Build.MODEL;
        m.osSubtitle = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";

        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            m.ramTotalBytes = mi.totalMem;
            m.ramUsedBytes = Math.max(0, mi.totalMem - mi.availMem);
        }

        try {
            File path = Environment.getExternalStorageDirectory();
            StatFs stat = new StatFs(path.getPath());
            long total = stat.getTotalBytes();
            long avail = stat.getAvailableBytes();
            m.storageTotalBytes = total;
            m.storageUsedBytes = Math.max(0, total - avail);
        } catch (Exception ignored) {
            m.storageTotalBytes = 0;
            m.storageUsedBytes = 0;
        }

        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            m.batteryPercent = (level >= 0 && scale > 0) ? Math.round((level * 100f) / scale) : -1;
            int tempTenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            m.batteryTempC = tempTenths / 10f;
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
            m.batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            m.batteryStatusText = mapBatteryStatus(status);
        } else {
            m.batteryPercent = -1;
            m.batteryStatusText = "Unknown";
        }

        m.cpuCores = Runtime.getRuntime().availableProcessors();

        Display display = getDefaultDisplay(context);
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        if (display != null) {
            m.refreshRateHz = display.getRefreshRate();
            DisplayMetrics real = new DisplayMetrics();
            display.getRealMetrics(real);
            m.resolutionText = real.widthPixels + " × " + real.heightPixels;
        } else {
            m.refreshRateHz = 60f;
            m.resolutionText = dm.widthPixels + " × " + dm.heightPixels;
        }
        return m;
    }

    public static List<SpecSection> collectAllSections(Context context) {
        List<SpecSection> sections = new ArrayList<>();
        sections.add(buildDeviceSection());
        sections.add(buildCpuAndGraphicsSection(context));
        sections.add(buildMemoryStorageSection(context));
        sections.add(buildDisplaySection(context));
        sections.add(buildCameraSection(context));
        sections.add(buildMediaCodecSection());
        sections.add(buildBatteryThermalSection(context));
        sections.add(buildFeaturesSection(context));
        return sections;
    }

    private static SpecSection buildDeviceSection() {
        List<SpecItem> items = new ArrayList<>();
        items.add(new SpecItem("Manufacturer", Build.MANUFACTURER));
        items.add(new SpecItem("Brand", Build.BRAND));
        items.add(new SpecItem("Model", Build.MODEL));
        items.add(new SpecItem("Device / Code Name", Build.DEVICE));
        items.add(new SpecItem("Product", Build.PRODUCT));
        items.add(new SpecItem("Board", Build.BOARD));
        items.add(new SpecItem("Hardware", Build.HARDWARE));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items.add(new SpecItem("SoC Manufacturer", Build.SOC_MANUFACTURER));
            items.add(new SpecItem("SoC Model", Build.SOC_MODEL));
        }
        items.add(new SpecItem("Android Version", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"));
        items.add(new SpecItem("Security Patch", Build.VERSION.SECURITY_PATCH));
        items.add(new SpecItem("Build ID", Build.ID));
        items.add(new SpecItem("Bootloader", Build.BOOTLOADER));
        items.add(new SpecItem("Kernel", System.getProperty("os.version")));
        items.add(new SpecItem("Supported ABIs", String.join(", ", Build.SUPPORTED_ABIS)));
        items.add(new SpecItem("Build Type / Tags", Build.TYPE + " / " + Build.TAGS));
        return new SpecSection("Device & OS", Build.MODEL + " • API " + Build.VERSION.SDK_INT,
                R.drawable.ic_device, items, true);
    }

    private static SpecSection buildCpuAndGraphicsSection(Context context) {
        List<SpecItem> items = new ArrayList<>();
        int cores = Runtime.getRuntime().availableProcessors();
        items.add(new SpecItem("Logical Cores", String.valueOf(cores)));
        items.add(new SpecItem("Architecture", System.getProperty("os.arch")));
        items.add(new SpecItem("64-bit ABIs",
                Build.SUPPORTED_64_BIT_ABIS.length > 0 ? String.join(", ", Build.SUPPORTED_64_BIT_ABIS) : "None"));
        items.add(new SpecItem("32-bit ABIs",
                Build.SUPPORTED_32_BIT_ABIS.length > 0 ? String.join(", ", Build.SUPPORTED_32_BIT_ABIS) : "None"));

        long minFreqKHz = Long.MAX_VALUE;
        long maxFreqKHz = 0;
        StringBuilder coreFreqs = new StringBuilder();
        for (int i = 0; i < cores; i++) {
            long min = readLongFile("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_min_freq");
            long max = readLongFile("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            long cur = readLongFile("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (min > 0 && min < minFreqKHz) minFreqKHz = min;
            if (max > maxFreqKHz) maxFreqKHz = max;
            if (cur > 0) {
                if (coreFreqs.length() > 0) coreFreqs.append(", ");
                coreFreqs.append("C").append(i).append(": ").append(cur / 1000).append(" MHz");
            }
        }
        if (maxFreqKHz > 0) {
            items.add(new SpecItem("Max CPU Clock", String.format(Locale.US, "%.2f GHz", maxFreqKHz / 1_000_000f)));
        }
        if (minFreqKHz < Long.MAX_VALUE) {
            items.add(new SpecItem("Min CPU Clock", String.format(Locale.US, "%.2f GHz", minFreqKHz / 1_000_000f)));
        }
        if (coreFreqs.length() > 0) {
            items.add(new SpecItem("Live Core Clocks", coreFreqs.toString()));
        }

        String cpuHardware = readCpuInfoField("Hardware");
        if (cpuHardware != null) items.add(new SpecItem("CPU Platform", cpuHardware));
        String cpuFeatures = readCpuInfoField("Features");
        if (cpuFeatures != null) items.add(new SpecItem("ISA Features", cpuFeatures));

        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ConfigurationInfo ci = am.getDeviceConfigurationInfo();
            items.add(new SpecItem("OpenGL ES", ci.getGlEsVersion()));
        }

        PackageManager pm = context.getPackageManager();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            items.add(new SpecItem("Vulkan Level",
                    pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 1) ? "Level 1+" :
                            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 0) ? "Level 0" : "Unsupported"));
        }

        String summary = cores + " cores" + (maxFreqKHz > 0 ? String.format(Locale.US, " • up to %.2f GHz", maxFreqKHz / 1_000_000f) : "");
        return new SpecSection("CPU & Graphics", summary, R.drawable.ic_tab_specs, items, true);
    }

    private static SpecSection buildMemoryStorageSection(Context context) {
        List<SpecItem> items = new ArrayList<>();
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        String summary = "";
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long used = Math.max(0, mi.totalMem - mi.availMem);
            items.add(new SpecItem("Total RAM", FormatUtils.formatBytes(mi.totalMem)));
            items.add(new SpecItem("Available RAM", FormatUtils.formatBytes(mi.availMem)));
            items.add(new SpecItem("Used RAM", FormatUtils.formatBytes(used)));
            items.add(new SpecItem("Low-Memory Threshold", FormatUtils.formatBytes(mi.threshold)));
            items.add(new SpecItem("Low Memory State", mi.lowMemory ? "Yes" : "No"));
            items.add(new SpecItem("App Heap Class", am.getMemoryClass() + " MB (Large: " + am.getLargeMemoryClass() + " MB)"));
            summary = FormatUtils.formatBytes(mi.totalMem) + " RAM";
        }

        try {
            File ext = Environment.getExternalStorageDirectory();
            StatFs stat = new StatFs(ext.getPath());
            long total = stat.getTotalBytes();
            long avail = stat.getAvailableBytes();
            long used = Math.max(0, total - avail);
            items.add(new SpecItem("Storage Path", ext.getAbsolutePath()));
            items.add(new SpecItem("Total Storage", FormatUtils.formatBytes(total)));
            items.add(new SpecItem("Used Storage", FormatUtils.formatBytes(used)));
            items.add(new SpecItem("Free Storage", FormatUtils.formatBytes(avail)));
            items.add(new SpecItem("Filesystem Block Size", FormatUtils.formatBytes(stat.getBlockSizeLong())));
            items.add(new SpecItem("Storage State", Environment.getExternalStorageState()));
            summary += (summary.isEmpty() ? "" : " • ") + FormatUtils.formatBytes(avail) + " free";
        } catch (Exception e) {
            items.add(new SpecItem("Storage", "Error reading StatFs"));
        }
        return new SpecSection("Memory & Storage", summary, R.drawable.ic_memory, items, false);
    }

    private static SpecSection buildDisplaySection(Context context) {
        List<SpecItem> items = new ArrayList<>();
        Display display = getDefaultDisplay(context);
        DisplayMetrics dm = new DisplayMetrics();
        if (display != null) {
            display.getRealMetrics(dm);
        } else {
            dm = context.getResources().getDisplayMetrics();
        }
        int widthPx = dm.widthPixels;
        int heightPx = dm.heightPixels;
        int widthDp = Math.round(widthPx / dm.density);
        int heightDp = Math.round(heightPx / dm.density);
        double diagInches = Math.sqrt(Math.pow(widthPx / dm.xdpi, 2) + Math.pow(heightPx / dm.ydpi, 2));

        items.add(new SpecItem("Resolution (px)", widthPx + " × " + heightPx));
        items.add(new SpecItem("Logical Size (dp)", widthDp + " × " + heightDp));
        items.add(new SpecItem("Density", dm.densityDpi + " dpi (" + String.format(Locale.US, "%.2fx", dm.density) + ")"));
        items.add(new SpecItem("Physical PPI (X / Y)",
                String.format(Locale.US, "%.1f / %.1f", dm.xdpi, dm.ydpi)));
        items.add(new SpecItem("Est. Diagonal", String.format(Locale.US, "%.2f in", diagInches)));
        items.add(new SpecItem("Font Scale", String.format(Locale.US, "%.2fx",
                context.getResources().getConfiguration().fontScale)));

        float maxHz = 60f;
        if (display != null) {
            items.add(new SpecItem("Current Refresh Rate",
                    String.format(Locale.US, "%.1f Hz", display.getRefreshRate())));
            Display.Mode[] modes = display.getSupportedModes();
            if (modes != null && modes.length > 0) {
                List<String> modeStrings = new ArrayList<>();
                for (Display.Mode mode : modes) {
                    if (mode.getRefreshRate() > maxHz) maxHz = mode.getRefreshRate();
                    String s = mode.getPhysicalWidth() + "×" + mode.getPhysicalHeight()
                            + "@" + String.format(Locale.US, "%.0fHz", mode.getRefreshRate());
                    if (!modeStrings.contains(s)) modeStrings.add(s);
                }
                items.add(new SpecItem("Max Refresh Rate", String.format(Locale.US, "%.1f Hz", maxHz)));
                items.add(new SpecItem("Supported Modes", String.join(", ", modeStrings)));
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                items.add(new SpecItem("Wide Color Gamut", display.isWideColorGamut() ? "Supported" : "No"));
                Display.HdrCapabilities hdr = display.getHdrCapabilities();
                if (hdr != null) {
                    int[] types = hdr.getSupportedHdrTypes();
                    List<String> names = new ArrayList<>();
                    for (int t : types) {
                        switch (t) {
                            case Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION: names.add("Dolby Vision"); break;
                            case Display.HdrCapabilities.HDR_TYPE_HDR10: names.add("HDR10"); break;
                            case Display.HdrCapabilities.HDR_TYPE_HLG: names.add("HLG"); break;
                            case Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS: names.add("HDR10+"); break;
                            default: names.add("Type " + t); break;
                        }
                    }
                    items.add(new SpecItem("HDR Formats", names.isEmpty() ? "None" : String.join(", ", names)));
                    if (hdr.getDesiredMaxLuminance() > 0) {
                        items.add(new SpecItem("HDR Peak Luminance",
                                String.format(Locale.US, "%.0f nits", hdr.getDesiredMaxLuminance())));
                    }
                }
            }
        }
        String summary = widthPx + "×" + heightPx + String.format(Locale.US, " • %.0f Hz max", maxHz);
        return new SpecSection("Display & HDR", summary, R.drawable.ic_display, items, false);
    }

    private static SpecSection buildCameraSection(Context context) {
        List<SpecItem> items = new ArrayList<>();
        CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        int count = 0;
        if (cm != null) {
            try {
                String[] ids = cm.getCameraIdList();
                count = ids.length;
                for (String id : ids) {
                    CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                    Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                    String facingLabel = facing == null ? "Unknown" :
                            facing == CameraCharacteristics.LENS_FACING_BACK ? "Back" :
                                    facing == CameraCharacteristics.LENS_FACING_FRONT ? "Front" : "External";

                    StringBuilder desc = new StringBuilder();
                    StreamConfigurationMap map = cc.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if (map != null) {
                        Size[] jpegSizes = map.getOutputSizes(ImageFormat.JPEG);
                        if (jpegSizes != null && jpegSizes.length > 0) {
                            Size best = jpegSizes[0];
                            for (Size s : jpegSizes) {
                                if ((long) s.getWidth() * s.getHeight() > (long) best.getWidth() * best.getHeight()) {
                                    best = s;
                                }
                            }
                            double mp = ((double) best.getWidth() * best.getHeight()) / 1_000_000.0;
                            desc.append(String.format(Locale.US, "%.1f MP (%d×%d)", mp, best.getWidth(), best.getHeight()));
                        }
                    }

                    float[] apertures = cc.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
                    if (apertures != null && apertures.length > 0) {
                        if (desc.length() > 0) desc.append(" • ");
                        desc.append(String.format(Locale.US, "f/%.2f", apertures[0]));
                    }

                    float[] focals = cc.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
                    if (focals != null && focals.length > 0) {
                        if (desc.length() > 0) desc.append(" • ");
                        desc.append(String.format(Locale.US, "%.2fmm", focals[0]));
                    }

                    SizeF phys = cc.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
                    if (phys != null) {
                        if (desc.length() > 0) desc.append("\n");
                        desc.append(String.format(Locale.US, "Sensor: %.2f × %.2f mm", phys.getWidth(), phys.getHeight()));
                    }

                    Integer hwLevel = cc.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL);
                    if (hwLevel != null) {
                        if (desc.length() > 0) desc.append(" • ");
                        desc.append("Level: ").append(mapCameraLevel(hwLevel));
                    }

                    Range<Integer> isoRange = cc.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
                    if (isoRange != null) {
                        desc.append("\nISO: ").append(isoRange.getLower()).append("–").append(isoRange.getUpper());
                    }

                    Float maxZoom = cc.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
                    if (maxZoom != null) {
                        desc.append(String.format(Locale.US, " • Max Zoom: %.1fx", maxZoom));
                    }

                    items.add(new SpecItem("Camera " + id + " (" + facingLabel + ")", desc.toString()));
                }
            } catch (Exception e) {
                items.add(new SpecItem("Camera Error", e.getMessage()));
            }
        }
        if (items.isEmpty()) items.add(new SpecItem("Cameras", "No cameras reported"));
        return new SpecSection("Cameras", count + (count == 1 ? " lens detected" : " lenses detected"),
                R.drawable.ic_camera, items, false);
    }

    private static SpecSection buildMediaCodecSection() {
        List<SpecItem> items = new ArrayList<>();
        Map<String, String> bestDecoders = new LinkedHashMap<>();
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!type.startsWith("video/")) continue;
                    String shortType = type.replace("video/", "").toUpperCase(Locale.US);
                    if (!shortType.equals("AVC") && !shortType.equals("HEVC")
                            && !shortType.equals("X-VND.ON2.VP9") && !shortType.equals("AV01")
                            && !shortType.equals("X-VND.ON2.VP8")) continue;
                    String displayType = shortType.replace("X-VND.ON2.", "");
                    try {
                        MediaCodecInfo.VideoCapabilities vc = info.getCapabilitiesForType(type).getVideoCapabilities();
                        if (vc != null) {
                            int maxW = vc.getSupportedWidths().getUpper();
                            int maxH = vc.getSupportedHeights().getUpper();
                            double maxFps = 0;
                            try {
                                Range<Double> r = vc.getSupportedFrameRatesFor(
                                        Math.min(maxW, 1920), Math.min(maxH, 1080));
                                maxFps = r.getUpper();
                            } catch (Exception ignored) {}
                            String hwTag = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info.isHardwareAccelerated())
                                    ? "HW" : "SW";
                            String entry = maxW + "×" + maxH
                                    + (maxFps > 0 ? String.format(Locale.US, " (%.0f fps @1080p)", maxFps) : "")
                                    + " [" + hwTag + "]";
                            if (!bestDecoders.containsKey(displayType) || hwTag.equals("HW")) {
                                bestDecoders.put(displayType, entry);
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}

        for (Map.Entry<String, String> e : bestDecoders.entrySet()) {
            items.add(new SpecItem(e.getKey() + " Max Decode", e.getValue()));
        }
        if (items.isEmpty()) items.add(new SpecItem("Video Codecs", "Unable to inspect codecs"));
        return new SpecSection("Media Codecs (Max)", bestDecoders.size() + " key decoders",
                R.drawable.ic_video, items, false);
    }

    private static SpecSection buildBatteryThermalSection(Context context) {
        List<SpecItem> items = new ArrayList<>();
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        String summary = "Unavailable";
        if (battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int pct = (level >= 0 && scale > 0) ? Math.round((level * 100f) / scale) : -1;
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int health = battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
            int temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            int voltage = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            String tech = battery.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
            int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);

            items.add(new SpecItem("Level", pct >= 0 ? pct + "%" : "Unknown"));
            items.add(new SpecItem("Status", mapBatteryStatus(status)));
            items.add(new SpecItem("Power Source", mapPlugged(plugged)));
            items.add(new SpecItem("Health", mapBatteryHealth(health)));
            items.add(new SpecItem("Temperature", String.format(Locale.US, "%.1f °C", temp / 10f)));
            items.add(new SpecItem("Voltage", voltage + " mV"));
            items.add(new SpecItem("Technology", tech));
            summary = pct + "% • " + String.format(Locale.US, "%.1f°C", temp / 10f);
        }

        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) {
            int chargeCounter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            if (chargeCounter > 0) {
                items.add(new SpecItem("Charge Counter", (chargeCounter / 1000) + " mAh"));
            }
            int currentNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            if (currentNow != Integer.MIN_VALUE && currentNow != 0) {
                items.add(new SpecItem("Current Flow", (currentNow / 1000) + " mA"));
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                items.add(new SpecItem("Thermal Status", mapThermalStatus(pm.getCurrentThermalStatus())));
            }
        }
        return new SpecSection("Battery & Thermal", summary, R.drawable.ic_battery, items, false);
    }

    private static SpecSection buildFeaturesSection(Context context) {
        PackageManager pm = context.getPackageManager();
        List<SpecItem> items = new ArrayList<>();
        items.add(featureItem(pm, "Wi-Fi", PackageManager.FEATURE_WIFI));
        items.add(featureItem(pm, "Wi-Fi Direct", PackageManager.FEATURE_WIFI_DIRECT));
        items.add(featureItem(pm, "Bluetooth", PackageManager.FEATURE_BLUETOOTH));
        items.add(featureItem(pm, "Bluetooth LE", PackageManager.FEATURE_BLUETOOTH_LE));
        items.add(featureItem(pm, "NFC", PackageManager.FEATURE_NFC));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items.add(featureItem(pm, "Ultra-Wideband (UWB)", PackageManager.FEATURE_UWB));
        }
        items.add(featureItem(pm, "USB Host (OTG)", PackageManager.FEATURE_USB_HOST));
        items.add(featureItem(pm, "USB Accessory", PackageManager.FEATURE_USB_ACCESSORY));
        items.add(featureItem(pm, "GPS Location", PackageManager.FEATURE_LOCATION_GPS));
        items.add(featureItem(pm, "Fingerprint", PackageManager.FEATURE_FINGERPRINT));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            items.add(featureItem(pm, "Face Biometric", PackageManager.FEATURE_FACE));
        }
        items.add(featureItem(pm, "Telephony", PackageManager.FEATURE_TELEPHONY));
        items.add(featureItem(pm, "Camera Flash", PackageManager.FEATURE_CAMERA_FLASH));
        items.add(featureItem(pm, "Auto-Focus Camera", PackageManager.FEATURE_CAMERA_AUTOFOCUS));
        items.add(featureItem(pm, "Microphone", PackageManager.FEATURE_MICROPHONE));
        return new SpecSection("Connectivity & Features", "Hardware capability flags",
                R.drawable.ic_sensors, items, false);
    }

    private static SpecItem featureItem(PackageManager pm, String label, String feature) {
        return new SpecItem(label, pm.hasSystemFeature(feature) ? "Supported" : "Not present");
    }

    public static String buildShareReport(Context context, List<SpecSection> sections) {
        StringBuilder sb = new StringBuilder();
        sb.append("MisiTools Hardware Report\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n\n");
        for (SpecSection s : sections) {
            sb.append("=== ").append(s.title).append(" ===\n");
            for (SpecItem item : s.items) {
                sb.append(item.label).append(": ").append(item.value).append("\n");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private static Display getDefaultDisplay(Context context) {
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            return dm.getDisplay(Display.DEFAULT_DISPLAY);
        }
        return null;
    }

    private static long readLongFile(String path) {
        File f = new File(path);
        if (!f.canRead()) return -1;
        try (BufferedReader br = new BufferedReader(new FileReader(f))) {
            String line = br.readLine();
            if (line != null) return Long.parseLong(line.trim());
        } catch (Exception ignored) {}
        return -1;
    }

    private static String readCpuInfoField(String field) {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith(field)) {
                    int idx = line.indexOf(':');
                    if (idx >= 0) return line.substring(idx + 1).trim();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String mapBatteryStatus(int status) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "Charging";
            case BatteryManager.BATTERY_STATUS_DISCHARGING: return "Discharging";
            case BatteryManager.BATTERY_STATUS_FULL: return "Full";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "Not charging";
            default: return "Unknown";
        }
    }

    private static String mapBatteryHealth(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Overheat";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Over voltage";
            case BatteryManager.BATTERY_HEALTH_COLD: return "Cold";
            default: return "Unknown";
        }
    }

    private static String mapPlugged(int plugged) {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_AC: return "AC Adapter";
            case BatteryManager.BATTERY_PLUGGED_USB: return "USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS: return "Wireless";
            default: return "On Battery";
        }
    }

    private static String mapThermalStatus(int status) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Unknown";
        switch (status) {
            case PowerManager.THERMAL_STATUS_NONE: return "None (Nominal)";
            case PowerManager.THERMAL_STATUS_LIGHT: return "Light";
            case PowerManager.THERMAL_STATUS_MODERATE: return "Moderate";
            case PowerManager.THERMAL_STATUS_SEVERE: return "Severe";
            case PowerManager.THERMAL_STATUS_CRITICAL: return "Critical";
            case PowerManager.THERMAL_STATUS_EMERGENCY: return "Emergency";
            case PowerManager.THERMAL_STATUS_SHUTDOWN: return "Shutdown imminent";
            default: return "Unknown";
        }
    }

    private static String mapCameraLevel(int level) {
        switch (level) {
            case CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3: return "LEVEL_3";
            case CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL: return "FULL";
            case CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED: return "LIMITED";
            case CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY: return "LEGACY";
            case CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL: return "EXTERNAL";
            default: return "UNKNOWN";
        }
    }
}
