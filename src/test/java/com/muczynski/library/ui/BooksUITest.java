/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.ui;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.muczynski.library.LibraryApplication;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * UI Tests for Books functionality using Playwright.
 * Tests book CRUD operations, filters, and LOC lookup.
 */
@SpringBootTest(classes = LibraryApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Sql(value = "classpath:data-books.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class BooksUITest {

    @LocalServerPort
    private int port;

    private Playwright playwright;
    private Browser browser;
    private BrowserContext context;
    private Page page;

    @BeforeAll
    void launchBrowser() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
    }

    @AfterAll
    void closeBrowser() {
        if (browser != null) {
            browser.close();
        }
        if (playwright != null) {
            playwright.close();
        }
    }

    @BeforeEach
    void createContextAndPage() {
        context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1280, 1600)); // Increased height for tall modal dialogs
        page = context.newPage();
        page.setDefaultTimeout(20000L);

        // Login as librarian before each test
        loginAsLibrarian();
    }

    @AfterEach
    void closeContext() {
        if (context != null) {
            context.close();
        }
    }

    private String getBaseUrl() {
        return "http://localhost:" + port;
    }

    /**
     * Helper method to login as librarian and navigate to books page
     */
    private void loginAsLibrarian() {
        page.navigate(getBaseUrl() + "/login");
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for React to render
        page.waitForSelector("[data-test='login-username']",
            new Page.WaitForSelectorOptions().setTimeout(30000L));

        // Fill login form
        page.fill("[data-test='login-username']", "librarian");
        page.fill("[data-test='login-password']", "password");

        // Submit
        page.click("[data-test='login-submit']");

        // Wait for successful login and redirect to books page
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(10000L));
    }

    @Test
    @DisplayName("Should display books page with all elements")
    void testBooksPageLayout() {
        // Already on books page from login
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Verify page title
        assertThat(page.locator("h1")).containsText("Titles");

        // Verify add book button, with Titles from Feed to its right
        Locator addButton = page.locator("[data-test='add-book']");
        assertThat(addButton).isVisible();
        assertThat(addButton).containsText("Add Title");
        Locator feedButton = page.locator("[data-test='books-from-feed']");
        assertThat(feedButton).isVisible();
        assertThat(feedButton).containsText("Titles from Feed");
        BoundingBox addBox = addButton.boundingBox();
        BoundingBox feedBox = feedButton.boundingBox();
        Assertions.assertNotNull(addBox);
        Assertions.assertNotNull(feedBox);
        Assertions.assertTrue(feedBox.x > addBox.x,
                "Titles from Feed should sit to the right of Add Title");

        // Title filter only searches on Enter or the Search button
        assertThat(page.locator("[data-test='books-title-filter']")).isVisible();
        Locator searchButton = page.locator("[data-test='books-search-button']");
        assertThat(searchButton).isVisible();
        assertThat(searchButton).containsText("Search");

        // Verify filter chip rows are present (chip-style, not radio buttons)
        assertThat(page.locator("[data-test='book-filter-ydl']")).isVisible();
        assertThat(page.locator("[data-test='book-filter-emu']")).isVisible();
        assertThat(page.locator("[data-test='book-filter-acla']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-ydl-audio']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-ydl-book']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-ydl-ebook']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-emu-audio']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-emu-book']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-emu-ebook']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-acla-audio']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-acla-book']")).isVisible();
        assertThat(page.locator("[data-test='filter-has-acla-ebook']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-ydl-audio']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-ydl-book']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-ydl-ebook']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-emu-audio']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-emu-book']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-emu-ebook']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-acla-audio']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-acla-book']")).isVisible();
        assertThat(page.locator("[data-test='filter-without-acla-ebook']")).isVisible();
        assertThat(page.locator("[data-test='filter-3-letter-loc']")).hasCount(0);
        assertThat(page.locator("[data-test='book-type-filter-chips']")).isVisible();
        assertThat(page.locator("[data-test='book-source-filter-chips']")).isVisible();
        assertThat(page.locator("[data-test='filter-description-min-chars']")).hasCount(0);
        assertThat(page.locator("[data-test='filter-description-max-chars']")).hasCount(0);
        assertThat(page.getByText("Description length")).hasCount(0);
        assertThat(page.locator("[data-test='filter-most-recent']")).hasCount(0);
        assertThat(page.locator("[data-test='book-library-filters-title']")).containsText("Libraries");
        assertThat(page.locator("[data-test='book-free-text-filters-title']")).containsText("Free Online Text");
        assertThat(page.locator("[data-test='book-type-filter-chips'] [data-test='filter-without-free-text-urls']")).isVisible();
        assertThat(page.locator("[data-test='book-source-filter-chips'] [data-test='filter-without-free-text-urls']")).hasCount(0);
        BoundingBox itemTypeBox = page.locator("[data-test='item-type-filters']").boundingBox();
        BoundingBox ydlBox = page.locator("[data-test='book-filter-ydl']").boundingBox();
        Assertions.assertNotNull(itemTypeBox);
        Assertions.assertNotNull(ydlBox);
        Assertions.assertTrue(itemTypeBox.y < ydlBox.y,
                "Item type filters should sit above the libraries");
        assertThat(page.locator("[data-test='filter-without-loc']")).hasCount(0);
        assertThat(page.locator("[data-test='status-filter-without-loc']")).containsText("Without LOC");
        assertThat(page.locator("[data-test='book-price-filters']")).isVisible();
        assertThat(page.locator("[data-test='book-price-filters-title']")).containsText("Prices");
        assertThat(page.locator("[data-test='book-price-filters'] [data-test='open-in-prices']")).isVisible();
        assertThat(page.locator("[data-test='book-price-filter-clear']")).hasCount(0);
        assertThat(page.locator("[data-test='filter-with-prices']")).isVisible();
        assertThat(page.locator("[data-test='filter-with-prices']")).containsText("Titles with Pricing");
        assertThat(page.locator("[data-test='filter-no-prices']")).isVisible();
        assertThat(page.locator("[data-test='filter-no-prices']")).containsText("Titles without Pricing");
        assertThat(page.locator("[data-test='filter-lookup-errors']")).isVisible();
        assertThat(page.locator("[data-test='filter-lookup-errors']")).containsText("Lookup Errors");
        assertThat(page.locator("[data-test='filter-price-older']")).isVisible();
        assertThat(page.locator("[data-test='filter-price-hardcover']")).hasCount(0);
        assertThat(page.locator("[data-test='filter-price-other-unknown']")).hasCount(0);
        assertThat(page.locator("[data-test='filter-price-older-days']")).isVisible();
        assertThat(page.locator("[data-test='filter-library-checked-older']")).isVisible();
        assertThat(page.locator("[data-test='filter-library-checked-older-days']")).isVisible();
        assertThat(page.locator("[data-test='filter-library-lookup-error']")).isVisible();
        assertThat(page.locator("[data-test='filter-free-text-searched-older']")).isVisible();
        assertThat(page.locator("[data-test='free-text-searched-older']")).containsText("Free text not searched recently");
        assertThat(page.locator("[data-test='filter-free-text-searched-older-days']")).isDisabled();
        assertThat(page.locator("[data-test='filter-without-grokipedia']")).isVisible();
        assertThat(page.locator("[data-test='filter-title-not-chicago']")).isVisible();
        assertThat(page.locator("[data-test='filter-title-not-chicago']")).containsText("Title not Chicago case");
        assertThat(page.locator("[data-test='filter-author-not-canonical']")).isVisible();
        assertThat(page.locator("[data-test='filter-author-not-canonical']")).containsText("Author not canonical");
        assertThat(page.locator("[data-test='filter-with-grokipedia']")).isVisible();
        assertThat(page.locator("[data-test='book-source-filter-chips'] [data-test='filter-without-genres']")).hasCount(0);
        assertThat(page.locator("[data-test='book-label-filters'] [data-test='filter-without-genres']")).isVisible();
        assertThat(page.locator("[data-test='book-label-filters'] [data-test='filter-without-genres']")).containsText("No genres");
        assertThat(page.locator("[data-test='status-filters']")).isVisible();
        assertThat(page.locator("[data-test='status-filters']")).containsText("Status");
        assertThat(page.locator("[data-test='status-filter-in-library']")).containsText("In-library");
        assertThat(page.locator("[data-test='status-filter-electronic-resource']")).containsText("Electronic resource");
        assertThat(page.locator("[data-test='status-filter-requested']")).containsText("Requested");
        assertThat(page.locator("[data-test='filter-requested-status']")).hasCount(0);
        assertThat(page.locator("[data-test='filter-not-active-status']")).hasCount(0);
        assertThat(page.locator("[data-test='reading-difficulty-filters']")).isVisible();
        assertThat(page.locator("[data-test='reading-difficulty-filters']")).containsText("Reading Difficulty");
        assertThat(page.locator("[data-test='reading-difficulty-filter-unset']")).containsText("Unset");

        // Verify initial book is displayed
        assertThat(page.locator("text=Initial Book")).isVisible();

        // Stats placeholder holds the bulk-action slot when nothing is selected
        assertThat(page.locator("[data-test='table-stats-placeholder']")).isVisible();
        assertThat(page.locator("[data-test='table-count']")).isVisible();
        assertThat(page.locator("[data-test='search-results-count']")).isVisible();
        assertThat(page.locator("[data-test='database-count']")).isVisible();
        assertThat(page.locator("[data-test='database-count']")).containsText("in the Sacred Heart Library System");
        assertThat(page.locator("[data-test='price-statistics']")).hasCount(0);
        Locator tableBranch = page.locator("[data-test='table-branch-name']");
        assertThat(tableBranch).isVisible();
        assertThat(page.locator("[data-test='table-branch-name'] [data-test='app-name']")).hasText("St. Martin de Porres");
        assertThat(page.locator("[data-test='table-branch-name'] [data-test='app-sub-name']")).hasText("Sacred Heart Library System");
        assertThat(page.locator("[data-test='bulk-lookup-ydl']")).not().isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-acla']")).not().isVisible();

        page.locator("[data-test='filter-free-text-searched-older']").scrollIntoViewIfNeeded();
        page.click("[data-test='filter-free-text-searched-older']");
        page.waitForURL(url -> url.contains("freeTextSearchedOlderDays=90") && !url.contains("mostRecent"),
                new Page.WaitForURLOptions().setTimeout(10000L));
        assertThat(page.locator("[data-test='filter-free-text-searched-older-days']")).isEnabled();
    }

    @Test
    @DisplayName("Should show the author's Grokipedia link on the books table and book view")
    void shouldShowAuthorGrokipediaLinkOnBooksTableAndView() {
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        Locator tableLink = page.locator("[data-test='book-author-grokipedia-1']");
        assertThat(tableLink).isVisible();
        assertThat(tableLink).hasAttribute("href", "https://grokipedia.com/page/Initial_Author");

        page.click("text=Initial Book");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));
        Locator viewLink = page.locator("[data-test='book-author-grokipedia-link']");
        assertThat(viewLink).isVisible();
        assertThat(viewLink).hasAttribute("href", "https://grokipedia.com/page/Initial_Author");
    }

    @Test
    @DisplayName("Should navigate to add book page when clicking Add Book button")
    void testOpenAddBookForm() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Click add book button
        page.click("[data-test='add-book']");

        // Wait for navigation to /books/new
        page.waitForURL("**/titles/new", new Page.WaitForURLOptions().setTimeout(10000L));

        // Verify we're on the add book page
        assertThat(page.locator("text=Add New Title")).isVisible();

        // Verify all form fields are present
        assertThat(page.locator("[data-test='book-title']")).isVisible();
        assertThat(page.locator("[data-test='book-author']")).isVisible();
        assertThat(page.locator("[data-test='book-branch']")).isVisible();
        page.waitForSelector("[data-test='book-branch'] option[value='1']",
            new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.ATTACHED)
                .setTimeout(10000L));
        assertThat(page.locator("[data-test='book-branch']"))
                .hasValue("1", new LocatorAssertions.HasValueOptions().setTimeout(10000));
        assertThat(page.locator("[data-test='book-year']")).isVisible();
        assertThat(page.locator("[data-test='book-binding']")).isVisible();
        assertThat(page.locator("[data-test='book-publisher']")).isVisible();
        assertThat(page.locator("[data-test='book-loc']")).isVisible();
        assertThat(page.locator("[data-test='book-status']")).isVisible();
        assertThat(page.locator("[data-test='book-form-submit']")).isVisible();
        assertThat(page.locator("[data-test='book-free-text-last-searched']")).containsText("never");
    }

    @Test
    @DisplayName("Should create a new book successfully")
    void testCreateBook() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Click add book button
        page.click("[data-test='add-book']");

        // Wait for navigation to /books/new
        page.waitForURL("**/titles/new", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for form to load
        page.waitForSelector("[data-test='book-title']", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Fill in the form
        page.fill("[data-test='book-title']", "New Test Book");
        // Author is a combobox: click to focus, type to filter, then click the matching option
        page.click("[data-test='book-author-input']");
        page.keyboard().type("Initial");
        page.waitForSelector("[data-test='book-author-option']",
            new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.click("[data-test='book-author-option']");
        // Wait for branch options to load (branches fetched from API)
        // Use ATTACHED state since <option> elements inside <select> are not "visible" in Playwright
        page.waitForSelector("[data-test='book-branch'] option[value='1']",
            new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.ATTACHED)
                .setTimeout(10000L));
        page.selectOption("[data-test='book-branch']", "1"); // Select first branch
        page.fill("[data-test='book-year']", "2024");
        page.fill("[data-test='book-publisher']", "Test Publisher");
        page.fill("[data-test='book-loc']", "BX1234 .T45 2024");
        page.selectOption("[data-test='book-status']", "ACTIVE");

        // Submit the form
        page.click("[data-test='book-form-submit']");

        // Should navigate back to /books after successful creation
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(15000L));

        // Wait for network to settle after navigation
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // The new book is added today so it appears under the default mostRecent chip filter.
        // Verify new book is in the table (allowing up to 30s total)
        assertThat(page.locator("text=New Test Book"))
            .isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(30000));
    }

    @Test
    @DisplayName("Should show validation error when required fields are missing")
    void testCreateBookValidation() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Click add book button
        page.click("[data-test='add-book']");

        // Wait for navigation to /books/new
        page.waitForURL("**/titles/new", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for form to load
        page.waitForSelector("[data-test='book-title']", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Try to submit without filling required fields
        page.click("[data-test='book-form-submit']");

        // Verify error message appears
        assertThat(page.locator("text=Title, Author, and Library are required")).isVisible();
    }

    @Test
    @DisplayName("Should edit an existing book")
    void testEditBook() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Initial Book uses CURRENT_TIMESTAMP so it appears under the default mostRecent chip.
        // Wait for initial book to be visible
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on book title to view it
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Click edit button
        page.click("[data-test='book-view-edit']");

        // Wait for navigation to /books/1/edit
        page.waitForURL("**/titles/1/edit", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for form to load
        page.waitForSelector("text=Edit Title", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Verify we're editing the right book
        assertThat(page.locator("[data-test='book-title']")).hasValue("Initial Book");
        assertThat(page.locator("[data-test='book-free-text-last-searched']")).containsText("never");

        // Update the title and two alternate titles
        page.fill("[data-test='book-title']", "Updated Book Title");
        page.fill("[data-test='book-alternate-titles']", "On Loving God\nDe diligendo Deo");

        // Submit the form
        page.click("[data-test='book-form-submit']");

        // Should navigate back to /books/1 (view page) after successful edit
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Verify updated title and both alternate titles on the view page
        assertThat(page.locator("[data-test='book-title']")).containsText("Updated Book Title");
        assertThat(page.locator("[data-test='book-alternate-title']")).containsText("On Loving God");
        assertThat(page.locator("[data-test='book-alternate-title']")).containsText("De diligendo Deo");
    }

    @Test
    @DisplayName("Should save a rejected Grokipedia URL and a rejected catalog match")
    void testSaveRejectedMatches() {
        page.click("text=Initial Book");
        page.waitForURL("**/titles/1");
        page.click("[data-test='book-view-edit']");
        page.waitForURL("**/titles/1/edit");
        page.waitForSelector("[data-test='book-invalid-grokipedia']");

        page.locator("[data-test='book-invalid-grokipedia'] summary").click();
        page.fill("[data-test='book-invalid-grokipedia-url']", "https://grokipedia.com/page/Other_Book");
        page.fill("[data-test='book-invalid-grokipedia-reason']", "different book");
        page.click("[data-test='book-invalid-grokipedia-add']");

        page.locator("[data-test='book-invalid-holdings'] summary").click();
        page.selectOption("[data-test='book-invalid-holdings-library']", "YDL");
        page.fill("[data-test='book-invalid-holdings-key']", "e71f094a");
        page.fill("[data-test='book-invalid-holdings-reason']", "wrong book");
        page.click("[data-test='book-invalid-holdings-add']");
        page.click("[data-test='book-form-submit']");
        page.waitForURL("**/titles/1");

        page.click("[data-test='book-view-edit']");
        page.waitForURL("**/titles/1/edit");
        page.locator("[data-test='book-invalid-grokipedia'] summary").click();
        page.locator("[data-test='book-invalid-holdings'] summary").click();
        assertThat(page.locator("[data-test='book-invalid-grokipedia']")).containsText("https://grokipedia.com/page/Other_Book");
        assertThat(page.locator("[data-test='book-invalid-holdings']")).containsText("e71f094a");
    }

    @Test
    @DisplayName("Should save checked and cleared YDL, EMU, ACLA, WCC, and MSU availability")
    void testEditBookAvailabilityCheckboxes() {
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.click("text=Initial Book");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));
        page.click("[data-test='book-view-edit']");
        page.waitForURL("**/titles/1/edit", new Page.WaitForURLOptions().setTimeout(10000L));
        page.waitForSelector("[data-test='book-emu-paper-available']", new Page.WaitForSelectorOptions().setTimeout(10000L));

        page.locator("[data-test='book-emu-paper-available']").check();
        page.locator("[data-test='book-ydl-audio-available']").check();
        page.locator("[data-test='book-acla-ebook-available']").check();
        page.locator("[data-test='book-wcc-paper-available']").check();
        page.locator("[data-test='book-msu-paper-available']").check();
        page.click("[data-test='book-form-submit']");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='emu-paper-status']")).containsText("Available");
        assertThat(page.locator("[data-test='ydl-audio-status']")).containsText("Available");
        assertThat(page.locator("[data-test='acla-ebook-status']")).containsText("Available");
        assertThat(page.locator("[data-test='wcc-paper-status']")).containsText("Available");
        assertThat(page.locator("[data-test='msu-paper-status']")).containsText("Available");
        assertThat(page.locator("[data-test='emu-last-checked']")).containsText("never");

        page.click("[data-test='book-view-edit']");
        page.waitForURL("**/titles/1/edit", new Page.WaitForURLOptions().setTimeout(10000L));
        assertThat(page.locator("[data-test='book-emu-paper-available']")).isChecked();
        page.locator("[data-test='book-emu-paper-available']").uncheck();
        page.locator("[data-test='book-ydl-audio-available']").uncheck();
        page.locator("[data-test='book-acla-ebook-available']").uncheck();
        page.locator("[data-test='book-wcc-paper-available']").uncheck();
        page.locator("[data-test='book-msu-paper-available']").uncheck();
        page.click("[data-test='book-form-submit']");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='emu-paper-status']")).containsText("Not available");
        assertThat(page.locator("[data-test='ydl-audio-status']")).containsText("Not available");
        assertThat(page.locator("[data-test='acla-ebook-status']")).containsText("Not available");
        assertThat(page.locator("[data-test='wcc-paper-status']")).containsText("Not available");
        assertThat(page.locator("[data-test='msu-paper-status']")).containsText("Not available");
    }

    @Test
    @DisplayName("Should delete a book with confirmation")
    void testDeleteBook() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Initial Book uses CURRENT_TIMESTAMP so it appears under the default mostRecent chip.
        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on book title to view it
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Click delete button
        page.click("[data-test='book-view-delete']");

        // Wait for confirmation to appear (inline on page, not a modal)
        page.waitForSelector("text=Are you sure you want to delete this title", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Confirm deletion
        page.click("[data-test='confirm-delete-book']");

        // Should navigate back to /books after successful deletion
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(15000L));

        // Wait for the books list to refetch after deletion
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Verify book is no longer in table (allow time for refetch to complete)
        assertThat(page.locator("text=Initial Book"))
            .not().isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
    }

    @Test
    @DisplayName("Should show the initial book when Recent Arrivals is off")
    void testNoChipsShowAllBooks() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        assertThat(page.locator("[data-test='filter-most-recent']")).hasCount(0);
        assertThat(page.locator("text=Initial Book")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
    }

    @Test
    @DisplayName("Should filter books by 'Without LOC' chip")
    @SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
    @Sql(scripts = "/data-books-electronic-without-loc.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    void testFilterWithoutLoc() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Recent Arrivals starts off, so both books are in the full list.
        assertThat(page.locator("text=Initial Book")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
        assertThat(page.locator("text=Electronic Resource Without LOC"))
                .isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));

        // Click "Without LOC" status chip
        page.click("[data-test='status-filter-without-loc']");

        // Initial book has no LOC (loc_number is NULL in test data), so it should be visible
        // under the "Without LOC" chip. Electronic resources are not shelved and must be excluded.
        assertThat(page.locator("text=Initial Book")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
        assertThat(page.locator("text=Electronic Resource Without LOC"))
                .not().isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
        assertThat(page.locator("[data-test='filter-most-recent']")).hasCount(0);
        Assertions.assertTrue(page.url().contains("status=without-loc"),
                "URL should contain status=without-loc, got: " + page.url());
    }

    @Test
    @DisplayName("Recent Arrivals stays off the Titles page and still filters from the URL")
    void testFilterMostRecent() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        assertThat(page.locator("[data-test='filter-most-recent']")).hasCount(0);
        assertThat(page.locator("text=Initial Book")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));

        page.navigate(getBaseUrl() + "/titles?mostRecent=true");
        page.waitForLoadState(LoadState.NETWORKIDLE);
        assertThat(page.locator("[data-test='filter-most-recent']")).hasCount(0);
        assertThat(page.locator("text=Initial Book")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
        Assertions.assertTrue(page.url().contains("mostRecent=true"),
                "A mostRecent URL should keep filtering, got: " + page.url());
    }

    @Test
    @DisplayName("Title filter searches only on Enter or the Search button")
    void testTitleFilterUpdatesUrl() {
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("[data-test='books-title-filter']",
                new Page.WaitForSelectorOptions().setTimeout(10000L));

        page.fill("[data-test='books-title-filter']", "Initial");
        Assertions.assertFalse(page.url().contains("q="),
                "Typing should not search until Enter or Search, got: " + page.url());
        assertThat(page.locator("text=Initial Book")).isVisible();

        page.click("[data-test='books-search-button']");
        page.waitForURL(url -> url.contains("q=Initial"), new Page.WaitForURLOptions().setTimeout(10000L));
        assertThat(page.locator("text=Initial Book")).isVisible();

        page.fill("[data-test='books-title-filter']", "NoSuchTitleZZZ");
        Assertions.assertTrue(page.url().contains("q=Initial"),
                "Unsubmitted typing should keep the previous query, got: " + page.url());
        assertThat(page.locator("text=Initial Book")).isVisible();
        assertThat(page.locator("[data-test='books-title-filter']")).hasValue("NoSuchTitleZZZ");

        page.press("[data-test='books-title-filter']", "Enter");
        page.waitForURL(url -> url.contains("q=NoSuchTitleZZZ"), new Page.WaitForURLOptions().setTimeout(10000L));
        assertThat(page.locator("text=Initial Book"))
                .not().isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
    }

    @Test
    @DisplayName("Books filters restore from the URL")
    void testBooksFiltersRestoreFromUrl() {
        page.navigate(getBaseUrl() + "/titles?q=Initial&withoutLoc=true");
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("[data-test='books-title-filter']",
                new Page.WaitForSelectorOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='books-title-filter']")).hasValue("Initial");
        assertThat(page.locator("[data-test='status-filter-without-loc']")).hasAttribute("aria-pressed", "true");
        assertThat(page.locator("text=Initial Book")).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000));
        assertThat(page.locator("[data-test='filter-most-recent']")).hasCount(0);
    }

    @Test
    @DisplayName("Book detail shows title-loaned availability and checkout")
    void testBookDetailShowsAvailabilityAndCheckout() {
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.click("text=Initial Book");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='book-loaned-badge']"))
                .hasText("Available", new LocatorAssertions.HasTextOptions().setTimeout(10000));
        assertThat(page.locator("[data-test='checkout-this-book']")).isVisible();
    }

    @Test
    @DisplayName("Checkout this book prefills the loan form")
    void testCheckoutThisBookPrefillsLoanForm() {
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.click("text=Initial Book");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        page.click("[data-test='checkout-this-book']");
        page.waitForURL(url -> url.contains("/loans/new") && url.contains("bookId=1"),
                new Page.WaitForURLOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='loan-title-filter']")).hasValue("Initial Book");
        assertThat(page.locator("[data-test='loan-author-filter']")).hasValue("Initial Author");
        assertThat(page.locator("[data-test='loan-user-filter']")).hasValue("librarian");
        assertThat(page.locator("[data-test='loan-book-select']"))
                .hasValue("1", new LocatorAssertions.HasValueOptions().setTimeout(15000));
        assertThat(page.locator("[data-test='loan-user-select']"))
                .hasValue("1", new LocatorAssertions.HasValueOptions().setTimeout(10000));
    }

    @Test
    @DisplayName("Patron checkout this book prefills the patron")
    void testPatronCheckoutThisBookPrefillsPatron() {
        page.navigate(getBaseUrl() + "/login");
        page.waitForSelector("[data-test='login-username']",
                new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.fill("[data-test='login-username']", "testuser");
        page.fill("[data-test='login-password']", "password");
        page.click("[data-test='login-submit']");
        page.waitForURL("**/search", new Page.WaitForURLOptions().setTimeout(10000L));

        page.navigate(getBaseUrl() + "/titles/1");
        page.waitForSelector("[data-test='book-title']", new Page.WaitForSelectorOptions().setTimeout(10000L));
        assertThat(page.locator("[data-test='book-loaned-badge']"))
                .hasText("Available", new LocatorAssertions.HasTextOptions().setTimeout(10000));
        assertThat(page.locator("[data-test='book-view-ydl-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-emu-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-acla-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-wcc-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-msu-lookup']")).isVisible();
        assertThat(page.locator("[data-test='ydl-last-checked']")).containsText("never");

        page.click("[data-test='checkout-this-book']");
        page.waitForURL(url -> url.contains("/loans/new") && url.contains("borrower=testuser"),
                new Page.WaitForURLOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='loan-title-filter']")).hasValue("Initial Book");
        assertThat(page.locator("[data-test='loan-user-filter']")).hasValue("testuser");
    }

    @Test
    @DisplayName("Should display LOC lookup button when editing book")
    void testLocLookupButtonVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on book title to view it
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Click edit button
        page.click("[data-test='book-view-edit']");

        // Wait for navigation to /books/1/edit
        page.waitForURL("**/titles/1/edit", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for edit page to load
        page.waitForSelector("text=Edit Title", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Verify LOC lookup button is visible (only for editing)
        assertThat(page.locator("[data-test='lookup-loc-button']")).isVisible();
        assertThat(page.locator("[data-test='lookup-loc-button']")).containsText("Lookup");

        // Verify date added, last modified, and loan count fields are visible on edit form
        assertThat(page.locator("[data-test='book-date-added']")).isVisible();
        assertThat(page.locator("[data-test='book-form-last-modified']")).isVisible();
        assertThat(page.locator("[data-test='book-form-loan-count']")).isVisible();

        // Verify AI operation buttons are visible on edit form
        assertThat(page.locator("[data-test='book-operation-title-author-from-photo']")).isVisible();
        assertThat(page.locator("[data-test='book-operation-book-from-title-author']")).isVisible();
    }

    @Test
    @DisplayName("Should display AI Suggest button in book form")
    void testAiSuggestButtonVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Open add book form
        page.click("[data-test='add-book']");

        // Wait for navigation to /books/new
        page.waitForURL("**/titles/new", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for form to load
        page.waitForSelector("[data-test='book-title']", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Verify AI Suggest button is visible
        assertThat(page.locator("[data-test='suggest-loc-button']")).isVisible();
        assertThat(page.locator("[data-test='suggest-loc-button']")).containsText("AI Suggest");
    }

    @Test
    @DisplayName("Should navigate back when clicking Cancel button")
    void testCancelBookForm() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Open add book form
        page.click("[data-test='add-book']");

        // Wait for navigation to /books/new
        page.waitForURL("**/titles/new", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for form to load
        page.waitForSelector("text=Add New Title", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click cancel button
        page.click("[data-test='book-form-cancel']");

        // Should navigate back to /books
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(10000L));

        // Verify we're back on books list page
        assertThat(page.locator("h1")).containsText("Titles");
    }

    @Test
    @DisplayName("Should show book count in footer")
    void testBookCount() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Should show count of books
        assertThat(page.locator("text=Showing 1 title")).isVisible();
    }

    @Test
    @DisplayName("Should display book details in table")
    void testBookTableDetails() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for book to appear
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Verify book details are shown
        assertThat(page.locator("text=Initial Book")).isVisible();
        assertThat(page.locator("text=Initial Author")).isVisible();
        assertThat(page.locator("[data-test='book-reading-difficulty-1']")).containsText("Children");
        assertThat(page.locator("[data-test='book-binding-1']")).containsText("Unknown");
        // Active status badge is shown in the Status column (exact: not "Not Active Status")
        assertThat(page.getByText("Active", new Page.GetByTextOptions().setExact(true))).isVisible();
    }

    @Test
    @DisplayName("Books on a phone use a card list that fits the screen")
    void testBooksLayoutOnPhone() {
        page.setViewportSize(375, 667);
        page.navigate(getBaseUrl() + "/titles");
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("[data-test='books-phone-list']",
                new Page.WaitForSelectorOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='data-table']")).hasCount(0);
        assertThat(page.locator("[data-test='book-title-link-1']")).isVisible();
        assertThat(page.locator("[data-test='book-title-link-1']")).containsText("Initial Book");
        assertThat(page.locator("[data-test='edit-book-1']")).isVisible();
        assertThat(page.locator("text=Date Added")).hasCount(0);

        int scrollWidth = ((Number) page.evaluate("document.documentElement.scrollWidth")).intValue();
        int clientWidth = ((Number) page.evaluate("document.documentElement.clientWidth")).intValue();
        Assertions.assertTrue(scrollWidth <= clientWidth + 1,
                "Books page should not scroll sideways on a phone, scrollWidth="
                        + scrollWidth + " clientWidth=" + clientWidth);

        BoundingBox title = page.locator("[data-test='book-phone-body-1']").boundingBox();
        BoundingBox edit = page.locator("[data-test='edit-book-1']").boundingBox();
        Assertions.assertNotNull(title, "Title block should have a bounding box");
        Assertions.assertNotNull(edit, "Edit action should have a bounding box");
        Assertions.assertTrue(title.width >= 160,
                "Title block should keep a readable width on a phone, got " + title.width);
        Assertions.assertTrue(edit.x >= 0 && edit.x + edit.width <= clientWidth + 1,
                "Edit action should stay inside the phone viewport, x=" + edit.x
                        + " right=" + (edit.x + edit.width));
    }

    @Test
    @DisplayName("Should display edit, clone, and delete buttons on book view page")
    void testBookViewPageButtons() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on the book title to navigate to view page
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Verify Edit, Clone, and Delete buttons are visible for librarian
        assertThat(page.locator("[data-test='book-view-edit']")).isVisible();
        assertThat(page.locator("[data-test='book-view-clone']")).isVisible();
        assertThat(page.locator("[data-test='book-view-delete']")).isVisible();

        // Verify Back button is visible
        assertThat(page.locator("[data-test='back-to-books']")).isVisible();

        // Verify last modified and loan count fields are visible
        assertThat(page.locator("[data-test='book-last-modified']")).isVisible();
        assertThat(page.locator("[data-test='book-loan-count']")).isVisible();
        assertThat(page.locator("[data-test='free-text-last-searched']")).containsText("never");
    }

    @Test
    @DisplayName("Should display YDL availability section and retry button on book view page")
    void testYdlAvailabilitySectionVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on the book title to navigate to view page
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Verify the YDL Availability section and its lookup button are visible
        assertThat(page.locator("[data-test='ydl-availability-section']")).isVisible();
        assertThat(page.locator("[data-test='book-view-ydl-check-link']")).isVisible();
        assertThat(page.locator("[data-test='book-view-ydl-check-link']")).hasText("Go to YDL");
        assertThat(page.locator("[data-test='book-view-ydl-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-ydl-lookup']")).containsText("Lookup YDL Availability");
        assertThat(page.locator("[data-test='ydl-last-checked']")).containsText("never");
        assertThat(page.locator("[data-test='ydl-audio-status']")).containsText("Unknown");
    }

    @Test
    @DisplayName("Should show bulk YDL lookup button when a book is selected")
    void testBulkYdlLookupButtonVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book row
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Stats placeholder is visible before selection so the table does not jump
        assertThat(page.locator("[data-test='table-stats-placeholder']")).isVisible();

        // Select the book's row checkbox
        page.click("[data-test='select-checkbox-1']");

        // Verify the bulk actions toolbar appears with the YDL lookup button
        assertThat(page.locator("[data-test='table-stats-placeholder']")).not().isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-ydl']")).isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-ydl']")).containsText("Lookup YDL Availability");
        assertThat(page.locator("[data-test='bulk-lookup-prices']")).isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-prices']")).containsText("Lookup Prices");
    }

    @Test
    @DisplayName("Should display EMU availability section and retry button on book view page")
    void testEmuAvailabilitySectionVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on the book title to navigate to view page
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Verify the EMU Availability section and its lookup button are visible
        assertThat(page.locator("[data-test='emu-availability-section']")).isVisible();
        assertThat(page.locator("[data-test='book-view-emu-check-link']")).isVisible();
        assertThat(page.locator("[data-test='book-view-emu-check-link']")).hasText("Go to EMU");
        assertThat(page.locator("[data-test='book-view-emu-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-emu-lookup']")).containsText("Lookup EMU Availability");
        assertThat(page.locator("[data-test='emu-last-checked']")).containsText("never");
        assertThat(page.locator("[data-test='emu-audio-status']")).containsText("Unknown");
    }

    @Test
    @DisplayName("Should show bulk EMU lookup button when a book is selected")
    void testBulkEmuLookupButtonVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book row
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Select the book's row checkbox
        page.click("[data-test='select-checkbox-1']");

        // Verify the bulk actions toolbar appears with the EMU lookup button
        assertThat(page.locator("[data-test='bulk-lookup-emu']")).isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-emu']")).containsText("Lookup EMU Availability");
    }

    @Test
    @DisplayName("Should display ACLA availability section and retry button on book view page")
    void testAclaAvailabilitySectionVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.click("text=Initial Book");
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        assertThat(page.locator("[data-test='acla-availability-section']")).isVisible();
        assertThat(page.locator("[data-test='book-view-acla-check-link']")).isVisible();
        assertThat(page.locator("[data-test='book-view-acla-check-link']")).hasText("Go to ACLA");
        assertThat(page.locator("[data-test='book-view-acla-lookup']")).isVisible();
        assertThat(page.locator("[data-test='book-view-acla-lookup']")).containsText("Lookup ACLA Availability");
        assertThat(page.locator("[data-test='acla-last-checked']")).containsText("never");
        assertThat(page.locator("[data-test='acla-audio-status']")).containsText("Unknown");
        assertThat(page.locator("[data-test='wcc-availability-section']")).isVisible();
        assertThat(page.locator("[data-test='book-view-wcc-check-link']")).hasText("Go to WCC");
        assertThat(page.locator("[data-test='book-view-wcc-lookup']")).containsText("Lookup WCC Availability");
        assertThat(page.locator("[data-test='wcc-last-checked']")).containsText("never");
        assertThat(page.locator("[data-test='wcc-audio-status']")).containsText("Unknown");
        assertThat(page.locator("[data-test='msu-availability-section']")).isVisible();
        assertThat(page.locator("[data-test='book-view-msu-check-link']")).hasText("Go to MSU");
        assertThat(page.locator("[data-test='book-view-msu-lookup']")).containsText("Lookup MSU Availability");
        assertThat(page.locator("[data-test='msu-last-checked']")).containsText("never");
        assertThat(page.locator("[data-test='msu-audio-status']")).containsText("Unknown");
    }

    @Test
    @DisplayName("Should show bulk ACLA lookup button when a book is selected")
    void testBulkAclaLookupButtonVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.click("[data-test='select-checkbox-1']");

        assertThat(page.locator("[data-test='bulk-lookup-acla']")).isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-acla']")).containsText("Lookup ACLA Availability");
        assertThat(page.locator("[data-test='bulk-lookup-wcc']")).isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-wcc']")).containsText("Lookup WCC Availability");
        assertThat(page.locator("[data-test='bulk-lookup-msu']")).isVisible();
        assertThat(page.locator("[data-test='bulk-lookup-msu']")).containsText("Lookup MSU Availability");
    }

    @Test
    @DisplayName("Should show bulk fill reading difficulty button when a book is selected")
    void testBulkFillReadingDifficultyButtonVisible() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        page.click("[data-test='select-checkbox-1']");

        assertThat(page.locator("[data-test='bulk-fill-reading-difficulty']")).isVisible();
        assertThat(page.locator("[data-test='bulk-fill-reading-difficulty']")).containsText("Fill Reading Difficulty");
        assertThat(page.locator("[data-test='bulk-chicago-title']")).isVisible();
        assertThat(page.locator("[data-test='bulk-chicago-title']")).containsText("Chicago Title Case");
        assertThat(page.locator("[data-test='bulk-canonical-author']")).hasCount(0);
        assertThat(page.locator("[data-test='bulk-add-genre']")).isVisible();
        assertThat(page.locator("[data-test='bulk-add-genre']")).containsText("Add Genre");

        page.click("[data-test='bulk-add-genre']");
        assertThat(page.locator("[data-test='add-genre-modal']")).isVisible();
        assertThat(page.locator("[data-test='add-genre-chip-marian']")).containsText("Marian");
        assertThat(page.locator("[data-test='add-genre-confirm']")).isDisabled();
        assertGenreChipsFitInThePopup();
        page.click("[data-test='add-genre-chip-marian']");
        assertThat(page.locator("[data-test='add-genre-confirm']")).containsText("Add Marian");
        page.click("[data-test='add-genre-confirm']");
        page.waitForSelector("[data-test='add-genre-modal']",
                new Page.WaitForSelectorOptions().setState(WaitForSelectorState.HIDDEN).setTimeout(10000L));
        assertThat(page.locator("[data-entity-id='1']")).containsText("Marian",
                new LocatorAssertions.ContainsTextOptions().setTimeout(15000));
    }

    /**
     * The Add Genre popup stacks six chips per column inside a wide panel.
     * Every chip's box stays inside the panel, and the overlay does not scroll sideways.
     */
    private void assertGenreChipsFitInThePopup() {
        BoundingBox modalBox = page.locator("[data-test='add-genre-modal']").boundingBox();
        BoundingBox chipsBox = page.locator("[data-test='add-genre-chips']").boundingBox();
        Assertions.assertNotNull(modalBox);
        Assertions.assertNotNull(chipsBox);
        Assertions.assertTrue(modalBox.width >= 800,
                "Add Genre popup should be wide, was " + modalBox.width);
        Assertions.assertTrue(chipsBox.x >= modalBox.x - 1,
                "chips start outside the popup");
        Assertions.assertTrue(chipsBox.x + chipsBox.width <= modalBox.x + modalBox.width + 1,
                "chips extend past the right edge of the popup");
        Assertions.assertTrue(chipsBox.y + chipsBox.height <= modalBox.y + modalBox.height + 1,
                "chips extend past the bottom of the popup");

        int chipCount = page.locator("[data-test^='add-genre-chip-']").count();
        for (int i = 0; i < chipCount; i++) {
            BoundingBox chip = page.locator("[data-test^='add-genre-chip-']").nth(i).boundingBox();
            Assertions.assertNotNull(chip);
            Assertions.assertTrue(chip.x >= modalBox.x - 1 && chip.x + chip.width <= modalBox.x + modalBox.width + 1,
                    "a genre chip sits outside the popup");
        }

        String templateRows = (String) page.locator("[data-test='add-genre-chips']")
                .evaluate("el => getComputedStyle(el).gridTemplateRows");
        Assertions.assertEquals(6, templateRows.trim().isEmpty() ? 0 : templateRows.trim().split("\\s+").length,
                "expected six chips per column, grid-template-rows was " + templateRows);

        Boolean scrollsSideways = (Boolean) page.evaluate("""
                () => {
                  const modal = document.querySelector("[data-test='add-genre-modal']");
                  const scroller = modal && modal.closest('.overflow-y-auto');
                  return scroller != null && scroller.scrollWidth > scroller.clientWidth + 1;
                }
                """);
        Assertions.assertNotEquals(Boolean.TRUE, scrollsSideways, "Add Genre popup should not scroll sideways");
    }

    @Test
    @DisplayName("Should navigate to edit form from book view page")
    void testEditFromViewPage() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on the book title to navigate to view page
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Click Edit button
        page.click("[data-test='book-view-edit']");

        // Wait for navigation to /books/1/edit
        page.waitForURL("**/titles/1/edit", new Page.WaitForURLOptions().setTimeout(10000L));

        // Wait for edit form to load
        page.waitForSelector("text=Edit Title", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Verify we're editing the right book
        assertThat(page.locator("[data-test='book-title']")).hasValue("Initial Book");
    }

    @Test
    @DisplayName("Should clone a book from view page")
    void testCloneFromViewPage() {
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Initial Book uses CURRENT_TIMESTAMP so it appears under the default mostRecent chip.
        // Wait for initial book
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));

        // Click on book title to navigate to view page
        page.click("text=Initial Book");

        // Wait for navigation to /books/1
        page.waitForURL("**/titles/1", new Page.WaitForURLOptions().setTimeout(10000L));

        // Click Clone button
        page.click("[data-test='book-view-clone']");

        // Should navigate back to /books after successful clone
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(15000L));

        // Wait for the books list to refetch after cloning
        page.waitForLoadState(LoadState.NETWORKIDLE);

        // Verify cloned book appears in the table (allowing up to 30s total)
        // The clone gets ", c. 2" because the original "Initial Book" already exists (counts as copy 1)
        assertThat(page.locator("text=Initial Book, c. 2"))
            .isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(30000));
    }

    @Test
    @DisplayName("Indefinite loading spinner stays in the window center while the page is scrolled")
    void testLoadingSpinnerStaysCenteredInViewport() {
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("text=Initial Book", new Page.WaitForSelectorOptions().setTimeout(10000L));
        page.setViewportSize(1280, 720);

        // Make the overlay parent taller than the viewport so a content-centered
        // spinner would sit below the fold after scrolling to the top (issue 330).
        page.evaluate("""
            () => {
              const card = document.querySelector('.bg-white.rounded-lg.shadow.relative');
              if (!card) throw new Error('loading overlay parent not found');
              const spacer = document.createElement('div');
              spacer.setAttribute('data-test', 'loading-overlay-height-spacer');
              spacer.style.height = '4000px';
              card.appendChild(spacer);
            }
            """);

        // Leave the summaries response pending until the assertions finish.
        // Resuming on a timer let a slow runner drop the overlay between checks.
        // Returning without resume keeps the request pending (Playwright PendingHandler).
        List<Route> held = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean released = new AtomicBoolean(false);
        page.route(Pattern.compile(".*/api/books/(?:filtered-summaries|summaries).*"), route -> {
            if (released.get()) {
                route.resume();
                return;
            }
            held.add(route);
        });

        try {
            page.locator("[data-test='filter-free-text']").click();
            page.evaluate("window.scrollTo(0, 0)");

            page.waitForFunction("""
                () => {
                  const host = document.querySelector('[data-test="loading-overlay-spinner"]');
                  const spinner = host && host.querySelector('[data-test="spinner"]');
                  if (!host || !spinner) return false;
                  const style = getComputedStyle(host);
                  const r = spinner.getBoundingClientRect();
                  const dx = Math.abs((r.left + r.width / 2) - window.innerWidth / 2);
                  const dy = Math.abs((r.top + r.height / 2) - window.innerHeight / 2);
                  const inViewport = r.top >= 0 && r.bottom <= window.innerHeight
                      && r.left >= 0 && r.right <= window.innerWidth;
                  return style.position === 'fixed'
                      && host.parentElement === document.body
                      && inViewport
                      && dx < 40
                      && dy < 40;
                }
                """, null, new Page.WaitForFunctionOptions().setTimeout(10000.0));

            assertThat(page.locator("[data-test='loading-overlay']")).isVisible();
            assertThat(page.locator("[data-test='loading-overlay-spinner'] [data-test='spinner']")).isVisible();
        } finally {
            released.set(true);
            List<Route> pending;
            synchronized (held) {
                pending = new ArrayList<>(held);
                held.clear();
            }
            for (Route route : pending) {
                try {
                    route.resume();
                } catch (RuntimeException ignored) {
                    // The route was already settled, or the page is closing.
                }
            }
        }
    }
}
