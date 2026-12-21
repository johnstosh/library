/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.AreaBreakType;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;
import com.muczynski.library.domain.Title;
import com.muczynski.library.util.LocCallNumberFormatter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Service for generating Avery 6572 book pocket label PDFs (2" x 2-5/8")
 * These labels are placed in book pockets for library catalog organization.
 * Layout: 3 columns x 5 rows = 15 labels per page
 */
@Service
@Slf4j
public class LabelsPdfService {

    // Avery 6572 specifications (2.625" W x 2" H labels, 3 cols x 5 rows = 15 per sheet)
    // Reduced height by 1/8" to account for printing/spacing
    private static final float LABEL_WIDTH = 2.625f * 72;   // 189 points (2.625")
    private static final float LABEL_HEIGHT = 1.875f * 72 - 2;  // 135 points (1.875" = 2.0" - 0.125")
    private static final int LABELS_PER_ROW = 3;
    private static final int LABELS_PER_COL = 5;
    private static final int LABELS_PER_PAGE = LABELS_PER_ROW * LABELS_PER_COL; // 15

    // Avery 6572 page margins
    // NOTE: Bottom margin reduced from official spec (0.5") to prevent blank pages.
    // The official 0.5" bottom margin combined with label padding and borders
    // was causing table overflow and resulting in every other page being blank.
    private static final float TOP_MARGIN = 0.5f * 72;       // 36 points (0.5")
    private static final float BOTTOM_MARGIN = 0;//0.125f * 72;  // 9 points (0.125" instead of 0.5")
    private static final float LEFT_MARGIN = 0.1875f * 72 - 7;   // 13.5 points (0.1875" = 3/16")
    private static final float RIGHT_MARGIN = 0;//0.1875f * 72;  // 13.5 points (0.1875")

    // Font sizes (configurable via application.properties)
    @Value("${app.labels.font-size.title:11}")
    private int titleFontSize;

    @Value("${app.labels.font-size.author:10}")
    private int authorFontSize;

    @Value("${app.labels.font-size.loc:10}")
    private int locFontSize;

    private static final String[] FONT_REGULAR_PATHS = {
            "public/fonts/CenturySchL-Roma.ttf",
            "static/fonts/CenturySchL-Roma.ttf"
    };
    private static final String[] FONT_BOLD_PATHS = {
            "public/fonts/CenturySchL-Bold.ttf",
            "static/fonts/CenturySchL-Bold.ttf"
    };

    /**
     * Generate labels PDF for the given list of books
     */
    public byte[] generateLabelsPdf(List<Title> books) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try {
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdfDoc = new PdfDocument(writer);
            Document document = new Document(pdfDoc, PageSize.LETTER);
            document.setMargins(TOP_MARGIN, RIGHT_MARGIN, BOTTOM_MARGIN, LEFT_MARGIN);

            PdfFont regularFont = loadCenturyFont(FONT_REGULAR_PATHS, StandardFonts.TIMES_ROMAN);
            PdfFont boldFont = loadCenturyFont(FONT_BOLD_PATHS, StandardFonts.TIMES_BOLD);
            document.setFont(regularFont);

            int labelIndex = 0;
            Table currentTable = null;
            int rowIndex = 0;
            int colIndex = 0;

            for (Title book : books) {
                // Create new table for each page
                if (labelIndex % LABELS_PER_PAGE == 0) {
                    if (currentTable != null) {
                        // Fill remaining cells in the last row if needed
                        boolean lastRowFill = (rowIndex == LABELS_PER_COL);
                        while (colIndex < LABELS_PER_ROW) {
                            currentTable.addCell(createEmptyCell(lastRowFill));
                            colIndex++;
                        }
                        document.add(currentTable);

                        // Force page break before starting next page of labels
                        document.add(new AreaBreak(AreaBreakType.NEXT_PAGE));
                    }

                    // Create table with fixed column widths matching label dimensions
                    // Column 3 needs 0.1" additional spacing to align with physical labels
                    float[] columnWidths = new float[LABELS_PER_ROW];
                    columnWidths[0] = LABEL_WIDTH;  // Column 1
                    columnWidths[1] = LABEL_WIDTH;  // Column 2
                    columnWidths[2] = LABEL_WIDTH;
                    currentTable = new Table(columnWidths);
                    currentTable.setFixedLayout();
                    // Remove all table spacing to prevent overflow
                    currentTable.setMargin(0);
                    currentTable.setPadding(0);
                    currentTable.setBorderCollapse(com.itextpdf.layout.properties.BorderCollapsePropertyValue.SEPARATE);
                    // Account for horizontal dead zone between labels on physical sheet
                    currentTable.setHorizontalBorderSpacing(17);
                    currentTable.setVerticalBorderSpacing(0);
                    rowIndex = 0;
                    colIndex = 0;
                }

                // Add label cell
                boolean isLastRow = (rowIndex == LABELS_PER_COL - 1);
                boolean isLastCol = colIndex >= LABELS_PER_ROW; 
                Cell labelCell = createLabelCell(book, isLastRow, isLastCol, regularFont, boldFont);
                currentTable.addCell(labelCell);

                colIndex++;
                if (colIndex >= LABELS_PER_ROW) {
                    colIndex = 0;
                    rowIndex++;
                }

                labelIndex++;
            }

            // Add the last table and fill remaining cells in the current row only
            if (currentTable != null) {
                // Only fill remaining cells in the current row if we started a row
                if (colIndex > 0) {
                    boolean lastRowFill = (rowIndex == LABELS_PER_COL - 1);
                    while (colIndex < LABELS_PER_ROW) {
                        currentTable.addCell(createEmptyCell(lastRowFill));
                        colIndex++;
                    }
                }
                document.add(currentTable);
            }

            document.close();
            log.info("Generated labels PDF for {} books, {} pages", books.size(),
                    (books.size() + LABELS_PER_PAGE - 1) / LABELS_PER_PAGE);

        } catch (Exception e) {
            log.error("Error generating labels PDF", e);
            throw new RuntimeException("Failed to generate labels PDF: " + e.getMessage());
        }

        return baos.toByteArray();
    }

    /**
     * Create a label cell for a book
     * @param isLastRow true if this cell is in the last (5th) row on the page
     */
    private Cell createLabelCell(Title book, boolean isLastRow, boolean isLastCol,
                                 PdfFont regularFont, PdfFont boldFont) {
        float paddingTop = 6;
        float paddingBottom = isLastRow ? 0 : 6;

        Cell cell = new Cell();
        cell.setWidth(LABEL_WIDTH);
        cell.setHeight(LABEL_HEIGHT);
        cell.setMargin(0);  // No margin to prevent overflow
        cell.setPaddingTop(paddingTop);
        cell.setPaddingBottom(paddingBottom);
        cell.setPaddingLeft(10);
        if (isLastCol) {
            cell.setPaddingRight(10);
        } else {
            cell.setPaddingRight(10);
        }
        cell.setBorder(com.itextpdf.layout.borders.Border.NO_BORDER);  // No border around label edge

        // Create a 2-column table within the cell (left: title/author, right: LOC)
        // Ratio 3:1 to give more space to title/author, less to LOC
        // Use fixed layout to ensure consistent column widths across all labels
        // Inner table height = label height minus padding on top and bottom (10pt each)
        float innerHeight = LABEL_HEIGHT - 20;

        Table innerTable = new Table(new float[]{3, 1});
        innerTable.setWidth(UnitValue.createPercentValue(100));
        innerTable.setHeight(innerHeight);
        innerTable.setFixedLayout();

        // Left side: Title and Author (with solid border)
        Cell leftCell = new Cell();
        leftCell.setHeight(innerHeight);
        leftCell.setBorder(new com.itextpdf.layout.borders.SolidBorder(
                com.itextpdf.kernel.colors.ColorConstants.BLACK, 1));
        leftCell.setPadding(3);
        leftCell.setVerticalAlignment(VerticalAlignment.TOP);

        // Title (bold, slightly larger) - no truncation, will wrap naturally
        Paragraph titlePara = new Paragraph(book.getTitle())
                .setFont(boldFont)
                .setFontSize(titleFontSize)
                .setMargin(0)
                .setPadding(0);
        leftCell.add(titlePara);

        // Author - no truncation, will wrap naturally
        String authorName = book.getAuthor() != null ? book.getAuthor().getName() : "Unknown";
        Paragraph authorPara = new Paragraph(authorName)
                .setFont(regularFont)
                .setFontSize(authorFontSize)
                .setMargin(0)
                .setPadding(0)
                .setMarginTop(2);
        leftCell.add(authorPara);

        // Right side: LOC call number (multi-line, with solid border)
        Cell rightCell = new Cell();
        rightCell.setHeight(innerHeight);
        rightCell.setBorder(new com.itextpdf.layout.borders.SolidBorder(
                com.itextpdf.kernel.colors.ColorConstants.BLACK, 1));
        rightCell.setPadding(3);
        rightCell.setVerticalAlignment(VerticalAlignment.TOP);
        rightCell.setTextAlignment(TextAlignment.CENTER);

        String locNumber = book.getLocNumber() != null ? book.getLocNumber() : "";
        String formattedLoc = formatLocNumber(locNumber);

        Paragraph locPara = new Paragraph(formattedLoc)
                .setFont(regularFont)
                .setFontSize(locFontSize)
                .setMargin(0)
                .setPadding(0)
                .setTextAlignment(TextAlignment.CENTER);
        rightCell.add(locPara);

        innerTable.addCell(leftCell);
        innerTable.addCell(rightCell);

        cell.add(innerTable);

        return cell;
    }

    /**
     * Create an empty label cell
     * @param isLastRow true if this cell is in the last (5th) row on the page
     */
    private Cell createEmptyCell(boolean isLastRow) {
        Cell cell = new Cell();
        cell.setWidth(LABEL_WIDTH);
        cell.setHeight(LABEL_HEIGHT);
        cell.setMargin(0);  // No margin to prevent overflow
        cell.setPadding(0);
        if (isLastRow) {
            cell.setPaddingBottom(0);
        }
        cell.setBorder(com.itextpdf.layout.borders.Border.NO_BORDER);
        return cell;
    }

    /**
     * Format LOC call number for multi-line display on book pocket labels.
     *
     * Uses the centralized LocCallNumberFormatter to ensure consistent formatting
     * across the application. Each component of the call number is placed on its
     * own line because library book pocket labels have limited horizontal space.
     *
     * Example: "BX 4705.M124 A77 2005" becomes:
     * BX
     * 4705
     * .M124
     * A77
     * 2005
     */
    private String formatLocNumber(String locNumber) {
        return LocCallNumberFormatter.formatForSpine(locNumber);
    }

    private PdfFont loadCenturyFont(String[] classpathPaths, String fallback) {
        for (String classpathPath : classpathPaths) {
            try {
                ClassPathResource resource = new ClassPathResource(classpathPath);
                if (!resource.exists()) {
                    continue;
                }
                byte[] bytes = resource.getInputStream().readAllBytes();
                return PdfFontFactory.createFont(bytes, PdfEncodings.IDENTITY_H,
                        PdfFontFactory.EmbeddingStrategy.FORCE_EMBEDDED);
            } catch (Exception e) {
                log.warn("Could not load {} ({})", classpathPath, e.getMessage());
            }
        }
        log.warn("Falling back to {}", fallback);
        try {
            return PdfFontFactory.createFont(fallback);
        } catch (IOException ex) {
            throw new RuntimeException("Failed to load label font", ex);
        }
    }

}
