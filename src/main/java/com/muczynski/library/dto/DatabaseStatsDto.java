/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for database statistics.
 * Returns total counts from the database for use in the Data Management page.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DatabaseStatsDto {
    private Long branchCount;
    private Long bookCount;
    private Long authorCount;
    private Long userCount;
    private Long loanCount;
    /** Raw number of favorite-list membership rows. */
    private Long favoriteCount;
    /**
     * Unique books that have at least one usable AbeBooks listing
     * ({@code priceDollars} present and no {@code lookupError}).
     */
    private Long priceCount;
    /** Catalog titles whose item type is literature, including a null type. */
    private Long literatureCount;
    /** Catalog titles whose item type is music. */
    private Long musicCount;
    /** Catalog titles whose item type is art. */
    private Long artCount;
    /**
     * Literature titles counted once for each language.
     * {@code Latin, English} adds one to Latin and one to English.
     * Names that differ only by case are one row. A blank language is {@code ""}.
     * Sorted A–Z. A blank language sorts as Unset.
     */
    private java.util.List<LanguageCount> literatureByLanguage = new java.util.ArrayList<>();
    /**
     * Music titles counted once for each language, with the same rules as
     * {@link #literatureByLanguage}.
     */
    private java.util.List<LanguageCount> musicByLanguage = new java.util.ArrayList<>();

    /** One language and how many titles include it. A blank language is unset. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LanguageCount {
        private String language;
        private long count;
    }
}
