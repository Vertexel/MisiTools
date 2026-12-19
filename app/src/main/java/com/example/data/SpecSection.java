package com.example.data;

import androidx.annotation.DrawableRes;

import java.util.List;

public class SpecSection {
    public final String title;
    public final String summary;
    @DrawableRes
    public final int iconRes;
    public final List<SpecItem> items;
    public boolean expanded;

    public SpecSection(String title, String summary, @DrawableRes int iconRes,
                       List<SpecItem> items, boolean expanded) {
        this.title = title;
        this.summary = summary;
        this.iconRes = iconRes;
        this.items = items;
        this.expanded = expanded;
    }
}
