/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.dto;

import lombok.Data;

import java.util.List;

/**
 * Adds one canonical genre to each selected title.
 */
@Data
public class AddGenreRequestDto {
    private List<Long> bookIds;
    private String genre;
}
