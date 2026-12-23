/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.repository.BookRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Loads catalog rows for one issue and copies the fields the letter needs.
 * The copy is detached so the mail send does not keep a persistence session open.
 */
@Service
@Transactional(readOnly = true)
public class MailingListCatalog {

    private final BookRepository bookRepository;

    public MailingListCatalog(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public List<Title> feastBooks() {
        return snapshots(bookRepository.findBooksWithFeastDay(), false);
    }

    public List<Title> addedBetween(LocalDateTime startUtcInclusive, LocalDateTime endUtcExclusive) {
        return snapshots(bookRepository.findAddedToLibraryBetween(startUtcInclusive, endUtcExclusive), false);
    }

    /**
     * English is not applied here. A title may store several languages,
     * and the issue keeps only those that name English.
     */
    public List<Title> marianMusic() {
        List<Long> ids = bookRepository.findMusicIdsByTag("marian");
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return marianSnapshots(bookRepository.findAllById(ids));
    }

    public List<Title> tagged(Collection<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        List<Long> ids = bookRepository.findIdsByAnyTag(tags);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return snapshots(bookRepository.findAllById(ids), true);
    }

    private static List<Title> snapshots(List<Title> books, boolean withTags) {
        if (books == null || books.isEmpty()) {
            return List.of();
        }
        List<Title> copies = new ArrayList<>(books.size());
        for (Title book : books) {
            if (book == null) {
                continue;
            }
            copies.add(snapshot(book, withTags));
        }
        return copies;
    }

    private static List<Title> marianSnapshots(List<Title> books) {
        if (books == null || books.isEmpty()) {
            return List.of();
        }
        List<Title> copies = new ArrayList<>(books.size());
        for (Title book : books) {
            if (book == null) {
                continue;
            }
            Title copy = snapshot(book, true);
            copy.setItemType(book.getItemType());
            copy.setLanguage(book.getLanguage());
            Author author = book.getAuthor();
            if (author != null && author.getName() != null && !author.getName().isBlank()) {
                Author detached = new Author();
                detached.setName(author.getName());
                copy.setAuthor(detached);
            }
            copies.add(copy);
        }
        return copies;
    }

    private static Title snapshot(Title book, boolean withTags) {
        Title copy = new Title();
        copy.setId(book.getId());
        copy.setTitle(book.getTitle());
        copy.setRelatedFeastDay(book.getRelatedFeastDay());
        copy.setRelatedFeastDayExplanation(book.getRelatedFeastDayExplanation());
        copy.setMainCharacterSex(book.getMainCharacterSex());
        copy.setDateAddedToLibrary(book.getDateAddedToLibrary());
        if (withTags && book.getTagsList() != null) {
            copy.setTagsList(new ArrayList<>(book.getTagsList()));
        }
        return copy;
    }
}
