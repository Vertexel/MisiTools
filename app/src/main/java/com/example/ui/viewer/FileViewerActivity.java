package com.example.ui.viewer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.exifinterface.media.ExifInterface;

import com.example.R;
import com.example.data.FileCategory;
import com.example.data.FormatUtils;
import com.example.data.SpecItem;
import com.example.data.StorageEntry;
import com.example.data.StorageRepository;
import com.example.data.SyntaxHighlighter;
import com.example.ui.views.EqualizerBarsView;
import com.example.ui.views.ZoomableImageView;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FileViewerActivity extends AppCompatActivity {

    private static final String EXTRA_NAME = "extra_name";
    private static final String EXTRA_URI = "extra_uri";
    private static final String EXTRA_PATH = "extra_path";
    private static final String EXTRA_SIZE = "extra_size";
    private static final String EXTRA_MODIFIED = "extra_modified";
    private static final String EXTRA_MIME = "extra_mime";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private StorageEntry entry;
    private View loadingView;
    private View panelCode, panelImage, panelVideo, panelAudio, panelPdf, panelInspector, panelError;
    private ImageButton btnWrap, btnBackdrop, btnCopy;

    // Code viewer state
    private String rawCodeText = "";
    private boolean wordWrap = false;
    private TextView tvCodeContent, tvLineNumbers;
    private HorizontalScrollView codeHScroll;

    // Image state
    private boolean darkBackdrop = true;

    // Audio state
    private MediaPlayer audioPlayer;
    private EqualizerBarsView equalizer;
    private SeekBar audioSeek;
    private TextView tvAudioPos, tvAudioDur;
    private FloatingActionButton btnAudioPlay;
    private ImageButton btnAudioLoop;
    private boolean audioLooping = false;
    private final Runnable audioTicker = new Runnable() {
        @Override
        public void run() {
            if (audioPlayer != null) {
                try {
                    if (audioPlayer.isPlaying()) {
                        int pos = audioPlayer.getCurrentPosition();
                        audioSeek.setProgress(pos);
                        tvAudioPos.setText(FormatUtils.formatDuration(pos));
                    }
                } catch (IllegalStateException ignored) {}
                mainHandler.postDelayed(this, 250);
            }
        }
    };

    // Video state
    private VideoView videoView;
    private SeekBar videoSeek;
    private TextView tvVideoTime;
    private ImageButton btnVideoPlay, btnVideoMute;
    private MediaPlayer videoMediaPlayer;
    private boolean videoMuted = false;
    private final Runnable videoTicker = new Runnable() {
        @Override
        public void run() {
            if (videoView != null && panelVideo.getVisibility() == View.VISIBLE) {
                try {
                    int pos = videoView.getCurrentPosition();
                    int dur = videoView.getDuration();
                    if (dur > 0) {
                        videoSeek.setMax(dur);
                        videoSeek.setProgress(pos);
                        tvVideoTime.setText(FormatUtils.formatDuration(pos) + " / " + FormatUtils.formatDuration(dur));
                    }
                } catch (IllegalStateException ignored) {}
                mainHandler.postDelayed(this, 300);
            }
        }
    };

    // PDF state
    private ParcelFileDescriptor pdfPfd;
    private PdfRenderer pdfRenderer;
    private int pdfPageIndex = 0;
    private ZoomableImageView ivPdfPage;
    private TextView tvPdfPage;
    private ImageButton btnPdfPrev, btnPdfNext;

    public static void launch(Context context, StorageEntry entry) {
        Intent intent = new Intent(context, FileViewerActivity.class);
        intent.putExtra(EXTRA_NAME, entry.name);
        intent.putExtra(EXTRA_URI, entry.uri.toString());
        intent.putExtra(EXTRA_PATH, entry.displayPath);
        intent.putExtra(EXTRA_SIZE, entry.size);
        intent.putExtra(EXTRA_MODIFIED, entry.lastModified);
        intent.putExtra(EXTRA_MIME, entry.mimeType);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_file_viewer);

        Intent i = getIntent();
        String uriStr = i.getStringExtra(EXTRA_URI);
        if (uriStr == null) {
            finish();
            return;
        }
        entry = new StorageEntry(
                i.getStringExtra(EXTRA_NAME),
                Uri.parse(uriStr),
                i.getStringExtra(EXTRA_PATH),
                i.getLongExtra(EXTRA_SIZE, 0),
                i.getLongExtra(EXTRA_MODIFIED, 0),
                false,
                i.getStringExtra(EXTRA_MIME),
                uriStr.startsWith("file://")
        );

        AppBarLayout appBar = findViewById(R.id.viewer_app_bar);
        View body = findViewById(R.id.viewer_body);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.viewer_root), (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            appBar.setPadding(sys.left, sys.top, sys.right, 0);
            body.setPadding(sys.left, 0, sys.right, sys.bottom);
            return insets;
        });

        MaterialToolbar toolbar = findViewById(R.id.viewer_toolbar);
        toolbar.setTitle(entry.name);
        toolbar.setSubtitle(entry.category.label + "  •  " + FormatUtils.formatBytes(entry.size));
        toolbar.setNavigationOnClickListener(v -> finish());

        btnWrap = findViewById(R.id.btn_viewer_wrap);
        btnBackdrop = findViewById(R.id.btn_viewer_backdrop);
        btnCopy = findViewById(R.id.btn_viewer_copy);
        findViewById(R.id.btn_viewer_info).setOnClickListener(v -> FileInfoSheet.show(getSupportFragmentManager(), entry));
        findViewById(R.id.btn_viewer_external).setOnClickListener(v -> FileInfoSheet.openExternal(this, entry.uri, entry.mimeType));
        findViewById(R.id.btn_error_open_external).setOnClickListener(v -> FileInfoSheet.openExternal(this, entry.uri, entry.mimeType));
        findViewById(R.id.btn_inspector_open_external).setOnClickListener(v -> FileInfoSheet.openExternal(this, entry.uri, entry.mimeType));

        loadingView = findViewById(R.id.viewer_loading);
        panelCode = findViewById(R.id.panel_code);
        panelImage = findViewById(R.id.panel_image);
        panelVideo = findViewById(R.id.panel_video);
        panelAudio = findViewById(R.id.panel_audio);
        panelPdf = findViewById(R.id.panel_pdf);
        panelInspector = findViewById(R.id.panel_inspector);
        panelError = findViewById(R.id.panel_error);

        dispatchViewer();
    }

    private void dispatchViewer() {
        String ext = FileCategory.getExtension(entry.name).toLowerCase(Locale.US);
        if (ext.equals("pdf") || "application/pdf".equalsIgnoreCase(entry.mimeType)) {
            openPdfViewer();
        } else if (entry.category == FileCategory.IMAGE) {
            openImageViewer();
        } else if (entry.category == FileCategory.VIDEO) {
            openVideoViewer();
        } else if (entry.category == FileCategory.AUDIO) {
            openAudioViewer();
        } else if (entry.category == FileCategory.CODE) {
            openCodeViewer();
        } else if (entry.category == FileCategory.ARCHIVE && (ext.equals("zip") || ext.equals("jar") || ext.equals("apk") || ext.equals("aab"))) {
            openArchiveInspector();
        } else {
            openHexInspector();
        }
    }

    // ───────────────────────── CODE / TEXT VIEWER ─────────────────────────
    private void openCodeViewer() {
        tvCodeContent = findViewById(R.id.tv_code_content);
        tvLineNumbers = findViewById(R.id.tv_line_numbers);
        codeHScroll = findViewById(R.id.code_hscroll);
        TextView tvNotice = findViewById(R.id.tv_code_notice);

        btnWrap.setVisibility(View.VISIBLE);
        btnCopy.setVisibility(View.VISIBLE);
        btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(entry.name, rawCodeText));
                Toast.makeText(this, R.string.viewer_copied_toast, Toast.LENGTH_SHORT).show();
            }
        });
        btnWrap.setOnClickListener(v -> {
            wordWrap = !wordWrap;
            codeHScroll.setFillViewport(true);
            tvCodeContent.getLayoutParams().width = wordWrap
                    ? codeHScroll.getWidth() - tvLineNumbers.getWidth()
                    : LinearLayout.LayoutParams.WRAP_CONTENT;
            tvCodeContent.requestLayout();
        });

        executor.execute(() -> {
            try {
                StorageRepository.TextPreview preview = StorageRepository.readTextPreview(this, entry.uri);
                rawCodeText = preview.text;
                StringBuilder nums = new StringBuilder();
                for (int n = 1; n <= preview.lineCount; n++) {
                    nums.append(n);
                    if (n < preview.lineCount) nums.append('\n');
                }
                CharSequence highlighted = SyntaxHighlighter.highlight(this, preview.text, entry.name);
                mainHandler.post(() -> {
                    loadingView.setVisibility(View.GONE);
                    panelCode.setVisibility(View.VISIBLE);
                    tvNotice.setVisibility(preview.truncated ? View.VISIBLE : View.GONE);
                    tvLineNumbers.setText(nums.toString());
                    tvCodeContent.setText(highlighted);
                });
            } catch (Exception e) {
                showError("Unable to read text: " + e.getMessage());
            }
        });
    }

    // ───────────────────────── IMAGE VIEWER ─────────────────────────
    private void openImageViewer() {
        ZoomableImageView iv = findViewById(R.id.iv_viewer_image);
        TextView tvMeta = findViewById(R.id.tv_image_meta);
        btnBackdrop.setVisibility(View.VISIBLE);
        btnBackdrop.setOnClickListener(v -> {
            darkBackdrop = !darkBackdrop;
            panelImage.setBackgroundColor(darkBackdrop ? Color.parseColor("#FF111315") : Color.parseColor("#FFF2F4F6"));
        });

        executor.execute(() -> {
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream is = getContentResolver().openInputStream(entry.uri)) {
                    BitmapFactory.decodeStream(is, null, bounds);
                }
                int origW = bounds.outWidth;
                int origH = bounds.outHeight;
                int sample = 1;
                while (origW / sample > 2400 || origH / sample > 2400) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                Bitmap bmp;
                try (InputStream is = getContentResolver().openInputStream(entry.uri)) {
                    bmp = BitmapFactory.decodeStream(is, null, opts);
                }
                if (bmp == null) throw new IllegalStateException("Unsupported image format");

                String exifExtra = "";
                try (InputStream is = getContentResolver().openInputStream(entry.uri)) {
                    if (is != null) {
                        ExifInterface exif = new ExifInterface(is);
                        String model = exif.getAttribute(ExifInterface.TAG_MODEL);
                        if (model != null && !model.isEmpty()) exifExtra = "  •  " + model;
                    }
                } catch (Exception ignored) {}

                String meta = origW + " × " + origH + " px  •  " + FormatUtils.formatBytes(entry.size) + exifExtra;
                mainHandler.post(() -> {
                    loadingView.setVisibility(View.GONE);
                    panelImage.setVisibility(View.VISIBLE);
                    iv.setImageBitmap(bmp);
                    tvMeta.setText(meta);
                });
            } catch (Exception e) {
                showError("Unable to decode image: " + e.getMessage());
            }
        });
    }

    // ───────────────────────── VIDEO PLAYER ─────────────────────────
    private void openVideoViewer() {
        loadingView.setVisibility(View.GONE);
        panelVideo.setVisibility(View.VISIBLE);

        videoView = findViewById(R.id.video_view);
        videoSeek = findViewById(R.id.video_seekbar);
        tvVideoTime = findViewById(R.id.tv_video_time);
        btnVideoPlay = findViewById(R.id.btn_video_play);
        btnVideoMute = findViewById(R.id.btn_video_mute);

        videoView.setVideoURI(entry.uri);
        videoView.setOnPreparedListener(mp -> {
            videoMediaPlayer = mp;
            mp.setLooping(false);
            videoView.start();
            btnVideoPlay.setImageResource(R.drawable.ic_pause);
            videoSeek.setMax(videoView.getDuration());
            mainHandler.post(videoTicker);
        });
        videoView.setOnCompletionListener(mp -> btnVideoPlay.setImageResource(R.drawable.ic_play));
        videoView.setOnErrorListener((mp, what, extra) -> {
            showError("Cannot play video format in built-in player.");
            return true;
        });

        btnVideoPlay.setOnClickListener(v -> {
            if (videoView.isPlaying()) {
                videoView.pause();
                btnVideoPlay.setImageResource(R.drawable.ic_play);
            } else {
                videoView.start();
                btnVideoPlay.setImageResource(R.drawable.ic_pause);
            }
        });

        btnVideoMute.setOnClickListener(v -> {
            videoMuted = !videoMuted;
            if (videoMediaPlayer != null) {
                float vol = videoMuted ? 0f : 1f;
                videoMediaPlayer.setVolume(vol, vol);
            }
            btnVideoMute.setImageResource(videoMuted ? R.drawable.ic_volume_off : R.drawable.ic_volume_up);
        });

        videoSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) videoView.seekTo(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
    }

    // ───────────────────────── AUDIO PLAYER ─────────────────────────
    private void openAudioViewer() {
        ImageView ivArt = findViewById(R.id.iv_audio_art);
        ImageView ivPlaceholder = findViewById(R.id.iv_audio_placeholder);
        TextView tvTitle = findViewById(R.id.tv_audio_title);
        TextView tvSub = findViewById(R.id.tv_audio_subtitle);
        equalizer = findViewById(R.id.audio_equalizer);
        audioSeek = findViewById(R.id.audio_seekbar);
        tvAudioPos = findViewById(R.id.tv_audio_pos);
        tvAudioDur = findViewById(R.id.tv_audio_dur);
        btnAudioPlay = findViewById(R.id.btn_audio_play);
        btnAudioLoop = findViewById(R.id.btn_audio_loop);

        tvTitle.setText(entry.name);
        tvSub.setText(FormatUtils.formatBytes(entry.size));

        executor.execute(() -> {
            String metaTitle = entry.name;
            String metaArtist = "";
            String metaAlbum = "";
            String metaBitrate = "";
            Bitmap art = null;
            MediaMetadataRetriever mmr = new MediaMetadataRetriever();
            try {
                mmr.setDataSource(this, entry.uri);
                String t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                if (t != null && !t.isEmpty()) metaTitle = t;
                String a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                if (a != null) metaArtist = a;
                String al = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
                if (al != null) metaAlbum = al;
                String br = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
                if (br != null) {
                    try {
                        metaBitrate = (Long.parseLong(br) / 1000) + " kbps";
                    } catch (NumberFormatException ignored) {}
                }
                byte[] embedded = mmr.getEmbeddedPicture();
                if (embedded != null) {
                    art = BitmapFactory.decodeByteArray(embedded, 0, embedded.length);
                }
            } catch (Exception ignored) {
            } finally {
                try { mmr.release(); } catch (Exception ignored) {}
            }

            final String fTitle = metaTitle;
            final String fSub = buildAudioSubtitle(metaArtist, metaAlbum, metaBitrate);
            final Bitmap fArt = art;

            mainHandler.post(() -> {
                tvTitle.setText(fTitle);
                tvSub.setText(fSub);
                if (fArt != null) {
                    ivArt.setImageBitmap(fArt);
                    ivArt.setVisibility(View.VISIBLE);
                    ivPlaceholder.setVisibility(View.GONE);
                }
                initAudioPlayer();
            });
        });
    }

    private String buildAudioSubtitle(String artist, String album, String bitrate) {
        StringBuilder sb = new StringBuilder();
        if (!artist.isEmpty()) sb.append(artist);
        if (!album.isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(album);
        }
        if (!bitrate.isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(bitrate);
        }
        if (sb.length() == 0) sb.append(FormatUtils.formatBytes(entry.size));
        return sb.toString();
    }

    private void initAudioPlayer() {
        try {
            audioPlayer = new MediaPlayer();
            audioPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            audioPlayer.setDataSource(this, entry.uri);
            audioPlayer.setOnPreparedListener(mp -> {
                loadingView.setVisibility(View.GONE);
                panelAudio.setVisibility(View.VISIBLE);
                int dur = mp.getDuration();
                audioSeek.setMax(dur);
                tvAudioDur.setText(FormatUtils.formatDuration(dur));
                mp.start();
                btnAudioPlay.setImageResource(R.drawable.ic_pause);
                equalizer.setPlaying(true);
                mainHandler.post(audioTicker);
            });
            audioPlayer.setOnCompletionListener(mp -> {
                if (!audioLooping) {
                    btnAudioPlay.setImageResource(R.drawable.ic_play);
                    equalizer.setPlaying(false);
                }
            });
            audioPlayer.setOnErrorListener((mp, what, extra) -> {
                showError("Unable to play this audio file.");
                return true;
            });
            audioPlayer.prepareAsync();

            btnAudioPlay.setOnClickListener(v -> {
                if (audioPlayer == null) return;
                if (audioPlayer.isPlaying()) {
                    audioPlayer.pause();
                    btnAudioPlay.setImageResource(R.drawable.ic_play);
                    equalizer.setPlaying(false);
                } else {
                    audioPlayer.start();
                    btnAudioPlay.setImageResource(R.drawable.ic_pause);
                    equalizer.setPlaying(true);
                }
            });

            findViewById(R.id.btn_audio_rew).setOnClickListener(v -> {
                if (audioPlayer != null) {
                    audioPlayer.seekTo(Math.max(0, audioPlayer.getCurrentPosition() - 10_000));
                }
            });
            findViewById(R.id.btn_audio_fwd).setOnClickListener(v -> {
                if (audioPlayer != null) {
                    audioPlayer.seekTo(Math.min(audioPlayer.getDuration(), audioPlayer.getCurrentPosition() + 10_000));
                }
            });
            btnAudioLoop.setOnClickListener(v -> {
                audioLooping = !audioLooping;
                if (audioPlayer != null) audioPlayer.setLooping(audioLooping);
                btnAudioLoop.setColorFilter(FormatUtils.resolveThemeColor(this,
                        audioLooping ? com.google.android.material.R.attr.colorPrimary
                                : com.google.android.material.R.attr.colorOnSurfaceVariant));
            });

            audioSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (fromUser && audioPlayer != null) {
                        audioPlayer.seekTo(progress);
                        tvAudioPos.setText(FormatUtils.formatDuration(progress));
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {}
            });
        } catch (Exception e) {
            showError("Audio playback failed: " + e.getMessage());
        }
    }

    // ───────────────────────── PDF VIEWER ─────────────────────────
    private void openPdfViewer() {
        ivPdfPage = findViewById(R.id.iv_pdf_page);
        tvPdfPage = findViewById(R.id.tv_pdf_page);
        btnPdfPrev = findViewById(R.id.btn_pdf_prev);
        btnPdfNext = findViewById(R.id.btn_pdf_next);

        executor.execute(() -> {
            try {
                pdfPfd = getContentResolver().openFileDescriptor(entry.uri, "r");
                if (pdfPfd == null) throw new IllegalStateException("Cannot open PDF");
                pdfRenderer = new PdfRenderer(pdfPfd);
                mainHandler.post(() -> {
                    loadingView.setVisibility(View.GONE);
                    panelPdf.setVisibility(View.VISIBLE);
                    btnPdfPrev.setOnClickListener(v -> renderPdfPage(pdfPageIndex - 1));
                    btnPdfNext.setOnClickListener(v -> renderPdfPage(pdfPageIndex + 1));
                    renderPdfPage(0);
                });
            } catch (Exception e) {
                showError("Unable to render PDF: " + e.getMessage());
            }
        });
    }

    private void renderPdfPage(int index) {
        if (pdfRenderer == null) return;
        if (index < 0 || index >= pdfRenderer.getPageCount()) return;
        pdfPageIndex = index;
        int total = pdfRenderer.getPageCount();
        tvPdfPage.setText((index + 1) + " / " + total);
        btnPdfPrev.setEnabled(index > 0);
        btnPdfPrev.setAlpha(index > 0 ? 1f : 0.3f);
        btnPdfNext.setEnabled(index < total - 1);
        btnPdfNext.setAlpha(index < total - 1 ? 1f : 0.3f);

        PdfRenderer.Page page = pdfRenderer.openPage(index);
        int width = Math.min(2048, page.getWidth() * 2);
        int height = Math.round(width * ((float) page.getHeight() / page.getWidth()));
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.WHITE);
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        page.close();
        ivPdfPage.setImageBitmap(bmp);
    }

    // ───────────────────────── ARCHIVE INSPECTOR ─────────────────────────
    private void openArchiveInspector() {
        TextView heading = findViewById(R.id.tv_inspector_heading);
        TextView notice = findViewById(R.id.tv_inspector_notice);
        TextView hexView = findViewById(R.id.tv_hex_dump);
        LinearLayout container = findViewById(R.id.archive_entries_container);

        executor.execute(() -> {
            try {
                List<SpecItem> entries = StorageRepository.inspectArchive(this, entry.uri);
                byte[] header = StorageRepository.readHeaderBytes(this, entry.uri, 256);
                String dump = FormatUtils.formatHexDump(header, header.length);
                mainHandler.post(() -> {
                    loadingView.setVisibility(View.GONE);
                    panelInspector.setVisibility(View.VISIBLE);
                    heading.setText("Archive Contents (" + entries.size() + " entries)");
                    notice.setText("File header preview (first 256 bytes) & archive index");
                    hexView.setText(dump);
                    container.removeAllViews();
                    LayoutInflater inf = LayoutInflater.from(this);
                    for (SpecItem s : entries) {
                        View row = inf.inflate(R.layout.item_spec_row, container, false);
                        ((TextView) row.findViewById(R.id.tv_spec_label)).setText(s.label);
                        ((TextView) row.findViewById(R.id.tv_spec_value)).setText(s.value);
                        container.addView(row);
                    }
                });
            } catch (Exception e) {
                openHexInspector();
            }
        });
    }

    // ───────────────────────── HEX / BINARY INSPECTOR ─────────────────────────
    private void openHexInspector() {
        TextView heading = findViewById(R.id.tv_inspector_heading);
        TextView notice = findViewById(R.id.tv_inspector_notice);
        TextView hexView = findViewById(R.id.tv_hex_dump);

        executor.execute(() -> {
            try {
                byte[] header = StorageRepository.readHeaderBytes(this, entry.uri, StorageRepository.MAX_HEX_PREVIEW_BYTES);
                String dump = FormatUtils.formatHexDump(header, header.length);
                mainHandler.post(() -> {
                    loadingView.setVisibility(View.GONE);
                    panelInspector.setVisibility(View.VISIBLE);
                    heading.setText("Binary & Hex Inspector");
                    notice.setText(R.string.viewer_hex_truncated);
                    hexView.setText(dump.isEmpty() ? "(Empty file — 0 bytes)" : dump);
                });
            } catch (Exception e) {
                showError("Unable to inspect file: " + e.getMessage());
            }
        });
    }

    private void showError(String message) {
        mainHandler.post(() -> {
            loadingView.setVisibility(View.GONE);
            panelError.setVisibility(View.VISIBLE);
            ((TextView) findViewById(R.id.tv_viewer_error)).setText(message);
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (audioPlayer != null && audioPlayer.isPlaying()) {
            audioPlayer.pause();
            if (btnAudioPlay != null) btnAudioPlay.setImageResource(R.drawable.ic_play);
            if (equalizer != null) equalizer.setPlaying(false);
        }
        if (videoView != null && videoView.isPlaying()) {
            videoView.pause();
            if (btnVideoPlay != null) btnVideoPlay.setImageResource(R.drawable.ic_play);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        if (audioPlayer != null) {
            try { audioPlayer.release(); } catch (Exception ignored) {}
            audioPlayer = null;
        }
        if (videoView != null) {
            try { videoView.stopPlayback(); } catch (Exception ignored) {}
        }
        if (pdfRenderer != null) {
            try { pdfRenderer.close(); } catch (Exception ignored) {}
        }
        if (pdfPfd != null) {
            try { pdfPfd.close(); } catch (Exception ignored) {}
        }
        executor.shutdownNow();
    }
}
