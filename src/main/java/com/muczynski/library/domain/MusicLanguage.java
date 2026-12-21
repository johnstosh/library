/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a music description into one free-form language string.
 * The same rules are in {@code scripts/music-languages.py}.
 *
 * <p>An explicit {@code Language:} line wins. Otherwise a GregoBase prefix
 * or the language at the end of a Choral Public Domain Library genre line
 * is used. Text that does not say is left unset. "Gregorian" alone is not Latin.
 */
public final class MusicLanguage {

    public static final String UNSET_TOKEN = "unset";
    public static final String LITERATURE_DEFAULT = "English";
    public static final int MAX_LENGTH = 255;

    private static final Pattern MARKER = Pattern.compile("(?i)languages?\\s*:");
    private static final Pattern GREGOBASE = Pattern.compile("GregoBase", Pattern.CASE_INSENSITIVE);
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern BRACKETS = Pattern.compile("\\[[^\\]]*]");
    private static final int GREGOBASE_WINDOW = 240;

    private static final List<Phrase> PHRASES;
    private static final Map<String, String> NAMES;
    private static final Map<String, String> CODES;

    static {
        List<Phrase> phrases = new ArrayList<>();
        add(phrases, "galician-portuguese", "Galician-Portuguese");
        add(phrases, "ancient greek", "Ancient Greek");
        add(phrases, "old english", "Old English");
        add(phrases, "middle english", "Middle English");
        add(phrases, "church slavonic", "Church Slavonic");
        add(phrases, "mexican creole", "Creole");
        add(phrases, "latino", "Latin");
        add(phrases, "lating", "Latin");
        add(phrases, "latin", "Latin");
        add(phrases, "english", "English");
        add(phrases, "italian", "Italian");
        add(phrases, "french", "French");
        add(phrases, "spanish", "Spanish");
        add(phrases, "german", "German");
        add(phrases, "polish", "Polish");
        add(phrases, "portuguese", "Portuguese");
        add(phrases, "greek", "Greek");
        add(phrases, "dutch", "Dutch");
        add(phrases, "russian", "Russian");
        add(phrases, "czech", "Czech");
        add(phrases, "hungarian", "Hungarian");
        add(phrases, "catalan", "Catalan");
        add(phrases, "swedish", "Swedish");
        add(phrases, "hebrew", "Hebrew");
        add(phrases, "arabic", "Arabic");
        add(phrases, "welsh", "Welsh");
        add(phrases, "irish", "Irish");
        add(phrases, "romanian", "Romanian");
        add(phrases, "croatian", "Croatian");
        add(phrases, "finnish", "Finnish");
        add(phrases, "danish", "Danish");
        add(phrases, "norwegian", "Norwegian");
        add(phrases, "ukrainian", "Ukrainian");
        add(phrases, "korean", "Korean");
        add(phrases, "japanese", "Japanese");
        add(phrases, "esperanto", "Esperanto");
        add(phrases, "basque", "Basque");
        add(phrases, "occitan", "Occitan");
        add(phrases, "slavonic", "Slavonic");
        add(phrases, "nahuatl", "Nahuatl");
        add(phrases, "latvian", "Latvian");
        add(phrases, "galician", "Galician");
        add(phrases, "flemish", "Flemish");
        add(phrases, "vietnamese", "Vietnamese");
        add(phrases, "chinese", "Chinese");
        add(phrases, "bahnar", "Bahnar");
        add(phrases, "creole", "Creole");
        add(phrases, "sardinian", "Sardinian");
        add(phrases, "quechua", "Quechua");
        add(phrases, "friulian", "Friulian");
        add(phrases, "georgian", "Georgian");
        phrases.sort(Comparator.comparingInt((Phrase phrase) -> phrase.lower.length()).reversed());
        PHRASES = List.copyOf(phrases);
        Map<String, String> names = new HashMap<>();
        for (Phrase phrase : phrases) {
            names.put(phrase.lower, phrase.canonical);
        }
        NAMES = Map.copyOf(names);
        Map<String, String> codes = new HashMap<>();
        codes.put("la", "Latin");
        codes.put("en", "English");
        codes.put("vi", "Vietnamese");
        codes.put("el", "Greek");
        codes.put("pl", "Polish");
        codes.put("es", "Spanish");
        codes.put("pt", "Portuguese");
        codes.put("fr", "French");
        codes.put("it", "Italian");
        codes.put("zh", "Chinese");
        codes.put("ang", "Old English");
        codes.put("bdq", "Bahnar");
        codes.put("de", "German");
        codes.put("grc", "Ancient Greek");
        codes.put("nl", "Dutch");
        codes.put("ru", "Russian");
        codes.put("cs", "Czech");
        codes.put("hu", "Hungarian");
        codes.put("ca", "Catalan");
        codes.put("sv", "Swedish");
        codes.put("he", "Hebrew");
        codes.put("ar", "Arabic");
        codes.put("cy", "Welsh");
        codes.put("ga", "Irish");
        codes.put("ro", "Romanian");
        codes.put("hr", "Croatian");
        codes.put("fi", "Finnish");
        codes.put("da", "Danish");
        codes.put("no", "Norwegian");
        codes.put("uk", "Ukrainian");
        codes.put("ko", "Korean");
        codes.put("ja", "Japanese");
        codes.put("eo", "Esperanto");
        codes.put("eu", "Basque");
        codes.put("oc", "Occitan");
        codes.put("cu", "Church Slavonic");
        codes.put("sla", "Slavonic");
        codes.put("nah", "Nahuatl");
        codes.put("lv", "Latvian");
        codes.put("gl", "Galician");
        codes.put("enm", "Middle English");
        CODES = Map.copyOf(codes);
    }

    private MusicLanguage() {
    }

    /**
     * Languages named by the description, joined with {@code ", "}.
     * Null when the description does not name one.
     */
    public static String fromDescription(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String marked = languageLine(text);
        if (marked != null) {
            return join(scan(marked));
        }
        String gregobase = gregobaseLanguage(text);
        if (gregobase != null) {
            return gregobase;
        }
        return cpdlLanguage(text);
    }

    /**
     * Free-form value stored on a title. Null stays null. Blank becomes
     * {@code ""}. Longer than {@link #MAX_LENGTH} is cut.
     */
    public static String normalizeStored(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_LENGTH) {
            trimmed = trimmed.substring(0, MAX_LENGTH).trim();
        }
        return trimmed;
    }

    /** Comma-separated parts of a stored language, in order, without blanks. */
    public static List<String> tokens(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String part : stored.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) {
                continue;
            }
            if (seen.add(token.toLowerCase(Locale.ROOT))) {
                out.add(token);
            }
        }
        return List.copyOf(out);
    }

    /**
     * True when {@code token} is one comma-separated part of {@code stored}.
     * Spaces are ignored, so {@code Old English} does not match {@code English}.
     */
    public static boolean matchesToken(String stored, String token) {
        if (stored == null || token == null || token.isBlank()) {
            return false;
        }
        String packed = "," + pack(stored) + ",";
        String needle = "," + pack(token) + ",";
        return packed.contains(needle);
    }

    /** Chip query {@code language=Latin,unset}. {@code unset} matches a blank value. */
    public static Filter parseFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Filter(List.of(), false);
        }
        List<String> languages = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean unset = false;
        for (String part : raw.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) {
                continue;
            }
            if (UNSET_TOKEN.equalsIgnoreCase(token)) {
                unset = true;
                continue;
            }
            if (seen.add(token.toLowerCase(Locale.ROOT))) {
                languages.add(token);
            }
        }
        return new Filter(List.copyOf(languages), unset);
    }

    public static String pack(String value) {
        return value.toLowerCase(Locale.ROOT).trim().replace(" ", "");
    }

    private static String languageLine(String text) {
        Matcher matcher = MARKER.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String rest = text.substring(matcher.end());
        int newline = indexOfNewline(rest);
        String line = newline < 0 ? rest : rest.substring(0, newline);
        line = COMMENT.matcher(line).replaceAll(" ");
        line = BRACKETS.matcher(line).replaceAll(" ");
        return line.trim();
    }

    private static List<String> scan(String text) {
        List<String> found = new ArrayList<>();
        String lower = text.toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < text.length()) {
            if (!Character.isLetter(text.charAt(i))) {
                i++;
                continue;
            }
            String matched = null;
            int next = i;
            for (Phrase phrase : PHRASES) {
                int end = i + phrase.lower.length();
                if (end <= lower.length()
                        && lower.startsWith(phrase.lower, i)
                        && boundary(text, i, end)) {
                    matched = phrase.canonical;
                    next = end;
                    break;
                }
            }
            if (matched != null) {
                if (!found.contains(matched)) {
                    found.add(matched);
                }
                i = next;
                continue;
            }
            while (i < text.length()) {
                char ch = text.charAt(i);
                if (Character.isLetter(ch) || ch == '-' || ch == '\'') {
                    i++;
                } else {
                    break;
                }
            }
        }
        return found;
    }

    private static boolean boundary(String text, int start, int end) {
        if (start > 0) {
            char before = text.charAt(start - 1);
            if (Character.isLetter(before) || before == '-' || before == '\'') {
                return false;
            }
        }
        if (end < text.length()) {
            char after = text.charAt(end);
            if (Character.isLetter(after) || after == '-' || after == '\'') {
                return false;
            }
        }
        return true;
    }

    private static String gregobaseLanguage(String text) {
        int dot = text.indexOf('.');
        if (dot < 0) {
            return null;
        }
        int windowEnd = Math.min(text.length(), dot + GREGOBASE_WINDOW);
        if (!GREGOBASE.matcher(text.substring(dot, windowEnd)).find()) {
            return null;
        }
        String prefix = text.substring(0, dot).trim();
        if (prefix.isEmpty()) {
            return null;
        }
        List<String> found = new ArrayList<>();
        for (String raw : prefix.split(",")) {
            String name = prefixToken(raw.trim());
            if (name != null && !found.contains(name)) {
                found.add(name);
            }
        }
        return join(found);
    }

    private static String prefixToken(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        String lower = token.toLowerCase(Locale.ROOT);
        String code = CODES.get(lower);
        if (code != null) {
            return code;
        }
        if (lower.endsWith(" hymn")) {
            return prefixToken(lower.substring(0, lower.length() - " hymn".length()).trim());
        }
        return NAMES.get(lower);
    }

    private static String cpdlLanguage(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\\R")) {
            if (!line.isBlank()) {
                lines.add(line.trim());
            }
        }
        if (lines.size() < 2) {
            return null;
        }
        if (!lines.get(0).toLowerCase(Locale.ROOT).startsWith("choral public domain library")) {
            return null;
        }
        String line = stripTrailingDots(lines.get(1)).trim();
        String lower = line.toLowerCase(Locale.ROOT);
        for (Phrase phrase : PHRASES) {
            if (lower.endsWith(phrase.lower) && boundary(lower, lower.length() - phrase.lower.length(), lower.length())) {
                return phrase.canonical;
            }
        }
        return null;
    }

    private static String stripTrailingDots(String line) {
        int end = line.length();
        while (end > 0 && line.charAt(end - 1) == '.') {
            end--;
        }
        return line.substring(0, end);
    }

    private static String join(List<String> names) {
        if (names.isEmpty()) {
            return null;
        }
        String joined = String.join(", ", names);
        if (joined.length() <= MAX_LENGTH) {
            return joined;
        }
        return joined.substring(0, MAX_LENGTH);
    }

    private static int indexOfNewline(String text) {
        int lf = text.indexOf('\n');
        int cr = text.indexOf('\r');
        if (lf < 0) {
            return cr;
        }
        if (cr < 0) {
            return lf;
        }
        return Math.min(lf, cr);
    }

    private static void add(List<Phrase> phrases, String lower, String canonical) {
        phrases.add(new Phrase(lower, canonical));
    }

    private record Phrase(String lower, String canonical) {
    }

    /** Selected language chips. {@code unset} is separate from the names. */
    public static final class Filter {
        public final List<String> languages;
        public final boolean unset;

        public Filter(List<String> languages, boolean unset) {
            this.languages = languages;
            this.unset = unset;
        }

        public boolean isActive() {
            return unset || !languages.isEmpty();
        }
    }
}
