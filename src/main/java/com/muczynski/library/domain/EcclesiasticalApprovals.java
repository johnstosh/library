/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.importdtos.ImportBookDto;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The ecclesiastical-approval list stored on a catalog entry. */
public final class EcclesiasticalApprovals {

    static final String DATE_MESSAGE =
            "Approval date must be a year (YYYY) or a full date (YYYY-MM-DD).";
    static final String TYPE_MESSAGE = "Choose the kind of approval.";

    private static final Pattern YEAR = Pattern.compile("\\d{4}");
    private static final Pattern FULL_DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private EcclesiasticalApprovals() {
    }

    /** Replace the stored list. Null and an empty list both clear it. */
    public static void apply(Title book, BookDto dto) {
        book.setEcclesiasticalApprovals(normalize(dto.getEcclesiasticalApprovals()));
    }

    public static void copyToDto(Title book, BookDto dto) {
        dto.setEcclesiasticalApprovals(copy(book.getEcclesiasticalApprovals()));
    }

    public static void copyEntity(Title from, Title to) {
        to.setEcclesiasticalApprovals(copy(from.getEcclesiasticalApprovals()));
    }

    /**
     * A missing list leaves the stored list. An empty list clears it.
     */
    public static void applyImport(Title book, ImportBookDto dto) {
        if (dto.getEcclesiasticalApprovals() != null) {
            book.setEcclesiasticalApprovals(normalize(dto.getEcclesiasticalApprovals()));
        }
    }

    public static void copyToImport(Title book, ImportBookDto dto) {
        dto.setEcclesiasticalApprovals(copy(book.getEcclesiasticalApprovals()));
    }

    /**
     * Trim each row, drop a row that is entirely blank, and keep the order.
     * A row with text and no type is rejected. A bad date is rejected.
     * Null when nothing remains.
     */
    public static List<EcclesiasticalApproval> normalize(List<EcclesiasticalApproval> rows) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        List<EcclesiasticalApproval> kept = new ArrayList<>();
        for (EcclesiasticalApproval row : rows) {
            EcclesiasticalApproval cleaned = clean(row);
            if (cleaned != null) {
                kept.add(cleaned);
            }
        }
        return kept.isEmpty() ? null : kept;
    }

    /** A detached copy, or null when the stored list is missing or empty. */
    public static List<EcclesiasticalApproval> copy(List<EcclesiasticalApproval> rows) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        List<EcclesiasticalApproval> copy = new ArrayList<>();
        for (EcclesiasticalApproval row : rows) {
            if (row == null) {
                continue;
            }
            copy.add(new EcclesiasticalApproval(
                    row.getType(),
                    row.getAuthorityName(),
                    row.getAuthorityTitle(),
                    row.getJurisdiction(),
                    row.getDate(),
                    row.getEditionNote()));
        }
        return copy.isEmpty() ? null : copy;
    }

    private static EcclesiasticalApproval clean(EcclesiasticalApproval row) {
        if (row == null) {
            return null;
        }
        EcclesiasticalApproval cleaned = new EcclesiasticalApproval();
        cleaned.setType(row.getType());
        cleaned.setAuthorityName(blankToNull(row.getAuthorityName()));
        cleaned.setAuthorityTitle(blankToNull(row.getAuthorityTitle()));
        cleaned.setJurisdiction(blankToNull(row.getJurisdiction()));
        cleaned.setDate(normalizeDate(row.getDate()));
        cleaned.setEditionNote(blankToNull(row.getEditionNote()));
        boolean empty = cleaned.getType() == null
                && cleaned.getAuthorityName() == null
                && cleaned.getAuthorityTitle() == null
                && cleaned.getJurisdiction() == null
                && cleaned.getDate() == null
                && cleaned.getEditionNote() == null;
        if (empty) {
            return null;
        }
        if (cleaned.getType() == null) {
            throw new IllegalArgumentException(TYPE_MESSAGE);
        }
        return cleaned;
    }

    static String normalizeDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (YEAR.matcher(value).matches()) {
            if ("0000".equals(value)) {
                throw new IllegalArgumentException(DATE_MESSAGE);
            }
            return value;
        }
        if (FULL_DATE.matcher(value).matches()) {
            try {
                LocalDate.parse(value);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException(DATE_MESSAGE);
            }
            return value;
        }
        throw new IllegalArgumentException(DATE_MESSAGE);
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
