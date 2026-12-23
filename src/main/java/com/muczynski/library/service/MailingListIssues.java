/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.MainCharacterSex;
import com.muczynski.library.domain.BookLabels;
import com.muczynski.library.domain.MusicLanguage;
import com.muczynski.library.email.HtmlText;
import com.muczynski.library.service.MailingListWindows.DayWindow;
import com.muczynski.library.service.MailingListWindows.InstantWindow;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Picks the books for one issue. Saint issues are one table of book, saint,
 * and feast day. Other issues render each book as its own HTML block.
 * Book has no deleted or removed flag; blank titles are skipped.
 */
public final class MailingListIssues {

    public static final String NO_BOOKS = "There are no titles in this issue.";

    private static final String CELL =
            "padding:8px 10px;background-color:#FFFFFF;color:#3E3B36;font-size:14px;vertical-align:top;border:1px solid #DCC4C9;";

    private static final Pattern OUR_LADY = Pattern.compile(
            "Our Lady(?: of (?:the )?[A-Z][\\p{L}'’.-]+(?: [A-Z][\\p{L}'’.-]+)?)");
    private static final Pattern BLESSED_VIRGIN = Pattern.compile(
            "Most Blessed Virgin Mary|Blessed Virgin Mary");
    private static final Pattern NAMED_SAINT = Pattern.compile(
            "(?<![\\p{L}])(?:Saint|St\\.|Blessed|Venerable) (?:[A-Z][\\p{L}'’.-]+ ){0,3}[A-Z][\\p{L}'’.-]+(?: the [A-Z][\\p{L}'’.-]+)?(?: of (?:the )?[A-Z][\\p{L}'’.-]+(?: [A-Z][\\p{L}'’.-]+)?)?");
    private static final Pattern RELIGIOUS_NAME = Pattern.compile(
            "(?<![\\p{L}])(?:Pope|Mother|Father|Brother|Sister) (?:[A-Z][\\p{L}'’.-]+ ){0,3}[A-Z][\\p{L}'’.-]+(?: the [A-Z][\\p{L}'’.-]+)?");
    private static final Set<String> NAME_STOP = Set.of(
            "Surnamed", "Doctor", "Foundress", "Founder", "Life");

    public record Issue(String text, String html, int bookCount) {
        public static Issue none() {
            return new Issue(NO_BOOKS, "<p>" + NO_BOOKS + "</p>", 0);
        }
    }

    private MailingListIssues() {
    }

    /** Every saint in the window, whether the main character is male, female, or blank. */
    public static Issue saints(List<Title> books, DayWindow window, String baseUrl) {
        return saints(books, window, baseUrl, null);
    }

    /**
     * Saints in the window. A null sex keeps every book. Male or female keeps
     * that sex and every book whose main character is blank.
     */
    public static Issue saints(List<Title> books, DayWindow window, String baseUrl, MainCharacterSex sex) {
        List<Title> matches = new ArrayList<>();
        if (books != null) {
            for (Title book : books) {
                if (!eligible(book) || !MailingListWindows.feastInWindow(book.getRelatedFeastDay(), window)) {
                    continue;
                }
                if (sex != null && book.getMainCharacterSex() != null && book.getMainCharacterSex() != sex) {
                    continue;
                }
                matches.add(book);
            }
        }
        matches.sort(Comparator
                .comparing(Title::getRelatedFeastDay, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(MailingListIssues::title, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Title::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return render(matches, true, baseUrl);
    }

    public static Issue catalog(List<Title> books, InstantWindow window, String baseUrl) {
        List<Title> matches = new ArrayList<>();
        if (books != null) {
            for (Title book : books) {
                if (eligible(book) && addedIn(book, window)) {
                    matches.add(book);
                }
            }
        }
        matches.sort(Comparator
                .comparing(Title::getDateAddedToLibrary, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(MailingListIssues::title, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Title::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return render(matches, false, baseUrl);
    }

    /**
     * English Marian music for one calendar day. Every title whose feast day
     * is that day is included. When the day has none, one title from the same
     * pool is chosen. The choice depends only on the day and the title ids,
     * so every subscriber receives that title.
     */
    public static Issue marianSongs(List<Title> books, LocalDate day, String baseUrl) {
        if (day == null) {
            return Issue.none();
        }
        List<Title> pool = marianPool(books);
        MonthDay feast = MonthDay.from(day);
        List<Title> matches = new ArrayList<>();
        for (Title book : pool) {
            if (feast.equals(book.getRelatedFeastDay())) {
                matches.add(book);
            }
        }
        if (!matches.isEmpty()) {
            matches.sort(Comparator
                    .comparing(Title::getRelatedFeastDay, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(MailingListIssues::title, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Title::getId, Comparator.nullsLast(Comparator.naturalOrder())));
            return render(matches, true, baseUrl);
        }
        if (pool.isEmpty()) {
            return Issue.none();
        }
        pool.sort(Comparator.comparing(Title::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        int index = Math.floorMod(day.toEpochDay(), pool.size());
        return render(List.of(pool.get(index)), false, baseUrl);
    }

    /**
     * Item type music, language English, and the marian genre.
     * {@code Latin, English} matches. {@code Old English} does not.
     */
    static List<Title> marianPool(List<Title> books) {
        List<Title> pool = new ArrayList<>();
        if (books == null) {
            return pool;
        }
        Set<Long> seen = new HashSet<>();
        for (Title book : books) {
            if (!marianEligible(book) || !seen.add(book.getId())) {
                continue;
            }
            pool.add(book);
        }
        return pool;
    }

    static boolean marianEligible(Title book) {
        return eligible(book)
                && book.getItemType() == ItemType.MUSIC
                && MusicLanguage.matchesToken(book.getLanguage(), "English")
                && hasAllTags(book, List.of("marian"));
    }

    public static Issue oneRandom(List<Title> books, List<String> requiredTags, String baseUrl, Random random) {
        List<Title> matches = tagged(books, requiredTags);
        if (matches.isEmpty()) {
            return Issue.none();
        }
        Random source = random == null ? new Random() : random;
        Title picked = matches.get(source.nextInt(matches.size()));
        return render(List.of(picked), false, baseUrl);
    }

    static List<Title> tagged(List<Title> books, List<String> requiredTags) {
        List<Title> matches = new ArrayList<>();
        if (books == null || requiredTags == null || requiredTags.isEmpty()) {
            return matches;
        }
        for (Title book : books) {
            if (eligible(book) && hasAllTags(book, requiredTags)) {
                matches.add(book);
            }
        }
        matches.sort(Comparator.comparing(Title::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        return matches;
    }

    static boolean eligible(Title book) {
        return book != null
                && book.getId() != null
                && book.getTitle() != null
                && !book.getTitle().isBlank();
    }

    static boolean hasAllTags(Title book, List<String> requiredTags) {
        Set<String> have = new HashSet<>();
        if (book.getTagsList() != null) {
            for (String tag : book.getTagsList()) {
                String canonical = BookLabels.getCanonicalLabel(tag);
                if (canonical != null) {
                    have.add(canonical);
                }
            }
        }
        for (String required : requiredTags) {
            if (!have.contains(required)) {
                return false;
            }
        }
        return true;
    }

    private static boolean addedIn(Title book, InstantWindow window) {
        if (window == null) {
            return false;
        }
        LocalDateTime added = book.getDateAddedToLibrary();
        if (added == null) {
            return false;
        }
        return !added.isBefore(window.startUtcInclusive()) && added.isBefore(window.endUtcExclusive());
    }

    private static Issue render(List<Title> books, boolean includeFeast, String baseUrl) {
        if (books.isEmpty()) {
            return Issue.none();
        }
        if (includeFeast) {
            return renderSaintTable(books, baseUrl);
        }
        return renderBlocks(books, baseUrl);
    }

    /**
     * One table. The catalog has no saint-name column. The Saint cell is a name
     * taken from the title when the title names one, and otherwise the feast-day
     * explanation. Both blank leaves the cell blank.
     */
    private static Issue renderSaintTable(List<Title> books, String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl;
        StringBuilder text = new StringBuilder("Title | Saint | Feast day");
        StringBuilder html = new StringBuilder();
        html.append("<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;margin:0;\">");
        html.append("<tr>");
        headerCell(html, "Title");
        headerCell(html, "Saint");
        headerCell(html, "Feast day");
        html.append("</tr>");
        for (Title book : books) {
            String title = book.getTitle().trim();
            String url = base + "/titles/" + book.getId();
            String saint = saintLabel(book);
            String date = book.getRelatedFeastDay() == null ? "" : feastDate(book.getRelatedFeastDay());
            text.append("\n\n").append(title).append(" | ").append(saint).append(" | ").append(date);
            text.append('\n').append(url);
            html.append("<tr>");
            html.append("<td style=\"").append(CELL).append("\">");
            html.append("<a href=\"").append(HtmlText.escape(url))
                    .append("\" style=\"color:#6B2D3C;font-weight:bold;text-decoration:none;\">");
            html.append(HtmlText.escape(title)).append("</a></td>");
            html.append("<td style=\"").append(CELL).append("\">")
                    .append(saint.isEmpty() ? "" : HtmlText.escape(saint)).append("</td>");
            html.append("<td style=\"").append(CELL).append("color:#2F664B;\">")
                    .append(HtmlText.escape(date)).append("</td>");
            html.append("</tr>");
        }
        html.append("</table>");
        return new Issue(text.toString(), html.toString(), books.size());
    }

    private static Issue renderBlocks(List<Title> books, String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl;
        StringBuilder text = new StringBuilder();
        StringBuilder html = new StringBuilder();
        for (Title book : books) {
            String title = book.getTitle().trim();
            String url = base + "/titles/" + book.getId();
            if (text.length() > 0) {
                text.append("\n\n");
            }
            text.append(title).append('\n').append(url);
            html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"margin:0 0 12px 0;\">");
            html.append("<tr><td style=\"padding:12px 14px;background-color:#FFFFFF;border:1px solid #DCC4C9;\">");
            html.append("<a href=\"").append(HtmlText.escape(url))
                    .append("\" style=\"color:#6B2D3C;font-weight:bold;text-decoration:none;\">");
            html.append(HtmlText.escape(title)).append("</a>");
            String author = authorName(book);
            if (!author.isEmpty()) {
                html.append("<br><span style=\"color:#3E3B36;\">")
                        .append(HtmlText.escape(author)).append("</span>");
            }
            html.append("</td></tr></table>");
        }
        return new Issue(text.toString(), html.toString(), books.size());
    }

    private static void headerCell(StringBuilder html, String label) {
        html.append("<th align=\"left\" style=\"padding:8px 10px;background-color:#6B2D3C;color:#F4EBDA;")
                .append("font-weight:bold;font-size:13px;border:1px solid #DCC4C9;\">")
                .append(label)
                .append("</th>");
    }

    /**
     * A name from the title, such as "St. Ambrose" or "Our Lady of Guadalupe".
     * A title that only names the Guadalupe or Loreto shrine still uses that
     * title of Mary. Otherwise the feast-day explanation, as one line.
     */
    private static String saintLabel(Title book) {
        String named = saintFromTitle(book.getTitle());
        if (!named.isEmpty()) {
            return named;
        }
        return saintNote(book);
    }

    private static String saintFromTitle(String title) {
        if (title == null || title.isBlank()) {
            return "";
        }
        String named = firstMatch(OUR_LADY, title);
        if (!named.isEmpty()) {
            return named;
        }
        named = firstMatch(BLESSED_VIRGIN, title);
        if (!named.isEmpty()) {
            return named.equals("Most Blessed Virgin Mary") ? "Blessed Virgin Mary" : named;
        }
        named = firstMatch(NAMED_SAINT, title);
        if (!named.isEmpty()) {
            return named;
        }
        named = firstMatch(RELIGIOUS_NAME, title);
        if (!named.isEmpty()) {
            return named;
        }
        if (title.contains("Mother of God")) {
            return "Mother of God";
        }
        if (title.contains("Guadalupe")) {
            return "Our Lady of Guadalupe";
        }
        if (title.contains("Loreto")) {
            return "Our Lady of Loreto";
        }
        return "";
    }

    private static String firstMatch(Pattern pattern, String title) {
        Matcher matcher = pattern.matcher(title);
        if (!matcher.find()) {
            return "";
        }
        String[] words = matcher.group().trim().split(" ");
        StringBuilder kept = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            boolean afterThe = i > 0 && "the".equals(words[i - 1]);
            if (!afterThe && NAME_STOP.contains(words[i])) {
                break;
            }
            if (kept.length() > 0) {
                kept.append(' ');
            }
            kept.append(words[i]);
        }
        return kept.toString().replaceAll("['’]s$", "");
    }

    /** The feast-day explanation, as one line. Blank when the librarian left it empty. */
    private static String saintNote(Title book) {
        String explanation = book.getRelatedFeastDayExplanation();
        if (explanation == null || explanation.isBlank()) {
            return "";
        }
        return explanation.trim().replaceAll("\\s+", " ");
    }

    private static String authorName(Title book) {
        Author author = book.getAuthor();
        if (author == null || author.getName() == null || author.getName().isBlank()) {
            return "";
        }
        return author.getName().trim();
    }

    private static String feastDate(MonthDay feast) {
        String month = feast.getMonth().getDisplayName(TextStyle.FULL, Locale.US);
        return month + " " + feast.getDayOfMonth();
    }

    private static String title(Title book) {
        return book.getTitle() == null ? "" : book.getTitle();
    }
}
