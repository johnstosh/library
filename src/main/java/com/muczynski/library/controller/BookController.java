/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.BookStatusFilter;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.dto.AddGenreRequestDto;
import com.muczynski.library.dto.AddGenreResultDto;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.BookSummaryDto;
import com.muczynski.library.dto.CountDto;
import com.muczynski.library.dto.BulkDeleteResultDto;
import com.muczynski.library.dto.GenreLookupResultDto;
import com.muczynski.library.dto.NameNormalizationResultDto;
import com.muczynski.library.dto.ReadingDifficultyLookupResultDto;
import com.muczynski.library.dto.SavedBookDto;
import com.muczynski.library.dto.PhotoDto;
import com.muczynski.library.dto.BookLinesPatchDto;
import com.muczynski.library.dto.GrokJobDto;
import com.muczynski.library.exception.BookHasNoPhotosException;
import com.muczynski.library.exception.GrokCreditsExhaustedException;
import com.muczynski.library.dto.CheckoutMatchDto;
import com.muczynski.library.service.AskGrok;
import com.muczynski.library.service.BookService;
import com.muczynski.library.service.BookLinesCarouselService;
import com.muczynski.library.service.GrokJobService;
import com.muczynski.library.service.ByIds;
import com.muczynski.library.service.CatalogFilterService;
import com.muczynski.library.service.CatalogNameNormalizationService;
import com.muczynski.library.service.CheckoutMatchService;
import com.muczynski.library.service.GrokipediaLookupService;
import com.muczynski.library.service.PhotoService;
import com.muczynski.library.util.FavoriteListParams;
import com.muczynski.library.util.SecurityUtils;
import com.muczynski.library.dto.GrokipediaLookupResultDto;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/books")
public class BookController {

    private static final Logger logger = LoggerFactory.getLogger(BookController.class);

    @Autowired
    private BookService bookService;

    @Autowired
    private CatalogFilterService catalogFilterService;

    @Autowired
    private CatalogNameNormalizationService catalogNameNormalizationService;

    @Autowired
    private CheckoutMatchService checkoutMatchService;

    @Autowired
    private PhotoService photoService;

    @Autowired
    private AskGrok askGrok;

    @Autowired
    private GrokJobService grokJobService;

    @Autowired
    private BookLinesCarouselService bookLinesCarouselService;

    @Autowired
    private GrokipediaLookupService grokipediaLookupService;

    @GetMapping
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getAllBooks() {
        try {
            List<BookDto> books = bookService.getAllBooks(isLibrarian());
            return ResponseEntity.ok(books);
        } catch (Exception e) {
            logger.warn("Failed to retrieve all books: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping("/without-loc")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getBooksWithoutLocNumber() {
        try {
            List<BookSummaryDto> summaries = bookService.getSummariesWithoutLocNumber(isLibrarian());
            return ResponseEntity.ok(summaries);
        } catch (Exception e) {
            logger.warn("Failed to retrieve books without LOC number: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    /**
     * Get book summaries (id + lastModified) from most recent 2 days OR with temporary titles.
     * Returns BookSummaryDto for cache validation - use /books/by-ids to fetch full data.
     */
    @GetMapping("/most-recent-day")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getBooksFromMostRecentDay() {
        try {
            List<BookSummaryDto> summaries = bookService.getSummariesFromMostRecentDay(isLibrarian());
            return ResponseEntity.ok(summaries);
        } catch (Exception e) {
            logger.warn("Failed to retrieve books from most recent 2 days: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping("/without-grokipedia")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getBooksWithoutGrokipediaUrl() {
        try {
            List<BookSummaryDto> summaries = bookService.getSummariesWithoutGrokipediaUrl(isLibrarian());
            return ResponseEntity.ok(summaries);
        } catch (Exception e) {
            logger.warn("Failed to retrieve books without Grokipedia URL: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getBookById(@PathVariable Long id) {
        try {
            BookDto book = bookService.getBookById(id);
            return book != null && (isLibrarian() || !BookStatus.REQUESTED.equals(book.getStatus())) ? ResponseEntity.ok(book) : ResponseEntity.notFound().build();
        } catch (Exception e) {
            logger.warn("Failed to retrieve book by ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    private static List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    private static List<BookCoverType> parseBindings(String raw) {
        List<BookCoverType> selected = new ArrayList<>();
        for (String part : splitCsv(raw)) {
            try {
                BookCoverType value = BookCoverType.valueOf(part.trim().toUpperCase());
                if (!selected.contains(value)) {
                    selected.add(value);
                }
            } catch (IllegalArgumentException ignored) {
                // Unknown tokens are ignored, matching the other filter parsers.
            }
        }
        return selected;
    }

    private static void applyDesire(CatalogFilterService.BookCatalogFilter filter, String raw) {
        List<Integer> values = new ArrayList<>();
        boolean unset = false;
        for (String part : splitCsv(raw)) {
            if ("unset".equalsIgnoreCase(part)) {
                unset = true;
                continue;
            }
            try {
                int value = Integer.parseInt(part);
                if (value >= 0 && value <= 10 && !values.contains(value)) {
                    values.add(value);
                }
            } catch (NumberFormatException ignored) {
                // Skip tokens that are not a desire value.
            }
        }
        filter.desireValues = values;
        filter.desireUnset = unset;
    }

    /** Chip query {@code massPart=Kyrie,unset}. {@code unset} matches a null or empty list. */
    private static void applyMassParts(CatalogFilterService.BookCatalogFilter filter, String raw) {
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean unset = false;
        for (String part : splitCsv(raw)) {
            if ("unset".equalsIgnoreCase(part)) {
                unset = true;
                continue;
            }
            if (seen.add(part.toLowerCase(Locale.ROOT))) {
                names.add(part);
            }
        }
        filter.massParts = names;
        filter.massPartUnset = unset;
    }

    private static boolean negativeDescriptionBound(Integer chars) {
        return chars != null && chars < 0;
    }

    private static Long userId(Principal principal) {
        if (principal == null || principal.getName() == null) {
            return null;
        }
        try {
            return Long.parseLong(principal.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isLibrarian() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && SecurityUtils.isLibrarian(authentication);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    @Transactional
    public ResponseEntity<?> createBook(@Valid @RequestBody BookDto bookDto) {
        try {
            BookDto created = bookService.createBook(bookDto);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (Exception e) {
            logger.warn("Failed to create book with DTO {}: {}", bookDto, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    @Transactional
    public ResponseEntity<?> updateBook(@PathVariable Long id, @Valid @RequestBody BookDto bookDto) {
        try {
            BookDto updated = bookService.updateBook(id, bookDto);
            return ResponseEntity.ok(updated);
        } catch (Exception e) {
            logger.warn("Failed to update book ID {} with DTO {}: {}", id, bookDto, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> deleteBook(@PathVariable Long id) {
        try {
            bookService.deleteBook(id);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            logger.warn("Failed to delete book ID {}: {}", id, e.getMessage(), e);
            if (e.getMessage().contains("checked out")) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Collections.singletonMap("message", e.getMessage()));
            }
            throw e;
        }
    }

    @PostMapping("/delete-bulk")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    @Transactional
    public ResponseEntity<BulkDeleteResultDto> deleteBulkBooks(@RequestBody List<Long> bookIds) {
        BulkDeleteResultDto result = bookService.deleteBulkBooks(bookIds);
        if (result.getFailedCount() > 0) {
            logger.warn("Bulk delete partially failed: {} deleted, {} failed",
                    result.getDeletedCount(), result.getFailedCount());
        }
        return ResponseEntity.ok(result);
    }

    @PostMapping("/grokipedia-lookup-bulk")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<List<GrokipediaLookupResultDto>> grokipediaLookupBulk(
            @RequestBody List<Long> bookIds,
            @RequestParam(defaultValue = "false") boolean slow) {
        logger.info("Looking up Grokipedia URLs for {} books (slow={})", bookIds.size(), slow);
        List<GrokipediaLookupResultDto> results = grokipediaLookupService.lookupBooks(bookIds, slow);
        return ResponseEntity.ok(results);
    }

    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    @Transactional
    public ResponseEntity<?> cloneBook(@PathVariable Long id) {
        try {
            BookDto cloned = bookService.cloneBook(id);
            return ResponseEntity.status(HttpStatus.CREATED).body(cloned);
        } catch (Exception e) {
            logger.warn("Failed to clone book ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PostMapping("/{bookId}/photos")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<PhotoDto> addPhotoToBook(@PathVariable Long bookId, @RequestParam("file") MultipartFile file) {
        try {
            PhotoDto created = photoService.addPhoto(bookId, file);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (Exception e) {
            logger.warn("Failed to add photo to book ID {} with file {}: {}", bookId, file.getOriginalFilename(), e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/{bookId}/photos")
    @PreAuthorize("permitAll()")
    public ResponseEntity<List<PhotoDto>> getPhotosByBook(@PathVariable Long bookId) {
        try {
            List<PhotoDto> photos = photoService.getPhotosByBookId(bookId);
            return ResponseEntity.ok(photos);
        } catch (Exception e) {
            logger.warn("Failed to retrieve photos for book ID {}: {}", bookId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PutMapping("/{bookId}/photos/{photoId}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<PhotoDto> updatePhoto(@PathVariable Long bookId, @PathVariable Long photoId, @RequestBody PhotoDto photoDto) {
        try {
            PhotoDto updated = photoService.updatePhoto(photoId, photoDto);
            return ResponseEntity.ok(updated);
        } catch (Exception e) {
            logger.warn("Failed to update photo ID {} for book ID {} with DTO {}: {}", photoId, bookId, photoDto, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @DeleteMapping("/{bookId}/photos/{photoId}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<Void> deletePhoto(@PathVariable Long bookId, @PathVariable Long photoId) {
        try {
            photoService.deletePhoto(photoId);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            logger.warn("Failed to delete photo ID {} for book ID {}: {}", photoId, bookId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PutMapping("/{bookId}/photos/{photoId}/rotate-cw")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<Void> rotatePhotoCW(@PathVariable Long bookId, @PathVariable Long photoId) {
        try {
            photoService.rotatePhoto(photoId, true);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            logger.warn("Failed to rotate photo ID {} clockwise for book ID {}: {}", photoId, bookId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PutMapping("/{bookId}/photos/{photoId}/rotate-ccw")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<Void> rotatePhotoCCW(@PathVariable Long bookId, @PathVariable Long photoId) {
        try {
            photoService.rotatePhoto(photoId, false);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            logger.warn("Failed to rotate photo ID {} counter-clockwise for book ID {}: {}", photoId, bookId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PutMapping("/{id}/book-by-photo")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> generateBookByPhoto(@PathVariable Long id) {
        try {
            BookDto updated = bookService.generateTempBook(id);
            return ResponseEntity.ok(updated);
        } catch (GrokCreditsExhaustedException | BookHasNoPhotosException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to generate book by photo for ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PutMapping("/{id}/book-from-first-photo")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> generateBookFromFirstPhoto(@PathVariable Long id) {
        try {
            BookDto updated = bookService.generateBookFromFirstPhoto(id);
            return ResponseEntity.ok(updated);
        } catch (GrokCreditsExhaustedException | BookHasNoPhotosException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to generate book from first photo for ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    /**
     * Preview title and author extracted from the book's first photo.
     * Does not persist the book; the edit form applies the values until Update or Cancel.
     */
    @PutMapping("/{id}/title-author-from-photo")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<BookDto> getTitleAuthorFromPhoto(@PathVariable Long id) {
        try {
            BookDto updated = bookService.getTitleAuthorFromPhoto(id);
            return ResponseEntity.ok(updated);
        } catch (GrokCreditsExhaustedException | BookHasNoPhotosException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to extract title and author from photo for book ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Not {@code @Transactional}: Grok HTTP must not hold a pool connection, and
     * catch-and-return must not leave a controller txn rollback-only (#362).
     */
    @PutMapping("/{id}/book-from-title-author")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<BookDto> getBookFromTitleAuthor(@PathVariable Long id, @RequestBody Map<String, String> request) {
        try {
            String title = request.get("title");
            String authorName = request.get("authorName");
            BookDto updated = bookService.getBookFromTitleAuthor(id, title, authorName);
            return ResponseEntity.ok(updated);
        } catch (GrokCreditsExhaustedException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to generate book metadata from title and author for book ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // ==================== Background Grok jobs ====================
    // A Grok call can take minutes; one long fetch can die in the browser ("Failed to fetch")
    // even when the server succeeds. These start the same work in the background and return
    // 202 with a job id; poll GET /api/grok-jobs/{jobId}. The synchronous endpoints above stay.

    @PostMapping("/{id}/book-by-photo/start")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<GrokJobDto> startBookByPhoto(@PathVariable Long id) {
        return GrokJobController.accepted(
                grokJobService.start("book-by-photo", () -> bookService.generateTempBook(id)));
    }

    @PostMapping("/{id}/book-from-first-photo/start")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<GrokJobDto> startBookFromFirstPhoto(@PathVariable Long id) {
        return GrokJobController.accepted(
                grokJobService.start("book-from-first-photo", () -> bookService.generateBookFromFirstPhoto(id)));
    }

    @PostMapping("/{id}/title-author-from-photo/start")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<GrokJobDto> startTitleAuthorFromPhoto(@PathVariable Long id) {
        return GrokJobController.accepted(
                grokJobService.start("title-author-from-photo", () -> bookService.getTitleAuthorFromPhoto(id)));
    }

    /**
     * Reads the title's free-text link and asks the model for the first line, the last line,
     * and the ecclesiastical approvals. Does not write. Returns 202; poll
     * {@code GET /api/grok-jobs/{jobId}}, then store the reading with {@code PATCH /{id}/lines}.
     */
    @PostMapping("/{id}/fill-lines/start")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<GrokJobDto> startFillLines(@PathVariable Long id) {
        return GrokJobController.accepted(
                grokJobService.start("fill-lines", () -> bookLinesCarouselService.fillFromFreeText(id)));
    }

    /**
     * Stores the first line, where it was taken from, the ecclesiastical approvals, and the last line.
     * Other columns are left as they are. A known null clears that field.
     */
    @PatchMapping("/{id}/lines")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<BookDto> patchLines(@PathVariable Long id, @RequestBody BookLinesPatchDto patch) {
        BookDto updated = bookLinesCarouselService.patchLines(id, patch);
        if (updated == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/{id}/book-from-title-author/start")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<GrokJobDto> startBookFromTitleAuthor(@PathVariable Long id,
                                                               @RequestBody Map<String, String> request) {
        String title = request.get("title");
        String authorName = request.get("authorName");
        return GrokJobController.accepted(
                grokJobService.start("book-from-title-author",
                        () -> bookService.getBookFromTitleAuthor(id, title, authorName)));
    }

    @PutMapping("/{bookId}/photos/{photoId}/move-left")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<Void> movePhotoLeft(@PathVariable Long bookId, @PathVariable Long photoId) {
        try {
            photoService.movePhotoLeft(bookId, photoId);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            logger.warn("Failed to move photo ID {} left for book ID {}: {}", photoId, bookId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PutMapping("/{bookId}/photos/{photoId}/move-right")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<Void> movePhotoRight(@PathVariable Long bookId, @PathVariable Long photoId) {
        try {
            photoService.movePhotoRight(bookId, photoId);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            logger.warn("Failed to move photo ID {} right for book ID {}: {}", photoId, bookId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/count")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<CountDto> getBookCount() {
        try {
            return ResponseEntity.ok(new CountDto(bookService.countBooks(isLibrarian())));
        } catch (Exception e) {
            logger.warn("Failed to count books: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @GetMapping("/summaries")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getAllBookSummaries() {
        try {
            List<BookSummaryDto> summaries = bookService.getAllBookSummaries(isLibrarian());
            return ResponseEntity.ok(summaries);
        } catch (Exception e) {
            logger.warn("Failed to retrieve book summaries: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    /** Distinct language names for the filter chips. Blank languages are omitted. */
    @GetMapping("/languages")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public List<String> languages() {
        return bookService.distinctLanguages();
    }

    /** Distinct mass-part names for the filter chips. Empty mass parts are omitted. */
    @GetMapping("/mass-parts")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public List<String> massParts() {
        return bookService.distinctMassParts();
    }

    /**
     * Summaries for the Books and Prices pages after every active filter.
     * The browser then loads full rows with /by-ids for these ids only.
     * {@code descriptionMinChars} and {@code descriptionMaxChars} are API-only
     * bounds on the trimmed detailed description. The pages do not send them.
     */
    @GetMapping("/filtered-summaries")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getFilteredBookSummaries(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String labels,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String readingDifficulty,
            @RequestParam(required = false) String binding,
            @RequestParam(required = false) String itemType,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String massPart,
            @RequestParam(required = false) String favoriteLists,
            @RequestParam(required = false) String desireToPurchase,
            @RequestParam(defaultValue = "90") int priceOlderDays,
            @RequestParam(defaultValue = "false") boolean freeText,
            @RequestParam(defaultValue = "false") boolean audio,
            @RequestParam(defaultValue = "false") boolean mostRecent,
            @RequestParam(defaultValue = "false") boolean withoutGrokipedia,
            @RequestParam(defaultValue = "false") boolean withGrokipedia,
            @RequestParam(defaultValue = "false") boolean withoutGenres,
            @RequestParam(defaultValue = "false") boolean withoutFreeTextUrls,
            @RequestParam(defaultValue = "false") boolean noEcclesiasticalApprovals,
            @RequestParam(defaultValue = "false") boolean noIncipit,
            @RequestParam(defaultValue = "false") boolean noExplicit,
            @RequestParam(defaultValue = "false") boolean withoutProperPlotOrDescription,
            @RequestParam(defaultValue = "false") boolean titleNotChicago,
            @RequestParam(defaultValue = "false") boolean authorNotCanonical,
            @RequestParam(defaultValue = "false") boolean hasYdlAudio,
            @RequestParam(defaultValue = "false") boolean hasYdlBook,
            @RequestParam(defaultValue = "false") boolean hasYdlEbook,
            @RequestParam(defaultValue = "false") boolean hasEmuAudio,
            @RequestParam(defaultValue = "false") boolean hasEmuBook,
            @RequestParam(defaultValue = "false") boolean hasEmuEbook,
            @RequestParam(defaultValue = "false") boolean hasAclaAudio,
            @RequestParam(defaultValue = "false") boolean hasAclaBook,
            @RequestParam(defaultValue = "false") boolean hasAclaEbook,
            @RequestParam(defaultValue = "false") boolean withoutYdlAudio,
            @RequestParam(defaultValue = "false") boolean withoutYdlBook,
            @RequestParam(defaultValue = "false") boolean withoutYdlEbook,
            @RequestParam(defaultValue = "false") boolean withoutEmuAudio,
            @RequestParam(defaultValue = "false") boolean withoutEmuBook,
            @RequestParam(defaultValue = "false") boolean withoutEmuEbook,
            @RequestParam(defaultValue = "false") boolean withoutAclaAudio,
            @RequestParam(defaultValue = "false") boolean withoutAclaBook,
            @RequestParam(defaultValue = "false") boolean withoutAclaEbook,
            @RequestParam(defaultValue = "false") boolean hasWccAudio,
            @RequestParam(defaultValue = "false") boolean hasWccBook,
            @RequestParam(defaultValue = "false") boolean hasWccEbook,
            @RequestParam(defaultValue = "false") boolean withoutWccAudio,
            @RequestParam(defaultValue = "false") boolean withoutWccBook,
            @RequestParam(defaultValue = "false") boolean withoutWccEbook,
            @RequestParam(defaultValue = "false") boolean hasMsuAudio,
            @RequestParam(defaultValue = "false") boolean hasMsuBook,
            @RequestParam(defaultValue = "false") boolean hasMsuEbook,
            @RequestParam(defaultValue = "false") boolean withoutMsuAudio,
            @RequestParam(defaultValue = "false") boolean withoutMsuBook,
            @RequestParam(defaultValue = "false") boolean withoutMsuEbook,
            @RequestParam(defaultValue = "false") boolean withPrices,
            @RequestParam(defaultValue = "false") boolean noPrices,
            @RequestParam(defaultValue = "false") boolean priceOlder,
            @RequestParam(defaultValue = "false") boolean lookupErrors,
            @RequestParam(required = false) String libraryCheckedOlder,
            @RequestParam(defaultValue = "90") int libraryCheckedOlderDays,
            @RequestParam(required = false) String libraryLookupError,
            @RequestParam(required = false) Integer freeTextSearchedOlderDays,
            @RequestParam(required = false) Integer descriptionMinChars,
            @RequestParam(required = false) Integer descriptionMaxChars,
            Principal principal) {
        if (negativeDescriptionBound(descriptionMinChars) || negativeDescriptionBound(descriptionMaxChars)) {
            return ResponseEntity.badRequest().body(
                    "descriptionMinChars and descriptionMaxChars must be zero or greater");
        }
        try {
            CatalogFilterService.BookCatalogFilter filter = new CatalogFilterService.BookCatalogFilter();
            filter.query = q == null ? "" : q;
            filter.labels = splitCsv(labels);
            filter.statuses = BookStatusFilter.parseFilterValues(status);
            filter.readingDifficulties = ReadingDifficulty.parseFilterValues(readingDifficulty);
            filter.bindings = parseBindings(binding);
            filter.itemTypes = com.muczynski.library.domain.ItemType.parseFilterValues(itemType);
            com.muczynski.library.domain.MusicLanguage.Filter languages =
                    com.muczynski.library.domain.MusicLanguage.parseFilter(language);
            filter.languages = languages.languages;
            filter.languageUnset = languages.unset;
            applyMassParts(filter, massPart);
            filter.favoriteLists = FavoriteListParams.split(favoriteLists);
            applyDesire(filter, desireToPurchase);
            filter.priceOlderDays = priceOlderDays;
            filter.freeText = freeText;
            filter.audio = audio;
            filter.mostRecent = mostRecent;
            filter.withoutGrokipedia = withoutGrokipedia;
            filter.withGrokipedia = withGrokipedia;
            filter.withoutGenres = withoutGenres;
            filter.withoutFreeTextUrls = withoutFreeTextUrls;
            filter.noEcclesiasticalApprovals = noEcclesiasticalApprovals;
            filter.noIncipit = noIncipit;
            filter.noExplicit = noExplicit;
            filter.withoutProperPlotOrDescription = withoutProperPlotOrDescription;
            filter.titleNotChicago = titleNotChicago;
            filter.authorNotCanonical = authorNotCanonical;
            filter.ydlAudio = hasYdlAudio;
            filter.ydlBook = hasYdlBook;
            filter.ydlEbook = hasYdlEbook;
            filter.emuAudio = hasEmuAudio;
            filter.emuBook = hasEmuBook;
            filter.emuEbook = hasEmuEbook;
            filter.aclaAudio = hasAclaAudio;
            filter.aclaBook = hasAclaBook;
            filter.aclaEbook = hasAclaEbook;
            filter.withoutYdlAudio = withoutYdlAudio;
            filter.withoutYdlBook = withoutYdlBook;
            filter.withoutYdlEbook = withoutYdlEbook;
            filter.withoutEmuAudio = withoutEmuAudio;
            filter.withoutEmuBook = withoutEmuBook;
            filter.withoutEmuEbook = withoutEmuEbook;
            filter.withoutAclaAudio = withoutAclaAudio;
            filter.withoutAclaBook = withoutAclaBook;
            filter.withoutAclaEbook = withoutAclaEbook;
            filter.wccAudio = hasWccAudio;
            filter.wccBook = hasWccBook;
            filter.wccEbook = hasWccEbook;
            filter.withoutWccAudio = withoutWccAudio;
            filter.withoutWccBook = withoutWccBook;
            filter.withoutWccEbook = withoutWccEbook;
            filter.msuAudio = hasMsuAudio;
            filter.msuBook = hasMsuBook;
            filter.msuEbook = hasMsuEbook;
            filter.withoutMsuAudio = withoutMsuAudio;
            filter.withoutMsuBook = withoutMsuBook;
            filter.withoutMsuEbook = withoutMsuEbook;
            filter.withPrices = withPrices;
            filter.noPrices = noPrices;
            filter.priceOlder = priceOlder;
            filter.lookupErrors = lookupErrors;
            filter.libraryCheckedOlder = libraryCheckedOlder;
            filter.libraryCheckedOlderDays = libraryCheckedOlderDays;
            filter.libraryLookupError = libraryLookupError;
            if (freeTextSearchedOlderDays != null && freeTextSearchedOlderDays > 0) {
                filter.freeTextSearchedOlderDays = freeTextSearchedOlderDays;
            }
            filter.descriptionMinChars = descriptionMinChars;
            filter.descriptionMaxChars = descriptionMaxChars;
            return ResponseEntity.ok(catalogFilterService.bookSummaries(filter, userId(principal), isLibrarian()));
        } catch (Exception e) {
            logger.warn("Failed to retrieve filtered book summaries: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PostMapping("/by-ids")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getBooksByIds(@RequestBody List<Long> ids) {
        if (ByIds.exceedsBatch(ids)) {
            logger.warn("Rejected /books/by-ids batch of {} ids; limit is {}", ids.size(), ByIds.MAX_BATCH);
            return ResponseEntity.badRequest().body("At most " + ByIds.MAX_BATCH + " book ids");
        }
        try {
            List<BookDto> books = bookService.getBooksByIds(ids, isLibrarian());
            return ResponseEntity.ok(books);
        } catch (Exception e) {
            logger.warn("Failed to retrieve books by IDs: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    /**
     * Active books for the checkout form. At most ten matches. A title, author,
     * or call number shorter than three characters is ignored, and the response
     * is empty when every field is shorter than that.
     */
    @GetMapping("/checkout-matches")
    @PreAuthorize("permitAll()")
    @Transactional(readOnly = true)
    public ResponseEntity<List<CheckoutMatchDto>> checkoutMatches(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) String locNumber) {
        return ResponseEntity.ok(checkoutMatchService.matches(title, author, locNumber));
    }

    @PostMapping("/suggest-loc")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    @Transactional(readOnly = true)
    public ResponseEntity<?> suggestLocNumber(@RequestBody Map<String, String> request) {
        try {
            String title = request.get("title");
            String author = request.get("author");

            if (title == null || title.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "Title is required"));
            }

            String suggestion = askGrok.suggestLocNumber(title, author);
            return ResponseEntity.ok(Map.of("suggestion", suggestion));
        } catch (GrokCreditsExhaustedException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to get LOC suggestion for title '{}': {}",
                    request.get("title"), e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Not {@code @Transactional}: Grok HTTP must not hold a pool connection, and
     * service catch-and-return must not leave a controller txn rollback-only (#361).
     */
    @PostMapping("/{id}/lookup-genres")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<GenreLookupResultDto> lookupGenresForBook(@PathVariable Long id) {
        logger.info("Looking up genres for book ID {}", id);
        GenreLookupResultDto result = bookService.lookupGenresForBook(id);
        return ResponseEntity.ok(result);
    }

    /** Not {@code @Transactional}: same isolation as {@link #lookupGenresForBook}. */
    @PostMapping("/lookup-genres-bulk")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<List<GenreLookupResultDto>> lookupGenresBulk(@RequestBody List<Long> bookIds) {
        logger.info("Looking up genres for {} books", bookIds.size());
        List<GenreLookupResultDto> results = bookService.lookupGenresForBooks(bookIds);
        return ResponseEntity.ok(results);
    }

    @PostMapping("/lookup-reading-difficulty-bulk")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    @Transactional
    public ResponseEntity<List<ReadingDifficultyLookupResultDto>> lookupReadingDifficultyBulk(
            @RequestBody List<Long> bookIds) {
        logger.info("Filling reading difficulty for {} books", bookIds.size());
        List<ReadingDifficultyLookupResultDto> results = bookService.lookupReadingDifficultyForBooks(bookIds);
        return ResponseEntity.ok(results);
    }

    /**
     * Appends one genre from the predefined list to every selected title.
     * Titles that already have that genre are left unchanged.
     */
    @PostMapping("/add-genre-bulk")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<AddGenreResultDto> addGenreBulk(@RequestBody AddGenreRequestDto request) {
        List<Long> bookIds = request == null ? null : request.getBookIds();
        String genre = request == null ? null : request.getGenre();
        logger.info("Adding genre {} to {} titles", genre, bookIds == null ? 0 : bookIds.size());
        return ResponseEntity.ok(bookService.addGenreToBooks(bookIds, genre));
    }

    /**
     * Rewrites selected books' titles into Chicago title case. A title that
     * already conforms is left unchanged. A title that would collide with
     * another book is reported and skipped.
     */
    @PostMapping("/normalize-titles-bulk")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<List<NameNormalizationResultDto>> normalizeTitlesBulk(@RequestBody List<Long> bookIds) {
        logger.info("Normalizing titles for {} books", bookIds == null ? 0 : bookIds.size());
        return ResponseEntity.ok(catalogNameNormalizationService.normalizeTitles(bookIds));
    }
}
