/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.importdtos.ImportBookDto;
import com.muczynski.library.mapper.BookMusicFields;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EcclesiasticalApprovalsTest {

    @Test
    void normalizeTrimsDropsBlanksAndKeepsOrder() {
        EcclesiasticalApproval blank = new EcclesiasticalApproval();
        EcclesiasticalApproval imprimatur = sample();
        imprimatur.setAuthorityName("  Francis Cardinal Spellman  ");
        EcclesiasticalApproval nihil = new EcclesiasticalApproval();
        nihil.setType(EcclesiasticalApprovalType.NIHIL_OBSTAT);
        nihil.setDate(" 1954 ");

        List<EcclesiasticalApproval> kept = EcclesiasticalApprovals.normalize(List.of(blank, imprimatur, nihil));

        assertEquals(2, kept.size());
        assertEquals("Francis Cardinal Spellman", kept.get(0).getAuthorityName());
        assertEquals("1954-03-19", kept.get(0).getDate());
        assertEquals("Granted for 1948 ed.", kept.get(0).getEditionNote());
        assertEquals(EcclesiasticalApprovalType.NIHIL_OBSTAT, kept.get(1).getType());
        assertEquals("1954", kept.get(1).getDate());
        assertNull(EcclesiasticalApprovals.normalize(List.of(blank)));
        assertNull(EcclesiasticalApprovals.normalize(null));
    }

    @Test
    void rejectsARowWithTextAndNoType() {
        EcclesiasticalApproval row = new EcclesiasticalApproval();
        row.setAuthorityName("Francis Cardinal Spellman");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> EcclesiasticalApprovals.normalize(List.of(row)));
        assertEquals(EcclesiasticalApprovals.TYPE_MESSAGE, error.getMessage());
    }

    @Test
    void rejectsADateThatIsNotAYearOrFullDate() {
        assertEquals("1954", EcclesiasticalApprovals.normalizeDate("1954"));
        assertEquals("1954-03-19", EcclesiasticalApprovals.normalizeDate("1954-03-19"));
        assertNull(EcclesiasticalApprovals.normalizeDate("  "));
        for (String bad : List.of("1954-03", "March 19, 1954", "1954-02-29", "0000", "1954-13-01")) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> EcclesiasticalApprovals.normalizeDate(bad));
            assertEquals(EcclesiasticalApprovals.DATE_MESSAGE, error.getMessage());
        }
    }

    @Test
    void importLeavesAMissingListAndClearsAnEmptyList() {
        Title book = new Title();
        book.setEcclesiasticalApprovals(List.of(sample()));

        BookMusicFields.applyImport(book, new ImportBookDto());
        assertEquals(List.of(sample()), book.getEcclesiasticalApprovals());

        ImportBookDto clear = new ImportBookDto();
        clear.setEcclesiasticalApprovals(List.of());
        BookMusicFields.applyImport(book, clear);
        assertNull(book.getEcclesiasticalApprovals());
    }

    @Test
    void applyAndCopyRoundTripTheExample() {
        BookDto dto = new BookDto();
        dto.setEcclesiasticalApprovals(List.of(sample()));
        Title book = new Title();
        BookMusicFields.apply(book, dto);

        BookDto out = new BookDto();
        BookMusicFields.copyToDto(book, out);
        assertEquals(List.of(sample()), out.getEcclesiasticalApprovals());

        Title clone = new Title();
        BookMusicFields.copyEntity(book, clone);
        assertEquals(List.of(sample()), clone.getEcclesiasticalApprovals());
        clone.getEcclesiasticalApprovals().get(0).setAuthorityName("changed");
        assertEquals("Francis Cardinal Spellman", book.getEcclesiasticalApprovals().get(0).getAuthorityName());
    }

    @Test
    void jsonUsesTheEnumKey() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String json = mapper.writeValueAsString(sample());
        assertTrue(json.contains("\"type\":\"imprimatur\""));
        EcclesiasticalApproval back = mapper.readValue(json, EcclesiasticalApproval.class);
        assertEquals(sample(), back);
        assertEquals("Imprimatur", back.getType().getLabel());
        assertThrows(Exception.class, () -> mapper.readValue("{\"type\":\"censor\"}", EcclesiasticalApproval.class));
    }

    private static EcclesiasticalApproval sample() {
        return new EcclesiasticalApproval(
                EcclesiasticalApprovalType.IMPRIMATUR,
                "Francis Cardinal Spellman",
                "Archbishop of New York",
                "Archdiocese of New York",
                "1954-03-19",
                "Granted for 1948 ed.");
    }
}
