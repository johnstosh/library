/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * How many selected titles gained the genre, already had it, or were missing.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddGenreResultDto {
    /** Canonical genre slug that was applied. */
    private String genre;
    private int addedCount;
    private int alreadyHadCount;
    private int missingCount;
}
