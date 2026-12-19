package com.example.ui.files;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.data.FileCategory;
import com.example.data.FormatUtils;
import com.example.data.StorageEntry;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FileListAdapter extends RecyclerView.Adapter<FileListAdapter.FileViewHolder> {

    public interface OnFileClickListener {
        void onFileClick(StorageEntry entry);
        void onFileInfoClick(StorageEntry entry);
    }

    private final List<StorageEntry> items = new ArrayList<>();
    private final OnFileClickListener listener;
    private boolean gridMode = false;

    private final LruCache<String, Bitmap> thumbCache = new LruCache<>(60);
    private final ExecutorService thumbExecutor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public FileListAdapter(OnFileClickListener listener) {
        this.listener = listener;
    }

    public void setGridMode(boolean gridMode) {
        this.gridMode = gridMode;
        notifyDataSetChanged();
    }

    public void submitList(List<StorageEntry> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return gridMode ? 1 : 0;
    }

    @NonNull
    @Override
    public FileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == 1 ? R.layout.item_file_grid : R.layout.item_file_list;
        View v = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new FileViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull FileViewHolder holder, int position) {
        StorageEntry entry = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.tvName.setText(entry.name);
        holder.ivIcon.setImageResource(entry.category.iconRes);
        int iconTint = getCategoryTint(ctx, entry.category);
        holder.ivIcon.setColorFilter(iconTint);

        String ext = FileCategory.getExtension(entry.name).toUpperCase(Locale.US);
        if (entry.isDirectory) {
            holder.tvBadge.setText("DIR");
            holder.tvMeta.setText(entry.lastModified > 0 ? FormatUtils.formatDate(entry.lastModified) : "Folder");
        } else {
            String badge = (ext.length() <= 6 && !ext.equals(entry.name.toUpperCase(Locale.US)))
                    ? ext : entry.category.label.toUpperCase(Locale.US);
            holder.tvBadge.setText(badge);
            holder.tvMeta.setText(FormatUtils.formatBytes(entry.size)
                    + (entry.lastModified > 0 ? "  •  " + FormatUtils.formatDate(entry.lastModified) : ""));
        }

        // Asynchronous image thumbnail loading
        holder.ivThumb.setTag(entry.uri.toString());
        if (entry.category == FileCategory.IMAGE && !entry.isDirectory) {
            String key = entry.uri.toString();
            Bitmap cached = thumbCache.get(key);
            if (cached != null) {
                holder.ivThumb.setImageBitmap(cached);
                holder.ivThumb.setVisibility(View.VISIBLE);
                holder.ivIcon.setVisibility(View.GONE);
            } else {
                holder.ivThumb.setVisibility(View.GONE);
                holder.ivIcon.setVisibility(View.VISIBLE);
                loadThumbnailAsync(ctx.getApplicationContext(), entry.uri, holder.ivThumb, holder.ivIcon);
            }
        } else {
            holder.ivThumb.setVisibility(View.GONE);
            holder.ivIcon.setVisibility(View.VISIBLE);
        }

        holder.card.setOnClickListener(v -> listener.onFileClick(entry));
        holder.card.setOnLongClickListener(v -> {
            listener.onFileInfoClick(entry);
            return true;
        });
        if (holder.btnInfo != null) {
            holder.btnInfo.setOnClickListener(v -> listener.onFileInfoClick(entry));
        }
    }

    private void loadThumbnailAsync(Context ctx, Uri uri, ImageView ivThumb, ImageView ivIcon) {
        String key = uri.toString();
        thumbExecutor.execute(() -> {
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(is, null, bounds);
                }
                int sample = 1;
                int target = 192;
                while (bounds.outWidth / sample > target * 2 || bounds.outHeight / sample > target * 2) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                Bitmap bmp;
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    bmp = BitmapFactory.decodeStream(is, null, opts);
                }
                if (bmp != null) {
                    thumbCache.put(key, bmp);
                    mainHandler.post(() -> {
                        if (key.equals(ivThumb.getTag())) {
                            ivThumb.setImageBitmap(bmp);
                            ivThumb.setVisibility(View.VISIBLE);
                            ivIcon.setVisibility(View.GONE);
                        }
                    });
                }
            } catch (Exception ignored) {}
        });
    }

    private int getCategoryTint(Context ctx, FileCategory cat) {
        switch (cat) {
            case FOLDER:
                return FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorPrimary);
            case CODE:
                return FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorTertiary);
            case IMAGE:
            case VIDEO:
            case AUDIO:
                return FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorSecondary);
            default:
                return FormatUtils.resolveThemeColor(ctx, com.google.android.material.R.attr.colorOnSecondaryContainer);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void shutdown() {
        thumbExecutor.shutdownNow();
    }

    static class FileViewHolder extends RecyclerView.ViewHolder {
        final View card;
        final ImageView ivIcon;
        final ImageView ivThumb;
        final TextView tvName;
        final TextView tvBadge;
        final TextView tvMeta;
        final ImageButton btnInfo;

        FileViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.file_card);
            ivIcon = itemView.findViewById(R.id.iv_file_icon);
            ivThumb = itemView.findViewById(R.id.iv_file_thumb);
            tvName = itemView.findViewById(R.id.tv_file_name);
            tvBadge = itemView.findViewById(R.id.tv_file_badge);
            tvMeta = itemView.findViewById(R.id.tv_file_meta);
            btnInfo = itemView.findViewById(R.id.btn_file_info);
        }
    }
}
