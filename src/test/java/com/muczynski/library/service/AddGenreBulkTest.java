/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.Title;
import com.muczynski.library.dto.AddGenreResultDto;
import com.muczynski.library.exception.LibraryException;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AddGenreBulkTest {

    @Autowired
    private BookService bookService;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Test
    void addsMarianWithoutRemovingOtherGenres() {
        String token = token();
        Author author = authorRepository.save(author("Author " + token));
        Title plain = bookRepository.save(book("Plain " + token, author, List.of("prayer")));
        Title already = bookRepository.save(book("Already " + token, author, List.of("marian", "hymn-draft")));
        Title duplicate = bookRepository.save(book("Duplicate " + token, author, List.of()));

        AddGenreResultDto result = bookService.addGenreToBooks(
                List.of(plain.getId(), already.getId(), duplicate.getId(), plain.getId(), 9_999_999_999L),
                "Marian");

        assertEquals("marian", result.getGenre());
        assertEquals(2, result.getAddedCount());
        assertEquals(1, result.getAlreadyHadCount());
        assertEquals(1, result.getMissingCount());
        assertEquals(List.of("prayer", "marian"), tags(plain.getId()));
        assertEquals(List.of("marian", "hymn-draft"), tags(already.getId()));
        assertEquals(List.of("marian"), tags(duplicate.getId()));
    }

    @Test
    void rejectsAGenreOutsideTheList() {
        LibraryException error = assertThrows(LibraryException.class,
                () -> bookService.addGenreToBooks(List.of(1L), "devotional"));
        assertEquals("Choose a genre from the list.", error.getMessage());
    }

    @Test
    void rejectsAnEmptySelection() {
        LibraryException error = assertThrows(LibraryException.class,
                () -> bookService.addGenreToBooks(List.of(), "marian"));
        assertEquals("Select at least one title.", error.getMessage());
    }

    private List<String> tags(Long id) {
        return new ArrayList<>(bookRepository.findById(id).orElseThrow().getTagsList());
    }

    private static String token() {
        return "Marian" + UUID.randomUUID().toString().replace("-", "");
    }

    private static Author author(String name) {
        Author author = new Author();
        author.setName(name);
        return author;
    }

    private static Title book(String title, Author author, List<String> tags) {
        Title book = new Title();
        book.setTitle(title);
        book.setAuthor(author);
        book.setStatus(BookStatus.ACTIVE);
        book.setTagsList(new ArrayList<>(tags));
        return book;
    }
}
