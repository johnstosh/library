/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;
import com.muczynski.library.exception.BookHasNoPhotosException;
import com.muczynski.library.exception.LibraryException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.BookLabels;
import com.muczynski.library.domain.BookLines;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.FeastMonthDayConverter;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.ItemType;
import com.muczynski.library.domain.Library;
import com.muczynski.library.domain.Photo;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.domain.RejectedMatches;
import com.muczynski.library.dto.AddGenreResultDto;
import com.muczynski.library.dto.BookDto;
import com.muczynski.library.dto.BookSummaryDto;
import com.muczynski.library.dto.BulkDeleteResultDto;
import com.muczynski.library.dto.GenreLookupResultDto;
import com.muczynski.library.dto.ReadingDifficultyLookupResultDto;
import com.muczynski.library.dto.SavedBookDto;
import com.muczynski.library.mapper.BookMapper;
import com.muczynski.library.mapper.BookMusicFields;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.BranchRepository;
import com.muczynski.library.repository.LoanRepository;
import com.muczynski.library.repository.PhotoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
public class BookService {

    private static final Logger logger = LoggerFactory.getLogger(BookService.class);

    /** Genre prompts keep this much of the description. The rest is not sent. */
    static final int GENRE_DESCRIPTION_LIMIT = 6000;

    /** Genre prompts keep this much of the plot. The author essay is not sent. */
    static final int GENRE_PLOT_LIMIT = 2000;

    private static final String CATALOG_SYSTEM_PROMPT = """
            You write Catholic library catalog cards. The prose fields are essays, not blurbs or jacket copy.
            Be frank, polite, and charitable. Do not hedge with a balanced viewpoint.
            Do not add any text outside the JSON object.""";

    private static final String CATALOG_FROM_PHOTOS_PROMPT = """
            Based on these book images, infer the book and author. The images may include the book cover, back cover, spine, table of contents, or other pages.
            Research details from a Catholic perspective. Be frank in your assessments, without providing a balanced view.
            Emphasize Catholic teachings, saints, and doctrine where applicable.
            If the content aligns with Catholic faith, praise it; if not, politely critique it with charity and wisdom.

            Provide details for the author:
            - name: the full name of the author. First name first and last name last.
            - dateOfBirth: birth date in YYYY-MM-DD format, or null if unknown
            - dateOfDeath: death date in YYYY-MM-DD format, or null if alive or unknown
            - religiousAffiliation: the author's religious affiliation; be frank if they were heretics or lapsed
            - birthCountry: the author's country of birth
            - nationality: the author's nationality, or nationalities
            - biographicalEssay: a frank Catholic biography highlighting virtues, public sins, and conversion. Write 2-4 paragraphs, about 200-400 words. Not a one-sentence blurb.

            For the book:
            - title: title of the book. If there's ambiguity, explain in plotEssay.
            - publicationYear: publication year, if known. If there's any uncertainty, leave null.
            - publisher: Name of the book's publisher, if known. If there's any ambiguity, leave null.
            - plotEssay: a frank Catholic summary and critique of the plot. Write 2-3 paragraphs. Not a jacket blurb.
            - relatedWorks: only include here other works by the same author. Important closely related works can be described in the detailedDescription.
            - detailedDescription: a detailed Catholic catalog essay. Write multiple paragraphs, about 400-800 words. Not a blurb.

            Respond only with a JSON object with this structure (no text before or after):
            {"author": {"name": string, "dateOfBirth": "YYYY-MM-DD or null", "dateOfDeath": "YYYY-MM-DD or null",
            "religiousAffiliation": string, "birthCountry": string, "nationality": string,
            "biographicalEssay": string},
            "book": {"title": string, "publicationYear": number or null, "publisher": string or null,
            "plotEssay": string, "relatedWorks": string, "detailedDescription": string}}""";

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private BookMapper bookMapper;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private BranchRepository branchRepository;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private PhotoRepository photoRepository;

    @Autowired
    private AskGrok askGrok;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate requiresNewTemplate() {
        if (transactionManager == null) {
            return null;
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private <T> T inNewTransaction(Supplier<T> work) {
        TransactionTemplate template = requiresNewTemplate();
        if (template == null) {
            return work.get();
        }
        return template.execute(status -> work.get());
    }

    @Transactional
    public BookDto createBook(BookDto bookDto) {
        Title book = bookMapper.toEntity(bookDto);

        // Set author - allow null for temporary books that will be enriched later
        if (bookDto.getAuthorId() != null) {
            book.setAuthor(authorRepository.findById(bookDto.getAuthorId())
                    .orElseThrow(() -> new LibraryException("Author not found: " + bookDto.getAuthorId())));
        } else {
            book.setAuthor(null);
        }

        // Set library - required field
        if (bookDto.getLibraryId() == null) {
            throw new LibraryException("Library ID is required");
        }
        book.setLibrary(branchRepository.findById(bookDto.getLibraryId())
                .orElseThrow(() -> new LibraryException("Library not found: " + bookDto.getLibraryId())));

        book.setAlternateTitles(com.muczynski.library.domain.BookTitles.normalize(
                bookDto.getTitle(), bookDto.getAlternateTitles()));

        // Ensure title uniqueness
        book.setTitle(ensureUniqueTitle(book.getTitle(), null));

        // Set lastModified to current time
        book.setLastModified(LocalDateTime.now(ZoneOffset.UTC));

        Title savedBook = bookRepository.save(book);
        return bookMapper.toDto(savedBook);
    }

    /**
     * Find or create a book by title and author name.
     * @param title Book title
     * @param authorName Author name (null for books without author)
     * @param library Library to assign if creating
     * @return The existing or newly created book
     */
    public Title findOrCreateBook(String title, String authorName, Library library) {
        List<Title> existing;
        if (authorName != null) {
            existing = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(title, authorName);
        } else {
            existing = bookRepository.findAllByTitleAndAuthorIsNullOrderByIdAsc(title);
        }
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        Title book = new Title();
        book.setTitle(title);
        if (authorName != null) {
            List<Author> authors = authorRepository.findAllByNameOrderByIdAsc(authorName);
            if (!authors.isEmpty()) {
                book.setAuthor(authors.get(0));
            }
        }
        book.setLibrary(library);
        book.setLastModified(LocalDateTime.now(ZoneOffset.UTC));
        return bookRepository.save(book);
    }

    @Transactional(readOnly = true)
    public List<BookDto> getAllBooks(boolean includeRequested) {
        return includeRequested ? getAllBooks() : getAllBooks().stream()
                .filter(book -> !BookStatus.REQUESTED.equals(book.getStatus()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookDto> getAllBooks() {
        return bookRepository.findAll().stream()
                .map(bookMapper::toDto)
                .sorted(Comparator.comparing(BookDto::getDateAddedToLibrary,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksWithoutLocNumber(boolean includeRequested) {
        return includeRequested ? getBooksWithoutLocNumber() : getBooksWithoutLocNumber().stream()
                .filter(book -> !BookStatus.REQUESTED.equals(book.getStatus()))
                .collect(Collectors.toList());
    }

    /** Print ACTIVE books missing a LOC call number. Excludes electronic resources and non-ACTIVE statuses (lost, withdrawn, on-order, requested). See #337. */
    @Transactional(readOnly = true)
    public List<BookDto> getBooksWithoutLocNumber() {
        return bookRepository.findBooksWithoutLocNumber().stream()
                .map(bookMapper::toDto)
                .sorted(Comparator.comparing(BookDto::getDateAddedToLibrary,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    /**
     * Get books from most recent 2 days OR with temporary titles (date-pattern titles).
     * Uses efficient projection query - no N+1 queries.
     * Temporary titles match pattern: YYYY-M-D or YYYY-MM-DD at start of title.
     *
     * @return List of SavedBookDto with all fields needed by both Books page and Books from Feed page
     */
    public List<SavedBookDto> getBooksFromMostRecentDay() {
        return bookRepository.findSavedBooksWithProjection().stream()
                .map(projection -> SavedBookDto.builder()
                        .id(projection.getId())
                        .title(projection.getTitle())
                        .authorId(projection.getAuthorId())
                        .author(projection.getAuthorName())
                        .library(projection.getLibraryName())
                        .photoCount(projection.getPhotoCount())
                        .needsProcessing(isTemporaryTitle(projection.getTitle()))
                        .locNumber(projection.getLocNumber())
                        .status(projection.getStatus())
                        .grokipediaUrl(projection.getGrokipediaUrl())
                        .build())
                .collect(Collectors.toList());
    }

    /**
     * Check if a title is a temporary title (starts with date pattern YYYY-M-D or YYYY-MM-DD).
     */
    public static boolean isTemporaryTitle(String title) {
        if (title == null || title.isEmpty()) {
            return false;
        }
        return title.matches("^\\d{4}-\\d{1,2}-\\d{1,2}.*");
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksWithoutGrokipediaUrl(boolean includeRequested) {
        return includeRequested ? getBooksWithoutGrokipediaUrl() : getBooksWithoutGrokipediaUrl().stream()
                .filter(book -> !BookStatus.REQUESTED.equals(book.getStatus()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksWithoutGrokipediaUrl() {
        return bookRepository.findBooksWithoutGrokipediaUrl().stream()
                .map(bookMapper::toDto)
                .sorted(Comparator.comparing(BookDto::getDateAddedToLibrary,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BookDto getBookById(Long id) {
        return bookRepository.findById(id)
                .map(bookMapper::toDto)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksByAuthorId(Long authorId, boolean includeRequested) {
        return includeRequested ? getBooksByAuthorId(authorId) : getBooksByAuthorId(authorId).stream()
                .filter(book -> !BookStatus.REQUESTED.equals(book.getStatus()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksByAuthorId(Long authorId) {
        return bookRepository.findByAuthorIdOrderByTitleAsc(authorId).stream()
                .map(bookMapper::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public BookDto updateBook(Long id, BookDto bookDto) {
        Title book = bookRepository.findById(id).orElseThrow(() -> new LibraryException("Title not found: " + id));
        book.setTitle(ensureUniqueTitle(bookDto.getTitle(), id));
        book.setAlternateTitles(com.muczynski.library.domain.BookTitles.normalize(
                bookDto.getTitle(), bookDto.getAlternateTitles()));
        book.setPublicationYear(bookDto.getPublicationYear());
        book.setPublisher(bookDto.getPublisher());
        book.setPlotEssay(bookDto.getPlotSummary());
        book.setIncipit(BookLines.verbatim(bookDto.getIncipit()));
        book.setFirstLineLocation(BookLines.verbatim(bookDto.getFirstLineLocation()));
        book.setExplicit(BookLines.verbatim(bookDto.getExplicit()));
        book.setRelatedWorks(bookDto.getRelatedWorks());
        book.setRelatedFeastDay(bookDto.getRelatedFeastDay());
        book.setRelatedFeastDayExplanation(FeastMonthDayConverter.explanationOrNull(bookDto.getRelatedFeastDayExplanation()));
        book.setMainCharacterSex(bookDto.getMainCharacterSex());
        book.setDetailedDescription(bookDto.getDetailedDescription());
        book.setGrokipediaUrl(bookDto.getGrokipediaUrl());
        book.setInvalidGrokipediaUrls(RejectedMatches.acceptEditedUrls(
                bookDto.getInvalidGrokipediaUrls(), book.getInvalidGrokipediaUrls(), CurrentActor.username()));
        book.setFreeTextUrl(bookDto.getFreeTextUrl());
        book.setInvalidFreeTextUrls(RejectedMatches.acceptEditedUrls(
                bookDto.getInvalidFreeTextUrls(), book.getInvalidFreeTextUrls(), CurrentActor.username()));
        book.setInvalidFreeAudioUrls(RejectedMatches.acceptEditedUrls(
                bookDto.getInvalidFreeAudioUrls(), book.getInvalidFreeAudioUrls(), CurrentActor.username()));
        book.setInvalidHoldings(RejectedMatches.acceptEditedHoldings(
                bookDto.getInvalidHoldings(), book.getInvalidHoldings(), CurrentActor.username()));
        // Preserve dateAddedToLibrary if not provided in DTO (don't overwrite with null)
        if (bookDto.getDateAddedToLibrary() != null) {
            book.setDateAddedToLibrary(bookDto.getDateAddedToLibrary());
        }
        if (bookDto.getStatus() != null) {
            book.setStatus(bookDto.getStatus());
        }
        book.setLocNumber(bookDto.getLocNumber());
        book.setElectronicResource(bookDto.getElectronicResource());
        book.setStatusReason(bookDto.getStatusReason());
        // False is a real edit. Null means the caller did not send the flag.
        // Last-checked times, freeTextLastSearched, and lookup errors stay as the lookup services wrote them.
        copyAvailability(bookDto.getYdlAudioAvailable(), book::setYdlAudioAvailable);
        copyAvailability(bookDto.getYdlPaperAvailable(), book::setYdlPaperAvailable);
        copyAvailability(bookDto.getYdlEbookAvailable(), book::setYdlEbookAvailable);
        copyAvailability(bookDto.getEmuAudioAvailable(), book::setEmuAudioAvailable);
        copyAvailability(bookDto.getEmuPaperAvailable(), book::setEmuPaperAvailable);
        copyAvailability(bookDto.getEmuEbookAvailable(), book::setEmuEbookAvailable);
        copyAvailability(bookDto.getAclaAudioAvailable(), book::setAclaAudioAvailable);
        copyAvailability(bookDto.getAclaPaperAvailable(), book::setAclaPaperAvailable);
        copyAvailability(bookDto.getAclaEbookAvailable(), book::setAclaEbookAvailable);
        copyAvailability(bookDto.getWccAudioAvailable(), book::setWccAudioAvailable);
        copyAvailability(bookDto.getWccPaperAvailable(), book::setWccPaperAvailable);
        copyAvailability(bookDto.getWccEbookAvailable(), book::setWccEbookAvailable);
        copyAvailability(bookDto.getMsuAudioAvailable(), book::setMsuAudioAvailable);
        copyAvailability(bookDto.getMsuPaperAvailable(), book::setMsuPaperAvailable);
        copyAvailability(bookDto.getMsuEbookAvailable(), book::setMsuEbookAvailable);
        book.setReadingDifficulty(bookDto.getReadingDifficulty() != null ? bookDto.getReadingDifficulty() : ReadingDifficulty.UNSET);
        book.setBinding(bookDto.getBinding() != null ? bookDto.getBinding() : BookCoverType.UNKNOWN);
        BookMusicFields.apply(book, bookDto);
        book.setDesireToPurchase(bookDto.getDesireToPurchase());
        if (bookDto.getAuthorId() != null) {
            book.setAuthor(authorRepository.findById(bookDto.getAuthorId()).orElseThrow(() -> new LibraryException("Author not found: " + bookDto.getAuthorId())));
        } else if (bookDto.getItemType() == ItemType.MUSIC) {
            book.setAuthor(null);
        }
        if (bookDto.getLibraryId() != null) {
            book.setLibrary(branchRepository.findById(bookDto.getLibraryId()).orElseThrow(() -> new LibraryException("Library not found: " + bookDto.getLibraryId())));
        }
        // Update tags list - normalize to lowercase with only allowed characters
        if (bookDto.getTagsList() != null) {
            book.setTagsList(bookDto.getTagsList().stream()
                    .filter(tag -> tag != null && !tag.isBlank())
                    .map(tag -> tag.toLowerCase().replaceAll("[^a-z0-9-]", ""))
                    .filter(tag -> !tag.isEmpty())
                    .distinct()
                    .collect(Collectors.toList()));
        } else {
            book.setTagsList(new ArrayList<>());
        }
        // Update lastModified to current time
        book.setLastModified(LocalDateTime.now(ZoneOffset.UTC));
        Title savedBook = bookRepository.save(book);
        return bookMapper.toDto(savedBook);
    }

    private static void copyAvailability(Boolean value, Consumer<Boolean> setter) {
        if (value != null) {
            setter.accept(value);
        }
    }

    @Transactional
    public void deleteBook(Long id) {
        if (!bookRepository.existsById(id)) {
            throw new LibraryException("Title not found: " + id);
        }
        long loanCount = loanRepository.countByBookId(id);
        if (loanCount > 0) {
            throw new LibraryException("Cannot delete title because it is currently checked out with " + loanCount + " loan(s).");
        }
        bookRepository.deleteById(id);
    }

    /**
     * Delete multiple books with partial success handling.
     * Books that can be deleted are deleted; books with active loans are skipped.
     * Returns a result DTO with counts and error details for failed deletions.
     */
    @Transactional
    public BulkDeleteResultDto deleteBulkBooks(List<Long> bookIds) {
        List<Long> deletedIds = new ArrayList<>();
        List<BulkDeleteResultDto.BulkDeleteFailureDto> failures = new ArrayList<>();

        for (Long id : bookIds) {
            try {
                deleteBook(id);
                deletedIds.add(id);
            } catch (LibraryException e) {
                // Get book title for error message
                String title = bookRepository.findById(id)
                        .map(Title::getTitle)
                        .orElse("Unknown");
                failures.add(BulkDeleteResultDto.BulkDeleteFailureDto.builder()
                        .id(id)
                        .title(title)
                        .errorMessage(e.getMessage())
                        .build());
            }
        }

        return BulkDeleteResultDto.builder()
                .deletedCount(deletedIds.size())
                .failedCount(failures.size())
                .deletedIds(deletedIds)
                .failures(failures)
                .build();
    }

    @Transactional
    public BookDto cloneBook(Long id) {
        Title original = bookRepository.findById(id)
                .orElseThrow(() -> new LibraryException("Title not found: " + id));

        // Generate unique title — since the original exists, this naturally produces ", c. 2"
        String newTitle = ensureUniqueTitle(original.getTitle(), null);

        // Create new book with same data but new title
        Title clone = new Title();
        clone.setTitle(newTitle);
        clone.setPublicationYear(original.getPublicationYear());
        clone.setPublisher(original.getPublisher());
        clone.setPlotEssay(original.getPlotEssay());
        clone.setIncipit(original.getIncipit());
        clone.setFirstLineLocation(original.getFirstLineLocation());
        clone.setExplicit(original.getExplicit());
        clone.setRelatedWorks(original.getRelatedWorks());
        clone.setRelatedFeastDay(original.getRelatedFeastDay());
        clone.setRelatedFeastDayExplanation(original.getRelatedFeastDayExplanation());
        clone.setMainCharacterSex(original.getMainCharacterSex());
        clone.setDetailedDescription(original.getDetailedDescription());
        clone.setDateAddedToLibrary(LocalDateTime.now(ZoneOffset.UTC));
        clone.setLastModified(LocalDateTime.now(ZoneOffset.UTC));
        clone.setStatus(original.getStatus());
        clone.setLocNumber(original.getLocNumber());
        clone.setStatusReason(original.getStatusReason());
        clone.setReadingDifficulty(original.getReadingDifficulty());
        clone.setBinding(original.getBinding());
        BookMusicFields.copyEntity(original, clone);
        clone.setDesireToPurchase(original.getDesireToPurchase());
        clone.setAuthor(original.getAuthor());
        clone.setLibrary(original.getLibrary());

        Title savedClone = bookRepository.save(clone);
        logger.info("Cloned book ID {} to new book ID {} with title '{}'", id, savedClone.getId(), newTitle);
        return bookMapper.toDto(savedClone);
    }

    /**
     * The two titles a Duplicate Titles fix will write after the save-title
     * copy-number rule has skipped numbers the catalog already uses.
     */
    public record FixCopyTitles(String leftTitle, String rightTitle) {
    }

    /**
     * Ensure a book title is unique by appending ", c. N" suffix if needed.
     * Strips any existing ", c. N" suffix to get the base title, then finds the
     * next available copy number.
     *
     * @param desiredTitle The desired title
     * @param excludeBookId Book ID to exclude from conflict check (for updates), or null for creates
     * @return A unique title, either the original or with ", c. N" appended
     */
    public String ensureUniqueTitle(String desiredTitle, Long excludeBookId) {
        return ensureUniqueTitle(desiredTitle, excludeBookId, null, List.of());
    }

    /**
     * Same rule as {@link #ensureUniqueTitle(String, Long)} for a Duplicate Titles
     * fix. Both books in the pair are ignored as the current holder. Titles already
     * reserved for the other book in this fix count as taken, so the two books do
     * not receive the same next copy number. When {@code ", c. 2"}, {@code ", c. 3"},
     * and {@code ", c. 4"} already exist, the next title is {@code ", c. 5"}.
     */
    public FixCopyTitles allocateFixTitles(String leftDesired, long leftId, String rightDesired, long rightId) {
        List<String> reserved = new ArrayList<>();
        String left = ensureUniqueTitle(leftDesired, leftId, rightId, reserved);
        if (left != null && !left.isBlank()) {
            reserved.add(left);
        }
        String right = ensureUniqueTitle(rightDesired, rightId, leftId, reserved);
        return new FixCopyTitles(left, right);
    }

    private String ensureUniqueTitle(String desiredTitle, Long excludeBookId, Long alsoExcludeBookId,
                                      Collection<String> reservedTitles) {
        if (desiredTitle == null || desiredTitle.isBlank()) {
            return desiredTitle;
        }
        List<String> reserved = new ArrayList<>();
        if (reservedTitles != null) {
            for (String title : reservedTitles) {
                if (title != null && !title.isBlank()) {
                    reserved.add(title);
                }
            }
        }
        String candidate = desiredTitle;
        for (int attempt = 0; attempt < 40; attempt++) {
            if (!titleTaken(candidate, excludeBookId, alsoExcludeBookId, reserved)) {
                return candidate;
            }
            String baseTitle = Title.stripCopySuffix(candidate);
            if (baseTitle == null || baseTitle.isBlank()) {
                baseTitle = candidate;
            }
            candidate = baseTitle + ", c. " + (maxCopyNumber(baseTitle, reserved) + 1);
        }
        String baseTitle = Title.stripCopySuffix(desiredTitle);
        throw new LibraryException("Could not find a free copy number for \"" + baseTitle + "\".");
    }

    private boolean titleTaken(String title, Long excludeBookId, Long alsoExcludeBookId, List<String> reserved) {
        for (String reservedTitle : reserved) {
            if (title.equals(reservedTitle)) {
                return true;
            }
        }
        if (!bookRepository.existsByTitle(title)) {
            return false;
        }
        if (excludeBookId != null && !bookRepository.existsByTitleAndIdNot(title, excludeBookId)) {
            return false;
        }
        if (alsoExcludeBookId != null && !bookRepository.existsByTitleAndIdNot(title, alsoExcludeBookId)) {
            return false;
        }
        return true;
    }

    private int maxCopyNumber(String baseTitle, List<String> reserved) {
        List<String> existingTitles = new ArrayList<>(
                bookRepository.findTitlesByBasePattern(baseTitle, baseTitle + ", c. %"));
        existingTitles.addAll(reserved);
        int maxCopyNumber = 0;
        Pattern numberedPattern = Pattern.compile(
                "^" + Pattern.quote(baseTitle) + ",\\s*c\\.\\s*(\\d+)$");
        for (String title : existingTitles) {
            if (title == null) {
                continue;
            }
            if (title.equals(baseTitle)) {
                maxCopyNumber = Math.max(maxCopyNumber, 1);
            }
            Matcher matcher = numberedPattern.matcher(title);
            if (matcher.matches()) {
                maxCopyNumber = Math.max(maxCopyNumber, Integer.parseInt(matcher.group(1)));
            }
        }
        return maxCopyNumber;
    }

    private Map<String, Object> extractJsonFromResponse(String response) {
        // Trim whitespace from the entire response first
        String trimmedResponse = response.trim();

        // Find the start of the JSON
        int startIndex = trimmedResponse.indexOf('{');
        if (startIndex == -1) {
            logger.debug("No opening brace found in AI response: {}", trimmedResponse);
            throw new LibraryException("No valid JSON found in response - no opening brace");
        }

        // Find the end by balancing braces
        int braceCount = 0;
        int endIndex = -1;
        for (int i = startIndex; i < trimmedResponse.length(); i++) {
            char c = trimmedResponse.charAt(i);
            if (c == '{') {
                braceCount++;
            } else if (c == '}') {
                braceCount--;
                if (braceCount == 0) {
                    endIndex = i;
                    break;
                }
            }
        }

        if (endIndex == -1) {
            logger.debug("No closing brace found in AI response: {}", trimmedResponse);
            throw new LibraryException("No valid JSON found in response - unbalanced braces");
        }

        String jsonSubstring = trimmedResponse.substring(startIndex, endIndex + 1);
        String beforeJson = trimmedResponse.substring(0, startIndex).trim();
        String afterJson = trimmedResponse.substring(endIndex + 1).trim();

        if (!beforeJson.isEmpty() && !isAllWhitespace(beforeJson)) {
            logger.warn("Extraneous text before JSON: '{}'", beforeJson);
        }
        if (!afterJson.isEmpty() && !isAllWhitespace(afterJson)) {
            logger.warn("Extraneous text after JSON: '{}'", afterJson);
        }

        try {
            return objectMapper.readValue(jsonSubstring, Map.class);
        } catch (Exception e) {
            logger.debug("Full AI response that failed to parse: {}", trimmedResponse, e);
            logger.debug("Failed to parse JSON from AI response substring: {}", jsonSubstring, e);
            throw new LibraryException("Failed to parse JSON from response: " + e.getMessage(), e);
        }
    }

    private boolean isAllWhitespace(String str) {
        return str.trim().isEmpty();
    }

    /** First non-blank string among JSON keys, skipping the literal "null". */
    private static String firstNonBlankString(Map<String, Object> map, String... keys) {
        if (map == null) {
            return null;
        }
        for (String key : keys) {
            Object value = map.get(key);
            if (value instanceof String) {
                String trimmed = ((String) value).trim();
                if (!trimmed.isEmpty() && !"null".equals(trimmed)) {
                    return trimmed;
                }
            }
        }
        return null;
    }

    /**
     * Book from Image: catalog the book from all of its photos with Grok.
     * Uses {@link Propagation#NOT_SUPPORTED}: photos are read and results applied in short
     * REQUIRES_NEW transactions, so the minutes-long xAI call never holds a DB connection.
     * Safe to call from a background Grok job thread.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BookDto generateTempBook(Long id) {
        return catalogFromPhotos(id, false);
    }

    /** Same as {@link #generateTempBook} but sends only the first photo to Grok. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BookDto generateBookFromFirstPhoto(Long id) {
        return catalogFromPhotos(id, true);
    }

    /** Book DTO plus photo bytes read in a short transaction before the Grok call. */
    private record PhotoCatalogPrep(BookDto dto, List<Map<String, Object>> photoDataList) {
    }

    /** An image downloaded (outside any transaction) for attaching to an author or book. */
    private record DownloadedImage(byte[] bytes, String contentType) {
    }

    private BookDto catalogFromPhotos(Long id, boolean firstPhotoOnly) {
        PhotoCatalogPrep prep = inNewTransaction(() -> {
            BookDto dto = getBookById(id);
            if (dto == null) {
                throw new LibraryException("Title not found: " + id);
            }

            // No photos: nothing to read. Leave the book exactly as it is (never invent a
            // placeholder title or random author on an existing book).
            List<Photo> photos = photoRepository.findByBookIdOrderByPhotoOrder(id);
            if (photos.isEmpty()) {
                throw new BookHasNoPhotosException(firstPhotoOnly
                        ? BookHasNoPhotosException.BOOK_FROM_FIRST_PHOTO_MESSAGE
                        : BookHasNoPhotosException.BOOK_FROM_IMAGE_MESSAGE);
            }
            if (firstPhotoOnly) {
                photos = photos.subList(0, 1);
            }

            // Read the image bytes while the transaction is open (the image column is a LOB).
            List<Map<String, Object>> photoDataList = new ArrayList<>();
            for (Photo photo : photos) {
                Map<String, Object> photoData = new HashMap<>();
                photoData.put("imageBytes", photo.getImage());
                photoData.put("contentType", photo.getContentType());
                photoDataList.add(photoData);
            }
            return new PhotoCatalogPrep(dto, photoDataList);
        });

        // HTTP outside any DB transaction — must not hold a pool connection.
        Map<String, Object> jsonData = askCatalogFromPhotos(id, prep.photoDataList(), firstPhotoOnly);
        DownloadedImage authorImage = downloadImage(authorImageUrl(jsonData));
        DownloadedImage coverImage = downloadImage(coverImageUrl(jsonData));

        return inNewTransaction(() -> applyPhotoCatalog(id, prep.dto(), jsonData, authorImage, coverImage));
    }

    /**
     * Ask Grok to catalog the photos, retrying when the reply JSON is cut off (unbalanced braces).
     * Any other failure (e.g. out of credits) is thrown at once and the book is left unchanged.
     */
    private Map<String, Object> askCatalogFromPhotos(Long id, List<Map<String, Object>> photoDataList,
                                                     boolean firstPhotoOnly) {
        int maxRetries = 3;
        for (int retry = 0; ; retry++) {
            try {
                String response = askGrok.analyzePhotos(photoDataList, CATALOG_FROM_PHOTOS_PROMPT,
                        AskGrok.MODEL_GROK_FLAGSHIP, CATALOG_SYSTEM_PROMPT);
                return extractJsonFromResponse(response);
            } catch (RuntimeException e) {
                boolean truncated = e.getMessage() != null && e.getMessage().contains("unbalanced braces");
                if (!truncated || retry >= maxRetries - 1) {
                    throw e;
                }
                logger.warn("Incomplete AI response detected (unbalanced braces), retrying {}/{} for book ID {} using {}",
                        retry + 1, maxRetries, id,
                        firstPhotoOnly ? "first photo only" : photoDataList.size() + " photos");
                try {
                    Thread.sleep(2000); // 2 seconds delay
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new LibraryException("Retry interrupted", ie);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static String authorImageUrl(Map<String, Object> jsonData) {
        Map<String, Object> authorMap = (Map<String, Object>) jsonData.get("author");
        if (authorMap == null) {
            return null;
        }
        String authorName = (String) authorMap.get("name");
        if (authorName == null || authorName.trim().isEmpty()) {
            return null;
        }
        return (String) authorMap.get("imageUrl");
    }

    @SuppressWarnings("unchecked")
    private static String coverImageUrl(Map<String, Object> jsonData) {
        Map<String, Object> bookMap = (Map<String, Object>) jsonData.get("book");
        return bookMap == null ? null : (String) bookMap.get("coverImageUrl");
    }

    /** Best-effort image download; returns null on any failure. Runs outside any transaction. */
    private DownloadedImage downloadImage(String url) {
        if (url == null || url.trim().isEmpty()) {
            return null;
        }
        try {
            ResponseEntity<byte[]> imageResp = restTemplate.getForEntity(url, byte[].class);
            if (imageResp.getStatusCode().is2xxSuccessful() && imageResp.getBody() != null && imageResp.getBody().length > 0) {
                String ct = imageResp.getHeaders().getContentType() != null ?
                        imageResp.getHeaders().getContentType().toString() : MediaType.IMAGE_JPEG_VALUE;
                return new DownloadedImage(imageResp.getBody(), ct);
            }
        } catch (Exception e) {
            logger.warn("Failed to download image from URL {}: {}", url, e.getMessage(), e);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private BookDto applyPhotoCatalog(Long id, BookDto dto, Map<String, Object> jsonData,
                                      DownloadedImage authorImage, DownloadedImage coverImage) {
        dto.setStatus(BookStatus.ACTIVE);
        if (dto.getDateAddedToLibrary() == null) {
            dto.setDateAddedToLibrary(LocalDateTime.now(ZoneOffset.UTC));
        }

        Map<String, Object> authorMap = (Map<String, Object>) jsonData.get("author");
        if (authorMap != null) {
            String authorName = (String) authorMap.get("name");
            if (authorName != null && !authorName.trim().isEmpty()) {
                authorName = authorName.trim();

                List<Author> existingAuthors = authorRepository.findAllByNameOrderByIdAsc(authorName);

                Author authorEntity;
                if (!existingAuthors.isEmpty()) {
                    // Update existing author with new details
                    authorEntity = existingAuthors.get(0);
                } else {
                    authorEntity = new Author();
                    authorEntity.setName(authorName);
                }
                String dobStr = (String) authorMap.get("dateOfBirth");
                authorEntity.setDateOfBirth(dobStr != null && !dobStr.isEmpty() ? LocalDate.parse(dobStr) : null);

                String dodStr = (String) authorMap.get("dateOfDeath");
                authorEntity.setDateOfDeath(dodStr != null && !dodStr.isEmpty() ? LocalDate.parse(dodStr) : null);

                String religiousAffiliation = (String) authorMap.get("religiousAffiliation");
                authorEntity.setReligiousAffiliation(religiousAffiliation != null ? religiousAffiliation.trim() : "AI-generated");

                String birthCountry = (String) authorMap.get("birthCountry");
                authorEntity.setBirthCountry(birthCountry != null ? birthCountry.trim() : null);

                String nationality = (String) authorMap.get("nationality");
                authorEntity.setNationality(nationality != null ? nationality.trim() : null);

                String briefBiography = firstNonBlankString(authorMap, "biographicalEssay", "briefBiography");
                authorEntity.setBiographicalEssay(briefBiography);

                authorEntity = authorRepository.save(authorEntity);

                Long authorId = authorEntity.getId();
                dto.setAuthorId(authorId);

                if (authorImage != null) {
                    try {
                        Photo authorPhoto = new Photo();
                        authorPhoto.setAuthor(authorEntity);
                        authorPhoto.setImage(authorImage.bytes());
                        authorPhoto.setContentType(authorImage.contentType());

                        List<Photo> existingAuthorPhotos = photoRepository.findByAuthorId(authorId);
                        int maxOrder = existingAuthorPhotos.stream().mapToInt(Photo::getPhotoOrder).max().orElse(-1);
                        authorPhoto.setPhotoOrder(maxOrder + 1);
                        photoRepository.save(authorPhoto);

                        logger.debug("Added author image for author ID {}", authorId);
                    } catch (Exception e) {
                        logger.warn("Failed to add author image for author ID {}: {}", authorId, e.getMessage(), e);
                    }
                }
            }
        }

        Map<String, Object> bookMap = (Map<String, Object>) jsonData.get("book");
        if (bookMap != null) {
            String title = (String) bookMap.get("title");
            if (title != null && !title.trim().isEmpty()) {
                dto.setTitle(title.trim());
            }

            Number yearNum = (Number) bookMap.get("publicationYear");
            if (yearNum != null) {
                dto.setPublicationYear(yearNum.intValue());
            }

            String publisher = (String) bookMap.get("publisher");
            if (publisher != null && !publisher.trim().isEmpty()) {
                dto.setPublisher(publisher.trim());
            }

            String locNumber = (String) bookMap.get("locNumber");
            if (locNumber != null && !locNumber.trim().isEmpty()) {
                dto.setLocNumber(locNumber.trim());
            }

            String plotSummary = firstNonBlankString(bookMap, "plotEssay", "plotSummary");
            if (plotSummary != null) {
                dto.setPlotSummary(plotSummary);
            }

            String relatedWorks = (String) bookMap.get("relatedWorks");
            if (relatedWorks != null && !relatedWorks.trim().isEmpty()) {
                dto.setRelatedWorks(relatedWorks.trim());
            }

            String detailedDescription = (String) bookMap.get("detailedDescription");
            if (detailedDescription != null && !detailedDescription.trim().isEmpty()) {
                dto.setDetailedDescription(detailedDescription.trim());
            }

            if (coverImage != null) {
                try {
                    Title book = bookRepository.findById(id).orElseThrow(() -> new LibraryException("Title not found: " + id));
                    Photo coverPhoto = new Photo();
                    coverPhoto.setBook(book);
                    coverPhoto.setImage(coverImage.bytes());
                    coverPhoto.setContentType(coverImage.contentType());

                    List<Photo> existingPhotos = photoRepository.findByBookIdOrderByPhotoOrder(id);
                    for (int i = 0; i < existingPhotos.size(); i++) {
                        existingPhotos.get(i).setPhotoOrder(i + 1);
                    }
                    coverPhoto.setPhotoOrder(0);
                    existingPhotos.add(0, coverPhoto);
                    photoRepository.saveAll(existingPhotos);

                    logger.debug("Added book cover image for book ID {}", id);
                } catch (Exception e) {
                    logger.warn("Failed to add book cover image for book ID {}: {}", id, e.getMessage(), e);
                }
            }
        }

        if (dto.getLibraryId() == null) {
            List<Library> branches = branchRepository.findAll();
            if (!branches.isEmpty()) {
                dto.setLibraryId(branches.get(0).getId());
            }
        }

        return updateBook(id, dto);
    }

    /**
     * Extract title and author from the book's first photo using AI and return them
     * as a preview DTO for the edit form. Does not persist the book; the user must
     * save via the normal update path. A new Author may be created if the extracted
     * name is not already in the catalog.
     * Uses {@link Propagation#NOT_SUPPORTED} so the xAI call holds no DB connection.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BookDto getTitleAuthorFromPhoto(Long id) {
        PhotoCatalogPrep prep = inNewTransaction(() -> {
            BookDto dto = getBookById(id);
            if (dto == null) {
                throw new LibraryException("Title not found: " + id);
            }

            List<Photo> photos = photoRepository.findByBookIdOrderByPhotoOrder(id);
            if (photos.isEmpty()) {
                throw new BookHasNoPhotosException(BookHasNoPhotosException.TITLE_AUTHOR_FROM_PHOTO_MESSAGE);
            }
            Photo photo = photos.get(0);
            Map<String, Object> photoData = new HashMap<>();
            photoData.put("imageBytes", photo.getImage());
            photoData.put("contentType", photo.getContentType());
            return new PhotoCatalogPrep(dto, List.of(photoData));
        });

        String question = """
            Based on this book cover image, identify only the book title and author name.

            Respond only with a JSON object in this exact format:
            {"title": "[book title]", "authorName": "[author full name, first name first]"}

            Do not include any other text before or after the JSON.""";

        Map<String, Object> photoData = prep.photoDataList().get(0);
        // HTTP outside any DB transaction — must not hold a pool connection.
        String response = askGrok.analyzePhoto((byte[]) photoData.get("imageBytes"),
                (String) photoData.get("contentType"), question, AskGrok.MODEL_GROK_FLAGSHIP);
        Map<String, Object> jsonData = extractJsonFromResponse(response);

        BookDto dto = prep.dto();
        String title = (String) jsonData.get("title");
        if (title != null && !title.trim().isEmpty()) {
            dto.setTitle(title.trim());
        }

        String authorName = (String) jsonData.get("authorName");
        if (authorName != null && !authorName.trim().isEmpty()) {
            String trimmedAuthorName = authorName.trim();
            Author authorEntity = inNewTransaction(() -> {
                List<Author> existingAuthors = authorRepository.findAllByNameOrderByIdAsc(trimmedAuthorName);
                if (!existingAuthors.isEmpty()) {
                    return existingAuthors.get(0);
                }
                Author created = new Author();
                created.setName(trimmedAuthorName);
                return authorRepository.save(created);
            });
            dto.setAuthorId(authorEntity.getId());
            dto.setAuthor(authorEntity.getName());
        }

        return dto;
    }

    /**
     * Research catalog metadata from title and author via Grok, then persist.
     * Uses {@link Propagation#NOT_SUPPORTED} so the xAI HTTP call does not hold a
     * Hikari connection (pool size 3). DB work runs in short REQUIRES_NEW txns.
     * Catching failures is safe because there is no ambient transaction to poison.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BookDto getBookFromTitleAuthor(Long id, String title, String authorName) {
        BookDto dto = inNewTransaction(() -> {
            BookDto existing = getBookById(id);
            if (existing == null) {
                throw new LibraryException("Title not found: " + id);
            }
            return existing;
        });

        if (title == null || title.trim().isEmpty()) {
            throw new LibraryException("Title is required");
        }

        String authorPart = (authorName != null && !authorName.trim().isEmpty())
            ? "by author \"" + authorName.trim() + "\""
            : "(author unknown)";

        String question = String.format("""
            Research the book titled "%s" %s. Provide a card catalog entry from a Catholic perspective.
            Be frank in your assessments, without providing a balanced view. Emphasize Catholic teachings,
            saints, and doctrine where applicable.

            Provide details for the author:
            - name: the full name of the author. First name first and last name last.
            - dateOfBirth: birth date in YYYY-MM-DD format, or null if unknown
            - dateOfDeath: death date in YYYY-MM-DD format, or null if alive or unknown
            - religiousAffiliation: the author's religious affiliation; be frank if they were heretics or lapsed
            - birthCountry: the author's country of birth
            - nationality: the author's nationality, or nationalities
            - biographicalEssay: a frank Catholic biography highlighting virtues, public sins, and conversion. Write 2-4 paragraphs, about 200-400 words. Not a one-sentence blurb.

            For the book:
            - title: title of the book
            - publicationYear: publication year, if known
            - publisher: Name of the book's publisher, if known
            - plotEssay: a frank Catholic summary and critique of the plot. Write 2-3 paragraphs. Not a jacket blurb.
            - relatedWorks: other works by the same author
            - detailedDescription: a detailed Catholic catalog essay. Write multiple paragraphs, about 400-800 words. Not a blurb.

            Respond only with a JSON object with this structure (no text before or after):
            {"author": {"name": string, "dateOfBirth": "YYYY-MM-DD or null", "dateOfDeath": "YYYY-MM-DD or null",
            "religiousAffiliation": string, "birthCountry": string, "nationality": string,
            "biographicalEssay": string},
            "book": {"title": string, "publicationYear": number or null, "publisher": string or null,
            "plotEssay": string, "relatedWorks": string,
            "detailedDescription": string}}""", title.trim(), authorPart);

        // HTTP outside any DB transaction — must not hold a pool connection.
        String response = askGrok.askQuestion(question, CATALOG_SYSTEM_PROMPT);
        Map<String, Object> jsonData = extractJsonFromResponse(response);

        return inNewTransaction(() -> applyTitleAuthorResearch(id, dto, jsonData));
    }

    private BookDto applyTitleAuthorResearch(Long id, BookDto dto, Map<String, Object> jsonData) {
        @SuppressWarnings("unchecked")
        Map<String, Object> authorMap = (Map<String, Object>) jsonData.get("author");
        if (authorMap != null) {
            String responseAuthorName = (String) authorMap.get("name");
            if (responseAuthorName != null && !responseAuthorName.trim().isEmpty()) {
                responseAuthorName = responseAuthorName.trim();

                List<Author> existingAuthors = authorRepository.findAllByNameOrderByIdAsc(responseAuthorName);

                Author authorEntity;
                if (!existingAuthors.isEmpty()) {
                    authorEntity = existingAuthors.get(0);
                    // Update existing author with new details
                    String dobStr = (String) authorMap.get("dateOfBirth");
                    if (dobStr != null && !dobStr.isEmpty() && !dobStr.equals("null")) {
                        try {
                            authorEntity.setDateOfBirth(LocalDate.parse(dobStr));
                        } catch (Exception e) {
                            logger.debug("Could not parse date of birth: {}", dobStr);
                        }
                    }

                    String dodStr = (String) authorMap.get("dateOfDeath");
                    if (dodStr != null && !dodStr.isEmpty() && !dodStr.equals("null")) {
                        try {
                            authorEntity.setDateOfDeath(LocalDate.parse(dodStr));
                        } catch (Exception e) {
                            logger.debug("Could not parse date of death: {}", dodStr);
                        }
                    }

                    String religiousAffiliation = (String) authorMap.get("religiousAffiliation");
                    if (religiousAffiliation != null) {
                        authorEntity.setReligiousAffiliation(religiousAffiliation.trim());
                    }

                    String birthCountry = (String) authorMap.get("birthCountry");
                    if (birthCountry != null) {
                        authorEntity.setBirthCountry(birthCountry.trim());
                    }

                    String nationality = (String) authorMap.get("nationality");
                    if (nationality != null) {
                        authorEntity.setNationality(nationality.trim());
                    }

                    String briefBiography = firstNonBlankString(authorMap, "biographicalEssay", "briefBiography");
                    if (briefBiography != null) {
                        authorEntity.setBiographicalEssay(briefBiography);
                    }

                    authorEntity = authorRepository.save(authorEntity);
                } else {
                    authorEntity = new Author();
                    authorEntity.setName(responseAuthorName);
                    String dobStr = (String) authorMap.get("dateOfBirth");
                    if (dobStr != null && !dobStr.isEmpty() && !dobStr.equals("null")) {
                        try {
                            authorEntity.setDateOfBirth(LocalDate.parse(dobStr));
                        } catch (Exception e) {
                            logger.debug("Could not parse date of birth: {}", dobStr);
                        }
                    }

                    String dodStr = (String) authorMap.get("dateOfDeath");
                    if (dodStr != null && !dodStr.isEmpty() && !dodStr.equals("null")) {
                        try {
                            authorEntity.setDateOfDeath(LocalDate.parse(dodStr));
                        } catch (Exception e) {
                            logger.debug("Could not parse date of death: {}", dodStr);
                        }
                    }

                    String religiousAffiliation = (String) authorMap.get("religiousAffiliation");
                    authorEntity.setReligiousAffiliation(religiousAffiliation != null ? religiousAffiliation.trim() : "AI-generated");

                    String birthCountry = (String) authorMap.get("birthCountry");
                    authorEntity.setBirthCountry(birthCountry != null ? birthCountry.trim() : null);

                    String nationality = (String) authorMap.get("nationality");
                    authorEntity.setNationality(nationality != null ? nationality.trim() : null);

                    String briefBiography = firstNonBlankString(authorMap, "biographicalEssay", "briefBiography");
                    authorEntity.setBiographicalEssay(briefBiography);

                    authorEntity = authorRepository.save(authorEntity);
                }
                dto.setAuthorId(authorEntity.getId());
            }
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> bookMap = (Map<String, Object>) jsonData.get("book");
        if (bookMap != null) {
            String bookTitle = (String) bookMap.get("title");
            if (bookTitle != null && !bookTitle.trim().isEmpty()) {
                dto.setTitle(bookTitle.trim());
            }

            // publicationYear: only set from Grok when current is null (preserve existing)
            if (dto.getPublicationYear() == null) {
                Object yearObj = bookMap.get("publicationYear");
                if (yearObj != null) {
                    if (yearObj instanceof Number) {
                        dto.setPublicationYear(((Number) yearObj).intValue());
                    }
                }
            }

            // publisher: only set from Grok when current is null or blank (preserve existing)
            String currentPublisher = dto.getPublisher();
            if (currentPublisher == null || currentPublisher.trim().isEmpty()) {
                String publisher = (String) bookMap.get("publisher");
                if (publisher != null && !publisher.trim().isEmpty() && !publisher.equals("null")) {
                    dto.setPublisher(publisher.trim());
                }
            }

            String plotSummary = firstNonBlankString(bookMap, "plotEssay", "plotSummary");
            if (plotSummary != null) {
                dto.setPlotSummary(plotSummary);
            }

            String relatedWorks = (String) bookMap.get("relatedWorks");
            if (relatedWorks != null && !relatedWorks.trim().isEmpty()) {
                dto.setRelatedWorks(relatedWorks.trim());
            }

            String detailedDescription = (String) bookMap.get("detailedDescription");
            if (detailedDescription != null && !detailedDescription.trim().isEmpty()) {
                dto.setDetailedDescription(detailedDescription.trim());
            }
        }

        return updateBook(id, dto);
    }

    /** Language names used on any title, one chip each, in alphabetical order. */
    @Transactional(readOnly = true)
    public List<String> distinctLanguages() {
        java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String stored : bookRepository.findDistinctLanguages()) {
            names.addAll(com.muczynski.library.domain.MusicLanguage.tokens(stored));
        }
        return new java.util.ArrayList<>(names);
    }

    /** Mass-part names used on any title, one chip each, in alphabetical order. */
    @Transactional(readOnly = true)
    public List<String> distinctMassParts() {
        java.util.Map<String, String> names = new java.util.TreeMap<>();
        for (String stored : bookRepository.findDistinctMassParts()) {
            if (stored == null || stored.isBlank()) {
                continue;
            }
            String trimmed = stored.trim();
            names.putIfAbsent(trimmed.toLowerCase(java.util.Locale.ROOT), trimmed);
        }
        return new java.util.ArrayList<>(names.values());
    }

    @Transactional(readOnly = true)
    public List<BookSummaryDto> getAllBookSummaries(boolean includeRequested) {
        return includeRequested ? getAllBookSummaries() : hideRequestedSummaries(getAllBookSummaries());
    }

    @Transactional(readOnly = true)
    public List<BookSummaryDto> getAllBookSummaries() {
        return bookRepository.findAllSummaries().stream()
                .map(this::projectionToSummaryDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public long countBooks(boolean includeRequested) {
        return includeRequested ? countBooks() : countBooks() - bookRepository.countByStatus(BookStatus.REQUESTED);
    }

    @Transactional(readOnly = true)
    public long countBooks() {
        return bookRepository.count();
    }

    /**
     * Get summaries (id + lastModified) for ACTIVE books without LOC number,
     * excluding electronic resources and non-ACTIVE statuses. Used for cache
     * validation in frontend. See issue #337.
     */
    @Transactional(readOnly = true)
    public List<BookSummaryDto> getSummariesWithoutLocNumber(boolean includeRequested) {
        return includeRequested ? getSummariesWithoutLocNumber() : hideRequestedSummaries(getSummariesWithoutLocNumber());
    }

    @Transactional(readOnly = true)
    public List<BookSummaryDto> getSummariesWithoutLocNumber() {
        return bookRepository.findSummariesWithoutLocNumber().stream()
                .map(this::projectionToSummaryDto)
                .collect(Collectors.toList());
    }

    /**
     * Get summaries (id + lastModified) for books from most recent 2 days OR with temporary titles.
     * Used for cache validation in frontend.
     */
    @Transactional(readOnly = true)
    public List<BookSummaryDto> getSummariesFromMostRecentDay(boolean includeRequested) {
        return includeRequested ? getSummariesFromMostRecentDay() : hideRequestedSummaries(getSummariesFromMostRecentDay());
    }

    @Transactional(readOnly = true)
    public List<BookSummaryDto> getSummariesFromMostRecentDay() {
        return bookRepository.findSummariesFromMostRecentDay().stream()
                .map(this::projectionToSummaryDto)
                .collect(Collectors.toList());
    }

    /**
     * Get summaries (id + lastModified) for books without Grokipedia URL.
     * Used for cache validation in frontend.
     */
    @Transactional(readOnly = true)
    public List<BookSummaryDto> getSummariesWithoutGrokipediaUrl(boolean includeRequested) {
        return includeRequested ? getSummariesWithoutGrokipediaUrl() : hideRequestedSummaries(getSummariesWithoutGrokipediaUrl());
    }

    @Transactional(readOnly = true)
    public List<BookSummaryDto> getSummariesWithoutGrokipediaUrl() {
        return bookRepository.findSummariesWithoutGrokipediaUrl().stream()
                .map(this::projectionToSummaryDto)
                .collect(Collectors.toList());
    }

    private BookSummaryDto projectionToSummaryDto(BookRepository.BookSummaryProjection projection) {
        BookSummaryDto dto = new BookSummaryDto();
        dto.setId(projection.getId());
        dto.setLastModified(projection.getLastModified());
        return dto;
    }

    private List<BookSummaryDto> hideRequestedSummaries(List<BookSummaryDto> summaries) {
        // BookSummaryDto is lightweight (id + lastModified only); does not carry status field.
        // Repository queries already exclude via search chips or are no-op for cache keys.
        // REQUESTED books are hidden for non-librarians via getBookById, search, and individual fetches.
        return summaries;
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksByIds(List<Long> ids, boolean includeRequested) {
        return includeRequested ? getBooksByIds(ids) : getBooksByIds(ids).stream()
                .filter(book -> !BookStatus.REQUESTED.equals(book.getStatus()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookDto> getBooksByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Title> books = bookRepository.findAllById(ids);

        // Batch-fetch photo data (1 query instead of 2N)
        Map<Long, Long> photoIdByBook = new HashMap<>();
        Map<Long, String> photoChecksumByBook = new HashMap<>();
        photoRepository.findFirstPhotoDataForBookIds(ids).forEach(row -> {
            Long bookId = ((Number) row[0]).longValue();
            photoIdByBook.put(bookId, ((Number) row[1]).longValue());
            photoChecksumByBook.put(bookId, (String) row[2]);
        });

        // Batch-fetch open loan counts (1 query instead of N)
        Map<Long, Long> loanCountByBook = new HashMap<>();
        loanRepository.countOpenLoansByBookIds(ids).forEach(row -> {
            Long bookId = ((Number) row[0]).longValue();
            loanCountByBook.put(bookId, ((Number) row[1]).longValue());
        });

        return books.stream()
                .map(book -> bookMapper.toDtoWithData(book,
                        photoIdByBook.get(book.getId()),
                        photoChecksumByBook.get(book.getId()),
                        loanCountByBook.getOrDefault(book.getId(), 0L)))
                .sorted(Comparator.comparing(BookDto::getDateAddedToLibrary,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    /**
     * Lookup genres for a single book using Grok AI.
     * Skips books with blank descriptions.
     *
     * <p>Uses {@link Propagation#NOT_SUPPORTED} so Grok HTTP does not hold a Hikari
     * connection, and so catch-and-return of AI/data failures cannot leave an outer
     * transaction rollback-only (UnexpectedRollbackException / issues #361, #362).
     * Load and save run in short REQUIRES_NEW transactions.
     *
     * @param bookId The book ID to look up genres for
     * @return GenreLookupResultDto with suggested genres
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public GenreLookupResultDto lookupGenresForBook(Long bookId) {
        GenrePrep prep;
        try {
            prep = inNewTransaction(() -> prepareGenreLookup(bookId));
        } catch (Exception e) {
            logger.error("Failed to prepare genre lookup for book ID {}: {}", bookId, e.getMessage(), e);
            return GenreLookupResultDto.builder()
                    .bookId(bookId)
                    .success(false)
                    .errorMessage(e.getMessage())
                    .build();
        }
        if (prep.earlyResult != null) {
            return prep.earlyResult;
        }

        try {
            String response = askGrok.suggestGenres(prep.bookJson, prep.authorJson);
            List<String> genres = parseGenreResponse(response);
            return inNewTransaction(() -> applyGenreLookup(bookId, prep.title, genres));
        } catch (Exception e) {
            logger.error("Failed to lookup genres for book ID {}: {}", bookId, e.getMessage(), e);
            return GenreLookupResultDto.builder()
                    .bookId(bookId)
                    .title(prep.title)
                    .success(false)
                    .errorMessage(e.getMessage())
                    .build();
        }
    }

    private GenrePrep prepareGenreLookup(Long bookId) {
        Title book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            return GenrePrep.early(GenreLookupResultDto.builder()
                    .bookId(bookId)
                    .success(false)
                    .errorMessage("Title not found")
                    .build());
        }

        String description = book.getDetailedDescription();
        if (description == null || description.isBlank()) {
            return GenrePrep.early(GenreLookupResultDto.builder()
                    .bookId(bookId)
                    .title(book.getTitle())
                    .success(false)
                    .errorMessage("Title has no description - cannot suggest genres")
                    .build());
        }

        try {
            Map<String, Object> bookMap = new LinkedHashMap<>();
            bookMap.put("title", book.getTitle());
            if (book.getPublicationYear() != null) {
                bookMap.put("publicationYear", book.getPublicationYear());
            }
            if (book.getPublisher() != null && !book.getPublisher().isBlank()) {
                bookMap.put("publisher", book.getPublisher());
            }
            bookMap.put("detailedDescription", excerpt(description, GENRE_DESCRIPTION_LIMIT));
            String plot = excerpt(book.getPlotEssay(), GENRE_PLOT_LIMIT);
            if (plot != null) {
                bookMap.put("plotSummary", plot);
            }
            String bookJson = objectMapper.writeValueAsString(bookMap);

            String authorJson = null;
            if (book.getAuthor() != null && book.getAuthor().getName() != null
                    && !book.getAuthor().getName().isBlank()) {
                authorJson = objectMapper.writeValueAsString(Map.of("name", book.getAuthor().getName()));
            }
            return GenrePrep.ready(book.getTitle(), bookJson, authorJson);
        } catch (Exception e) {
            throw new LibraryException("Failed to serialize title for genre lookup: " + e.getMessage(), e);
        }
    }

    /** Trimmed text for a genre prompt. Blank text is omitted. */
    private static String excerpt(String text, int limit) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() <= limit) {
            return trimmed;
        }
        return trimmed.substring(0, limit);
    }

    private GenreLookupResultDto applyGenreLookup(Long bookId, String title, List<String> genres) {
        Title book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            return GenreLookupResultDto.builder()
                    .bookId(bookId)
                    .title(title)
                    .success(false)
                    .errorMessage("Title not found")
                    .build();
        }

        if (!genres.isEmpty()) {
            book.setTagsList(new ArrayList<>(genres));
            bookRepository.save(book);
            logger.info("Replaced genre tags on book '{}' (ID: {}) with {} tags", book.getTitle(), bookId, genres.size());
        }

        BookDto updatedBookDto = bookMapper.toDto(book);
        return GenreLookupResultDto.builder()
                .bookId(bookId)
                .title(book.getTitle())
                .success(true)
                .suggestedGenres(genres)
                .updatedBook(updatedBookDto)
                .build();
    }

    private static final class GenrePrep {
        final GenreLookupResultDto earlyResult;
        final String title;
        final String bookJson;
        final String authorJson;

        private GenrePrep(GenreLookupResultDto earlyResult, String title, String bookJson, String authorJson) {
            this.earlyResult = earlyResult;
            this.title = title;
            this.bookJson = bookJson;
            this.authorJson = authorJson;
        }

        static GenrePrep early(GenreLookupResultDto result) {
            return new GenrePrep(result, result.getTitle(), null, null);
        }

        static GenrePrep ready(String title, String bookJson, String authorJson) {
            return new GenrePrep(null, title, bookJson, authorJson);
        }
    }

    /**
     * Appends one canonical genre to each selected title.
     * A title that already has that genre is left unchanged.
     * An unknown genre or an empty selection is rejected.
     */
    @Transactional
    public AddGenreResultDto addGenreToBooks(List<Long> bookIds, String genre) {
        String canonical = BookLabels.getCanonicalLabel(genre);
        if (canonical == null) {
            throw new LibraryException("Choose a genre from the list.");
        }
        if (bookIds == null || bookIds.isEmpty()) {
            throw new LibraryException("Select at least one title.");
        }

        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Long id : bookIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            throw new LibraryException("Select at least one title.");
        }

        Map<Long, Title> booksById = new HashMap<>();
        for (Title book : bookRepository.findAllById(ids)) {
            booksById.put(book.getId(), book);
        }

        int added = 0;
        int alreadyHad = 0;
        int missing = 0;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<Title> changed = new ArrayList<>();
        for (Long id : ids) {
            Title book = booksById.get(id);
            if (book == null) {
                missing++;
                continue;
            }
            List<String> tags = book.getTagsList() == null
                    ? new ArrayList<>()
                    : new ArrayList<>(book.getTagsList());
            boolean present = false;
            for (String tag : tags) {
                if (canonical.equals(BookLabels.getCanonicalLabel(tag))) {
                    present = true;
                    break;
                }
            }
            if (present) {
                alreadyHad++;
                continue;
            }
            tags.add(canonical);
            book.setTagsList(tags);
            book.setLastModified(now);
            changed.add(book);
            added++;
        }
        if (!changed.isEmpty()) {
            bookRepository.saveAll(changed);
        }

        return AddGenreResultDto.builder()
                .genre(canonical)
                .addedCount(added)
                .alreadyHadCount(alreadyHad)
                .missingCount(missing)
                .build();
    }

    /**
     * Lookup genres for multiple books using Grok AI.
     * Skips books with blank descriptions.
     * Each book runs in isolation (NOT_SUPPORTED + per-book REQUIRES_NEW) so one
     * failure cannot mark a shared transaction rollback-only.
     *
     * @param bookIds List of book IDs to look up genres for
     * @return List of GenreLookupResultDto with suggested genres
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<GenreLookupResultDto> lookupGenresForBooks(List<Long> bookIds) {
        List<GenreLookupResultDto> results = new ArrayList<>();
        for (Long bookId : bookIds) {
            results.add(lookupGenresForBook(bookId));
        }
        return results;
    }

    /**
     * Parse the comma-separated genre response from Grok AI.
     * Normalizes tags to lowercase with only letters, numbers, and dashes.
     */
    private List<String> parseGenreResponse(String response) {
        if (response == null || response.isBlank()) {
            return List.of();
        }

        return java.util.Arrays.stream(response.split(","))
                .map(String::trim)
                .map(tag -> tag.toLowerCase().replaceAll("[^a-z0-9-]", ""))
                .filter(tag -> !tag.isEmpty())
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Fill reading difficulty for selected books using Grok AI.
     * Processes up to {@link AskGrok#READING_DIFFICULTY_BATCH_SIZE} unset books per prompt.
     * Books that already have a difficulty are skipped.
     */
    @Transactional
    public List<ReadingDifficultyLookupResultDto> lookupReadingDifficultyForBooks(List<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }

        Map<Long, Title> booksById = new HashMap<>();
        for (Title book : bookRepository.findAllById(bookIds)) {
            booksById.put(book.getId(), book);
        }

        Map<Long, ReadingDifficultyLookupResultDto> byId = new LinkedHashMap<>();
        List<Title> toFill = new ArrayList<>();
        for (Long bookId : bookIds) {
            Title book = booksById.get(bookId);
            if (book == null) {
                byId.put(bookId, ReadingDifficultyLookupResultDto.builder()
                        .bookId(bookId)
                        .success(false)
                        .errorMessage("Title not found")
                        .build());
                continue;
            }
            ReadingDifficulty current = book.getReadingDifficulty();
            if (current != null && current != ReadingDifficulty.UNSET) {
                byId.put(bookId, ReadingDifficultyLookupResultDto.builder()
                        .bookId(bookId)
                        .title(book.getTitle())
                        .success(false)
                        .suggestedDifficulty(current)
                        .errorMessage("Already has a reading difficulty")
                        .build());
                continue;
            }
            toFill.add(book);
        }

        for (int start = 0; start < toFill.size(); start += AskGrok.READING_DIFFICULTY_BATCH_SIZE) {
            int end = Math.min(start + AskGrok.READING_DIFFICULTY_BATCH_SIZE, toFill.size());
            List<Title> batch = toFill.subList(start, end);
            for (ReadingDifficultyLookupResultDto result : fillReadingDifficultyBatch(batch)) {
                byId.put(result.getBookId(), result);
            }
        }

        List<ReadingDifficultyLookupResultDto> results = new ArrayList<>(bookIds.size());
        for (Long bookId : bookIds) {
            ReadingDifficultyLookupResultDto result = byId.get(bookId);
            if (result != null) {
                results.add(result);
            }
        }
        return results;
    }

    private List<ReadingDifficultyLookupResultDto> fillReadingDifficultyBatch(List<Title> batch) {
        List<String> bookJsons = new ArrayList<>(batch.size());
        for (Title book : batch) {
            try {
                bookJsons.add(objectMapper.writeValueAsString(toReadingDifficultyPromptMap(book)));
            } catch (Exception e) {
                logger.warn("Failed to serialize book ID {} for reading-difficulty prompt: {}",
                        book.getId(), e.getMessage());
                bookJsons.add("{\"id\":" + book.getId() + "}");
            }
        }

        List<String> suggestions;
        try {
            suggestions = askGrok.suggestReadingDifficulties(bookJsons);
        } catch (Exception e) {
            logger.error("Failed to lookup reading difficulty for {} books: {}", batch.size(), e.getMessage(), e);
            List<ReadingDifficultyLookupResultDto> failed = new ArrayList<>(batch.size());
            for (Title book : batch) {
                failed.add(ReadingDifficultyLookupResultDto.builder()
                        .bookId(book.getId())
                        .title(book.getTitle())
                        .success(false)
                        .errorMessage(e.getMessage())
                        .build());
            }
            return failed;
        }

        List<ReadingDifficultyLookupResultDto> batchResults = new ArrayList<>(batch.size());
        for (int i = 0; i < batch.size(); i++) {
            Title book = batch.get(i);
            String suggested = i < suggestions.size() ? suggestions.get(i) : null;
            ReadingDifficulty difficulty = ReadingDifficulty.tryParseAssignable(suggested);
            if (difficulty == null) {
                batchResults.add(ReadingDifficultyLookupResultDto.builder()
                        .bookId(book.getId())
                        .title(book.getTitle())
                        .success(false)
                        .errorMessage("Could not determine reading difficulty")
                        .build());
                continue;
            }
            book.setReadingDifficulty(difficulty);
            bookRepository.save(book);
            logger.info("Set reading difficulty on book '{}' (ID: {}) to {}", book.getTitle(), book.getId(), difficulty.getKey());
            batchResults.add(ReadingDifficultyLookupResultDto.builder()
                    .bookId(book.getId())
                    .title(book.getTitle())
                    .success(true)
                    .suggestedDifficulty(difficulty)
                    .updatedBook(bookMapper.toDto(book))
                    .build());
        }
        return batchResults;
    }

    private Map<String, Object> toReadingDifficultyPromptMap(Title book) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", book.getId());
        item.put("title", book.getTitle());
        item.put("author", book.getAuthor() != null ? book.getAuthor().getName() : null);
        item.put("publicationYear", book.getPublicationYear());
        item.put("tags", book.getTagsList());
        item.put("plotSummary", truncateForPrompt(book.getPlotEssay(), 400));
        item.put("description", truncateForPrompt(book.getDetailedDescription(), 400));
        return item;
    }

    private static String truncateForPrompt(String value, int maxChars) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() <= maxChars) {
            return trimmed;
        }
        return trimmed.substring(0, maxChars);
    }

}
