/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogBookTextTest {

    @Test
    void prefersTheGutenbergPlainTextAndSkipsLibriVox() {
        String field = "https://librivox.org/city-of-god https://www.gutenberg.org/ebooks/45304";

        assertEquals(
                "https://www.gutenberg.org/cache/epub/45304/pg45304.txt",
                CatalogBookText.candidateUrls(field).get(0));
        assertTrue(CatalogBookText.candidateUrls(field).stream().noneMatch(url -> url.contains("librivox")));
    }

    @Test
    void rewritesAnArchiveDetailsLinkToTheDjvuText() {
        assertEquals(
                "https://archive.org/download/cityofgod00augu/cityofgod00augu_djvu.txt",
                CatalogBookText.candidateUrls("https://archive.org/details/cityofgod00augu").get(0));
    }

    @Test
    void dropsTheGutenbergWrapperAndKeepsInternalSpaces() {
        String raw = """
                The Project Gutenberg license is not the book.
                *** START OF THE PROJECT GUTENBERG EBOOK CITY OF GOD ***
                IMPRIMATUR.

                “Shew me thy ways.”  It  was  Night.
                *** END OF THE PROJECT GUTENBERG EBOOK CITY OF GOD ***
                The license continues.
                """;

        String text = CatalogBookText.clean(raw);

        assertTrue(text.startsWith("IMPRIMATUR."));
        assertTrue(text.contains("“Shew me thy ways.”  It  was  Night."));
        assertFalse(text.contains("Project Gutenberg"));
    }

    @Test
    void readsTheFirstPlainTextLinkThatHasTheBook() {
        String field = "https://www.gutenberg.org/ebooks/45304";
        String story = "*** START OF THIS PROJECT GUTENBERG EBOOK X ***\n"
                + "A".repeat(300) + "\n*** END OF THIS PROJECT GUTENBERG EBOOK X ***\n";
        Map<String, String> pages = Map.of(
                "https://www.gutenberg.org/cache/epub/45304/pg45304.txt", story);

        String text = CatalogTextFetcher.fetch(field, pages::get);

        assertEquals("A".repeat(300), text);
    }

    @Test
    void returnsNullWhenNothingCanBeRead() {
        assertNull(CatalogTextFetcher.fetch("https://librivox.org/only-audio", url -> null));
        assertNull(CatalogTextFetcher.fetch(null, url -> "unused"));
    }
}
