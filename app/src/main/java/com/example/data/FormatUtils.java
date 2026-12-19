package com.example.data;

import android.content.Context;
import android.util.TypedValue;

import androidx.annotation.AttrRes;
import androidx.annotation.ColorInt;

import java.io.InputStream;
import java.security.MessageDigest;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class FormatUtils {

    private static final String[] SIZE_UNITS = {"B", "KB", "MB", "GB", "TB"};
    private static final DecimalFormat SIZE_FORMAT = new DecimalFormat("#,##0.#");
    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("MMM d, yyyy  HH:mm", Locale.getDefault());

    private FormatUtils() {}

    public static String formatBytes(long bytes) {
        if (bytes < 0) return "—";
        if (bytes < 1024) return bytes + " B";
        int unitIdx = 0;
        double value = bytes;
        while (value >= 1024 && unitIdx < SIZE_UNITS.length - 1) {
            value /= 1024.0;
            unitIdx++;
        }
        return SIZE_FORMAT.format(value) + " " + SIZE_UNITS[unitIdx];
    }

    public static String formatDate(long epochMillis) {
        if (epochMillis <= 0) return "Unknown";
        return DATE_FORMAT.format(new Date(epochMillis));
    }

    public static String formatDuration(long millis) {
        if (millis < 0) return "0:00";
        long totalSeconds = millis / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    public static String formatHexDump(byte[] data, int length) {
        StringBuilder sb = new StringBuilder();
        int rowWidth = 16;
        int limit = Math.min(length, data.length);
        for (int offset = 0; offset < limit; offset += rowWidth) {
            sb.append(String.format(Locale.US, "%04X  ", offset));
            StringBuilder ascii = new StringBuilder();
            for (int i = 0; i < rowWidth; i++) {
                if (offset + i < limit) {
                    int b = data[offset + i] & 0xFF;
                    sb.append(String.format(Locale.US, "%02X ", b));
                    ascii.append(b >= 32 && b <= 126 ? (char) b : '.');
                } else {
                    sb.append("   ");
                }
                if (i == 7) sb.append(' ');
            }
            sb.append(" |").append(ascii).append("|\n");
        }
        return sb.toString();
    }

    public static String computeSha256(InputStream stream) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[8192];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
        }
        byte[] hash = digest.digest();
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format(Locale.US, "%02x", b));
        }
        return hex.toString();
    }

    @ColorInt
    public static int resolveThemeColor(Context context, @AttrRes int attr) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, tv, true)) {
            return tv.data;
        }
        return 0xFF006874;
    }

    public static String toHexColor(@ColorInt int color) {
        return String.format(Locale.US, "#%06X", (0xFFFFFF & color));
    }

    public static int dpToPx(Context context, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics()));
    }
}
