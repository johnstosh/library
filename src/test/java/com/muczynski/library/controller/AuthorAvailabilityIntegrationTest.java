/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthorAvailabilityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private BookRepository bookRepository;

    @Test
    @WithMockUser
    void getAuthorAvailability_rollsUpYdlAndEmuFlags() throws Exception {
        Author ydlAuthor = new Author();
        ydlAuthor.setName("Availability YDL Author");
        ydlAuthor = authorRepository.save(ydlAuthor);

        Author emuAuthor = new Author();
        emuAuthor.setName("Availability EMU Author");
        emuAuthor = authorRepository.save(emuAuthor);

        Author noneAuthor = new Author();
        noneAuthor.setName("Availability None Author");
        noneAuthor = authorRepository.save(noneAuthor);

        Author aclaAuthor = new Author();
        aclaAuthor.setName("Availability ACLA Author");
        aclaAuthor = authorRepository.save(aclaAuthor);

        Author wccAuthor = new Author();
        wccAuthor.setName("Availability WCC Author");
        wccAuthor = authorRepository.save(wccAuthor);
        Author msuAuthor = new Author();
        msuAuthor.setName("Availability MSU Author");
        msuAuthor = authorRepository.save(msuAuthor);

        Title ydlBook = new Title();
        ydlBook.setTitle("YDL Paper and Audio");
        ydlBook.setAuthor(ydlAuthor);
        ydlBook.setStatus(BookStatus.ACTIVE);
        ydlBook.setDateAddedToLibrary(LocalDateTime.now());
        ydlBook.setYdlPaperAvailable(true);
        ydlBook.setYdlEbookAvailable(false);
        ydlBook.setYdlAudioAvailable(true);
        bookRepository.save(ydlBook);

        Title emuBook = new Title();
        emuBook.setTitle("EMU Ebook");
        emuBook.setAuthor(emuAuthor);
        emuBook.setStatus(BookStatus.ACTIVE);
        emuBook.setDateAddedToLibrary(LocalDateTime.now());
        emuBook.setEmuEbookAvailable(true);
        bookRepository.save(emuBook);

        Title noneBook = new Title();
        noneBook.setTitle("No Holdings");
        noneBook.setAuthor(noneAuthor);
        noneBook.setStatus(BookStatus.ACTIVE);
        noneBook.setDateAddedToLibrary(LocalDateTime.now());
        noneBook.setYdlPaperAvailable(false);
        bookRepository.save(noneBook);

        Title aclaBook = new Title();
        aclaBook.setTitle("ACLA Paper and Ebook");
        aclaBook.setAuthor(aclaAuthor);
        aclaBook.setStatus(BookStatus.ACTIVE);
        aclaBook.setDateAddedToLibrary(LocalDateTime.now());
        aclaBook.setAclaPaperAvailable(true);
        aclaBook.setAclaEbookAvailable(true);
        aclaBook.setAclaAudioAvailable(false);
        bookRepository.save(aclaBook);

        Title wccBook = new Title();
        wccBook.setTitle("WCC Audio");
        wccBook.setAuthor(wccAuthor);
        wccBook.setStatus(BookStatus.ACTIVE);
        wccBook.setDateAddedToLibrary(LocalDateTime.now());
        wccBook.setWccAudioAvailable(true);
        wccBook.setWccPaperAvailable(false);
        wccBook.setWccEbookAvailable(false);
        bookRepository.save(wccBook);
        Title msuBook = new Title();
        msuBook.setTitle("MSU Audio");
        msuBook.setAuthor(msuAuthor);
        msuBook.setStatus(BookStatus.ACTIVE);
        msuBook.setDateAddedToLibrary(LocalDateTime.now());
        msuBook.setMsuAudioAvailable(true);
        msuBook.setMsuPaperAvailable(false);
        msuBook.setMsuEbookAvailable(false);
        bookRepository.save(msuBook);

        mockMvc.perform(get("/api/authors/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.authorId == " + ydlAuthor.getId() + ")].hasYdlBook").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + ydlAuthor.getId() + ")].hasYdlEbook").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.authorId == " + ydlAuthor.getId() + ")].hasYdlAudio").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + emuAuthor.getId() + ")].hasEmuEbook").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + aclaAuthor.getId() + ")].hasAclaBook").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + aclaAuthor.getId() + ")].hasAclaEbook").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + aclaAuthor.getId() + ")].hasAclaAudio").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.authorId == " + wccAuthor.getId() + ")].hasWccAudio").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + wccAuthor.getId() + ")].hasWccBook").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.authorId == " + wccAuthor.getId() + ")].hasWccEbook").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.authorId == " + msuAuthor.getId() + ")].hasMsuAudio").value(hasItem(true)))
                .andExpect(jsonPath("$[?(@.authorId == " + msuAuthor.getId() + ")].hasMsuBook").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.authorId == " + msuAuthor.getId() + ")].hasMsuEbook").value(hasItem(false)))
                .andExpect(jsonPath("$[?(@.authorId == " + noneAuthor.getId() + ")]").isEmpty());
    }
}
