package com.example.data;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import androidx.documentfile.provider.DocumentFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Unified storage access helper that uses Google Play-compliant Storage Access Framework
 * (persisted tree URI pointing at /storage/emulated/0) and gracefully supports local
 * readable directories without requiring broad storage permissions.
 */
public final class StorageRepository {

    private static final String PREFS_NAME = "misitools_storage_prefs";
    private static final String KEY_TREE_URI = "persisted_tree_uri";
    public static final int MAX_CODE_PREVIEW_BYTES = 512 * 1024;
    public static final int MAX_HEX_PREVIEW_BYTES = 4096;

    private StorageRepository() {}

    public static Uri getInitialExternalStorageUri() {
        return Uri.parse("content://com.android.externalstorage.documents/document/primary%3A");
    }

    public static void saveTreeUri(Context context, Uri uri) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (uri != null) {
            prefs.edit().putString(KEY_TREE_URI, uri.toString()).apply();
        } else {
            prefs.edit().remove(KEY_TREE_URI).apply();
        }
    }

    public static Uri getSavedTreeUri(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_TREE_URI, null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            Uri uri = Uri.parse(raw);
            DocumentFile doc = DocumentFile.fromTreeUri(context, uri);
            if (doc != null && doc.exists() && doc.canRead()) {
                return uri;
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static List<StorageEntry> listSafDirectory(Context context, Uri dirUri) {
        List<StorageEntry> entries = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();
        try {
            String docId;
            if (DocumentsContract.isDocumentUri(context, dirUri)) {
                docId = DocumentsContract.getDocumentId(dirUri);
            } else {
                docId = DocumentsContract.getTreeDocumentId(dirUri);
            }
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(dirUri, docId);
            String[] projection = {
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
            };
            try (Cursor cursor = resolver.query(childrenUri, projection, null, null, null)) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        String childId = cursor.getString(0);
                        String name = cursor.getString(1);
                        String mime = cursor.getString(2);
                        long size = cursor.isNull(3) ? 0L : cursor.getLong(3);
                        long modified = cursor.isNull(4) ? 0L : cursor.getLong(4);
                        boolean isDir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                        Uri childUri = DocumentsContract.buildDocumentUriUsingTree(dirUri, childId);
                        String path = formatDocIdToDisplayPath(childId);
                        entries.add(new StorageEntry(name, childUri, path, size, modified, isDir, mime, false));
                    }
                }
            }
        } catch (Exception ignored) {
            // Fallback via DocumentFile
            DocumentFile doc = DocumentFile.fromTreeUri(context, dirUri);
            if (doc != null) {
                for (DocumentFile f : doc.listFiles()) {
                    String name = f.getName();
                    entries.add(new StorageEntry(
                            name, f.getUri(), formatUriToDisplayPath(f.getUri()),
                            f.length(), f.lastModified(), f.isDirectory(), f.getType(), false));
                }
            }
        }
        return entries;
    }

    public static List<StorageEntry> listLocalDirectory(File dir) {
        List<StorageEntry> entries = new ArrayList<>();
        if (dir == null || !dir.exists() || !dir.canRead()) return entries;
        File[] files = dir.listFiles();
        if (files == null) return entries;
        for (File f : files) {
            String mime = f.isDirectory() ? DocumentsContract.Document.MIME_TYPE_DIR : guessMimeType(f.getName());
            entries.add(new StorageEntry(
                    f.getName(), Uri.fromFile(f), f.getAbsolutePath(),
                    f.isDirectory() ? 0L : f.length(), f.lastModified(),
                    f.isDirectory(), mime, true));
        }
        return entries;
    }

    public static boolean canListDefaultExternalDirectly() {
        File ext = Environment.getExternalStorageDirectory();
        if (ext == null || !ext.exists() || !ext.canRead()) return false;
        File[] list = ext.listFiles();
        return list != null && list.length > 0;
    }

    public static String formatDocIdToDisplayPath(String docId) {
        if (docId == null) return "/storage/emulated/0";
        if (docId.startsWith("primary:")) {
            String rel = docId.substring("primary:".length());
            return rel.isEmpty() ? "/storage/emulated/0" : "/storage/emulated/0/" + rel;
        }
        int colon = docId.indexOf(':');
        if (colon >= 0) {
            return "/storage/" + docId.substring(0, colon) + "/" + docId.substring(colon + 1);
        }
        return "/storage/emulated/0/" + docId;
    }

    public static String formatUriToDisplayPath(Uri uri) {
        if (uri == null) return "/storage/emulated/0";
        if ("file".equals(uri.getScheme())) {
            return uri.getPath() != null ? uri.getPath() : "/storage/emulated/0";
        }
        try {
            String docId = DocumentsContract.getDocumentId(uri);
            return formatDocIdToDisplayPath(docId);
        } catch (Exception ignored) {
            try {
                String treeId = DocumentsContract.getTreeDocumentId(uri);
                return formatDocIdToDisplayPath(treeId);
            } catch (Exception ignored2) {
                return uri.toString();
            }
        }
    }

    public static class TextPreview {
        public final String text;
        public final boolean truncated;
        public final int lineCount;

        public TextPreview(String text, boolean truncated, int lineCount) {
            this.text = text;
            this.truncated = truncated;
            this.lineCount = lineCount;
        }
    }

    public static TextPreview readTextPreview(Context context, Uri uri) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean truncated = false;
        try (InputStream is = context.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IllegalStateException("Cannot open input stream");
            byte[] buf = new byte[8192];
            int total = 0;
            int read;
            while ((read = is.read(buf)) != -1) {
                int toWrite = Math.min(read, MAX_CODE_PREVIEW_BYTES - total);
                out.write(buf, 0, toWrite);
                total += toWrite;
                if (total >= MAX_CODE_PREVIEW_BYTES) {
                    if (is.read() != -1) truncated = true;
                    break;
                }
            }
        }
        String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        int lines = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        return new TextPreview(text, truncated, lines);
    }

    public static byte[] readHeaderBytes(Context context, Uri uri, int maxBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream is = context.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IllegalStateException("Cannot open input stream");
            byte[] buf = new byte[Math.min(maxBytes, 4096)];
            int total = 0;
            int read;
            while (total < maxBytes && (read = is.read(buf, 0, Math.min(buf.length, maxBytes - total))) != -1) {
                out.write(buf, 0, read);
                total += read;
            }
        }
        return out.toByteArray();
    }

    public static List<SpecItem> inspectArchive(Context context, Uri uri) throws Exception {
        List<SpecItem> entries = new ArrayList<>();
        try (InputStream is = context.getContentResolver().openInputStream(uri);
             ZipInputStream zis = new ZipInputStream(is)) {
            ZipEntry entry;
            int count = 0;
            while ((entry = zis.getNextEntry()) != null && count < 300) {
                String name = entry.getName();
                String size = entry.isDirectory() ? "Folder" : FormatUtils.formatBytes(entry.getSize());
                entries.add(new SpecItem(name, size));
                zis.closeEntry();
                count++;
            }
            if (count == 300) {
                entries.add(new SpecItem("…", "Showing first 300 archive entries"));
            }
        }
        return entries;
    }

    public static StorageEntry resolveSingleUriMeta(Context context, Uri uri) {
        String name = "Selected file";
        long size = 0;
        String mime = context.getContentResolver().getType(uri);
        try (Cursor c = context.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = c.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx);
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx);
            }
        } catch (Exception ignored) {}
        if (mime == null || mime.isEmpty()) mime = guessMimeType(name);
        return new StorageEntry(name, uri, formatUriToDisplayPath(uri), size, 0L, false, mime, "file".equals(uri.getScheme()));
    }

    public static String guessMimeType(String fileName) {
        String ext = FileCategory.getExtension(fileName).toLowerCase(Locale.US);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if (mime != null && !mime.isEmpty()) return mime;
        FileCategory cat = FileCategory.detect(fileName, null, false);
        switch (cat) {
            case CODE: return "text/plain";
            case IMAGE: return "image/*";
            case VIDEO: return "video/*";
            case AUDIO: return "audio/*";
            case ARCHIVE: return "application/zip";
            case DOC: return ext.equals("pdf") ? "application/pdf" : "application/octet-stream";
            default: return "application/octet-stream";
        }
    }
}
