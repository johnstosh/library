/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.repository;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.Title;
import com.muczynski.library.service.CatalogFilterService.BookCatalogFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Search and the titles list use the same item-type, language, and genre
 * match, and search returns titles in the titles-list order.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SearchItemTypeOrderIntegrationTest {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private CatalogCriteria catalogCriteria;

    @Test
    void musicEnglishMarianMatchesTheTitlesListInDateOrder() {
        String marker = "SearchAgree " + UUID.randomUUID();
        Author musicAuthor = authorRepository.save(author(marker + " Music Author"));
        Author literatureAuthor = authorRepository.save(author(marker + " Literature Author"));

        Title recent = save(marker + " recent", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2026, 12, 1, 8, 0), BookStatus.ACTIVE, true);
        Title latinEnglish = save(marker + " latin english", musicAuthor, ItemType.MUSIC, "Latin, English",
                LocalDateTime.of(2025, 1, 1, 8, 0), BookStatus.ACTIVE, true);
        Title sameDayLow = save(marker + " same day low", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2024, 6, 1, 8, 0), BookStatus.ACTIVE, true);
        Title sameDayHigh = save(marker + " same day high", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2024, 6, 1, 8, 0), BookStatus.ACTIVE, true);
        Title old = save(marker + " old", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2020, 1, 1, 8, 0), BookStatus.ACTIVE, true);
        Title missingDate = save(marker + " missing date", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2023, 1, 1, 8, 0), BookStatus.ACTIVE, true);
        missingDate.setDateAddedToLibrary(null);
        missingDate = bookRepository.saveAndFlush(missingDate);

        Title oldEnglish = save(marker + " old english", musicAuthor, ItemType.MUSIC, "Old English",
                LocalDateTime.of(2026, 1, 1, 8, 0), BookStatus.ACTIVE, true);
        Title literature = save(marker + " literature", literatureAuthor, ItemType.LITERATURE, "English",
                LocalDateTime.of(2026, 6, 1, 8, 0), BookStatus.ACTIVE, true);
        Title art = save(marker + " art", musicAuthor, ItemType.ART, "English",
                LocalDateTime.of(2026, 7, 1, 8, 0), BookStatus.ACTIVE, true);
        Title unsetType = save(marker + " unset type", literatureAuthor, null, "English",
                LocalDateTime.of(2026, 5, 1, 8, 0), BookStatus.ACTIVE, true);
        Title withdrawn = save(marker + " withdrawn", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2026, 8, 1, 8, 0), BookStatus.WITHDRAWN, true);
        Title untagged = save(marker + " untagged", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2026, 9, 1, 8, 0), BookStatus.ACTIVE, false);

        BookCatalogFilter music = filter(marker, List.of(ItemType.MUSIC));
        List<Long> expected = List.of(
                recent.getId(),
                latinEnglish.getId(),
                sameDayLow.getId(),
                sameDayHigh.getId(),
                old.getId(),
                missingDate.getId());

        Page<Title> search = catalogCriteria.searchBooks(music, PageRequest.of(0, 50));
        assertEquals(expected, search.getContent().stream().map(Title::getId).toList());
        assertEquals(expected.size(), search.getTotalElements());
        assertEquals(expected, summaryIds(music));
        assertTrue(sameDayLow.getId() < sameDayHigh.getId());

        assertFalse(search.getContent().stream().anyMatch(book -> book.getId().equals(oldEnglish.getId())));
        assertFalse(search.getContent().stream().anyMatch(book -> book.getId().equals(literature.getId())));
        assertFalse(search.getContent().stream().anyMatch(book -> book.getId().equals(art.getId())));
        assertFalse(search.getContent().stream().anyMatch(book -> book.getId().equals(unsetType.getId())));
        assertFalse(search.getContent().stream().anyMatch(book -> book.getId().equals(withdrawn.getId())));
        assertFalse(search.getContent().stream().anyMatch(book -> book.getId().equals(untagged.getId())));

        BookCatalogFilter literatureFilter = filter(marker, List.of(ItemType.LITERATURE));
        List<Long> literatureIds = List.of(literature.getId(), unsetType.getId());
        Page<Title> literatureSearch = catalogCriteria.searchBooks(literatureFilter, PageRequest.of(0, 50));
        assertEquals(literatureIds, literatureSearch.getContent().stream().map(Title::getId).toList());
        assertEquals(literatureIds, summaryIds(literatureFilter));
    }

    @Test
    void searchAuthorsFollowTheSelectedItemType() {
        String marker = "SearchAuthor " + UUID.randomUUID();
        Author musicAuthor = authorRepository.save(author(marker + " Zed Music"));
        Author literatureAuthor = authorRepository.save(author(marker + " Ann Literature"));
        save(marker + " hymn", musicAuthor, ItemType.MUSIC, "English",
                LocalDateTime.of(2026, 1, 1, 8, 0), BookStatus.ACTIVE, true);
        save(marker + " novel", literatureAuthor, ItemType.LITERATURE, "English",
                LocalDateTime.of(2026, 1, 1, 8, 0), BookStatus.ACTIVE, true);

        BookCatalogFilter music = filter(marker, List.of(ItemType.MUSIC));
        List<Long> authorIds = catalogCriteria.searchAuthorsOfMatchingBooks(music, PageRequest.of(0, 20))
                .getContent().stream().map(Author::getId).toList();
        assertEquals(List.of(musicAuthor.getId()), authorIds);
    }

    private List<Long> summaryIds(BookCatalogFilter filter) {
        return catalogCriteria.bookSummaries(filter).stream()
                .map(BookRepository.DatedBookSummaryProjection::getId)
                .toList();
    }

    private static BookCatalogFilter filter(String marker, List<ItemType> itemTypes) {
        BookCatalogFilter filter = new BookCatalogFilter();
        filter.query = marker;
        filter.labels = List.of("marian");
        filter.languages = List.of("English");
        filter.itemTypes = itemTypes;
        return filter;
    }

    private Title save(String title, Author author, ItemType itemType, String language,
            LocalDateTime added, BookStatus status, boolean marian) {
        Title book = new Title();
        book.setTitle(title);
        book.setAuthor(author);
        book.setItemType(itemType);
        book.setLanguage(language);
        book.setDateAddedToLibrary(added);
        book.setStatus(status);
        if (marian) {
            book.getTagsList().add("marian");
        }
        return bookRepository.saveAndFlush(book);
    }

    private static Author author(String name) {
        Author author = new Author();
        author.setName(name);
        return author;
    }
}
