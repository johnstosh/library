/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MusicLanguageTest {

    @Test
    void languageLineKeepsNamedLanguagesInOrder() {
        assertEquals("Latin", MusicLanguage.fromDescription("Language: Latin."));
        assertEquals("Latin", MusicLanguage.fromDescription("Language: Lating"));
        assertEquals("Latin", MusicLanguage.fromDescription("Languages: Latino."));
        assertEquals("Latin, English, Dutch", MusicLanguage.fromDescription(
                "Notes.\nLanguage: Latin, with translations in English and Dutch."));
        assertEquals("Latin, Greek", MusicLanguage.fromDescription("Language: Latin (Kyrie: Greek)"));
        assertEquals("Greek, Latin", MusicLanguage.fromDescription("Language: Greek and Latin"));
        assertEquals("Russian, Latin", MusicLanguage.fromDescription(
                "Language: Russian (1st Version) Latin (2nd Version)."));
        assertEquals("Ancient Greek, Latin", MusicLanguage.fromDescription(
                "Language: Ancient Greek (Kyrie movement only), Latin."));
        assertEquals("German, French, Latin, English", MusicLanguage.fromDescription(
                "Language: German, French, Latin, English [1 song, vol.2]."));
        assertEquals("Latin", MusicLanguage.fromDescription("Language: Textless / Latin"));
        assertEquals("Slavonic, Latin", MusicLanguage.fromDescription(
                "Language: Slavonic (1st version) Latin (2nd version)."));
        assertNull(MusicLanguage.fromDescription("Language: Unknown"));
        assertNull(MusicLanguage.fromDescription("Language: <!--replace with correct language-->"));
        assertNull(MusicLanguage.fromDescription("the language of this sequence was adapted"));
    }

    @Test
    void gregobasePrefixAndCodes() {
        assertEquals("Latin", MusicLanguage.fromDescription("Latin. Alleluia. GregoBase 1."));
        assertEquals("English", MusicLanguage.fromDescription("en. Antiphona. GregoBase 2."));
        assertEquals("Portuguese, Latin", MusicLanguage.fromDescription("pt, la. Introitus. GregoBase 18412."));
        assertEquals("Latin", MusicLanguage.fromDescription("Latin hymn. Hymn. GregoBase 9."));
        assertEquals("Old English", MusicLanguage.fromDescription("ang. Toni Communes. GregoBase 3."));
        assertEquals("Chinese", MusicLanguage.fromDescription("zh. GregoBase 4."));
        assertEquals("Bahnar", MusicLanguage.fromDescription("bdq. Something. GregoBase 5."));
        assertEquals("Vietnamese", MusicLanguage.fromDescription("vi. Antiphona. GregoBase 6."));
    }

    @Test
    void cpdlUsesTheLanguageAtTheEndOfTheSecondLine() {
        assertEquals("Latin", MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Masses Latin.\n"));
        assertEquals("Galician-Portuguese", MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Chants Galician-Portuguese."));
        assertEquals("Creole", MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Villancicos Mexican Creole."));
        assertEquals("Flemish", MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Motets Flemish."));
        assertEquals("Sardinian", MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Antiphons Sardinian."));
        assertNull(MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Masses."));
        assertNull(MusicLanguage.fromDescription(
                "Choral Public Domain Library. Title.\nSacred / Motets Unknown."));
    }

    @Test
    void doesNotInferLatinFromGregorianOrCmaa() {
        assertNull(MusicLanguage.fromDescription(
                "IMSLP. Alleluia Excita (Gregorian Chant).\nPDF files: score.pdf"));
        assertNull(MusicLanguage.fromDescription(
                "Church Music Association of America. books/hymns/sample.pdf. | Arranger: Smith"));
        assertNull(MusicLanguage.fromDescription(null));
        assertNull(MusicLanguage.fromDescription("  "));
    }

    @Test
    void explicitLineWinsAndDoesNotFallThrough() {
        assertNull(MusicLanguage.fromDescription(
                "Language: Unknown\nLatin. Alleluia. GregoBase 1."));
    }

    @Test
    void tokenMatchIgnoresSpacesButNotShorterNames() {
        assertTrue(MusicLanguage.matchesToken("Latin, English", "English"));
        assertTrue(MusicLanguage.matchesToken("Latin,English", "Latin"));
        assertTrue(MusicLanguage.matchesToken("Old English", "Old English"));
        assertFalse(MusicLanguage.matchesToken("Old English", "English"));
        assertFalse(MusicLanguage.matchesToken("Church Slavonic", "Slavonic"));
        assertFalse(MusicLanguage.matchesToken("", "Latin"));
        assertFalse(MusicLanguage.matchesToken(null, "Latin"));
        assertEquals(List.of("Latin", "English"), MusicLanguage.tokens("Latin, English"));
    }

    @Test
    void filterTreatsUnsetAsItsOwnChip() {
        MusicLanguage.Filter filter = MusicLanguage.parseFilter("Latin, unset, Church Slavonic, Latin");
        assertEquals(List.of("Latin", "Church Slavonic"), filter.languages);
        assertTrue(filter.unset);
        assertTrue(filter.isActive());
        assertFalse(MusicLanguage.parseFilter("").isActive());
    }
}
