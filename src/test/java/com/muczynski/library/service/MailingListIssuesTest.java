/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.Title;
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
        Title onlyChildrens = book(1L, "Only kids", "childrens");
        Title both = book(2L, "Both", "childrens", "fiction");
        Title fiction = book(3L, "Novel", "fiction");
        Title blank = book(4L, "  ", "childrens", "fiction");
        Title adult = book(5L, "Grown", "adult", "fiction");
        Title readAloud = book(6L, "Aloud", "read-aloud");
        Title variant = book(7L, "Variant", "Children's", "Fiction");
        Title noId = new Title();
        noId.setTitle("Missing id");
        noId.setTagsList(List.of("childrens", "fiction"));
        List<Title> books = List.of(onlyChildrens, both, fiction, blank, adult, readAloud, variant, noId);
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
        assertTrue(childrens.html().contains(BASE + "/titles/7"));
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
        assertTrue(aloud.html().contains(BASE + "/titles/6"));
    }

    @Test
    void saintsIncludeEveryFeastInTheWindowWithTheDateAndExplanation() {
        Title leap = feast(1L, "Leap Saint", MonthDay.of(2, 29), "kept in\nordinary February");
        Title late = feast(2L, "February 28", MonthDay.of(2, 28), null);
        Title march = feast(3L, "March Saint", MonthDay.of(3, 1), "not February");
        Title blank = feast(4L, " ", MonthDay.of(2, 29), "no title");
        Title escaped = feast(5L, "Tom & <Jerry>", MonthDay.of(2, 2), "a <note> & more");
        var window = MailingListWindows.saintDays(
                MailingFrequency.MONTHLY, SendOrigin.SIGNUP, LocalDate.of(2026, 3, 1));

        MailingListIssues.Issue issue = MailingListIssues.saints(
                List.of(march, blank, leap, escaped, late), window, BASE);

        assertEquals(3, issue.bookCount());
        assertTrue(issue.text().startsWith("Title | Saint | Feast day"));
        assertTrue(issue.text().indexOf("Tom & <Jerry>") < issue.text().indexOf("February 28"));
        assertTrue(issue.text().indexOf("February 28 |  | February 28") < issue.text().indexOf("Leap Saint"));
        assertTrue(issue.text().contains("Tom & <Jerry> | a <note> & more | February 2\n" + BASE + "/titles/5"));
        assertTrue(issue.text().contains("February 28 |  | February 28\n" + BASE + "/titles/2"));
        assertTrue(issue.text().contains("Leap Saint | kept in ordinary February | February 29\n" + BASE + "/titles/1"));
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
        assertTrue(issue.html().contains("href=\"" + BASE + "/titles/5\""));
        assertTrue(issue.html().contains("color:#2F664B"));
        assertEquals(1, count(issue.html(), "<table"));
        assertEquals(3, count(issue.html(), "<th "));
        assertEquals(9, count(issue.html(), "<td "));
    }

    @Test
    void weeklySaintTableNamesTheSaintFromTheTitle() {
        Title ambrose = feast(1L, "Saint Ambrose", MonthDay.of(12, 7), null);
        Title life = feast(2L, "The Life and Times of St. Ambrose", MonthDay.of(12, 7), null);
        Title mary = feast(3L, "The Immaculate Conception of the Most Blessed Virgin Mary, Mother of God",
                MonthDay.of(12, 8), null);
        Title motherOfGod = feast(4L, "The Immaculate Conception of the Mother of God", MonthDay.of(12, 8), null);
        Title guadalupe = feast(5L, "Our Lady of Guadalupe: Mother of the Civilization of Love",
                MonthDay.of(12, 12), null);
        Title conquest = feast(6L, "Our Lady of Guadalupe and the Conquest of Darkness", MonthDay.of(12, 12), null);
        Title handbook = feast(7L, "A Handbook on Guadalupe", MonthDay.of(12, 12), null);
        Title loreto = feast(8L, "The Miracle of the Holy House of Loreto", MonthDay.of(12, 10), null);
        Title sheen = feast(9L, "Treasure in Clay: The Autobiography of Fulton J Sheen", MonthDay.of(12, 9),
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

        Title heart = feast(10L, "Life of Blessed Margaret Mary Alacoque of the Sacred Heart", MonthDay.of(10, 16), null);
        Title fursey = feast(11L, "St. Fursey's Life and Visions, and Other Essays", MonthDay.of(1, 16), null);
        Title medal = feast(12L, "Saint Catherine Labouré of the Miraculous Medal", MonthDay.of(11, 28), null);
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
        Title man = feast(1L, "A Man", MonthDay.of(8, 11), null);
        man.setMainCharacterSex(MainCharacterSex.MALE);
        Title woman = feast(2L, "A Woman", MonthDay.of(8, 11), null);
        woman.setMainCharacterSex(MainCharacterSex.FEMALE);
        Title unknown = feast(3L, "Unknown Saint", MonthDay.of(8, 12), null);
        List<Title> books = List.of(man, woman, unknown);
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
        Title book = book(9L, "A Book", "read-aloud");
        Author author = new Author();
        author.setName("Ada & <Bob>");
        book.setAuthor(author);

        MailingListIssues.Issue issue = MailingListIssues.oneRandom(
                List.of(book), List.of("read-aloud"), BASE, new Random(1));

        assertTrue(issue.html().contains("border:1px solid #DCC4C9"));
        assertTrue(issue.html().contains("Ada &amp; &lt;Bob&gt;"));
        assertTrue(issue.html().contains("color:#6B2D3C"));
        assertFalse(issue.text().contains("Ada"));
        assertTrue(issue.text().startsWith("A Book\n" + BASE + "/titles/9"));
    }

    @Test
    void newCatalogUsesTheEasternDayAndSkipsBlankTitles() {
        InstantWindow yesterday = MailingListWindows.catalogAdded(
                MailingFrequency.DAILY, SendOrigin.SCHEDULED, LocalDate.of(2026, 11, 25));
        Title included = added(1L, "Inside", yesterday.startUtcInclusive());
        Title end = added(2L, "Last instant", yesterday.endUtcExclusive().minusNanos(1));
        Title tooEarly = added(3L, "Too early", yesterday.startUtcInclusive().minusNanos(1));
        Title today = added(4L, "Today", yesterday.endUtcExclusive());
        Title blank = added(5L, " ", yesterday.startUtcInclusive());
        Title missing = new Title();
        missing.setId(6L);
        missing.setTitle("No date");

        MailingListIssues.Issue issue = MailingListIssues.catalog(
                List.of(end, today, blank, missing, tooEarly, included), yesterday, BASE);

        assertEquals(2, issue.bookCount());
        assertTrue(issue.text().indexOf("Inside") < issue.text().indexOf("Last instant"));
        assertTrue(issue.html().contains(BASE + "/titles/1"));
        assertTrue(issue.html().contains(BASE + "/titles/2"));
        assertFalse(issue.text().contains("Too early"));
        assertFalse(issue.text().contains("Today"));
        assertFalse(issue.text().contains("No date"));
    }

    @Test
    void marianSongsSendTomorrowsEnglishMusicAndShareOneFallback() {
        LocalDate tomorrow = LocalDate.of(2026, 12, 24);
        Title feast = marian(2L, "O Come Divine Messiah", "English", MonthDay.of(12, 24));
        Title alsoFeast = marian(9L, "A Christmas Hymn", "Latin, English", MonthDay.of(12, 24));
        Title otherDay = marian(1L, "Hail Holy Queen", "English", MonthDay.of(8, 22));
        Title noFeast = marian(4L, "Daily Hymn", "english", null);
        Title oldEnglish = marian(5L, "Old English Hymn", "Old English", MonthDay.of(12, 24));
        Title latin = marian(6L, "Salve Regina", "Latin", MonthDay.of(12, 24));
        Title literature = marian(7L, "A Marian Book", "English", MonthDay.of(12, 24));
        literature.setItemType(ItemType.LITERATURE);
        Title untagged = marian(8L, "Not Marian", "English", MonthDay.of(12, 24));
        untagged.setTagsList(List.of("music"));
        Title blank = marian(3L, " ", "English", MonthDay.of(12, 24));
        List<Title> books = List.of(
                otherDay, latin, alsoFeast, blank, literature, feast, oldEnglish, noFeast, untagged);

        MailingListIssues.Issue issue = MailingListIssues.marianSongs(books, tomorrow, BASE);

        assertEquals(2, issue.bookCount());
        assertTrue(issue.text().indexOf("A Christmas Hymn") < issue.text().indexOf("O Come Divine Messiah"));
        assertTrue(issue.text().contains("A Christmas Hymn |  | December 24\n" + BASE + "/titles/9"));
        assertTrue(issue.text().contains("O Come Divine Messiah |  | December 24\n" + BASE + "/titles/2"));
        assertTrue(issue.html().contains(">Feast day<"));
        assertFalse(issue.text().contains("Hail Holy Queen"));
        assertFalse(issue.text().contains("Daily Hymn"));
        assertFalse(issue.text().contains("Old English Hymn"));
        assertFalse(issue.text().contains("Salve Regina"));
        assertFalse(issue.text().contains("A Marian Book"));
        assertFalse(issue.text().contains("Not Marian"));

        Title alpha = marian(1L, "Alpha", "English", MonthDay.of(5, 1));
        Author author = new Author();
        author.setName("Ada & <Bob>");
        alpha.setAuthor(author);
        Title beta = marian(2L, "Beta", "English", null);
        List<Title> pool = List.of(beta, alpha);
        MailingListIssues.Issue forward = MailingListIssues.marianSongs(pool, tomorrow, BASE);
        MailingListIssues.Issue backward = MailingListIssues.marianSongs(List.of(alpha, beta), tomorrow, BASE);
        int index = Math.floorMod(tomorrow.toEpochDay(), 2);
        String expected = index == 0 ? "Alpha" : "Beta";
        String other = index == 0 ? "Beta" : "Alpha";
        assertEquals(1, forward.bookCount());
        assertEquals(forward.text(), backward.text());
        assertTrue(forward.text().contains(expected));
        assertFalse(forward.text().contains(other));
        assertFalse(forward.html().contains(">Feast day<"));
        if (index == 0) {
            assertTrue(forward.html().contains("Ada &amp; &lt;Bob&gt;"));
            assertFalse(forward.text().contains("Ada"));
        }

        assertEquals(0, MailingListIssues.marianSongs(List.of(latin, literature, untagged), tomorrow, BASE).bookCount());
        assertEquals(MailingListIssues.NO_BOOKS,
                MailingListIssues.marianSongs(List.of(), tomorrow, BASE).text());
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

    private static Title book(Long id, String title, String... tags) {
        Title book = new Title();
        book.setId(id);
        book.setTitle(title);
        book.setTagsList(List.of(tags));
        return book;
    }

    private static Title feast(Long id, String title, MonthDay feast, String explanation) {
        Title book = book(id, title);
        book.setRelatedFeastDay(feast);
        book.setRelatedFeastDayExplanation(explanation);
        return book;
    }

    private static Title marian(Long id, String title, String language, MonthDay feast) {
        Title book = feast(id, title, feast, null);
        book.setItemType(ItemType.MUSIC);
        book.setLanguage(language);
        book.setTagsList(List.of("marian"));
        return book;
    }

    private static Title added(Long id, String title, LocalDateTime added) {
        Title book = book(id, title);
        book.setDateAddedToLibrary(added);
        return book;
    }
}
