/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.BookPrice;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.EcclesiasticalApproval;
import com.muczynski.library.domain.EcclesiasticalApprovalType;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.dto.AuthorSummaryDto;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.BookLinesPatchDto;
import com.muczynski.library.dto.BookSummaryDto;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookPriceRepository;
import com.muczynski.library.repository.BookRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the catalog list queries against Postgres so a JPQL mistake fails here
 * instead of on the Books, Prices, or Authors page.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CatalogFilterServiceIntegrationTest {

    @Autowired
    private CatalogFilterService catalogFilterService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private BookPriceRepository bookPriceRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private BookLinesCarouselService bookLinesCarouselService;

    @Test
    void bookSummariesApplyQueryPlotBindingAndPrices() {
        String token = "Filter" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));

        Title shortPlot = bookRepository.save(book(token + " short", author, "short", proper()));
        Title bothProper = bookRepository.save(book(token + " proper", author, proper(), proper()));
        Title leadingSpace = bookRepository.save(book(
                token + " leading",
                author,
                " " + "x".repeat(CatalogFilterService.PROPER_TEXT_MIN_CHARS - 1),
                proper()));
        Title padded = bookRepository.save(book(
                token + " padded",
                author,
                "  " + proper() + "  ",
                "  " + proper() + "  "));
        Title priced = bookRepository.save(book(token + " priced", author, null, null));
        Title unmatched = bookRepository.save(book(token + " missing", author, null, null));
        Title errored = bookRepository.save(book(token + " errored", author, null, null));
        savePrice(priced, new BigDecimal("4.86"), null);
        savePrice(unmatched, null, "No matching listing");
        savePrice(errored, null, "AbeBooks rate limited");

        List<Long> byTitle = ids(catalogFilterService.bookSummaries(query(token), null, true));
        assertTrue(byTitle.contains(shortPlot.getId()));
        assertTrue(byTitle.contains(priced.getId()));

        List<Long> byAuthor = ids(catalogFilterService.bookSummaries(query("Author " + token), null, true));
        assertTrue(byAuthor.contains(shortPlot.getId()));
        assertTrue(byAuthor.contains(bothProper.getId()));

        CatalogFilterService.BookCatalogFilter plot = query(token);
        plot.withoutProperPlotOrDescription = true;
        List<Long> plotIds = ids(catalogFilterService.bookSummaries(plot, null, true));
        assertTrue(plotIds.contains(shortPlot.getId()));
        assertTrue(plotIds.contains(leadingSpace.getId()));
        assertFalse(plotIds.contains(bothProper.getId()));
        assertFalse(plotIds.contains(padded.getId()));

        CatalogFilterService.BookCatalogFilter traits = query(token + " short");
        traits.bindings = List.of(BookCoverType.UNKNOWN);
        traits.readingDifficulties = List.of(ReadingDifficulty.UNSET);
        traits.desireUnset = true;
        assertEquals(List.of(shortPlot.getId()), ids(catalogFilterService.bookSummaries(traits, null, true)));

        CatalogFilterService.BookCatalogFilter withPrices = query(token);
        withPrices.withPrices = true;
        assertEquals(List.of(priced.getId()), ids(catalogFilterService.bookSummaries(withPrices, null, true)));

        CatalogFilterService.BookCatalogFilter noPrices = query(token);
        noPrices.noPrices = true;
        List<Long> noPriceIds = ids(catalogFilterService.bookSummaries(noPrices, null, true));
        assertFalse(noPriceIds.contains(priced.getId()));
        assertTrue(noPriceIds.contains(unmatched.getId()));

        CatalogFilterService.BookCatalogFilter older = query(token);
        older.noPrices = true;
        older.priceOlder = true;
        List<Long> olderIds = ids(catalogFilterService.bookSummaries(older, null, true));
        assertTrue(olderIds.contains(unmatched.getId()));
        assertFalse(olderIds.contains(priced.getId()));

        CatalogFilterService.BookCatalogFilter errors = query(token);
        errors.lookupErrors = true;
        assertEquals(List.of(errored.getId()), ids(catalogFilterService.bookSummaries(errors, null, true)));

        Title lowerTitle = bookRepository.save(book("the history of " + token, author, null, null));
        Title chicagoTitle = bookRepository.save(book("Already " + token, author, null, null));
        Author inverted = authorRepository.save(authorNamed("Simpson, " + token));
        Title invertedBook = bookRepository.save(book("Canonical " + token, inverted, null, null));

        CatalogFilterService.BookCatalogFilter titles = query(token);
        titles.titleNotChicago = true;
        List<Long> titleIds = ids(catalogFilterService.bookSummaries(titles, null, true));
        assertTrue(titleIds.contains(lowerTitle.getId()));
        assertFalse(titleIds.contains(chicagoTitle.getId()));

        CatalogFilterService.BookCatalogFilter authors = query(token);
        authors.authorNotCanonical = true;
        List<Long> authorIds = ids(catalogFilterService.bookSummaries(authors, null, true));
        assertTrue(authorIds.contains(invertedBook.getId()));
        assertFalse(authorIds.contains(lowerTitle.getId()));
    }

    @Test
    void bookSummariesFilterByTrimmedDetailedDescriptionLength() throws Exception {
        String token = "DescLen" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));

        Title exactMin = bookRepository.save(book(token + " min", author, proper(), "x".repeat(10)));
        Title belowMin = bookRepository.save(book(token + " below", author, proper(), "x".repeat(9)));
        Title exactMax = bookRepository.save(book(token + " max", author, "x".repeat(5), "x".repeat(20)));
        Title aboveMax = bookRepository.save(book(token + " above", author, "x".repeat(5), "x".repeat(21)));
        Title empty = bookRepository.save(book(token + " empty", author, proper(), null));
        Title spaces = bookRepository.save(book(token + " spaces", author, proper(), " \t\n\r "));
        Title padded = bookRepository.save(book(token + " padded", author, "x".repeat(3), "  " + "x".repeat(10) + "\n"));
        Title review = book(token + " review", author, "x".repeat(12), "x".repeat(1500));
        review.setFreeTextUrl("https://example.com/" + token);
        review = bookRepository.save(review);
        Title bothLong = bookRepository.save(book(token + " both", author, proper(), "x".repeat(1500)));
        Title blurbWithUrl = book(token + " blurb", author, proper(), "x".repeat(10));
        blurbWithUrl.setFreeTextUrl("https://example.com/blurb-" + token);
        blurbWithUrl = bookRepository.save(blurbWithUrl);
        bookRepository.flush();

        List<Long> open = ids(catalogFilterService.bookSummaries(query(token), null, true));
        assertTrue(open.contains(exactMin.getId()));
        assertTrue(open.contains(empty.getId()));
        assertTrue(open.contains(review.getId()));

        CatalogFilterService.BookCatalogFilter window = query(token);
        window.descriptionMinChars = 10;
        window.descriptionMaxChars = 20;
        List<Long> bounded = ids(catalogFilterService.bookSummaries(window, null, true));
        assertTrue(bounded.contains(exactMin.getId()));
        assertTrue(bounded.contains(exactMax.getId()));
        assertTrue(bounded.contains(padded.getId()));
        assertTrue(bounded.contains(blurbWithUrl.getId()));
        assertFalse(bounded.contains(belowMin.getId()));
        assertFalse(bounded.contains(aboveMax.getId()));
        assertFalse(bounded.contains(empty.getId()));
        assertFalse(bounded.contains(spaces.getId()));
        assertFalse(bounded.contains(review.getId()));
        assertFalse(bounded.contains(bothLong.getId()));

        CatalogFilterService.BookCatalogFilter minimum = query(token);
        minimum.descriptionMinChars = 1500;
        List<Long> longDescriptions = ids(catalogFilterService.bookSummaries(minimum, null, true));
        assertEquals(List.of(bothLong.getId(), review.getId()).stream().sorted().toList(), longDescriptions);

        CatalogFilterService.BookCatalogFilter plotGap = query(token);
        plotGap.withoutProperPlotOrDescription = true;
        List<Long> missingProper = ids(catalogFilterService.bookSummaries(plotGap, null, true));
        assertTrue(missingProper.contains(review.getId()));
        assertFalse(missingProper.contains(bothLong.getId()));

        CatalogFilterService.BookCatalogFilter onlyEmpty = query(token);
        onlyEmpty.descriptionMaxChars = 0;
        List<Long> blanks = ids(catalogFilterService.bookSummaries(onlyEmpty, null, true));
        assertTrue(blanks.contains(empty.getId()));
        assertTrue(blanks.contains(spaces.getId()));
        assertFalse(blanks.contains(exactMin.getId()));

        CatalogFilterService.BookCatalogFilter includeEmpty = query(token);
        includeEmpty.descriptionMinChars = 0;
        assertTrue(ids(catalogFilterService.bookSummaries(includeEmpty, null, true)).contains(empty.getId()));

        CatalogFilterService.BookCatalogFilter impossible = query(token);
        impossible.descriptionMinChars = 21;
        impossible.descriptionMaxChars = 9;
        assertTrue(ids(catalogFilterService.bookSummaries(impossible, null, true)).isEmpty());

        CatalogFilterService.BookCatalogFilter withFreeText = query(token);
        withFreeText.freeText = true;
        withFreeText.descriptionMaxChars = 10;
        assertEquals(List.of(blurbWithUrl.getId()), ids(catalogFilterService.bookSummaries(withFreeText, null, true)));

        String body = mockMvc.perform(get("/api/books/filtered-summaries")
                        .param("q", token)
                        .param("descriptionMinChars", "10")
                        .param("descriptionMaxChars", "10"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(body.contains("detailedDescription"));
        assertFalse(body.contains("\"title\""));
        List<BookSummaryDto> rows = objectMapper.readValue(body, new TypeReference<List<BookSummaryDto>>() {});
        assertEquals(
                Set.of(exactMin.getId(), padded.getId(), blurbWithUrl.getId()),
                rows.stream().map(BookSummaryDto::getId).collect(Collectors.toSet()));
        assertTrue(rows.stream().allMatch(row -> row.getLastModified() != null && row.getDateAddedToLibrary() != null));

        String freeTextBody = mockMvc.perform(get("/api/books/filtered-summaries")
                        .param("q", token)
                        .param("freeText", "true")
                        .param("descriptionMaxChars", "10"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        List<BookSummaryDto> freeTextRows = objectMapper.readValue(
                freeTextBody, new TypeReference<List<BookSummaryDto>>() {});
        assertEquals(List.of(blurbWithUrl.getId()), freeTextRows.stream().map(BookSummaryDto::getId).toList());

        mockMvc.perform(get("/api/books/filtered-summaries").param("descriptionMinChars", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("zero or greater")));
        mockMvc.perform(get("/api/books/filtered-summaries").param("descriptionMaxChars", "-3"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bookSummariesKeepNeverCheckedAndLibraryChecksOlderThanTheCutoff() {
        String token = "Stale" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));
        LocalDateTime old = LocalDateTime.now(ZoneOffset.UTC).minusDays(120);
        LocalDateTime fresh = LocalDateTime.now(ZoneOffset.UTC).minusDays(2);

        Title staleHeld = book(token + " held", author, null, null);
        staleHeld.setMsuLastChecked(old);
        staleHeld.setMsuPaperAvailable(true);
        staleHeld = bookRepository.save(staleHeld);

        Title staleNotHeld = book(token + " not held", author, null, null);
        staleNotHeld.setMsuLastChecked(old);
        staleNotHeld.setMsuPaperAvailable(false);
        staleNotHeld.setMsuLookupError("Not held by Michigan State University");
        staleNotHeld = bookRepository.save(staleNotHeld);

        Title freshHeld = book(token + " fresh", author, null, null);
        freshHeld.setMsuLastChecked(fresh);
        freshHeld.setMsuPaperAvailable(true);
        freshHeld = bookRepository.save(freshHeld);

        Title never = bookRepository.save(book(token + " never", author, null, null));

        Title otherLibrary = book(token + " ydl", author, null, null);
        otherLibrary.setYdlLastChecked(old);
        otherLibrary.setYdlPaperAvailable(true);
        otherLibrary = bookRepository.save(otherLibrary);

        CatalogFilterService.BookCatalogFilter filter = query(token);
        filter.libraryCheckedOlder = "msu";
        filter.libraryCheckedOlderDays = 90;
        List<Long> matched = ids(catalogFilterService.bookSummaries(filter, null, true));
        assertTrue(matched.contains(staleHeld.getId()));
        assertTrue(matched.contains(staleNotHeld.getId()));
        assertTrue(matched.contains(never.getId()));
        // Checked at YDL only, so MSU has never been looked up.
        assertTrue(matched.contains(otherLibrary.getId()));
        assertFalse(matched.contains(freshHeld.getId()));

        CatalogFilterService.BookCatalogFilter unknown = query(token);
        unknown.libraryCheckedOlder = "NOPE";
        List<Long> unconstrained = ids(catalogFilterService.bookSummaries(unknown, null, true));
        assertTrue(unconstrained.contains(never.getId()));
        assertTrue(unconstrained.contains(freshHeld.getId()));
        assertTrue(unconstrained.contains(otherLibrary.getId()));
    }

    @Test
    void bookSummariesKeepNeverSearchedAndFreeTextSearchesOlderThanTheCutoff() {
        String token = "FreeTextAge" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));
        LocalDateTime old = LocalDateTime.now(ZoneOffset.UTC).minusDays(120);
        LocalDateTime fresh = LocalDateTime.now(ZoneOffset.UTC).minusDays(2);

        Title never = bookRepository.save(book(token + " never", author, null, null));

        Title stale = book(token + " stale", author, null, null);
        stale.setFreeTextLastSearched(old);
        stale = bookRepository.save(stale);

        Title recent = book(token + " recent", author, null, null);
        recent.setFreeTextLastSearched(fresh);
        recent = bookRepository.save(recent);

        CatalogFilterService.BookCatalogFilter filter = query(token);
        filter.freeTextSearchedOlderDays = 90;
        List<Long> matched = ids(catalogFilterService.bookSummaries(filter, null, true));
        assertTrue(matched.contains(never.getId()));
        assertTrue(matched.contains(stale.getId()));
        assertFalse(matched.contains(recent.getId()));

        CatalogFilterService.BookCatalogFilter off = query(token);
        List<Long> all = ids(catalogFilterService.bookSummaries(off, null, true));
        assertTrue(all.contains(never.getId()));
        assertTrue(all.contains(stale.getId()));
        assertTrue(all.contains(recent.getId()));
    }

    @Test
    void bookSummariesKeepLibraryLookupErrors() {
        String token = "Err" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));
        LocalDateTime old = LocalDateTime.now(ZoneOffset.UTC).minusDays(120);
        LocalDateTime fresh = LocalDateTime.now(ZoneOffset.UTC).minusDays(2);

        Title failed = book(token + " failed", author, null, null);
        failed.setMsuLastChecked(fresh);
        failed.setMsuLookupError("Error: HTTP 429 Too Many Requests");
        failed = bookRepository.save(failed);

        Title staleFailed = book(token + " stale failed", author, null, null);
        staleFailed.setMsuLastChecked(old);
        staleFailed.setMsuLookupError("Error: connection timed out");
        staleFailed = bookRepository.save(staleFailed);

        Title notHeld = book(token + " not held", author, null, null);
        notHeld.setMsuLastChecked(old);
        notHeld.setMsuLookupError("Not held by Michigan State University");
        notHeld = bookRepository.save(notHeld);

        Title notReady = book(token + " not ready", author, null, null);
        notReady.setMsuLastChecked(old);
        notReady.setMsuLookupError("Not Ready - Temporary title");
        notReady = bookRepository.save(notReady);

        Title blank = book(token + " blank", author, null, null);
        blank.setMsuLastChecked(old);
        blank.setMsuLookupError("   ");
        blank = bookRepository.save(blank);

        Title never = bookRepository.save(book(token + " never", author, null, null));

        Title otherLibrary = book(token + " ydl", author, null, null);
        otherLibrary.setYdlLastChecked(old);
        otherLibrary.setYdlLookupError("Error: HTTP 500 Internal Server Error");
        otherLibrary = bookRepository.save(otherLibrary);

        CatalogFilterService.BookCatalogFilter errors = query(token);
        errors.libraryLookupError = "msu";
        List<Long> matched = ids(catalogFilterService.bookSummaries(errors, null, true));
        assertTrue(matched.contains(failed.getId()));
        assertTrue(matched.contains(staleFailed.getId()));
        assertFalse(matched.contains(notHeld.getId()));
        assertFalse(matched.contains(notReady.getId()));
        assertFalse(matched.contains(blank.getId()));
        assertFalse(matched.contains(never.getId()));
        assertFalse(matched.contains(otherLibrary.getId()));

        CatalogFilterService.BookCatalogFilter both = query(token);
        both.libraryCheckedOlder = "MSU";
        both.libraryCheckedOlderDays = 90;
        both.libraryLookupError = "MSU";
        List<Long> oldErrors = ids(catalogFilterService.bookSummaries(both, null, true));
        assertTrue(oldErrors.contains(staleFailed.getId()));
        assertFalse(oldErrors.contains(failed.getId()));
        assertFalse(oldErrors.contains(never.getId()));
        assertFalse(oldErrors.contains(notHeld.getId()));

        CatalogFilterService.BookCatalogFilter unknown = query(token);
        unknown.libraryLookupError = "NOPE";
        List<Long> unconstrained = ids(catalogFilterService.bookSummaries(unknown, null, true));
        assertTrue(unconstrained.contains(failed.getId()));
        assertTrue(unconstrained.contains(never.getId()));
        assertTrue(unconstrained.contains(notHeld.getId()));
    }

    @Test
    void authorSummariesAndMostRecentWithOtherChips() {
        String token = "AuthorFilter" + UUID.randomUUID().toString().replace("-", "");
        Author recent = authorRepository.save(authorNamed(token + " recent"));
        Author older = authorRepository.save(authorNamed(token + " older"));
        Author noBooks = authorRepository.save(authorNamed(token + " none"));
        recent.setGrokipediaUrl("-");
        older.setGrokipediaUrl("https://grokipedia.com/page/Example");
        authorRepository.save(recent);
        authorRepository.save(older);

        Title recentBook = book(token + " recent book", recent, null, null);
        recentBook.setDateAddedToLibrary(LocalDateTime.of(2026, 9, 30, 15, 0));
        Title olderBook = book(token + " older book", older, null, null);
        olderBook.setDateAddedToLibrary(LocalDateTime.of(2020, 1, 1, 0, 0));
        bookRepository.save(recentBook);
        bookRepository.save(olderBook);

        CatalogFilterService.AuthorCatalogFilter mostRecent = new CatalogFilterService.AuthorCatalogFilter();
        mostRecent.mostRecent = true;
        mostRecent.withoutGrokipedia = true;
        List<Long> ids = authorIds(catalogFilterService.authorSummaries(mostRecent, null));
        assertTrue(ids.contains(recent.getId()));
        assertFalse(ids.contains(older.getId()));
        assertFalse(ids.contains(noBooks.getId()));

        CatalogFilterService.AuthorCatalogFilter described = new CatalogFilterService.AuthorCatalogFilter();
        described.withoutDescription = true;
        described.zeroBooks = true;
        List<Long> none = authorIds(catalogFilterService.authorSummaries(described, null));
        assertTrue(none.contains(noBooks.getId()));
        assertFalse(none.contains(recent.getId()));

        Author inverted = authorRepository.save(authorNamed("Simpson, " + token));
        Author ready = authorRepository.save(authorNamed(token + " Ready"));
        CatalogFilterService.AuthorCatalogFilter names = new CatalogFilterService.AuthorCatalogFilter();
        names.notCanonical = true;
        List<Long> nameIds = authorIds(catalogFilterService.authorSummaries(names, null));
        assertTrue(nameIds.contains(inverted.getId()));
        assertFalse(nameIds.contains(ready.getId()));
        assertFalse(nameIds.contains(recent.getId()));
    }

    @Test
    void authorSummariesMatchNameOrAlternateName() {
        String token = "NameSearch" + UUID.randomUUID().toString().replace("-", "");
        Author byName = authorRepository.save(authorNamed(token + " Augustine"));
        Author byAlternate = authorNamed("Plain Catalog " + token);
        byAlternate.setAlternateNames(List.of("Saint " + token + " of Hippo"));
        byAlternate = authorRepository.save(byAlternate);
        Author other = authorRepository.save(authorNamed("Unrelated " + UUID.randomUUID()));

        CatalogFilterService.AuthorCatalogFilter byPrimary = new CatalogFilterService.AuthorCatalogFilter();
        byPrimary.query = "  " + token.toLowerCase() + " augustine  ";
        List<Long> primaryIds = authorIds(catalogFilterService.authorSummaries(byPrimary, null));
        assertTrue(primaryIds.contains(byName.getId()));
        assertFalse(primaryIds.contains(byAlternate.getId()));
        assertFalse(primaryIds.contains(other.getId()));

        CatalogFilterService.AuthorCatalogFilter byAlt = new CatalogFilterService.AuthorCatalogFilter();
        byAlt.query = "saint " + token;
        List<Long> altIds = authorIds(catalogFilterService.authorSummaries(byAlt, null));
        assertTrue(altIds.contains(byAlternate.getId()));
        assertFalse(altIds.contains(byName.getId()));
        assertFalse(altIds.contains(other.getId()));

        byName.setGrokipediaUrl("https://grokipedia.com/page/Example");
        authorRepository.save(byName);
        CatalogFilterService.AuthorCatalogFilter narrowed = new CatalogFilterService.AuthorCatalogFilter();
        narrowed.query = token;
        narrowed.withoutGrokipedia = true;
        List<Long> narrowedIds = authorIds(catalogFilterService.authorSummaries(narrowed, null));
        assertTrue(narrowedIds.contains(byAlternate.getId()));
        assertFalse(narrowedIds.contains(byName.getId()));
        assertFalse(narrowedIds.contains(other.getId()));
    }

    @Test
    void musicFieldsRoundTripSearchAndItemTypeFilter() throws Exception {
        String token = "Music" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));

        Title hymn = book(token + " Adoro", author, "plot", "desc");
        hymn.setItemType(ItemType.MUSIC);
        hymn.setAdditionalAuthors(List.of("Thomas Aquinas"));
        hymn.setFeastDay(List.of("Corpus " + token));
        hymn.setSatb(List.of("Soprano", "Alto"));
        hymn = bookRepository.saveAndFlush(hymn);

        Title novel = bookRepository.saveAndFlush(book(token + " Novel", author, "plot", "desc"));

        Title reloaded = bookRepository.findById(hymn.getId()).orElseThrow();
        assertEquals(ItemType.MUSIC, reloaded.getItemType());
        assertEquals(List.of("Corpus " + token), reloaded.getFeastDay());
        assertEquals(ItemType.LITERATURE, bookRepository.findById(novel.getId()).orElseThrow().getItemType());

        CatalogFilterService.BookCatalogFilter music = query(token);
        music.itemTypes = List.of(ItemType.MUSIC);
        assertEquals(List.of(hymn.getId()), ids(catalogFilterService.bookSummaries(music, null, true)));

        CatalogFilterService.BookCatalogFilter literature = query(token);
        literature.itemTypes = List.of(ItemType.LITERATURE);
        assertEquals(List.of(novel.getId()), ids(catalogFilterService.bookSummaries(literature, null, true)));

        assertTrue(ids(catalogFilterService.bookSummaries(query("corpus " + token), null, true)).contains(hymn.getId()));
        assertTrue(ids(catalogFilterService.bookSummaries(query("thomas aquinas"), null, true)).contains(hymn.getId()));

        String body = mockMvc.perform(get("/api/books/filtered-summaries")
                        .param("q", token)
                        .param("itemType", "music,bogus"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<BookSummaryDto> rows = objectMapper.readValue(body, new TypeReference<>() {});
        assertEquals(List.of(hymn.getId()), ids(rows));
    }

    @Test
    void ecclesiasticalApprovalsReloadFromJsonAndMatchSearch() {
        String token = "Approval" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));
        Title missal = book(token + " Missal", author, "plot", "desc");
        EcclesiasticalApproval imprimatur = new EcclesiasticalApproval(
                EcclesiasticalApprovalType.IMPRIMATUR,
                "Francis Cardinal Spellman",
                "Archbishop of New York",
                "Archdiocese of New York",
                "1954-03-19",
                "Granted for 1948 ed.");
        EcclesiasticalApproval nihil = new EcclesiasticalApproval(
                EcclesiasticalApprovalType.NIHIL_OBSTAT,
                "John M. A. Fearns",
                null,
                null,
                "1954",
                null);
        missal.setEcclesiasticalApprovals(List.of(imprimatur, nihil));
        missal = bookRepository.saveAndFlush(missal);
        entityManager.clear();

        Title reloaded = bookRepository.findById(missal.getId()).orElseThrow();
        assertEquals(List.of(imprimatur, nihil), reloaded.getEcclesiasticalApprovals());
        assertTrue(ids(catalogFilterService.bookSummaries(query("spellman"), null, true)).contains(missal.getId()));
        assertTrue(ids(catalogFilterService.bookSummaries(query("Fearns"), null, true)).contains(missal.getId()));
        assertFalse(ids(catalogFilterService.bookSummaries(query(token + " no-such-censor"), null, true))
                .contains(missal.getId()));
    }

    @Test
    void massPartFilterMatchesOneElementOrUnset() throws Exception {
        String token = "MassPart" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));

        Title kyrie = book(token + " Kyrie", author, "plot", "desc");
        kyrie.setItemType(ItemType.MUSIC);
        kyrie.setMassPart(List.of("Kyrie"));
        kyrie = bookRepository.saveAndFlush(kyrie);

        Title both = book(token + " Both", author, "plot", "desc");
        both.setItemType(ItemType.MUSIC);
        both.setMassPart(List.of("Gloria", "Kyrie"));
        both = bookRepository.saveAndFlush(both);

        Title patri = book(token + " Patri", author, "plot", "desc");
        patri.setItemType(ItemType.MUSIC);
        patri.setMassPart(List.of("Gloria Patri"));
        patri = bookRepository.saveAndFlush(patri);

        Title communion = book(token + " Communion", author, "plot", "desc");
        communion.setItemType(ItemType.MUSIC);
        communion.setMassPart(List.of("Communion"));
        communion = bookRepository.saveAndFlush(communion);

        Title missing = bookRepository.saveAndFlush(book(token + " Missing", author, "plot", "desc"));

        Title empty = book(token + " Empty", author, "plot", "desc");
        empty.setItemType(ItemType.MUSIC);
        empty = bookRepository.saveAndFlush(empty);
        entityManager.detach(empty);
        entityManager.createNativeQuery("UPDATE book SET mass_part = CAST('{}' AS text[]) WHERE id = :id")
                .setParameter("id", empty.getId())
                .executeUpdate();
        String stored = (String) entityManager.createNativeQuery("""
                SELECT CASE
                    WHEN mass_part IS NULL THEN 'null'
                    WHEN cardinality(mass_part) = 0 THEN 'empty'
                    ELSE 'filled'
                END
                FROM book WHERE id = :id
                """)
                .setParameter("id", empty.getId())
                .getSingleResult();
        assertEquals("empty", stored);

        CatalogFilterService.BookCatalogFilter kyrieOnly = query(token);
        kyrieOnly.massParts = List.of("kyrie");
        assertEquals(
                List.of(kyrie.getId(), both.getId()),
                ids(catalogFilterService.bookSummaries(kyrieOnly, null, true)));

        CatalogFilterService.BookCatalogFilter gloria = query(token);
        gloria.massParts = List.of("Gloria");
        assertEquals(List.of(both.getId()), ids(catalogFilterService.bookSummaries(gloria, null, true)));

        CatalogFilterService.BookCatalogFilter unset = query(token);
        unset.massPartUnset = true;
        assertEquals(
                List.of(missing.getId(), empty.getId()),
                ids(catalogFilterService.bookSummaries(unset, null, true)));

        CatalogFilterService.BookCatalogFilter either = query(token);
        either.massParts = List.of("Kyrie");
        either.massPartUnset = true;
        assertEquals(
                List.of(kyrie.getId(), both.getId(), missing.getId(), empty.getId()),
                ids(catalogFilterService.bookSummaries(either, null, true)));

        String body = mockMvc.perform(get("/api/books/filtered-summaries")
                        .param("q", token)
                        .param("massPart", "Kyrie,unset"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<BookSummaryDto> rows = objectMapper.readValue(body, new TypeReference<>() {});
        assertEquals(
                List.of(kyrie.getId(), both.getId(), missing.getId(), empty.getId()),
                ids(rows));
        assertFalse(ids(rows).contains(patri.getId()));
        assertFalse(ids(rows).contains(communion.getId()));

        String parts = mockMvc.perform(get("/api/books/mass-parts"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> names = objectMapper.readValue(parts, new TypeReference<>() {});
        assertTrue(names.contains("Kyrie"));
        assertTrue(names.contains("Gloria Patri"));
        assertFalse(names.contains("unset"));
        assertFalse(names.stream().anyMatch(name -> name == null || name.isBlank()));
    }

    @Test
    void missingLineFiltersIgnoreLocationAndPatchWritesOnlyThoseColumns() throws Exception {
        String token = "Lines" + UUID.randomUUID().toString().replace("-", "");
        Author author = authorRepository.save(authorNamed("Author " + token));

        Title ready = book(token + " ready", author, null, null);
        ready.setFreeTextUrl("https://example.com/" + token + "/ready");
        ready.setFirstLineLocation("Prologue");
        ready = bookRepository.save(ready);

        Title hasLine = book(token + " has line", author, null, null);
        hasLine.setFreeTextUrl("https://example.com/" + token + "/line");
        hasLine.setIncipit("  It was day.  ");
        hasLine = bookRepository.save(hasLine);

        Title spaces = book(token + " spaces", author, null, null);
        spaces.setFreeTextUrl("https://example.com/" + token + "/spaces");
        spaces.setIncipit("   ");
        spaces.setExplicit("  ");
        spaces = bookRepository.save(spaces);

        Title approved = book(token + " approved", author, null, null);
        approved.setFreeTextUrl("https://example.com/" + token + "/approved");
        approved.setEcclesiasticalApprovals(List.of(new EcclesiasticalApproval(
                EcclesiasticalApprovalType.NIHIL_OBSTAT, "Spellman", null, null, "1950", null)));
        approved = bookRepository.save(approved);

        Title hasEnding = book(token + " ending", author, null, null);
        hasEnding.setFreeTextUrl("https://example.com/" + token + "/ending");
        hasEnding.setExplicit("Amen.");
        hasEnding = bookRepository.save(hasEnding);

        Title music = book(token + " music", author, null, null);
        music.setItemType(ItemType.MUSIC);
        music.setFreeTextUrl("https://example.com/" + token + "/music");
        music = bookRepository.save(music);

        Title noLink = book(token + " no link", author, null, null);
        noLink = bookRepository.save(noLink);

        Title keepPlot = book(token + " plot", author, "Keep this plot.", null);
        keepPlot.setFreeTextUrl("https://example.com/" + token + "/plot");
        keepPlot.setIncipit("Old opening");
        keepPlot.setExplicit("Old ending");
        keepPlot = bookRepository.save(keepPlot);
        entityManager.flush();

        CatalogFilterService.BookCatalogFilter missing = query(token);
        missing.freeText = true;
        missing.itemTypes = List.of(ItemType.LITERATURE);
        missing.noEcclesiasticalApprovals = true;
        missing.noIncipit = true;
        missing.noExplicit = true;
        assertEquals(
                List.of(ready.getId(), spaces.getId()).stream().sorted().toList(),
                ids(catalogFilterService.bookSummaries(missing, null, true)));

        String body = mockMvc.perform(get("/api/books/filtered-summaries")
                        .param("q", token)
                        .param("freeText", "true")
                        .param("itemType", "literature")
                        .param("noEcclesiasticalApprovals", "true")
                        .param("noIncipit", "true")
                        .param("noExplicit", "true"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        List<BookSummaryDto> rows = objectMapper.readValue(body, new TypeReference<List<BookSummaryDto>>() {});
        assertEquals(
                Set.of(ready.getId(), spaces.getId()),
                rows.stream().map(BookSummaryDto::getId).collect(Collectors.toSet()));

        BookLinesPatchDto patch = new BookLinesPatchDto();
        patch.setOpeningKnown(true);
        patch.setIncipit("It  was  Night.");
        patch.setFirstLineLocation("Prologue");
        patch.setEcclesiasticalApprovals(List.of(new EcclesiasticalApproval(
                EcclesiasticalApprovalType.NIHIL_OBSTAT, "Spellman", null, null, "1950", null)));
        patch.setEndingKnown(true);
        patch.setExplicit("Amen.");
        BookDto stored = bookLinesCarouselService.patchLines(keepPlot.getId(), patch);
        assertEquals("It  was  Night.", stored.getIncipit());
        assertEquals("Prologue", stored.getFirstLineLocation());
        assertEquals("Amen.", stored.getExplicit());
        assertEquals(1, stored.getEcclesiasticalApprovals().size());
        assertEquals("Keep this plot.", stored.getPlotSummary());

        BookLinesPatchDto endingOnly = new BookLinesPatchDto();
        endingOnly.setEndingKnown(true);
        endingOnly.setExplicit("   ");
        bookLinesCarouselService.patchLines(keepPlot.getId(), endingOnly);
        entityManager.clear();
        Title afterEnding = bookRepository.findById(keepPlot.getId()).orElseThrow();
        assertEquals("It  was  Night.", afterEnding.getIncipit());
        assertEquals("Prologue", afterEnding.getFirstLineLocation());
        assertNull(afterEnding.getExplicit());
        assertEquals("Keep this plot.", afterEnding.getPlotEssay());

        BookLinesPatchDto clearOpening = new BookLinesPatchDto();
        clearOpening.setOpeningKnown(true);
        clearOpening.setIncipit("  ");
        clearOpening.setFirstLineLocation("Chapter 1");
        bookLinesCarouselService.patchLines(keepPlot.getId(), clearOpening);
        entityManager.clear();
        Title cleared = bookRepository.findById(keepPlot.getId()).orElseThrow();
        assertNull(cleared.getIncipit());
        assertNull(cleared.getFirstLineLocation());
        assertNull(cleared.getEcclesiasticalApprovals());
        assertNull(cleared.getExplicit());

        BookLinesPatchDto empty = new BookLinesPatchDto();
        Long plotId = keepPlot.getId();
        assertThrows(IllegalArgumentException.class,
                () -> bookLinesCarouselService.patchLines(plotId, empty));
        assertNull(bookLinesCarouselService.patchLines(-1L, endingOnly));
    }

    private static CatalogFilterService.BookCatalogFilter query(String text) {
        CatalogFilterService.BookCatalogFilter filter = new CatalogFilterService.BookCatalogFilter();
        filter.query = text;
        return filter;
    }

    private static Author authorNamed(String name) {
        Author author = new Author();
        author.setName(name);
        return author;
    }

    private static Title book(String title, Author author, String plot, String description) {
        Title book = new Title();
        book.setTitle(title);
        book.setAuthor(author);
        book.setStatus(BookStatus.ACTIVE);
        book.setDateAddedToLibrary(LocalDateTime.of(2026, 9, 30, 12, 0));
        book.setPlotEssay(plot);
        book.setDetailedDescription(description);
        return book;
    }

    private void savePrice(Title book, BigDecimal dollars, String lookupError) {
        BookPrice price = new BookPrice();
        price.setBook(book);
        price.setCover(BookCoverType.HARDCOVER);
        price.setPriceDollars(dollars);
        price.setLookupError(lookupError);
        price.setLookedUpAt(LocalDateTime.now(ZoneOffset.UTC));
        bookPriceRepository.save(price);
    }

    private static String proper() {
        return "x".repeat(CatalogFilterService.PROPER_TEXT_MIN_CHARS);
    }

    private static List<Long> ids(List<BookSummaryDto> summaries) {
        return summaries.stream().map(BookSummaryDto::getId).sorted().toList();
    }

    private static List<Long> authorIds(List<AuthorSummaryDto> summaries) {
        return summaries.stream().map(AuthorSummaryDto::getId).toList();
    }
}
