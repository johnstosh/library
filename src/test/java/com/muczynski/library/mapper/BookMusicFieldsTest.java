/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.mapper;

import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.importdtos.ImportBookDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BookMusicFieldsTest {

    @Test
    void applyClearsBlankLinesAndDefaultsTheType() {
        Title book = new Title();
        BookDto dto = new BookDto();
        dto.setFeastDay(List.of(" Corpus Christi ", " "));
        dto.setAdditionalAuthors(List.of("Thomas Aquinas", "Thomas Aquinas"));
        BookMusicFields.apply(book, dto);

        assertEquals(ItemType.LITERATURE, book.getItemType());
        assertEquals(List.of("Corpus Christi"), book.getFeastDay());
        assertEquals(List.of("Thomas Aquinas"), book.getAdditionalAuthors());
        assertNull(book.getSatb());

        BookDto out = new BookDto();
        BookMusicFields.copyToDto(book, out);
        assertEquals(ItemType.LITERATURE, out.getItemType());
        assertEquals(List.of("Corpus Christi"), out.getFeastDay());
    }

    @Test
    void importLeavesMissingListsAndClearsAnEmptyList() {
        Title book = new Title();
        book.setItemType(ItemType.MUSIC);
        book.setFeastDay(List.of("Corpus Christi"));
        book.setSatb(List.of("Soprano"));

        ImportBookDto missing = new ImportBookDto();
        BookMusicFields.applyImport(book, missing);
        assertEquals(ItemType.MUSIC, book.getItemType());
        assertEquals(List.of("Corpus Christi"), book.getFeastDay());

        ImportBookDto clear = new ImportBookDto();
        clear.setItemType(ItemType.ART);
        clear.setFeastDay(List.of());
        BookMusicFields.applyImport(book, clear);
        assertEquals(ItemType.ART, book.getItemType());
        assertNull(book.getFeastDay());
        assertEquals(List.of("Soprano"), book.getSatb());
    }
}
