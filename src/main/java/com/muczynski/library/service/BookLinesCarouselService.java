/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.BookLines;
import com.muczynski.library.domain.EcclesiasticalApprovals;
import com.muczynski.library.domain.Title;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.BookLinesLookupResultDto;
import com.muczynski.library.dto.BookLinesPatchDto;
import com.muczynski.library.lines.BookLinesExtractor;
import com.muczynski.library.lines.CatalogTextFetcher;
import com.muczynski.library.lines.OllamaClient;
import com.muczynski.library.mapper.BookMapper;
import com.muczynski.library.repository.BookRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;

/**
 * Reads a title's free-text link and asks the model for the first line, last line,
 * and ecclesiastical approvals. The model call stays outside a database transaction.
 * The reading is not saved here. {@link #patchLines} writes only those columns.
 */
@Service
public class BookLinesCarouselService {

    private static final Logger log = LoggerFactory.getLogger(BookLinesCarouselService.class);

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private BookMapper bookMapper;

    @Autowired
    private CatalogTextFetcher textFetcher;

    @Autowired
    private OllamaClient ollamaClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BookLinesLookupResultDto fillFromFreeText(Long bookId) {
        Prepared prepared = inNewTransaction(() -> prepare(bookId));
        if (prepared.early != null) {
            return prepared.early;
        }
        String text;
        try {
            text = textFetcher.fetch(prepared.freeTextUrl);
        } catch (RuntimeException ex) {
            log.warn("Could not read free text for book {}: {}", bookId, ex.getMessage());
            return failure(prepared, "Could not read the book text from the free-text link");
        }
        if (text == null) {
            return failure(prepared, "Could not read the book text from the free-text link");
        }
        BookLinesExtractor.ExtractedBookLines extracted;
        try {
            extracted = BookLinesExtractor.extract(text, ollamaClient);
        } catch (RuntimeException ex) {
            log.warn("Line extraction failed for book {}: {}", bookId, ex.getMessage());
            return failure(prepared, ex.getMessage() == null ? "Ollama did not answer" : ex.getMessage());
        }
        if (!extracted.headKnown() && !extracted.tailKnown()) {
            return failure(prepared, "The model answer was not usable");
        }
        return ready(prepared, extracted);
    }

    /**
     * Writes the first line, its location, the approvals, and the last line.
     * Other columns stay as they are. Returns null when the title is gone.
     */
    @Transactional
    public BookDto patchLines(Long bookId, BookLinesPatchDto patch) {
        if (patch == null || (!patch.isOpeningKnown() && !patch.isEndingKnown())) {
            throw new IllegalArgumentException("Nothing to update");
        }
        String incipit = null;
        String location = null;
        String approvals = null;
        String explicit = null;
        if (patch.isOpeningKnown()) {
            incipit = BookLines.verbatim(patch.getIncipit());
            location = incipit == null ? null : BookLines.verbatim(patch.getFirstLineLocation());
            List<?> normalized = EcclesiasticalApprovals.normalize(patch.getEcclesiasticalApprovals());
            approvals = approvalsJson(normalized);
        }
        if (patch.isEndingKnown()) {
            explicit = BookLines.verbatim(patch.getExplicit());
        }
        entityManager.flush();
        Timestamp modified = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
        String incipitValue = incipit;
        String locationValue = location;
        String approvalsValue = approvals;
        String explicitValue = explicit;
        int updated = jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    UPDATE book SET
                      incipit = CASE WHEN ? THEN ? ELSE incipit END,
                      first_line_location = CASE WHEN ? THEN ? ELSE first_line_location END,
                      ecclesiastical_approvals = CASE WHEN ? THEN CAST(? AS jsonb) ELSE ecclesiastical_approvals END,
                      explicit = CASE WHEN ? THEN ? ELSE explicit END,
                      last_modified = ?
                    WHERE id = ?
                    """);
            statement.setBoolean(1, patch.isOpeningKnown());
            setText(statement, 2, incipitValue);
            statement.setBoolean(3, patch.isOpeningKnown());
            setText(statement, 4, locationValue);
            statement.setBoolean(5, patch.isOpeningKnown());
            setText(statement, 6, approvalsValue);
            statement.setBoolean(7, patch.isEndingKnown());
            setText(statement, 8, explicitValue);
            statement.setTimestamp(9, modified);
            statement.setLong(10, bookId);
            return statement;
        });
        entityManager.clear();
        if (updated == 0) {
            return null;
        }
        Title saved = bookRepository.findById(bookId).orElse(null);
        if (saved == null) {
            return null;
        }
        log.info("Patched lines for book {} (first line {}, last line {}, approvals {})",
                bookId,
                saved.getIncipit() != null,
                saved.getExplicit() != null,
                saved.getEcclesiasticalApprovals() != null);
        return bookMapper.toDto(saved);
    }

    private Prepared prepare(Long bookId) {
        Title book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            return Prepared.early(BookLinesLookupResultDto.builder()
                    .bookId(bookId)
                    .success(false)
                    .errorMessage("Title not found")
                    .build());
        }
        String url = book.getFreeTextUrl();
        if (url == null || url.isBlank()) {
            return Prepared.early(BookLinesLookupResultDto.builder()
                    .bookId(bookId)
                    .title(book.getTitle())
                    .success(false)
                    .errorMessage("This title has no free-text link")
                    .build());
        }
        return new Prepared(bookId, book.getTitle(), url, null);
    }

    private BookLinesLookupResultDto ready(Prepared prepared, BookLinesExtractor.ExtractedBookLines extracted) {
        return BookLinesLookupResultDto.builder()
                .bookId(prepared.bookId)
                .title(prepared.title)
                .success(true)
                .openingKnown(extracted.headKnown())
                .endingKnown(extracted.tailKnown())
                .incipit(extracted.headKnown() ? extracted.incipit() : null)
                .firstLineLocation(extracted.headKnown() && extracted.incipit() != null
                        ? extracted.firstLineLocation() : null)
                .explicit(extracted.tailKnown() ? extracted.explicit() : null)
                .chapterCount(extracted.chapterCount())
                .explicitLocation(extracted.explicitLocation())
                .ecclesiasticalApprovals(extracted.headKnown() ? extracted.ecclesiasticalApprovals() : null)
                .build();
    }

    private String approvalsJson(List<?> approvals) {
        if (approvals == null || approvals.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(approvals);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Ecclesiastical approvals could not be stored");
        }
    }

    private static void setText(PreparedStatement statement, int index, String value) throws java.sql.SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    private static BookLinesLookupResultDto failure(Prepared prepared, String message) {
        return BookLinesLookupResultDto.builder()
                .bookId(prepared.bookId)
                .title(prepared.title)
                .success(false)
                .errorMessage(message)
                .build();
    }

    private <T> T inNewTransaction(Supplier<T> work) {
        if (transactionManager == null) {
            return work.get();
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template.execute(status -> work.get());
    }

    private record Prepared(Long bookId, String title, String freeTextUrl, BookLinesLookupResultDto early) {
        private static Prepared early(BookLinesLookupResultDto result) {
            return new Prepared(result.getBookId(), result.getTitle(), null, result);
        }
    }
}
