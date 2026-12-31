/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.dto;

import com.muczynski.library.domain.EcclesiasticalApproval;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * What the first-and-last-line carousel stored for one title.
 * A field the model could not find is null, and that catalog field is left blank.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookLinesLookupResultDto {
    private Long bookId;
    private String title;
    private boolean success;
    private String errorMessage;
    private String incipit;
    private String firstLineLocation;
    private String explicit;
    private Integer chapterCount;
    private String explicitLocation;
    private List<EcclesiasticalApproval> ecclesiasticalApprovals;
    /** Present when the title was saved, including when a missing value cleared a field. */
    private BookDto updatedBook;
}
