/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.controller;

import com.muczynski.library.email.HtmlText;

/**
 * The public page a patron sees after tapping an unsubscribe link.
 * The viewport is the phone width so the sentence is not scaled down.
 */
public final class UnsubscribePage {

    private UnsubscribePage() {
    }

    public static String html(String title, String message) {
        String safeTitle = HtmlText.escape(title == null ? "" : title);
        String safeMessage = HtmlText.escape(message == null ? "" : message);
        return """
                <!DOCTYPE html><html lang="en"><head><meta charset="utf-8">\
                <meta name="viewport" content="width=device-width, initial-scale=1">\
                <title>%s</title></head>\
                <body style="margin:0;background-color:#F4EBDA;color:#3E3B36;-webkit-text-size-adjust:100%%;\
                font-family:Century Schoolbook L, Century Schoolbook, Times New Roman, Times, serif;">\
                <main style="box-sizing:border-box;max-width:40rem;margin:0 auto;\
                padding:24px 20px;padding-top:max(24px, env(safe-area-inset-top));">\
                <h1 style="margin:0 0 12px;font-size:26px;line-height:1.3;color:#6B2D3C;">%s</h1>\
                <p style="margin:0;font-size:18px;line-height:1.5;">%s</p>\
                </main></body></html>""".formatted(safeTitle, safeTitle, safeMessage);
    }
}
