/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.BookStatusFilter;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.dto.AuthorSummaryDto;
import com.muczynski.library.dto.BookSummaryDto;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.CatalogCriteria;
import com.muczynski.library.util.CanonicalAuthorName;
import com.muczynski.library.util.ChicagoTitleCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Server-side catalog filters for the Books, Prices, and Authors pages.
 * Search already filters in the database. These list pages used to download
 * every summary and filter in the browser (issue #358, first half).
 */
@Service
public class CatalogFilterService {

    /**
     * A field is proper at this many characters after trim. The chip applies
     * the same threshold in SQL ({@code length(trim(column))}).
     */
    public static final int PROPER_TEXT_MIN_CHARS = 400;

    /**
     * Characters stripped from both ends when measuring {@code detailedDescription}.
     * This is the set {@link String#trim()} removes, except NUL. A JDBC string
     * cannot carry NUL, and PostgreSQL {@code btrim} treats the value as a set.
     */
    public static final String DESCRIPTION_TRIM_CHARS = descriptionTrimChars();

    private static String descriptionTrimChars() {
        char[] chars = new char[0x20];
        for (int i = 0; i < chars.length; i++) {
            chars[i] = (char) (i + 1);
        }
        return new String(chars);
    }

    private static final int DEFAULT_PRICE_OLDER_DAYS = 90;
    /** Days when a library is selected and the request omits a positive count. */
    public static final int DEFAULT_LIBRARY_CHECKED_OLDER_DAYS = 90;
    /**
     * Prefix written by {@link com.muczynski.library.util.LookupErrorMessages}.
     * Not-held and not-ready messages do not use it.
     */
    public static final String LIBRARY_LOOKUP_ERROR_PREFIX = "Error:";
    private static final Set<String> LIBRARY_CHECKED_OLDER_CODES = Set.of("YDL", "EMU", "ACLA", "WCC", "MSU");
    private static final int ID_CHUNK = 500;
    private static final LocalDateTime UNMATCHABLE_MOST_RECENT_CUTOFF = LocalDateTime.of(9999, 12, 31, 0, 0);

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private CatalogCriteria catalogCriteria;

    @Autowired
    private FavoriteService favoriteService;

    /**
     * True when a field is missing or shorter than {@link #PROPER_TEXT_MIN_CHARS}
     * after trim. A book fails the "without proper plot or description" filter
     * only when both fields are proper.
     */
    static boolean isProperText(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        return !trimmed.isEmpty() && trimmed.length() >= PROPER_TEXT_MIN_CHARS;
    }

    static boolean lacksProperPlotOrDescription(String plot, String description) {
        return !(isProperText(plot) && isProperText(description));
    }

    @Transactional(readOnly = true)
    public List<BookSummaryDto> bookSummaries(BookCatalogFilter filter, Long userId, boolean includeRequested) {
        filter.query = filter.query == null ? "" : filter.query.trim();
        if (filter.mostRecent) {
            LocalDateTime max = bookRepository.findMaxDateAddedToLibrary();
            filter.mostRecentCutoff = max != null
                    ? max.toLocalDate().minusDays(1).atStartOfDay()
                    : UNMATCHABLE_MOST_RECENT_CUTOFF;
            List<Long> tempIds = bookRepository.findBookIdsWithTemporaryTitles();
            filter.mostRecentTempTitleIds = tempIds == null ? List.of() : tempIds;
        }
        if (userId != null && filter.favoriteLists != null && !filter.favoriteLists.isEmpty()) {
            List<Long> resolved = favoriteService.resolveIds(userId, filter.favoriteLists).bookIds();
            if (resolved != null && !resolved.isEmpty()) {
                filter.favoriteBooks = true;
                filter.favoriteBookIds = resolved;
            }
        }
        int days = filter.priceOlderDays > 0 ? filter.priceOlderDays : DEFAULT_PRICE_OLDER_DAYS;
        filter.priceOlderCutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(days);
        applyLibraryCheckedOlder(filter);
        applyFreeTextSearchedOlder(filter);
        applyLibraryLookupError(filter);
        filter.hideRequested = !includeRequested;

        List<BookRepository.DatedBookSummaryProjection> rows = catalogCriteria.bookSummaries(filter);

        if ((filter.titleNotChicago || filter.authorNotCanonical) && !rows.isEmpty()) {
            Set<Long> keep = namingIdsToKeep(
                    rows.stream().map(BookRepository.BookSummaryProjection::getId).toList(),
                    filter.titleNotChicago,
                    filter.authorNotCanonical);
            rows = rows.stream().filter(row -> keep.contains(row.getId())).toList();
        }
        return rows.stream().map(this::toBookSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<AuthorSummaryDto> authorSummaries(AuthorCatalogFilter filter, Long userId) {
        filter.query = filter.query == null ? "" : filter.query.trim();
        if (userId != null && filter.favoriteLists != null && !filter.favoriteLists.isEmpty()) {
            List<Long> resolved = favoriteService.resolveIds(userId, filter.favoriteLists).authorIds();
            if (resolved != null && !resolved.isEmpty()) {
                filter.favorites = true;
                filter.favoriteAuthorIds = resolved;
            }
        }
        if (filter.mostRecent) {
            filter.mostRecentAuthorIds = mostRecentAuthorIds();
        }

        List<AuthorRepository.NamedAuthorSummaryProjection> rows = catalogCriteria.authorSummaries(filter);
        if (filter.notCanonical) {
            rows = rows.stream()
                    .filter(row -> CanonicalAuthorName.needsWork(row.getName()))
                    .toList();
        }
        return rows.stream().map(this::toAuthorSummary).toList();
    }

    private List<Long> mostRecentAuthorIds() {
        LocalDateTime max = bookRepository.findMaxDateAddedToLibrary();
        if (max == null) {
            return List.of();
        }
        LocalDateTime start = max.toLocalDate().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        List<Long> ids = bookRepository.findAuthorIdsAddedBetween(start, end);
        return ids == null ? List.of() : ids;
    }

    /**
     * Keeps books whose title or author fails the naming rules. When both
     * chips are on, a book must fail both (the chips AND together).
     */
    private Set<Long> namingIdsToKeep(List<Long> ids, boolean titleNotChicago, boolean authorNotCanonical) {
        Set<Long> keep = new HashSet<>();
        for (int offset = 0; offset < ids.size(); offset += ID_CHUNK) {
            List<Long> chunk = ids.subList(offset, Math.min(offset + ID_CHUNK, ids.size()));
            for (Object[] row : bookRepository.findTitleAndAuthorByIds(chunk)) {
                Long id = ((Number) row[0]).longValue();
                String title = row[1] == null ? null : row[1].toString();
                String author = row[2] == null ? null : row[2].toString();
                boolean titleBad = titleNotChicago && ChicagoTitleCase.needsWork(title);
                boolean authorBad = authorNotCanonical && CanonicalAuthorName.needsWork(author);
                if (titleNotChicago && authorNotCanonical) {
                    if (titleBad && authorBad) {
                        keep.add(id);
                    }
                } else if (titleBad || authorBad) {
                    keep.add(id);
                }
            }
        }
        return keep;
    }

    /**
     * YDL, EMU, ACLA, WCC, or MSU. Blank and anything else mean the filter is off.
     */
    public static String libraryCheckedOlderCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String code = raw.trim().toUpperCase(Locale.ROOT);
        return LIBRARY_CHECKED_OLDER_CODES.contains(code) ? code : null;
    }

    /**
     * Keeps a known library and sets the UTC cutoff. A null last-checked time
     * matches, because a title that was never looked up is older than any
     * cutoff. Not-held and lookup-error rows match when that timestamp is
     * strictly older than the cutoff.
     */
    public static void applyLibraryCheckedOlder(BookCatalogFilter filter) {
        String code = libraryCheckedOlderCode(filter.libraryCheckedOlder);
        filter.libraryCheckedOlder = code;
        if (code == null) {
            filter.libraryCheckedOlderCutoff = null;
            return;
        }
        int days = filter.libraryCheckedOlderDays > 0
                ? filter.libraryCheckedOlderDays
                : DEFAULT_LIBRARY_CHECKED_OLDER_DAYS;
        filter.libraryCheckedOlderDays = days;
        filter.libraryCheckedOlderCutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(days);
    }

    /**
     * Keeps a known library. A null or unknown code turns the lookup-error
     * filter off. Matching rows are those whose message starts with
     * {@link #LIBRARY_LOOKUP_ERROR_PREFIX}.
     */
    /**
     * Days of 0 or less turns the filter off. A positive day count sets the UTC
     * cutoff. A null last search matches. A stored search matches only when it
     * is strictly older than the cutoff.
     */
    public static void applyFreeTextSearchedOlder(BookCatalogFilter filter) {
        if (filter.freeTextSearchedOlderDays <= 0) {
            filter.freeTextSearchedOlderCutoff = null;
            return;
        }
        filter.freeTextSearchedOlderCutoff = LocalDateTime.now(ZoneOffset.UTC)
                .minusDays(filter.freeTextSearchedOlderDays);
    }

    public static void applyLibraryLookupError(BookCatalogFilter filter) {
        filter.libraryLookupError = libraryCheckedOlderCode(filter.libraryLookupError);
    }

    private BookSummaryDto toBookSummary(BookRepository.DatedBookSummaryProjection projection) {
        BookSummaryDto dto = new BookSummaryDto();
        dto.setId(projection.getId());
        dto.setLastModified(projection.getLastModified());
        dto.setDateAddedToLibrary(projection.getDateAddedToLibrary());
        return dto;
    }

    private AuthorSummaryDto toAuthorSummary(AuthorRepository.NamedAuthorSummaryProjection projection) {
        AuthorSummaryDto dto = new AuthorSummaryDto();
        dto.setId(projection.getId());
        dto.setLastModified(projection.getLastModified());
        dto.setName(projection.getName());
        return dto;
    }

    /** Parsed Books/Prices catalog filter. Empty lists mean "no constraint". */
    public static final class BookCatalogFilter {
        public String query = "";
        public boolean freeText;
        public boolean audio;
        public boolean mostRecent;
        public boolean withoutGrokipedia;
        public boolean withGrokipedia;
        public boolean withoutGenres;
        public boolean withoutFreeTextUrls;
        /**
         * No stored ecclesiastical approvals. A null, JSON null, or empty array matches.
         * Combined with the other chips by AND.
         */
        public boolean noEcclesiasticalApprovals;
        /** Null, empty, or whitespace-only incipit. First-line location is not consulted. */
        public boolean noIncipit;
        /** Null, empty, or whitespace-only explicit. */
        public boolean noExplicit;
        public boolean withoutProperPlotOrDescription;
        /**
         * Inclusive lower bound on the trimmed {@code detailedDescription}.
         * Null means no minimum. A null or blank description counts as 0.
         * The plot is not measured. Search leaves this null.
         */
        public Integer descriptionMinChars;
        /** Inclusive upper bound. Null means no maximum. Same rules as {@link #descriptionMinChars}. */
        public Integer descriptionMaxChars;
        public boolean titleNotChicago;
        public boolean authorNotCanonical;
        public boolean ydlAudio;
        public boolean ydlBook;
        public boolean ydlEbook;
        public boolean emuAudio;
        public boolean emuBook;
        public boolean emuEbook;
        public boolean aclaAudio;
        public boolean aclaBook;
        public boolean aclaEbook;
        /** Within one library the three format chips OR. Null counts as not held. */
        public boolean withoutYdlAudio;
        public boolean withoutYdlBook;
        public boolean withoutYdlEbook;
        public boolean withoutEmuAudio;
        public boolean withoutEmuBook;
        public boolean withoutEmuEbook;
        public boolean withoutAclaAudio;
        public boolean withoutAclaBook;
        public boolean withoutAclaEbook;
        public boolean wccAudio;
        public boolean wccBook;
        public boolean wccEbook;
        public boolean withoutWccAudio;
        public boolean withoutWccBook;
        public boolean withoutWccEbook;
        public boolean msuAudio;
        public boolean msuBook;
        public boolean msuEbook;
        public boolean withoutMsuAudio;
        public boolean withoutMsuBook;
        public boolean withoutMsuEbook;
        public boolean withPrices;
        public boolean noPrices;
        public boolean priceOlder;
        public boolean lookupErrors;
        public int priceOlderDays = DEFAULT_PRICE_OLDER_DAYS;
        /**
         * YDL, EMU, ACLA, WCC, or MSU. Null means the library-data age filter is off.
         * A missing last check matches. A stored check matches when it is older
         * than the cutoff, including not-held and lookup errors.
         */
        public String libraryCheckedOlder;
        public int libraryCheckedOlderDays = DEFAULT_LIBRARY_CHECKED_OLDER_DAYS;
        /**
         * Books page only. 0 means off. A positive count matches a null
         * {@code freeTextLastSearched} or a time strictly older than the cutoff.
         */
        public int freeTextSearchedOlderDays;
        /** UTC instant for {@link #freeTextSearchedOlderDays}. Set by the service. */
        public LocalDateTime freeTextSearchedOlderCutoff;
        /**
         * YDL, EMU, ACLA, WCC, or MSU. Null means the lookup-error filter is off.
         * Matches a stored message that starts with {@link CatalogFilterService#LIBRARY_LOOKUP_ERROR_PREFIX}.
         */
        public String libraryLookupError;
        /** Search-page chip. Catalog summaries leave this off. */
        public boolean threeLetterLoc;
        public List<String> labels = List.of();
        public List<BookStatusFilter> statuses = List.of();
        public List<ReadingDifficulty> readingDifficulties = List.of();
        public List<BookCoverType> bindings = List.of();
        /** Empty means every item type. A null stored value counts as literature. */
        public List<com.muczynski.library.domain.ItemType> itemTypes = List.of();
        /**
         * Language names. A title matches when any selected name is one
         * comma-separated part of {@code language}.
         */
        public List<String> languages = List.of();
        /** Null or blank language. ORs with {@link #languages}. */
        public boolean languageUnset;
        /**
         * Mass-part names. A title matches when any selected name equals one
         * stored element. {@code Gloria} does not match {@code Gloria Patri}.
         */
        public List<String> massParts = List.of();
        /** Null or empty mass part. ORs with {@link #massParts}. */
        public boolean massPartUnset;
        public List<Integer> desireValues = List.of();
        public boolean desireUnset;
        public List<String> favoriteLists = List.of();
        /** Resolved when {@link #mostRecent} is on. */
        public LocalDateTime mostRecentCutoff;
        public List<Long> mostRecentTempTitleIds = List.of();
        /** When true, the book id must be in {@link #favoriteBookIds}. Empty matches nothing. */
        public boolean favoriteBooks;
        public List<Long> favoriteBookIds = List.of();
        /** Author-of-matching-books search. Empty matches nothing. */
        public boolean favoriteAuthors;
        public List<Long> favoriteAuthorIds = List.of();
        /** Books and Prices lists hide REQUESTED for patrons. */
        public boolean hideRequested;
        /** UTC instant for the price-older chip. Set by the service. */
        public LocalDateTime priceOlderCutoff;
        /** UTC instant for {@link #libraryCheckedOlder}. Set by the service. */
        public LocalDateTime libraryCheckedOlderCutoff;
    }

    /** Parsed Authors page filter. */
    public static final class AuthorCatalogFilter {
        /** Case-insensitive partial match on the name or an alternate name. Blank matches every author. */
        public String query = "";
        public boolean mostRecent;
        public boolean withoutDescription;
        public boolean withoutGrokipedia;
        public boolean withGrokipedia;
        public boolean zeroBooks;
        public boolean withoutPhotos;
        public boolean withPhotos;
        public boolean withoutBirthDate;
        public boolean withoutDeathDate;
        /** Author name is comma-inverted, has years, expandable initials, a catalog note, or uniform case. */
        public boolean notCanonical;
        public boolean ydlBook;
        public boolean ydlEbook;
        public boolean ydlAudio;
        public boolean emuBook;
        public boolean emuEbook;
        public boolean emuAudio;
        public boolean aclaBook;
        public boolean aclaEbook;
        public boolean aclaAudio;
        /** Positive format chips OR within one library. Without means no book has that flag true. */
        public boolean withoutYdlBook;
        public boolean withoutYdlEbook;
        public boolean withoutYdlAudio;
        public boolean withoutEmuBook;
        public boolean withoutEmuEbook;
        public boolean withoutEmuAudio;
        public boolean withoutAclaBook;
        public boolean withoutAclaEbook;
        public boolean withoutAclaAudio;
        public boolean wccBook;
        public boolean wccEbook;
        public boolean wccAudio;
        public boolean withoutWccBook;
        public boolean withoutWccEbook;
        public boolean withoutWccAudio;
        public boolean msuBook;
        public boolean msuEbook;
        public boolean msuAudio;
        public boolean withoutMsuBook;
        public boolean withoutMsuEbook;
        public boolean withoutMsuAudio;
        public List<String> favoriteLists = List.of();
        /** Resolved when {@link #mostRecent} is on. Empty matches nothing. */
        public List<Long> mostRecentAuthorIds = List.of();
        /** When true, the author id must be in {@link #favoriteAuthorIds}. Empty matches nothing. */
        public boolean favorites;
        public List<Long> favoriteAuthorIds = List.of();
    }
}
