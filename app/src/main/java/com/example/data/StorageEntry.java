package com.example.data;

import android.net.Uri;

public class StorageEntry {
    public final String name;
    public final Uri uri;
    public final String displayPath;
    public final long size;
    public final long lastModified;
    public final boolean isDirectory;
    public final String mimeType;
    public final FileCategory category;
    public final boolean isLocalFile;

    public StorageEntry(String name, Uri uri, String displayPath, long size,
                        long lastModified, boolean isDirectory, String mimeType,
                        boolean isLocalFile) {
        this.name = name != null ? name : "Unnamed";
        this.uri = uri;
        this.displayPath = displayPath != null ? displayPath : this.name;
        this.size = size;
        this.lastModified = lastModified;
        this.isDirectory = isDirectory;
        this.mimeType = mimeType != null && !mimeType.isEmpty() ? mimeType : "*/*";
        this.category = FileCategory.detect(this.name, this.mimeType, isDirectory);
        this.isLocalFile = isLocalFile;
    }
}
