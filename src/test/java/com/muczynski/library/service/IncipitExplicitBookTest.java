/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Library;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.BranchRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The incipit is the first sentence of the first chapter. The explicit is the
 * last line of the last chapter. Both keep the source spelling.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(authorities = "LIBRARIAN")
class IncipitExplicitBookTest {

    private static final String FILLED_TITLE = "Incipit Filled Story";
    private static final String BLANK_TITLE = "Incipit Blank Story";
    private static final String INCIPIT = "“Shew me thy ways, O Lord.”  It  was  Night.";
    private static final String EXPLICIT = "So  it  goes — finis.";
    private static final String LOCATION = "Prologue";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private BranchRepository branchRepository;

    @BeforeEach
    void cleanLeftovers() {
        deleteRows();
    }

    @AfterEach
    void cleanup() {
        deleteRows();
    }

    @Test
    void linesRoundTripThroughSaveCloneAndImport() throws Exception {
        Library library = new Library();
        library.setBranchName("Incipit Branch");
        library.setLibrarySystemName("Incipit System");
        library = branchRepository.save(library);

        Author author = new Author();
        author.setName("Incipit Author");
        author = authorRepository.save(author);

        long filledId = create(FILLED_TITLE, library.getId(), author.getId(),
                "  " + INCIPIT + "  ", "  " + LOCATION + " ", "\n" + EXPLICIT + "\n");
        long blankId = create(BLANK_TITLE, library.getId(), author.getId(), null, null, null);

        assertLines(filledId, INCIPIT, LOCATION, EXPLICIT);
        assertLines(blankId, null, null, null);
        mockMvc.perform(get("/api/books/" + filledId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incipit").value(INCIPIT))
                .andExpect(jsonPath("$.firstLineLocation").value(LOCATION))
                .andExpect(jsonPath("$.explicit").value(EXPLICIT));

        mockMvc.perform(put("/api/books/" + filledId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(FILLED_TITLE, library.getId(), author.getId(), "", "", "")))
                .andExpect(status().isOk());
        assertLines(filledId, null, null, null);

        mockMvc.perform(put("/api/books/" + filledId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(FILLED_TITLE, library.getId(), author.getId(), INCIPIT, "", EXPLICIT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incipit").value(INCIPIT))
                .andExpect(jsonPath("$.explicit").value(EXPLICIT));
        assertLines(filledId, INCIPIT, null, EXPLICIT);

        mockMvc.perform(put("/api/books/" + filledId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(FILLED_TITLE, library.getId(), author.getId(), INCIPIT, LOCATION, EXPLICIT)))
                .andExpect(status().isOk());

        MvcResult cloned = mockMvc.perform(post("/api/books/" + filledId + "/clone"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.incipit").value(INCIPIT))
                .andExpect(jsonPath("$.firstLineLocation").value(LOCATION))
                .andExpect(jsonPath("$.explicit").value(EXPLICIT))
                .andReturn();
        long cloneId = objectMapper.readTree(cloned.getResponse().getContentAsString()).get("id").asLong();
        assertLines(cloneId, INCIPIT, LOCATION, EXPLICIT);

        MvcResult exported = mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andReturn();
        String exportJson = exported.getResponse().getContentAsString();
        JsonNode books = objectMapper.readTree(exportJson).get("books");
        JsonNode exportedFilled = find(books, FILLED_TITLE);
        assertEquals(INCIPIT, exportedFilled.get("incipit").asText());
        assertEquals(LOCATION, exportedFilled.get("firstLineLocation").asText());
        assertEquals(EXPLICIT, exportedFilled.get("explicit").asText());
        JsonNode exportedBlank = find(books, BLANK_TITLE);
        assertTrue(exportedBlank.get("incipit") == null || exportedBlank.get("incipit").isNull());
        assertTrue(exportedBlank.get("explicit") == null || exportedBlank.get("explicit").isNull());

        jdbc.update("update book set incipit = 'temporary', first_line_location = 'Chapter 2', explicit = 'gone' where id = ?", blankId);
        jdbc.update("update book set incipit = null, first_line_location = null, explicit = null where id = ?", filledId);

        MvcResult imported = mockMvc.perform(post("/api/import/json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(exportJson))
                .andReturn();
        assertEquals(200, imported.getResponse().getStatus(), imported.getResponse().getContentAsString());
        assertLines(bookRepository.findAllByTitleOrderByIdAsc(FILLED_TITLE).get(0).getId(), INCIPIT, LOCATION, EXPLICIT);
        assertLines(bookRepository.findAllByTitleOrderByIdAsc(BLANK_TITLE).get(0).getId(), null, null, null);
    }

    private long create(String title, long libraryId, long authorId, String incipit, String location, String explicit)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(title, libraryId, authorId, incipit, location, explicit)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String body(String title, long libraryId, long authorId, String incipit, String location, String explicit)
            throws Exception {
        Map<String, Object> book = new LinkedHashMap<>();
        book.put("title", title);
        book.put("authorId", authorId);
        book.put("libraryId", libraryId);
        book.put("status", "ACTIVE");
        if (incipit != null) {
            book.put("incipit", incipit);
        }
        if (location != null) {
            book.put("firstLineLocation", location);
        }
        if (explicit != null) {
            book.put("explicit", explicit);
        }
        return objectMapper.writeValueAsString(book);
    }

    private void assertLines(long bookId, String incipit, String location, String explicit) {
        Map<String, Object> row = jdbc.queryForMap(
                "select incipit, first_line_location, explicit from book where id = ?", bookId);
        assertEquals(incipit, row.get("incipit"));
        assertEquals(location, row.get("first_line_location"));
        assertEquals(explicit, row.get("explicit"));
    }

    private static JsonNode find(JsonNode books, String title) {
        for (JsonNode book : books) {
            if (title.equals(book.path("title").asText())) {
                return book;
            }
        }
        throw new AssertionError("Missing " + title);
    }

    private void deleteRows() {
        java.util.List<Long> ids = jdbc.queryForList(
                "select id from book where title like 'Incipit %'", Long.class);
        if (!ids.isEmpty()) {
            String in = ids.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("");
            jdbc.update("delete from book_tags where book_id in (" + in + ")");
            jdbc.update("delete from book where id in (" + in + ")");
        }
        jdbc.update("delete from author where name = 'Incipit Author'");
        jdbc.update("delete from library where name = 'Incipit Branch'");
    }
}
