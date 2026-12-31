/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.BookLines;
import com.muczynski.library.domain.EcclesiasticalApproval;
import com.muczynski.library.domain.EcclesiasticalApprovalType;
import com.muczynski.library.domain.EcclesiasticalApprovals;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the JSON the model returns for one excerpt. A value it could not find is null. */
final class BookLinesJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern CHAPTER_LABEL = Pattern.compile(
            "(?i)chapters?\\s+([0-9]+|[IVXLCDM]{1,8})\\b");
    private static final DateTimeFormatter MONTH_DAY_YEAR = DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter ABBR_MONTH_DAY_YEAR = DateTimeFormatter.ofPattern("MMM d, uuuu", Locale.ENGLISH);
    private static final Set<String> NOT_FOUND = Set.of(
            "null", "unknown", "n/a", "na", "none", "not sure", "unsure", "not found",
            "couldn't find", "couldnt find", "could not find", "not in the excerpt", "not in this excerpt");

    private BookLinesJson() {
    }

    record HeadRead(String incipit, String location, Integer chapterCount, List<EcclesiasticalApproval> approvals) {
    }

    record TailRead(String explicit, String location, Integer chapter) {
    }

    static HeadRead head(String raw) {
        JsonNode root = object(raw);
        if (root == null) {
            return null;
        }
        return new HeadRead(
                verbatim(root.get("incipit")),
                verbatim(root.get("incipitLocation")),
                integer(root.get("chapterCount")),
                approvals(root.get("ecclesiasticalApprovals")));
    }

    static TailRead tail(String raw) {
        JsonNode root = object(raw);
        if (root == null) {
            return null;
        }
        String location = verbatim(root.get("explicitLocation"));
        Integer chapter = chapterNumber(integer(root.get("chapter")), location);
        return new TailRead(verbatim(root.get("explicit")), location, chapter);
    }

    /** Chapter number from the integer field, or from a location such as {@code Chapter XII}. */
    static Integer chapterNumber(Integer parsed, String location) {
        if (parsed != null && parsed > 0) {
            return parsed;
        }
        if (location == null) {
            return null;
        }
        Matcher labeled = CHAPTER_LABEL.matcher(location);
        if (labeled.find()) {
            return tokenToInt(labeled.group(1));
        }
        String trimmed = location.strip();
        if (trimmed.length() <= 12) {
            return tokenToInt(trimmed);
        }
        return null;
    }

    private static JsonNode object(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(trimmed.substring(start, end + 1));
            return node.isObject() ? node : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String verbatim(JsonNode node) {
        String text = text(node);
        return text == null ? null : BookLines.verbatim(text);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        String value = node.asText(null);
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.isEmpty() || NOT_FOUND.contains(stripped.toLowerCase(Locale.ROOT))) {
            return null;
        }
        return stripped;
    }

    private static Integer integer(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isNumber()) {
            int value = node.asInt();
            return value > 0 ? value : null;
        }
        return tokenToInt(text(node));
    }

    private static Integer tokenToInt(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String digits = token.strip();
        if (digits.matches("\\d+")) {
            try {
                int value = Integer.parseInt(digits);
                return value > 0 ? value : null;
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return roman(digits);
    }

    private static Integer roman(String token) {
        if (!token.matches("(?i)[IVXLCDM]+")) {
            return null;
        }
        int total = 0;
        int previous = 0;
        String value = token.toUpperCase(Locale.ROOT);
        for (int i = value.length() - 1; i >= 0; i--) {
            int current = switch (value.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> 0;
            };
            if (current < previous) {
                total -= current;
            } else {
                total += current;
                previous = current;
            }
        }
        return total > 0 && total <= 300 ? total : null;
    }

    private static List<EcclesiasticalApproval> approvals(JsonNode node) {
        if (node == null || node.isNull() || !node.isArray()) {
            return List.of();
        }
        List<EcclesiasticalApproval> rows = new ArrayList<>();
        for (JsonNode item : node) {
            EcclesiasticalApproval row = approval(item);
            if (row != null) {
                rows.add(row);
            }
        }
        List<EcclesiasticalApproval> normalized = EcclesiasticalApprovals.normalize(rows);
        return normalized == null ? List.of() : normalized;
    }

    private static EcclesiasticalApproval approval(JsonNode item) {
        if (item == null || !item.isObject()) {
            return null;
        }
        EcclesiasticalApprovalType type = approvalType(text(item.get("type")));
        if (type == null) {
            return null;
        }
        EcclesiasticalApproval row = new EcclesiasticalApproval();
        row.setType(type);
        row.setAuthorityName(verbatim(item.get("authorityName")));
        row.setAuthorityTitle(verbatim(item.get("authorityTitle")));
        row.setJurisdiction(verbatim(item.get("jurisdiction")));
        row.setDate(date(text(item.get("date"))));
        row.setEditionNote(verbatim(item.get("editionNote")));
        return row;
    }

    private static EcclesiasticalApprovalType approvalType(String raw) {
        if (raw == null) {
            return null;
        }
        String token = raw.replace('.', ' ').replace('-', ' ').replaceAll("\\s+", " ").strip();
        try {
            return EcclesiasticalApprovalType.fromString(token.replace(' ', '_'));
        } catch (IllegalArgumentException ignored) {
            for (EcclesiasticalApprovalType type : EcclesiasticalApprovalType.values()) {
                if (type.getLabel().equalsIgnoreCase(token)) {
                    return type;
                }
            }
            return null;
        }
    }

    /** {@code YYYY} or {@code YYYY-MM-DD}. A written date is converted. Anything else is dropped. */
    private static String date(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.strip().replaceAll("(?i)\\b(st|nd|rd|th)\\b", "").replaceAll("\\s+", " ").strip();
        if (value.matches("\\d{4}")) {
            return "0000".equals(value) ? null : value;
        }
        if (value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            try {
                LocalDate.parse(value);
                return value;
            } catch (DateTimeParseException ex) {
                return null;
            }
        }
        for (DateTimeFormatter formatter : List.of(MONTH_DAY_YEAR, DAY_MONTH_YEAR, ABBR_MONTH_DAY_YEAR)) {
            try {
                return LocalDate.parse(value, formatter).toString();
            } catch (DateTimeParseException ignored) {
                // try the next written form
            }
        }
        Matcher year = Pattern.compile("\\b(\\d{4})\\b").matcher(value);
        if (year.find() && !"0000".equals(year.group(1))) {
            return year.group(1);
        }
        return null;
    }
}
