/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Primary media category for a catalog entry. Stored and sent as
 * {@code music}, {@code literature}, or {@code art}.
 */
public enum ItemType {
    MUSIC,
    LITERATURE,
    ART;

    /** Stable lowercase API and database key. */
    @JsonValue
    public String getKey() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static ItemType orLiterature(ItemType value) {
        return value == null ? LITERATURE : value;
    }

    /**
     * Blank becomes {@link #LITERATURE}. Any other unknown token is rejected.
     */
    @JsonCreator
    public static ItemType fromString(String value) {
        if (value == null || value.isBlank()) {
            return LITERATURE;
        }
        String token = value.trim();
        for (ItemType type : values()) {
            if (type.name().equalsIgnoreCase(token) || type.getKey().equalsIgnoreCase(token)) {
                return type;
            }
        }
        throw new IllegalArgumentException("itemType must be music, literature, or art");
    }

    /** Filter tokens. Blank and unknown values are ignored. */
    public static ItemType tryParseFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String token = value.trim();
        for (ItemType type : values()) {
            if (type.name().equalsIgnoreCase(token) || type.getKey().equalsIgnoreCase(token)) {
                return type;
            }
        }
        return null;
    }

    /**
     * Comma-separated filter tokens. Blank and unknown tokens are ignored.
     * Duplicates are dropped. An empty result means every item type.
     */
    public static java.util.List<ItemType> parseFilterValues(String raw) {
        if (raw == null || raw.isBlank()) {
            return java.util.List.of();
        }
        java.util.List<ItemType> selected = new java.util.ArrayList<>();
        for (String part : raw.split(",")) {
            ItemType value = tryParseFilter(part);
            if (value != null && !selected.contains(value)) {
                selected.add(value);
            }
        }
        return selected;
    }
}
