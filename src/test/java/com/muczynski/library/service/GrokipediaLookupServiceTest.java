/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.RejectedUrl;
import com.muczynski.library.dto.GrokipediaLookupResultDto;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GrokipediaLookupServiceTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private AuthorRepository authorRepository;

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private AskGrok askGrok;

    @InjectMocks
    private GrokipediaLookupService grokipediaLookupService;

    @Test
    void generateGrokipediaUrl_replacesSpacesWithUnderscores() {
        String url = grokipediaLookupService.generateGrokipediaUrl("Little Women");
        assertEquals("https://grokipedia.com/page/Little_Women", url);
    }

    @Test
    void generateGrokipediaUrl_handlesAuthorName() {
        String url = grokipediaLookupService.generateGrokipediaUrl("Louisa May Alcott");
        assertEquals("https://grokipedia.com/page/Louisa_May_Alcott", url);
    }

    @Test
    void generateGrokipediaUrl_trimsWhitespace() {
        String url = grokipediaLookupService.generateGrokipediaUrl("  The Hobbit  ");
        assertEquals("https://grokipedia.com/page/The_Hobbit", url);
    }

    @Test
    void checkUrlExists_returnsTrueFor200() {
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));

        boolean exists = grokipediaLookupService.checkUrlExists("https://grokipedia.com/page/Test");
        assertTrue(exists);
    }

    @Test
    void findQuickUrl_returnsTheFirstWorkingPageAndDoesNotSave() {
        when(restTemplate.exchange(eq("https://grokipedia.com/page/Missing"), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(restTemplate.exchange(eq("https://grokipedia.com/page/Little_Women"), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));

        String url = grokipediaLookupService.findQuickUrl(List.of("Missing", "Little Women"));

        assertEquals("https://grokipedia.com/page/Little_Women", url);
        verify(bookRepository, never()).save(any());
        verify(authorRepository, never()).save(any());
    }

    @Test
    void findQuickUrl_returnsNullWhenNoPageExists() {
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertNull(grokipediaLookupService.findQuickUrl(List.of("Missing Title")));
        verify(bookRepository, never()).save(any());
    }

    @Test
    void findQuickUrls_returnsEveryWorkingPageIncludingAnAlternateTitle() {
        when(restTemplate.exchange(eq("https://grokipedia.com/page/Little_Women"), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(restTemplate.exchange(eq("https://grokipedia.com/page/Good_Wives"), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));

        List<String> urls = grokipediaLookupService.findQuickUrls(List.of("Little Women", "Good Wives"));

        assertEquals(List.of(
                "https://grokipedia.com/page/Little_Women",
                "https://grokipedia.com/page/Good_Wives"), urls);
        verify(bookRepository, never()).save(any());
        verify(authorRepository, never()).save(any());
    }

    @Test
    void namesToSearch_keepsThePrimaryNameAndEachDistinctAlternate() {
        Author author = new Author();
        author.setName("Mark Twain");
        author.setAlternateNames(List.of("Mark Twain", "Samuel Clemens"));

        assertEquals(List.of("Mark Twain", "Samuel Clemens"), Author.namesToSearch(author));
    }

    @Test
    void checkUrlExists_returnsFalseFor404() {
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        boolean exists = grokipediaLookupService.checkUrlExists("https://grokipedia.com/page/NonExistent");
        assertFalse(exists);
    }

    @Test
    void lookupBook_successfulLookup() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Little Women");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Little_Women"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Little_Women", result.getGrokipediaUrl());
        assertEquals("Little Women", result.getName());
        verify(bookRepository).save(argThat(b ->
            "https://grokipedia.com/page/Little_Women".equals(b.getGrokipediaUrl())));
    }

    @Test
    void lookupBook_stripsCopySuffixBeforeGeneratingUrl() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Catechism of the Catholic Church, c. 3");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Catechism_of_the_Catholic_Church"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Catechism_of_the_Catholic_Church", result.getGrokipediaUrl());
        assertEquals("Catechism of the Catholic Church, c. 3", result.getName());
        verify(restTemplate, never()).exchange(
                eq("https://grokipedia.com/page/Catechism_of_the_Catholic_Church,_c._3"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class));
    }

    @Test
    void lookupBook_slow_asksGrokWithTitleWithoutCopySuffix() {
        Title book = bookWithAuthor(1L, "Catechism of the Catholic Church, c. 3", "Catholic Church");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForBook("Catechism of the Catholic Church", "Catholic Church"))
                .thenReturn(List.of());
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        grokipediaLookupService.lookupBook(1L, true);

        verify(askGrok).suggestGrokipediaUrlsForBook("Catechism of the Catholic Church", "Catholic Church");
        verify(askGrok, never()).suggestGrokipediaUrlsForBook(
                eq("Catechism of the Catholic Church, c. 3"), any());
    }

    @Test
    void lookupBook_urlNotFound() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Some Obscure Book");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertNull(result.getGrokipediaUrl());
        assertTrue(result.getErrorMessage().contains("No Grokipedia page found"));
        verify(bookRepository, never()).save(any());
        verify(askGrok, never()).suggestGrokipediaUrlsForBook(any(), any());
    }

    @Test
    void lookupBook_emptyTitle() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("Title has no title", result.getErrorMessage());
    }

    @Test
    void lookupAuthor_successfulLookup() {
        Author author = new Author();
        author.setId(1L);
        author.setName("Louisa May Alcott");

        when(authorRepository.findById(1L)).thenReturn(Optional.of(author));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Louisa_May_Alcott"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(authorRepository.save(any(Author.class))).thenReturn(author);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupAuthor(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Louisa_May_Alcott", result.getGrokipediaUrl());
        assertEquals("Louisa May Alcott", result.getName());
        verify(authorRepository).save(argThat(a ->
            "https://grokipedia.com/page/Louisa_May_Alcott".equals(a.getGrokipediaUrl())));
    }

    @Test
    void lookupAuthor_urlNotFound() {
        Author author = new Author();
        author.setId(1L);
        author.setName("Unknown Author");

        when(authorRepository.findById(1L)).thenReturn(Optional.of(author));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupAuthor(1L);

        assertFalse(result.isSuccess());
        assertNull(result.getGrokipediaUrl());
        assertTrue(result.getErrorMessage().contains("No Grokipedia page found"));
        verify(authorRepository, never()).save(any());
    }

    @Test
    void lookupBooks_multipleBooks() {
        Title book1 = new Title();
        book1.setId(1L);
        book1.setTitle("Little Women");

        Title book2 = new Title();
        book2.setId(2L);
        book2.setTitle("Unknown Book");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book1));
        when(bookRepository.findById(2L)).thenReturn(Optional.of(book2));

        // First book succeeds
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Little_Women"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));

        // Second book fails
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Unknown_Book"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        when(bookRepository.save(any(Title.class))).thenReturn(book1);

        List<GrokipediaLookupResultDto> results = grokipediaLookupService.lookupBooks(Arrays.asList(1L, 2L));

        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess());
        assertFalse(results.get(1).isSuccess());
    }

    @Test
    void lookupAuthors_multipleAuthors() {
        Author author1 = new Author();
        author1.setId(1L);
        author1.setName("Mark Twain");

        Author author2 = new Author();
        author2.setId(2L);
        author2.setName("Unknown Author");

        when(authorRepository.findById(1L)).thenReturn(Optional.of(author1));
        when(authorRepository.findById(2L)).thenReturn(Optional.of(author2));

        // First author succeeds
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Mark_Twain"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));

        // Second author fails
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Unknown_Author"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        when(authorRepository.save(any(Author.class))).thenReturn(author1);

        List<GrokipediaLookupResultDto> results = grokipediaLookupService.lookupAuthors(Arrays.asList(1L, 2L));

        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess());
        assertFalse(results.get(1).isSuccess());
    }

    @Test
    void lookupBook_slow_skipsGrokWhenUsualUrlWorks() {
        Title book = bookWithAuthor(1L, "Little Women", "Louisa May Alcott");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Little_Women"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L, true);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Little_Women", result.getGrokipediaUrl());
        verify(askGrok, never()).suggestGrokipediaUrlsForBook(any(), any());
    }

    @Test
    void lookupBook_slow_savesFirstWorkingGrokUrlAndDoesNotSaveDash() {
        Title book = bookWithAuthor(1L, "Obscure Title", "Jane Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Obscure_Title"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForBook("Obscure Title", "Jane Author"))
                .thenReturn(List.of(
                        "https://grokipedia.com/page/Wrong_Page",
                        "https://grokipedia.com/page/Correct_Page"));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Wrong_Page"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Correct_Page"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L, true);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Correct_Page", result.getGrokipediaUrl());
        verify(bookRepository).save(argThat(b ->
                "https://grokipedia.com/page/Correct_Page".equals(b.getGrokipediaUrl())));
        verify(bookRepository, never()).save(argThat(b -> "-".equals(b.getGrokipediaUrl())));
    }

    @Test
    void lookupBook_slow_savesDashOnlyWhenNoUrlsWork() {
        Title book = bookWithAuthor(1L, "Unknown Book", "Unknown Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForBook("Unknown Book", "Unknown Author"))
                .thenReturn(List.of("https://grokipedia.com/page/Missing_One", "https://grokipedia.com/page/Missing_Two"));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L, true);

        assertFalse(result.isSuccess());
        assertEquals("-", result.getGrokipediaUrl());
        assertTrue(result.getErrorMessage().contains("N/A"));
        verify(bookRepository).save(argThat(b -> "-".equals(b.getGrokipediaUrl())));
    }

    @Test
    void lookupBook_slow_doesNotSaveDashWhenGrokFails() {
        Title book = bookWithAuthor(1L, "Unknown Book", "Unknown Author");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForBook("Unknown Book", "Unknown Author"))
                .thenThrow(new RuntimeException("xAI API key not configured"));

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L, true);

        assertFalse(result.isSuccess());
        assertNull(result.getGrokipediaUrl());
        assertTrue(result.getErrorMessage().contains("Grok lookup failed"));
        verify(bookRepository, never()).save(any());
    }

    @Test
    void lookupAuthor_slow_usesCorrespondingBookAsContext() {
        Author author = new Author();
        author.setId(1L);
        author.setName("Louisa May Alcott");
        Title related = new Title();
        related.setTitle("Little Women, c. 2");
        author.getBooks().add(related);

        when(authorRepository.findByIdWithBooks(1L)).thenReturn(Optional.of(author));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Louisa_May_Alcott"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForAuthor("Louisa May Alcott", "Little Women"))
                .thenReturn(List.of("https://grokipedia.com/page/Louisa_May_Alcott_(writer)"));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Louisa_May_Alcott_(writer)"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(authorRepository.save(any(Author.class))).thenReturn(author);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupAuthor(1L, true);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Louisa_May_Alcott_(writer)", result.getGrokipediaUrl());
        verify(askGrok).suggestGrokipediaUrlsForAuthor("Louisa May Alcott", "Little Women");
    }

    @Test
    void lookupAuthor_slow_skipsSearchUrlsAndKeepsPageUrls() {
        Author author = new Author();
        author.setId(1L);
        author.setName("Clive Staples Lewis");

        when(authorRepository.findByIdWithBooks(1L)).thenReturn(Optional.of(author));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Clive_Staples_Lewis"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForAuthor("Clive Staples Lewis", null))
                .thenReturn(List.of(
                        "https://grokipedia.com/search?q=Clive Staples Lewis",
                        "https://grokipedia.com/page/C._S._Lewis"));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/C._S._Lewis"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(authorRepository.save(any(Author.class))).thenReturn(author);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupAuthor(1L, true);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/C._S._Lewis", result.getGrokipediaUrl());
        verify(restTemplate, never()).exchange(
                eq("https://grokipedia.com/search?q=Clive Staples Lewis"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class));
    }

    @Test
    void lookupAuthor_slow_savesDashOnlyWhenNoUrlsWork() {
        Author author = new Author();
        author.setId(1L);
        author.setName("Unknown Author");

        when(authorRepository.findByIdWithBooks(1L)).thenReturn(Optional.of(author));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForAuthor("Unknown Author", null))
                .thenReturn(List.of());
        when(authorRepository.save(any(Author.class))).thenReturn(author);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupAuthor(1L, true);

        assertFalse(result.isSuccess());
        assertEquals("-", result.getGrokipediaUrl());
        verify(authorRepository).save(argThat(a -> "-".equals(a.getGrokipediaUrl())));
    }

    @Test
    void lookupBook_skipsARejectedPageAndDoesNotSave() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Hermann Geiger");
        book.setInvalidGrokipediaUrls(List.of(new RejectedUrl(
                "hermann_geiger", "different person", null, null)));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertFalse(result.isSuccess());
        assertEquals("Rejected Grokipedia page", result.getErrorMessage());
        assertNull(result.getGrokipediaUrl());
        verify(bookRepository, never()).save(any());
        verify(restTemplate, never()).exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class));
    }

    @Test
    void lookupBook_slow_doesNotSaveDashWhenEveryCandidateIsRejected() {
        Title book = bookWithAuthor(1L, "Hermann Geiger", "Hermann Geiger");
        book.setInvalidGrokipediaUrls(List.of(new RejectedUrl(
                "https://grokipedia.com/page/Hermann_Geiger", "different person", null, "ada")));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(askGrok.suggestGrokipediaUrlsForBook("Hermann Geiger", "Hermann Geiger"))
                .thenReturn(List.of("https://grokipedia.com/page/Hermann_Geiger"));

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L, true);

        assertFalse(result.isSuccess());
        assertEquals("Rejected Grokipedia page", result.getErrorMessage());
        verify(bookRepository, never()).save(any());
    }

    private Title bookWithAuthor(Long id, String title, String authorName) {
        Title book = new Title();
        book.setId(id);
        book.setTitle(title);
        Author author = new Author();
        author.setName(authorName);
        book.setAuthor(author);
        return book;
    }

    @Test
    void lookupBook_noAlternateTitle_usesOnlyPrimaryUnchanged() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Little Women");

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Little_Women"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Little_Women", result.getGrokipediaUrl());
        verify(bookRepository).save(argThat(b ->
            "https://grokipedia.com/page/Little_Women".equals(b.getGrokipediaUrl())));
        // only primary checked
    }

    @Test
    void lookupBook_withAlternateTitle_triesPrimaryThenAlternate() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Primary Title");
        book.setAlternateTitles(List.of("Alternate Title"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        // primary usual fails
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Primary_Title"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        // alternate usual succeeds
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Alternate_Title"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Alternate_Title", result.getGrokipediaUrl());
        assertEquals("Primary Title", result.getName());
    }

    @Test
    void lookupBook_withTwoAlternateTitles_usesTheSecondWhenTheFirstMisses() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Primary Title");
        book.setAlternateTitles(List.of("First Alternate", "Second Alternate"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Primary_Title"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/First_Alternate"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(restTemplate.exchange(
                eq("https://grokipedia.com/page/Second_Alternate"),
                eq(HttpMethod.HEAD),
                isNull(),
                eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L);

        assertTrue(result.isSuccess());
        assertEquals("https://grokipedia.com/page/Second_Alternate", result.getGrokipediaUrl());
    }

    @Test
    void lookupBook_withAlternateTitle_savesNAOnlyIfBothFail() {
        Title book = new Title();
        book.setId(1L);
        book.setTitle("Primary Title");
        book.setAlternateTitles(List.of("Alternate Title"));

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));
        when(askGrok.suggestGrokipediaUrlsForBook(anyString(), any()))
                .thenReturn(List.of());
        when(bookRepository.save(any(Title.class))).thenReturn(book);

        GrokipediaLookupResultDto result = grokipediaLookupService.lookupBook(1L, true);

        assertFalse(result.isSuccess());
        assertEquals("-", result.getGrokipediaUrl());
    }
}
