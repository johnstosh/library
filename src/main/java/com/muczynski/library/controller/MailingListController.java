/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.controller;

import com.muczynski.library.domain.MailingListTopic;
import com.muczynski.library.domain.SsoAccounts;
import com.muczynski.library.domain.User;
import com.muczynski.library.dto.ErrorResponse;
import com.muczynski.library.dto.MailingListAccountUnsubscribeResponse;
import com.muczynski.library.dto.MailingListSignupRequest;
import com.muczynski.library.dto.MailingListSignupResponse;
import com.muczynski.library.dto.MailingListSubscriptionsResponse;
import com.muczynski.library.email.EmailAddresses;
import com.muczynski.library.repository.UserRepository;
import com.muczynski.library.service.MailingListService;
import com.muczynski.library.service.MailingListUnsubscribe;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Logged-in signup, the account's current lists, and public one-click unsubscribe.
 * Signup and account unsubscribe use the account email and ignore any address in a body.
 * The unsubscribe token is a path secret and is not logged.
 */
@RestController
public class MailingListController {

    private static final MediaType HTML = new MediaType("text", "html", StandardCharsets.UTF_8);
    private static final MediaType TEXT = new MediaType("text", "plain", StandardCharsets.UTF_8);

    private final MailingListService mailingListService;
    private final UserRepository userRepository;

    public MailingListController(MailingListService mailingListService, UserRepository userRepository) {
        this.mailingListService = mailingListService;
        this.userRepository = userRepository;
    }

    @GetMapping("/api/mailing-lists/subscriptions")
    @PreAuthorize("isAuthenticated()")
    public MailingListSubscriptionsResponse subscriptions(Principal principal) {
        User user = currentUser(principal);
        MailingListSubscriptionsResponse response = new MailingListSubscriptionsResponse();
        if (EmailAddresses.isValid(user.getEmail())) {
            response.setSubscriptions(mailingListService.activeSubscriptions(user.getEmail()));
        }
        return response;
    }

    @PostMapping("/api/mailing-lists/subscriptions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> subscribe(@RequestBody MailingListSignupRequest request, Principal principal) {
        if (request == null || request.getFrequency() == null) {
            return bad("INVALID_FREQUENCY", "Choose a frequency.");
        }
        List<MailingListTopic> lists = new ArrayList<>();
        if (request.getLists() != null) {
            request.getLists().stream().filter(Objects::nonNull).distinct().forEach(lists::add);
        }
        if (lists.isEmpty()) {
            return bad("INVALID_LIST", "Choose at least one mailing list.");
        }
        User user = currentUser(principal);
        if (!EmailAddresses.isValid(user.getEmail())) {
            if (SsoAccounts.isSso(user)) {
                return bad("SSO_EMAIL_REQUIRED", "An email address cannot be added here.");
            }
            return bad("INVALID_EMAIL", "Save an email address before joining a list.");
        }
        MailingListSignupResponse response = mailingListService.subscribe(
                user.getEmail(), lists, request.getFrequency());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/api/mailing-lists/subscriptions/{topic}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> unsubscribeAccount(@PathVariable("topic") String topicName, Principal principal) {
        MailingListTopic topic = parseTopic(topicName);
        if (topic == null) {
            return bad("INVALID_LIST", "Choose a mailing list.");
        }
        User user = currentUser(principal);
        if (!EmailAddresses.isValid(user.getEmail())) {
            return bad("INVALID_EMAIL", "Save an email address before changing a list.");
        }
        MailingListUnsubscribe result = mailingListService.unsubscribeAccount(user.getEmail(), topic);
        if (result.kind() == MailingListUnsubscribe.Kind.UNKNOWN) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse("NOT_SUBSCRIBED",
                            "You are not subscribed to " + topic.getDisplayName() + "."));
        }
        MailingListAccountUnsubscribeResponse body = new MailingListAccountUnsubscribeResponse();
        body.setList(topic);
        body.setDisplayName(topic.getDisplayName());
        body.setStatus(result.kind() == MailingListUnsubscribe.Kind.UNSUBSCRIBED
                ? MailingListAccountUnsubscribeResponse.UNSUBSCRIBED
                : MailingListAccountUnsubscribeResponse.ALREADY_UNSUBSCRIBED);
        return ResponseEntity.ok(body);
    }

    private User currentUser(Principal principal) {
        return userRepository.findById(extractUserId(principal))
                .orElseThrow(() -> new IllegalStateException("No authenticated user"));
    }

    private static MailingListTopic parseTopic(String topicName) {
        if (topicName == null || topicName.isBlank()) {
            return null;
        }
        try {
            return MailingListTopic.valueOf(topicName.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Long extractUserId(Principal principal) {
        if (principal == null) {
            throw new IllegalStateException("No authenticated user");
        }
        return Long.parseLong(principal.getName());
    }

    @GetMapping(value = "/mailing-lists/unsubscribe/{token}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> unsubscribeByGet(@PathVariable("token") String token) {
        return html(mailingListService.unsubscribe(token));
    }

    /**
     * One-click unsubscribe. Mail clients POST {@code List-Unsubscribe=One-Click}.
     * The body is not required; a repeated POST stays unsubscribed.
     */
    @PostMapping("/mailing-lists/unsubscribe/{token}")
    public ResponseEntity<String> unsubscribeByPost(@PathVariable("token") String token) {
        return text(mailingListService.unsubscribe(token));
    }

    private ResponseEntity<String> html(MailingListUnsubscribe result) {
        String message = sentence(result);
        String title = switch (result.kind()) {
            case UNSUBSCRIBED -> "Unsubscribed";
            case ALREADY -> "Already unsubscribed";
            case UNKNOWN -> "Unsubscribe link";
        };
        return ResponseEntity.status(status(result)).contentType(HTML).body(UnsubscribePage.html(title, message));
    }

    private ResponseEntity<String> text(MailingListUnsubscribe result) {
        return ResponseEntity.status(status(result)).contentType(TEXT).body(sentence(result));
    }

    private static HttpStatus status(MailingListUnsubscribe result) {
        return result.kind() == MailingListUnsubscribe.Kind.UNKNOWN ? HttpStatus.NOT_FOUND : HttpStatus.OK;
    }

    private static String sentence(MailingListUnsubscribe result) {
        return switch (result.kind()) {
            case UNSUBSCRIBED -> "You have been unsubscribed from " + result.listName() + ".";
            case ALREADY -> "You are already unsubscribed from " + result.listName() + ".";
            case UNKNOWN -> "This unsubscribe link is not valid.";
        };
    }

    private static ResponseEntity<ErrorResponse> bad(String code, String message) {
        return ResponseEntity.badRequest().body(new ErrorResponse(code, message));
    }
}
