/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import org.jsoup.Jsoup;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the free-text links stored on a catalog entry into the book text
 * those links point at. Gutenberg and Internet Archive links are rewritten
 * to the plain-text file. Other links are fetched as they are stored.
 */
public final class CatalogBookText {

    static final int MIN_CHARS = 200;

    private static final Pattern GUTENBERG_ID = Pattern.compile(
            "gutenberg\\.org/(?:ebooks|files|cache/epub)/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARCHIVE_ID = Pattern.compile(
            "archive\\.org/(?:details|download|stream)/([^\\s/?#]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern GUTENBERG_START = Pattern.compile(
            "\\*\\*\\* ?START OF (THE|THIS) PROJECT GUTENBERG[^\\n]*\\n");
    private static final Pattern GUTENBERG_END = Pattern.compile(
            "\\*\\*\\* ?END OF (THE|THIS) PROJECT GUTENBERG");
    private static final Pattern DIGITIZED_LINE = Pattern.compile(
            "(?im)^.*digitized by (google|the internet archive|microsoft).*$\\n?");

    private CatalogBookText() {
    }

    /**
     * Plain-text URLs to try, full text first, then the stored links.
     * LibriVox links are audio and are skipped.
     */
    public static List<String> candidateUrls(String freeTextField) {
        List<String> stored = storedUrls(freeTextField);
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        for (String url : stored) {
            Matcher gutenberg = GUTENBERG_ID.matcher(url);
            if (gutenberg.find()) {
                String id = gutenberg.group(1);
                ordered.add("https://www.gutenberg.org/cache/epub/" + id + "/pg" + id + ".txt");
                ordered.add("https://www.gutenberg.org/files/" + id + "/" + id + "-0.txt");
                ordered.add("https://www.gutenberg.org/ebooks/" + id + ".txt.utf-8");
            }
        }
        for (String url : stored) {
            Matcher archive = ARCHIVE_ID.matcher(url);
            if (archive.find()) {
                String id = archive.group(1);
                ordered.add("https://archive.org/download/" + id + "/" + id + "_djvu.txt");
            }
        }
        ordered.addAll(stored);
        return List.copyOf(ordered);
    }

    /**
     * Drops the Project Gutenberg license wrapper and the Internet Archive
     * scan banner. Spelling, capitalization, and internal spaces stay.
     */
    public static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.replace("\r\n", "\n").replace('\r', '\n');
        if (looksLikeHtml(text)) {
            text = Jsoup.parse(text).body().wholeText();
        }
        Matcher start = GUTENBERG_START.matcher(text);
        if (start.find()) {
            text = text.substring(start.end());
        }
        Matcher end = GUTENBERG_END.matcher(text);
        if (end.find()) {
            text = text.substring(0, end.start());
        }
        text = stripArchiveBanner(text);
        text = DIGITIZED_LINE.matcher(text).replaceAll("");
        return text.strip();
    }

    public static String head(String text, int chars) {
        if (text == null || text.isEmpty() || chars <= 0) {
            return "";
        }
        return text.substring(0, Math.min(chars, text.length()));
    }

    public static String tail(String text, int chars) {
        if (text == null || text.isEmpty() || chars <= 0) {
            return "";
        }
        return text.substring(Math.max(0, text.length() - chars));
    }

    private static List<String> storedUrls(String freeTextField) {
        List<String> urls = new ArrayList<>();
        if (freeTextField == null || freeTextField.isBlank()) {
            return urls;
        }
        for (String token : freeTextField.split("\\s+")) {
            String url = token.replaceAll("^[<(]+", "").replaceAll("[>)\\],.;]+$", "");
            if (!url.regionMatches(true, 0, "http://", 0, 7)
                    && !url.regionMatches(true, 0, "https://", 0, 8)) {
                continue;
            }
            if (url.toLowerCase(Locale.ROOT).contains("librivox")) {
                continue;
            }
            urls.add(url);
        }
        return urls;
    }

    private static boolean looksLikeHtml(String text) {
        String start = text.stripLeading().toLowerCase(Locale.ROOT);
        return start.startsWith("<!doctype")
                || start.startsWith("<html")
                || start.startsWith("<head")
                || start.startsWith("<body");
    }

    private static String stripArchiveBanner(String text) {
        int window = Math.min(text.length(), 20_000);
        String opening = text.substring(0, window);
        int banner = opening.indexOf("This is a digital copy of a book");
        if (banner < 0) {
            return text;
        }
        int close = indexOfIgnoreCase(opening, "books.google.com", banner);
        if (close < 0) {
            return text;
        }
        int lineEnd = opening.indexOf('\n', close);
        int cut = lineEnd < 0 ? close : lineEnd + 1;
        return text.substring(0, banner) + text.substring(cut);
    }

    private static int indexOfIgnoreCase(String text, String needle, int from) {
        return text.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT), from);
    }
}
