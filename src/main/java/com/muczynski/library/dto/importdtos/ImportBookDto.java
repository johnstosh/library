/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.dto.importdtos;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.EcclesiasticalApproval;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.MainCharacterSex;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.domain.RejectedHolding;
import com.muczynski.library.domain.RejectedUrl;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.MonthDay;
import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ImportBookDto {
    private String title;
    /**
     * {@code music}, {@code literature}, or {@code art}. Omitted on a legacy dump.
     * Import then leaves the stored value, or literature when the row has none.
     */
    private ItemType itemType;
    /**
     * Free-form language. Omitted when blank. A missing field leaves the stored value.
     */
    private String language;
    /**
     * Other wordings of this same work. Omitted when empty.
     */
    private List<String> alternateTitles;
    /**
     * Names besides {@link #authorName}. Omitted when empty.
     * A missing field leaves the stored list. An empty list clears it.
     */
    private List<String> additionalAuthors;
    /** Omitted when empty. A missing field leaves the stored list. An empty list clears it. */
    private List<String> liturgicalSeason;
    private List<String> feastDay;
    private List<String> massPart;
    private List<String> chantModeMeter;
    private List<String> metricalIndex;
    private List<String> tuneCopyrightStatus;
    private List<String> lyricsCopyrightStatus;
    private List<String> scoreFormatsAndNotation;
    private List<String> satb;
    /**
     * Ecclesiastical permissions. Omitted when empty.
     * A missing field leaves the stored list. An empty list clears it.
     * Each date is {@code YYYY} or {@code YYYY-MM-DD}.
     */
    private List<EcclesiasticalApproval> ecclesiasticalApprovals;
    /**
     * Legacy dumps stored one alternate title under this name.
     * Import combines it with {@link #alternateTitles}. Export leaves it unset.
     */
    private String alternateTitle;
    private Integer publicationYear;
    private String publisher;
    private String plotSummary;
    /**
     * Incipit. Omitted when blank. Import writes the field, so a missing value clears it.
     * Spelling, capitalization, and punctuation are kept.
     */
    private String incipit;
    /**
     * Where {@link #incipit} was taken from when it is not the opening of Chapter 1.
     * Omitted when blank. A missing value clears the stored location.
     */
    private String firstLineLocation;
    /**
     * Explicit, the last line of the last chapter. Omitted when blank.
     * Import writes the field, so a missing value clears it.
     */
    private String explicit;
    private String relatedWorks;
    /** Month and day only ({@code --MM-DD}). The earliest date when there is a choice. */
    private MonthDay relatedFeastDay;
    /** Omitted when blank. Empty when the feast has only one date. */
    private String relatedFeastDayExplanation;
    /** {@code MALE} or {@code FEMALE}. Omitted when blank. */
    private MainCharacterSex mainCharacterSex;
    private String detailedDescription;
    private String grokipediaUrl;
    /** Omitted when empty. A missing field leaves the stored list unchanged. An empty list clears it. */
    private List<RejectedUrl> invalidGrokipediaUrls;
    private String freeTextUrl;
    private List<RejectedUrl> invalidFreeTextUrls;
    private List<RejectedUrl> invalidFreeAudioUrls;
    private List<RejectedHolding> invalidHoldings;
    /** When a free-text search last finished. Import writes this only when it is present. */
    private LocalDateTime freeTextLastSearched;
    private LocalDateTime dateAddedToLibrary;
    private LocalDateTime lastModified;
    private BookStatus status;
    private String locNumber;
    /**
     * True if this book is an electronic resource (e-book, online resource, etc.).
     * Only present in JSON when true; absence means false (the default).
     */
    private Boolean electronicResource;
    private String statusReason;
    /**
     * Tags for categorizing the book (e.g., fiction, fantasy, theology).
     * Omitted from JSON when empty (NON_EMPTY); absence means no tags.
     */
    private List<String> tagsList;
    private String libraryName;

    // New format: author reference by name only
    private String authorName;

    // Old format (deprecated): embedded author object for backward compatibility during import
    // Export uses authorName only; this field is only read during import
    private ImportAuthorDto author;

    // YDL availability fields (exported for diagnostics; persisted on import when present)
    private Boolean ydlAudioAvailable;
    private Boolean ydlPaperAvailable;
    private Boolean ydlEbookAvailable;
    private LocalDateTime ydlLastChecked;
    private String ydlLookupError;

    // EMU availability fields (exported for diagnostics; persisted on import when present)
    private Boolean emuAudioAvailable;
    private Boolean emuPaperAvailable;
    private Boolean emuEbookAvailable;
    private LocalDateTime emuLastChecked;
    private String emuLookupError;

    // ACLA availability fields (exported for diagnostics; persisted on import when present)
    private Boolean aclaAudioAvailable;
    private Boolean aclaPaperAvailable;
    private Boolean aclaEbookAvailable;
    private LocalDateTime aclaLastChecked;
    private String aclaLookupError;

    // WCC availability fields (exported for diagnostics; persisted on import when present)
    // WCC availability fields (exported for diagnostics; persisted on import when present)
    private Boolean wccAudioAvailable;
    private Boolean wccPaperAvailable;
    private Boolean wccEbookAvailable;
    private LocalDateTime wccLastChecked;
    private String wccLookupError;
    // MSU availability fields (exported for diagnostics; persisted on import when present)
    private Boolean msuAudioAvailable;
    private Boolean msuPaperAvailable;
    private Boolean msuEbookAvailable;
    private LocalDateTime msuLastChecked;
    private String msuLookupError;

    /**
     * Reading difficulty level (stored as enum key: children, accessible, moderate, demanding,
     * advanced, or unset for legacy). Round-trips in JSON export/import like YDL/EMU/ACLA/WCC fields.
     */
    private ReadingDifficulty readingDifficulty;
    /**
     * Physical binding of this catalog copy. Omitted on legacy exports;
     * import treats absence as {@link BookCoverType#UNKNOWN}.
     */
    private BookCoverType binding;
    /** Nullable for legacy books; when present, must be 0 through 10 inclusive. */
    private Integer desireToPurchase;
}
