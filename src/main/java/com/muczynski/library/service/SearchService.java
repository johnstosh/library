/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookStatusFilter;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.dto.AuthorDto;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.PageInfoDto;
import com.muczynski.library.dto.SearchResponseDto;
import com.muczynski.library.mapper.AuthorMapper;
import com.muczynski.library.mapper.BookMapper;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.CatalogCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class SearchService {

    private static final LocalDateTime UNMATCHABLE_MOST_RECENT_CUTOFF = LocalDateTime.of(9999, 12, 31, 0, 0);

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private CatalogCriteria catalogCriteria;

    @Autowired
    private BookMapper bookMapper;

    @Autowired
    private AuthorMapper authorMapper;

    @Autowired
    private FavoriteService favoriteService;

    /**
     * Search books and authors with AND-combined type filters.
     * A book must satisfy ALL active type filters (not any one of them).
     * Selected status values OR together; when none are selected, WITHDRAWN and REQUESTED stay hidden.
     *
     * @param query          title search text (empty = match all)
     * @param bookPage       zero-based page number for book results
     * @param authorPage     zero-based page number for author results
     * @param size           results per page
     * @param filterInLibrary legacy: Active in-library when {@code statusFilters} is empty
     * @param filterElectronic legacy: Active electronic-resource when {@code statusFilters} is empty
     * @param filterFreeText  limit to books with a free online text URL
     * @param filterAudio     limit to books whose free text URL contains "librivox"
     * @param filterMostRecent limit to books added on the most recent day UTC, or temp-title regex
     * @param filterWithoutLoc legacy: without-loc status when {@code statusFilters} is empty
     * @param filterThreeLetterLoc limit to locNumbers starting with three uppercase letters
     * @param filterWithoutGrokipedia limit to books with no grokipedia URL
     * @param filterWithGrokipedia limit to books with a grokipedia URL
     * @param filterWithoutGenres limit to books with no genre tags
     * @param filterNotActiveStatus legacy: Lost/Withdrawn/On Order/Requested when {@code statusFilters} is empty
     * @param filterWithoutFreeTextUrls limit to books with no free text URL
     * @param filterYdlAudio limit to books with YDL audio
     * @param filterYdlBook limit to books with YDL paper
     * @param filterYdlEbook limit to books with YDL ebook
     * @param filterEmuAudio limit to books with EMU audio
     * @param filterEmuBook limit to books with EMU paper
     * @param filterEmuEbook limit to books with EMU ebook
     * @param filterAclaAudio limit to books with ACLA audio
     * @param filterAclaBook limit to books with ACLA paper
     * @param filterAclaEbook limit to books with ACLA ebook
     * @param filterWithoutYdlAudio YDL audio is false or unset
     * @param filterWithoutYdlBook YDL paper is false or unset
     * @param filterWithoutYdlEbook YDL ebook is false or unset
     * @param filterWithoutEmuAudio EMU audio is false or unset
     * @param filterWithoutEmuBook EMU paper is false or unset
     * @param filterWithoutEmuEbook EMU ebook is false or unset
     * @param filterWithoutAclaAudio ACLA audio is false or unset
     * @param filterWithoutAclaBook ACLA paper is false or unset
     * @param filterWithoutAclaEbook ACLA ebook is false or unset
     * @param filterWccAudio limit to books with WCC audio
     * @param filterWccBook limit to books with WCC paper
     * @param filterWccEbook limit to books with WCC ebook
     * @param filterWithoutWccAudio WCC audio is false or unset
     * @param filterWithoutWccBook WCC paper is false or unset
     * @param filterWithoutWccEbook WCC ebook is false or unset
     * @param filterMsuAudio limit to books with MSU audio
     * @param filterMsuBook limit to books with MSU paper
     * @param filterMsuEbook limit to books with MSU ebook
     * @param filterWithoutMsuAudio MSU audio is false or unset
     * @param filterWithoutMsuBook MSU paper is false or unset
     * @param filterWithoutMsuEbook MSU ebook is false or unset
     * @param labels          label tags that books must ALL have (null/empty = no label filter)
     * @param statusFilters   selected status-filter values; a book matches ANY of them (OR).
     *                        null/empty falls back to the legacy boolean flags, then the default hide.
     * @param readingDifficulties selected reading-difficulty values; a book matches ANY of them (OR).
     *                        null/empty = no reading-difficulty filter. Unset also matches null or blank.
     */
    @Transactional(readOnly = true)
    public SearchResponseDto search(String query, int bookPageNumber, int authorPageNumber, int size,
            boolean filterInLibrary, boolean filterElectronic,
            boolean filterFreeText, boolean filterAudio,
            boolean filterMostRecent, boolean filterWithoutLoc,
            boolean filterThreeLetterLoc, boolean filterWithoutGrokipedia,
            boolean filterWithoutGenres, boolean filterNotActiveStatus,
            boolean filterWithoutFreeTextUrls,
            boolean filterYdlAudio, boolean filterYdlBook, boolean filterYdlEbook,
            boolean filterEmuAudio, boolean filterEmuBook, boolean filterEmuEbook,
            boolean filterAclaAudio, boolean filterAclaBook, boolean filterAclaEbook,
            boolean filterWithGrokipedia,
            boolean filterWithoutYdlAudio, boolean filterWithoutYdlBook, boolean filterWithoutYdlEbook,
            boolean filterWithoutEmuAudio, boolean filterWithoutEmuBook, boolean filterWithoutEmuEbook,
            boolean filterWithoutAclaAudio, boolean filterWithoutAclaBook, boolean filterWithoutAclaEbook,
            boolean filterWccAudio, boolean filterWccBook, boolean filterWccEbook,
            boolean filterWithoutWccAudio, boolean filterWithoutWccBook, boolean filterWithoutWccEbook,
            boolean filterMsuAudio, boolean filterMsuBook, boolean filterMsuEbook,
            boolean filterWithoutMsuAudio, boolean filterWithoutMsuBook, boolean filterWithoutMsuEbook,
            List<String> labels,
            List<BookStatusFilter> statusFilters,
            List<ReadingDifficulty> readingDifficulties,
            Long userId,
            List<String> favoriteLists) {
        return search(query, bookPageNumber, authorPageNumber, size,
                filterInLibrary, filterElectronic, filterFreeText, filterAudio,
                filterMostRecent, filterWithoutLoc, filterThreeLetterLoc,
                filterWithoutGrokipedia, filterWithoutGenres, filterNotActiveStatus,
                filterWithoutFreeTextUrls,
                filterYdlAudio, filterYdlBook, filterYdlEbook,
                filterEmuAudio, filterEmuBook, filterEmuEbook,
                filterAclaAudio, filterAclaBook, filterAclaEbook,
                filterWithGrokipedia,
                filterWithoutYdlAudio, filterWithoutYdlBook, filterWithoutYdlEbook,
                filterWithoutEmuAudio, filterWithoutEmuBook, filterWithoutEmuEbook,
                filterWithoutAclaAudio, filterWithoutAclaBook, filterWithoutAclaEbook,
                filterWccAudio, filterWccBook, filterWccEbook,
                filterWithoutWccAudio, filterWithoutWccBook, filterWithoutWccEbook,
                filterMsuAudio, filterMsuBook, filterMsuEbook,
                filterWithoutMsuAudio, filterWithoutMsuBook, filterWithoutMsuEbook,
                labels, statusFilters, readingDifficulties, userId, favoriteLists,
                null, CatalogFilterService.DEFAULT_LIBRARY_CHECKED_OLDER_DAYS, null,
                java.util.List.of(), false, null);
    }

    /**
     * Same search, plus library-data filters. {@code libraryCheckedOlder} is
     * YDL, EMU, ACLA, WCC, or MSU. A null or unknown code is off. A missing
     * last check matches. A stored check matches when it is older than the
     * cutoff, including not-held and lookup errors. {@code libraryCheckedOlderDays}
     * below 1 uses 90. {@code libraryLookupError} is the same library codes and
     * keeps titles whose stored message for that library starts with
     * {@code Error:}. Not-held and not-ready messages stay out.
     * {@code itemTypes} limits titles to those types. Literature also matches a
     * null stored type. Null or empty means every item type. A selected item
     * type switches authors to authors of matching titles.
     */
    @Transactional(readOnly = true)
    public SearchResponseDto search(String query, int bookPageNumber, int authorPageNumber, int size,
            boolean filterInLibrary, boolean filterElectronic,
            boolean filterFreeText, boolean filterAudio,
            boolean filterMostRecent, boolean filterWithoutLoc,
            boolean filterThreeLetterLoc, boolean filterWithoutGrokipedia,
            boolean filterWithoutGenres, boolean filterNotActiveStatus,
            boolean filterWithoutFreeTextUrls,
            boolean filterYdlAudio, boolean filterYdlBook, boolean filterYdlEbook,
            boolean filterEmuAudio, boolean filterEmuBook, boolean filterEmuEbook,
            boolean filterAclaAudio, boolean filterAclaBook, boolean filterAclaEbook,
            boolean filterWithGrokipedia,
            boolean filterWithoutYdlAudio, boolean filterWithoutYdlBook, boolean filterWithoutYdlEbook,
            boolean filterWithoutEmuAudio, boolean filterWithoutEmuBook, boolean filterWithoutEmuEbook,
            boolean filterWithoutAclaAudio, boolean filterWithoutAclaBook, boolean filterWithoutAclaEbook,
            boolean filterWccAudio, boolean filterWccBook, boolean filterWccEbook,
            boolean filterWithoutWccAudio, boolean filterWithoutWccBook, boolean filterWithoutWccEbook,
            boolean filterMsuAudio, boolean filterMsuBook, boolean filterMsuEbook,
            boolean filterWithoutMsuAudio, boolean filterWithoutMsuBook, boolean filterWithoutMsuEbook,
            List<String> labels,
            List<BookStatusFilter> statusFilters,
            List<ReadingDifficulty> readingDifficulties,
            Long userId,
            List<String> favoriteLists,
            String libraryCheckedOlder,
            int libraryCheckedOlderDays,
            String libraryLookupError,
            java.util.List<String> languages,
            boolean languageUnset,
            List<ItemType> itemTypes) {

        String trimmedQuery = (query == null) ? "" : query.trim();
        Pageable bookPageable = PageRequest.of(bookPageNumber, size);
        Pageable authorPageable = PageRequest.of(authorPageNumber, size);
        boolean hasLabels = labels != null && !labels.isEmpty();
        boolean hasReadingDifficulties = readingDifficulties != null && !readingDifficulties.isEmpty();
        boolean hasItemTypes = itemTypes != null && !itemTypes.isEmpty();

        boolean hasFavoriteLists = userId != null && favoriteLists != null && !favoriteLists.isEmpty();
        FavoriteService.FavoriteIdSets favoriteIds = hasFavoriteLists
                ? favoriteService.resolveIds(userId, favoriteLists)
                : new FavoriteService.FavoriteIdSets(List.of(), List.of());
        List<Long> favoriteBookIds = favoriteIds.bookIds() == null ? List.of() : favoriteIds.bookIds();
        List<Long> favoriteAuthorIds = favoriteIds.authorIds() == null ? List.of() : favoriteIds.authorIds();

        boolean hasStatusFilters = statusFilters != null && !statusFilters.isEmpty();
        List<BookStatusFilter> statuses = hasStatusFilters
                ? statusFilters
                : legacyStatuses(filterInLibrary, filterElectronic, filterWithoutLoc, filterNotActiveStatus);
        boolean hasStatusConstraint = !statuses.isEmpty();

        CatalogFilterService.BookCatalogFilter filter = new CatalogFilterService.BookCatalogFilter();
        filter.query = trimmedQuery;
        filter.freeText = filterFreeText;
        filter.audio = filterAudio;
        filter.mostRecent = filterMostRecent;
        filter.threeLetterLoc = filterThreeLetterLoc;
        filter.withoutGrokipedia = filterWithoutGrokipedia;
        filter.withGrokipedia = filterWithGrokipedia;
        filter.withoutGenres = filterWithoutGenres;
        filter.withoutFreeTextUrls = filterWithoutFreeTextUrls;
        filter.ydlAudio = filterYdlAudio;
        filter.ydlBook = filterYdlBook;
        filter.ydlEbook = filterYdlEbook;
        filter.emuAudio = filterEmuAudio;
        filter.emuBook = filterEmuBook;
        filter.emuEbook = filterEmuEbook;
        filter.aclaAudio = filterAclaAudio;
        filter.aclaBook = filterAclaBook;
        filter.aclaEbook = filterAclaEbook;
        filter.withoutYdlAudio = filterWithoutYdlAudio;
        filter.withoutYdlBook = filterWithoutYdlBook;
        filter.withoutYdlEbook = filterWithoutYdlEbook;
        filter.withoutEmuAudio = filterWithoutEmuAudio;
        filter.withoutEmuBook = filterWithoutEmuBook;
        filter.withoutEmuEbook = filterWithoutEmuEbook;
        filter.withoutAclaAudio = filterWithoutAclaAudio;
        filter.withoutAclaBook = filterWithoutAclaBook;
        filter.withoutAclaEbook = filterWithoutAclaEbook;
        filter.wccAudio = filterWccAudio;
        filter.wccBook = filterWccBook;
        filter.wccEbook = filterWccEbook;
        filter.withoutWccAudio = filterWithoutWccAudio;
        filter.withoutWccBook = filterWithoutWccBook;
        filter.withoutWccEbook = filterWithoutWccEbook;
        filter.msuAudio = filterMsuAudio;
        filter.msuBook = filterMsuBook;
        filter.msuEbook = filterMsuEbook;
        filter.withoutMsuAudio = filterWithoutMsuAudio;
        filter.withoutMsuBook = filterWithoutMsuBook;
        filter.withoutMsuEbook = filterWithoutMsuEbook;
        filter.labels = hasLabels ? labels : List.of();
        filter.statuses = statuses;
        filter.readingDifficulties = hasReadingDifficulties ? readingDifficulties : List.of();
        filter.itemTypes = hasItemTypes ? itemTypes : List.of();
        filter.favoriteBooks = hasFavoriteLists;
        filter.favoriteBookIds = favoriteBookIds;
        filter.favoriteAuthors = hasFavoriteLists;
        filter.favoriteAuthorIds = favoriteAuthorIds;
        filter.libraryCheckedOlder = libraryCheckedOlder;
        filter.libraryCheckedOlderDays = libraryCheckedOlderDays;
        filter.libraryLookupError = libraryLookupError;
        filter.languages = languages == null ? java.util.List.of() : languages;
        filter.languageUnset = languageUnset;
        CatalogFilterService.applyLibraryCheckedOlder(filter);
        CatalogFilterService.applyLibraryLookupError(filter);
        if (filterMostRecent) {
            LocalDateTime max = bookRepository.findMaxDateAddedToLibrary();
            filter.mostRecentCutoff = (max != null)
                    ? max.toLocalDate().minusDays(1).atStartOfDay()
                    : UNMATCHABLE_MOST_RECENT_CUTOFF;
            List<Long> tempIds = bookRepository.findBookIdsWithTemporaryTitles();
            filter.mostRecentTempTitleIds = tempIds == null ? List.of() : tempIds;
        }

        Page<Title> bookPage = catalogCriteria.searchBooks(filter, bookPageable);

        // Optional chips and labels switch authors to "authors of matching books".
        // Default withdrawn/requested hide always applies to the book WHERE, including
        // those author-of-books queries, but does not by itself switch away from name search.
        boolean hasBookFilters = hasStatusConstraint || filterFreeText || filterAudio
                || filterMostRecent || filterThreeLetterLoc
                || filterWithoutGrokipedia || filterWithGrokipedia || filterWithoutGenres
                || filterWithoutFreeTextUrls
                || filterYdlAudio || filterYdlBook || filterYdlEbook
                || filterEmuAudio || filterEmuBook || filterEmuEbook
                || filterAclaAudio || filterAclaBook || filterAclaEbook
                || filterWithoutYdlAudio || filterWithoutYdlBook || filterWithoutYdlEbook
                || filterWithoutEmuAudio || filterWithoutEmuBook || filterWithoutEmuEbook
                || filterWithoutAclaAudio || filterWithoutAclaBook || filterWithoutAclaEbook
                || filterWccAudio || filterWccBook || filterWccEbook
                || filterWithoutWccAudio || filterWithoutWccBook || filterWithoutWccEbook
                || filterMsuAudio || filterMsuBook || filterMsuEbook
                || filterWithoutMsuAudio || filterWithoutMsuBook || filterWithoutMsuEbook
                || filter.libraryCheckedOlder != null
                || filter.libraryLookupError != null
                || !filter.languages.isEmpty()
                || filter.languageUnset
                || hasLabels || hasReadingDifficulties || hasItemTypes;
        Page<Author> authorPage;
        if (hasBookFilters) {
            authorPage = catalogCriteria.searchAuthorsOfMatchingBooks(filter, authorPageable);
        } else if (hasFavoriteLists) {
            authorPage = catalogCriteria.searchAuthorsByIdsAndName(favoriteAuthorIds, trimmedQuery, authorPageable);
        } else if (!trimmedQuery.isEmpty()) {
            authorPage = catalogCriteria.searchAuthorsByName(trimmedQuery, authorPageable);
        } else {
            authorPage = authorRepository.findAll(authorPageable);
        }

        List<BookDto> books = bookPage.getContent().stream()
                .map(bookMapper::toDto)
                .collect(Collectors.toList());
        List<AuthorDto> authors = authorPage.getContent().stream()
                .map(authorMapper::toDto)
                .collect(Collectors.toList());

        PageInfoDto bookPageInfo = new PageInfoDto(
                bookPage.getTotalPages(),
                bookPage.getTotalElements(),
                bookPage.getNumber(),
                bookPage.getSize());

        PageInfoDto authorPageInfo = new PageInfoDto(
                authorPage.getTotalPages(),
                authorPage.getTotalElements(),
                authorPage.getNumber(),
                authorPage.getSize());

        return new SearchResponseDto(books, authors, bookPageInfo, authorPageInfo);
    }

    private static List<BookStatusFilter> legacyStatuses(boolean inLibrary, boolean electronic, boolean withoutLoc,
            boolean notActive) {
        List<BookStatusFilter> statuses = new ArrayList<>();
        if (inLibrary) {
            statuses.add(BookStatusFilter.IN_LIBRARY);
        }
        if (electronic) {
            statuses.add(BookStatusFilter.ELECTRONIC_RESOURCE);
        }
        if (withoutLoc) {
            statuses.add(BookStatusFilter.WITHOUT_LOC);
        }
        if (notActive) {
            statuses.add(BookStatusFilter.LOST);
            statuses.add(BookStatusFilter.WITHDRAWN);
            statuses.add(BookStatusFilter.ON_ORDER);
            statuses.add(BookStatusFilter.REQUESTED);
        }
        return statuses;
    }
}
