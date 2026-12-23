/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.muczynski.library.domain.Applied;
import com.muczynski.library.domain.EmailMethod;
import com.muczynski.library.domain.GlobalSettings;
import com.muczynski.library.domain.Library;
import com.muczynski.library.dto.TestEmailResultDto;
import com.muczynski.library.email.EmailMessage;
import com.muczynski.library.email.EmailSendException;
import com.muczynski.library.email.EmailSender;
import com.muczynski.library.email.OutgoingEmail;
import com.muczynski.library.email.PendingApplicationNotice;
import com.muczynski.library.repository.AppliedRepository;
import com.muczynski.library.repository.BranchRepository;
import com.muczynski.library.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApplicationEmailServiceTest {

    @Mock
    private GlobalSettingsService globalSettingsService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AppliedRepository appliedRepository;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private EmailSender logSender;

    @Mock
    private NotificationUnsubscribeService unsubscribes;

    private ApplicationEmailService service;
    private OutgoingEmail outgoingEmail;
    private GlobalSettings settings;

    @BeforeEach
    void setUp() {
        when(logSender.getMethod()).thenReturn(EmailMethod.LOG);
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        outgoingEmail = new OutgoingEmail(branchRepository);
        ReflectionTestUtils.setField(outgoingEmail, "externalBaseUrl", "https://library.example.com");
        Library branch = new Library();
        branch.setBranchName("St. Martin de Porres");
        branch.setLibrarySystemName("Sacred Heart Library System");
        lenient().when(branchRepository.findAll()).thenReturn(List.of(branch));
        service = new ApplicationEmailService(
                globalSettingsService, userRepository, appliedRepository, objectMapper,
                new AccountNoticeMail(outgoingEmail, unsubscribes), List.of(logSender));
        ReflectionTestUtils.setField(service, "externalBaseUrl", "https://library.example.com");
        settings = new GlobalSettings();
        settings.setEmailMethod(EmailMethod.LOG);
        settings.setEmailFromAddress("library@example.com");
        settings.setEmailNotifyLibrariansOnPending(true);
        settings.setEmailNotifyApplicantOnPending(false);
        settings.setEmailIncludeLibrarianUserEmails(false);
        settings.setEmailLibrarianRecipients("librarian@example.com");
        lenient().when(globalSettingsService.settingsForEmail()).thenReturn(settings);
        lenient().when(logSender.isConfigured(settings)).thenReturn(true);
    }

    @Test
    void disabled_doesNotSend() {
        settings.setEmailMethod(EmailMethod.DISABLED);
        service.sendPendingNotifications(notice());
        verify(logSender, never()).send(any(), any());
    }

    @Test
    void pending_notifiesLibrarians() {
        service.sendPendingNotifications(notice());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender).send(captor.capture(), eq(settings));
        EmailMessage message = captor.getValue();
        assertEquals(List.of("librarian@example.com"), message.getTo());
        assertTrue(message.getSubject().contains("Jane Doe"));
        assertEquals("library.application.pending", message.getEvent());
        assertTrue(message.getTextBody().contains("https://library.example.com/applications"));
        assertTrue(message.getTextBody().startsWith("St. Martin de Porres\nSacred Heart Library System\n\n"));
        assertTrue(message.getTextBody().endsWith(
                "God bless,\n-Saint Martin de Porres\n\nSt. Martin de Porres\nSacred Heart Library System"));
        assertTrue(message.getHtmlBody().contains("Century Schoolbook L"));
        assertTrue(message.getHtmlBody().contains(
                "<div style=\"font-size:22px;font-weight:bold;\">St. Martin de Porres<br>Sacred Heart Library System</div>"));
        assertTrue(message.getHtmlBody().contains("God bless,<br>-Saint Martin de Porres"));
        assertEquals(7L, message.getEventPayload().get("applicationId"));
    }

    @Test
    void pending_includesLibrarianUserEmails() {
        settings.setEmailIncludeLibrarianUserEmails(true);
        when(userRepository.findLibrarianEmails()).thenReturn(List.of("staff@example.com", "librarian@example.com"));

        service.sendPendingNotifications(notice());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender, times(2)).send(captor.capture(), eq(settings));
        assertEquals(List.of("librarian@example.com"), captor.getAllValues().get(0).getTo());
        assertEquals(List.of("staff@example.com"), captor.getAllValues().get(1).getTo());
    }

    @Test
    void pending_omitsUsersWhoDeclinedEmail() {
        settings.setEmailNotifyApplicantOnPending(true);
        settings.setEmailIncludeLibrarianUserEmails(true);
        when(userRepository.findLibrarianEmails()).thenReturn(List.of("staff@example.com"));
        when(userRepository.findEmailsDecliningNotifications()).thenReturn(List.of("Jane@Example.com", "staff@example.com"));

        service.sendPendingNotifications(notice());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender).send(captor.capture(), eq(settings));
        assertEquals(List.of("librarian@example.com"), captor.getValue().getTo());
    }

    @Test
    void pending_notifiesApplicantWhenEnabled() {
        settings.setEmailNotifyApplicantOnPending(true);
        service.sendPendingNotifications(notice());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender, times(2)).send(captor.capture(), eq(settings));
        EmailMessage librarian = captor.getAllValues().get(0);
        EmailMessage applicant = captor.getAllValues().get(1);
        assertEquals("library.application.pending", librarian.getEvent());
        assertEquals(List.of("librarian@example.com"), librarian.getTo());
        assertEquals(List.of("jane@example.com"), applicant.getTo());
        assertTrue(librarian.getSubject().contains("Jane Doe"));
        assertTrue(applicant.getTextBody().contains("librarian will review"));
    }

    @Test
    void pending_addsUnsubscribeForAUserAndOmitsItForAStranger() {
        settings.setEmailNotifyApplicantOnPending(true);
        when(unsubscribes.urlForAddress("jane@example.com"))
                .thenReturn("https://library.example.com/notifications/unsubscribe/abc123secret");
        when(unsubscribes.urlForAddress("librarian@example.com")).thenReturn(null);

        service.sendPendingNotifications(notice());

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender, times(2)).send(captor.capture(), eq(settings));
        EmailMessage librarian = captor.getAllValues().get(0);
        EmailMessage applicant = captor.getAllValues().get(1);
        assertEquals(List.of("librarian@example.com"), librarian.getTo());
        assertTrue(librarian.getHeaders().isEmpty());
        assertFalse(librarian.getTextBody().contains("Unsubscribe"));
        assertTrue(librarian.getTextBody().endsWith(
                "God bless,\n-Saint Martin de Porres\n\nSt. Martin de Porres\nSacred Heart Library System"));

        String url = "https://library.example.com/notifications/unsubscribe/abc123secret";
        assertEquals(List.of("jane@example.com"), applicant.getTo());
        assertEquals("<" + url + ">", applicant.getHeaders().get(EmailMessage.LIST_UNSUBSCRIBE));
        assertEquals("List-Unsubscribe=One-Click", applicant.getHeaders().get(EmailMessage.LIST_UNSUBSCRIBE_POST));
        assertTrue(applicant.getTextBody().indexOf("-Saint Martin de Porres")
                < applicant.getTextBody().lastIndexOf("St. Martin de Porres"));
        assertTrue(applicant.getTextBody().endsWith("Unsubscribe\n" + url));
        int signOff = applicant.getHtmlBody().indexOf("-Saint Martin de Porres");
        int lastBrand = applicant.getHtmlBody().lastIndexOf("font-size:22px");
        int link = applicant.getHtmlBody().lastIndexOf(">Unsubscribe</a>");
        assertTrue(signOff < lastBrand && lastBrand < link);
        assertTrue(applicant.getHtmlBody().endsWith("<p><a href=\"" + url + "\">Unsubscribe</a></p></div>"));
    }

    @Test
    void pending_skipsApplicantWithoutEmail() {
        settings.setEmailNotifyApplicantOnPending(true);
        service.sendPendingNotifications(new PendingApplicationNotice(7L, "Jane Doe", null));
        verify(logSender, times(1)).send(any(), eq(settings));
    }

    @Test
    void pending_sendFailureDoesNotThrow() {
        doThrow(new EmailSendException("boom")).when(logSender).send(any(), any());
        assertDoesNotThrow(() -> service.sendPendingNotifications(notice()));
    }

    @Test
    void testEmail_disabledExplainsWhy() {
        settings.setEmailMethod(EmailMethod.DISABLED);
        TestEmailResultDto result = service.sendTestEmail("me@example.com");
        assertFalse(result.isSent());
        assertEquals(EmailMethod.DISABLED, result.getMethod());
        assertTrue(result.getMessage().contains("DISABLED"));
    }

    @Test
    void testEmail_sendsToOverride() {
        TestEmailResultDto result = service.sendTestEmail("override@example.com");
        assertTrue(result.isSent());
        assertEquals(List.of("override@example.com"), result.getRecipients());
        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender).send(captor.capture(), eq(settings));
        assertEquals("library.email.test", captor.getValue().getEvent());
        assertTrue(captor.getValue().getTextBody().contains("Email method: LOG"));
        assertTrue(captor.getValue().getTextBody().startsWith("St. Martin de Porres\nSacred Heart Library System\n\n"));
        assertFalse(captor.getValue().getTextBody().contains("Unsubscribe"));
        assertTrue(captor.getValue().getHtmlBody().contains("font-size:22px"));
        assertTrue(captor.getValue().getHtmlBody().contains("God bless,<br>-Saint Martin de Porres"));
    }

    @Test
    void testEmail_overrideForAUserIncludesUnsubscribe() {
        String url = "https://library.example.com/notifications/unsubscribe/abc123secret";
        when(unsubscribes.urlForAddress("override@example.com")).thenReturn(url);

        TestEmailResultDto result = service.sendTestEmail("override@example.com");

        assertTrue(result.isSent());
        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender).send(captor.capture(), eq(settings));
        EmailMessage message = captor.getValue();
        assertEquals("<" + url + ">", message.getHeaders().get(EmailMessage.LIST_UNSUBSCRIBE));
        assertTrue(message.getTextBody().endsWith("Unsubscribe\n" + url));
        assertTrue(message.getHtmlBody().endsWith("<p><a href=\"" + url + "\">Unsubscribe</a></p></div>"));
    }

    @Test
    void testEmail_reportsTransportError() {
        doThrow(new EmailSendException("SMTP down")).when(logSender).send(any(), any());
        TestEmailResultDto result = service.sendTestEmail("me@example.com");
        assertFalse(result.isSent());
        assertEquals("SMTP down", result.getMessage());
    }

    @Test
    void reminder_listsOpenApplicationsForLibrariansOnly() {
        settings.setEmailNotifyApplicantOnPending(true);
        when(appliedRepository.findNeedingApproval(List.of(
                Applied.ApplicationStatus.PENDING, Applied.ApplicationStatus.QUESTION)))
                .thenReturn(List.of(
                        application(7L, "Jane Doe", "jane@example.com", "555-0100", Applied.ApplicationStatus.PENDING),
                        application(8L, "Quinn", "quinn@example.com", null, Applied.ApplicationStatus.QUESTION)));

        service.remindApprovers();

        ArgumentCaptor<EmailMessage> captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(logSender).send(captor.capture(), eq(settings));
        EmailMessage message = captor.getValue();
        assertEquals(List.of("librarian@example.com"), message.getTo());
        assertEquals("2 library card applications need approval", message.getSubject());
        assertEquals("library.application.needs-approval", message.getEvent());
        assertTrue(message.getTextBody().contains("Jane Doe — jane@example.com — 555-0100 — PENDING"));
        assertTrue(message.getTextBody().contains("Quinn — quinn@example.com — QUESTION"));
        assertTrue(message.getTextBody().contains("https://library.example.com/applications"));
        assertFalse(message.getTextBody().contains("APPROVED"));
        assertEquals(2, message.getEventPayload().get("count"));
    }

    @Test
    void reminder_sendsNothingWhenNoApplicationNeedsApproval() {
        service.remindApprovers();
        verify(logSender, never()).send(any(), any());
    }

    @Test
    void reminder_sendsNothingWhenLibrarianNoticesAreOff() {
        settings.setEmailNotifyLibrariansOnPending(false);
        when(appliedRepository.findNeedingApproval(any())).thenReturn(List.of(
                application(7L, "Jane Doe", "jane@example.com", null, Applied.ApplicationStatus.PENDING)));

        service.remindApprovers();

        verify(logSender, never()).send(any(), any());
    }

    @Test
    void reminder_sendsNothingWhenEmailIsDisabled() {
        settings.setEmailMethod(EmailMethod.DISABLED);
        when(appliedRepository.findNeedingApproval(any())).thenReturn(List.of(
                application(7L, "Jane Doe", "jane@example.com", null, Applied.ApplicationStatus.PENDING)));

        service.remindApprovers();

        verify(logSender, never()).send(any(), any());
    }

    private static Applied application(Long id, String name, String email, String phone,
                                       Applied.ApplicationStatus status) {
        Applied applied = new Applied();
        applied.setId(id);
        applied.setName(name);
        applied.setEmail(email);
        applied.setPhone(phone);
        applied.setStatus(status);
        return applied;
    }

    private static PendingApplicationNotice notice() {
        return new PendingApplicationNotice(7L, "Jane Doe", "jane@example.com");
    }
}
