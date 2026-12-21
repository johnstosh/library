/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.freetext;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.RejectedUrl;
import com.muczynski.library.dto.FreeTextBulkLookupResultDto;
import com.muczynski.library.exception.LibraryException;
import com.muczynski.library.repository.BookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FreeTextLookupServiceTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private FreeTextProvider mockProvider1;

    @Mock
    private FreeTextProvider mockProvider2;

    private FreeTextLookupService service;

    @BeforeEach
    void setUp() {
        // Set up provider priorities
        when(mockProvider1.getProviderName()).thenReturn("Provider1");
        when(mockProvider1.getPriority()).thenReturn(10);

        when(mockProvider2.getProviderName()).thenReturn("Provider2");
        when(mockProvider2.getPriority()).thenReturn(20);

        // Create service with mocked providers
        List<FreeTextProvider> providers = new ArrayList<>(Arrays.asList(mockProvider1, mockProvider2));
        service = new FreeTextLookupService(bookRepository, providers);
        service.init(); // This sorts providers by priority
    }

    @Test
    void lookupBook_findsUrlFromFirstProvider() {
        String title = "Uncached Title " + java.util.UUID.randomUUID();
        Title book = createBook(1L, title, "Jane Austen");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq(title), eq("Jane Austen")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://example.com/book", result.getFreeTextUrl());
        assertEquals("Provider1", result.getProviderName());
        assertEquals(1, result.getProvidersSearched().size());
        verify(mockProvider2, never()).search(anyString(), anyString());
    }

    @Test
    void lookupBook_fallsBackToSecondProvider() {
        Title book = createBook(1L, "Some Book", "Some Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq("Some Book"), eq("Some Author")))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider2.search(eq("Some Book"), eq("Some Author")))
                .thenReturn(FreeTextLookupResult.success("Provider2", "https://example2.com/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://example2.com/book", result.getFreeTextUrl());
        assertEquals("Provider2", result.getProviderName());
        assertEquals(2, result.getProvidersSearched().size());
    }

    @Test
    void lookupBook_returnsErrorWhenNoProviderFindsUrl() {
        Title book = createBook(1L, "Obscure Book", "Unknown Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider2.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.error("Provider2", "Not found"));

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("Not found in any provider", result.getErrorMessage());
        assertEquals(2, result.getProvidersSearched().size());
        verify(bookRepository).save(argThat(saved -> saved.getFreeTextLastSearched() != null));
    }

    @Test
    void lookupBook_skipsTemporaryTitle() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("2025-01-15_123456_book.jpg");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("Temporary title - skipped", result.getErrorMessage());
        assertTrue(result.getProvidersSearched().isEmpty());
        verify(mockProvider1, never()).search(anyString(), anyString());
        verify(bookRepository, never()).save(any());
    }

    @Test
    void lookupBook_throwsExceptionWhenBookNotFound() {
        when(bookRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(LibraryException.class, () -> service.lookupBook(999L));
    }

    @Test
    void lookupBook_handlesBookWithoutAuthor() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Anonymous Book");
        book.setAuthor(null);

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq("Anonymous Book"), isNull()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertNull(result.getAuthorName());
    }

    @Test
    void discoverUrls_doesNotSaveTheBook() {
        String title = "Uncached Title " + java.util.UUID.randomUUID();
        when(mockProvider1.search(eq(title), eq("Jane Austen")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/book"));

        FreeTextLookupService.Discovery discovery = service.discoverUrls(List.of(title), List.of("Jane Austen"));

        assertEquals("https://example.com/book", discovery.getUrls());
        assertEquals("Provider1", discovery.getProviderName());
        verify(bookRepository, never()).save(any());
        verify(mockProvider2, never()).search(anyString(), anyString());
    }

    @Test
    void lookupBooks_processesMultipleBooks() {
        Title book1 = createBook(1L, "Book One", "Author One");
        Title book2 = createBook(2L, "Book Two", "Author Two");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book1));
        when(bookRepository.findById(2L)).thenReturn(Optional.of(book2));

        when(mockProvider1.search(eq("Book One"), eq("Author One")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/book1"));
        when(mockProvider1.search(eq("Book Two"), eq("Author Two")))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider2.search(eq("Book Two"), eq("Author Two")))
                .thenReturn(FreeTextLookupResult.error("Provider2", "Not found"));

        when(bookRepository.save(any(Title.class))).thenReturn(book1);

        List<FreeTextBulkLookupResultDto> results = service.lookupBooks(Arrays.asList(1L, 2L));

        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess());
        assertFalse(results.get(1).isSuccess());
    }

    @Test
    void lookupBooks_handlesExceptionForSingleBook() {
        when(bookRepository.findById(1L)).thenThrow(new RuntimeException("Database error"));

        List<FreeTextBulkLookupResultDto> results = service.lookupBooks(Arrays.asList(1L));

        assertEquals(1, results.size());
        assertFalse(results.get(0).isSuccess());
        assertTrue(results.get(0).getErrorMessage().contains("Error"));
    }

    @Test
    void lookupBook_updatesBookWithFoundUrl() {
        Title book = createBook(1L, "Test Book", "Test Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/book"));
        when(bookRepository.save(any(Title.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.lookupBook(1L);

        verify(bookRepository).save(argThat(savedBook ->
                "https://example.com/book".equals(savedBook.getFreeTextUrl()) &&
                savedBook.getLastModified() != null &&
                savedBook.getFreeTextLastSearched() != null
        ));
    }

    @Test
    void getProviderNames_returnsProvidersInPriorityOrder() {
        List<String> names = service.getProviderNames();

        assertEquals(2, names.size());
        assertEquals("Provider1", names.get(0)); // Priority 10
        assertEquals("Provider2", names.get(1)); // Priority 20
    }

    @Test
    void lookupBook_acceptsUrlWhenDomainMatchesExpected() {
        Title book = createBook(1L, "Test Book", "Test Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.getExpectedDomains()).thenReturn(List.of("example.com"));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://www.example.com/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://www.example.com/book", result.getFreeTextUrl());
        assertEquals("Provider1", result.getProviderName());
    }

    @Test
    void lookupBook_rejectsUrlWhenDomainDoesNotMatchExpected() {
        Title book = createBook(1L, "Test Book", "Test Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        // Provider1 expects gutenberg.org but returns adobe.com
        when(mockProvider1.getExpectedDomains()).thenReturn(List.of("gutenberg.org"));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://adobe.com/bad-url"));
        // Provider2 has no domain restrictions and succeeds
        when(mockProvider2.getExpectedDomains()).thenReturn(List.of());
        when(mockProvider2.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider2", "https://archive.org/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        // Should fall back to Provider2 since Provider1's URL didn't match expected domain
        assertTrue(result.isSuccess());
        assertEquals("https://archive.org/book", result.getFreeTextUrl());
        assertEquals("Provider2", result.getProviderName());
        assertEquals(2, result.getProvidersSearched().size());
    }

    @Test
    void lookupBook_acceptsAnyUrlWhenNoExpectedDomains() {
        Title book = createBook(1L, "Test Book", "Test Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        // Provider has no expected domains (empty list)
        when(mockProvider1.getExpectedDomains()).thenReturn(List.of());
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://random-site.com/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://random-site.com/book", result.getFreeTextUrl());
    }

    @Test
    void lookupBook_keepsExistingUrlWhenAlgorithmFindsOnlyOneOfTwo() {
        Title book = createBook(1L, "Some Unique Title " + java.util.UUID.randomUUID(), "Some Author");
        book.setFreeTextUrl("https://archive.org/details/book https://www.ewtn.com/catholicism/library/book-1");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://www.ewtn.com/catholicism/library/book-1"));

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertThatUrlsContain(result.getFreeTextUrl(),
                "https://archive.org/details/book",
                "https://www.ewtn.com/catholicism/library/book-1");
        verify(bookRepository).save(argThat(saved ->
                saved.getFreeTextLastSearched() != null
                        && saved.getFreeTextUrl().contains("https://archive.org/details/book")));
    }

    @Test
    void lookupBook_cacheHitMergesInsteadOfReplacingExistingUrls() {
        Title book = createBook(1L, "The Wisdom of Father Brown", "Gilbert Keith Chesterton");
        book.setFreeTextUrl(
                "https://archive.org/details/wisdomfatherbro01chesgoog "
                        + "https://www.ewtn.com/catholicism/library/wisdom-of-fr-brown-10889");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("Cache", result.getProviderName());
        assertThatUrlsContain(result.getFreeTextUrl(),
                "https://archive.org/details/wisdomfatherbro01chesgoog",
                "https://www.ewtn.com/catholicism/library/wisdom-of-fr-brown-10889");
        verify(mockProvider1, never()).search(anyString(), anyString());
        verify(bookRepository).save(argThat(saved -> saved.getFreeTextLastSearched() != null
                && saved.getFreeTextUrl().contains("https://archive.org/details/wisdomfatherbro01chesgoog")));
    }

    @Test
    void lookupBook_failsWhenAllProvidersReturnInvalidDomains() {
        // Use UUID to ensure this title is never in the global cache
        String uniqueTitle = "Domain Validation Test " + java.util.UUID.randomUUID();
        Title book = createBook(1L, uniqueTitle, "Test Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        // Both providers return URLs with wrong domains
        when(mockProvider1.getExpectedDomains()).thenReturn(List.of("gutenberg.org"));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://adobe.com/bad"));
        when(mockProvider2.getExpectedDomains()).thenReturn(List.of("archive.org"));
        when(mockProvider2.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.success("Provider2", "https://malicious.com/bad"));

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("Not found in any provider", result.getErrorMessage());
        verify(bookRepository).save(argThat(saved -> saved.getFreeTextLastSearched() != null
                && saved.getFreeTextUrl() == null));
    }

    private static void assertThatUrlsContain(String field, String... expected) {
        java.util.List<String> actual = FreeTextLookupCache.extractUrls(field);
        for (String url : expected) {
            assertTrue(actual.stream().anyMatch(url::equalsIgnoreCase),
                    "Expected " + url + " in " + field);
        }
    }

    @Test
    void lookupBook_cachedNotFoundDoesNotBlockProviderSearch() {
        // "Rediscover Catholicism" by Matthew Kelly is a compiled-in "not found" entry.
        // A librarian running the tool must still reach the providers.
        Title book = createBook(1L, "Rediscover Catholicism", "Matthew Kelly");
        assertEquals("", FreeTextLookupCache.lookup("Matthew Kelly", "Rediscover Catholicism"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.getExpectedDomains()).thenReturn(List.of());
        when(mockProvider1.search(eq("Rediscover Catholicism"), eq("Matthew Kelly")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/rediscover"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("Provider1", result.getProviderName());
        assertEquals("https://example.com/rediscover", result.getFreeTextUrl());
        verify(mockProvider1).search("Rediscover Catholicism", "Matthew Kelly");
    }

    @Test
    void lookupBook_cachedNotFoundAndProvidersMissReportsNotFoundInAnyProvider() {
        Title book = createBook(1L, "Rediscover Catholicism", "Matthew Kelly");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider2.search(anyString(), anyString()))
                .thenReturn(FreeTextLookupResult.error("Provider2", "Not found"));

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("Not found in any provider", result.getErrorMessage());
        assertEquals(List.of("Provider1", "Provider2"), result.getProvidersSearched());
    }

    private Title createBook(Long id, String title, String authorName) {
        Title book = new Title();
        book.setId(id);
        book.setTitle(title);

        if (authorName != null) {
            Author author = new Author();
            author.setName(authorName);
            book.setAuthor(author);
        }

        return book;
    }

    @Test
    void lookupBook_triesAlternateAuthorWhenPrimaryMisses() {
        String title = "Uncached Confessions " + java.util.UUID.randomUUID();
        Title book = createBook(1L, title, "Aurelius Augustinus");
        book.getAuthor().setAlternateNames(List.of("Saint Augustine"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq(title), eq("Aurelius Augustinus")))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider1.search(eq(title), eq("Saint Augustine")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/confessions"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://example.com/confessions", result.getFreeTextUrl());
        assertEquals("Aurelius Augustinus", result.getAuthorName());
        verify(mockProvider2, never()).search(anyString(), anyString());
    }

    @Test
    void lookupBook_noAlternateTitle_usesOnlyPrimaryUnchanged() {
        Title book = createBook(1L, "Uncached Title", "Jane Austen");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq("Uncached Title"), eq("Jane Austen")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://example.com/book", result.getFreeTextUrl());
        verify(mockProvider1).search(eq("Uncached Title"), any());
        verify(mockProvider2, never()).search(anyString(), anyString());
    }

    @Test
    void lookupBook_withAlternateTitle_searchesBothAndMergesUrls() {
        Title book = createBook(1L, "Primary Title", "Some Author");
        book.setAlternateTitles(List.of("Alternate Title"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        // primary fails, alternate succeeds
        when(mockProvider1.search(eq("Primary Title"), eq("Some Author")))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider1.search(eq("Alternate Title"), eq("Some Author")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/alt-book"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://example.com/alt-book", result.getFreeTextUrl());
        assertEquals("Primary Title", result.getBookTitle());
        verify(mockProvider1, times(2)).search(anyString(), anyString());
    }

    @Test
    void lookupBook_withAlternateTitle_successIfAnyTitleYieldsUrl() {
        Title book = createBook(1L, "Primary Title", "Some Author");
        book.setAlternateTitles(List.of("Alt Title"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq("Primary Title"), any()))
                .thenReturn(FreeTextLookupResult.error("Provider1", "Not found"));
        when(mockProvider1.search(eq("Alt Title"), any()))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://example.com/from-alt"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
    }

    @Test
    void lookupBook_dropsARejectedGutenbergUrlAndKeepsTheStoredLink() {
        Title book = createBook(1L, "City of God", "Augustine");
        book.setFreeTextUrl("https://already.example/keep");
        book.setInvalidFreeTextUrls(List.of(new RejectedUrl(
                "https://gutenberg.org/1", "wrong edition", null, null)));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq("City of God"), eq("Augustine")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://gutenberg.org/1"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("https://already.example/keep", book.getFreeTextUrl());
    }

    @Test
    void lookupBook_dropsARejectedLibriVoxUrl() {
        Title book = createBook(1L, "City of God", "Augustine");
        book.setInvalidFreeAudioUrls(List.of(new RejectedUrl(
                "https://librivox.org/city-of-god", "wrong reading", null, null)));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.getProviderName()).thenReturn("LibriVox");
        when(mockProvider1.search(eq("City of God"), eq("Augustine")))
                .thenReturn(FreeTextLookupResult.success("LibriVox", "https://librivox.org/city-of-god"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertNull(book.getFreeTextUrl());
    }

    @Test
    void lookupBook_keepsAGutenbergUrlThatIsOnlyOnTheAudioList() {
        Title book = createBook(1L, "City of God", "Augustine");
        book.setInvalidFreeAudioUrls(List.of(new RejectedUrl(
                "https://gutenberg.org/1", "wrong edition", null, null)));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(mockProvider1.search(eq("City of God"), eq("Augustine")))
                .thenReturn(FreeTextLookupResult.success("Provider1", "https://gutenberg.org/1"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        FreeTextBulkLookupResultDto result = service.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://gutenberg.org/1", book.getFreeTextUrl());
    }
}
