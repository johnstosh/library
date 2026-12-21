/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.*;
import com.muczynski.library.exception.AbeBooksRateLimitedException;
import com.muczynski.library.repository.*;
import com.muczynski.library.service.BookPriceService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for ImportController that test actual database queries.
 * These tests verify that the N+1 query optimizations work correctly and
 * all relationships are properly loaded.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ImportControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BranchRepository branchRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private PhotoRepository photoRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private BookPriceRepository bookPriceRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private Library testLibrary;
    private Author testAuthor;
    private Title testBook;
    private User testUser;
    private Authority testAuthority;

    @BeforeEach
    void setUp() {
        // Create test library
        testLibrary = new Library();
        testLibrary.setBranchName("Test Library");
        testLibrary.setLibrarySystemName("Test Library System");
        testLibrary = branchRepository.save(testLibrary);

        // Create test author
        testAuthor = new Author();
        testAuthor.setName("Test Author");
        testAuthor.setDateOfBirth(LocalDate.of(1950, 1, 1));
        testAuthor.setBirthCountry("USA");
        testAuthor.setNationality("American");
        testAuthor = authorRepository.save(testAuthor);

        // Create test book with author and library
        testBook = new Title();
        testBook.setTitle("Test Book");
        testBook.setPublicationYear(2020);
        testBook.setPublisher("Test Publisher");
        testBook.setPlotEssay("A test book summary");
        testBook.setDateAddedToLibrary(LocalDateTime.now());
        testBook.setStatus(BookStatus.ACTIVE);
        testBook.setLocNumber("PS3000.T47");
        testBook.setAuthor(testAuthor);
        testBook.setLibrary(testLibrary);
        testBook = bookRepository.save(testBook);

        // Get existing LIBRARIAN authority from data-base.sql
        testAuthority = authorityRepository.findByName("LIBRARIAN")
                .orElseThrow(() -> new RuntimeException("LIBRARIAN authority not found"));

        // Create test user with authorities
        testUser = new User();
        testUser.setUserIdentifier("test-user-id");
        testUser.setUsername("testuser");
        testUser.setPassword("$2a$10$hashedpassword");
        Set<Authority> authorities = new HashSet<>();
        authorities.add(testAuthority);
        testUser.setAuthorities(authorities);
        testUser = userRepository.save(testUser);
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_WithCompleteData() throws Exception {
        // This test verifies that export works with books having author and library associations
        // New format: books export authorName (string reference) instead of embedded author object
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.libraries", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.authors", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.books", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.users", hasSize(greaterThanOrEqualTo(1))))
                // Verify book has authorName (string reference) and libraryName
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].authorName", hasItem("Test Author")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].libraryName", hasItem("Test Library")));
                // Note: embedded author object is omitted via @JsonInclude(NON_NULL)
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_WithLoans() throws Exception {
        // Create a loan that references book and user
        Loan loan = new Loan();
        loan.setBook(testBook);
        loan.setUser(testUser);
        loan.setLoanDate(LocalDate.now());
        loan.setDueDate(LocalDate.now().plusWeeks(2));
        loanRepository.save(loan);

        // This test verifies that loans export reference fields (new format)
        // instead of embedded book/user objects
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loans", hasSize(greaterThanOrEqualTo(1))))
                // Verify loan has reference fields (new format)
                .andExpect(jsonPath("$.loans[0].bookTitle", notNullValue()))
                .andExpect(jsonPath("$.loans[0].bookAuthorName", notNullValue()))
                .andExpect(jsonPath("$.loans[0].username", notNullValue()))
                // Verify embedded objects are NOT included (new format)
                .andExpect(jsonPath("$.loans[0].book").doesNotExist())
                .andExpect(jsonPath("$.loans[0].user").doesNotExist());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_WithPhotos() throws Exception {
        // Create a photo for the book
        Photo bookPhoto = new Photo();
        bookPhoto.setBook(testBook);
        bookPhoto.setAuthor(testAuthor);
        bookPhoto.setContentType("image/jpeg");
        bookPhoto.setCaption("Test book cover");
        bookPhoto.setPhotoOrder(1);
        bookPhoto.setPermanentId("test-permanent-id");
        photoRepository.save(bookPhoto);

        // Create an author-only photo
        Photo authorPhoto = new Photo();
        authorPhoto.setAuthor(testAuthor);
        authorPhoto.setContentType("image/png");
        authorPhoto.setCaption("Author portrait");
        authorPhoto.setPhotoOrder(1);
        photoRepository.save(authorPhoto);

        // Photo metadata IS exported in JSON export (binary data excluded)
        // This test verifies that photos field includes metadata with permanent IDs
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos", hasSize(2)))
                // Verify book photo metadata
                .andExpect(jsonPath("$.photos[?(@.permanentId=='test-permanent-id')].contentType", hasItem("image/jpeg")))
                .andExpect(jsonPath("$.photos[?(@.permanentId=='test-permanent-id')].caption", hasItem("Test book cover")))
                .andExpect(jsonPath("$.photos[?(@.permanentId=='test-permanent-id')].bookTitle", hasItem("Test Book")))
                .andExpect(jsonPath("$.photos[?(@.permanentId=='test-permanent-id')].bookAuthorName", hasItem("Test Author")))
                // Verify author-only photo metadata
                .andExpect(jsonPath("$.photos[?(@.caption=='Author portrait')].contentType", hasItem("image/png")))
                .andExpect(jsonPath("$.photos[?(@.caption=='Author portrait')].authorName", hasItem("Test Author")));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_WithMultipleBooks() throws Exception {
        // Create additional books to test bulk loading
        for (int i = 1; i <= 5; i++) {
            Author author = new Author();
            author.setName("Author " + i);
            author = authorRepository.save(author);

            Title book = new Title();
            book.setTitle("Book " + i);
            book.setPublicationYear(2020 + i);
            book.setDateAddedToLibrary(LocalDateTime.now());
            book.setStatus(BookStatus.ACTIVE);
            book.setAuthor(author);
            book.setLibrary(testLibrary);
            bookRepository.save(book);
        }

        // This test verifies that multiple books are exported efficiently
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.books", hasSize(greaterThanOrEqualTo(6))))
                .andExpect(jsonPath("$.authors", hasSize(greaterThanOrEqualTo(6))));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_WithMultipleLoans() throws Exception {
        // Create multiple loans to test bulk loading of nested associations
        for (int i = 1; i <= 3; i++) {
            User user = new User();
            user.setUserIdentifier("user-" + i);
            user.setUsername("user" + i);
            user.setPassword("$2a$10$hash" + i);
            Set<Authority> authorities = new HashSet<>();
            authorities.add(testAuthority);
            user.setAuthorities(authorities);
            user = userRepository.save(user);

            Loan loan = new Loan();
            loan.setBook(testBook);
            loan.setUser(user);
            loan.setLoanDate(LocalDate.now().minusDays(i));
            loan.setDueDate(LocalDate.now().plusWeeks(2));
            loanRepository.save(loan);
        }

        // This test verifies that multiple loans with all associations are loaded efficiently
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loans", hasSize(greaterThanOrEqualTo(3))))
                .andExpect(jsonPath("$.users", hasSize(greaterThanOrEqualTo(4))));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_BookWithoutAuthor() throws Exception {
        // Create a book without an author
        Title bookNoAuthor = new Title();
        bookNoAuthor.setTitle("Anonymous Book");
        bookNoAuthor.setPublicationYear(2021);
        bookNoAuthor.setDateAddedToLibrary(LocalDateTime.now());
        bookNoAuthor.setStatus(BookStatus.ACTIVE);
        bookNoAuthor.setLibrary(testLibrary);
        // No author set
        bookRepository.save(bookNoAuthor);

        // This test verifies that books without authors are exported correctly (new format)
        // authorName field is omitted when null (via @JsonInclude(NON_NULL))
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.books[?(@.title=='Anonymous Book')]", hasSize(1)))
                .andExpect(jsonPath("$.books[?(@.title=='Anonymous Book')].libraryName", hasItem("Test Library")));
                // Note: authorName is omitted from JSON when null via @JsonInclude(NON_NULL)
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_UserWithMultipleAuthorities() throws Exception {
        // Create additional authority
        Authority adminAuthority = com.muczynski.library.TestEntityHelper.findOrCreateAuthority(authorityRepository, "ADMIN");

        // Create user with multiple authorities
        User multiAuthorityUser = new User();
        multiAuthorityUser.setUserIdentifier("multi-authority-user");
        multiAuthorityUser.setUsername("multiauthorityuser");
        multiAuthorityUser.setPassword("$2a$10$hashedpw");
        Set<Authority> authorities = new HashSet<>();
        authorities.add(testAuthority);
        authorities.add(adminAuthority);
        multiAuthorityUser.setAuthorities(authorities);
        userRepository.save(multiAuthorityUser);

        // Create a loan for this user
        Loan loan = new Loan();
        loan.setBook(testBook);
        loan.setUser(multiAuthorityUser);
        loan.setLoanDate(LocalDate.now());
        loan.setDueDate(LocalDate.now().plusWeeks(2));
        loanRepository.save(loan);

        // This test verifies that users with multiple authorities are exported correctly
        // New format: loans have username reference, users are exported separately with authorities
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                // Verify loan has username reference (new format)
                .andExpect(jsonPath("$.loans[?(@.username=='multiauthorityuser')]", hasSize(1)))
                // Verify user is exported in users array with multiple authorities
                .andExpect(jsonPath("$.users[?(@.username=='multiauthorityuser')].authorities", hasItem(hasSize(2))));
    }

    @Test
    void testExportJson_Unauthorized() throws Exception {
        // Test that unauthenticated requests are rejected
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "USER")
    void testExportJson_Forbidden() throws Exception {
        // Test that users without LIBRARIAN authority are forbidden
        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testExportJson_IncludesYdlEmuFields() throws Exception {
        // Verify YDL/EMU availability fields are exported on books (export-only for #286; import is #287)
        testBook.setYdlAudioAvailable(true);
        testBook.setYdlPaperAvailable(true);
        testBook.setYdlEbookAvailable(false);
        testBook.setFreeTextLastSearched(LocalDateTime.of(2025, 5, 1, 8, 0));
        testBook.setYdlLastChecked(LocalDateTime.of(2025, 6, 1, 12, 0));
        testBook.setYdlLookupError("ydl-timeout");
        testBook.setEmuAudioAvailable(false);
        testBook.setEmuPaperAvailable(null);
        testBook.setEmuEbookAvailable(true);
        testBook.setEmuLastChecked(LocalDateTime.of(2025, 6, 2, 9, 30));
        testBook.setEmuLookupError(null);
        testBook.setAclaAudioAvailable(true);
        testBook.setAclaPaperAvailable(false);
        testBook.setAclaEbookAvailable(true);
        testBook.setAclaLastChecked(LocalDateTime.of(2025, 6, 3, 8, 0));
        testBook.setAclaLookupError("acla-timeout");
        testBook.setWccAudioAvailable(false);
        testBook.setWccPaperAvailable(true);
        testBook.setWccEbookAvailable(true);
        testBook.setWccLastChecked(LocalDateTime.of(2025, 6, 4, 15, 45));
        testBook.setWccLookupError("wcc-timeout");
        testBook.setMsuAudioAvailable(false);
        testBook.setMsuPaperAvailable(true);
        testBook.setMsuEbookAvailable(true);
        testBook.setMsuLastChecked(LocalDateTime.of(2025, 6, 4, 15, 45));
        testBook.setMsuLookupError("msu-timeout");
        bookRepository.save(testBook);

        mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].ydlAudioAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].ydlPaperAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].ydlEbookAvailable", hasItem(false)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].freeTextLastSearched", hasItem("2025-05-01T08:00:00")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].ydlLastChecked", hasItem("2025-06-01T12:00:00")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].ydlLookupError", hasItem("ydl-timeout")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].emuAudioAvailable", hasItem(false)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].emuEbookAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].emuLastChecked", hasItem("2025-06-02T09:30:00")))
                // emuPaperAvailable null should be omitted (NON_NULL on DTO container); emuLookupError null omitted
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].emuPaperAvailable").doesNotExist())
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].emuLookupError").doesNotExist())
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].aclaAudioAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].aclaPaperAvailable", hasItem(false)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].aclaEbookAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].aclaLastChecked", hasItem("2025-06-03T08:00:00")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].aclaLookupError", hasItem("acla-timeout")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].wccAudioAvailable", hasItem(false)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].wccPaperAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].wccEbookAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].wccLastChecked", hasItem("2025-06-04T15:45:00")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].wccLookupError", hasItem("wcc-timeout")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].msuAudioAvailable", hasItem(false)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].msuPaperAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].msuEbookAvailable", hasItem(true)))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].msuLastChecked", hasItem("2025-06-04T15:45:00")))
                .andExpect(jsonPath("$.books[?(@.title=='Test Book')].msuLookupError", hasItem("msu-timeout")));
    }

    // ==================== GET /api/import/stats Integration Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetDatabaseStats_ReturnsCorrectCounts() throws Exception {
        // The setUp creates 1 library, 1 author, 1 book, 1 user (plus seeded data)
        // This test verifies that the stats endpoint returns actual database counts
        mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.branchCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.bookCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.authorCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.userCount", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.loanCount", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.favoriteCount", greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.priceCount", greaterThanOrEqualTo(0)));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetDatabaseStats_IncludesNewData() throws Exception {
        // Get initial counts
        long initialBooks = bookRepository.count();
        long initialAuthors = authorRepository.count();

        // Create additional data
        Author newAuthor = new Author();
        newAuthor.setName("Stats Test Author");
        newAuthor = authorRepository.save(newAuthor);

        Title newBook1 = new Title();
        newBook1.setTitle("Stats Test Book 1");
        newBook1.setDateAddedToLibrary(LocalDateTime.now());
        newBook1.setStatus(BookStatus.ACTIVE);
        newBook1.setLibrary(testLibrary);
        newBook1.setAuthor(newAuthor);
        bookRepository.save(newBook1);

        Title newBook2 = new Title();
        newBook2.setTitle("Stats Test Book 2");
        newBook2.setDateAddedToLibrary(LocalDateTime.now());
        newBook2.setStatus(BookStatus.ACTIVE);
        newBook2.setLibrary(testLibrary);
        newBook2.setAuthor(newAuthor);
        bookRepository.save(newBook2);

        // Verify stats endpoint reflects the new data
        mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookCount", equalTo((int) (initialBooks + 2))))
                .andExpect(jsonPath("$.authorCount", equalTo((int) (initialAuthors + 1))));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetDatabaseStats_CountsEachLanguageAndSortsAlphabetically() throws Exception {
        JsonNode before = databaseStats();

        saveLanguageTitle("Stats Language Latin English", ItemType.LITERATURE, "Latin, English");
        saveLanguageTitle("Stats Language english", ItemType.LITERATURE, "english");
        saveLanguageTitle("Stats Language unset", ItemType.LITERATURE, "  ");
        saveLanguageTitle("Stats Language music", ItemType.MUSIC, "German, Latin");
        saveLanguageTitle("Stats Language art", ItemType.ART, "French, English");

        JsonNode after = databaseStats();
        assertLanguagesAreSplitAndAlphabetical(after.get("literatureByLanguage"));
        assertLanguagesAreSplitAndAlphabetical(after.get("musicByLanguage"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "literatureByLanguage", "English") + 2,
                languageCount(after, "literatureByLanguage", "English"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "literatureByLanguage", "Latin") + 1,
                languageCount(after, "literatureByLanguage", "Latin"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "literatureByLanguage", "") + 1,
                languageCount(after, "literatureByLanguage", ""));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "literatureByLanguage", "French"),
                languageCount(after, "literatureByLanguage", "French"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "musicByLanguage", "German") + 1,
                languageCount(after, "musicByLanguage", "German"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "musicByLanguage", "Latin") + 1,
                languageCount(after, "musicByLanguage", "Latin"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "musicByLanguage", "English"),
                languageCount(after, "musicByLanguage", "English"));
        org.junit.jupiter.api.Assertions.assertEquals(
                languageCount(before, "musicByLanguage", "French"),
                languageCount(after, "musicByLanguage", "French"));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetDatabaseStats_FavoriteCountIsRawRowCount() throws Exception {
        long initialFavorites = favoriteRepository.count();

        Favorite bookFavorite = new Favorite();
        bookFavorite.setUser(testUser);
        bookFavorite.setBook(testBook);
        bookFavorite.setListName("Have Read");
        favoriteRepository.save(bookFavorite);

        Favorite authorFavorite = new Favorite();
        authorFavorite.setUser(testUser);
        authorFavorite.setAuthor(testAuthor);
        authorFavorite.setListName("Want to Read");
        favoriteRepository.save(authorFavorite);

        mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favoriteCount", equalTo((int) (initialFavorites + 2))));
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetDatabaseStats_PriceCountIsUniqueBooksWithValidPrices() throws Exception {
        bookPriceRepository.deleteAll();

        Title secondBook = new Title();
        secondBook.setTitle("Stats Price Book 2");
        secondBook.setDateAddedToLibrary(LocalDateTime.now());
        secondBook.setStatus(BookStatus.ACTIVE);
        secondBook.setLibrary(testLibrary);
        secondBook.setAuthor(testAuthor);
        secondBook = bookRepository.save(secondBook);

        Title thirdBook = new Title();
        thirdBook.setTitle("Stats Price Book 3");
        thirdBook.setDateAddedToLibrary(LocalDateTime.now());
        thirdBook.setStatus(BookStatus.ACTIVE);
        thirdBook.setLibrary(testLibrary);
        thirdBook.setAuthor(testAuthor);
        thirdBook = bookRepository.save(thirdBook);

        // Two valid listings for the same book count as one
        savePrice(testBook, BookCoverType.HARDCOVER, java.math.BigDecimal.valueOf(10.00), null);
        savePrice(testBook, BookCoverType.SOFTCOVER, java.math.BigDecimal.valueOf(5.00), null);
        // Failed lookups do not contribute
        savePrice(secondBook, BookCoverType.HARDCOVER, null, BookPriceService.NO_MATCHING_LISTING);
        savePrice(thirdBook, BookCoverType.HARDCOVER, null, AbeBooksRateLimitedException.MESSAGE);
        savePrice(thirdBook, BookCoverType.SOFTCOVER, null, "AbeBooks timeout");

        mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceCount", equalTo(1)));
    }

    private JsonNode databaseStats() throws Exception {
        String body = mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return new ObjectMapper().readTree(body);
    }

    private void saveLanguageTitle(String title, ItemType itemType, String language) {
        Title book = new Title();
        book.setTitle(title);
        book.setDateAddedToLibrary(LocalDateTime.now());
        book.setStatus(BookStatus.ACTIVE);
        book.setLibrary(testLibrary);
        book.setAuthor(testAuthor);
        book.setItemType(itemType);
        book.setLanguage(language);
        bookRepository.save(book);
    }

    private static long languageCount(JsonNode stats, String field, String language) {
        long total = 0;
        for (JsonNode row : stats.get(field)) {
            if (row.get("language").asText().equalsIgnoreCase(language)) {
                total += row.get("count").asLong();
            }
        }
        return total;
    }

    private static void assertLanguagesAreSplitAndAlphabetical(JsonNode rows) {
        String previous = null;
        for (JsonNode row : rows) {
            String stored = row.get("language").asText();
            org.junit.jupiter.api.Assertions.assertFalse(stored.contains(","), stored);
            String sortName = stored.isBlank() ? "Unset" : stored;
            if (previous != null) {
                org.junit.jupiter.api.Assertions.assertTrue(
                        previous.compareToIgnoreCase(sortName) <= 0,
                        previous + " should come before " + sortName);
            }
            previous = sortName;
        }
    }

    private void savePrice(Title book, BookCoverType cover, java.math.BigDecimal priceDollars, String lookupError) {
        BookPrice price = new BookPrice();
        price.setBook(book);
        price.setCover(cover);
        price.setPriceDollars(priceDollars);
        price.setLookupError(lookupError);
        price.setLookedUpAt(LocalDateTime.now());
        bookPriceRepository.save(price);
    }

    @Test
    void testGetDatabaseStats_Unauthorized() throws Exception {
        // Test that unauthenticated requests are rejected
        mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "USER")
    void testGetDatabaseStats_Forbidden() throws Exception {
        // Test that users without LIBRARIAN authority are forbidden
        mockMvc.perform(get("/api/import/stats"))
                .andExpect(status().isForbidden());
    }

    // ==================== Backward Compatibility Import Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_OldFormatWithEmbeddedAuthor() throws Exception {
        // Test that old format with embedded author object is still supported
        String oldFormatJson = """
            {
                "libraries": [{"branchName": "Legacy Library", "librarySystemName": "Legacy System"}],
                "authors": [{"name": "Legacy Author"}],
                "users": [],
                "books": [{
                    "title": "Legacy Book",
                    "libraryName": "Legacy Library",
                    "author": {"name": "Legacy Author"}
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(oldFormatJson))
                .andExpect(status().isOk());

        // Verify the book was imported correctly
        org.junit.jupiter.api.Assertions.assertTrue(
            bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Legacy Book", "Legacy Author").size() > 0,
            "Book with embedded author format should be imported"
        );
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_NewFormatWithAuthorName() throws Exception {
        // Test new format with authorName field (string reference)
        String newFormatJson = """
            {
                "libraries": [{"branchName": "Modern Library", "librarySystemName": "Modern System"}],
                "authors": [{"name": "Modern Author"}],
                "users": [],
                "books": [{
                    "title": "Modern Book",
                    "libraryName": "Modern Library",
                    "authorName": "Modern Author"
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(newFormatJson))
                .andExpect(status().isOk());

        // Verify the book was imported correctly
        org.junit.jupiter.api.Assertions.assertTrue(
            bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Modern Book", "Modern Author").size() > 0,
            "Book with authorName reference format should be imported"
        );
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void alternateTitlesAcceptLegacyStringArrayAndEmptyClear() throws Exception {
        String header = """
            {
                "libraries": [{"branchName": "AltTitle Library", "librarySystemName": "AltTitle System"}],
                "authors": [{"name": "AltTitle Author"}],
                "users": [],
                "loans": [],
                "books": [
            """;
        postImport(header + """
                    {"title": "AltTitle Legacy", "libraryName": "AltTitle Library", "authorName": "AltTitle Author", "alternateTitle": "On Loving God"}
                ]}
            """);
        org.junit.jupiter.api.Assertions.assertEquals(List.of("On Loving God"), titlesOf("AltTitle Legacy"));

        postImport(header + """
                    {"title": "AltTitle Array", "libraryName": "AltTitle Library", "authorName": "AltTitle Author", "alternateTitles": ["On Loving God", "De diligendo Deo"]}
                ]}
            """);
        org.junit.jupiter.api.Assertions.assertEquals(
                List.of("On Loving God", "De diligendo Deo"), titlesOf("AltTitle Array"));

        String exportJson = mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode exported = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(exportJson);
        com.fasterxml.jackson.databind.JsonNode arrayBook = null;
        for (com.fasterxml.jackson.databind.JsonNode book : exported.get("books")) {
            if ("AltTitle Array".equals(book.path("title").asText())) {
                arrayBook = book;
            }
        }
        org.junit.jupiter.api.Assertions.assertNotNull(arrayBook);
        org.junit.jupiter.api.Assertions.assertFalse(arrayBook.has("alternateTitle"));
        org.junit.jupiter.api.Assertions.assertEquals(List.of("On Loving God", "De diligendo Deo"),
                new com.fasterxml.jackson.databind.ObjectMapper().convertValue(
                        arrayBook.get("alternateTitles"), new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}));

        postImport(header + """
                    {"title": "AltTitle Array", "libraryName": "AltTitle Library", "authorName": "AltTitle Author", "alternateTitles": []}
                ]}
            """);
        org.junit.jupiter.api.Assertions.assertEquals(null, titlesOf("AltTitle Array"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(header + """
                                {"title": "AltTitle Bad String", "libraryName": "AltTitle Library", "authorName": "AltTitle Author", "alternateTitles": "On Loving God"}
                            ]}
                        """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(header + """
                                {"title": "AltTitle Bad Array", "libraryName": "AltTitle Library", "authorName": "AltTitle Author", "alternateTitle": ["On Loving God"]}
                            ]}
                        """))
                .andExpect(status().isBadRequest());
    }

    private void postImport(String json) throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());
        entityManager.clear();
    }

    private List<String> titlesOf(String title) {
        return bookRepository.findAllByTitleOrderByIdAsc(title).get(0).getAlternateTitles();
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_OldFormatLoanWithEmbeddedObjects() throws Exception {
        // Test that old format loans with embedded book/user objects are still supported
        String oldFormatJson = """
            {
                "libraries": [{"branchName": "Loan Test Library", "librarySystemName": "Loan Test System"}],
                "authors": [{"name": "Loan Test Author"}],
                "users": [{"username": "loanuser", "authorities": ["USER"]}],
                "books": [{
                    "title": "Loan Test Book",
                    "libraryName": "Loan Test Library",
                    "authorName": "Loan Test Author"
                }],
                "loans": [{
                    "loanDate": "2025-01-01",
                    "dueDate": "2025-01-15",
                    "book": {
                        "title": "Loan Test Book",
                        "author": {"name": "Loan Test Author"}
                    },
                    "user": {"username": "loanuser"}
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(oldFormatJson))
                .andExpect(status().isOk());

        // Verify the loan was imported correctly
        org.junit.jupiter.api.Assertions.assertTrue(
            loanRepository.count() > 0,
            "Loan with embedded objects format should be imported"
        );
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_NewFormatLoanWithReferences() throws Exception {
        // Test new format loans with reference fields
        String newFormatJson = """
            {
                "libraries": [{"branchName": "New Loan Library", "librarySystemName": "New Loan System"}],
                "authors": [{"name": "New Loan Author"}],
                "users": [{"username": "newloanuser", "authorities": ["USER"]}],
                "books": [{
                    "title": "New Loan Book",
                    "libraryName": "New Loan Library",
                    "authorName": "New Loan Author"
                }],
                "loans": [{
                    "loanDate": "2025-01-05",
                    "dueDate": "2025-01-19",
                    "bookTitle": "New Loan Book",
                    "bookAuthorName": "New Loan Author",
                    "username": "newloanuser"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(newFormatJson))
                .andExpect(status().isOk());

        // Verify the loan was imported correctly
        java.util.List<Title> books = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("New Loan Book", "New Loan Author");
        org.junit.jupiter.api.Assertions.assertTrue(books.size() > 0, "Book should exist");
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_LoanUpsertOnBookUserLoanDate() throws Exception {
        // uk_loan_book_user_date: re-importing the same (book, user, loan_date) must update, not INSERT-fail.
        String firstImport = """
            {
                "libraries": [{"branchName": "Upsert Loan Library", "librarySystemName": "Upsert Loan System"}],
                "authors": [{"name": "Upsert Loan Author"}],
                "users": [{"username": "upsertloanuser", "authorities": ["USER"]}],
                "books": [{
                    "title": "Upsert Loan Book",
                    "libraryName": "Upsert Loan Library",
                    "authorName": "Upsert Loan Author"
                }],
                "loans": [{
                    "loanDate": "2025-11-26",
                    "dueDate": "2025-12-10",
                    "bookTitle": "Upsert Loan Book",
                    "bookAuthorName": "Upsert Loan Author",
                    "username": "upsertloanuser"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(firstImport))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        Title book = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Upsert Loan Book", "Upsert Loan Author").get(0);
        User user = userRepository.findAllByUsernameIgnoreCaseOrderByIdAsc("upsertloanuser").get(0);
        java.util.Optional<Loan> first = loanRepository.findByBookIdAndUserIdAndLoanDate(
                book.getId(), user.getId(), LocalDate.of(2025, 11, 26));
        org.junit.jupiter.api.Assertions.assertTrue(first.isPresent(), "Loan should exist after first import");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(2025, 12, 10), first.get().getDueDate());
        org.junit.jupiter.api.Assertions.assertNull(first.get().getReturnDate());
        long loanId = first.get().getId();
        long loanCountAfterFirst = loanRepository.count();

        String secondImport = """
            {
                "loans": [{
                    "loanDate": "2025-11-26",
                    "dueDate": "2025-12-24",
                    "returnDate": "2025-12-01",
                    "bookTitle": "Upsert Loan Book",
                    "bookAuthorName": "Upsert Loan Author",
                    "username": "upsertloanuser"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(secondImport))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        java.util.Optional<Loan> second = loanRepository.findByBookIdAndUserIdAndLoanDate(
                book.getId(), user.getId(), LocalDate.of(2025, 11, 26));
        org.junit.jupiter.api.Assertions.assertTrue(second.isPresent(), "Loan should still exist after re-import");
        org.junit.jupiter.api.Assertions.assertEquals(loanId, second.get().getId(), "Same loan row should be updated");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(2025, 12, 24), second.get().getDueDate());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(2025, 12, 1), second.get().getReturnDate());
        org.junit.jupiter.api.Assertions.assertEquals(
                loanCountAfterFirst,
                loanRepository.count(),
                "Re-import must not create a duplicate loan row");
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_PriceUpsertOnBookCover() throws Exception {
        // uk_book_price_book_cover: re-importing the same (book, cover) must update, not INSERT-fail.
        String firstImport = """
            {
                "libraries": [{"branchName": "Upsert Price Library", "librarySystemName": "Upsert Price System"}],
                "authors": [{"name": "Upsert Price Author"}],
                "books": [{
                    "title": "Upsert Price Book",
                    "libraryName": "Upsert Price Library",
                    "authorName": "Upsert Price Author"
                }],
                "prices": [{
                    "bookTitle": "Upsert Price Book",
                    "bookAuthorName": "Upsert Price Author",
                    "cover": "HARDCOVER",
                    "priceDollars": 12.50,
                    "shippingDollars": 3.99,
                    "condition": "Good",
                    "lookedUpAt": "2025-09-01T12:00:00",
                    "detailsUrl": "https://example.com/first"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(firstImport))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        Title book = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Upsert Price Book", "Upsert Price Author").get(0);
        java.util.Optional<BookPrice> first = bookPriceRepository.findByBook_IdAndCover(book.getId(), BookCoverType.HARDCOVER);
        org.junit.jupiter.api.Assertions.assertTrue(first.isPresent(), "Price should exist after first import");
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("12.50").compareTo(first.get().getPriceDollars()));
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("3.99").compareTo(first.get().getShippingDollars()));
        org.junit.jupiter.api.Assertions.assertEquals("Good", first.get().getCondition());
        org.junit.jupiter.api.Assertions.assertEquals("https://example.com/first", first.get().getDetailsUrl());
        long priceId = first.get().getId();
        long priceCountAfterFirst = bookPriceRepository.count();

        String secondImport = """
            {
                "prices": [{
                    "bookTitle": "Upsert Price Book",
                    "bookAuthorName": "Upsert Price Author",
                    "cover": "HARDCOVER",
                    "priceDollars": 9.25,
                    "shippingDollars": 4.50,
                    "condition": "Very Good",
                    "lookedUpAt": "2025-09-26T16:01:00",
                    "detailsUrl": "https://example.com/second",
                    "lookupError": null
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(secondImport))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        java.util.Optional<BookPrice> second = bookPriceRepository.findByBook_IdAndCover(book.getId(), BookCoverType.HARDCOVER);
        org.junit.jupiter.api.Assertions.assertTrue(second.isPresent(), "Price should still exist after re-import");
        org.junit.jupiter.api.Assertions.assertEquals(priceId, second.get().getId(), "Same price row should be updated");
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("9.25").compareTo(second.get().getPriceDollars()));
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("4.50").compareTo(second.get().getShippingDollars()));
        org.junit.jupiter.api.Assertions.assertEquals("Very Good", second.get().getCondition());
        org.junit.jupiter.api.Assertions.assertEquals("https://example.com/second", second.get().getDetailsUrl());
        org.junit.jupiter.api.Assertions.assertEquals(
                priceCountAfterFirst,
                bookPriceRepository.count(),
                "Re-import must not create a duplicate price row");
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_FavoriteUpsertOnUserListBookOrAuthor() throws Exception {
        // Re-importing the same (user, listName, book) or (user, listName, author) must not duplicate.
        String firstImport = """
            {
                "libraries": [{"branchName": "Upsert Fav Library", "librarySystemName": "Upsert Fav System"}],
                "authors": [{"name": "Upsert Fav Author"}, {"name": "Upsert Fav Author Only"}],
                "users": [{"username": "upsertfavuser", "authorities": ["USER"]}],
                "books": [{
                    "title": "Upsert Fav Book",
                    "libraryName": "Upsert Fav Library",
                    "authorName": "Upsert Fav Author"
                }],
                "favorites": [
                    {
                        "username": "upsertfavuser",
                        "listName": "Have Read",
                        "bookTitle": "Upsert Fav Book",
                        "bookAuthorName": "Upsert Fav Author"
                    },
                    {
                        "username": "upsertfavuser",
                        "listName": "Want to Read",
                        "authorName": "Upsert Fav Author Only"
                    }
                ]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(firstImport))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        Title book = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Upsert Fav Book", "Upsert Fav Author").get(0);
        Author authorOnly = authorRepository.findAllByNameOrderByIdAsc("Upsert Fav Author Only").get(0);
        User user = userRepository.findAllByUsernameIgnoreCaseOrderByIdAsc("upsertfavuser").get(0);

        java.util.Optional<Favorite> firstBookFav = favoriteRepository.findByUser_IdAndListNameAndBook_Id(
                user.getId(), "Have Read", book.getId());
        java.util.Optional<Favorite> firstAuthorFav = favoriteRepository.findByUser_IdAndListNameAndAuthor_Id(
                user.getId(), "Want to Read", authorOnly.getId());
        org.junit.jupiter.api.Assertions.assertTrue(firstBookFav.isPresent(), "Book favorite should exist after first import");
        org.junit.jupiter.api.Assertions.assertTrue(firstAuthorFav.isPresent(), "Author favorite should exist after first import");
        long bookFavId = firstBookFav.get().getId();
        long authorFavId = firstAuthorFav.get().getId();
        long favoriteCountAfterFirst = favoriteRepository.count();

        String secondImport = """
            {
                "favorites": [
                    {
                        "username": "upsertfavuser",
                        "listName": "Have Read",
                        "bookTitle": "Upsert Fav Book",
                        "bookAuthorName": "Upsert Fav Author"
                    },
                    {
                        "username": "upsertfavuser",
                        "listName": "Want to Read",
                        "authorName": "Upsert Fav Author Only"
                    }
                ]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(secondImport))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        java.util.Optional<Favorite> secondBookFav = favoriteRepository.findByUser_IdAndListNameAndBook_Id(
                user.getId(), "Have Read", book.getId());
        java.util.Optional<Favorite> secondAuthorFav = favoriteRepository.findByUser_IdAndListNameAndAuthor_Id(
                user.getId(), "Want to Read", authorOnly.getId());
        org.junit.jupiter.api.Assertions.assertTrue(secondBookFav.isPresent(), "Book favorite should still exist after re-import");
        org.junit.jupiter.api.Assertions.assertTrue(secondAuthorFav.isPresent(), "Author favorite should still exist after re-import");
        org.junit.jupiter.api.Assertions.assertEquals(bookFavId, secondBookFav.get().getId(), "Same book favorite row should be updated");
        org.junit.jupiter.api.Assertions.assertEquals(authorFavId, secondAuthorFav.get().getId(), "Same author favorite row should be updated");
        org.junit.jupiter.api.Assertions.assertEquals(
                favoriteCountAfterFirst,
                favoriteRepository.count(),
                "Re-import must not create duplicate favorite rows");
    }

    // ==================== GET /api/import/availability-stats Integration Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetAvailabilityStats_CountsTrueFlagsAndCallNumbers() throws Exception {
        mockMvc.perform(get("/api/import/availability-stats"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.electronicResource").exists())
                .andExpect(jsonPath("$.hasCallNumber").exists())
                .andExpect(jsonPath("$.hasFreeOnlineText").exists())
                .andExpect(jsonPath("$.hasFreeOnlineAudio").exists())
                .andExpect(jsonPath("$.withdrawn").exists())
                .andExpect(jsonPath("$.requested").exists())
                .andExpect(jsonPath("$.availableAtYdl").exists())
                .andExpect(jsonPath("$.ydlPaper").exists())
                .andExpect(jsonPath("$.ydlEbook").exists())
                .andExpect(jsonPath("$.ydlAudio").exists())
                .andExpect(jsonPath("$.availableAtEmu").exists())
                .andExpect(jsonPath("$.emuPaper").exists())
                .andExpect(jsonPath("$.emuEbook").exists())
                .andExpect(jsonPath("$.emuAudio").exists())
                .andExpect(jsonPath("$.availableAtAcla").exists())
                .andExpect(jsonPath("$.aclaPaper").exists())
                .andExpect(jsonPath("$.aclaEbook").exists())
                .andExpect(jsonPath("$.aclaAudio").exists())
                .andExpect(jsonPath("$.availableAtWcc").exists())
                .andExpect(jsonPath("$.wccPaper").exists())
                .andExpect(jsonPath("$.wccEbook").exists())
                .andExpect(jsonPath("$.wccAudio").exists())
                .andExpect(jsonPath("$.availableAtMsu").exists())
                .andExpect(jsonPath("$.msuPaper").exists())
                .andExpect(jsonPath("$.msuEbook").exists())
                .andExpect(jsonPath("$.msuAudio").exists());

        String beforeJson = mockMvc.perform(get("/api/import/availability-stats"))
                .andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode before =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(beforeJson);

        Title electronicWithdrawn = new Title();
        electronicWithdrawn.setTitle("Availability Stats Electronic Withdrawn");
        electronicWithdrawn.setDateAddedToLibrary(LocalDateTime.now());
        electronicWithdrawn.setStatus(BookStatus.WITHDRAWN);
        electronicWithdrawn.setElectronicResource(true);
        electronicWithdrawn.setFreeTextUrl("https://www.gutenberg.org/ebooks/1");
        electronicWithdrawn.setLibrary(testLibrary);
        bookRepository.save(electronicWithdrawn);

        Title ydlEmu = new Title();
        ydlEmu.setTitle("Availability Stats YDL EMU");
        ydlEmu.setDateAddedToLibrary(LocalDateTime.now());
        ydlEmu.setStatus(BookStatus.ACTIVE);
        ydlEmu.setLocNumber("PS3001.A11");
        ydlEmu.setYdlPaperAvailable(true);
        ydlEmu.setYdlEbookAvailable(true);
        ydlEmu.setYdlAudioAvailable(false);
        ydlEmu.setEmuAudioAvailable(true);
        ydlEmu.setEmuPaperAvailable(false);
        ydlEmu.setEmuEbookAvailable(null);
        ydlEmu.setAclaPaperAvailable(true);
        ydlEmu.setAclaEbookAvailable(false);
        ydlEmu.setAclaAudioAvailable(true);
        ydlEmu.setWccPaperAvailable(true);
        ydlEmu.setWccEbookAvailable(true);
        ydlEmu.setWccAudioAvailable(false);
        ydlEmu.setMsuPaperAvailable(true);
        ydlEmu.setMsuEbookAvailable(true);
        ydlEmu.setMsuAudioAvailable(false);
        ydlEmu.setFreeTextUrl("https://librivox.org/city-of-god");
        ydlEmu.setLibrary(testLibrary);
        bookRepository.save(ydlEmu);

        Title ignored = new Title();
        ignored.setTitle("Availability Stats Ignored Flags");
        ignored.setDateAddedToLibrary(LocalDateTime.now());
        ignored.setStatus(BookStatus.ACTIVE);
        ignored.setLocNumber("   ");
        ignored.setElectronicResource(false);
        ignored.setYdlPaperAvailable(false);
        ignored.setYdlEbookAvailable(null);
        ignored.setEmuPaperAvailable(false);
        ignored.setLibrary(testLibrary);
        bookRepository.save(ignored);

        Title withdrawnWithLoc = new Title();
        withdrawnWithLoc.setTitle("Availability Stats Withdrawn With Loc");
        withdrawnWithLoc.setDateAddedToLibrary(LocalDateTime.now());
        withdrawnWithLoc.setStatus(BookStatus.WITHDRAWN);
        withdrawnWithLoc.setLocNumber("PS3001.W11");
        withdrawnWithLoc.setLibrary(testLibrary);
        bookRepository.save(withdrawnWithLoc);

        Title requestedWithLoc = new Title();
        requestedWithLoc.setTitle("Availability Stats Requested With Loc");
        requestedWithLoc.setDateAddedToLibrary(LocalDateTime.now());
        requestedWithLoc.setStatus(BookStatus.REQUESTED);
        requestedWithLoc.setLocNumber("PS3001.R11");
        requestedWithLoc.setLibrary(testLibrary);
        bookRepository.save(requestedWithLoc);

        mockMvc.perform(get("/api/import/availability-stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.electronicResource", equalTo(before.get("electronicResource").asInt() + 1)))
                .andExpect(jsonPath("$.hasCallNumber", equalTo(before.get("hasCallNumber").asInt() + 1)))
                .andExpect(jsonPath("$.hasFreeOnlineText", equalTo(before.get("hasFreeOnlineText").asInt() + 2)))
                .andExpect(jsonPath("$.hasFreeOnlineAudio", equalTo(before.get("hasFreeOnlineAudio").asInt() + 1)))
                .andExpect(jsonPath("$.withdrawn", equalTo(before.get("withdrawn").asInt() + 2)))
                .andExpect(jsonPath("$.requested", equalTo(before.get("requested").asInt() + 1)))
                .andExpect(jsonPath("$.availableAtYdl", equalTo(before.get("availableAtYdl").asInt() + 1)))
                .andExpect(jsonPath("$.ydlPaper", equalTo(before.get("ydlPaper").asInt() + 1)))
                .andExpect(jsonPath("$.ydlEbook", equalTo(before.get("ydlEbook").asInt() + 1)))
                .andExpect(jsonPath("$.ydlAudio", equalTo(before.get("ydlAudio").asInt())))
                .andExpect(jsonPath("$.availableAtEmu", equalTo(before.get("availableAtEmu").asInt() + 1)))
                .andExpect(jsonPath("$.emuPaper", equalTo(before.get("emuPaper").asInt())))
                .andExpect(jsonPath("$.emuEbook", equalTo(before.get("emuEbook").asInt())))
                .andExpect(jsonPath("$.emuAudio", equalTo(before.get("emuAudio").asInt() + 1)))
                .andExpect(jsonPath("$.availableAtAcla", equalTo(before.get("availableAtAcla").asInt() + 1)))
                .andExpect(jsonPath("$.aclaPaper", equalTo(before.get("aclaPaper").asInt() + 1)))
                .andExpect(jsonPath("$.aclaEbook", equalTo(before.get("aclaEbook").asInt())))
                .andExpect(jsonPath("$.aclaAudio", equalTo(before.get("aclaAudio").asInt() + 1)))
                .andExpect(jsonPath("$.availableAtWcc", equalTo(before.get("availableAtWcc").asInt() + 1)))
                .andExpect(jsonPath("$.wccPaper", equalTo(before.get("wccPaper").asInt() + 1)))
                .andExpect(jsonPath("$.wccEbook", equalTo(before.get("wccEbook").asInt() + 1)))
                .andExpect(jsonPath("$.wccAudio", equalTo(before.get("wccAudio").asInt())))
                .andExpect(jsonPath("$.availableAtMsu", equalTo(before.get("availableAtMsu").asInt() + 1)))
                .andExpect(jsonPath("$.msuPaper", equalTo(before.get("msuPaper").asInt() + 1)))
                .andExpect(jsonPath("$.msuEbook", equalTo(before.get("msuEbook").asInt() + 1)))
                .andExpect(jsonPath("$.msuAudio", equalTo(before.get("msuAudio").asInt())));
    }

    @Test
    void testGetAvailabilityStats_Unauthorized() throws Exception {
        mockMvc.perform(get("/api/import/availability-stats"))
                .andExpect(status().isUnauthorized());
    }

    // ==================== YDL/EMU Import Persistence Tests (GitHub #287) ====================

    /**
     * Pre-existing deadlock: export includes setUp's uncommitted "Test Library"; re-import
     * REQUIRES_NEW blocks on uk_library_branch_name. Disabled; YDL persist covered by
     * {@link #testImportJson_AbsentYdlEmuFields_PreservesExistingValues} (unique names).
     */
    @Test
    @org.junit.jupiter.api.Disabled("Deadlocks: export/re-import of setUp branch name under class @Transactional + REQUIRES_NEW")
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_PersistsYdlEmuFields_RoundTrip() throws Exception {
        // Set YDL/EMU fields on the test book and export
        testBook.setYdlAudioAvailable(true);
        testBook.setYdlPaperAvailable(false);
        testBook.setYdlEbookAvailable(true);
        testBook.setYdlLastChecked(LocalDateTime.of(2025, 8, 1, 10, 15));
        testBook.setYdlLookupError("ydl-slow");
        testBook.setEmuAudioAvailable(null);
        testBook.setEmuPaperAvailable(true);
        testBook.setEmuEbookAvailable(false);
        testBook.setEmuLastChecked(LocalDateTime.of(2025, 8, 2, 14, 45));
        testBook.setEmuLookupError("emu-404");
        testBook.setAclaAudioAvailable(true);
        testBook.setAclaPaperAvailable(true);
        testBook.setAclaEbookAvailable(false);
        testBook.setAclaLastChecked(LocalDateTime.of(2025, 8, 3, 11, 0));
        testBook.setAclaLookupError("acla-slow");
        testBook.setWccAudioAvailable(true);
        testBook.setWccPaperAvailable(false);
        testBook.setWccEbookAvailable(true);
        testBook.setWccLastChecked(LocalDateTime.of(2025, 8, 4, 16, 20));
        testBook.setWccLookupError("wcc-slow");
        testBook.setMsuAudioAvailable(true);
        testBook.setMsuPaperAvailable(false);
        testBook.setMsuEbookAvailable(true);
        testBook.setMsuLastChecked(LocalDateTime.of(2025, 8, 4, 16, 20));
        testBook.setMsuLookupError("msu-slow");
        bookRepository.save(testBook);

        // Export the data
        String exportJson = mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Simulate older state by clearing YDL/EMU fields on the entity
        Title reloaded = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Test Book", "Test Author").get(0);
        reloaded.setYdlAudioAvailable(null);
        reloaded.setYdlPaperAvailable(null);
        reloaded.setYdlEbookAvailable(null);
        reloaded.setYdlLastChecked(null);
        reloaded.setYdlLookupError(null);
        reloaded.setEmuAudioAvailable(null);
        reloaded.setEmuPaperAvailable(null);
        reloaded.setEmuEbookAvailable(null);
        reloaded.setEmuLastChecked(null);
        reloaded.setEmuLookupError(null);
        reloaded.setAclaAudioAvailable(null);
        reloaded.setAclaPaperAvailable(null);
        reloaded.setAclaEbookAvailable(null);
        reloaded.setAclaLastChecked(null);
        reloaded.setAclaLookupError(null);
        reloaded.setWccAudioAvailable(null);
        reloaded.setWccPaperAvailable(null);
        reloaded.setWccEbookAvailable(null);
        reloaded.setWccLastChecked(null);
        reloaded.setWccLookupError(null);
        reloaded.setMsuAudioAvailable(null);
        reloaded.setMsuPaperAvailable(null);
        reloaded.setMsuEbookAvailable(null);
        reloaded.setMsuLastChecked(null);
        reloaded.setMsuLookupError(null);
        bookRepository.save(reloaded);

        // Import the previously exported JSON (round-trip)
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(exportJson))
                .andExpect(status().isOk());

        // Verify YDL/EMU fields were restored from import
        Title afterImport = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Test Book", "Test Author").get(0);
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getYdlAudioAvailable()), "ydlAudioAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(afterImport.getYdlPaperAvailable()), "ydlPaperAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getYdlEbookAvailable()), "ydlEbookAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 8, 1, 10, 15), afterImport.getYdlLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("ydl-slow", afterImport.getYdlLookupError());
        org.junit.jupiter.api.Assertions.assertNull(afterImport.getEmuAudioAvailable(), "null emuAudioAvailable should be set from import (present as null in JSON)");
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getEmuPaperAvailable()), "emuPaperAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(afterImport.getEmuEbookAvailable()), "emuEbookAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 8, 2, 14, 45), afterImport.getEmuLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("emu-404", afterImport.getEmuLookupError());
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getAclaAudioAvailable()), "aclaAudioAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getAclaPaperAvailable()), "aclaPaperAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(afterImport.getAclaEbookAvailable()), "aclaEbookAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 8, 3, 11, 0), afterImport.getAclaLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("acla-slow", afterImport.getAclaLookupError());
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getWccAudioAvailable()), "wccAudioAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(afterImport.getWccPaperAvailable()), "wccPaperAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getWccEbookAvailable()), "wccEbookAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 8, 4, 16, 20), afterImport.getWccLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("wcc-slow", afterImport.getWccLookupError());
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getMsuAudioAvailable()), "msuAudioAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(afterImport.getMsuPaperAvailable()), "msuPaperAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(afterImport.getMsuEbookAvailable()), "msuEbookAvailable should be restored");
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 8, 4, 16, 20), afterImport.getMsuLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("msu-slow", afterImport.getMsuLookupError());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_AbsentYdlEmuFields_PreservesExistingValues() throws Exception {
        // Commit seed via import REQUIRES_NEW (unique names) so the follow-up import can see it.
        // Avoids deadlock from reusing setUp's uncommitted "Test Library"/"Test Author" names.
        String seedWithYdlJson = """
            {
                "libraries": [{"branchName": "Preserve Ydl Library", "librarySystemName": "Preserve Ydl System"}],
                "authors": [{"name": "Preserve Ydl Author"}],
                "users": [],
                "books": [{
                    "title": "Preserve Ydl Book",
                    "libraryName": "Preserve Ydl Library",
                    "authorName": "Preserve Ydl Author",
                    "publicationYear": 2020,
                    "publisher": "Test Publisher",
                    "status": "ACTIVE",
                    "ydlAudioAvailable": true,
                    "ydlPaperAvailable": true,
                    "freeTextLastSearched": "2024-04-01T08:00:00",
                    "ydlEbookAvailable": false,
                    "ydlLastChecked": "2025-07-10T09:00:00",
                    "ydlLookupError": "old-err",
                    "emuAudioAvailable": false,
                    "emuPaperAvailable": true,
                    "emuEbookAvailable": true,
                    "emuLastChecked": "2025-07-11T12:30:00",
                    "emuLookupError": "old-emu-err",
                    "aclaAudioAvailable": true,
                    "aclaPaperAvailable": false,
                    "aclaEbookAvailable": true,
                    "aclaLastChecked": "2025-07-12T08:15:00",
                    "aclaLookupError": "old-acla-err",
                    "wccAudioAvailable": false,
                    "wccPaperAvailable": true,
                    "wccEbookAvailable": false,
                    "wccLastChecked": "2025-07-13T10:45:00",
                    "wccLookupError": "old-wcc-err",
                    "msuAudioAvailable": false,
                    "msuPaperAvailable": true,
                    "msuEbookAvailable": false,
                    "msuLastChecked": "2025-07-13T10:45:00",
                    "msuLookupError": "old-msu-err"
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(seedWithYdlJson))
                .andExpect(status().isOk());

        // Import JSON that does NOT include YDL/EMU fields at all (simulates older dump)
        String minimalImportJson = """
            {
                "libraries": [{"branchName": "Preserve Ydl Library", "librarySystemName": "Preserve Ydl System"}],
                "authors": [{"name": "Preserve Ydl Author"}],
                "users": [],
                "books": [{
                    "title": "Preserve Ydl Book",
                    "libraryName": "Preserve Ydl Library",
                    "authorName": "Preserve Ydl Author",
                    "publicationYear": 2020,
                    "publisher": "Test Publisher",
                    "status": "ACTIVE"
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(minimalImportJson))
                .andExpect(status().isOk());

        // Existing YDL/EMU values must be preserved (not wiped)
        Title after = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Preserve Ydl Book", "Preserve Ydl Author").get(0);
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getYdlAudioAvailable()));
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getYdlPaperAvailable()));
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getYdlEbookAvailable()));
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2024, 4, 1, 8, 0), after.getFreeTextLastSearched());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 7, 10, 9, 0), after.getYdlLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("old-err", after.getYdlLookupError());
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getEmuAudioAvailable()));
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getEmuPaperAvailable()));
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getEmuEbookAvailable()));
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 7, 11, 12, 30), after.getEmuLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("old-emu-err", after.getEmuLookupError());
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getAclaAudioAvailable()));
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getAclaPaperAvailable()));
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getAclaEbookAvailable()));
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 7, 12, 8, 15), after.getAclaLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("old-acla-err", after.getAclaLookupError());
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getWccAudioAvailable()));
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getWccPaperAvailable()));
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getWccEbookAvailable()));
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 7, 13, 10, 45), after.getWccLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("old-wcc-err", after.getWccLookupError());
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getMsuAudioAvailable()));
        org.junit.jupiter.api.Assertions.assertTrue(Boolean.TRUE.equals(after.getMsuPaperAvailable()));
        org.junit.jupiter.api.Assertions.assertFalse(Boolean.TRUE.equals(after.getMsuEbookAvailable()));
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2025, 7, 13, 10, 45), after.getMsuLastChecked());
        org.junit.jupiter.api.Assertions.assertEquals("old-msu-err", after.getMsuLookupError());

        String stampedImportJson = """
            {
                "libraries": [{"branchName": "Preserve Ydl Library", "librarySystemName": "Preserve Ydl System"}],
                "authors": [{"name": "Preserve Ydl Author"}],
                "users": [],
                "books": [{
                    "title": "Preserve Ydl Book",
                    "libraryName": "Preserve Ydl Library",
                    "authorName": "Preserve Ydl Author",
                    "publicationYear": 2020,
                    "publisher": "Test Publisher",
                    "status": "ACTIVE",
                    "freeTextLastSearched": "2026-01-02T03:04:00"
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(stampedImportJson))
                .andExpect(status().isOk());

        Title stamped = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Preserve Ydl Book", "Preserve Ydl Author").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(LocalDateTime.of(2026, 1, 2, 3, 4), stamped.getFreeTextLastSearched());
    }

    /**
     * GitHub #384: JSON import must store reading difficulty and desire to purchase
     * on create and when the same title is updated, and an export of that book
     * must re-import to the same values. Omitted fields stay as stored.
     */
    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_ReadingDifficultyAndDesire_RoundTrip() throws Exception {
        String createJson = """
            {
                "libraries": [{"branchName": "Difficulty Library", "librarySystemName": "Difficulty System"}],
                "authors": [{"name": "Difficulty Author"}],
                "users": [],
                "books": [{
                    "title": "Round Trip Difficulty Book",
                    "libraryName": "Difficulty Library",
                    "authorName": "Difficulty Author",
                    "publicationYear": 2024,
                    "publisher": "Test Publisher",
                    "status": "ACTIVE",
                    "readingDifficulty": "accessible",
                    "desireToPurchase": 5
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createJson))
                .andExpect(status().isOk());

        entityManager.clear();
        Title created = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(
                "Round Trip Difficulty Book", "Difficulty Author").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(ReadingDifficulty.ACCESSIBLE, created.getReadingDifficulty());
        org.junit.jupiter.api.Assertions.assertEquals(5, created.getDesireToPurchase());

        String exportJson = mockMvc.perform(get("/api/import/json"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode exported = null;
        for (JsonNode book : new ObjectMapper().readTree(exportJson).path("books")) {
            if ("Round Trip Difficulty Book".equals(book.path("title").asText())) {
                exported = book;
                break;
            }
        }
        org.junit.jupiter.api.Assertions.assertNotNull(exported, "export should include the imported book");
        org.junit.jupiter.api.Assertions.assertEquals("accessible", exported.path("readingDifficulty").asText());
        org.junit.jupiter.api.Assertions.assertEquals(5, exported.path("desireToPurchase").asInt());

        String updateJson = """
            {
                "libraries": [{"branchName": "Difficulty Library", "librarySystemName": "Difficulty System"}],
                "authors": [{"name": "Difficulty Author"}],
                "users": [],
                "books": [{
                    "title": "Round Trip Difficulty Book",
                    "libraryName": "Difficulty Library",
                    "authorName": "Difficulty Author",
                    "publicationYear": 2024,
                    "publisher": "Test Publisher",
                    "status": "ACTIVE",
                    "readingDifficulty": "demanding",
                    "desireToPurchase": 8
                }],
                "loans": []
            }
            """;
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateJson))
                .andExpect(status().isOk());
        entityManager.clear();
        Title updated = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(
                "Round Trip Difficulty Book", "Difficulty Author").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(ReadingDifficulty.DEMANDING, updated.getReadingDifficulty());
        org.junit.jupiter.api.Assertions.assertEquals(8, updated.getDesireToPurchase());

        String omitJson = """
            {
                "libraries": [{"branchName": "Difficulty Library", "librarySystemName": "Difficulty System"}],
                "authors": [{"name": "Difficulty Author"}],
                "users": [],
                "books": [{
                    "title": "Round Trip Difficulty Book",
                    "libraryName": "Difficulty Library",
                    "authorName": "Difficulty Author",
                    "publicationYear": 2024,
                    "publisher": "Test Publisher",
                    "status": "ACTIVE"
                }],
                "loans": []
            }
            """;
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(omitJson))
                .andExpect(status().isOk());
        entityManager.clear();
        Title preserved = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(
                "Round Trip Difficulty Book", "Difficulty Author").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(ReadingDifficulty.DEMANDING, preserved.getReadingDifficulty());
        org.junit.jupiter.api.Assertions.assertEquals(8, preserved.getDesireToPurchase());

        String roundTripJson = """
            {
                "libraries": [{"branchName": "Difficulty Library", "librarySystemName": "Difficulty System"}],
                "authors": [{"name": "Difficulty Author"}],
                "users": [],
                "books": [%s],
                "loans": []
            }
            """.formatted(exported.toString());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(roundTripJson))
                .andExpect(status().isOk());
        entityManager.clear();
        Title roundTrip = bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc(
                "Round Trip Difficulty Book", "Difficulty Author").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(ReadingDifficulty.ACCESSIBLE, roundTrip.getReadingDifficulty());
        org.junit.jupiter.api.Assertions.assertEquals(5, roundTrip.getDesireToPurchase());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_BooksOnly_SucceedsWithMapSeed() throws Exception {
        // Prelude commits via REQUIRES_NEW so libraries/authors exist in DB for the next POST.
        String preludeJson = """
            {
                "libraries": [{"branchName": "Map Seed Library", "librarySystemName": "Map Seed System"}],
                "authors": [{"name": "Map Seed Author"}],
                "users": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(preludeJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Books-only body — must resolve library/author via map seed from DB (not from this payload).
        String booksOnlyJson = """
            {
                "books": [{
                    "title": "Map Seed Book",
                    "libraryName": "Map Seed Library",
                    "authorName": "Map Seed Author"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(booksOnlyJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.counts.books", greaterThanOrEqualTo(1)));

        org.junit.jupiter.api.Assertions.assertTrue(
            bookRepository.findAllByTitleAndAuthor_NameOrderByIdAsc("Map Seed Book", "Map Seed Author").size() > 0,
            "Books-only import should succeed when libraries/authors already exist (map seed)"
        );
    }



    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_SameTitleDifferentAuthor_UpdatesExistingNoUniqueViolation() throws Exception {
        // Seed book under Original Author (REQUIRES_NEW so follow-up import can see it).
        String seedJson = """
            {
                "libraries": [{"branchName": "Title Merge Library", "librarySystemName": "Title Merge System"}],
                "authors": [
                    {"name": "Title Merge Original Author"},
                    {"name": "Title Merge Different Author"}
                ],
                "users": [],
                "books": [{
                    "title": "Title Merge Shared Book",
                    "libraryName": "Title Merge Library",
                    "authorName": "Title Merge Original Author",
                    "publicationYear": 1999,
                    "publisher": "Original Publisher",
                    "status": "ACTIVE"
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(seedJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        Title before = bookRepository.findAllByTitleOrderByIdAsc("Title Merge Shared Book").get(0);
        Long existingId = before.getId();
        long countBefore = bookRepository.findAllByTitleOrderByIdAsc("Title Merge Shared Book").size();
        org.junit.jupiter.api.Assertions.assertEquals(1L, countBefore);

        // Re-import same title with a different author — must update, not insert (uk_book_title / 23505).
        String differentAuthorJson = """
            {
                "libraries": [{"branchName": "Title Merge Library", "librarySystemName": "Title Merge System"}],
                "authors": [
                    {"name": "Title Merge Original Author"},
                    {"name": "Title Merge Different Author"}
                ],
                "users": [],
                "books": [{
                    "title": "Title Merge Shared Book",
                    "libraryName": "Title Merge Library",
                    "authorName": "Title Merge Different Author",
                    "publicationYear": 2001,
                    "publisher": "Updated Publisher",
                    "status": "ACTIVE"
                }],
                "loans": []
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(differentAuthorJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        java.util.List<Title> afterList = bookRepository.findAllByTitleOrderByIdAsc("Title Merge Shared Book");
        org.junit.jupiter.api.Assertions.assertEquals(1, afterList.size(),
                "Same title must merge into one row (no uk_book_title / 23505 duplicate insert)");
        Title after = afterList.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(existingId, after.getId(), "Must update existing lowest-id row");
        org.junit.jupiter.api.Assertions.assertEquals("Title Merge Different Author", after.getAuthor().getName(),
                "Author should be overwritten when DTO provides one");
        org.junit.jupiter.api.Assertions.assertEquals(2001, after.getPublicationYear());
        org.junit.jupiter.api.Assertions.assertEquals("Updated Publisher", after.getPublisher());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testImportJson_NameOnlyAuthorKeepsExistingDetails() throws Exception {
        String authorName = "Preserve Details Author";
        String fullAuthorJson = """
            {
                "libraries": [{"branchName": "Preserve Author Library", "librarySystemName": "Preserve System"}],
                "authors": [{
                    "name": "Preserve Details Author",
                    "alternateNames": ["Pen Name", "Catalog Form"],
                    "dateOfBirth": "1853-12-26",
                    "dateOfDeath": "1932-07-20",
                    "religiousAffiliation": "Catholic",
                    "birthCountry": "France",
                    "nationality": "French",
                    "briefBiography": "A filled-in life of the author that a name-only import must keep.",
                    "grokipediaUrl": "https://grokipedia.example/preserve-details-author"
                }],
                "books": [{
                    "title": "Preserve Author First Book",
                    "libraryName": "Preserve Author Library",
                    "authorName": "Preserve Details Author"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(fullAuthorJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        Author before = reloadAuthor(authorName);
        Long authorId = before.getId();
        assertAuthorDetails(before);

        String nameOnlyJson = """
            {
                "authors": [{"name": "Preserve Details Author"}],
                "books": [{
                    "title": "Preserve Author Second Book",
                    "libraryName": "Preserve Author Library",
                    "authorName": "Preserve Details Author"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(nameOnlyJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        Author afterNameOnly = reloadAuthor(authorName);
        org.junit.jupiter.api.Assertions.assertEquals(authorId, afterNameOnly.getId());
        assertAuthorDetails(afterNameOnly);
        Title secondBook = bookRepository.findAllByTitleOrderByIdAsc("Preserve Author Second Book").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(authorId, secondBook.getAuthor().getId());

        String nationalityOnlyJson = """
            {
                "authors": [{
                    "name": "Preserve Details Author",
                    "nationality": "Breton"
                }]
            }
            """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/import/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(nationalityOnlyJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", equalTo(true)));

        Author afterNationality = reloadAuthor(authorName);
        org.junit.jupiter.api.Assertions.assertEquals(authorId, afterNationality.getId());
        org.junit.jupiter.api.Assertions.assertEquals("Breton", afterNationality.getNationality());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(1853, 12, 26), afterNationality.getDateOfBirth());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(1932, 7, 20), afterNationality.getDateOfDeath());
        org.junit.jupiter.api.Assertions.assertEquals("Catholic", afterNationality.getReligiousAffiliation());
        org.junit.jupiter.api.Assertions.assertEquals("France", afterNationality.getBirthCountry());
        org.junit.jupiter.api.Assertions.assertEquals(
                "A filled-in life of the author that a name-only import must keep.",
                afterNationality.getBiographicalEssay());
        org.junit.jupiter.api.Assertions.assertEquals(
                "https://grokipedia.example/preserve-details-author",
                afterNationality.getGrokipediaUrl());
        org.junit.jupiter.api.Assertions.assertEquals(
                List.of("Pen Name", "Catalog Form"),
                afterNationality.getAlternateNames());
    }

    private Author reloadAuthor(String name) {
        entityManager.flush();
        entityManager.clear();
        List<Author> found = authorRepository.findAllByNameOrderByIdAsc(name);
        org.junit.jupiter.api.Assertions.assertEquals(1, found.size(), "Expected one author named " + name);
        return found.get(0);
    }

    private void assertAuthorDetails(Author author) {
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(1853, 12, 26), author.getDateOfBirth());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(1932, 7, 20), author.getDateOfDeath());
        org.junit.jupiter.api.Assertions.assertEquals("Catholic", author.getReligiousAffiliation());
        org.junit.jupiter.api.Assertions.assertEquals("France", author.getBirthCountry());
        org.junit.jupiter.api.Assertions.assertEquals("French", author.getNationality());
        org.junit.jupiter.api.Assertions.assertEquals(
                "A filled-in life of the author that a name-only import must keep.",
                author.getBiographicalEssay());
        org.junit.jupiter.api.Assertions.assertEquals(
                "https://grokipedia.example/preserve-details-author",
                author.getGrokipediaUrl());
        org.junit.jupiter.api.Assertions.assertEquals(List.of("Pen Name", "Catalog Form"), author.getAlternateNames());
    }

}
