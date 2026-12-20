/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import java.util.ArrayList;
import java.util.List;

/** Trimmed string lists stored on a catalog entry. */
public final class CatalogTextLists {

    private CatalogTextLists() {
    }

    /**
     * Trim each entry, drop blanks, and keep the first copy of an exact repeat.
     * Null when nothing remains.
     */
    public static List<String> normalize(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        List<String> kept = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (trimmed.isEmpty() || kept.contains(trimmed)) {
                continue;
            }
            kept.add(trimmed);
        }
        return kept.isEmpty() ? null : kept;
    }

    /** A detached copy, or null when the stored list is missing or empty. */
    public static List<String> copy(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return new ArrayList<>(values);
    }
}
