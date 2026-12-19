package com.example.data;

import androidx.annotation.DrawableRes;

import com.example.R;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public enum FileCategory {
    FOLDER("Folder", R.drawable.ic_tab_files),
    CODE("Code", R.drawable.ic_code),
    IMAGE("Image", R.drawable.ic_image),
    VIDEO("Video", R.drawable.ic_video),
    AUDIO("Audio", R.drawable.ic_audio),
    DOC("Doc", R.drawable.ic_doc),
    ARCHIVE("Archive", R.drawable.ic_archive),
    OTHER("File", R.drawable.ic_binary);

    public final String label;
    @DrawableRes
    public final int iconRes;

    private static final Set<String> CODE_EXT = new HashSet<>(Arrays.asList(
            "java", "kt", "kts", "xml", "json", "js", "mjs", "cjs", "ts", "tsx", "jsx",
            "py", "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "rb", "php", "swift",
            "html", "htm", "css", "scss", "sass", "less", "sql", "sh", "bash", "zsh",
            "bat", "ps1", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties",
            "gradle", "pro", "md", "markdown", "txt", "log", "csv", "tsv", "svg", "gitignore",
            "env", "makefile", "dockerfile", "dart", "lua", "r", "pl", "asm", "s"
    ));

    private static final Set<String> IMAGE_EXT = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "ico", "avif", "tif", "tiff"
    ));

    private static final Set<String> VIDEO_EXT = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v", "ts", "flv", "wmv"
    ));

    private static final Set<String> AUDIO_EXT = new HashSet<>(Arrays.asList(
            "mp3", "wav", "ogg", "oga", "opus", "flac", "m4a", "aac", "amr", "mid", "midi", "wma"
    ));

    private static final Set<String> DOC_EXT = new HashSet<>(Arrays.asList(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "rtf", "epub"
    ));

    private static final Set<String> ARCHIVE_EXT = new HashSet<>(Arrays.asList(
            "zip", "jar", "apk", "aab", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar"
    ));

    FileCategory(String label, @DrawableRes int iconRes) {
        this.label = label;
        this.iconRes = iconRes;
    }

    public static String getExtension(String name) {
        if (name == null) return "";
        String lower = name.toLowerCase(Locale.US);
        int dot = lower.lastIndexOf('.');
        if (dot >= 0 && dot < lower.length() - 1) {
            return lower.substring(dot + 1);
        }
        return lower;
    }

    public static FileCategory detect(String name, String mimeType, boolean isDirectory) {
        if (isDirectory) return FOLDER;
        String ext = getExtension(name);
        if (ext.equals("ts") && mimeType != null && mimeType.startsWith("video/")) {
            return VIDEO;
        }
        if (IMAGE_EXT.contains(ext)) return IMAGE;
        if (VIDEO_EXT.contains(ext)) return VIDEO;
        if (AUDIO_EXT.contains(ext)) return AUDIO;
        if (ARCHIVE_EXT.contains(ext)) return ARCHIVE;
        if (DOC_EXT.contains(ext)) return DOC;
        if (CODE_EXT.contains(ext)) return CODE;

        if (mimeType != null) {
            String mime = mimeType.toLowerCase(Locale.US);
            if (mime.startsWith("image/")) return IMAGE;
            if (mime.startsWith("video/")) return VIDEO;
            if (mime.startsWith("audio/")) return AUDIO;
            if (mime.equals("application/pdf")) return DOC;
            if (mime.contains("zip") || mime.contains("archive") || mime.contains("android.package")) {
                return ARCHIVE;
            }
            if (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml")
                    || mime.contains("javascript") || mime.contains("ecmascript")
                    || mime.contains("yaml")) {
                return CODE;
            }
        }

        if (name != null) {
            String lower = name.toLowerCase(Locale.US);
            if (lower.equals("makefile") || lower.equals("dockerfile")
                    || lower.equals("license") || lower.equals("readme")
                    || lower.startsWith(".env") || lower.startsWith(".git")) {
                return CODE;
            }
        }
        return OTHER;
    }
}
