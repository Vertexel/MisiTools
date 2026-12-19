package com.example.ui.viewer;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.FragmentManager;

import com.example.R;
import com.example.data.FormatUtils;
import com.example.data.StorageEntry;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.io.File;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FileInfoSheet extends BottomSheetDialogFragment {

    private static final String ARG_NAME = "name";
    private static final String ARG_URI = "uri";
    private static final String ARG_PATH = "path";
    private static final String ARG_SIZE = "size";
    private static final String ARG_MODIFIED = "modified";
    private static final String ARG_MIME = "mime";
    private static final String ARG_DIR = "dir";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static void show(FragmentManager fm, StorageEntry entry) {
        FileInfoSheet sheet = new FileInfoSheet();
        Bundle args = new Bundle();
        args.putString(ARG_NAME, entry.name);
        args.putString(ARG_URI, entry.uri.toString());
        args.putString(ARG_PATH, entry.displayPath);
        args.putLong(ARG_SIZE, entry.size);
        args.putLong(ARG_MODIFIED, entry.lastModified);
        args.putString(ARG_MIME, entry.mimeType);
        args.putBoolean(ARG_DIR, entry.isDirectory);
        sheet.setArguments(args);
        sheet.show(fm, "file_info_sheet");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_file_info, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        if (args == null) return;

        String name = args.getString(ARG_NAME, "");
        Uri uri = Uri.parse(args.getString(ARG_URI, ""));
        String path = args.getString(ARG_PATH, "");
        long size = args.getLong(ARG_SIZE, 0);
        long modified = args.getLong(ARG_MODIFIED, 0);
        String mime = args.getString(ARG_MIME, "*/*");
        boolean isDir = args.getBoolean(ARG_DIR, false);

        ((TextView) view.findViewById(R.id.tv_sheet_title)).setText(name);
        LinearLayout rows = view.findViewById(R.id.sheet_info_rows);
        LayoutInflater inf = LayoutInflater.from(requireContext());

        addRow(inf, rows, "Path", path);
        addRow(inf, rows, "Type", isDir ? "Directory" : mime);
        if (!isDir) {
            addRow(inf, rows, "Size", FormatUtils.formatBytes(size) + " (" + size + " B)");
        }
        if (modified > 0) {
            addRow(inf, rows, "Modified", FormatUtils.formatDate(modified));
        }

        View btnShare = view.findViewById(R.id.btn_sheet_share);
        View btnOpen = view.findViewById(R.id.btn_sheet_open);
        if (isDir) {
            btnShare.setVisibility(View.GONE);
            btnOpen.setVisibility(View.GONE);
        } else {
            TextView hashVal = addRow(inf, rows, "SHA-256", getString(R.string.viewer_checksum_computing));
            if (size <= 50L * 1024L * 1024L) {
                Context appCtx = requireContext().getApplicationContext();
                executor.execute(() -> {
                    try (InputStream is = appCtx.getContentResolver().openInputStream(uri)) {
                        String hash = FormatUtils.computeSha256(is);
                        mainHandler.post(() -> {
                            if (isAdded()) hashVal.setText(hash);
                        });
                    } catch (Exception e) {
                        mainHandler.post(() -> {
                            if (isAdded()) hashVal.setText("Unavailable");
                        });
                    }
                });
            } else {
                hashVal.setText("Skipped (file > 50 MB)");
            }

            btnShare.setOnClickListener(v -> shareUri(requireContext(), uri, mime));
            btnOpen.setOnClickListener(v -> openExternal(requireContext(), uri, mime));
        }
    }

    private TextView addRow(LayoutInflater inflater, LinearLayout parent, String label, String value) {
        View row = inflater.inflate(R.layout.item_spec_row, parent, false);
        ((TextView) row.findViewById(R.id.tv_spec_label)).setText(label);
        TextView tvVal = row.findViewById(R.id.tv_spec_value);
        tvVal.setText(value);
        parent.addView(row);
        return tvVal;
    }

    public static Uri safeShareableUri(Context ctx, Uri uri) {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            try {
                return FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", new File(uri.getPath()));
            } catch (Exception ignored) {}
        }
        return uri;
    }

    public static void shareUri(Context ctx, Uri uri, String mime) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mime != null && !mime.isEmpty() ? mime : "*/*");
            intent.putExtra(Intent.EXTRA_STREAM, safeShareableUri(ctx, uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.action_share)));
        } catch (Exception e) {
            Toast.makeText(ctx, R.string.viewer_no_external_app, Toast.LENGTH_SHORT).show();
        }
    }

    public static void openExternal(Context ctx, Uri uri, String mime) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(safeShareableUri(ctx, uri), mime != null && !mime.isEmpty() ? mime : "*/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(intent, ctx.getString(R.string.action_open_with)));
        } catch (Exception e) {
            Toast.makeText(ctx, R.string.viewer_no_external_app, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
