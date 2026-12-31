/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.domain;

/**
 * The incipit and explicit of a title.
 *
 * <p>The incipit is the first sentence of the work, taken from the first chapter
 * and copied through its closing period. A clause that stops at a comma is not
 * the first line. Skip an editor's preface, a table of contents, epigraphs, and an introduction.
 * Do not skip a prologue. The explicit is the last line of the last chapter.
 * "The End" is a closing mark, so the explicit is the sentence before it.
 * When the incipit is not the opening of Chapter 1, the first-line location
 * names the place it was taken from.
 *
 * <p>Stored text keeps the source spelling, capitalization, and punctuation.
 */
public final class BookLines {

    private BookLines() {
    }

    /**
     * Drops only leading and trailing whitespace. A blank value becomes null.
     * Letters, internal spaces, and punctuation stay as they were typed.
     */
    public static String verbatim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
