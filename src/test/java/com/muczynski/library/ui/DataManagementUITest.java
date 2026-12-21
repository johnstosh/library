/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.ui;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.muczynski.library.LibraryApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * UI tests for the Data Management page Books Availability chips.
 */
@SpringBootTest(classes = LibraryApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Sql(value = "classpath:data-login.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class DataManagementUITest {

    @LocalServerPort
    private int port;

    private Playwright playwright;
    private Browser browser;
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
        BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1280, 720));
        page = context.newPage();
        page.setDefaultTimeout(20000L);
    }

    @AfterEach
    void closeContext() {
        if (page != null) {
            page.context().close();
        }
    }

    private String getBaseUrl() {
        return "http://localhost:" + port;
    }

    private void loginAsLibrarian() {
        page.navigate(getBaseUrl() + "/login");
        page.waitForLoadState(LoadState.NETWORKIDLE);
        page.waitForSelector("[data-test='login-username']",
                new Page.WaitForSelectorOptions().setTimeout(20000L)
                        .setState(WaitForSelectorState.VISIBLE));
        page.fill("[data-test='login-username']", "librarian");
        page.fill("[data-test='login-password']", "password");
        page.click("[data-test='login-submit']");
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(20000L));
    }

    private void openDataManagement() {
        Locator dataNav = page.locator("[data-test='nav-data']");
        dataNav.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        dataNav.click();
        page.waitForURL("**/data-management", new Page.WaitForURLOptions().setTimeout(20000L));
        page.waitForLoadState(LoadState.NETWORKIDLE);
    }

    @Test
    @DisplayName("Phone availability chips stack in one column with full labels")
    void testAvailabilityChipsOneColumnOnPhone() {
        loginAsLibrarian();
        openDataManagement();

        Locator grid = page.locator("[data-test='availability-stats-grid']");
        grid.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        page.setViewportSize(375, 667);

        Locator inLibrary = page.locator("[data-test='availability-count-in-library']");
        Locator electronic = page.locator("[data-test='availability-count-electronic']");
        inLibrary.scrollIntoViewIfNeeded();
        inLibrary.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        electronic.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        assertThat(inLibrary).containsText("In-library materials");

        BoundingBox first = inLibrary.boundingBox();
        BoundingBox second = electronic.boundingBox();
        Assertions.assertNotNull(first, "In-library chip should have a bounding box");
        Assertions.assertNotNull(second, "Electronic chip should have a bounding box");
        Assertions.assertTrue(second.y >= first.y + first.height - 1,
                "Availability chips should stack vertically on phone, first.bottom="
                        + (first.y + first.height) + " second.y=" + second.y);
        Assertions.assertTrue(Math.abs(second.x - first.x) < 20,
                "Availability chips should share a column on phone, first.x="
                        + first.x + " second.x=" + second.x);
    }

    @Test
    @Sql(value = "classpath:data-data-management-stats.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @DisplayName("Top stats show Favorites after Loans and unique books with valid prices")
    void testDatabaseStatsFavoritesAndUniqueValidPrices() {
        loginAsLibrarian();
        openDataManagement();

        Locator favorites = page.locator("[data-test='stat-favorites']");
        Locator prices = page.locator("[data-test='stat-prices']");
        Locator loans = page.locator("[data-test='stat-loans']");
        favorites.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        assertThat(favorites).containsText("Favorites");
        assertThat(favorites).containsText("3");
        assertThat(prices).containsText("Prices");
        assertThat(prices).containsText("1");

        BoundingBox loansBox = loans.boundingBox();
        BoundingBox favoritesBox = favorites.boundingBox();
        BoundingBox pricesBox = prices.boundingBox();
        Assertions.assertNotNull(loansBox, "Loans stat should have a bounding box");
        Assertions.assertNotNull(favoritesBox, "Favorites stat should have a bounding box");
        Assertions.assertNotNull(pricesBox, "Prices stat should have a bounding box");
        Assertions.assertTrue(favoritesBox.x > loansBox.x,
                "Favorites should appear after Loans, loans.x=" + loansBox.x
                        + " favorites.x=" + favoritesBox.x);
        Assertions.assertTrue(pricesBox.x > favoritesBox.x,
                "Prices should appear after Favorites, favorites.x=" + favoritesBox.x
                        + " prices.x=" + pricesBox.x);
    }

    @Test
    @DisplayName("Maintenance lists the three catalog tools and Chicago Recalc fills the count")
    void testCatalogToolRowsPreviewChicago() {
        loginAsLibrarian();
        openDataManagement();

        Locator grokipedia = page.locator("[data-test='maintenance-row-grokipedia']");
        grokipedia.scrollIntoViewIfNeeded();
        assertThat(page.locator("[data-test='recalc-grokipedia']")).isVisible();
        assertThat(page.locator("[data-test='apply-grokipedia']")).isDisabled();
        assertThat(page.locator("[data-test='undo-grokipedia']")).isDisabled();
        assertThat(page.locator("[data-test='recalc-chicago']")).isVisible();
        assertThat(page.locator("[data-test='apply-chicago']")).isDisabled();
        assertThat(page.locator("[data-test='search-free-text']")).isVisible();
        assertThat(page.locator("[data-test='free-text-limit']")).hasValue("100");
        assertThat(page.locator("[data-test='recalc-free-text']")).hasCount(0);
        assertThat(page.locator("[data-test='apply-free-text']")).hasCount(0);
        assertThat(page.locator("[data-test='undo-free-text']")).hasCount(0);
        assertThat(page.locator("[data-test='undo-illegal-genres']")).isDisabled();
        assertThat(page.locator("[data-test='maintenance-row-illegal-genres']")).containsText("Drops are at the top");
        page.locator("[data-test='recalc-illegal-genres']").click();
        assertThat(page.locator("[data-test='maintenance-illegal-genres-results']"))
                .not().containsText("Click Recalc or Clean Genres to see results here.");

        assertThat(page.locator("[data-test='maintenance-row-grokipedia']")).containsText("Quick Grokipedia lookup");
        assertThat(page.locator("[data-test='maintenance-row-grokipedia']")).containsText("alternate title");
        assertThat(page.locator("[data-test='recalc-grokipedia-authors']")).isVisible();
        assertThat(page.locator("[data-test='apply-grokipedia-authors']")).isDisabled();
        assertThat(page.locator("[data-test='undo-grokipedia-authors']")).isDisabled();
        assertThat(page.locator("[data-test='maintenance-row-grokipedia-authors']")).containsText("alternate name");
        assertThat(page.locator("[data-test='maintenance-row-chicago']")).containsText("Chicago Title Case");
        assertThat(page.locator("[data-test='maintenance-row-free-text']")).containsText("Find Links to Free Online Text");
        assertThat(page.locator("[data-test='maintenance-row-free-text']")).containsText("never been searched");

        page.locator("[data-test='recalc-chicago']").click();
        assertThat(page.locator("[data-test='maintenance-chicago-count']")).not().hasText("-");
        assertThat(page.locator("[data-test='maintenance-chicago-results']")).not().containsText("Click Recalc to see every change here.");
    }
}
