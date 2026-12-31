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
        assertEquals(List.of("15001 through 25000"), spans(tailPrompts(model)));
    }

    @Test
    void triesTwentyThousandCharactersBeforeGivingUpOnTheFirstLine() {
        Scripted model = new Scripted();
        model.answers.add(head(null, "couldn't find", null, ""));
        model.answers.add(head(null, "not sure", null, ""));
        model.answers.add(head(4, LINE, "not sure", ""));
        model.answers.add("{\"explicit\":null,\"chapter\":null,\"location\":null}");
        model.answers.add("{\"explicit\":null,\"chapter\":null,\"location\":null}");
        model.answers.add("{\"explicit\":null,\"chapter\":null,\"location\":null}");

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertEquals(LINE, extracted.incipit());
        assertNull(extracted.firstLineLocation());
        assertNull(extracted.explicit());
        assertTrue(extracted.tailKnown());
        assertEquals(List.of(5_000, 10_000, 20_000), windows(headPrompts(model)));
        assertEquals(List.of("15001 through 25000", "7001 through 17000", "1 through 9000"), spans(tailPrompts(model)));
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
        model.answers.add(tail("Still the wrong chapter.", 11, "Chapter 11"));
        model.answers.add(tail(LAST, null, "Chapter XII"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(25_000), model);

        assertEquals(LAST, extracted.explicit());
        assertEquals(12, extracted.explicitChapter());
        assertEquals(List.of("15001 through 25000", "7001 through 17000"), spans(tailPrompts(model)));
        assertTrue(tailPrompts(model).get(0).contains("closing sentence of chapter 12"));
    }

    @Test
    void leavesTheLastLineBlankWhenNeitherEndingIsTheLastChapter() {
        Scripted model = new Scripted();
        model.answers.add(head(12, LINE, "Chapter 1", ""));
        model.answers.add(tail("Too soon.", 10, "Chapter 10"));
        model.answers.add(tail("Still too soon.", 11, "Chapter 11"));
        model.answers.add(tail("Also too soon.", 9, "Chapter 9"));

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

    @Test
    void asksAgainWhenTheFirstLineStopsAtAComma() {
        Scripted model = new Scripted();
        String sentence = "Towards the close of a certain day in January, the snow lay deep upon the ground.";
        model.answers.add(head(1, "Towards the close of a certain day in January,", "Chapter I", ""));
        model.answers.add(head(1, sentence, "Chapter I", ""));
        model.answers.add(tail(LAST, 1, "Chapter I"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(3_000), model);

        assertEquals(sentence, extracted.incipit());
        assertEquals(1, headPrompts(model).size());
        assertTrue(model.users.get(1).contains("Towards the close of a certain day in January,"));
        assertTrue(model.users.get(1).contains("Do not stop at a comma"));
    }

    @Test
    void asksAgainWhenTheModelReturnsTheEnd() {
        Scripted model = new Scripted();
        model.answers.add(head(3, LINE, "Chapter 1", ""));
        model.answers.add(tail("THE END.", 3, "Chapter 3"));
        model.answers.add(tail("He closed the door.", 3, "Chapter 3"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(3_000), model);

        assertEquals("He closed the door.", extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
        assertTrue(model.users.get(2).contains("THE END."));
        assertTrue(model.users.get(2).contains("not the explicit"));
    }

    @Test
    void asksAgainWhenTheModelReturnsThePreface() {
        Scripted model = new Scripted();
        String preface = "The primitive and singular people who form the subject of this story have long been an object of curiosity to the ethnologist.";
        String chapter = "Reaper, were you ever in Galway, the queer old capital of the Western province?";
        model.answers.add(head(null, preface, "PREFACE", ""));
        model.answers.add(head(20, chapter, "Chapter I", ""));
        model.answers.add(tail(LAST, 20, "Chapter XX"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(3_000), model);

        assertEquals(chapter, extracted.incipit());
        assertEquals("Chapter I", extracted.firstLineLocation());
        assertTrue(model.users.get(1).contains("A preface is not the incipit"));
    }

    @Test
    void asksAgainWhenTheExplicitIsOnlyTheLastLineOfAVerse() {
        Scripted model = new Scripted();
        String verse = """
                “Pm a Claddagh boatman bold,
                And humble is my calling,
                From morn to night, from dark to light,
                In Galway Bay I’m trawling.”""";
        String book = """
                of Fitzstephen.

                “Pm a Claddagh boatman bold,
                And humble is my calling,
                From morn to night, from dark to light,
                In Galway Bay I’m trawling.”

                THE END.
                """;
        model.answers.add(head(null, LINE, "Chapter 1", ""));
        model.answers.add(tail("In Galway Bay I'm trawling.", null, null));
        model.answers.add(tail(verse, null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(verse, extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
        assertTrue(model.users.get(2).contains("Do not return only the last line of a verse"));
        assertTrue(model.users.get(2).contains("Claddagh boatman"));
        assertTrue(model.users.get(2).contains("lines printed immediately before"));
        assertTrue(model.users.get(2).contains("light,\n"));
        int textAt = model.users.get(2).indexOf("Text:");
        int linesAt = model.users.get(2).indexOf("lines printed immediately before");
        assertTrue(textAt >= 0 && linesAt > textAt);
    }

    @Test
    void storesTheSentenceTheModelReturnsAndRefusesAMark() {
        String sentence = """
                “Pm a Claddagh boatman bold,
                In Galway Bay I’m trawling.”""";

        assertNull(BookLinesExtractor.acceptSentence("THE END."));
        assertNull(BookLinesExtractor.acceptSentence("”"));
        assertNull(BookLinesExtractor.acceptSentence("He closed the door. THE END."));
        assertNull(BookLinesExtractor.acceptSentence("Towards the close of a certain day in January,"));
        assertEquals(sentence, BookLinesExtractor.acceptSentence(sentence));
        assertEquals(LINE, BookLinesExtractor.acceptSentence(LINE));
    }

    @Test
    void asksAgainWhenTheModelLeavesTheEndOnTheSentence() {
        Scripted model = new Scripted();
        model.answers.add(head(null, LINE, "Chapter 1", ""));
        model.answers.add(tail("He closed the door. THE END.", null, null));
        model.answers.add(tail("He closed the door.", null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(3_000), model);

        assertEquals("He closed the door.", extracted.explicit());
    }

    @Test
    void keepsWalkingBackwardWhenTheRetryIsStillTheEnd() {
        Scripted model = new Scripted();
        model.answers.add(head(3, LINE, "Chapter 1", ""));
        model.answers.add(tail("THE END.", 3, "Chapter 3"));
        model.answers.add(tail("THE END.", 3, "Chapter 3"));
        model.answers.add(tail("He closed the door.", 3, "Chapter 3"));

        String book = "He closed the door.\n\n" + "THE END\n" + "B".repeat(9_992);
        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals("He closed the door.", extracted.explicit());
        assertEquals(2, tailPrompts(model).size());
        assertTrue(tailPrompts(model).get(0).contains("THE END"));
        assertTrue(!tailPrompts(model).get(0).contains("He closed the door."));
        assertTrue(tailPrompts(model).get(1).contains("He closed the door."));
    }

    @Test
    void skipsAPrefaceOnlyWindowAndReadsTheFirstChapter() {
        String chapter = "Reaper, were you ever in Galway, the queer, quaint, foreign-looking old capital of the Western province?";
        String front = """
                PREFACE.

                Tue primitive and singular people who form the subject of this story have long been an object of curiosity to the eth-
                nologist.
                """;
        assertTrue(front.length() < 5_000);
        String book = front + "x".repeat(5_000 - front.length()) + "\nCHAPTER I.\n\n" + chapter + "\n" + "y".repeat(8_000);
        Scripted model = new Scripted();
        model.answers.add(head(18, chapter, "Chapter I", ""));
        model.answers.add(tail(LAST, 18, "Chapter XVIII"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(chapter, extracted.incipit());
        assertEquals("Chapter I", extracted.firstLineLocation());
        assertEquals(List.of(10_000), windows(headPrompts(model)));
    }

    @Test
    void doesNotKeepAPrefaceTheModelRepeatsAndThenReadsTheChapter() {
        String preface = "The primitive and singular people who form the subject of this story have long been an object of curiosity to the ethnologist.";
        String chapter = "Reaper, were you ever in Galway, the queer, quaint, foreign-looking old capital of the Western province?";
        String book = """
                PREFACE.

                Tue primitive and singular people who form the subject of this story have long been an object of curiosity to the eth-
                nologist.

                CHAPTER I.

                Reaper, were you ever in Galway, the queer, quaint, foreign-looking old capital of the Western province?
                """ + "y".repeat(12_000);
        Scripted model = new Scripted();
        model.answers.add(head(null, preface, null, ""));
        model.answers.add(head(null, preface, null, ""));
        model.answers.add(head(18, chapter, "Chapter I", ""));
        model.answers.add(tail(LAST, 18, "Chapter XVIII"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(chapter, extracted.incipit());
        assertEquals("Chapter I", extracted.firstLineLocation());
        assertEquals(List.of(5_000, 10_000), windows(headPrompts(model)));
        assertTrue(model.users.get(1).contains(preface));
        assertTrue(model.users.get(1).contains("A preface is not the incipit"));
        assertNull(BookLinesExtractor.acceptReported(book, preface, null));
        assertEquals(chapter, BookLinesExtractor.acceptReported(book, chapter, "Chapter I"));
    }

    @Test
    void keepsAPrologueAndRefusesThePrefaceAheadOfIt() {
        String preface = "A note from the editor of this edition follows here in full.";
        String prologue = "It was night in the valley when the bells began to ring.";
        String book = """
                PREFACE.

                A note from the editor of this edition follows here in full.

                PROLOGUE.

                It was night in the valley when the bells began to ring.

                CHAPTER I.

                The morning came late over the hills.
                """;
        Scripted model = new Scripted();
        model.answers.add(head(2, preface, null, ""));
        model.answers.add(head(2, prologue, "Prologue", ""));
        model.answers.add(tail(LAST, 2, "Chapter 2"));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(prologue, extracted.incipit());
        assertEquals("Prologue", extracted.firstLineLocation());
        assertEquals(1, headPrompts(model).size());
    }

    @Test
    void asksAgainWhenTheExplicitIsAHeading() {
        Scripted model = new Scripted();
        model.answers.add(head(null, LINE, "Chapter 1", ""));
        model.answers.add(tail("CONCLUSION.", null, null));
        model.answers.add(tail("He closed the door.", null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(text(3_000), model);

        assertEquals("He closed the door.", extracted.explicit());
        assertTrue(model.users.get(2).contains("CONCLUSION."));
        assertTrue(model.users.get(2).contains("not the explicit"));
        assertNull(BookLinesExtractor.acceptReported("A", "CONCLUSION.", null));
        assertNull(BookLinesExtractor.acceptReported("A", "Chapter I.", null));
        assertNull(BookLinesExtractor.acceptReported("A", "FINIS.", null));
        assertEquals(LAST, BookLinesExtractor.acceptReported("A", LAST, null));
    }

    @Test
    void asksAThirdTimeWhenTheVerseLineIsRepeated() {
        Scripted model = new Scripted();
        String verse = """
                “Pm a Claddagh boatman bold,
                And humble is my calling,
                From morn to night, from dark to light,
                In Galway Bay I’m trawling.”""";
        String book = """
                of Fitzstephen.

                “Pm a Claddagh boatman bold,
                And humble is my calling,
                From morn to night, from dark to light,
                In Galway Bay I’m trawling.”

                THE END.
                """;
        model.answers.add(head(null, LINE, "Chapter 1", ""));
        model.answers.add(tail("In Galway Bay I'm trawling.", null, null));
        model.answers.add(tail("In Galway Bay I'm trawling.", null, null));
        model.answers.add(tail(verse, null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(verse, extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
        assertTrue(model.users.get(3).contains("You returned this line twice"));
        assertTrue(model.users.get(3).contains("boatman bold"));
        assertTrue(model.users.get(3).startsWith("You returned this line twice"));
    }

    @Test
    void doesNotWalkPastTheEndWhenTheSentenceBeforeItIsInTheWindow() {
        Scripted model = new Scripted();
        String verse = """
                “Pm a Claddagh boatman bold,
                And humble is my calling,
                From morn to night, from dark to light,
                In Galway Bay I’m trawling.”""";
        String book = "She disappeared soon after we left the churchyard ?\n"
                + "y".repeat(12_000)
                + verse
                + "\nTHE END.\n";
        model.answers.add(head(null, LINE, "Chapter 1", ""));
        model.answers.add(tail("In Galway Bay I'm trawling.", null, null));
        model.answers.add(tail("In Galway Bay I'm trawling.", null, null));
        model.answers.add(tail("In Galway Bay I'm trawling.", null, null));
        model.answers.add(tail("She disappeared soon after we left the churchyard ?", null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertTrue(extracted.tailKnown());
        assertNull(extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
    }

    @Test
    void acceptsAnExplicitWhenTheModelIsUnsureOfTheChapter() {
        Scripted model = new Scripted();
        String book = "y".repeat(3_000) + "\n" + LAST + "\n\nTHE END.\n";
        model.answers.add(head(1, LINE, "Chapter I", ""));
        model.answers.add(tail(LAST, null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(LAST, extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
    }

    @Test
    void asksAgainWhenTheExplicitIsSeveralSentences() {
        Scripted model = new Scripted();
        String many = "She was beautiful and unfortunate, and our pity will forget everything else in her life. We know that the mercy of God reaches far out towards the suffering.";
        String one = "We know that the mercy of God reaches far out towards the suffering.";
        String book = "y".repeat(3_000) + "\n" + one + "\n\nTHE END.\n";
        model.answers.add(head(1, LINE, "Chapter I", ""));
        model.answers.add(tail(many, null, null));
        model.answers.add(tail(one, null, null));

        BookLinesExtractor.ExtractedBookLines extracted = BookLinesExtractor.extract(book, model);

        assertEquals(one, extracted.explicit());
        assertEquals(1, tailPrompts(model).size());
        assertTrue(model.users.get(2).contains("only the final sentence"));
    }

    private static String text(int length) {
        return "A".repeat(length);
    }

    private static String head(Integer chapters, String line, String location, String approvals) {
        return """
                {"chapterCount":%s,"incipit":%s,"incipitLocation":%s,"ecclesiasticalApprovals":[%s]}"""
                .formatted(json(chapters), json(line), json(location), approvals);
    }

    private static String approval(String type, String name, String date) {
        return """
                {"type":"%s","authorityName":"%s","authorityTitle":null,"jurisdiction":"New York","date":"%s","editionNote":null}"""
                .formatted(type, name, date);
    }

    private static String tail(String explicit, Integer chapter, String location) {
        return """
                {"explicit":%s,"chapter":%s,"explicitLocation":%s}"""
                .formatted(json(explicit), json(chapter), json(location));
    }

    private static String json(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Integer) {
            return value.toString();
        }
        return "\"" + value.toString()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n") + "\"";
    }

    private static List<String> headPrompts(Scripted model) {
        return model.users.stream().filter(prompt -> prompt.startsWith("This is the opening of the book")).toList();
    }

    private static List<String> tailPrompts(Scripted model) {
        return model.users.stream().filter(prompt -> prompt.startsWith("This is the ending of the book")).toList();
    }

    private static List<String> spans(List<String> prompts) {
        List<String> found = new ArrayList<>();
        for (String prompt : prompts) {
            int marker = prompt.indexOf("characters ");
            int of = prompt.indexOf(" of ", marker);
            found.add(prompt.substring(marker + "characters ".length(), of));
        }
        return found;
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
