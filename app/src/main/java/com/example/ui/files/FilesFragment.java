package com.example.ui.files;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.R;
import com.example.data.FileCategory;
import com.example.data.StorageEntry;
import com.example.data.StorageRepository;
import com.example.ui.viewer.FileInfoSheet;
import com.example.ui.viewer.FileViewerActivity;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FilesFragment extends Fragment {

    private enum SortMode { NAME, SIZE, DATE, TYPE }

    private static class DirFrame {
        final Uri uri;
        final File localDir;
        final String displayPath;

        DirFrame(Uri uri, File localDir, String displayPath) {
            this.uri = uri;
            this.localDir = localDir;
            this.displayPath = displayPath;
        }
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Deque<DirFrame> backStack = new ArrayDeque<>();
    private List<StorageEntry> rawEntries = new ArrayList<>();

    private FileListAdapter adapter;
    private boolean gridMode = false;
    private SortMode sortMode = SortMode.NAME;
    private boolean sortAsc = true;
    private FileCategory filterCategory = null;
    private String searchQuery = "";

    private View browserControls, connectContainer, emptyState;
    private SwipeRefreshLayout swipeFiles;
    private RecyclerView recyclerFiles;
    private TextView tvCurrentPath, tvEmptyFiles;
    private ImageButton btnToggleView, btnParentFolder;
    private CircularProgressIndicator progressFiles;

    private ActivityResultLauncher<Intent> folderPickerLauncher;
    private ActivityResultLauncher<Intent> singleFileLauncher;
    private ActivityResultLauncher<PickVisualMediaRequest> photoPickerLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        folderPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri treeUri = result.getData().getData();
                        if (treeUri != null) {
                            int flags = result.getData().getFlags()
                                    & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                            try {
                                requireContext().getContentResolver().takePersistableUriPermission(
                                        treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            } catch (Exception ignored) {
                                try {
                                    requireContext().getContentResolver().takePersistableUriPermission(treeUri, flags);
                                } catch (Exception ignored2) {}
                            }
                            StorageRepository.saveTreeUri(requireContext(), treeUri);
                            backStack.clear();
                            backStack.push(new DirFrame(treeUri, null, StorageRepository.formatUriToDisplayPath(treeUri)));
                            showBrowserAndLoad();
                        }
                    }
                });

        singleFileLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            StorageEntry entry = StorageRepository.resolveSingleUriMeta(requireContext(), uri);
                            FileViewerActivity.launch(requireContext(), entry);
                        }
                    }
                });

        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(), uri -> {
                    if (uri != null && isAdded()) {
                        StorageEntry entry = StorageRepository.resolveSingleUriMeta(requireContext(), uri);
                        FileViewerActivity.launch(requireContext(), entry);
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_files, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        browserControls = view.findViewById(R.id.browser_controls);
        connectContainer = view.findViewById(R.id.connect_storage_container);
        emptyState = view.findViewById(R.id.empty_files_state);
        swipeFiles = view.findViewById(R.id.swipe_files);
        recyclerFiles = view.findViewById(R.id.recycler_files);
        tvCurrentPath = view.findViewById(R.id.tv_current_path);
        tvEmptyFiles = view.findViewById(R.id.tv_empty_files);
        btnToggleView = view.findViewById(R.id.btn_toggle_view);
        btnParentFolder = view.findViewById(R.id.btn_parent_folder);
        progressFiles = view.findViewById(R.id.progress_files);

        adapter = new FileListAdapter(new FileListAdapter.OnFileClickListener() {
            @Override
            public void onFileClick(StorageEntry entry) {
                if (entry.isDirectory) {
                    if (entry.isLocalFile) {
                        File next = new File(entry.displayPath);
                        backStack.push(new DirFrame(entry.uri, next, next.getAbsolutePath()));
                    } else {
                        backStack.push(new DirFrame(entry.uri, null, entry.displayPath));
                    }
                    loadCurrentDir();
                } else {
                    FileViewerActivity.launch(requireContext(), entry);
                }
            }

            @Override
            public void onFileInfoClick(StorageEntry entry) {
                FileInfoSheet.show(getParentFragmentManager(), entry);
            }
        });

        recyclerFiles.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerFiles.setAdapter(adapter);

        view.findViewById(R.id.btn_connect_storage).setOnClickListener(v -> launchFolderPicker());
        view.findViewById(R.id.btn_change_folder).setOnClickListener(v -> launchFolderPicker());
        view.findViewById(R.id.btn_pick_single_file).setOnClickListener(v -> launchSingleFilePicker());
        view.findViewById(R.id.btn_pick_media).setOnClickListener(v ->
                photoPickerLauncher.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo.INSTANCE)
                        .build()));

        view.findViewById(R.id.btn_sort_files).setOnClickListener(this::showSortMenu);
        btnToggleView.setOnClickListener(v -> toggleGridMode());
        btnParentFolder.setOnClickListener(v -> navigateUp());
        swipeFiles.setOnRefreshListener(this::loadCurrentDir);

        TextInputEditText etSearch = view.findViewById(R.id.et_file_search);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.US) : "";
                applyFilterAndSort();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        ChipGroup chipGroup = view.findViewById(R.id.chip_group_filter);
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                filterCategory = null;
            } else {
                int id = checkedIds.get(0);
                if (id == R.id.chip_code) filterCategory = FileCategory.CODE;
                else if (id == R.id.chip_images) filterCategory = FileCategory.IMAGE;
                else if (id == R.id.chip_video) filterCategory = FileCategory.VIDEO;
                else if (id == R.id.chip_audio) filterCategory = FileCategory.AUDIO;
                else if (id == R.id.chip_docs) filterCategory = FileCategory.DOC;
                else if (id == R.id.chip_other) filterCategory = FileCategory.OTHER;
                else filterCategory = null;
            }
            applyFilterAndSort();
        });

        initializeRootIfAvailable();
    }

    private void initializeRootIfAvailable() {
        Uri saved = StorageRepository.getSavedTreeUri(requireContext());
        if (saved != null) {
            backStack.clear();
            backStack.push(new DirFrame(saved, null, StorageRepository.formatUriToDisplayPath(saved)));
            showBrowserAndLoad();
        } else if (StorageRepository.canListDefaultExternalDirectly()) {
            File ext = Environment.getExternalStorageDirectory();
            backStack.clear();
            backStack.push(new DirFrame(Uri.fromFile(ext), ext, ext.getAbsolutePath()));
            showBrowserAndLoad();
        } else {
            connectContainer.setVisibility(View.VISIBLE);
            browserControls.setVisibility(View.GONE);
            swipeFiles.setVisibility(View.GONE);
            emptyState.setVisibility(View.GONE);
        }
    }

    private void showBrowserAndLoad() {
        connectContainer.setVisibility(View.GONE);
        browserControls.setVisibility(View.VISIBLE);
        swipeFiles.setVisibility(View.VISIBLE);
        loadCurrentDir();
    }

    private void loadCurrentDir() {
        DirFrame frame = backStack.peek();
        if (frame == null) return;
        tvCurrentPath.setText(frame.displayPath);
        btnParentFolder.setEnabled(backStack.size() > 1);
        btnParentFolder.setAlpha(backStack.size() > 1 ? 1f : 0.35f);

        if (!swipeFiles.isRefreshing()) {
            progressFiles.setVisibility(View.VISIBLE);
        }
        Context appCtx = requireContext().getApplicationContext();
        executor.execute(() -> {
            List<StorageEntry> entries = frame.localDir != null
                    ? StorageRepository.listLocalDirectory(frame.localDir)
                    : StorageRepository.listSafDirectory(appCtx, frame.uri);
            mainHandler.post(() -> {
                if (!isAdded()) return;
                rawEntries = entries;
                progressFiles.setVisibility(View.GONE);
                swipeFiles.setRefreshing(false);
                applyFilterAndSort();
            });
        });
    }

    private void applyFilterAndSort() {
        List<StorageEntry> filtered = new ArrayList<>();
        for (StorageEntry e : rawEntries) {
            if (!searchQuery.isEmpty() && !e.name.toLowerCase(Locale.US).contains(searchQuery)) {
                continue;
            }
            if (filterCategory != null) {
                if (e.isDirectory) continue;
                if (filterCategory == FileCategory.OTHER) {
                    if (e.category != FileCategory.OTHER && e.category != FileCategory.ARCHIVE) continue;
                } else if (e.category != filterCategory) {
                    continue;
                }
            }
            filtered.add(e);
        }

        Comparator<StorageEntry> cmp;
        switch (sortMode) {
            case SIZE:
                cmp = Comparator.comparingLong(e -> e.size);
                break;
            case DATE:
                cmp = Comparator.comparingLong(e -> e.lastModified);
                break;
            case TYPE:
                cmp = Comparator.comparing(e -> FileCategory.getExtension(e.name));
                break;
            case NAME:
            default:
                cmp = (a, b) -> a.name.compareToIgnoreCase(b.name);
                break;
        }
        if (!sortAsc) cmp = cmp.reversed();

        Comparator<StorageEntry> finalCmp = cmp;
        filtered.sort((a, b) -> {
            if (a.isDirectory != b.isDirectory) return a.isDirectory ? -1 : 1;
            return finalCmp.compare(a, b);
        });

        adapter.submitList(filtered);
        if (filtered.isEmpty() && !rawEntries.isEmpty()) {
            tvEmptyFiles.setText(R.string.files_empty_filter);
            emptyState.setVisibility(View.VISIBLE);
        } else if (filtered.isEmpty()) {
            tvEmptyFiles.setText(R.string.files_empty_folder);
            emptyState.setVisibility(View.VISIBLE);
        } else {
            emptyState.setVisibility(View.GONE);
        }
    }

    private void toggleGridMode() {
        gridMode = !gridMode;
        if (gridMode) {
            int span = getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
            recyclerFiles.setLayoutManager(new GridLayoutManager(requireContext(), span));
            btnToggleView.setImageResource(R.drawable.ic_list);
        } else {
            recyclerFiles.setLayoutManager(new LinearLayoutManager(requireContext()));
            btnToggleView.setImageResource(R.drawable.ic_grid);
        }
        adapter.setGridMode(gridMode);
    }

    private void showSortMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, "Name");
        menu.getMenu().add(0, 2, 1, "Size");
        menu.getMenu().add(0, 3, 2, "Date modified");
        menu.getMenu().add(0, 4, 3, "File extension");
        menu.getMenu().add(0, 5, 4, sortAsc ? "Order: Ascending (flip)" : "Order: Descending (flip)");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: sortMode = SortMode.NAME; break;
                case 2: sortMode = SortMode.SIZE; break;
                case 3: sortMode = SortMode.DATE; break;
                case 4: sortMode = SortMode.TYPE; break;
                case 5: sortAsc = !sortAsc; break;
                default: return false;
            }
            applyFilterAndSort();
            return true;
        });
        menu.show();
    }

    private void launchFolderPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, StorageRepository.getInitialExternalStorageUri());
        }
        try {
            folderPickerLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(requireContext(), "No folder picker available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchSingleFilePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            singleFileLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(requireContext(), "No file picker available", Toast.LENGTH_SHORT).show();
        }
    }

    public boolean navigateUp() {
        if (backStack.size() > 1) {
            backStack.pop();
            loadCurrentDir();
            return true;
        }
        return false;
    }

    public boolean handleBackPressed() {
        return navigateUp();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (adapter != null) adapter.shutdown();
        executor.shutdownNow();
    }
}
