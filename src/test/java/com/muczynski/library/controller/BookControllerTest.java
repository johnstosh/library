/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.dto.AddGenreResultDto;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.BookSummaryDto;
import com.muczynski.library.dto.BulkDeleteResultDto;
import com.muczynski.library.dto.GrokipediaLookupResultDto;
import com.muczynski.library.dto.NameNormalizationResultDto;
import com.muczynski.library.dto.ReadingDifficultyLookupResultDto;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.EcclesiasticalApproval;
import com.muczynski.library.domain.EcclesiasticalApprovalType;
import com.muczynski.library.domain.PublicLibrary;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.domain.RejectedHolding;
import com.muczynski.library.domain.RejectedUrl;
import com.muczynski.library.dto.PhotoDto;
import com.muczynski.library.exception.BookHasNoPhotosException;
import com.muczynski.library.exception.LibraryException;
import com.muczynski.library.exception.GrokCreditsExhaustedException;
import com.muczynski.library.service.AskGrok;
import com.muczynski.library.service.BookService;
import com.muczynski.library.service.CatalogNameNormalizationService;
import com.muczynski.library.service.GrokipediaLookupService;
import com.muczynski.library.service.PhotoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.mockito.ArgumentCaptor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private PhotoService photoService;

    @MockitoBean
    private AskGrok askGrok;

    @MockitoBean
    private GrokipediaLookupService grokipediaLookupService;

    @MockitoBean
    private CatalogNameNormalizationService catalogNameNormalizationService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void createBook() throws Exception {
        BookDto inputDto = new BookDto();
        inputDto.setTitle("Test Book");
        inputDto.setAuthorId(1L);
        inputDto.setLibraryId(1L);
        inputDto.setGrokipediaUrl("https://grokipedia.example.com/book/1");
        inputDto.setFreeTextUrl("https://www.gutenberg.org/ebooks/1");
        inputDto.setLocNumber(null);
        inputDto.setStatusReason(null);
        BookDto returnedDto = new BookDto();
        returnedDto.setId(1L);
        returnedDto.setTitle("Test Book");
        returnedDto.setGrokipediaUrl("https://grokipedia.example.com/book/1");
        returnedDto.setFreeTextUrl("https://www.gutenberg.org/ebooks/1");
        returnedDto.setLocNumber(null);
        returnedDto.setStatusReason(null);
        when(bookService.createBook(any(BookDto.class))).thenReturn(returnedDto);

        mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void createBook_withDateOnlyString_succeeds() throws Exception {
        // HTML date inputs send date-only strings like "2026-01-01" without a time component
        String jsonWithDateOnly = "{\"title\":\"Date Test Book\",\"dateAddedToLibrary\":\"2026-01-01\",\"libraryId\":1}";

        BookDto returnedDto = new BookDto();
        returnedDto.setId(2L);
        returnedDto.setTitle("Date Test Book");
        returnedDto.setDateAddedToLibrary(LocalDateTime.of(2026, 1, 1, 0, 0, 0));
        when(bookService.createBook(any(BookDto.class))).thenReturn(returnedDto);

        mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonWithDateOnly))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void createBook_readsEcclesiasticalApprovals() throws Exception {
        when(bookService.createBook(any(BookDto.class))).thenReturn(new BookDto());
        String json = """
                {"title":"Missal","libraryId":1,"ecclesiasticalApprovals":[
                  {"type":"imprimatur","authorityName":"Francis Cardinal Spellman","authorityTitle":"Archbishop of New York","jurisdiction":"Archdiocese of New York","date":"1954-03-19","editionNote":"Granted for 1948 ed."},
                  {"type":"nihil_obstat","authorityName":"John M. A. Fearns","date":"1954"}
                ]}
                """;

        mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated());

        ArgumentCaptor<BookDto> captor = ArgumentCaptor.forClass(BookDto.class);
        verify(bookService).createBook(captor.capture());
        List<EcclesiasticalApproval> rows = captor.getValue().getEcclesiasticalApprovals();
        assertEquals(EcclesiasticalApprovalType.IMPRIMATUR, rows.get(0).getType());
        assertEquals("Francis Cardinal Spellman", rows.get(0).getAuthorityName());
        assertEquals("1954-03-19", rows.get(0).getDate());
        assertEquals("Granted for 1948 ed.", rows.get(0).getEditionNote());
        assertEquals(EcclesiasticalApprovalType.NIHIL_OBSTAT, rows.get(1).getType());
        assertEquals("1954", rows.get(1).getDate());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void createBook_rejectsUnknownApprovalType() throws Exception {
        String json = """
                {"title":"Missal","libraryId":1,"ecclesiasticalApprovals":[{"type":"censor"}]}
                """;

        mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
        verify(bookService, never()).createBook(any());
    }

    @Test
    @WithMockUser
    void getAllBooks() throws Exception {
        BookDto dto = new BookDto();
        dto.setId(1L);
        dto.setTitle("Test Book");
        dto.setLocNumber(null);
        dto.setStatusReason(null);
        when(bookService.getAllBooks(false)).thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void getAllBooks_librarian_includesRequested() throws Exception {
        BookDto dto = new BookDto();
        dto.setId(1L);
        dto.setTitle("Requested Book");
        dto.setStatus(BookStatus.REQUESTED);
        when(bookService.getAllBooks(true)).thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void getBookById() throws Exception {
        BookDto bookDto = new BookDto();
        bookDto.setId(1L);
        bookDto.setTitle("Test Book");
        bookDto.setLocNumber(null);
        bookDto.setStatusReason(null);
        when(bookService.getBookById(1L)).thenReturn(bookDto);

        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void getBookById_requested_hiddenFromNonLibrarian() throws Exception {
        BookDto bookDto = new BookDto();
        bookDto.setId(1L);
        bookDto.setTitle("Requested Book");
        bookDto.setStatus(BookStatus.REQUESTED);
        when(bookService.getBookById(1L)).thenReturn(bookDto);

        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void getBookById_requested_visibleToLibrarian() throws Exception {
        BookDto bookDto = new BookDto();
        bookDto.setId(1L);
        bookDto.setTitle("Requested Book");
        bookDto.setStatus(BookStatus.REQUESTED);
        when(bookService.getBookById(1L)).thenReturn(bookDto);

        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void updateBook() throws Exception {
        BookDto inputDto = new BookDto();
        inputDto.setTitle("Updated Book");
        inputDto.setGrokipediaUrl("https://grokipedia.example.com/book/1/updated");
        inputDto.setFreeTextUrl("https://www.gutenberg.org/ebooks/1/updated");
        inputDto.setLocNumber("Test LOC");
        inputDto.setStatusReason("Test reason");
        BookDto returnedDto = new BookDto();
        returnedDto.setId(1L);
        returnedDto.setTitle("Updated Book");
        returnedDto.setGrokipediaUrl("https://grokipedia.example.com/book/1/updated");
        returnedDto.setFreeTextUrl("https://www.gutenberg.org/ebooks/1/updated");
        returnedDto.setLocNumber("Test LOC");
        returnedDto.setStatusReason("Test reason");
        when(bookService.updateBook(eq(1L), any(BookDto.class))).thenReturn(returnedDto);

        mockMvc.perform(put("/api/books/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void getAndUpdateBookRoundTripRejectedMatches() throws Exception {
        BookDto stored = new BookDto();
        stored.setId(1L);
        stored.setTitle("Confessions");
        stored.setStatus(BookStatus.ACTIVE);
        stored.setInvalidGrokipediaUrls(List.of(new RejectedUrl(
                "https://grokipedia.com/page/Other", "different book", LocalDate.of(2026, 11, 12), "ada")));
        stored.setInvalidFreeTextUrls(List.of());
        stored.setInvalidFreeAudioUrls(List.of());
        stored.setInvalidHoldings(List.of(new RejectedHolding(
                PublicLibrary.YDL, "e71f", null, "wrong book", LocalDate.of(2026, 11, 12), "ada")));
        when(bookService.getBookById(1L)).thenReturn(stored);

        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invalidGrokipediaUrls[0].url").value("https://grokipedia.com/page/Other"))
                .andExpect(jsonPath("$.invalidGrokipediaUrls[0].by").value("ada"))
                .andExpect(jsonPath("$.invalidHoldings[0].library").value("YDL"))
                .andExpect(jsonPath("$.invalidHoldings[0].recordKey").value("e71f"))
                .andExpect(jsonPath("$.invalidFreeTextUrls").isArray());

        ArgumentCaptor<BookDto> captor = ArgumentCaptor.forClass(BookDto.class);
        when(bookService.updateBook(eq(1L), captor.capture())).thenReturn(stored);
        mockMvc.perform(put("/api/books/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Confessions","invalidGrokipediaUrls":[{"url":"https://grokipedia.com/page/Other","reason":"different book"}],"invalidHoldings":[{"library":"YDL","recordKey":"e71f","reason":"wrong book"}]}
                                """))
                .andExpect(status().isOk());
        assertEquals("https://grokipedia.com/page/Other", captor.getValue().getInvalidGrokipediaUrls().get(0).getUrl());
        assertEquals(PublicLibrary.YDL, captor.getValue().getInvalidHoldings().get(0).getLibrary());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void updateBookRejectsAnUnknownLibrary() throws Exception {
        mockMvc.perform(put("/api/books/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Confessions\",\"invalidHoldings\":[{\"library\":\"MEL\",\"recordKey\":\"x\",\"reason\":\"wrong\"}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void deleteBook() throws Exception {
        doNothing().when(bookService).deleteBook(1L);

        mockMvc.perform(delete("/api/books/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void deleteBulkBooks() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L, 3L);
        BulkDeleteResultDto result = BulkDeleteResultDto.builder()
                .deletedCount(3)
                .failedCount(0)
                .deletedIds(bookIds)
                .failures(Collections.emptyList())
                .build();
        when(bookService.deleteBulkBooks(bookIds)).thenReturn(result);

        mockMvc.perform(post("/api/books/delete-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedCount").value(3))
                .andExpect(jsonPath("$.failedCount").value(0));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void deleteBulkBooks_partialSuccess() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L, 3L);
        BulkDeleteResultDto.BulkDeleteFailureDto failure = BulkDeleteResultDto.BulkDeleteFailureDto.builder()
                .id(2L)
                .title("Book with Loan")
                .errorMessage("Cannot delete title because it is currently checked out with 1 loan(s).")
                .build();
        BulkDeleteResultDto result = BulkDeleteResultDto.builder()
                .deletedCount(2)
                .failedCount(1)
                .deletedIds(Arrays.asList(1L, 3L))
                .failures(Collections.singletonList(failure))
                .build();
        when(bookService.deleteBulkBooks(bookIds)).thenReturn(result);

        mockMvc.perform(post("/api/books/delete-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedCount").value(2))
                .andExpect(jsonPath("$.failedCount").value(1))
                .andExpect(jsonPath("$.failures[0].id").value(2))
                .andExpect(jsonPath("$.failures[0].title").value("Book with Loan"))
                .andExpect(jsonPath("$.failures[0].errorMessage").exists());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void addPhotoToBook() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "test.jpg", MediaType.IMAGE_JPEG_VALUE, "test image".getBytes());
        PhotoDto returnedDto = new PhotoDto();
        returnedDto.setId(1L);
        when(photoService.addPhoto(eq(1L), any(MultipartFile.class))).thenReturn(returnedDto);

        mockMvc.perform(multipart("/api/books/1/photos")
                        .file(file))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void rotatePhotoCW() throws Exception {
        doNothing().when(photoService).rotatePhoto(eq(1L), eq(true));

        mockMvc.perform(put("/api/books/1/photos/1/rotate-cw"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void rotatePhotoCCW() throws Exception {
        doNothing().when(photoService).rotatePhoto(eq(1L), eq(false));

        mockMvc.perform(put("/api/books/1/photos/1/rotate-ccw"))
                .andExpect(status().isOk());
    }

    @Test
    void getBookCount_unauthenticated_returnsOk() throws Exception {
        when(bookService.countBooks(false)).thenReturn(1847L);

        mockMvc.perform(get("/api/books/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1847));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void getBookCount_librarian_includesRequested() throws Exception {
        when(bookService.countBooks(true)).thenReturn(1847L);

        mockMvc.perform(get("/api/books/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1847));
    }

    @Test
    @WithMockUser
    void getAllBookSummaries() throws Exception {
        BookSummaryDto summary1 = new BookSummaryDto();
        summary1.setId(1L);
        summary1.setLastModified(LocalDateTime.of(2025, 1, 1, 12, 0));

        BookSummaryDto summary2 = new BookSummaryDto();
        summary2.setId(2L);
        summary2.setLastModified(LocalDateTime.of(2025, 1, 2, 12, 0));

        when(bookService.getAllBookSummaries(false)).thenReturn(Arrays.asList(summary1, summary2));

        String response = mockMvc.perform(get("/api/books/summaries"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Verify that lastModified is serialized as ISO string, not array
        // Should be "2025-01-01T12:00:00" not [2025,1,1,12,0]
        assert response.contains("\"lastModified\":\"2025-01-01T12:00:00\"")
            : "Expected lastModified to be serialized as ISO string, but got: " + response;
        assert !response.contains("\"lastModified\":[2025")
            : "lastModified should not be serialized as array: " + response;
    }

    @Test
    @WithMockUser
    void getBooksByIds() throws Exception {
        BookDto book1 = new BookDto();
        book1.setId(1L);
        book1.setTitle("Test Book 1");

        BookDto book2 = new BookDto();
        book2.setId(2L);
        book2.setTitle("Test Book 2");

        List<Long> ids = Arrays.asList(1L, 2L);
        when(bookService.getBooksByIds(any(List.class), eq(false))).thenReturn(Arrays.asList(book1, book2));

        mockMvc.perform(post("/api/books/by-ids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ids)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void getBooksByIdsRejectsMoreThan100() throws Exception {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            ids.add((long) i + 1);
        }

        mockMvc.perform(post("/api/books/by-ids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ids)))
                .andExpect(status().isBadRequest());

        verify(bookService, never()).getBooksByIds(any(), anyBoolean());
    }

    @Test
    @WithMockUser
    void getBooksByIdsEmptyList() throws Exception {
        when(bookService.getBooksByIds(any(List.class), eq(false))).thenReturn(Collections.emptyList());

        mockMvc.perform(post("/api/books/by-ids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Collections.emptyList())))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void getBooksWithoutLocNumber() throws Exception {
        BookSummaryDto summary1 = new BookSummaryDto();
        summary1.setId(1L);
        summary1.setLastModified(LocalDateTime.of(2025, 1, 1, 12, 0));

        BookSummaryDto summary2 = new BookSummaryDto();
        summary2.setId(2L);
        summary2.setLastModified(LocalDateTime.of(2025, 1, 2, 12, 0));

        when(bookService.getSummariesWithoutLocNumber(false)).thenReturn(Arrays.asList(summary1, summary2));

        mockMvc.perform(get("/api/books/without-loc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].lastModified").exists())
                .andExpect(jsonPath("$[1].id").value(2));
    }

    @Test
    @WithMockUser
    void getBooksFromMostRecentDay() throws Exception {
        // getBooksFromMostRecentDay now returns BookSummaryDto (id + lastModified)
        // for cache validation - use /books/by-ids to fetch full data
        BookSummaryDto summary1 = new BookSummaryDto();
        summary1.setId(1L);
        summary1.setLastModified(LocalDateTime.of(2025, 1, 10, 14, 30));

        BookSummaryDto summary2 = new BookSummaryDto();
        summary2.setId(2L);
        summary2.setLastModified(LocalDateTime.of(2025, 1, 10, 15, 0));

        when(bookService.getSummariesFromMostRecentDay(false)).thenReturn(Arrays.asList(summary1, summary2));

        mockMvc.perform(get("/api/books/most-recent-day"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].lastModified").exists())
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].lastModified").exists());
    }

    @Test
    @WithMockUser
    void getBooksWithoutGrokipediaUrl() throws Exception {
        BookSummaryDto summary1 = new BookSummaryDto();
        summary1.setId(1L);
        summary1.setLastModified(LocalDateTime.of(2025, 1, 1, 12, 0));

        BookSummaryDto summary2 = new BookSummaryDto();
        summary2.setId(2L);
        summary2.setLastModified(LocalDateTime.of(2025, 1, 2, 12, 0));

        when(bookService.getSummariesWithoutGrokipediaUrl(false)).thenReturn(Arrays.asList(summary1, summary2));

        mockMvc.perform(get("/api/books/without-grokipedia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[1].id").value(2));
    }

    @Test
    @WithMockUser
    void getBooksWithoutGrokipediaUrlEmpty() throws Exception {
        when(bookService.getSummariesWithoutGrokipediaUrl(false)).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/books/without-grokipedia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void cloneBook() throws Exception {
        BookDto clonedDto = new BookDto();
        clonedDto.setId(2L);
        clonedDto.setTitle("Test Book (Copy)");
        clonedDto.setGrokipediaUrl("https://grokipedia.example.com/book/2");
        clonedDto.setFreeTextUrl("https://www.gutenberg.org/ebooks/2");
        clonedDto.setLocNumber(null);
        clonedDto.setStatusReason(null);
        when(bookService.cloneBook(1L)).thenReturn(clonedDto);

        mockMvc.perform(post("/api/books/1/clone"))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void suggestLocNumber() throws Exception {
        when(askGrok.suggestLocNumber("Test Book", "Test Author"))
                .thenReturn("PS3501.A1");

        Map<String, String> request = Map.of(
            "title", "Test Book",
            "author", "Test Author"
        );

        mockMvc.perform(post("/api/books/suggest-loc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void grokipediaLookupBulk() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L);

        GrokipediaLookupResultDto result1 = GrokipediaLookupResultDto.builder()
                .bookId(1L)
                .name("Little Women")
                .success(true)
                .grokipediaUrl("https://grokipedia.com/page/Little_Women")
                .build();

        GrokipediaLookupResultDto result2 = GrokipediaLookupResultDto.builder()
                .bookId(2L)
                .name("Unknown Book")
                .success(false)
                .errorMessage("No Grokipedia page found")
                .build();

        when(grokipediaLookupService.lookupBooks(bookIds, false))
                .thenReturn(Arrays.asList(result1, result2));

        mockMvc.perform(post("/api/books/grokipedia-lookup-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].success").value(true))
                .andExpect(jsonPath("$[0].grokipediaUrl").value("https://grokipedia.com/page/Little_Women"))
                .andExpect(jsonPath("$[1].success").value(false));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void grokipediaLookupBulk_slow() throws Exception {
        List<Long> bookIds = Arrays.asList(1L);

        GrokipediaLookupResultDto result = GrokipediaLookupResultDto.builder()
                .bookId(1L)
                .name("Little Women")
                .success(true)
                .grokipediaUrl("https://grokipedia.com/page/Little_Women")
                .build();

        when(grokipediaLookupService.lookupBooks(bookIds, true))
                .thenReturn(Collections.singletonList(result));

        mockMvc.perform(post("/api/books/grokipedia-lookup-bulk")
                        .param("slow", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].success").value(true));

        verify(grokipediaLookupService).lookupBooks(bookIds, true);
    }

    @Test
    @WithMockUser(authorities = "USER")
    void grokipediaLookupBulk_requiresLibrarianAuthority() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L);

        mockMvc.perform(post("/api/books/grokipedia-lookup-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void lookupReadingDifficultyBulk() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L);

        ReadingDifficultyLookupResultDto filled = ReadingDifficultyLookupResultDto.builder()
                .bookId(1L)
                .title("Little Women")
                .success(true)
                .suggestedDifficulty(ReadingDifficulty.CHILDREN)
                .build();
        ReadingDifficultyLookupResultDto skipped = ReadingDifficultyLookupResultDto.builder()
                .bookId(2L)
                .title("Summa")
                .success(false)
                .errorMessage("Already has a reading difficulty")
                .build();

        when(bookService.lookupReadingDifficultyForBooks(bookIds))
                .thenReturn(Arrays.asList(filled, skipped));

        mockMvc.perform(post("/api/books/lookup-reading-difficulty-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].success").value(true))
                .andExpect(jsonPath("$[0].suggestedDifficulty").value("children"))
                .andExpect(jsonPath("$[1].success").value(false));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void normalizeTitlesBulk() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L);
        NameNormalizationResultDto changed = NameNormalizationResultDto.builder()
                .bookId(1L)
                .title("The History of St. Dominic: Founder of the Friars Preachers")
                .before("the history of st. dominic: founder of the friars preachers")
                .after("The History of St. Dominic: Founder of the Friars Preachers")
                .changed(true)
                .success(true)
                .build();
        when(catalogNameNormalizationService.normalizeTitles(bookIds)).thenReturn(List.of(changed));

        mockMvc.perform(post("/api/books/normalize-titles-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].changed").value(true))
                .andExpect(jsonPath("$[0].after").value(
                        "The History of St. Dominic: Founder of the Friars Preachers"));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void addGenreBulk() throws Exception {
        AddGenreResultDto result = AddGenreResultDto.builder()
                .genre("marian")
                .addedCount(2)
                .alreadyHadCount(1)
                .missingCount(0)
                .build();
        when(bookService.addGenreToBooks(List.of(1L, 2L, 3L), "marian")).thenReturn(result);

        mockMvc.perform(post("/api/books/add-genre-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookIds\":[1,2,3],\"genre\":\"marian\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genre").value("marian"))
                .andExpect(jsonPath("$.addedCount").value(2))
                .andExpect(jsonPath("$.alreadyHadCount").value(1))
                .andExpect(jsonPath("$.missingCount").value(0));
    }

    @Test
    @WithMockUser(authorities = "USER")
    void addGenreBulk_requiresLibrarianAuthority() throws Exception {
        mockMvc.perform(post("/api/books/add-genre-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookIds\":[1],\"genre\":\"marian\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void addGenreBulk_rejectsAnUnknownGenre() throws Exception {
        when(bookService.addGenreToBooks(List.of(1L), "nope"))
                .thenThrow(new LibraryException("Choose a genre from the list."));

        mockMvc.perform(post("/api/books/add-genre-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookIds\":[1],\"genre\":\"nope\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @WithMockUser(authorities = "USER")
    void normalizeTitlesBulk_requiresLibrarianAuthority() throws Exception {
        mockMvc.perform(post("/api/books/normalize-titles-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[1]"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "USER")
    void lookupReadingDifficultyBulk_requiresLibrarianAuthority() throws Exception {
        List<Long> bookIds = Arrays.asList(1L, 2L);

        mockMvc.perform(post("/api/books/lookup-reading-difficulty-bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookIds)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookByPhoto() throws Exception {
        BookDto updatedBook = new BookDto();
        updatedBook.setId(1L);
        updatedBook.setTitle("AI Generated Title");
        updatedBook.setAuthorId(1L);

        when(bookService.generateTempBook(1L)).thenReturn(updatedBook);

        mockMvc.perform(put("/api/books/1/book-by-photo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("AI Generated Title"));
    }

    @Test
    @WithMockUser(authorities = "USER")
    void bookByPhoto_requiresLibrarianAuthority() throws Exception {
        mockMvc.perform(put("/api/books/1/book-by-photo"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookByPhoto_returnsErrorMessage() throws Exception {
        when(bookService.generateTempBook(1L))
                .thenThrow(new RuntimeException("xAI API key not configured for user ID: 1"));

        mockMvc.perform(put("/api/books/1/book-by-photo"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string("xAI API key not configured for user ID: 1"));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookFromFirstPhoto() throws Exception {
        BookDto updatedBook = new BookDto();
        updatedBook.setId(1L);
        updatedBook.setTitle("AI Generated Title from First Photo");
        updatedBook.setAuthorId(1L);

        when(bookService.generateBookFromFirstPhoto(1L)).thenReturn(updatedBook);

        mockMvc.perform(put("/api/books/1/book-from-first-photo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("AI Generated Title from First Photo"));
    }

    @Test
    @WithMockUser(authorities = "USER")
    void bookFromFirstPhoto_requiresLibrarianAuthority() throws Exception {
        mockMvc.perform(put("/api/books/1/book-from-first-photo"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookFromFirstPhoto_returnsErrorMessage() throws Exception {
        when(bookService.generateBookFromFirstPhoto(1L))
                .thenThrow(new RuntimeException("xAI API key not configured for user ID: 1"));

        mockMvc.perform(put("/api/books/1/book-from-first-photo"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string("xAI API key not configured for user ID: 1"));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void titleAuthorFromPhoto() throws Exception {
        BookDto preview = new BookDto();
        preview.setId(1L);
        preview.setTitle("Extracted Title");
        preview.setAuthorId(2L);

        when(bookService.getTitleAuthorFromPhoto(1L)).thenReturn(preview);

        mockMvc.perform(put("/api/books/1/title-author-from-photo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Extracted Title"))
                .andExpect(jsonPath("$.authorId").value(2));
    }

    @Test
    @WithMockUser(authorities = "USER")
    void titleAuthorFromPhoto_requiresLibrarianAuthority() throws Exception {
        mockMvc.perform(put("/api/books/1/title-author-from-photo"))
                .andExpect(status().isForbidden());
    }

    // ==================== Grok out of credits ====================

    private static final String OUT_OF_CREDITS =
            "Grok is out of credits. Add credits or raise the spending limit at console.x.ai, then try again.";

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookFromTitleAuthor_grokOutOfCredits_returns402WithPlainMessage() throws Exception {
        when(bookService.getBookFromTitleAuthor(eq(1L), eq("Test Book"), eq("Test Author")))
                .thenThrow(new GrokCreditsExhaustedException());

        mockMvc.perform(put("/api/books/1/book-from-title-author")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("title", "Test Book", "authorName", "Test Author"))))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value(OUT_OF_CREDITS))
                .andExpect(jsonPath("$.message").value(OUT_OF_CREDITS));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookByPhoto_grokOutOfCredits_returns402WithPlainMessage() throws Exception {
        when(bookService.generateTempBook(1L)).thenThrow(new GrokCreditsExhaustedException());

        mockMvc.perform(put("/api/books/1/book-by-photo"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value(OUT_OF_CREDITS));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookFromFirstPhoto_grokOutOfCredits_returns402WithPlainMessage() throws Exception {
        when(bookService.generateBookFromFirstPhoto(1L)).thenThrow(new GrokCreditsExhaustedException());

        mockMvc.perform(put("/api/books/1/book-from-first-photo"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value(OUT_OF_CREDITS));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void titleAuthorFromPhoto_grokOutOfCredits_returns402WithPlainMessage() throws Exception {
        when(bookService.getTitleAuthorFromPhoto(1L)).thenThrow(new GrokCreditsExhaustedException());

        mockMvc.perform(put("/api/books/1/title-author-from-photo"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value(OUT_OF_CREDITS));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void suggestLoc_grokOutOfCredits_returns402WithPlainMessage() throws Exception {
        when(askGrok.suggestLocNumber("Test Book", "Test Author"))
                .thenThrow(new GrokCreditsExhaustedException());

        mockMvc.perform(post("/api/books/suggest-loc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("title", "Test Book", "author", "Test Author"))))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value(OUT_OF_CREDITS));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void lookupGenres_grokOutOfCredits_returns402WithPlainMessage() throws Exception {
        when(bookService.lookupGenresForBook(1L)).thenThrow(new GrokCreditsExhaustedException());

        mockMvc.perform(post("/api/books/1/lookup-genres"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value(OUT_OF_CREDITS));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookByPhoto_noPhotos_returns400WithPlainMessage() throws Exception {
        when(bookService.generateTempBook(1L)).thenThrow(
                new BookHasNoPhotosException(BookHasNoPhotosException.BOOK_FROM_IMAGE_MESSAGE));

        mockMvc.perform(put("/api/books/1/book-by-photo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This title has no photos, so Title from Image has nothing to read."))
                .andExpect(jsonPath("$.message").value("This title has no photos, so Title from Image has nothing to read."));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void bookFromFirstPhoto_noPhotos_returns400WithPlainMessage() throws Exception {
        when(bookService.generateBookFromFirstPhoto(1L)).thenThrow(
                new BookHasNoPhotosException(BookHasNoPhotosException.BOOK_FROM_FIRST_PHOTO_MESSAGE));

        mockMvc.perform(put("/api/books/1/book-from-first-photo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This title has no photos, so Title from First Photo has nothing to read."));
    }
}
