/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import com.muczynski.library.domain.EcclesiasticalApproval;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Asks the model for the opening of a book, then for the ending.
 *
 * <p>The opening is the first 5,000 characters. When the incipit is missing,
 * the same question is asked of the first 10,000 and then the first 20,000.
 * A window that contains a preface, introduction, or contents, and no chapter
 * or prologue, is skipped. The ending starts at the last 10,000 characters
 * and walks toward the front in 10,000-character windows that overlap by
 * 2,000, until the explicit is found. A window that contains the mark
 * "The End", with the sentence before that mark inside the window, is the
 * last window read. The model returns the incipit and the explicit in its
 * JSON answer. A clause that stops at a comma, the mark
 * "The End", a heading such as "CONCLUSION.", or a quotation mark alone is
 * not stored. That excerpt is asked once more, and the next sentence is
 * stored as the model wrote it. A value the model cannot find stays null.
 */
public final class BookLinesExtractor {

    static final int[] HEAD_WINDOWS = {5_000, 10_000, 20_000};
    static final int TAIL_WINDOW = 10_000;
    static final int TAIL_OVERLAP = 2_000;

    private static final String SYSTEM = """
            You extract catalog fields from an excerpt of a book.
            Reply with one JSON object and no other text.
            Copy spelling, capitalization, and punctuation exactly as printed. Do not modernize spelling.
            Do not invent text. Use JSON null when a value is not in the excerpt.""";

    private BookLinesExtractor() {
    }

    @FunctionalInterface
    public interface LinesModel {
        /** The model's answer. Null or unusable JSON is treated as a miss for that excerpt. */
        String complete(String system, String user);
    }

    public record ExtractedBookLines(
            boolean headKnown,
            String incipit,
            String firstLineLocation,
            Integer chapterCount,
            List<EcclesiasticalApproval> ecclesiasticalApprovals,
            boolean tailKnown,
            String explicit,
            String explicitLocation,
            Integer explicitChapter) {
    }

    public static ExtractedBookLines extract(String text, LinesModel model) {
        if (text == null || text.isBlank()) {
            return new ExtractedBookLines(false, null, null, null, null, false, null, null, null);
        }
        Opening opening = opening(text, model);
        Ending ending = ending(text, opening.chapterCount, model);
        return new ExtractedBookLines(
                opening.known,
                opening.incipit,
                opening.location,
                opening.chapterCount,
                opening.approvals,
                ending.known,
                ending.explicit,
                ending.location,
                ending.chapter);
    }

    private static Opening opening(String text, LinesModel model) {
        Opening best = Opening.empty();
        for (int window : HEAD_WINDOWS) {
            String excerpt = CatalogBookText.head(text, window);
            if (frontMatterOnly(excerpt, text)) {
                continue;
            }
            BookLinesJson.HeadRead read = BookLinesJson.head(model.complete(SYSTEM, headPrompt(excerpt)));
            if (read != null) {
                best = best.with(read, excerpt);
                if (best.incipit == null && askAgain(excerpt, read.incipit(), read.location())) {
                    BookLinesJson.HeadRead again = BookLinesJson.head(
                            model.complete(SYSTEM, headCorrection(excerpt, read.incipit())));
                    if (again != null && !sameFolded(read.incipit(), again.incipit())) {
                        best = best.with(again, excerpt);
                    }
                }
            }
            if (best.incipit != null || excerpt.length() == text.length()) {
                break;
            }
        }
        return best;
    }

    private static Ending ending(String text, Integer chapterCount, LinesModel model) {
        boolean parsed = false;
        int end = text.length();
        while (end > 0) {
            int start = Math.max(0, end - TAIL_WINDOW);
            String excerpt = text.substring(start, end);
            BookLinesJson.TailRead read = BookLinesJson.tail(
                    model.complete(SYSTEM, tailPrompt(excerpt, start, end, text.length(), chapterCount)));
            if (read != null) {
                parsed = true;
                String explicit = acceptReported(excerpt, read.explicit(), null);
                if (explicit != null && chapterMatches(chapterCount, read.chapter())) {
                    return new Ending(true, explicit, read.location(), read.chapter());
                }
                if (askAgain(excerpt, read.explicit(), null)) {
                    BookLinesJson.TailRead again = BookLinesJson.tail(model.complete(
                            SYSTEM, tailCorrection(excerpt, chapterCount, read.explicit())));
                    if (again != null) {
                        String second = acceptReported(excerpt, again.explicit(), null);
                        if (second != null && chapterMatches(chapterCount, again.chapter())) {
                            return new Ending(true, second, again.location(), again.chapter());
                        }
                        boolean verseFragment = sameFolded(read.explicit(), again.explicit())
                                && continuesASentence(excerpt, read.explicit());
                        if (verseFragment || severalSentences(read.explicit())) {
                            BookLinesJson.TailRead third = BookLinesJson.tail(model.complete(
                                    SYSTEM, verseFragment
                                    ? tailFocus(excerpt, again.explicit())
                                    : tailOneSentence(excerpt, again.explicit())));
                            if (third != null) {
                                String thirdLine = acceptReported(excerpt, third.explicit(), null);
                                if (thirdLine != null && chapterMatches(chapterCount, third.chapter())) {
                                    return new Ending(true, thirdLine, third.location(), third.chapter());
                                }
                            }
                        }
                    }
                }
            }
            if (closingMarkOwnsThisWindow(excerpt)) {
                return parsed ? Ending.blank() : Ending.unknown();
            }
            if (start == 0) {
                break;
            }
            int nextEnd = start + TAIL_OVERLAP;
            if (nextEnd >= end) {
                break;
            }
            end = nextEnd;
        }
        return parsed ? Ending.blank() : Ending.unknown();
    }

    /**
     * The model has to return the sentence. A comma clause, "The End", or a
     * quotation mark alone is refused so the same excerpt can be asked again.
     */
    static String acceptSentence(String value) {
        if (value == null || value.isBlank() || !containsLetter(value)) {
            return null;
        }
        String trimmed = value.strip();
        if (isClosingMark(trimmed) || hasTrailingClosingMark(trimmed) || !endsSentence(trimmed)) {
            return null;
        }
        return trimmed;
    }

    /**
     * A preface, a heading, a comma clause, or only the last line of a verse
     * is refused so the same excerpt can be asked again.
     */
    static String acceptReported(String excerpt, String value, String location) {
        String sentence = acceptSentence(value);
        if (sentence == null || isPreface(location) || isHeading(sentence)
                || beforeFirstChapter(excerpt, sentence) || continuesASentence(excerpt, sentence)
                || severalSentences(sentence)) {
            return null;
        }
        return sentence;
    }

    /** A non-blank answer that is not the whole sentence is asked again. */
    private static boolean askAgain(String excerpt, String value, String location) {
        return value != null && !value.isBlank() && acceptReported(excerpt, value, location) == null;
    }

    private static boolean isPreface(String location) {
        return location != null && location.toLowerCase(java.util.Locale.ROOT).contains("preface");
    }

    /** A section label such as "CONCLUSION." or "Chapter I." is not a sentence. */
    private static boolean isHeading(String sentence) {
        String core = sentence.strip();
        if (core.matches("(?i)[\\s\"'“”‘’]*chapter\\s+[0-9ivxlcdm]+[\\s.!?\"'“”‘’]*")) {
            return true;
        }
        if (core.matches("(?i)[\\s\"'“”‘’]*(conclusion|preface|introduction|contents|prologue|epilogue|finis)[\\s.!?\"'“”‘’]*")) {
            return true;
        }
        String words = core.replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
        return !words.contains(" ");
    }

    /**
     * A sentence copied from before the prologue or the first chapter is not
     * the incipit. Line-break hyphens and a corrected first word still count.
     */
    private static boolean beforeFirstChapter(String excerpt, String sentence) {
        if (excerpt == null || sentence == null) {
            return false;
        }
        String foldedExcerpt = fold(excerpt);
        String foldedSentence = fold(sentence);
        int work = firstWorkStart(excerpt);
        if (work >= 0) {
            int at = foldedExcerpt.indexOf(foldedSentence);
            if (at >= 0) {
                return at < work;
            }
            int cut = Math.min(work, foldedExcerpt.length());
            String front = foldedExcerpt.substring(0, cut);
            String body = foldedExcerpt.substring(cut);
            return fragmentIn(front, foldedSentence) && !fragmentIn(body, foldedSentence);
        }
        int at = foldedExcerpt.indexOf(foldedSentence);
        if (at < 0) {
            return false;
        }
        String kind = null;
        java.util.regex.Matcher matcher = HEADING_LINE.matcher(excerpt);
        while (matcher.find()) {
            int foldedAt = fold(excerpt.substring(0, matcher.start())).length();
            if (foldedAt > at) {
                break;
            }
            kind = matcher.group(1).toLowerCase(java.util.Locale.ROOT);
        }
        return kind != null && !kind.startsWith("chapter") && !kind.startsWith("prologue");
    }

    /** The excerpt is a preface, introduction, or contents, and the work has not started. */
    private static boolean frontMatterOnly(String excerpt, String text) {
        if (excerpt.length() == text.length()) {
            return false;
        }
        boolean front = false;
        boolean work = false;
        java.util.regex.Matcher matcher = HEADING_LINE.matcher(excerpt);
        while (matcher.find()) {
            String kind = matcher.group(1).toLowerCase(java.util.Locale.ROOT);
            if (kind.startsWith("chapter") || kind.startsWith("prologue")) {
                work = true;
            } else {
                front = true;
            }
        }
        return front && !work;
    }

    /** Folded offset of the prologue, or of the first chapter when there is no prologue. */
    private static int firstWorkStart(String excerpt) {
        java.util.regex.Matcher matcher = HEADING_LINE.matcher(excerpt);
        while (matcher.find()) {
            String kind = matcher.group(1).toLowerCase(java.util.Locale.ROOT);
            if (kind.startsWith("chapter") || kind.startsWith("prologue")) {
                return fold(excerpt.substring(0, matcher.start())).length();
            }
        }
        return -1;
    }

    /** A long copied phrase is enough when the model has joined a line-break hyphen or fixed one word. */
    private static boolean fragmentIn(String haystack, String sentence) {
        final int need = 48;
        if (sentence.length() < need || haystack.isEmpty()) {
            return false;
        }
        for (int i = 0; i + need <= sentence.length(); i += 16) {
            if (haystack.contains(sentence.substring(i, i + need))) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameFolded(String left, String right) {
        return left != null && right != null && fold(left).equals(fold(right));
    }

    /** The printed lines before the fragment, with their line breaks kept. */
    private static String wordsBefore(String excerpt, String fragment) {
        if (excerpt == null || fragment == null) {
            return "";
        }
        int at = originalIndex(excerpt, fold(fragment));
        if (at <= 0) {
            return "";
        }
        return excerpt.substring(Math.max(0, at - 400), at).strip();
    }

    /** The printed verse around the rejected line, including the closing mark when it follows. */
    private static String localPassage(String excerpt, String fragment) {
        int at = originalIndex(excerpt, fold(fragment));
        if (at < 0) {
            return excerpt.length() <= 1_200 ? excerpt : excerpt.substring(excerpt.length() - 1_200);
        }
        int from = Math.max(0, at - 400);
        int to = Math.min(excerpt.length(), at + 200);
        return excerpt.substring(from, to).strip();
    }

    /** Original offset where the folded fragment begins. Folding is only for the search. */
    private static int originalIndex(String excerpt, String foldedFragment) {
        if (foldedFragment == null || foldedFragment.isEmpty()) {
            return -1;
        }
        String foldedExcerpt = fold(excerpt);
        int at = foldedExcerpt.indexOf(foldedFragment);
        if (at <= 0) {
            return -1;
        }
        int lo = 0;
        int hi = excerpt.length();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (fold(excerpt.substring(0, mid)).length() < at) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    /**
     * The closing mark sits far enough into this window that the sentence
     * before it cannot be in an earlier window.
     */
    private static boolean closingMarkOwnsThisWindow(String excerpt) {
        java.util.regex.Matcher mark = CLOSING_MARK_LINE.matcher(excerpt);
        return mark.find() && mark.start() > TAIL_OVERLAP;
    }

    /** The reported sentence is only the tail of a longer sentence in the excerpt. */
    private static boolean continuesASentence(String excerpt, String sentence) {
        if (excerpt == null || sentence == null) {
            return false;
        }
        String foldedExcerpt = fold(excerpt);
        String foldedSentence = fold(sentence);
        int at = foldedExcerpt.indexOf(foldedSentence);
        if (at <= 0) {
            return false;
        }
        int i = at - 1;
        while (i >= 0 && foldedExcerpt.charAt(i) == ' ') {
            i--;
        }
        return i >= 0 && foldedExcerpt.charAt(i) == ',';
    }

    private static String fold(String value) {
        StringBuilder folded = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '’' || c == '‘' || c == '`') {
                c = '\'';
            }
            if (c == '\u00ad') {
                continue;
            }
            // A hyphen at a line break is dropped so a joined word still matches. The stored sentence is unchanged.
            if (c == '-' || c == '\u2010') {
                int j = i + 1;
                while (j < value.length() && Character.isWhitespace(value.charAt(j))) {
                    j++;
                }
                if (j > i + 1 && j < value.length() && Character.isLetter(value.charAt(j))) {
                    i = j - 1;
                    continue;
                }
            }
            if (Character.isWhitespace(c)) {
                if (folded.length() == 0 || folded.charAt(folded.length() - 1) == ' ') {
                    continue;
                }
                folded.append(' ');
            } else {
                folded.append(c);
            }
        }
        return folded.toString().strip();
    }

    private static boolean endsSentence(String value) {
        int i = value.strip().length() - 1;
        String trimmed = value.strip();
        while (i >= 0 && isClosingQuote(trimmed.charAt(i))) {
            i--;
        }
        if (i < 0) {
            return false;
        }
        char c = trimmed.charAt(i);
        return c == '.' || c == '!' || c == '?';
    }

    private static boolean containsLetter(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isLetter(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isClosingMark(String value) {
        return CLOSING_MARK.matcher(value.strip()).matches();
    }

    private static boolean hasTrailingClosingMark(String explicit) {
        return TRAILING_MARK.matcher(explicit.strip()).find();
    }

    private static boolean isClosingQuote(char c) {
        return c == '"' || c == '\'' || c == '“' || c == '”' || c == '‘' || c == '’';
    }

    /** When the opening named a chapter count, the explicit has to come from that chapter. */
    /** A null chapter means the model is not sure, so it does not contradict the opening count. */
    private static boolean chapterMatches(Integer expected, Integer actual) {
        return expected == null || actual == null || expected.equals(actual);
    }

    /** More than one sentence was returned. Abbreviations such as Dr. do not count. */
    private static boolean severalSentences(String value) {
        if (value == null) {
            return false;
        }
        String body = value.strip();
        int end = body.length() - 1;
        while (end >= 0 && "\"'“”‘’".indexOf(body.charAt(end)) >= 0) {
            end--;
        }
        if (end >= 0 && ".!?".indexOf(body.charAt(end)) >= 0) {
            end--;
        }
        for (int i = 0; i <= end; i++) {
            char c = body.charAt(i);
            if (c != '.' && c != '!' && c != '?') {
                continue;
            }
            if (c == '.' && shortAbbreviation(body, i)) {
                continue;
            }
            int j = i + 1;
            while (j < body.length() && Character.isWhitespace(body.charAt(j))) {
                j++;
            }
            if (j < body.length() && Character.isUpperCase(body.charAt(j))) {
                return true;
            }
        }
        return false;
    }

    private static boolean shortAbbreviation(String value, int period) {
        int start = period - 1;
        while (start >= 0 && Character.isLetter(value.charAt(start))) {
            start--;
        }
        int length = period - start - 1;
        return length > 0 && length <= 2 && (start < 0 || !Character.isLetter(value.charAt(start)));
    }

    private static String headPrompt(String excerpt) {
        return """
                This is the opening of the book, the first %d characters of the text.

                Return JSON with these keys:
                - "chapterCount": how many chapters the book has, when a table of contents or the chapter headings in this excerpt make the count clear, otherwise null.
                - "incipit": the opening sentence of the first chapter, copied through its closing period. A preface is not the incipit. Do not stop at a comma or after only the first clause. Do not return only the last line of a verse. Skip an editor's preface, a table of contents, epigraphs, and an introduction. Do not skip a prologue. null if the incipit is not in this excerpt.
                - "incipitLocation": where the incipit was taken from, such as "Chapter 1" or "Prologue". null if you are not sure.
                - "ecclesiasticalApprovals": an array of imprimi potest, nihil obstat, imprimatur, concordat, and permissu superiorum printed in this excerpt. Each item has "type" (one of imprimi_potest, nihil_obstat, imprimatur, concordat, permissu_superiorum), "authorityName", "authorityTitle", "jurisdiction", "date" ("YYYY" or "YYYY-MM-DD"), and "editionNote". Use null for an unknown part. An empty array when none are printed.

                Text:
                %s""".formatted(excerpt.length(), excerpt);
    }

    private static String headCorrection(String excerpt, String previous) {
        return """
                The previous JSON gave this incipit:
                %s

                That is not the incipit. Return one JSON object with the same keys as before.
                A preface is not the incipit. incipit must be the opening sentence of the first chapter, copied through its closing period. Do not stop at a comma or after only the first clause. Do not return only the last line of a verse. null if the incipit is not in this excerpt.

                Text:
                %s""".formatted(shown(previous), excerpt);
    }

    private static String tailPrompt(String excerpt, int start, int end, int total, Integer chapterCount) {
        String expectation = chapterCount == null
                ? "The number of chapters is not known. Return the chapter number of the explicit when this excerpt shows it."
                : "The opening of the book showed " + chapterCount + " chapters. The explicit is the closing sentence of chapter "
                + chapterCount + ".";
        return """
                This is the ending of the book, characters %d through %d of %d, a %d-character window read backward from the end.
                %s

                Return JSON with these keys:
                - "explicit": the closing sentence of the last chapter, copied through its closing period. A verse of several lines is one sentence: copy every line of it. Do not return only the last line of a verse. "The End" is a closing mark, not the explicit. Copy the sentence printed immediately before that mark. null if the explicit is not in this excerpt.
                - "chapter": the chapter number of the explicit, as an integer. null if you are not sure.
                - "explicitLocation": where the explicit was taken from, such as "Chapter 12". null if you are not sure.

                Text:
                %s

                If the sentence is a verse, copy every line of the verse. Do not stop at the last line of a verse. "The End" is a closing mark, not the explicit.""".formatted(start + 1, end, total, excerpt.length(), expectation, excerpt);
    }

    private static String tailCorrection(String excerpt, Integer chapterCount, String previous) {
        String expectation = chapterCount == null
                ? "The number of chapters is not known. Return the chapter number of the explicit when this excerpt shows it."
                : "The opening of the book showed " + chapterCount + " chapters. The explicit is the closing sentence of chapter "
                + chapterCount + ".";
        String before = wordsBefore(excerpt, previous);
        String lead = severalSentences(previous)
                ? "\nYou returned more than one sentence. Copy only the final sentence, the one printed immediately before The End.\n"
                : before.isEmpty()
                ? "\nDo not return only the last line of a verse.\n"
                : "\nThe line you returned is only the last line of a verse. The lines printed immediately before it are:\n"
                + before
                + "\nCopy those lines and the line you returned as one explicit, through the closing quotation mark. Do not return only the last line.\n";
        return """
                The previous JSON gave this explicit:
                %s

                That is not the explicit. Return one JSON object with the same keys as before.
                explicit must be the closing sentence of the last chapter, copied through its closing period. A verse of several lines is one sentence: copy every line of it. Do not return only the last line of a verse. A heading such as "CONCLUSION." is not the explicit. "The End" is a closing mark, not the explicit. Copy the sentence printed immediately before that mark. A quotation mark alone is not the explicit. null if the explicit is not in this excerpt.
                %s

                Text:
                %s
                %s""".formatted(shown(previous), expectation, excerpt, lead);
    }

    /** The repeated last line is asked again from the verse itself, not from the whole window. */
    private static String tailFocus(String excerpt, String previous) {
        return """
                You returned this line twice:
                %s

                That is only the last line of a verse. Copy the whole verse in the passage below, every line, through its closing period and closing quotation mark. Do not return only the last line. "The End" is not the explicit.

                Return JSON with these keys:
                - "explicit"
                - "chapter"
                - "explicitLocation"

                Passage:
                %s""".formatted(shown(previous), localPassage(excerpt, previous));
    }

    /** Several sentences were returned, so the final one is asked for from the closing passage. */
    private static String tailOneSentence(String excerpt, String previous) {
        return """
                You returned more than one sentence:
                %s

                Copy only the final sentence, the one printed immediately before The End. Do not include the sentences before it. "The End" is not the explicit.

                Return JSON with these keys:
                - "explicit"
                - "chapter"
                - "explicitLocation"

                Passage:
                %s""".formatted(shown(previous), localPassage(excerpt, previous));
    }

    private static String shown(String value) {
        return value == null || value.isBlank() ? "null" : value.strip();
    }

    private static final Pattern HEADING_LINE = Pattern.compile(
            "(?im)^[\\s\"'“”‘’]*(preface|introduction|contents|prologue|chapter\\s+[0-9ivxlcdm]{1,8})[\\s.!?\"'“”‘’]*$");
    private static final Pattern CLOSING_MARK = Pattern.compile(
            "(?i)^[\\s\"'“”‘’]*the\\s+end[\\s.!?\"'“”‘’]*$");
    private static final Pattern CLOSING_MARK_LINE = Pattern.compile(
            "(?im)^[\\s\"'“”‘’]*the\\s+end[\\s.!?\"'“”‘’]*$");
    private static final Pattern TRAILING_MARK = Pattern.compile(
            "(?is)^(.*[.!?])\\s+[\"'“”‘’]*the\\s+end[\"'“”‘’]*\\s*[.!?]*\\s*$");

    private static final class Opening {
        private final boolean known;
        private final String incipit;
        private final String location;
        private final Integer chapterCount;
        private final List<EcclesiasticalApproval> approvals;

        private Opening(boolean known, String incipit, String location, Integer chapterCount,
                        List<EcclesiasticalApproval> approvals) {
            this.known = known;
            this.incipit = incipit;
            this.location = location;
            this.chapterCount = chapterCount;
            this.approvals = approvals;
        }

        private static Opening empty() {
            return new Opening(false, null, null, null, null);
        }

        private Opening with(BookLinesJson.HeadRead read, String excerpt) {
            String line = acceptReported(excerpt, read.incipit(), read.location());
            String nextLine = line != null ? line : incipit;
            String nextLocation = line != null ? read.location() : location;
            Integer nextCount = read.chapterCount() != null ? read.chapterCount() : chapterCount;
            List<EcclesiasticalApproval> nextApprovals = read.approvals() != null && !read.approvals().isEmpty()
                    ? read.approvals()
                    : approvals;
            return new Opening(true, nextLine, nextLocation, nextCount, nextApprovals);
        }
    }

    private static final class Ending {
        private final boolean known;
        private final String explicit;
        private final String location;
        private final Integer chapter;

        private Ending(boolean known, String explicit, String location, Integer chapter) {
            this.known = known;
            this.explicit = explicit;
            this.location = location;
            this.chapter = chapter;
        }

        private static Ending blank() {
            return new Ending(true, null, null, null);
        }

        private static Ending unknown() {
            return new Ending(false, null, null, null);
        }
    }
}
