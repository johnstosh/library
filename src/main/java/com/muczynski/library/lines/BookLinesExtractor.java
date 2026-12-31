/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import com.muczynski.library.domain.EcclesiasticalApproval;

import java.util.List;

/**
 * Asks the model for the opening of a book, then for the ending.
 *
 * <p>The opening is the first 5,000 characters. When the first line is missing,
 * the same question is asked of the first 10,000 and then the first 20,000.
 * The ending is the last 10,000 characters, then the last 20,000 when the
 * last line is missing or its chapter is not the last chapter named in the opening.
 * A value the model cannot find stays null.
 */
public final class BookLinesExtractor {

    static final int[] HEAD_WINDOWS = {5_000, 10_000, 20_000};
    static final int[] TAIL_WINDOWS = {10_000, 20_000};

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
            BookLinesJson.HeadRead read = BookLinesJson.head(model.complete(SYSTEM, headPrompt(excerpt)));
            if (read != null) {
                best = best.with(read);
            }
            if (best.incipit != null || excerpt.length() == text.length()) {
                break;
            }
        }
        return best;
    }

    private static Ending ending(String text, Integer chapterCount, LinesModel model) {
        boolean parsed = false;
        for (int window : TAIL_WINDOWS) {
            String excerpt = CatalogBookText.tail(text, window);
            BookLinesJson.TailRead read = BookLinesJson.tail(model.complete(SYSTEM, tailPrompt(excerpt, chapterCount)));
            if (read != null) {
                parsed = true;
                if (read.explicit() != null && chapterMatches(chapterCount, read.chapter())) {
                    return new Ending(true, read.explicit(), read.location(), read.chapter());
                }
            }
            if (excerpt.length() == text.length()) {
                break;
            }
        }
        return parsed ? Ending.blank() : Ending.unknown();
    }

    /** When the opening named a chapter count, the last line has to come from that chapter. */
    private static boolean chapterMatches(Integer expected, Integer actual) {
        return expected == null || (actual != null && expected.equals(actual));
    }

    private static String headPrompt(String excerpt) {
        return """
                This is the opening of the book, the first %d characters of the text.

                Return JSON with these keys:
                - "chapterCount": how many chapters the book has, when a table of contents or the chapter headings in this excerpt make the count clear, otherwise null.
                - "firstLine": the first sentence of the book from the first chapter. Skip an editor's preface, a table of contents, epigraphs, and an introduction. Do not skip a prologue. null if that sentence is not in this excerpt.
                - "firstLineLocation": where that sentence was taken from, such as "Chapter 1" or "Prologue". null if you are not sure.
                - "ecclesiasticalApprovals": an array of imprimi potest, nihil obstat, imprimatur, concordat, and permissu superiorum printed in this excerpt. Each item has "type" (one of imprimi_potest, nihil_obstat, imprimatur, concordat, permissu_superiorum), "authorityName", "authorityTitle", "jurisdiction", "date" ("YYYY" or "YYYY-MM-DD"), and "editionNote". Use null for an unknown part. An empty array when none are printed.

                Text:
                %s""".formatted(excerpt.length(), excerpt);
    }

    private static String tailPrompt(String excerpt, Integer chapterCount) {
        String expectation = chapterCount == null
                ? "The number of chapters is not known. Return the chapter number of the last line when this excerpt shows it."
                : "The opening of the book showed " + chapterCount + " chapters. The last line is the end of chapter "
                + chapterCount + ".";
        return """
                This is the ending of the book, the last %d characters of the text.
                %s

                Return JSON with these keys:
                - "explicit": the last line of the last chapter, copied exactly. null if it is not in this excerpt.
                - "chapter": the chapter number of that line, as an integer. null if you are not sure.
                - "location": where that line was taken from, such as "Chapter 12". null if you are not sure.

                Text:
                %s""".formatted(excerpt.length(), expectation, excerpt);
    }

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

        private Opening with(BookLinesJson.HeadRead read) {
            String nextLine = read.incipit() != null ? read.incipit() : incipit;
            String nextLocation = read.incipit() != null ? read.location() : location;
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
