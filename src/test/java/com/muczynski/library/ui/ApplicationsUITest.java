/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.ui;

import com.microsoft.playwright.*;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.muczynski.library.LibraryApplication;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * UI tests for librarian review of library card applications.
 */
@SpringBootTest(classes = LibraryApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@Sql(value = "classpath:data-applications.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class ApplicationsUITest {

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
        page.waitForSelector("[data-test='login-username']", new Page.WaitForSelectorOptions()
                .setTimeout(20000L)
                .setState(WaitForSelectorState.VISIBLE));
        page.fill("[data-test='login-username']", "librarian");
        page.fill("[data-test='login-password']", "password");
        page.click("[data-test='login-submit']");
        page.waitForURL("**/titles", new Page.WaitForURLOptions().setTimeout(10000L));
    }

    private void openApplications() {
        Locator userMenu = page.locator("[data-test='nav-user-menu']");
        Locator applications = page.locator("[data-test='nav-applications']");
        PlaywrightException lastError = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            userMenu.click();
            try {
                applications.waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.VISIBLE)
                        .setTimeout(3000L));
                applications.evaluate("el => el.click()");
                page.waitForURL("**/applications", new Page.WaitForURLOptions().setTimeout(10000L));
                return;
            } catch (PlaywrightException e) {
                lastError = e;
            }
        }
        if (lastError != null) {
            throw lastError;
        }
        throw new AssertionError("Could not open Applications from the account menu");
    }

    @Test
    @DisplayName("Should show the existing-user error when approving an application")
    void testApproveDuplicateUsernameShowsError() {
        loginAsLibrarian();

        openApplications();
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("[data-test='approve-application-1']", new Page.WaitForSelectorOptions()
                .setTimeout(20000L)
                .setState(WaitForSelectorState.VISIBLE));
        assertThat(page.locator("text=Existing Applicant").first()).isVisible();

        page.click("[data-test='approve-application-1']");
        page.waitForSelector("[data-test='confirm-dialog-confirm']", new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.VISIBLE));
        page.click("[data-test='confirm-dialog-confirm']");

        Locator dialogError = page.locator("[data-test='confirm-dialog-error']");
        assertThat(dialogError).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(10000L));
        assertThat(dialogError).containsText("already exists");
        assertThat(dialogError).containsText("Existing Applicant");

        Locator pageError = page.locator("[data-test='application-action-error']");
        assertThat(pageError).isVisible();
        assertThat(pageError).containsText("already exists");

        assertThat(page.locator("[data-test='approve-application-1']")).isVisible();
    }

    @Test
    @DisplayName("Should remove an application from the list after approval")
    void testApproveRemovesApplicationFromList() {
        loginAsLibrarian();

        openApplications();
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("[data-test='approve-application-2']", new Page.WaitForSelectorOptions()
                .setTimeout(20000L)
                .setState(WaitForSelectorState.VISIBLE));
        assertThat(page.locator("text=Fresh Applicant").first()).isVisible();

        page.click("[data-test='approve-application-2']");
        page.waitForSelector("[data-test='confirm-dialog-confirm']", new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.VISIBLE));
        page.click("[data-test='confirm-dialog-confirm']");

        page.waitForSelector("[data-test='approve-application-2']", new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.HIDDEN)
                .setTimeout(10000L));
        assertThat(page.locator("[data-test='confirm-dialog-confirm']")).not().isVisible();
        assertThat(page.locator("[data-test='approve-application-1']")).isVisible();
        assertThat(page.locator("text=Existing Applicant").first()).isVisible();
        assertThat(page.locator("text=Approved Applicant")).not().isVisible();
    }

    @Test
    @DisplayName("Should default to applications that still need approval")
    void testDefaultFilterShowsApplicationsNeedingApproval() {
        loginAsLibrarian();

        openApplications();
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("[data-test='filter-needs-approval']", new Page.WaitForSelectorOptions()
                .setTimeout(20000L)
                .setState(WaitForSelectorState.VISIBLE));
        assertThat(page.locator("[data-test='filter-needs-approval']")).hasAttribute("aria-pressed", "true");

        assertThat(page.locator("text=Existing Applicant").first()).isVisible();
        assertThat(page.locator("text=Fresh Applicant").first()).isVisible();
        assertThat(page.locator("text=Question Applicant").first()).isVisible();
        assertThat(page.locator("text=Approved Applicant")).not().isVisible();
        assertThat(page.locator("text=Declined Applicant")).not().isVisible();
        assertThat(page.locator("[data-test='approve-application-3']")).not().isVisible();
        assertThat(page.locator("[data-test='not-approve-application-1']")).isVisible();
        assertThat(page.locator("[data-test='question-application-1']")).isVisible();
        assertThat(page.locator("[data-test='reopen-application-5']")).isVisible();
    }

    @Test
    @DisplayName("Should show approved applications when that filter is selected")
    void testApprovedFilterShowsApprovedApplications() {
        loginAsLibrarian();

        openApplications();
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("[data-test='filter-needs-approval']", new Page.WaitForSelectorOptions()
                .setTimeout(20000L)
                .setState(WaitForSelectorState.VISIBLE));
        page.click("[data-test='filter-needs-approval']");
        page.click("[data-test='filter-approved']");

        assertThat(page.locator("text=Approved Applicant").first()).isVisible();
        assertThat(page.locator("[data-test='application-status-3']")).containsText("Approved");
        assertThat(page.locator("text=Fresh Applicant")).not().isVisible();
        assertThat(page.locator("[data-test='approve-application-3']")).not().isVisible();
        assertThat(page.locator("[data-test='delete-application-3']")).isVisible();
    }

    @Test
    @DisplayName("Should decline an application and hide it from the default queue")
    void testDoNotApproveRemovesApplicationFromDefaultFilter() {
        loginAsLibrarian();

        openApplications();
        page.waitForLoadState(LoadState.NETWORKIDLE);

        page.waitForSelector("[data-test='not-approve-application-2']", new Page.WaitForSelectorOptions()
                .setTimeout(20000L)
                .setState(WaitForSelectorState.VISIBLE));
        page.click("[data-test='not-approve-application-2']");
        page.waitForSelector("[data-test='confirm-dialog-confirm']", new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.VISIBLE));
        page.click("[data-test='confirm-dialog-confirm']");

        page.waitForSelector("[data-test='approve-application-2']", new Page.WaitForSelectorOptions()
                .setState(WaitForSelectorState.HIDDEN)
                .setTimeout(10000L));
        assertThat(page.locator("text=Fresh Applicant")).not().isVisible();
        assertThat(page.locator("[data-test='approve-application-1']")).isVisible();
    }
}
