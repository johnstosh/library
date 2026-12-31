/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import com.muczynski.library.domain.EcclesiasticalApprovalType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookLinesExtractorTest {

    private static final String LINE = "“Shew me thy ways, O Lord.”  It  was  Night.";
    private static final String LAST = "So  it  goes — finis.";

    @Test
    void keepsThePrintedSpellingAndStopsOnceTheFirstLineIsFound() {
        Scripted model = new Scripted();
        model.answers.add(head(12, LINE, "Prologue", approval("imprimatur", "Francis Cardinal Spellman", "1950")));
        model.answers.add(tail(LAST, 12, "Chapter 12"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertEquals(LINE, extracted.incipit());
        assertEquals("Prologue", extracted.firstLineLocation());
        assertEquals(12, extracted.chapterCount());
        assertEquals(1, extracted.ecclesiasticalApprovals().size());
        assertEquals(EcclesiasticalApprovalType.IMPRIMATUR, extracted.ecclesiasticalApprovals().get(0).getType());
        assertEquals("Francis Cardinal Spellman", extracted.ecclesiasticalApprovals().get(0).getAuthorityName());
        assertEquals("1950", extracted.ecclesiasticalApprovals().get(0).getDate());
        assertEquals(LAST, extracted.explicit());
        assertEquals("Chapter 12", extracted.explicitLocation());
        assertEquals(1, headPrompts(model).size());
        assertTrue(headPrompts(model).get(0).contains("first 5000 characters"));
        assertTrue(headPrompts(model).get(0).contains("Do not skip a prologue"));
    }

    @Test
    void widensTheOpeningUntilTheFirstLineAppearsAndKeepsApprovalsAlreadyFound() {
        Scripted model = new Scripted();
        model.answers.add(head(null, null, null, approval("Nihil obstat", "Arthur J. Scanlan", "March 1, 1950")));
        model.answers.add(head(20, LINE, "Chapter 1", ""));
        model.answers.add(tail(LAST, 20, "Chapter XX"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertEquals(LINE, extracted.incipit());
        assertEquals("Chapter 1", extracted.firstLineLocation());
        assertEquals(EcclesiasticalApprovalType.NIHIL_OBSTAT, extracted.ecclesiasticalApprovals().get(0).getType());
        assertEquals("1950-03-01", extracted.ecclesiasticalApprovals().get(0).getDate());
        assertEquals(LAST, extracted.explicit());
        assertEquals(20, extracted.explicitChapter());
        assertEquals(List.of(5_000, 10_000), windows(headPrompts(model)));
        assertEquals(List.of(10_000), windows(tailPrompts(model)));
    }

    @Test
    void triesTwentyThousandCharactersBeforeGivingUpOnTheFirstLine() {
        Scripted model = new Scripted();
        model.answers.add(head(null, "couldn't find", null, ""));
        model.answers.add(head(null, "not sure", null, ""));
        model.answers.add(head(4, LINE, "not sure", ""));
        model.answers.add("{\"explicit\":null,\"chapter\":null,\"location\":null}");
        model.answers.add("{\"explicit\":null,\"chapter\":null,\"location\":null}");

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertEquals(LINE, extracted.incipit());
        assertNull(extracted.firstLineLocation());
        assertNull(extracted.explicit());
        assertTrue(extracted.tailKnown());
        assertEquals(List.of(5_000, 10_000, 20_000), windows(headPrompts(model)));
        assertEquals(List.of(10_000, 20_000), windows(tailPrompts(model)));
    }

    @Test
    void doesNotAskForALargerOpeningThanTheBook() {
        Scripted model = new Scripted();
        model.answers.add(head(null, null, null, ""));
        model.answers.add(tail(LAST, null, null));

        BookLinesExtractor.extract(text(3_000), model);

        assertEquals(1, headPrompts(model).size());
        assertTrue(headPrompts(model).get(0).contains("first 3000 characters"));
        assertEquals(1, tailPrompts(model).size());
    }

    @Test
    void rejectsALastLineFromAnEarlierChapterAndThenAcceptsTheLastChapter() {
        Scripted model = new Scripted();
        model.answers.add(head(12, LINE, "Chapter 1", ""));
        model.answers.add(tail("not the end", 11, "Chapter 11"));
        model.answers.add(tail(LAST, null, "Chapter XII"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertEquals(LAST, extracted.explicit());
        assertEquals(12, extracted.explicitChapter());
        assertEquals(List.of(10_000, 20_000), windows(tailPrompts(model)));
        assertTrue(tailPrompts(model).get(0).contains("end of chapter 12"));
    }

    @Test
    void leavesTheLastLineBlankWhenNeitherEndingIsTheLastChapter() {
        Scripted model = new Scripted();
        model.answers.add(head(12, LINE, "Chapter 1", ""));
        model.answers.add(tail("too soon", 10, "Chapter 10"));
        model.answers.add(tail("still too soon", 11, "Chapter 11"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertTrue(extracted.tailKnown());
        assertNull(extracted.explicit());
    }

    @Test
    void acceptsTheLastLineWhenTheChapterCountIsUnknown() {
        Scripted model = new Scripted();
        model.answers.add(head(null, LINE, "Chapter 1", ""));
        model.answers.add(tail(LAST, 3, "Chapter 3"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertNull(extracted.chapterCount());
        assertEquals(LAST, extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
        assertTrue(tailPrompts(model).get(0).contains("number of chapters is not known"));
    }

    private static String text(int length) {
        return "A".repeat(length);
    }

    private static String head(Integer chapters, String line, String location, String approvals) {
        return """
                {"chapterCount":%s,"firstLine":%s,"firstLineLocation":%s,"ecclesiasticalApprovals":[%s]}"""
                .formatted(json(chapters), json(line), json(location), approvals);
    }

    private static String approval(String type, String name, String date) {
        return """
                {"type":"%s","authorityName":"%s","authorityTitle":null,"jurisdiction":"New York","date":"%s","editionNote":null}"""
                .formatted(type, name, date);
    }

    private static String tail(String explicit, Integer chapter, String location) {
        return """
                {"explicit":%s,"chapter":%s,"location":%s}"""
                .formatted(json(explicit), json(chapter), json(location));
    }

    private static String json(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Integer) {
            return value.toString();
        }
        return "\"" + value.toString().replace("\"", "\\\"") + "\"";
    }

    private static List<String> headPrompts(Scripted model) {
        return model.users.stream().filter(prompt -> prompt.startsWith("This is the opening of the book")).toList();
    }

    private static List<String> tailPrompts(Scripted model) {
        return model.users.stream().filter(prompt -> prompt.startsWith("This is the ending of the book")).toList();
    }

    private static List<Integer> windows(List<String> prompts) {
        List<Integer> sizes = new ArrayList<>();
        for (String prompt : prompts) {
            int marker = prompt.indexOf("first ");
            if (marker < 0) {
                marker = prompt.indexOf("last ");
            }
            int digits = prompt.indexOf(" characters", marker);
            sizes.add(Integer.valueOf(prompt.substring(marker, digits).replaceAll("\\D", "")));
        }
        return sizes;
    }

    private static final class Scripted implements BookLinesExtractor.LinesModel {
        private final List<String> answers = new ArrayList<>();
        private final List<String> users = new ArrayList<>();
        private int cursor;

        @Override
        public String complete(String system, String user) {
            users.add(user);
            return answers.get(cursor++);
        }
    }
}
