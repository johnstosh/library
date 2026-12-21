/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Book;
import com.muczynski.library.domain.MainCharacterSex;
import com.muczynski.library.domain.MailingFrequency;
import com.muczynski.library.service.MailingListWindows.InstantWindow;
import com.muczynski.library.service.MailingListWindows.SendOrigin;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MailingListIssuesTest {

    private static final String BASE = "https://library.example";

    @Test
    void tagRulesPickOneRandomBookAndSkipBlankTitles() {
        Book onlyChildrens = book(1L, "Only kids", "childrens");
        Book both = book(2L, "Both", "childrens", "fiction");
        Book fiction = book(3L, "Novel", "fiction");
        Book blank = book(4L, "  ", "childrens", "fiction");
        Book adult = book(5L, "Grown", "adult", "fiction");
        Book readAloud = book(6L, "Aloud", "read-aloud");
        Book variant = book(7L, "Variant", "Children's", "Fiction");
        Book noId = new Book();
        noId.setTitle("Missing id");
        noId.setTagsList(List.of("childrens", "fiction"));
        List<Book> books = List.of(onlyChildrens, both, fiction, blank, adult, readAloud, variant, noId);
        Random last = new Random() {
            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        };

        MailingListIssues.Issue childrens = MailingListIssues.oneRandom(
                books, List.of("childrens", "fiction"), BASE, last);
        MailingListIssues.Issue adults = MailingListIssues.oneRandom(
                books, List.of("adult", "fiction"), BASE, last);
        MailingListIssues.Issue aloud = MailingListIssues.oneRandom(
                books, List.of("read-aloud"), BASE, last);

        assertEquals(1, childrens.bookCount());
        assertTrue(childrens.html().contains("Variant"));
        assertTrue(childrens.html().contains(BASE + "/books/7"));
        assertFalse(childrens.text().contains("Only kids"));
        assertFalse(childrens.text().contains("Novel"));
        assertFalse(childrens.text().contains("Grown"));
        assertFalse(childrens.text().contains("Aloud"));
        assertFalse(childrens.text().contains("Missing id"));
        assertEquals(1, adults.bookCount());
        assertTrue(adults.text().contains("Grown"));
        assertFalse(adults.text().contains("Both"));
        assertEquals(1, aloud.bookCount());
        assertTrue(aloud.html().contains("Aloud"));
        assertTrue(aloud.html().contains(BASE + "/books/6"));
    }

    @Test
    void saintsIncludeEveryFeastInTheWindowWithTheDateAndExplanation() {
        Book leap = feast(1L, "Leap Saint", MonthDay.of(2, 29), "kept in\nordinary February");
        Book late = feast(2L, "February 28", MonthDay.of(2, 28), null);
        Book march = feast(3L, "March Saint", MonthDay.of(3, 1), "not February");
        Book blank = feast(4L, " ", MonthDay.of(2, 29), "no title");
        Book escaped = feast(5L, "Tom & <Jerry>", MonthDay.of(2, 2), "a <note> & more");
        var window = MailingListWindows.saintDays(
                MailingFrequency.MONTHLY, SendOrigin.SIGNUP, LocalDate.of(2026, 3, 1));

        MailingListIssues.Issue issue = MailingListIssues.saints(
                List.of(march, blank, leap, escaped, late), window, BASE);

        assertEquals(3, issue.bookCount());
        assertTrue(issue.text().startsWith("Title | Saint | Feast day"));
        assertTrue(issue.text().indexOf("Tom & <Jerry>") < issue.text().indexOf("February 28"));
        assertTrue(issue.text().indexOf("February 28 |  | February 28") < issue.text().indexOf("Leap Saint"));
        assertTrue(issue.text().contains("Tom & <Jerry> | a <note> & more | February 2\n" + BASE + "/books/5"));
        assertTrue(issue.text().contains("February 28 |  | February 28\n" + BASE + "/books/2"));
        assertTrue(issue.text().contains("Leap Saint | kept in ordinary February | February 29\n" + BASE + "/books/1"));
        assertFalse(issue.text().contains("March Saint"));
        assertFalse(issue.text().contains("no title"));
        assertFalse(issue.text().contains("kept in\nordinary"));
        assertTrue(issue.html().contains(">Title<"));
        assertTrue(issue.html().contains(">Saint<"));
        assertTrue(issue.html().contains(">Feast day<"));
        assertTrue(issue.html().contains("Tom &amp; &lt;Jerry&gt;"));
        assertTrue(issue.html().contains("a &lt;note&gt; &amp; more"));
        assertTrue(issue.html().contains("kept in ordinary February"));
        assertFalse(issue.html().contains("Tom & <Jerry>"));
        assertFalse(issue.html().contains("kept in\nordinary"));
        assertTrue(issue.html().contains("href=\"" + BASE + "/books/5\""));
        assertTrue(issue.html().contains("color:#2F664B"));
        assertEquals(1, count(issue.html(), "<table"));
        assertEquals(3, count(issue.html(), "<th "));
        assertEquals(9, count(issue.html(), "<td "));
    }

    @Test
    void weeklySaintTableNamesTheSaintFromTheTitle() {
        Book ambrose = feast(1L, "Saint Ambrose", MonthDay.of(12, 7), null);
        Book life = feast(2L, "The Life and Times of St. Ambrose", MonthDay.of(12, 7), null);
        Book mary = feast(3L, "The Immaculate Conception of the Most Blessed Virgin Mary, Mother of God",
                MonthDay.of(12, 8), null);
        Book motherOfGod = feast(4L, "The Immaculate Conception of the Mother of God", MonthDay.of(12, 8), null);
        Book guadalupe = feast(5L, "Our Lady of Guadalupe: Mother of the Civilization of Love",
                MonthDay.of(12, 12), null);
        Book conquest = feast(6L, "Our Lady of Guadalupe and the Conquest of Darkness", MonthDay.of(12, 12), null);
        Book handbook = feast(7L, "A Handbook on Guadalupe", MonthDay.of(12, 12), null);
        Book loreto = feast(8L, "The Miracle of the Holy House of Loreto", MonthDay.of(12, 10), null);
        Book sheen = feast(9L, "Treasure in Clay: The Autobiography of Fulton J Sheen", MonthDay.of(12, 9),
                "December 9 (dies natalis / designated memorial).");
        var window = MailingListWindows.saintDays(
                MailingFrequency.WEEKLY, SendOrigin.SIGNUP, LocalDate.of(2026, 12, 5));

        MailingListIssues.Issue issue = MailingListIssues.saints(
                List.of(sheen, loreto, handbook, conquest, guadalupe, motherOfGod, mary, life, ambrose),
                window, BASE);

        assertEquals(LocalDate.of(2026, 12, 6), window.startInclusive());
        assertEquals(LocalDate.of(2026, 12, 13), window.endInclusive());
        assertEquals(9, issue.bookCount());
        assertTrue(issue.text().contains("Saint Ambrose | Saint Ambrose | December 7"));
        assertTrue(issue.text().contains("The Life and Times of St. Ambrose | St. Ambrose | December 7"));
        assertTrue(issue.text().contains(
                "The Immaculate Conception of the Most Blessed Virgin Mary, Mother of God | Blessed Virgin Mary | December 8"));
        assertTrue(issue.text().contains(
                "The Immaculate Conception of the Mother of God | Mother of God | December 8"));
        assertTrue(issue.text().contains(
                "Our Lady of Guadalupe: Mother of the Civilization of Love | Our Lady of Guadalupe | December 12"));
        assertTrue(issue.text().contains(
                "Our Lady of Guadalupe and the Conquest of Darkness | Our Lady of Guadalupe | December 12"));
        assertTrue(issue.text().contains("A Handbook on Guadalupe | Our Lady of Guadalupe | December 12"));
        assertTrue(issue.text().contains(
                "The Miracle of the Holy House of Loreto | Our Lady of Loreto | December 10"));
        assertTrue(issue.text().contains(
                "Treasure in Clay: The Autobiography of Fulton J Sheen | December 9 (dies natalis / designated memorial). | December 9"));
        assertTrue(issue.html().contains(">Saint<"));
        assertTrue(issue.html().contains("Our Lady of Guadalupe"));
        assertEquals(1, count(issue.html(), "<table"));

        Book heart = feast(10L, "Life of Blessed Margaret Mary Alacoque of the Sacred Heart", MonthDay.of(10, 16), null);
        Book fursey = feast(11L, "St. Fursey's Life and Visions, and Other Essays", MonthDay.of(1, 16), null);
        Book medal = feast(12L, "Saint Catherine Labouré of the Miraculous Medal", MonthDay.of(11, 28), null);
        var year = new MailingListWindows.DayWindow(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        MailingListIssues.Issue names = MailingListIssues.saints(List.of(heart, fursey, medal), year, BASE);
        assertTrue(names.text().contains(
                "Life of Blessed Margaret Mary Alacoque of the Sacred Heart | Blessed Margaret Mary Alacoque of the Sacred Heart | October 16"));
        assertTrue(names.text().contains("St. Fursey's Life and Visions, and Other Essays | St. Fursey | January 16"));
        assertTrue(names.text().contains(
                "Saint Catherine Labouré of the Miraculous Medal | Saint Catherine Labouré of the Miraculous Medal | November 28"));
    }

    @Test
    void menAndWomenSaintListsKeepThatSexAndABlankMainCharacter() {
        Book man = feast(1L, "A Man", MonthDay.of(8, 11), null);
        man.setMainCharacterSex(MainCharacterSex.MALE);
        Book woman = feast(2L, "A Woman", MonthDay.of(8, 11), null);
        woman.setMainCharacterSex(MainCharacterSex.FEMALE);
        Book unknown = feast(3L, "Unknown Saint", MonthDay.of(8, 12), null);
        List<Book> books = List.of(man, woman, unknown);
        var window = MailingListWindows.saintDays(
                MailingFrequency.MONTHLY, SendOrigin.SCHEDULED, LocalDate.of(2026, 8, 1));

        MailingListIssues.Issue both = MailingListIssues.saints(books, window, BASE);
        MailingListIssues.Issue men = MailingListIssues.saints(books, window, BASE, MainCharacterSex.MALE);
        MailingListIssues.Issue women = MailingListIssues.saints(books, window, BASE, MainCharacterSex.FEMALE);

        assertEquals(3, both.bookCount());
        assertTrue(both.text().contains("Unknown Saint"));
        assertEquals(2, men.bookCount());
        assertTrue(men.text().contains("A Man"));
        assertTrue(men.text().contains("Unknown Saint"));
        assertFalse(men.text().contains("A Woman"));
        assertEquals(2, women.bookCount());
        assertTrue(women.text().contains("A Woman"));
        assertTrue(women.text().contains("Unknown Saint"));
        assertFalse(women.text().contains("A Man"));
    }

    @Test
    void htmlBookBlockShowsTheAuthorAndLeavesPlainTextWithoutIt() {
        Book book = book(9L, "A Book", "read-aloud");
        Author author = new Author();
        author.setName("Ada & <Bob>");
        book.setAuthor(author);

        MailingListIssues.Issue issue = MailingListIssues.oneRandom(
                List.of(book), List.of("read-aloud"), BASE, new Random(1));

        assertTrue(issue.html().contains("border:1px solid #DCC4C9"));
        assertTrue(issue.html().contains("Ada &amp; &lt;Bob&gt;"));
        assertTrue(issue.html().contains("color:#6B2D3C"));
        assertFalse(issue.text().contains("Ada"));
        assertTrue(issue.text().startsWith("A Book\n" + BASE + "/books/9"));
    }

    @Test
    void newCatalogUsesTheEasternDayAndSkipsBlankTitles() {
        InstantWindow yesterday = MailingListWindows.catalogAdded(
                MailingFrequency.DAILY, SendOrigin.SCHEDULED, LocalDate.of(2026, 11, 25));
        Book included = added(1L, "Inside", yesterday.startUtcInclusive());
        Book end = added(2L, "Last instant", yesterday.endUtcExclusive().minusNanos(1));
        Book tooEarly = added(3L, "Too early", yesterday.startUtcInclusive().minusNanos(1));
        Book today = added(4L, "Today", yesterday.endUtcExclusive());
        Book blank = added(5L, " ", yesterday.startUtcInclusive());
        Book missing = new Book();
        missing.setId(6L);
        missing.setTitle("No date");

        MailingListIssues.Issue issue = MailingListIssues.catalog(
                List.of(end, today, blank, missing, tooEarly, included), yesterday, BASE);

        assertEquals(2, issue.bookCount());
        assertTrue(issue.text().indexOf("Inside") < issue.text().indexOf("Last instant"));
        assertTrue(issue.html().contains(BASE + "/books/1"));
        assertTrue(issue.html().contains(BASE + "/books/2"));
        assertFalse(issue.text().contains("Too early"));
        assertFalse(issue.text().contains("Today"));
        assertFalse(issue.text().contains("No date"));
    }

    @Test
    void emptyIssueSaysThereAreNoBooks() {
        MailingListIssues.Issue issue = MailingListIssues.oneRandom(
                List.of(), List.of("read-aloud"), BASE, new Random(1));

        assertEquals(0, issue.bookCount());
        assertEquals(MailingListIssues.NO_BOOKS, issue.text());
        assertTrue(issue.html().contains(MailingListIssues.NO_BOOKS));
    }

    private static int count(String text, String needle) {
        int found = 0;
        int from = 0;
        while (from <= text.length()) {
            int at = text.indexOf(needle, from);
            if (at < 0) {
                return found;
            }
            found++;
            from = at + needle.length();
        }
        return found;
    }

    private static Book book(Long id, String title, String... tags) {
        Book book = new Book();
        book.setId(id);
        book.setTitle(title);
        book.setTagsList(List.of(tags));
        return book;
    }

    private static Book feast(Long id, String title, MonthDay feast, String explanation) {
        Book book = book(id, title);
        book.setRelatedFeastDay(feast);
        book.setRelatedFeastDayExplanation(explanation);
        return book;
    }

    private static Book added(Long id, String title, LocalDateTime added) {
        Book book = book(id, title);
        book.setDateAddedToLibrary(added);
        return book;
    }
}
