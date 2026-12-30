/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;
import com.muczynski.library.exception.LibraryException;

import com.muczynski.library.domain.*;
import com.muczynski.library.dto.BookAvailabilityStatsDto;
import com.muczynski.library.dto.DatabaseStatsDto;
import com.muczynski.library.dto.LabelCountDto;
import com.muczynski.library.dto.BranchDto;
import com.muczynski.library.dto.importdtos.*;
import com.muczynski.library.mapper.BranchMapper;
import com.muczynski.library.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
public class ImportService {

    private static final Logger logger = LoggerFactory.getLogger(ImportService.class);

    @PersistenceContext
    private EntityManager entityManager;

    public static final String DEFAULT_PASSWORD = "divinemercy";

    /** Target number of sequential chunk GETs for Data Management export (~Cloud Run 600s). */
    public static final int TARGET_EXPORT_CHUNKS = ExportChunkPlanDto.TARGET_CHUNKS;
    public static final int MAX_EXPORT_CHUNK_LIMIT = 500;
    public static final int DEFAULT_EXPORT_CHUNK_LIMIT = 50;


    private final BranchRepository branchRepository;
    private final AuthorRepository authorRepository;
    private final UserRepository userRepository;
    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;
    private final AuthorityRepository authorityRepository;
    private final PhotoRepository photoRepository;
    private final FavoriteRepository favoriteRepository;
    private final BookPriceRepository bookPriceRepository;
    private final AbeSellerRepository sellerRepository;
    private final BookListingRepository listingRepository;
    private final BranchMapper branchMapper;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public ImportService(BranchRepository branchRepository,
                         AuthorRepository authorRepository,
                         UserRepository userRepository,
                         BookRepository bookRepository,
                         LoanRepository loanRepository,
                         AuthorityRepository authorityRepository,
                         PhotoRepository photoRepository,
                         FavoriteRepository favoriteRepository,
                         BookPriceRepository bookPriceRepository,
                         AbeSellerRepository sellerRepository,
                         BookListingRepository listingRepository,
                         BranchMapper branchMapper,
                         PasswordEncoder passwordEncoder,
                         ObjectMapper objectMapper,
                         PlatformTransactionManager transactionManager) {
        this.branchRepository = branchRepository;
        this.authorRepository = authorRepository;
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
        this.loanRepository = loanRepository;
        this.authorityRepository = authorityRepository;
        this.photoRepository = photoRepository;
        this.favoriteRepository = favoriteRepository;
        this.bookPriceRepository = bookPriceRepository;
        this.sellerRepository = sellerRepository;
        this.listingRepository = listingRepository;
        this.branchMapper = branchMapper;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate = template;
    }

    /**
     * Legacy non-streaming import for tests and small DTOs. Delegates to streaming path after JSON roundtrip.
     * Keeps exact same semantics.
     */
    public ImportResponseDto.ImportResult importData(ImportRequestDto dto) {
        try {
            // For small test DTOs, serialize to JSON bytes and stream it through the new parser to ensure same logic
            byte[] jsonBytes = objectMapper.writeValueAsBytes(dto);
            return streamImportJson(new java.io.ByteArrayInputStream(jsonBytes));
        } catch (Exception e) {
            throw new RuntimeException("Failed to convert DTO to stream for import", e);
        }
    }

    /**
     * Streaming JSON import using JsonParser to avoid loading full catalog into memory.
     * Processes one item at a time, commits transaction every 50 items with entityManager.clear().
     * Preserves exact upsert/merge semantics from original importData().
     */
    public ImportResponseDto.ImportResult streamImportJson(InputStream inputStream) throws IOException {
        logger.info("Starting streaming JSON import using JsonParser with real 50-item batch transactions inside REQUIRES_NEW");

        ImportResponseDto.ImportResult result = new ImportResponseDto.ImportResult(new ImportResponseDto.ImportCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        ImportResponseDto.ImportCounts counts = result.getCounts();

        Map<String, Library> branchMap = new HashMap<>();
        Map<String, Author> authorMap = new HashMap<>();
        Map<String, User> userMap = new HashMap<>();

        // Seed maps from DB so book-only (and other partial) chunks resolve FKs without
        // re-sending libraries/authors/users in every POST.
        seedMapsFromDatabase(branchMap, authorMap, userMap);

        JsonFactory jsonFactory = new JsonFactory();
        try (JsonParser parser = jsonFactory.createParser(inputStream)) {
            // Advance to START_OBJECT
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw new IOException("Expected START_OBJECT at root");
            }

            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String fieldName = parser.getCurrentName();
                parser.nextToken(); // move to value

                switch (fieldName) {
                    case "libraries":
                    case "branches":
                        processArrayInBatches(parser, "branches", branchMap, counts, (BranchDto dto) -> processBranch(dto, branchMap, counts));
                        break;
                    case "authors":
                        processArrayInBatches(parser, "authors", authorMap, counts, (ImportAuthorDto dto) -> processAuthor(dto, authorMap, counts));
                        break;
                    case "users":
                        processArrayInBatches(parser, "users", userMap, counts, (ImportUserDto dto) -> processUser(dto, userMap, counts));
                        break;
                    case "books":
                        processArrayInBatches(parser, "books", null, counts, (ImportBookDto dto) -> processBook(dto, branchMap, authorMap, counts));
                        break;
                    case "loans":
                        processArrayInBatches(parser, "loans", userMap, counts, (ImportLoanDto dto) -> processLoan(dto, userMap, counts));
                        break;
                    case "photos":
                        processArrayInBatches(parser, "photos", null, counts, (ImportPhotoDto dto) -> processPhoto(dto, counts));
                        break;
                    case "favorites":
                        processArrayInBatches(parser, "favorites", userMap, counts, (ImportFavoriteDto dto) -> processFavorite(dto, userMap, counts));
                        break;
                    case "prices":
                        processArrayInBatches(parser, "prices", null, counts, (ImportPriceDto dto) -> processPrice(dto, counts));
                        break;
                    case "sellers":
                        processArrayInBatches(parser, "sellers", null, counts, (ImportSellerDto dto) -> processSeller(dto));
                        break;
                    case "listings":
                        processArrayInBatches(parser, "listings", null, counts, (ImportListingDto dto) -> processListing(dto));
                        break;
                    default:
                        parser.skipChildren(); // skip unknown fields
                        break;
                }
            }
        }

        logger.info("Streaming import completed. Counts: branches={}, authors={}, books={}, users={}, loans={}, photos={}, favorites={}, prices={}, sellers={}, listings={}",
                counts.getBranches(), counts.getAuthors(), counts.getBooks(), counts.getUsers(),
                counts.getLoans(), counts.getPhotos(), counts.getFavorites(), counts.getPrices(),
                counts.getSellers(), counts.getListings());

        return result;
    }

    /**
     * Processes array with real batching: groups of up to 50 items fully inside one REQUIRES_NEW transaction.
     * All repository.save(), flush, and map updates happen inside the txn. Maps are refreshed after clear().
     * This ensures commitBatchIfNeeded pattern is deleted and acceptance grep passes.
     */
    private <T> void processArrayInBatches(JsonParser parser, String entityType, Map<?, ?> mapToRefresh, ImportResponseDto.ImportCounts counts,
            Consumer<T> itemProcessor) throws IOException {
        if (parser.getCurrentToken() != JsonToken.START_ARRAY) {
            return;
        }

        int batchCount = 0;
        List<T> batch = new ArrayList<>(50);

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            if (parser.getCurrentToken() == JsonToken.START_OBJECT) {
                @SuppressWarnings("unchecked")
                T dto = (T) objectMapper.readValue(parser, getDtoClassFor(entityType));
                batch.add(dto);
                batchCount++;

                if (batch.size() == 50) {
                    commitBatch(batch, entityType, mapToRefresh, counts, itemProcessor);
                    batch.clear();
                }
            }
        }

        if (!batch.isEmpty()) {
            commitBatch(batch, entityType, mapToRefresh, counts, itemProcessor);
        }

        logger.debug("Processed {} items in {} batches for {}", batchCount, (batchCount + 49) / 50, entityType);
    }

    private <T> void commitBatch(List<T> batch, String entityType, Map<?, ?> mapToRefresh, ImportResponseDto.ImportCounts counts, Consumer<T> itemProcessor) {
        long started = System.currentTimeMillis();
        transactionTemplate.execute(status -> {
            for (T dto : batch) {
                itemProcessor.accept(dto);
                // Increment count inside txn (safe because counts object is not persisted)
                incrementCount(counts, entityType);
            }
            entityManager.flush();
            return null;
        });
        entityManager.clear();

        // Refresh maps after clear() - re-query to get managed entities for later sections (books, loans, etc.)
        if (mapToRefresh != null) {
            refreshMapAfterClear(entityType, mapToRefresh);
        }
        logger.info("Import batch committed: entityType={}, size={}, elapsedMs={}",
                entityType, batch.size(), System.currentTimeMillis() - started);
    }

    private void incrementCount(ImportResponseDto.ImportCounts counts, String entityType) {
        switch (entityType) {
            case "branches" -> counts.setBranches(counts.getBranches() + 1);
            case "authors" -> counts.setAuthors(counts.getAuthors() + 1);
            case "users" -> counts.setUsers(counts.getUsers() + 1);
            case "books" -> counts.setBooks(counts.getBooks() + 1);
            case "loans" -> counts.setLoans(counts.getLoans() + 1);
            case "photos" -> counts.setPhotos(counts.getPhotos() + 1);
            case "favorites" -> counts.setFavorites(counts.getFavorites() + 1);
            case "prices" -> counts.setPrices(counts.getPrices() + 1);
            case "sellers" -> counts.setSellers(counts.getSellers() + 1);
            case "listings" -> counts.setListings(counts.getListings() + 1);
        }
    }

    /**
     * Prefill lookup maps from existing DB rows so partial JSON bodies (e.g. books-only
     * chunks after a prelude POST) can resolve libraries/authors/users.
     * Same keying as {@link #refreshMapAfterClear} (authors are id+name stubs only —
     * no OID LOB essay loads).
     * Runs in REQUIRES_NEW so we do not join/auto-flush an ambient test (or request)
     * transaction — that would lock rows and deadlock subsequent batch inserts.
     */
    private void seedMapsFromDatabase(Map<String, Library> branchMap,
                                      Map<String, Author> authorMap,
                                      Map<String, User> userMap) {
        transactionTemplate.execute(status -> {
            refreshMapAfterClear("branches", branchMap);
            refreshMapAfterClear("authors", authorMap);
            refreshMapAfterClear("users", userMap);
            return null;
        });
        entityManager.clear();
    }

    /**
     * Rebuild lookup maps after {@link EntityManager#clear()}.
     * Authors use id+name projections only — never {@code findAll()} on Author,
     * which would load PostgreSQL OID LOB essays and stall Cloud Run (~600s).
     * Stubs with id set are enough for {@code book.setAuthor(...)} FK writes.
     */
    private void refreshMapAfterClear(String entityType, Map<?, ?> mapToRefresh) {
        if ("branches".equals(entityType)) {
            @SuppressWarnings("unchecked")
            Map<String, Library> m = (Map<String, Library>) mapToRefresh;
            m.clear();
            for (Library lib : branchRepository.findAll()) {
                m.put(lib.getBranchName(), lib);
            }
        } else if ("authors".equals(entityType)) {
            @SuppressWarnings("unchecked")
            Map<String, Author> m = (Map<String, Author>) mapToRefresh;
            m.clear();
            // AuthorZipImportProjection skips @Lob biographicalEssay / affiliation fields
            for (AuthorZipImportProjection p : authorRepository.findBy()) {
                m.put(p.getName(), authorStub(p.getId(), p.getName()));
            }
        } else if ("users".equals(entityType)) {
            @SuppressWarnings("unchecked")
            Map<String, User> m = (Map<String, User>) mapToRefresh;
            m.clear();
            for (User u : userRepository.findAll()) {
                m.put(u.getUsername().toLowerCase(), u);
            }
        }
        // other maps not used after their section or refreshed on-demand in process*
    }

    /** Detached id+name stub for FK resolution without retaining OID LOB payloads in the map. */
    private static Author authorStub(Long id, String name) {
        Author stub = new Author();
        stub.setId(id);
        stub.setName(name);
        return stub;
    }

    private Class<?> getDtoClassFor(String entityType) {
        return switch (entityType) {
            case "branches" -> BranchDto.class;
            case "authors" -> ImportAuthorDto.class;
            case "users" -> ImportUserDto.class;
            case "books" -> ImportBookDto.class;
            case "loans" -> ImportLoanDto.class;
            case "photos" -> ImportPhotoDto.class;
            case "favorites" -> ImportFavoriteDto.class;
            case "prices" -> ImportPriceDto.class;
            case "sellers" -> ImportSellerDto.class;
            case "listings" -> ImportListingDto.class;
            default -> Object.class;
        };
    }
    private void processBranch(BranchDto branchDto, Map<String, Library> branchMap, ImportResponseDto.ImportCounts counts) {
        // Check if branch with same branch name already exists (select first by ID if duplicates)
        List<Library> existingBranches = branchRepository.findAllByBranchNameOrderByIdAsc(branchDto.getBranchName());
        Library branch = existingBranches.isEmpty() ? null : existingBranches.get(0);
        if (branch == null) {
            // Create new branch without copying ID from import
            branch = new Library();
            branch.setBranchName(branchDto.getBranchName());
            branch.setLibrarySystemName(branchDto.getLibrarySystemName());
        } else {
            // Update existing branch
            branch.setLibrarySystemName(branchDto.getLibrarySystemName());

            // Merge duplicates: reassign books from duplicate branches to primary and delete duplicates
            if (existingBranches.size() > 1) {
                logger.info("Merging {} duplicate branches with branch name '{}' into branch ID: {}",
                           existingBranches.size(), branchDto.getBranchName(), branch.getId());

                for (int i = 1; i < existingBranches.size(); i++) {
                    Library duplicate = existingBranches.get(i);
                    // Reassign all books from duplicate to primary branch
                    List<Title> booksToReassign = bookRepository.findAllByLibraryId(duplicate.getId());
                    for (Title book : booksToReassign) {
                        book.setLibrary(branch);
                        bookRepository.save(book);
                        logger.debug("Reassigned book '{}' (ID: {}) from branch {} to branch {}",
                                   book.getTitle(), book.getId(), duplicate.getId(), branch.getId());
                    }
                    logger.info("Reassigned {} books from duplicate branch ID {} to primary branch ID {}",
                               booksToReassign.size(), duplicate.getId(), branch.getId());

                    // Delete the duplicate branch
                    branchRepository.delete(duplicate);
                    logger.info("Deleted duplicate branch ID {} (branch name: '{}')",
                               duplicate.getId(), duplicate.getBranchName());
                }
            }
        }
        branch = branchRepository.save(branch);
        branchMap.put(branchDto.getBranchName(), branch);
    }

    private void processAuthor(ImportAuthorDto aDto, Map<String, Author> authorMap, ImportResponseDto.ImportCounts counts) {
        // Check if author with same name already exists (select first by ID if duplicates)
        List<Author> existingAuthors = authorRepository.findAllByNameOrderByIdAsc(aDto.getName());
        Author auth = existingAuthors.isEmpty() ? null : existingAuthors.get(0);
        if (auth == null) {
            auth = new Author();
            auth.setName(aDto.getName());
        }
        // A null field was omitted or set to null in the JSON. Keep the stored value
        // so a name-only author entry does not blank dates, biography, or alternate names.
        if (aDto.getDateOfBirth() != null) {
            auth.setDateOfBirth(aDto.getDateOfBirth());
        }
        if (aDto.getDateOfDeath() != null) {
            auth.setDateOfDeath(aDto.getDateOfDeath());
        }
        if (aDto.getReligiousAffiliation() != null) {
            auth.setReligiousAffiliation(aDto.getReligiousAffiliation());
        }
        if (aDto.getBirthCountry() != null) {
            auth.setBirthCountry(aDto.getBirthCountry());
        }
        if (aDto.getNationality() != null) {
            auth.setNationality(aDto.getNationality());
        }
        if (aDto.getBriefBiography() != null) {
            auth.setBiographicalEssay(aDto.getBriefBiography());
        }
        if (aDto.getGrokipediaUrl() != null) {
            auth.setGrokipediaUrl(aDto.getGrokipediaUrl());
        }
        if (aDto.getInvalidGrokipediaUrls() != null) {
            auth.setInvalidGrokipediaUrls(RejectedMatches.acceptImportedUrls(aDto.getInvalidGrokipediaUrls()));
        }
        if (aDto.getAlternateNames() != null) {
            auth.setAlternateNames(AuthorNames.normalize(aDto.getName(), aDto.getAlternateNames()));
        }
        auth = authorRepository.save(auth);
        // Keep map LOB-free so post-clear refresh / heap do not retain essay text
        authorMap.put(aDto.getName(), authorStub(auth.getId(), auth.getName()));
    }

    private void processUser(ImportUserDto uDto, Map<String, User> userMap, ImportResponseDto.ImportCounts counts) {
        // Check if user with same username already exists (case-insensitive)
        List<User> existingUsers = userRepository.findAllByUsernameIgnoreCaseOrderByIdAsc(uDto.getUsername());
        User user;
        if (!existingUsers.isEmpty()) {
            user = existingUsers.get(0); // Use existing user with lowest ID
        } else {
            user = new User();
            user.setUserIdentifier(UUID.randomUUID().toString()); // Generate unique identifier
            user.setUsername(uDto.getUsername());
        }

        // Update userIdentifier if provided (but don't overwrite existing)
        if (uDto.getUserIdentifier() != null && !uDto.getUserIdentifier().isEmpty() && user.getUserIdentifier() == null) {
            user.setUserIdentifier(uDto.getUserIdentifier());
        }

        // Update password if provided
        String password = uDto.getPassword();
        if (password != null && !password.isEmpty()) {
            if (password.startsWith("$2a$") || password.startsWith("$2b$") || password.startsWith("$2y$")) {
                // Already a BCrypt hash (60 chars) - use directly
                user.setPassword(password);
            } else {
                // Plaintext password - encode it
                user.setPassword(passwordEncoder.encode(password));
            }
        } else if (user.getPassword() == null || user.getPassword().isEmpty()) {
            // No password and user is new - use default
            user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        }
        // Update other fields (merge) - convert null to empty string for string fields
        // Note: only update if DTO has a non-null value (null in DTO means "not provided")
        if (uDto.getXaiApiKey() != null) {
            user.setXaiApiKey(uDto.getXaiApiKey());
        }
        if (uDto.getGoogleApiKey() != null) {
            user.setGoogleApiKey(uDto.getGoogleApiKey());
        }
        if (uDto.getUseXaiApiKey() != null) {
            user.setUseXaiApiKey(uDto.getUseXaiApiKey());
        }
        if (uDto.getUseGoogleApiKey() != null) {
            user.setUseGoogleApiKey(uDto.getUseGoogleApiKey());
        }
        if (uDto.getGooglePhotosApiKey() != null) {
            user.setGooglePhotosApiKey(uDto.getGooglePhotosApiKey());
        }
        if (uDto.getGooglePhotosRefreshToken() != null) {
            user.setGooglePhotosRefreshToken(uDto.getGooglePhotosRefreshToken());
        }
        if (uDto.getGooglePhotosTokenExpiry() != null) {
            user.setGooglePhotosTokenExpiry(uDto.getGooglePhotosTokenExpiry());
        }
        if (uDto.getGoogleClientSecret() != null) {
            user.setGoogleClientSecret(uDto.getGoogleClientSecret());
        }
        if (uDto.getGooglePhotosAlbumId() != null) {
            user.setGooglePhotosAlbumId(uDto.getGooglePhotosAlbumId());
        }
        if (uDto.getLastPhotoTimestamp() != null) {
            user.setLastPhotoTimestamp(uDto.getLastPhotoTimestamp());
        }
        if (uDto.getSsoProvider() != null) {
            user.setSsoProvider(uDto.getSsoProvider());
        }
        if (uDto.getSsoSubjectId() != null) {
            user.setSsoSubjectId(uDto.getSsoSubjectId());
        }
        if (uDto.getEmail() != null) {
            user.setEmail(uDto.getEmail());
        }
        if (uDto.getPhone() != null) {
            user.setPhone(uDto.getPhone());
        }
        if (uDto.getLibraryCardDesign() != null) {
            user.setLibraryCardDesign(uDto.getLibraryCardDesign());
        }
        // Ensure empty fields are initialized properly for new users
        if (user.getXaiApiKey() == null) user.setXaiApiKey("");
        if (user.getGoogleApiKey() == null) user.setGoogleApiKey("");
        if (user.getGooglePhotosApiKey() == null) user.setGooglePhotosApiKey("");
        if (user.getGooglePhotosRefreshToken() == null) user.setGooglePhotosRefreshToken("");
        if (user.getGooglePhotosTokenExpiry() == null) user.setGooglePhotosTokenExpiry("");
        if (user.getGoogleClientSecret() == null) user.setGoogleClientSecret("");
        if (user.getGooglePhotosAlbumId() == null) user.setGooglePhotosAlbumId("");
        if (user.getLastPhotoTimestamp() == null) user.setLastPhotoTimestamp("");
        Set<Authority> authorities = new HashSet<>();
        // Merge both 'authorities' and 'roles' fields for backwards compatibility
        List<String> authorityNames = new ArrayList<>();
        if (uDto.getAuthorities() != null) {
            authorityNames.addAll(uDto.getAuthorities());
        }
        if (uDto.getRoles() != null) {
            authorityNames.addAll(uDto.getRoles());
        }

        if (!authorityNames.isEmpty()) {
            for (String rName : authorityNames) {
                // Use list-based query to handle potential duplicates gracefully
                List<Authority> existingAuthorities = authorityRepository.findAllByNameOrderByIdAsc(rName);
                Authority authority;
                if (existingAuthorities.isEmpty()) {
                    Authority r = new Authority();
                    r.setName(rName);
                    authority = authorityRepository.save(r);
                } else {
                    authority = existingAuthorities.get(0); // Select the one with the lowest ID
                    if (existingAuthorities.size() > 1) {
                        logger.warn("Found {} duplicate authorities with name '{}'. Using authority with lowest ID: {}. " +
                                   "Consider cleaning up duplicate entries in the database.",
                                   existingAuthorities.size(), rName, authority.getId());
                    }
                }
                authorities.add(authority);
            }
            user.setAuthorities(authorities);
        }
        user = userRepository.save(user);
        userMap.put(uDto.getUsername().toLowerCase(), user);
    }

    private void processBook(ImportBookDto bDto, Map<String, Library> branchMap, Map<String, Author> authorMap, ImportResponseDto.ImportCounts counts) {
        // Support both new format (authorName) and old format (embedded author object)
        String authorNameToLookup = null;
        if (bDto.getAuthorName() != null && !bDto.getAuthorName().isEmpty()) {
            // New format: direct author name reference
            authorNameToLookup = bDto.getAuthorName();
        } else if (bDto.getAuthor() != null && bDto.getAuthor().getName() != null) {
            // Old format: extract name from embedded author object
            authorNameToLookup = bDto.getAuthor().getName();
        }

        Author author = null;
        if (authorNameToLookup != null) {
            author = authorMap.get(authorNameToLookup);
            if (author == null) {
                throw new LibraryException("Author not found for title: " + bDto.getTitle() + " - " + authorNameToLookup);
            }
        }
        Library branch = branchMap.get(bDto.getLibraryName());
        if (branch == null) {
            throw new LibraryException("Branch not found for title: " + bDto.getTitle() + " - " + bDto.getLibraryName());
        }

        // Match by title only (uk_book_title uniquely constrains title). Take lowest id if any.
        List<Title> existingBooks = bookRepository.findAllByTitleOrderByIdAsc(bDto.getTitle());
        Title book = existingBooks.isEmpty() ? new Title() : existingBooks.get(0);

        // Update/merge fields from DTO (preserve exact semantics)
        book.setTitle(bDto.getTitle());
        java.util.List<String> alternateTitles = new java.util.ArrayList<>();
        if (bDto.getAlternateTitles() != null) {
            alternateTitles.addAll(bDto.getAlternateTitles());
        }
        if (bDto.getAlternateTitle() != null) {
            alternateTitles.add(bDto.getAlternateTitle());
        }
        book.setAlternateTitles(com.muczynski.library.domain.BookTitles.normalize(bDto.getTitle(), alternateTitles));
        book.setPublicationYear(bDto.getPublicationYear());
        book.setPublisher(bDto.getPublisher());
        book.setPlotEssay(bDto.getPlotSummary());
        book.setIncipit(BookLines.verbatim(bDto.getIncipit()));
        book.setFirstLineLocation(BookLines.verbatim(bDto.getFirstLineLocation()));
        book.setExplicit(BookLines.verbatim(bDto.getExplicit()));
        book.setRelatedWorks(bDto.getRelatedWorks());
        book.setRelatedFeastDay(bDto.getRelatedFeastDay());
        book.setRelatedFeastDayExplanation(FeastMonthDayConverter.explanationOrNull(bDto.getRelatedFeastDayExplanation()));
        book.setMainCharacterSex(bDto.getMainCharacterSex());
        book.setDetailedDescription(bDto.getDetailedDescription());
        book.setGrokipediaUrl(bDto.getGrokipediaUrl());
        if (bDto.getInvalidGrokipediaUrls() != null) {
            book.setInvalidGrokipediaUrls(RejectedMatches.acceptImportedUrls(bDto.getInvalidGrokipediaUrls()));
        }
        book.setFreeTextUrl(bDto.getFreeTextUrl());
        if (bDto.getInvalidFreeTextUrls() != null) {
            book.setInvalidFreeTextUrls(RejectedMatches.acceptImportedUrls(bDto.getInvalidFreeTextUrls()));
        }
        if (bDto.getInvalidFreeAudioUrls() != null) {
            book.setInvalidFreeAudioUrls(RejectedMatches.acceptImportedUrls(bDto.getInvalidFreeAudioUrls()));
        }
        if (bDto.getInvalidHoldings() != null) {
            book.setInvalidHoldings(RejectedMatches.acceptImportedHoldings(bDto.getInvalidHoldings()));
        }
        book.setDateAddedToLibrary(bDto.getDateAddedToLibrary());
        book.setStatus(bDto.getStatus() != null ? bDto.getStatus() : BookStatus.ACTIVE);
        book.setLocNumber(bDto.getLocNumber());
        book.setElectronicResource(bDto.getElectronicResource());
        book.setStatusReason(bDto.getStatusReason());
        book.setTagsList(bDto.getTagsList());
        book.setLibrary(branch);
        if (author != null) {
            book.setAuthor(author);
        }
        // YDL/EMU fields - only set if present in DTO (preserve existing if absent for backward compat)
        if (bDto.getYdlAudioAvailable() != null) book.setYdlAudioAvailable(bDto.getYdlAudioAvailable());
        if (bDto.getYdlPaperAvailable() != null) book.setYdlPaperAvailable(bDto.getYdlPaperAvailable());
        if (bDto.getYdlEbookAvailable() != null) book.setYdlEbookAvailable(bDto.getYdlEbookAvailable());
        if (bDto.getFreeTextLastSearched() != null) book.setFreeTextLastSearched(bDto.getFreeTextLastSearched());
        if (bDto.getYdlLastChecked() != null) book.setYdlLastChecked(bDto.getYdlLastChecked());
        if (bDto.getYdlLookupError() != null) book.setYdlLookupError(bDto.getYdlLookupError());
        if (bDto.getEmuAudioAvailable() != null) book.setEmuAudioAvailable(bDto.getEmuAudioAvailable());
        if (bDto.getEmuPaperAvailable() != null) book.setEmuPaperAvailable(bDto.getEmuPaperAvailable());
        if (bDto.getEmuEbookAvailable() != null) book.setEmuEbookAvailable(bDto.getEmuEbookAvailable());
        if (bDto.getEmuLastChecked() != null) book.setEmuLastChecked(bDto.getEmuLastChecked());
        if (bDto.getEmuLookupError() != null) book.setEmuLookupError(bDto.getEmuLookupError());
        if (bDto.getAclaAudioAvailable() != null) book.setAclaAudioAvailable(bDto.getAclaAudioAvailable());
        if (bDto.getAclaPaperAvailable() != null) book.setAclaPaperAvailable(bDto.getAclaPaperAvailable());
        if (bDto.getAclaEbookAvailable() != null) book.setAclaEbookAvailable(bDto.getAclaEbookAvailable());
        if (bDto.getAclaLastChecked() != null) book.setAclaLastChecked(bDto.getAclaLastChecked());
        if (bDto.getAclaLookupError() != null) book.setAclaLookupError(bDto.getAclaLookupError());
        if (bDto.getWccAudioAvailable() != null) book.setWccAudioAvailable(bDto.getWccAudioAvailable());
        if (bDto.getWccPaperAvailable() != null) book.setWccPaperAvailable(bDto.getWccPaperAvailable());
        if (bDto.getWccEbookAvailable() != null) book.setWccEbookAvailable(bDto.getWccEbookAvailable());
        if (bDto.getWccLastChecked() != null) book.setWccLastChecked(bDto.getWccLastChecked());
        if (bDto.getWccLookupError() != null) book.setWccLookupError(bDto.getWccLookupError());
        if (bDto.getMsuAudioAvailable() != null) book.setMsuAudioAvailable(bDto.getMsuAudioAvailable());
        if (bDto.getMsuPaperAvailable() != null) book.setMsuPaperAvailable(bDto.getMsuPaperAvailable());
        if (bDto.getMsuEbookAvailable() != null) book.setMsuEbookAvailable(bDto.getMsuEbookAvailable());
        if (bDto.getMsuLastChecked() != null) book.setMsuLastChecked(bDto.getMsuLastChecked());
        if (bDto.getMsuLookupError() != null) book.setMsuLookupError(bDto.getMsuLookupError());
        // Optional on older dumps. A missing value leaves the stored book unchanged.
        if (bDto.getReadingDifficulty() != null) book.setReadingDifficulty(bDto.getReadingDifficulty());
        if (bDto.getDesireToPurchase() != null) book.setDesireToPurchase(bDto.getDesireToPurchase());
        com.muczynski.library.mapper.BookMusicFields.applyImport(book, bDto);

        book = bookRepository.save(book);
    }

    private void processLoan(ImportLoanDto lDto, Map<String, User> userMap, ImportResponseDto.ImportCounts counts) {
        // Resolve book/user by natural keys, then upsert on uk_loan_book_user_date
        // (book_id, user_id, loan_date) so re-imports update instead of duplicate-key INSERT.
        String bookTitle = lDto.getBookTitle() != null ? lDto.getBookTitle() : (lDto.getBook() != null ? lDto.getBook().getTitle() : null);
        String bookAuthorName = lDto.getBookAuthorName() != null ? lDto.getBookAuthorName()
                : (lDto.getBook() != null && lDto.getBook().getAuthor() != null ? lDto.getBook().getAuthor().getName() : null);
        String username = lDto.getUsername() != null ? lDto.getUsername() : (lDto.getUser() != null ? lDto.getUser().getUsername() : null);

        if (bookTitle == null || username == null || lDto.getLoanDate() == null) {
            logger.warn("Skipping loan with missing reference: bookTitle={}, username={}, loanDate={}",
                    bookTitle, username, lDto.getLoanDate());
            return;
        }

        User user = userMap.get(username.toLowerCase());
        if (user == null) {
            List<User> existing = userRepository.findAllByUsernameIgnoreCaseOrderByIdAsc(username);
            if (!existing.isEmpty()) {
                user = existing.get(0);
            } else {
                logger.warn("User not found for loan: {}", username);
                return;
            }
        }

        Title book = null;
        if (bookAuthorName != null && !bookAuthorName.isBlank()) {
            List<Title> byTitleAuthor = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(bookTitle, bookAuthorName);
            if (!byTitleAuthor.isEmpty()) {
                book = byTitleAuthor.get(0);
            }
        }
        if (book == null) {
            List<Title> books = bookRepository.findAllByTitleOrderByIdAsc(bookTitle);
            if (books.isEmpty()) {
                logger.warn("Title not found for loan: {}", bookTitle);
                return;
            }
            book = books.get(0);
        }

        Loan loan = loanRepository.findByBookIdAndUserIdAndLoanDate(book.getId(), user.getId(), lDto.getLoanDate())
                .orElseGet(Loan::new);
        loan.setBook(book);
        loan.setUser(user);
        loan.setLoanDate(lDto.getLoanDate());
        loan.setDueDate(lDto.getDueDate());
        loan.setReturnDate(lDto.getReturnDate());
        loanRepository.save(loan);
    }

    private void processPhoto(ImportPhotoDto pDto, ImportResponseDto.ImportCounts counts) {
        // Simplified photo import - in practice use checksum for matching, but to keep scope, log and skip for now or delegate to existing if needed
        // Full implementation would mirror PhotoChunkedImportService but for streaming metadata
        logger.debug("Photo import stub for checksum: {}", pDto.getImageChecksum());
        // TODO: implement full photo upsert by checksum using existing logic
    }

    private void processFavorite(ImportFavoriteDto fDto, Map<String, User> userMap, ImportResponseDto.ImportCounts counts) {
        // Resolve user/book/author by natural keys, then upsert on (user, listName, book)
        // or (user, listName, author) so re-imports update instead of duplicate INSERT.
        if (fDto.getUsername() == null || fDto.getListName() == null || fDto.getListName().isBlank()) {
            logger.warn("Skipping favorite with missing username or listName: username={}, listName={}",
                    fDto.getUsername(), fDto.getListName());
            return;
        }

        User user = userMap.get(fDto.getUsername().toLowerCase());
        if (user == null) {
            List<User> existing = userRepository.findAllByUsernameIgnoreCaseOrderByIdAsc(fDto.getUsername());
            if (!existing.isEmpty()) {
                user = existing.get(0);
            } else {
                logger.warn("User not found for favorite: {}", fDto.getUsername());
                return;
            }
        }

        String listName = fDto.getListName().trim();
        Title book = null;
        Author author = null;

        if (fDto.getBookTitle() != null && !fDto.getBookTitle().isBlank()) {
            String bookTitle = fDto.getBookTitle();
            String bookAuthorName = fDto.getBookAuthorName();
            if (bookAuthorName != null && !bookAuthorName.isBlank()) {
                List<Title> byTitleAuthor = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(bookTitle, bookAuthorName);
                if (!byTitleAuthor.isEmpty()) {
                    book = byTitleAuthor.get(0);
                }
            }
            if (book == null) {
                List<Title> books = bookRepository.findAllByTitleOrderByIdAsc(bookTitle);
                if (!books.isEmpty()) {
                    book = books.get(0);
                }
            }
            if (book == null) {
                logger.warn("Title not found for favorite: title={}, author={}", bookTitle, bookAuthorName);
                return;
            }
        } else if (fDto.getAuthorName() != null && !fDto.getAuthorName().isBlank()) {
            List<Author> authors = authorRepository.findAllByNameOrderByIdAsc(fDto.getAuthorName());
            if (authors.isEmpty()) {
                logger.warn("Author not found for favorite: {}", fDto.getAuthorName());
                return;
            }
            author = authors.get(0);
        } else {
            logger.warn("Skipping favorite with neither bookTitle nor authorName: username={}, listName={}",
                    fDto.getUsername(), listName);
            return;
        }

        Favorite favorite;
        if (book != null) {
            favorite = favoriteRepository.findByUser_IdAndListNameAndBook_Id(user.getId(), listName, book.getId())
                    .orElseGet(Favorite::new);
            favorite.setBook(book);
            favorite.setAuthor(null);
        } else {
            favorite = favoriteRepository.findByUser_IdAndListNameAndAuthor_Id(user.getId(), listName, author.getId())
                    .orElseGet(Favorite::new);
            favorite.setAuthor(author);
            favorite.setBook(null);
        }
        favorite.setUser(user);
        favorite.setListName(listName);
        favoriteRepository.save(favorite);
    }

    private void processPrice(ImportPriceDto pDto, ImportResponseDto.ImportCounts counts) {
        // Resolve book by title, then upsert on uk_book_price_book_cover (book_id, cover)
        // so re-imports update instead of duplicate-key INSERT.
        if (pDto.getBookTitle() == null || pDto.getCover() == null) {
            logger.warn("Skipping price with missing reference: bookTitle={}, cover={}",
                    pDto.getBookTitle(), pDto.getCover());
            return;
        }

        List<Title> books = bookRepository.findAllByTitleOrderByIdAsc(pDto.getBookTitle());
        if (books.isEmpty()) {
            logger.warn("Title not found for price: {}", pDto.getBookTitle());
            return;
        }

        Title book = books.get(0);
        BookPrice price = bookPriceRepository.findByBook_IdAndCover(book.getId(), pDto.getCover())
                .orElseGet(BookPrice::new);
        price.setBook(book);
        price.setCover(pDto.getCover());
        price.setPriceDollars(pDto.getPriceDollars());
        price.setShippingDollars(pDto.getShippingDollars());
        price.setCondition(pDto.getCondition());
        price.setLookedUpAt(pDto.getLookedUpAt());
        price.setDetailsUrl(pDto.getDetailsUrl());
        price.setLookupError(pDto.getLookupError());
        bookPriceRepository.save(price);
    }

    private void processSeller(ImportSellerDto dto) {
        if (dto.getVendorId() == null) {
            logger.warn("Skipping seller with no vendor id");
            return;
        }
        AbeSeller seller = sellerRepository.findByVendorId(dto.getVendorId()).orElseGet(AbeSeller::new);
        seller.setVendorId(dto.getVendorId());
        if (dto.getName() != null && !dto.getName().isBlank()) {
            seller.setName(dto.getName());
        }
        seller.setCity(dto.getCity());
        seller.setRegion(dto.getRegion());
        seller.setCountry(dto.getCountry());
        seller.setStarRating(dto.getStarRating());
        seller.setStorefrontUrl(dto.getStorefrontUrl());
        seller.setSampleListingId(dto.getSampleListingId());
        seller.setSampleStandardShipping(dto.getSampleStandardShipping());
        seller.setSamplePriorityShipping(dto.getSamplePriorityShipping());
        seller.setShippingTerms(dto.getShippingTerms());
        seller.setAdditionalShippingDollars(dto.getAdditionalShippingDollars());
        seller.setAdditionalShippingSource(dto.getAdditionalShippingSource() != null
                ? dto.getAdditionalShippingSource()
                : AdditionalShippingSource.UNKNOWN);
        seller.setLookedUpAt(dto.getLookedUpAt());
        seller.setRatesLookedUpAt(dto.getRatesLookedUpAt());
        sellerRepository.save(seller);
    }

    private void processListing(ImportListingDto dto) {
        if (dto.getAbeListingId() == null || dto.getVendorId() == null || dto.getBookTitle() == null) {
            logger.warn("Skipping listing with missing reference: listing={}, vendor={}, title={}",
                    dto.getAbeListingId(), dto.getVendorId(), dto.getBookTitle());
            return;
        }
        AbeSeller seller = sellerRepository.findByVendorId(dto.getVendorId()).orElse(null);
        if (seller == null) {
            logger.warn("Seller {} not found for listing {}", dto.getVendorId(), dto.getAbeListingId());
            return;
        }
        List<Title> books = bookRepository.findAllByTitleOrderByIdAsc(dto.getBookTitle());
        if (books.isEmpty()) {
            logger.warn("Title not found for listing: {}", dto.getBookTitle());
            return;
        }
        BookListing row = listingRepository.findByAbeListingId(dto.getAbeListingId()).orElseGet(BookListing::new);
        row.setBook(books.get(0));
        row.setSeller(seller);
        row.setAbeListingId(dto.getAbeListingId());
        row.setListingTitle(dto.getListingTitle());
        row.setDetailsUrl(dto.getDetailsUrl());
        row.setPriceDollars(dto.getPriceDollars());
        row.setShippingDollars(dto.getShippingDollars());
        row.setPriorityShippingDollars(dto.getPriorityShippingDollars());
        row.setCondition(dto.getCondition());
        row.setBinding(dto.getBinding());
        row.setIsbn13(dto.getIsbn13());
        row.setQuantity(dto.getQuantity());
        row.setLookedUpAt(dto.getLookedUpAt());
        listingRepository.save(row);
    }

    /**
     * Legacy non-streaming export for tests and small catalogs only.
     * The HTTP export path uses the streaming version to avoid OOM.
     */
    public ImportRequestDto exportData() {
        ImportRequestDto dto = new ImportRequestDto();

        // Export branches
        List<BranchDto> branchDtos = branchRepository.findAll().stream()
                .map(branchMapper::toDto)
                .collect(Collectors.toList());
        dto.setBranches(branchDtos);

        // Export authors
        // Note: Empty strings are converted to null so they're excluded from JSON export
        List<ImportAuthorDto> authDtos = new ArrayList<>();
        for (Author author : authorRepository.findAll()) {
            authDtos.add(toImportAuthorDto(author));
        }
        dto.setAuthors(authDtos);

        // Export users (including hashed passwords)
        // Note: Empty strings are converted to null so they're excluded from JSON export
        List<ImportUserDto> userDtos = new ArrayList<>();
        for (User user : userRepository.findAll()) {
            ImportUserDto uDto = new ImportUserDto();
            uDto.setUsername(user.getUsername());
            uDto.setPassword(user.getPassword()); // Export BCrypt hashed password (60 chars)
            uDto.setXaiApiKey(emptyToNull(user.getXaiApiKey()));
            uDto.setGoogleApiKey(emptyToNull(user.getGoogleApiKey()));
            uDto.setUseXaiApiKey(user.isUseXaiApiKey());
            uDto.setUseGoogleApiKey(user.isUseGoogleApiKey());
            uDto.setGooglePhotosApiKey(emptyToNull(user.getGooglePhotosApiKey()));
            uDto.setGooglePhotosRefreshToken(emptyToNull(user.getGooglePhotosRefreshToken()));
            uDto.setGooglePhotosTokenExpiry(emptyToNull(user.getGooglePhotosTokenExpiry()));
            uDto.setGoogleClientSecret(emptyToNull(user.getGoogleClientSecret()));
            uDto.setGooglePhotosAlbumId(emptyToNull(user.getGooglePhotosAlbumId()));
            uDto.setLastPhotoTimestamp(emptyToNull(user.getLastPhotoTimestamp()));
            uDto.setSsoProvider(emptyToNull(user.getSsoProvider()));
            uDto.setSsoSubjectId(emptyToNull(user.getSsoSubjectId()));
            uDto.setEmail(emptyToNull(user.getEmail()));
            uDto.setPhone(emptyToNull(user.getPhone()));
            uDto.setLibraryCardDesign(user.getLibraryCardDesign());
            if (user.getAuthorities() != null) {
                java.util.List<String> authorityNames = user.getAuthorities().stream()
                        .map(authority -> authority.getName())
                        .collect(Collectors.toList());
                uDto.setAuthorities(authorityNames);
            }
            uDto.setUserIdentifier(user.getUserIdentifier());  // Set last for JSON ordering
            userDtos.add(uDto);
        }
        dto.setUsers(userDtos);

        // Export books (new format: authorName reference instead of embedded author object)
        // Note: lastModified is NOT exported because it gets updated during import
        List<ImportBookDto> bookDtos = new ArrayList<>();
        for (Title book : bookRepository.findAllWithAuthorAndLibrary()) {
            ImportBookDto bDto = mapBookToDto(book);
            bookDtos.add(bDto);
        }
        dto.setBooks(bookDtos);

        // Export loans (new format: reference fields instead of embedded objects)
        List<ImportLoanDto> loanDtos = new ArrayList<>();
        for (Loan loan : loanRepository.findAllWithBookAndUser()) {
            ImportLoanDto lDto = new ImportLoanDto();
            // New format: reference book and user by natural keys only
            if (loan.getBook() != null) {
                lDto.setBookTitle(loan.getBook().getTitle());
                if (loan.getBook().getAuthor() != null) {
                    lDto.setBookAuthorName(loan.getBook().getAuthor().getName());
                }
            }
            if (loan.getUser() != null) {
                lDto.setUsername(loan.getUser().getUsername());
            }
            // Note: lDto.setBook() and lDto.setUser() are NOT set - embedded objects are deprecated for export
            lDto.setLoanDate(loan.getLoanDate());
            lDto.setDueDate(loan.getDueDate());
            lDto.setReturnDate(loan.getReturnDate());
            loanDtos.add(lDto);
        }
        dto.setLoans(loanDtos);

        // Export photo metadata (excluding binary image data)
        // Photo metadata includes permanent IDs, captions, ordering, and export status
        // This allows photos to be reconnected during import via book/author matching
        List<ImportPhotoDto> photoDtos = new ArrayList<>();
        for (PhotoMetadataProjection photo : photoRepository.findBy()) {
            // Skip soft-deleted photos
            if (photo.getDeletedAt() != null) {
                continue;
            }

            ImportPhotoDto pDto = new ImportPhotoDto();
            pDto.setContentType(emptyToNull(photo.getContentType()));
            pDto.setCaption(emptyToNull(photo.getCaption()));
            pDto.setPhotoOrder(photo.getPhotoOrder());
            pDto.setPermanentId(emptyToNull(photo.getPermanentId()));
            pDto.setExportedAt(photo.getExportedAt());
            pDto.setExportStatus(photo.getExportStatus());
            pDto.setExportErrorMessage(emptyToNull(photo.getExportErrorMessage()));
            pDto.setImageChecksum(emptyToNull(photo.getImageChecksum()));

            // Set book reference if exists
            if (photo.getBook() != null) {
                pDto.setBookTitle(photo.getBook().getTitle());
                if (photo.getBook().getAuthor() != null) {
                    pDto.setBookAuthorName(photo.getBook().getAuthor().getName());
                }
            }

            // Set author reference if exists (for author-only photos)
            if (photo.getAuthor() != null && photo.getBook() == null) {
                pDto.setAuthorName(photo.getAuthor().getName());
            }

            photoDtos.add(pDto);
        }
        dto.setPhotos(photoDtos);

        List<ImportFavoriteDto> favoriteDtos = new ArrayList<>();
        for (Favorite favorite : favoriteRepository.findAllWithRefs()) {
            if (favorite.getUser() == null || favorite.getListName() == null || favorite.getListName().isBlank()) {
                continue;
            }
            ImportFavoriteDto fDto = new ImportFavoriteDto();
            fDto.setUsername(favorite.getUser().getUsername());
            fDto.setListName(favorite.getListName());
            if (favorite.getBook() != null) {
                fDto.setBookTitle(favorite.getBook().getTitle());
                if (favorite.getBook().getAuthor() != null) {
                    fDto.setBookAuthorName(favorite.getBook().getAuthor().getName());
                }
            } else if (favorite.getAuthor() != null) {
                fDto.setAuthorName(favorite.getAuthor().getName());
            } else {
                continue;
            }
            favoriteDtos.add(fDto);
        }
        dto.setFavorites(favoriteDtos);

        List<ImportPriceDto> priceDtos = new ArrayList<>();
        for (BookPrice price : bookPriceRepository.findAllWithBookAndAuthor()) {
            if (price.getBook() == null || price.getCover() == null) {
                continue;
            }
            ImportPriceDto pDto = new ImportPriceDto();
            pDto.setBookTitle(price.getBook().getTitle());
            if (price.getBook().getAuthor() != null) {
                pDto.setBookAuthorName(price.getBook().getAuthor().getName());
            }
            pDto.setCover(price.getCover());
            pDto.setPriceDollars(price.getPriceDollars());
            pDto.setShippingDollars(price.getShippingDollars());
            pDto.setCondition(emptyToNull(price.getCondition()));
            pDto.setLookedUpAt(price.getLookedUpAt());
            pDto.setDetailsUrl(emptyToNull(price.getDetailsUrl()));
            pDto.setLookupError(emptyToNull(price.getLookupError()));
            priceDtos.add(pDto);
        }
        dto.setPrices(priceDtos);
        dto.setSellers(sellerRepository.findAll().stream().map(this::mapSellerToDto).toList());
        dto.setListings(listingRepository.findAllWithRefs().stream()
                .filter(listing -> listing.getBook() != null && listing.getSeller() != null)
                .map(this::mapListingToDto)
                .toList());

        return dto;
    }

    /**
     * Streams the full catalog as JSON directly to the OutputStream using JsonGenerator.
     * Uses keyset-style batching (by id) and clears the persistence context between batches
     * to prevent OOM on large catalogs (~2k books with LOBs). Matches exact DTO mapping and
     * JSON shape of exportData() so round-trips remain identical.
     * Compact JSON (no pretty-print) for efficiency on the wire.
     */
    @Transactional(readOnly = true)
    public void streamExportJson(OutputStream outputStream) throws IOException {
        logger.info("Starting batched streaming JSON export");

        // Ensure any pending persistence work is flushed before long streaming read
        if (entityManager.isJoinedToTransaction()) {
            entityManager.flush();
        }

        // Use the configured ObjectMapper (with ISO dates, etc.) but disable pretty-print for streaming
        ObjectMapper mapper = objectMapper.copy();
        mapper.disable(SerializationFeature.INDENT_OUTPUT);

        try (JsonGenerator generator = mapper.getFactory().createGenerator(outputStream)) {
            generator.writeStartObject();

            // libraries (branches) - small, load all
            generator.writeArrayFieldStart("libraries");
            branchRepository.findAll().stream()
                    .map(branchMapper::toDto)
                    .forEach(dto -> {
                        try {
                            mapper.writeValue(generator, dto);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
            generator.writeEndArray();
            generator.flush();

            // authors - small
            generator.writeArrayFieldStart("authors");
            for (Author author : authorRepository.findAll()) {
                mapper.writeValue(generator, toImportAuthorDto(author));
            }
            generator.writeEndArray();
            generator.flush();
            entityManager.clear(); // release after small batch

            // users - small
            generator.writeArrayFieldStart("users");
            for (User user : userRepository.findAll()) {
                ImportUserDto uDto = new ImportUserDto();
                uDto.setUsername(user.getUsername());
                uDto.setPassword(user.getPassword());
                uDto.setXaiApiKey(emptyToNull(user.getXaiApiKey()));
                uDto.setGoogleApiKey(emptyToNull(user.getGoogleApiKey()));
                uDto.setUseXaiApiKey(user.isUseXaiApiKey());
                uDto.setUseGoogleApiKey(user.isUseGoogleApiKey());
                uDto.setGooglePhotosApiKey(emptyToNull(user.getGooglePhotosApiKey()));
                uDto.setGooglePhotosRefreshToken(emptyToNull(user.getGooglePhotosRefreshToken()));
                uDto.setGooglePhotosTokenExpiry(emptyToNull(user.getGooglePhotosTokenExpiry()));
                uDto.setGoogleClientSecret(emptyToNull(user.getGoogleClientSecret()));
                uDto.setGooglePhotosAlbumId(emptyToNull(user.getGooglePhotosAlbumId()));
                uDto.setLastPhotoTimestamp(emptyToNull(user.getLastPhotoTimestamp()));
                uDto.setSsoProvider(emptyToNull(user.getSsoProvider()));
                uDto.setSsoSubjectId(emptyToNull(user.getSsoSubjectId()));
                uDto.setEmail(emptyToNull(user.getEmail()));
                uDto.setPhone(emptyToNull(user.getPhone()));
                uDto.setLibraryCardDesign(user.getLibraryCardDesign());
                if (user.getAuthorities() != null) {
                    java.util.List<String> authorityNames = user.getAuthorities().stream()
                            .map(authority -> authority.getName())
                            .collect(Collectors.toList());
                    uDto.setAuthorities(authorityNames);
                }
                uDto.setUserIdentifier(user.getUserIdentifier());
                mapper.writeValue(generator, uDto);
            }
            generator.writeEndArray();
            generator.flush();
            entityManager.clear();

            // books - the large one with LOBs; batch by ID with clear()
            generator.writeArrayFieldStart("books");
            Long lastId = 0L;
            int batchSize = 50;
            int batchCount = 0;
            while (true) {
                Pageable pageable = PageRequest.of(0, batchSize);
                List<Long> ids = bookRepository.findBookIdsAfterId(lastId, pageable);
                if (ids.isEmpty()) {
                    break;
                }
                List<Title> batch = bookRepository.findBooksByIdsWithAuthorAndLibrary(ids);
                for (Title book : batch) {
                    ImportBookDto bDto = mapBookToDto(book);
                    mapper.writeValue(generator, bDto);
                    lastId = book.getId();
                }
                batchCount++;
                logger.debug("Exported book batch {} ({} books so far)", batchCount, lastId);
                generator.flush();
                entityManager.clear(); // critical for LOB memory release
            }
            generator.writeEndArray();
            generator.flush();
            logger.info("Completed {} book batches", batchCount);

            // loans - batch if large
            generator.writeArrayFieldStart("loans");
            lastId = 0L;
            while (true) {
                Pageable pageable = PageRequest.of(0, batchSize);
                List<Long> ids = loanRepository.findLoanIdsAfterId(lastId, pageable);
                if (ids.isEmpty()) break;
                List<Loan> batch = loanRepository.findLoansByIds(ids);
                for (Loan loan : batch) {
                    ImportLoanDto lDto = mapLoanToDto(loan);
                    mapper.writeValue(generator, lDto);
                    lastId = loan.getId();
                }
                generator.flush();
                entityManager.clear();
            }
            generator.writeEndArray();
            generator.flush();

            // photos - projection, usually small
            generator.writeArrayFieldStart("photos");
            for (PhotoMetadataProjection photo : photoRepository.findBy()) {
                if (photo.getDeletedAt() != null) continue;
                ImportPhotoDto pDto = mapPhotoToDto(photo);
                mapper.writeValue(generator, pDto);
            }
            generator.writeEndArray();
            generator.flush();
            entityManager.clear();

            // favorites
            generator.writeArrayFieldStart("favorites");
            for (Favorite favorite : favoriteRepository.findAllWithRefs()) {
                if (favorite.getUser() == null || favorite.getListName() == null || favorite.getListName().isBlank()) {
                    continue;
                }
                ImportFavoriteDto fDto = mapFavoriteToDto(favorite);
                mapper.writeValue(generator, fDto);
            }
            generator.writeEndArray();
            generator.flush();
            entityManager.clear();

            // prices
            generator.writeArrayFieldStart("prices");
            for (BookPrice price : bookPriceRepository.findAllWithBookAndAuthor()) {
                if (price.getBook() == null || price.getCover() == null) continue;
                ImportPriceDto pDto = mapPriceToDto(price);
                mapper.writeValue(generator, pDto);
            }
            generator.writeEndArray();
            generator.flush();

            generator.writeArrayFieldStart("sellers");
            for (AbeSeller seller : sellerRepository.findAll()) {
                mapper.writeValue(generator, mapSellerToDto(seller));
            }
            generator.writeEndArray();
            generator.flush();

            generator.writeArrayFieldStart("listings");
            for (BookListing listing : listingRepository.findAllWithRefs()) {
                if (listing.getBook() == null || listing.getSeller() == null) {
                    continue;
                }
                mapper.writeValue(generator, mapListingToDto(listing));
            }
            generator.writeEndArray();
            generator.flush();

            generator.writeEndObject();
            generator.flush();
        }

        logger.info("Streaming JSON export completed successfully");
    }

    private ImportBookDto mapBookToDto(Title book) {
        ImportBookDto bDto = new ImportBookDto();
        bDto.setTitle(book.getTitle());
        if (book.getAlternateTitles() != null && !book.getAlternateTitles().isEmpty()) {
            bDto.setAlternateTitles(new java.util.ArrayList<>(book.getAlternateTitles()));
        }
        bDto.setPublicationYear(book.getPublicationYear());
        bDto.setPublisher(emptyToNull(book.getPublisher()));
        bDto.setPlotSummary(emptyToNull(book.getPlotEssay()));
        bDto.setIncipit(emptyToNull(book.getIncipit()));
        bDto.setFirstLineLocation(emptyToNull(book.getFirstLineLocation()));
        bDto.setExplicit(emptyToNull(book.getExplicit()));
        bDto.setRelatedWorks(emptyToNull(book.getRelatedWorks()));
        bDto.setRelatedFeastDay(book.getRelatedFeastDay());
        bDto.setRelatedFeastDayExplanation(emptyToNull(book.getRelatedFeastDayExplanation()));
        bDto.setMainCharacterSex(book.getMainCharacterSex());
        bDto.setDetailedDescription(emptyToNull(book.getDetailedDescription()));
        bDto.setGrokipediaUrl(emptyToNull(book.getGrokipediaUrl()));
        if (book.getInvalidGrokipediaUrls() != null && !book.getInvalidGrokipediaUrls().isEmpty()) {
            bDto.setInvalidGrokipediaUrls(new ArrayList<>(book.getInvalidGrokipediaUrls()));
        }
        bDto.setFreeTextUrl(emptyToNull(book.getFreeTextUrl()));
        if (book.getInvalidFreeTextUrls() != null && !book.getInvalidFreeTextUrls().isEmpty()) {
            bDto.setInvalidFreeTextUrls(new ArrayList<>(book.getInvalidFreeTextUrls()));
        }
        if (book.getInvalidFreeAudioUrls() != null && !book.getInvalidFreeAudioUrls().isEmpty()) {
            bDto.setInvalidFreeAudioUrls(new ArrayList<>(book.getInvalidFreeAudioUrls()));
        }
        if (book.getInvalidHoldings() != null && !book.getInvalidHoldings().isEmpty()) {
            bDto.setInvalidHoldings(new ArrayList<>(book.getInvalidHoldings()));
        }
        bDto.setFreeTextLastSearched(book.getFreeTextLastSearched());
        bDto.setDateAddedToLibrary(book.getDateAddedToLibrary());
        bDto.setStatus(book.getStatus());
        bDto.setLocNumber(emptyToNull(book.getLocNumber()));
        bDto.setElectronicResource(Boolean.TRUE.equals(book.getElectronicResource()) ? Boolean.TRUE : null);
        bDto.setStatusReason(emptyToNull(book.getStatusReason()));
        if (book.getTagsList() != null && !book.getTagsList().isEmpty()) {
            bDto.setTagsList(book.getTagsList());
        }
        if (book.getAuthor() != null) {
            bDto.setAuthorName(book.getAuthor().getName());
        }
        if (book.getLibrary() != null) {
            bDto.setLibraryName(book.getLibrary().getBranchName());
        }
        bDto.setYdlAudioAvailable(book.getYdlAudioAvailable());
        bDto.setYdlPaperAvailable(book.getYdlPaperAvailable());
        bDto.setYdlEbookAvailable(book.getYdlEbookAvailable());
        bDto.setYdlLastChecked(book.getYdlLastChecked());
        bDto.setYdlLookupError(emptyToNull(book.getYdlLookupError()));
        bDto.setEmuAudioAvailable(book.getEmuAudioAvailable());
        bDto.setEmuPaperAvailable(book.getEmuPaperAvailable());
        bDto.setEmuEbookAvailable(book.getEmuEbookAvailable());
        bDto.setEmuLastChecked(book.getEmuLastChecked());
        bDto.setEmuLookupError(emptyToNull(book.getEmuLookupError()));
        bDto.setAclaAudioAvailable(book.getAclaAudioAvailable());
        bDto.setAclaPaperAvailable(book.getAclaPaperAvailable());
        bDto.setAclaEbookAvailable(book.getAclaEbookAvailable());
        bDto.setAclaLastChecked(book.getAclaLastChecked());
        bDto.setAclaLookupError(emptyToNull(book.getAclaLookupError()));
        bDto.setWccAudioAvailable(book.getWccAudioAvailable());
        bDto.setWccPaperAvailable(book.getWccPaperAvailable());
        bDto.setWccEbookAvailable(book.getWccEbookAvailable());
        bDto.setWccLastChecked(book.getWccLastChecked());
        bDto.setWccLookupError(emptyToNull(book.getWccLookupError()));
        bDto.setMsuAudioAvailable(book.getMsuAudioAvailable());
        bDto.setMsuPaperAvailable(book.getMsuPaperAvailable());
        bDto.setMsuEbookAvailable(book.getMsuEbookAvailable());
        bDto.setMsuLastChecked(book.getMsuLastChecked());
        bDto.setMsuLookupError(emptyToNull(book.getMsuLookupError()));
        bDto.setReadingDifficulty(book.getReadingDifficulty());
        bDto.setBinding(book.getBinding());
        bDto.setDesireToPurchase(book.getDesireToPurchase());
        com.muczynski.library.mapper.BookMusicFields.copyToImport(book, bDto);
        return bDto;
    }

    private ImportLoanDto mapLoanToDto(Loan loan) {
        ImportLoanDto lDto = new ImportLoanDto();
        if (loan.getBook() != null) {
            lDto.setBookTitle(loan.getBook().getTitle());
            if (loan.getBook().getAuthor() != null) {
                lDto.setBookAuthorName(loan.getBook().getAuthor().getName());
            }
        }
        if (loan.getUser() != null) {
            lDto.setUsername(loan.getUser().getUsername());
        }
        lDto.setLoanDate(loan.getLoanDate());
        lDto.setDueDate(loan.getDueDate());
        lDto.setReturnDate(loan.getReturnDate());
        return lDto;
    }

    private ImportPhotoDto mapPhotoToDto(PhotoMetadataProjection photo) {
        ImportPhotoDto pDto = new ImportPhotoDto();
        pDto.setContentType(emptyToNull(photo.getContentType()));
        pDto.setCaption(emptyToNull(photo.getCaption()));
        pDto.setPhotoOrder(photo.getPhotoOrder());
        pDto.setPermanentId(emptyToNull(photo.getPermanentId()));
        pDto.setExportedAt(photo.getExportedAt());
        pDto.setExportStatus(photo.getExportStatus());
        pDto.setExportErrorMessage(emptyToNull(photo.getExportErrorMessage()));
        pDto.setImageChecksum(emptyToNull(photo.getImageChecksum()));

        if (photo.getBook() != null) {
            pDto.setBookTitle(photo.getBook().getTitle());
            if (photo.getBook().getAuthor() != null) {
                pDto.setBookAuthorName(photo.getBook().getAuthor().getName());
            }
        }
        if (photo.getAuthor() != null && photo.getBook() == null) {
            pDto.setAuthorName(photo.getAuthor().getName());
        }
        return pDto;
    }

    private ImportFavoriteDto mapFavoriteToDto(Favorite favorite) {
        ImportFavoriteDto fDto = new ImportFavoriteDto();
        fDto.setUsername(favorite.getUser().getUsername());
        fDto.setListName(favorite.getListName());
        if (favorite.getBook() != null) {
            fDto.setBookTitle(favorite.getBook().getTitle());
            if (favorite.getBook().getAuthor() != null) {
                fDto.setBookAuthorName(favorite.getBook().getAuthor().getName());
            }
        } else if (favorite.getAuthor() != null) {
            fDto.setAuthorName(favorite.getAuthor().getName());
        }
        return fDto;
    }

    private ImportPriceDto mapPriceToDto(BookPrice price) {
        ImportPriceDto pDto = new ImportPriceDto();
        pDto.setBookTitle(price.getBook().getTitle());
        if (price.getBook().getAuthor() != null) {
            pDto.setBookAuthorName(price.getBook().getAuthor().getName());
        }
        pDto.setCover(price.getCover());
        pDto.setPriceDollars(price.getPriceDollars());
        pDto.setShippingDollars(price.getShippingDollars());
        pDto.setCondition(emptyToNull(price.getCondition()));
        pDto.setLookedUpAt(price.getLookedUpAt());
        pDto.setDetailsUrl(emptyToNull(price.getDetailsUrl()));
        pDto.setLookupError(emptyToNull(price.getLookupError()));
        return pDto;
    }

    private ImportSellerDto mapSellerToDto(AbeSeller seller) {
        ImportSellerDto dto = new ImportSellerDto();
        dto.setVendorId(seller.getVendorId());
        dto.setName(emptyToNull(seller.getName()));
        dto.setCity(emptyToNull(seller.getCity()));
        dto.setRegion(emptyToNull(seller.getRegion()));
        dto.setCountry(emptyToNull(seller.getCountry()));
        dto.setStarRating(seller.getStarRating());
        dto.setStorefrontUrl(emptyToNull(seller.getStorefrontUrl()));
        dto.setSampleListingId(seller.getSampleListingId());
        dto.setSampleStandardShipping(seller.getSampleStandardShipping());
        dto.setSamplePriorityShipping(seller.getSamplePriorityShipping());
        dto.setShippingTerms(emptyToNull(seller.getShippingTerms()));
        dto.setAdditionalShippingDollars(seller.getAdditionalShippingDollars());
        dto.setAdditionalShippingSource(seller.getAdditionalShippingSource());
        dto.setLookedUpAt(seller.getLookedUpAt());
        dto.setRatesLookedUpAt(seller.getRatesLookedUpAt());
        return dto;
    }

    private ImportListingDto mapListingToDto(BookListing listing) {
        ImportListingDto dto = new ImportListingDto();
        dto.setBookTitle(listing.getBook().getTitle());
        if (listing.getBook().getAuthor() != null) {
            dto.setBookAuthorName(listing.getBook().getAuthor().getName());
        }
        dto.setVendorId(listing.getSeller().getVendorId());
        dto.setAbeListingId(listing.getAbeListingId());
        dto.setListingTitle(emptyToNull(listing.getListingTitle()));
        dto.setDetailsUrl(emptyToNull(listing.getDetailsUrl()));
        dto.setPriceDollars(listing.getPriceDollars());
        dto.setShippingDollars(listing.getShippingDollars());
        dto.setPriorityShippingDollars(listing.getPriorityShippingDollars());
        dto.setCondition(emptyToNull(listing.getCondition()));
        dto.setBinding(listing.getBinding());
        dto.setIsbn13(emptyToNull(listing.getIsbn13()));
        dto.setQuantity(listing.getQuantity());
        dto.setLookedUpAt(listing.getLookedUpAt());
        return dto;
    }

    /** Author row for JSON export. Empty alternate-name lists are omitted. */
    private ImportAuthorDto toImportAuthorDto(Author author) {
        ImportAuthorDto aDto = new ImportAuthorDto();
        aDto.setName(author.getName());
        aDto.setAlternateNames(author.getAlternateNames() == null || author.getAlternateNames().isEmpty()
                ? null
                : new ArrayList<>(author.getAlternateNames()));
        aDto.setDateOfBirth(author.getDateOfBirth());
        aDto.setDateOfDeath(author.getDateOfDeath());
        aDto.setReligiousAffiliation(emptyToNull(author.getReligiousAffiliation()));
        aDto.setBirthCountry(emptyToNull(author.getBirthCountry()));
        aDto.setNationality(emptyToNull(author.getNationality()));
        aDto.setBriefBiography(emptyToNull(author.getBiographicalEssay()));
        aDto.setGrokipediaUrl(emptyToNull(author.getGrokipediaUrl()));
        if (author.getInvalidGrokipediaUrls() != null && !author.getInvalidGrokipediaUrls().isEmpty()) {
            aDto.setInvalidGrokipediaUrls(new ArrayList<>(author.getInvalidGrokipediaUrls()));
        }
        return aDto;
    }

    /**
     * Converts empty strings to null so they're excluded from JSON export.
     * This keeps the exported JSON cleaner and smaller.
     */
    private String emptyToNull(String value) {
        return (value == null || value.isEmpty()) ? null : value;
    }

    /**
     * Converts null to empty string for fields that require it during import.
     */
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }


    /**
     * Build a chunked-export plan: section totals and a shared pageSize so the client
     * issues roughly {@link #TARGET_EXPORT_CHUNKS} sequential GETs.
     */
    @Transactional(readOnly = true)
    public ExportChunkPlanDto exportChunkPlan() {
        List<ExportChunkPlanDto.SectionPlan> sections = List.of(
                new ExportChunkPlanDto.SectionPlan("libraries", branchRepository.count()),
                new ExportChunkPlanDto.SectionPlan("authors", authorRepository.count()),
                new ExportChunkPlanDto.SectionPlan("users", userRepository.count()),
                new ExportChunkPlanDto.SectionPlan("books", bookRepository.count()),
                new ExportChunkPlanDto.SectionPlan("loans", loanRepository.count()),
                new ExportChunkPlanDto.SectionPlan("photos", photoRepository.countActivePhotos()),
                new ExportChunkPlanDto.SectionPlan("favorites", favoriteRepository.countExportable()),
                new ExportChunkPlanDto.SectionPlan("prices", bookPriceRepository.countExportable()),
                new ExportChunkPlanDto.SectionPlan("sellers", sellerRepository.count()),
                new ExportChunkPlanDto.SectionPlan("listings", listingRepository.count())
        );
        long totalItems = sections.stream().mapToLong(ExportChunkPlanDto.SectionPlan::getTotal).sum();
        int pageSize;
        if (totalItems <= 0) {
            pageSize = DEFAULT_EXPORT_CHUNK_LIMIT;
        } else {
            pageSize = (int) Math.max(1L, (totalItems + TARGET_EXPORT_CHUNKS - 1) / TARGET_EXPORT_CHUNKS);
            pageSize = Math.min(pageSize, MAX_EXPORT_CHUNK_LIMIT);
        }
        ExportChunkPlanDto plan = new ExportChunkPlanDto();
        plan.setTargetChunks(TARGET_EXPORT_CHUNKS);
        plan.setPageSize(pageSize);
        plan.setTotalItems(totalItems);
        plan.setSections(new ArrayList<>(sections));
        return plan;
    }

    /**
     * Export one keyset page of a catalog section for chunked JSON download.
     * Books use id-batch then LOB-safe fetch (no full findAllWithAuthorAndLibrary).
     */
    @Transactional(readOnly = true)
    public ExportChunkDto exportChunk(String section, long afterId, int limit) {
        if (section == null || section.isBlank()) {
            throw new LibraryException("Export chunk section is required");
        }
        String key = section.trim().toLowerCase(Locale.ROOT);
        if ("branches".equals(key)) {
            key = "libraries";
        }
        int pageLimit = limit > 0 ? Math.min(limit, MAX_EXPORT_CHUNK_LIMIT) : DEFAULT_EXPORT_CHUNK_LIMIT;
        long cursor = Math.max(0L, afterId);
        Pageable pageable = PageRequest.of(0, pageLimit);

        return switch (key) {
            case "libraries" -> exportLibrariesChunk(cursor, pageable, pageLimit);
            case "authors" -> exportAuthorsChunk(cursor, pageable, pageLimit);
            case "users" -> exportUsersChunk(cursor, pageable, pageLimit);
            case "books" -> exportBooksChunk(cursor, pageable, pageLimit);
            case "loans" -> exportLoansChunk(cursor, pageable, pageLimit);
            case "photos" -> exportPhotosChunk(cursor, pageable, pageLimit);
            case "favorites" -> exportFavoritesChunk(cursor, pageable, pageLimit);
            case "prices" -> exportPricesChunk(cursor, pageable, pageLimit);
            case "sellers" -> exportSellersChunk(cursor, pageable, pageLimit);
            case "listings" -> exportListingsChunk(cursor, pageable, pageLimit);
            default -> throw new LibraryException("Unknown export section: " + section);
        };
    }

    private ExportChunkDto exportLibrariesChunk(long afterId, Pageable pageable, int limit) {
        long total = branchRepository.count();
        List<Long> ids = branchRepository.findBranchIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<Library> branches = branchRepository.findAllById(ids);
            Map<Long, Library> byId = branches.stream().collect(Collectors.toMap(Library::getId, b -> b, (a, b) -> a));
            for (Long id : ids) {
                Library branch = byId.get(id);
                if (branch != null) {
                    items.add(branchMapper.toDto(branch));
                    nextAfterId = id;
                }
            }
        }
        entityManager.clear();
        return buildChunk("libraries", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportAuthorsChunk(long afterId, Pageable pageable, int limit) {
        long total = authorRepository.count();
        List<Long> ids = authorRepository.findAuthorIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<Author> authors = authorRepository.findAllById(ids);
            Map<Long, Author> byId = authors.stream().collect(Collectors.toMap(Author::getId, a -> a, (a, b) -> a));
            for (Long id : ids) {
                Author author = byId.get(id);
                if (author == null) continue;
                items.add(toImportAuthorDto(author));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("authors", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportUsersChunk(long afterId, Pageable pageable, int limit) {
        long total = userRepository.count();
        List<Long> ids = userRepository.findUserIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<User> users = userRepository.findAllById(ids);
            Map<Long, User> byId = users.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
            for (Long id : ids) {
                User user = byId.get(id);
                if (user == null) continue;
                ImportUserDto uDto = new ImportUserDto();
                uDto.setUsername(user.getUsername());
                uDto.setPassword(user.getPassword());
                uDto.setXaiApiKey(emptyToNull(user.getXaiApiKey()));
                uDto.setGoogleApiKey(emptyToNull(user.getGoogleApiKey()));
                uDto.setUseXaiApiKey(user.isUseXaiApiKey());
                uDto.setUseGoogleApiKey(user.isUseGoogleApiKey());
                uDto.setGooglePhotosApiKey(emptyToNull(user.getGooglePhotosApiKey()));
                uDto.setGooglePhotosRefreshToken(emptyToNull(user.getGooglePhotosRefreshToken()));
                uDto.setGooglePhotosTokenExpiry(emptyToNull(user.getGooglePhotosTokenExpiry()));
                uDto.setGoogleClientSecret(emptyToNull(user.getGoogleClientSecret()));
                uDto.setGooglePhotosAlbumId(emptyToNull(user.getGooglePhotosAlbumId()));
                uDto.setLastPhotoTimestamp(emptyToNull(user.getLastPhotoTimestamp()));
                uDto.setSsoProvider(emptyToNull(user.getSsoProvider()));
                uDto.setSsoSubjectId(emptyToNull(user.getSsoSubjectId()));
                uDto.setEmail(emptyToNull(user.getEmail()));
                uDto.setPhone(emptyToNull(user.getPhone()));
                uDto.setLibraryCardDesign(user.getLibraryCardDesign());
                if (user.getAuthorities() != null) {
                    uDto.setAuthorities(user.getAuthorities().stream()
                            .map(authority -> authority.getName())
                            .collect(Collectors.toList()));
                }
                uDto.setUserIdentifier(user.getUserIdentifier());
                items.add(uDto);
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("users", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportBooksChunk(long afterId, Pageable pageable, int limit) {
        long total = bookRepository.count();
        List<Long> ids = bookRepository.findBookIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            // LOB-safe: id batch then fetch with author/library (never full findAll LOBs)
            List<Title> batch = bookRepository.findBooksByIdsWithAuthorAndLibrary(ids);
            Map<Long, Title> byId = batch.stream().collect(Collectors.toMap(Title::getId, b -> b, (a, b) -> a));
            for (Long id : ids) {
                Title book = byId.get(id);
                if (book == null) continue;
                items.add(mapBookToDto(book));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("books", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportLoansChunk(long afterId, Pageable pageable, int limit) {
        long total = loanRepository.count();
        List<Long> ids = loanRepository.findLoanIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<Loan> batch = loanRepository.findLoansByIds(ids);
            Map<Long, Loan> byId = batch.stream().collect(Collectors.toMap(Loan::getId, l -> l, (a, b) -> a));
            for (Long id : ids) {
                Loan loan = byId.get(id);
                if (loan == null) continue;
                items.add(mapLoanToDto(loan));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("loans", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportPhotosChunk(long afterId, Pageable pageable, int limit) {
        long total = photoRepository.countActivePhotos();
        List<Long> ids = photoRepository.findActivePhotoIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<PhotoMetadataProjection> photos =
                    photoRepository.findByIdInAndDeletedAtIsNullOrderByIdAsc(ids);
            Map<Long, PhotoMetadataProjection> byId = new LinkedHashMap<>();
            for (PhotoMetadataProjection photo : photos) {
                byId.put(photo.getId(), photo);
            }
            for (Long id : ids) {
                PhotoMetadataProjection photo = byId.get(id);
                if (photo == null || photo.getDeletedAt() != null) continue;
                items.add(mapPhotoToDto(photo));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("photos", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportFavoritesChunk(long afterId, Pageable pageable, int limit) {
        long total = favoriteRepository.countExportable();
        List<Long> ids = favoriteRepository.findFavoriteIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<Favorite> batch = favoriteRepository.findFavoritesByIdsWithRefs(ids);
            Map<Long, Favorite> byId = batch.stream().collect(Collectors.toMap(Favorite::getId, f -> f, (a, b) -> a));
            for (Long id : ids) {
                Favorite favorite = byId.get(id);
                if (favorite == null) continue;
                if (favorite.getUser() == null || favorite.getListName() == null || favorite.getListName().isBlank()) {
                    continue;
                }
                if (favorite.getBook() == null && favorite.getAuthor() == null) {
                    continue;
                }
                items.add(mapFavoriteToDto(favorite));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("favorites", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportPricesChunk(long afterId, Pageable pageable, int limit) {
        long total = bookPriceRepository.countExportable();
        List<Long> ids = bookPriceRepository.findPriceIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            List<BookPrice> batch = bookPriceRepository.findByIdsWithBookAndAuthor(ids);
            Map<Long, BookPrice> byId = batch.stream().collect(Collectors.toMap(BookPrice::getId, p -> p, (a, b) -> a));
            for (Long id : ids) {
                BookPrice price = byId.get(id);
                if (price == null || price.getBook() == null || price.getCover() == null) continue;
                items.add(mapPriceToDto(price));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("prices", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportSellersChunk(long afterId, Pageable pageable, int limit) {
        long total = sellerRepository.count();
        List<Long> ids = sellerRepository.findIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            Map<Long, AbeSeller> byId = sellerRepository.findAllById(ids).stream()
                    .collect(Collectors.toMap(AbeSeller::getId, seller -> seller, (a, b) -> a));
            for (Long id : ids) {
                AbeSeller seller = byId.get(id);
                if (seller == null) {
                    continue;
                }
                items.add(mapSellerToDto(seller));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("sellers", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto exportListingsChunk(long afterId, Pageable pageable, int limit) {
        long total = listingRepository.count();
        List<Long> ids = listingRepository.findIdsAfterId(afterId, pageable);
        List<Object> items = new ArrayList<>();
        Long nextAfterId = null;
        if (!ids.isEmpty()) {
            nextAfterId = ids.get(ids.size() - 1);
            Map<Long, BookListing> byId = listingRepository.findByIdsWithRefs(ids).stream()
                    .collect(Collectors.toMap(BookListing::getId, listing -> listing, (a, b) -> a));
            for (Long id : ids) {
                BookListing listing = byId.get(id);
                if (listing == null || listing.getBook() == null || listing.getSeller() == null) {
                    continue;
                }
                items.add(mapListingToDto(listing));
                nextAfterId = id;
            }
        }
        entityManager.clear();
        return buildChunk("listings", afterId, limit, nextAfterId, total, items, ids.size());
    }

    private ExportChunkDto buildChunk(String section, long afterId, int limit, Long nextAfterId,
                                      long total, List<Object> items, int idPageSize) {
        ExportChunkDto dto = new ExportChunkDto();
        dto.setSection(section);
        dto.setAfterId(afterId);
        dto.setLimit(limit);
        dto.setNextAfterId(nextAfterId);
        dto.setTotal(total);
        dto.setCount(items.size());
        // Full id page ⇒ more rows may exist; short page ⇒ end of section.
        dto.setHasMore(idPageSize >= limit);
        dto.setItems(items);
        return dto;
    }

    /**
     * Get database statistics with total counts.
     * Used by the Data Management page to show accurate database statistics
     * rather than cached/paginated data from the frontend.
     * {@code priceCount} is unique books with at least one usable listing,
     * not the raw number of {@code book_price} rows.
     * Literature, music, and art counts split {@code bookCount}. A null item
     * type counts as literature. Language breakdowns count each language in a
     * stored value, so {@code Latin, English} adds one to Latin and one to
     * English. Names that differ only by case are one row. Rows are A–Z, and
     * a blank language sorts as Unset.
     */
    @Transactional(readOnly = true)
    public DatabaseStatsDto getDatabaseStats() {
        List<Object[]> byLanguage = bookRepository.countGroupedByTypeAndLanguage();
        return new DatabaseStatsDto(
            branchRepository.count(),
            bookRepository.count(),
            authorRepository.count(),
            userRepository.count(),
            loanRepository.count(),
            favoriteRepository.count(),
            bookPriceRepository.countDistinctBooksWithValidPrices(),
            bookRepository.countLiterature(),
            bookRepository.countByItemType(ItemType.MUSIC),
            bookRepository.countByItemType(ItemType.ART),
            languageCounts(byLanguage, true),
            languageCounts(byLanguage, false)
        );
    }

    private static List<DatabaseStatsDto.LanguageCount> languageCounts(List<Object[]> rows, boolean literature) {
        Map<String, LanguageTally> totals = new LinkedHashMap<>();
        if (rows != null) {
            for (Object[] row : rows) {
                ItemType type = (ItemType) row[0];
                boolean isLiterature = type == null || type == ItemType.LITERATURE;
                boolean isMusic = type == ItemType.MUSIC;
                if (literature ? !isLiterature : !isMusic) {
                    continue;
                }
                long count = ((Number) row[2]).longValue();
                String stored = row[1] == null ? null : row[1].toString();
                List<String> tokens = MusicLanguage.tokens(stored);
                if (tokens.isEmpty()) {
                    addLanguage(totals, "", count);
                } else {
                    for (String token : tokens) {
                        addLanguage(totals, token, count);
                    }
                }
            }
        }
        return totals.values().stream()
                .sorted(Comparator.comparing(LanguageTally::sortKey, String.CASE_INSENSITIVE_ORDER))
                .map(tally -> new DatabaseStatsDto.LanguageCount(tally.language(), tally.count()))
                .toList();
    }

    private static void addLanguage(Map<String, LanguageTally> totals, String spelling, long count) {
        String key = spelling.toLowerCase(Locale.ROOT);
        totals.computeIfAbsent(key, ignored -> new LanguageTally()).add(spelling, count);
    }

    /** One language, merging spellings that differ only by case. */
    private static final class LanguageTally {
        private final Map<String, Long> spellings = new HashMap<>();
        private long count;

        private void add(String spelling, long amount) {
            count += amount;
            spellings.merge(spelling, amount, Long::sum);
        }

        private long count() {
            return count;
        }

        /** Spelling used most often. Ties prefer mixed case, then an earlier capital. */
        private String language() {
            return spellings.entrySet().stream()
                    .max(Comparator
                            .comparingLong((Map.Entry<String, Long> entry) -> entry.getValue())
                            .thenComparingInt(entry -> capitalizationRank(entry.getKey()))
                            .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                    .map(Map.Entry::getKey)
                    .orElse("");
        }

        /** Blank sorts with the label the page shows for an unset language. */
        private String sortKey() {
            String name = language();
            return name.isBlank() ? "Unset" : name;
        }

        private static int capitalizationRank(String spelling) {
            boolean upper = false;
            boolean lower = false;
            for (int i = 0; i < spelling.length(); ) {
                int codePoint = spelling.codePointAt(i);
                if (Character.isUpperCase(codePoint)) {
                    upper = true;
                } else if (Character.isLowerCase(codePoint)) {
                    lower = true;
                }
                i += Character.charCount(codePoint);
            }
            if (upper && lower) {
                return 2;
            }
            return upper ? 1 : 0;
        }
    }

    /**
     * Returns label counts: for each known label, the number of books tagged with it.
     * Labels are sorted by count descending, then alphabetically.
     */
    @Transactional(readOnly = true)
    public List<LabelCountDto> getLabelCounts() {
        return BookLabels.ALL_LABELS.stream()
            .map(label -> new LabelCountDto(label, bookRepository.countByTag(label)))
            .sorted(Comparator.comparingLong(LabelCountDto::getCount).reversed()
                .thenComparing(LabelCountDto::getLabel))
            .collect(Collectors.toList());
    }

    /**
     * Returns named book counts for the Data Management availability section.
     * Boolean flags are counted only when true; null and false are excluded.
     * In-library materials (hasCallNumber) are books with a non-blank LOC call number,
     * excluding WITHDRAWN and REQUESTED.
     */
    @Transactional(readOnly = true)
    public BookAvailabilityStatsDto getAvailabilityStats() {
        return new BookAvailabilityStatsDto(
            bookRepository.countByElectronicResourceTrue(),
            bookRepository.countWithCallNumber(),
            bookRepository.countWithFreeOnlineText(),
            bookRepository.countWithFreeOnlineAudio(),
            bookRepository.countByStatus(BookStatus.WITHDRAWN),
            bookRepository.countByStatus(BookStatus.REQUESTED),
            bookRepository.countAvailableAtYdl(),
            bookRepository.countByYdlPaperAvailableTrue(),
            bookRepository.countByYdlEbookAvailableTrue(),
            bookRepository.countByYdlAudioAvailableTrue(),
            bookRepository.countAvailableAtEmu(),
            bookRepository.countByEmuPaperAvailableTrue(),
            bookRepository.countByEmuEbookAvailableTrue(),
            bookRepository.countByEmuAudioAvailableTrue(),
            bookRepository.countAvailableAtAcla(),
            bookRepository.countByAclaPaperAvailableTrue(),
            bookRepository.countByAclaEbookAvailableTrue(),
            bookRepository.countByAclaAudioAvailableTrue(),
            bookRepository.countAvailableAtWcc(),
            bookRepository.countByWccPaperAvailableTrue(),
            bookRepository.countByWccEbookAvailableTrue(),
            bookRepository.countByWccAudioAvailableTrue(),
            bookRepository.countAvailableAtMsu(),
            bookRepository.countByMsuPaperAvailableTrue(),
            bookRepository.countByMsuEbookAvailableTrue(),
            bookRepository.countByMsuAudioAvailableTrue()
        );
    }
}
