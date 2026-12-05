/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnsubscribePageTest {

    @Test
    void pageUsesThePhoneWidthAndAReadableSize() {
        String html = UnsubscribePage.html(
                "Unsubscribed", "You have been unsubscribed from Lives of Saints.");

        assertTrue(html.contains("name=\"viewport\" content=\"width=device-width, initial-scale=1\""));
        assertTrue(html.contains("font-size:18px"));
        assertTrue(html.contains("font-size:26px"));
        assertTrue(html.contains("padding:24px 20px"));
        assertTrue(html.contains(">Unsubscribed</h1>"));
        assertTrue(html.contains("You have been unsubscribed from Lives of Saints."));
        assertFalse(html.contains("width=980"));
    }

    @Test
    void pageEscapesTheTitleAndMessage() {
        String html = UnsubscribePage.html("A & B", "Tom & <Jerry>");

        assertTrue(html.contains("A &amp; B"));
        assertTrue(html.contains("Tom &amp; &lt;Jerry&gt;"));
        assertFalse(html.contains("Tom & <Jerry>"));
    }
}
