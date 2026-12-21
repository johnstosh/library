/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.MailingFrequency;
import com.muczynski.library.domain.MainCharacterSex;
import com.muczynski.library.service.MailingListWindows.DayWindow;
import com.muczynski.library.service.MailingListWindows.SendOrigin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lives of Men Saints and Lives of Women Saints against the production catalog.
 * Skipped unless {@code LIBRARY_JDBC_URL} and {@code DB_PASSWORD} are set.
 * The URL is the prod JDBC URL, for example {@code jdbc:postgresql://host:5432/library}.
 * The user is {@code postgres}.
 */
@EnabledIfEnvironmentVariable(named = "LIBRARY_JDBC_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class MailingListSaintsProdTest {

    private static final String BASE = "https://library.muczynskifamily.com";

    /**
     * An email sent for this Eastern date lists the upcoming week,
     * December 6 through December 13.
     */
    private static final LocalDate WEEKLY_SEND = LocalDate.of(2026, 12, 5);

    @Test
    void weeklySignupListsMenAndWomenWhenTheWindowHasFeastBooks() throws Exception {
        List<Title> books = feastBooks();
        DayWindow window = MailingListWindows.saintDays(
                MailingFrequency.WEEKLY, SendOrigin.SIGNUP, WEEKLY_SEND);
        assertEquals(LocalDate.of(2026, 12, 6), window.startInclusive());
        assertEquals(LocalDate.of(2026, 12, 13), window.endInclusive());

        MailingListIssues.Issue both = MailingListIssues.saints(books, window, BASE);
        MailingListIssues.Issue men = MailingListIssues.saints(books, window, BASE, MainCharacterSex.MALE);
        MailingListIssues.Issue women = MailingListIssues.saints(books, window, BASE, MainCharacterSex.FEMALE);

        int male = 0;
        int female = 0;
        int blank = 0;
        List<String> sample = new ArrayList<>();
        for (Title book : books) {
            if (!MailingListIssues.eligible(book)
                    || !MailingListWindows.feastInWindow(book.getRelatedFeastDay(), window)) {
                continue;
            }
            if (book.getMainCharacterSex() == MainCharacterSex.MALE) {
                male++;
            } else if (book.getMainCharacterSex() == MainCharacterSex.FEMALE) {
                female++;
            } else {
                blank++;
            }
            if (sample.size() < 12) {
                String sex = book.getMainCharacterSex() == null ? "blank" : book.getMainCharacterSex().name();
                sample.add(book.getRelatedFeastDay() + " " + sex + " " + book.getTitle());
            }
        }

        String diagnosis = """
                Men and women letters for weekly signup on %s (window %s through %s).
                Feast books in that window: %d. Male %d, female %d, blank main character %d.
                Men letter books: %d. Women letter books: %d.
                A blank main character is included on both sex lists.
                %s""".formatted(
                WEEKLY_SEND,
                window.startInclusive(),
                window.endInclusive(),
                both.bookCount(),
                male,
                female,
                blank,
                men.bookCount(),
                women.bookCount(),
                String.join("\n", sample));

        assertEquals(male + blank, men.bookCount(), diagnosis);
        assertEquals(female + blank, women.bookCount(), diagnosis);
        assertTrue(both.bookCount() > 0, diagnosis);
        assertTrue(both.text().contains("Title | Saint | Feast day"), diagnosis);
        assertTrue(both.html().contains(">Title<") && both.html().contains(">Saint<")
                && both.html().contains(">Feast day<"), diagnosis);
        assertTrue(both.text().contains("December 7"), diagnosis);
        assertTrue(both.html().contains("Saint Ambrose"), diagnosis);
        assertTrue(men.bookCount() > 0 && women.bookCount() > 0, diagnosis);
    }

    private static List<Title> feastBooks() throws Exception {
        String url = System.getenv("LIBRARY_JDBC_URL");
        String password = System.getenv("DB_PASSWORD");
        String sql = """
                SELECT id, title, related_feast_day, main_character_sex
                FROM book
                WHERE related_feast_day IS NOT NULL
                """;
        List<Title> books = new ArrayList<>();
        try (Connection conn = DriverManager.getConnection(url, "postgres", password);
             PreparedStatement statement = conn.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                Title book = new Title();
                book.setId(rows.getLong("id"));
                book.setTitle(rows.getString("title"));
                LocalDate feast = rows.getObject("related_feast_day", LocalDate.class);
                if (feast != null) {
                    book.setRelatedFeastDay(MonthDay.from(feast));
                }
                String sex = rows.getString("main_character_sex");
                if (sex != null && !sex.isBlank()) {
                    book.setMainCharacterSex(MainCharacterSex.valueOf(sex.trim()));
                }
                books.add(book);
            }
        }
        return books;
    }
}
