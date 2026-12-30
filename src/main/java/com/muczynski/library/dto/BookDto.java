/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.dto;

import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.EcclesiasticalApproval;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.MainCharacterSex;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.domain.RejectedHolding;
import com.muczynski.library.domain.RejectedUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.MonthDay;
import java.util.List;

@Data
public class BookDto {
    private Long id;

    @NotBlank(message = "Title is required")
    private String title;

    /** {@code music}, {@code literature}, or {@code art}. Null on input means literature. */
    private ItemType itemType;

    /**
     * Free-form language, for example {@code Latin} or {@code Latin, English}.
     * Blank means unset.
     */
    private String language;

    private List<String> alternateTitles;

    /** Names besides the representative author. Not foreign keys. */
    private List<String> additionalAuthors;

    private List<String> liturgicalSeason;
    private List<String> feastDay;
    private List<String> massPart;
    private List<String> chantModeMeter;
    private List<String> metricalIndex;
    private List<String> tuneCopyrightStatus;
    private List<String> lyricsCopyrightStatus;
    private List<String> scoreFormatsAndNotation;
    /** Vocal parts: Soprano, Alto, Tenor, Bass. */
    private List<String> satb;

    /**
     * Ecclesiastical permissions printed in this title. Empty when none are recorded.
     * Each date is {@code YYYY} or {@code YYYY-MM-DD}.
     */
    private List<EcclesiasticalApproval> ecclesiasticalApprovals;

    private Integer publicationYear;
    private String publisher;
    private String plotSummary;

    /**
     * Incipit. The first sentence of the work, from the first chapter.
     * Skip an editor's preface, a table of contents, epigraphs, and an introduction.
     * Do not skip a prologue. Spelling, capitalization, and punctuation are kept.
     */
    private String incipit;

    /**
     * Where {@code incipit} was taken from when it is not the opening of Chapter 1.
     * Null when the line opens Chapter 1.
     */
    private String firstLineLocation;

    /**
     * Explicit. The last line of the last chapter.
     * Spelling, capitalization, and punctuation are kept.
     */
    private String explicit;

    private String relatedWorks;
    /**
     * Yearless month and day ({@code --MM-DD}, for example {@code --08-11}).
     * Null when the book is not tied to a feast. The sentinel year is not serialized.
     */
    private MonthDay relatedFeastDay;
    /** Empty when the feast has only one date. */
    private String relatedFeastDayExplanation;
    /** {@code MALE} or {@code FEMALE}. Null when unknown, mixed, or not one story. */
    private MainCharacterSex mainCharacterSex;
    private String detailedDescription;
    private String grokipediaUrl;
    /** Rejected Grokipedia pages. Empty when none have been rejected. */
    private List<RejectedUrl> invalidGrokipediaUrls;
    private String freeTextUrl;
    /** Rejected free-text URLs. Empty when none have been rejected. */
    private List<RejectedUrl> invalidFreeTextUrls;
    /** Rejected LibriVox URLs. Empty when none have been rejected. */
    private List<RejectedUrl> invalidFreeAudioUrls;
    /** Catalog records that were checked and found wrong. */
    private List<RejectedHolding> invalidHoldings;
    /** When a free-text search last finished. Null means never searched. */
    private LocalDateTime freeTextLastSearched;
    private LocalDateTime dateAddedToLibrary;
    private LocalDateTime lastModified;
    private BookStatus status;

    private Long authorId;  // Nullable - can be set during AI processing

    private String author; // Author name for display purposes

    /** Author's Grokipedia URL, copied from the related Author for display on book pages. */
    private String authorGrokipediaUrl;

    private Long libraryId;
    private String library; // Library name for display purposes
    private Long firstPhotoId;
    private String firstPhotoChecksum;
    private Long loanCount;
    private String locNumber;
    private Boolean electronicResource;
    private String statusReason;

    private Boolean ydlAudioAvailable;
    private Boolean ydlPaperAvailable;
    private Boolean ydlEbookAvailable;
    private LocalDateTime ydlLastChecked;
    private String ydlLookupError;

    private Boolean emuAudioAvailable;
    private Boolean emuPaperAvailable;
    private Boolean emuEbookAvailable;
    private LocalDateTime emuLastChecked;
    private String emuLookupError;

    private Boolean aclaAudioAvailable;
    private Boolean aclaPaperAvailable;
    private Boolean aclaEbookAvailable;
    private LocalDateTime aclaLastChecked;
    private String aclaLookupError;

    private Boolean wccAudioAvailable;
    private Boolean wccPaperAvailable;
    private Boolean wccEbookAvailable;
    private LocalDateTime wccLastChecked;
    private String wccLookupError;
    private Boolean msuAudioAvailable;
    private Boolean msuPaperAvailable;
    private Boolean msuEbookAvailable;
    private LocalDateTime msuLastChecked;
    private String msuLookupError;

    /**
     * Reading difficulty level. Uses enum keys in JSON (children, accessible, etc.).
     * Frontend displays short patron-facing labels.
     */
    private ReadingDifficulty readingDifficulty;

    /**
     * Physical binding of this catalog copy ({@code HARDCOVER}, {@code SOFTCOVER},
     * {@code LIBRARY_BINDING}, {@code OTHER}, {@code UNKNOWN}).
     */
    private BookCoverType binding;
    /** Nullable for legacy books; when present, must be 0 through 10 inclusive. */
    @Min(0)
    @Max(10)
    private Integer desireToPurchase;

    /**
     * List of tags for categorizing the book.
     * Tags should be lowercase with only letters, numbers, and dashes.
     */
    private List<String> tagsList;
}
