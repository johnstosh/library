/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.mapper;

import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.CatalogTextLists;
import com.muczynski.library.domain.EcclesiasticalApprovals;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.importdtos.ImportBookDto;

import java.util.List;
import java.util.function.Consumer;

/** Item type, additional authors, music string lists, and ecclesiastical approvals. */
public final class BookMusicFields {

    private BookMusicFields() {
    }

    public static void apply(Title book, BookDto dto) {
        book.setItemType(ItemType.orLiterature(dto.getItemType()));
        if (dto.getLanguage() != null) {
            book.setLanguage(com.muczynski.library.domain.MusicLanguage.normalizeStored(dto.getLanguage()));
        }
        book.setAdditionalAuthors(CatalogTextLists.normalize(dto.getAdditionalAuthors()));
        applyLists(book, dto.getLiturgicalSeason(), dto.getFeastDay(), dto.getMassPart(),
                dto.getChantModeMeter(), dto.getMetricalIndex(), dto.getTuneCopyrightStatus(),
                dto.getLyricsCopyrightStatus(), dto.getScoreFormatsAndNotation(), dto.getSatb());
        EcclesiasticalApprovals.apply(book, dto);
    }

    public static void copyToDto(Title book, BookDto dto) {
        dto.setItemType(ItemType.orLiterature(book.getItemType()));
        dto.setLanguage(book.getLanguage());
        dto.setAdditionalAuthors(CatalogTextLists.copy(book.getAdditionalAuthors()));
        dto.setLiturgicalSeason(CatalogTextLists.copy(book.getLiturgicalSeason()));
        dto.setFeastDay(CatalogTextLists.copy(book.getFeastDay()));
        dto.setMassPart(CatalogTextLists.copy(book.getMassPart()));
        dto.setChantModeMeter(CatalogTextLists.copy(book.getChantModeMeter()));
        dto.setMetricalIndex(CatalogTextLists.copy(book.getMetricalIndex()));
        dto.setTuneCopyrightStatus(CatalogTextLists.copy(book.getTuneCopyrightStatus()));
        dto.setLyricsCopyrightStatus(CatalogTextLists.copy(book.getLyricsCopyrightStatus()));
        dto.setScoreFormatsAndNotation(CatalogTextLists.copy(book.getScoreFormatsAndNotation()));
        dto.setSatb(CatalogTextLists.copy(book.getSatb()));
        EcclesiasticalApprovals.copyToDto(book, dto);
    }

    public static void copyEntity(Title from, Title to) {
        to.setItemType(ItemType.orLiterature(from.getItemType()));
        to.setLanguage(from.getLanguage());
        to.setAdditionalAuthors(CatalogTextLists.copy(from.getAdditionalAuthors()));
        to.setLiturgicalSeason(CatalogTextLists.copy(from.getLiturgicalSeason()));
        to.setFeastDay(CatalogTextLists.copy(from.getFeastDay()));
        to.setMassPart(CatalogTextLists.copy(from.getMassPart()));
        to.setChantModeMeter(CatalogTextLists.copy(from.getChantModeMeter()));
        to.setMetricalIndex(CatalogTextLists.copy(from.getMetricalIndex()));
        to.setTuneCopyrightStatus(CatalogTextLists.copy(from.getTuneCopyrightStatus()));
        to.setLyricsCopyrightStatus(CatalogTextLists.copy(from.getLyricsCopyrightStatus()));
        to.setScoreFormatsAndNotation(CatalogTextLists.copy(from.getScoreFormatsAndNotation()));
        to.setSatb(CatalogTextLists.copy(from.getSatb()));
        EcclesiasticalApprovals.copyEntity(from, to);
    }

    /**
     * A missing item type leaves the stored value, or literature when the row has none.
     * A missing list leaves the stored list. An empty list clears it.
     */
    public static void applyImport(Title book, ImportBookDto dto) {
        if (dto.getItemType() != null) {
            book.setItemType(dto.getItemType());
        } else if (book.getItemType() == null) {
            book.setItemType(ItemType.LITERATURE);
        }
        if (dto.getLanguage() != null) {
            book.setLanguage(com.muczynski.library.domain.MusicLanguage.normalizeStored(dto.getLanguage()));
        }
        applyImportedList(dto.getAdditionalAuthors(), book::setAdditionalAuthors);
        applyImportedList(dto.getLiturgicalSeason(), book::setLiturgicalSeason);
        applyImportedList(dto.getFeastDay(), book::setFeastDay);
        applyImportedList(dto.getMassPart(), book::setMassPart);
        applyImportedList(dto.getChantModeMeter(), book::setChantModeMeter);
        applyImportedList(dto.getMetricalIndex(), book::setMetricalIndex);
        applyImportedList(dto.getTuneCopyrightStatus(), book::setTuneCopyrightStatus);
        applyImportedList(dto.getLyricsCopyrightStatus(), book::setLyricsCopyrightStatus);
        applyImportedList(dto.getScoreFormatsAndNotation(), book::setScoreFormatsAndNotation);
        applyImportedList(dto.getSatb(), book::setSatb);
        EcclesiasticalApprovals.applyImport(book, dto);
    }

    public static void copyToImport(Title book, ImportBookDto dto) {
        dto.setItemType(ItemType.orLiterature(book.getItemType()));
        dto.setLanguage(book.getLanguage());
        dto.setAdditionalAuthors(CatalogTextLists.copy(book.getAdditionalAuthors()));
        dto.setLiturgicalSeason(CatalogTextLists.copy(book.getLiturgicalSeason()));
        dto.setFeastDay(CatalogTextLists.copy(book.getFeastDay()));
        dto.setMassPart(CatalogTextLists.copy(book.getMassPart()));
        dto.setChantModeMeter(CatalogTextLists.copy(book.getChantModeMeter()));
        dto.setMetricalIndex(CatalogTextLists.copy(book.getMetricalIndex()));
        dto.setTuneCopyrightStatus(CatalogTextLists.copy(book.getTuneCopyrightStatus()));
        dto.setLyricsCopyrightStatus(CatalogTextLists.copy(book.getLyricsCopyrightStatus()));
        dto.setScoreFormatsAndNotation(CatalogTextLists.copy(book.getScoreFormatsAndNotation()));
        dto.setSatb(CatalogTextLists.copy(book.getSatb()));
        EcclesiasticalApprovals.copyToImport(book, dto);
    }

    private static void applyLists(Title book, List<String> liturgicalSeason, List<String> feastDay,
            List<String> massPart, List<String> chantModeMeter, List<String> metricalIndex,
            List<String> tuneCopyrightStatus, List<String> lyricsCopyrightStatus,
            List<String> scoreFormatsAndNotation, List<String> satb) {
        book.setLiturgicalSeason(CatalogTextLists.normalize(liturgicalSeason));
        book.setFeastDay(CatalogTextLists.normalize(feastDay));
        book.setMassPart(CatalogTextLists.normalize(massPart));
        book.setChantModeMeter(CatalogTextLists.normalize(chantModeMeter));
        book.setMetricalIndex(CatalogTextLists.normalize(metricalIndex));
        book.setTuneCopyrightStatus(CatalogTextLists.normalize(tuneCopyrightStatus));
        book.setLyricsCopyrightStatus(CatalogTextLists.normalize(lyricsCopyrightStatus));
        book.setScoreFormatsAndNotation(CatalogTextLists.normalize(scoreFormatsAndNotation));
        book.setSatb(CatalogTextLists.normalize(satb));
    }

    private static void applyImportedList(List<String> incoming, Consumer<List<String>> setter) {
        if (incoming != null) {
            setter.accept(CatalogTextLists.normalize(incoming));
        }
    }
}
