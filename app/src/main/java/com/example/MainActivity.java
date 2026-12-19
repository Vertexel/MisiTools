package com.example;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.ui.files.FilesFragment;
import com.example.ui.inputs.InputsFragment;
import com.example.ui.specs.SpecsFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.navigationrail.NavigationRailView;

public class MainActivity extends AppCompatActivity {

    private static final String TAG_SPECS = "tab_specs";
    private static final String TAG_INPUTS = "tab_inputs";
    private static final String TAG_FILES = "tab_files";
    private static final String KEY_ACTIVE_TAG = "active_tag";

    private String activeTag = TAG_SPECS;
    private NavigationBarView navView;
    private FrameLayout fragmentContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (savedInstanceState != null) {
            activeTag = savedInstanceState.getString(KEY_ACTIVE_TAG, TAG_SPECS);
        }

        fragmentContainer = findViewById(R.id.fragment_container);
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        NavigationRailView navRail = findViewById(R.id.navigation_rail);
        navView = bottomNav != null ? bottomNav : navRail;

        View root = findViewById(R.id.main_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            if (bottomNav != null) {
                bottomNav.setPadding(sys.left, 0, sys.right, sys.bottom);
                fragmentContainer.setPadding(sys.left, sys.top, sys.right, 0);
            } else if (navRail != null) {
                navRail.setPadding(sys.left, sys.top, 0, sys.bottom);
                fragmentContainer.setPadding(0, sys.top, sys.right, sys.bottom);
            }
            return insets;
        });

        if (bottomNav != null) {
            bottomNav.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int navHeight = b - t;
                ViewGroup.LayoutParams lp = fragmentContainer.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.bottomMargin != navHeight) {
                        mlp.bottomMargin = navHeight;
                        fragmentContainer.setLayoutParams(mlp);
                    }
                }
            });
        }

        setupNavigation();
        if (savedInstanceState == null) {
            switchTab(TAG_SPECS);
        } else {
            switchTab(activeTag);
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (TAG_FILES.equals(activeTag)) {
                    Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_FILES);
                    if (f instanceof FilesFragment && ((FilesFragment) f).handleBackPressed()) {
                        return;
                    }
                }
                if (!TAG_SPECS.equals(activeTag)) {
                    if (navView != null) {
                        navView.setSelectedItemId(R.id.nav_specs);
                    } else {
                        switchTab(TAG_SPECS);
                    }
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });
    }

    private void setupNavigation() {
        if (navView == null) return;
        navView.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_specs) {
                switchTab(TAG_SPECS);
                return true;
            } else if (id == R.id.nav_inputs) {
                switchTab(TAG_INPUTS);
                return true;
            } else if (id == R.id.nav_files) {
                switchTab(TAG_FILES);
                return true;
            }
            return false;
        });
    }

    private void switchTab(String tag) {
        activeTag = tag;
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();

        Fragment specs = fm.findFragmentByTag(TAG_SPECS);
        Fragment inputs = fm.findFragmentByTag(TAG_INPUTS);
        Fragment files = fm.findFragmentByTag(TAG_FILES);

        if (specs != null && !TAG_SPECS.equals(tag)) tx.hide(specs);
        if (inputs != null && !TAG_INPUTS.equals(tag)) tx.hide(inputs);
        if (files != null && !TAG_FILES.equals(tag)) tx.hide(files);

        Fragment target = fm.findFragmentByTag(tag);
        if (target == null) {
            if (TAG_SPECS.equals(tag)) {
                target = new SpecsFragment();
            } else if (TAG_INPUTS.equals(tag)) {
                target = new InputsFragment();
            } else {
                target = new FilesFragment();
            }
            tx.add(R.id.fragment_container, target, tag);
        } else {
            tx.show(target);
        }
        tx.commitNowAllowingStateLoss();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_ACTIVE_TAG, activeTag);
    }
}
