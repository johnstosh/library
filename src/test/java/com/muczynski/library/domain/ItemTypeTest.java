/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ItemTypeTest {

    @Test
    void keysAndBlankDefault() {
        assertEquals("music", ItemType.MUSIC.getKey());
        assertEquals(ItemType.LITERATURE, ItemType.fromString(null));
        assertEquals(ItemType.LITERATURE, ItemType.fromString("  "));
        assertEquals(ItemType.MUSIC, ItemType.fromString("MUSIC"));
        assertEquals(ItemType.ART, ItemType.fromString("art"));
        assertEquals(ItemType.LITERATURE, ItemType.orLiterature(null));
        assertThrows(IllegalArgumentException.class, () -> ItemType.fromString("hymn"));
    }

    @Test
    void filterIgnoresUnknownTokens() {
        assertNull(ItemType.tryParseFilter(null));
        assertNull(ItemType.tryParseFilter("nope"));
        assertEquals(ItemType.MUSIC, ItemType.tryParseFilter(" music "));
    }

    @Test
    void textListsTrimAndDropRepeats() {
        assertNull(CatalogTextLists.normalize(null));
        assertNull(CatalogTextLists.normalize(List.of("  ", "")));
        assertEquals(List.of("Advent", "Lent"), CatalogTextLists.normalize(List.of(" Advent ", "Lent", "Advent")));
        assertEquals(List.of("Advent"), CatalogTextLists.copy(List.of("Advent")));
        assertNull(CatalogTextLists.copy(List.of()));
    }
}
