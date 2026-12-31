/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.Title;
import com.muczynski.library.dto.BookLinesLookupResultDto;
import com.muczynski.library.lines.BookLinesExtractor;
import com.muczynski.library.lines.CatalogTextFetcher;
import com.muczynski.library.lines.OllamaClient;
import com.muczynski.library.mapper.BookMapper;
import com.muczynski.library.repository.BookRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.function.Supplier;

/**
 * Fills a title's first line, last line, and ecclesiastical approvals from its free-text link.
 * The model call stays outside a database transaction.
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
        return inNewTransaction(() -> save(prepared, extracted));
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

    private BookLinesLookupResultDto save(Prepared prepared, BookLinesExtractor.ExtractedBookLines extracted) {
        Title book = bookRepository.findById(prepared.bookId).orElse(null);
        if (book == null) {
            return failure(prepared, "Title not found");
        }
        if (extracted.headKnown()) {
            book.setIncipit(extracted.incipit());
            book.setFirstLineLocation(extracted.incipit() == null ? null : extracted.firstLineLocation());
            book.setEcclesiasticalApprovals(
                    extracted.ecclesiasticalApprovals() == null || extracted.ecclesiasticalApprovals().isEmpty()
                            ? null
                            : extracted.ecclesiasticalApprovals());
        }
        if (extracted.tailKnown()) {
            book.setExplicit(extracted.explicit());
        }
        book.setLastModified(LocalDateTime.now(ZoneOffset.UTC));
        Title saved = bookRepository.save(book);
        log.info("Filled lines for book {} from its free-text link (first line {}, last line {}, approvals {})",
                prepared.bookId,
                saved.getIncipit() != null,
                saved.getExplicit() != null,
                saved.getEcclesiasticalApprovals() != null);
        return BookLinesLookupResultDto.builder()
                .bookId(prepared.bookId)
                .title(saved.getTitle())
                .success(true)
                .incipit(extracted.headKnown() ? extracted.incipit() : null)
                .firstLineLocation(extracted.headKnown() && extracted.incipit() != null
                        ? extracted.firstLineLocation() : null)
                .explicit(extracted.tailKnown() ? extracted.explicit() : null)
                .chapterCount(extracted.chapterCount())
                .explicitLocation(extracted.explicitLocation())
                .ecclesiasticalApprovals(extracted.ecclesiasticalApprovals())
                .updatedBook(bookMapper.toDto(saved))
                .build();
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
