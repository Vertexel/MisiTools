package com.example.data;

public class SpecItem {
    public final String label;
    public final String value;

    public SpecItem(String label, String value) {
        this.label = label;
        this.value = value != null && !value.trim().isEmpty() ? value : "Unavailable";
    }
}
