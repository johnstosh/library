/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

/**
 * Kind of ecclesiastical permission printed in a Catholic book.
 * Stored and sent as {@code imprimi_potest}, {@code nihil_obstat},
 * {@code imprimatur}, {@code concordat}, or {@code permissu_superiorum}.
 */
public enum EcclesiasticalApprovalType {
    IMPRIMI_POTEST,
    NIHIL_OBSTAT,
    IMPRIMATUR,
    CONCORDAT,
    PERMISSU_SUPERIORUM;

    /** Stable API and database key. */
    @JsonValue
    public String getKey() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Patron-facing name, for example {@code Nihil obstat}. */
    public String getLabel() {
        return switch (this) {
            case IMPRIMI_POTEST -> "Imprimi potest";
            case NIHIL_OBSTAT -> "Nihil obstat";
            case IMPRIMATUR -> "Imprimatur";
            case CONCORDAT -> "Concordat";
            case PERMISSU_SUPERIORUM -> "Permissu superiorum";
        };
    }

    /**
     * Blank becomes null so a row can be dropped. Any other unknown token is rejected.
     */
    @JsonCreator
    public static EcclesiasticalApprovalType fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String token = value.trim();
        for (EcclesiasticalApprovalType type : values()) {
            if (type.name().equalsIgnoreCase(token) || type.getKey().equalsIgnoreCase(token)) {
                return type;
            }
        }
        throw new IllegalArgumentException(
                "Approval type must be imprimi_potest, nihil_obstat, imprimatur, concordat, or permissu_superiorum.");
    }
}
