/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BookLinesTest {

    @Test
    void keepsSpellingCapitalizationAndPunctuation() {
        String incipit = "“Shew me thy ways, O Lord.”  It  was  Night.";
        assertEquals(incipit, BookLines.verbatim("  " + incipit + " \n"));
    }

    @Test
    void blankBecomesNull() {
        assertNull(BookLines.verbatim(null));
        assertNull(BookLines.verbatim(""));
        assertNull(BookLines.verbatim(" \n\t "));
    }

    @Test
    void keepsALineThatIsOnlyPunctuation() {
        assertEquals("...", BookLines.verbatim("..."));
    }
}
