/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.EmailMethod;
import com.muczynski.library.domain.GlobalSettings;
import com.muczynski.library.domain.MailingFrequency;
import com.muczynski.library.domain.MailingListSubscription;
import com.muczynski.library.domain.MailingListTopic;
import com.muczynski.library.domain.MainCharacterSex;
import com.muczynski.library.dto.MailingListSignupResponse;
import com.muczynski.library.dto.MailingListSubscriptionsResponse;
import com.muczynski.library.email.EmailMessage;
import com.muczynski.library.email.EmailSender;
import com.muczynski.library.email.OutgoingEmail;
import com.muczynski.library.repository.MailingListSubscriptionRepository;
import com.muczynski.library.service.MailingListWindows.InstantWindow;
import com.muczynski.library.service.MailingListWindows.SendOrigin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Signs patrons up and sends one issue at once. Weekly saint lists send the
 * upcoming week. Marian Songs sends tomorrow's English Marian music, and one
 * shared title when that day has none. The other lists send the previous
 * period. Scheduled issues go out at most once per Eastern occurrence. A
 * scheduled issue with no books is not sent. The signup issue is still sent
 * in that case.
 */
@Service
public class MailingListService {

    private static final Logger logger = LoggerFactory.getLogger(MailingListService.class);

    private final MailingListSubscriptionRepository subscriptions;
    private final MailingListCatalog catalog;
    private final GlobalSettingsService globalSettingsService;
    private final OutgoingEmail outgoingEmail;
    private final Map<EmailMethod, EmailSender> senders;
    private final SecureRandom secureRandom = new SecureRandom();

    public MailingListService(MailingListSubscriptionRepository subscriptions,
                              MailingListCatalog catalog,
                              GlobalSettingsService globalSettingsService,
                              OutgoingEmail outgoingEmail,
                              List<EmailSender> senderList) {
        this.subscriptions = subscriptions;
        this.catalog = catalog;
        this.globalSettingsService = globalSettingsService;
        this.outgoingEmail = outgoingEmail;
        this.senders = new EnumMap<>(EmailMethod.class);
        for (EmailSender sender : senderList) {
            this.senders.put(sender.getMethod(), sender);
        }
    }

    public MailingListSignupResponse subscribe(String email, List<MailingListTopic> lists, MailingFrequency frequency) {
        return subscribe(email, lists, frequency, ZonedDateTime.now(MailingListWindows.ZONE), ThreadLocalRandom.current());
    }

    public MailingListSignupResponse subscribe(String email,
                                               List<MailingListTopic> lists,
                                               MailingFrequency frequency,
                                               ZonedDateTime now,
                                               Random random) {
        String normalized = normalizeEmail(email);
        MailingListSignupResponse response = new MailingListSignupResponse();
        for (MailingListTopic topic : distinct(lists)) {
            response.getResults().add(subscribeOne(normalized, topic, frequency, now, random));
        }
        return response;
    }

    public void sendScheduled(MailingFrequency frequency) {
        sendScheduled(frequency, ZonedDateTime.now(MailingListWindows.ZONE));
    }

    public void sendScheduled(MailingFrequency frequency, ZonedDateTime now) {
        ZonedDateTime eastern = now.withZoneSameInstant(MailingListWindows.ZONE);
        LocalDate today = eastern.toLocalDate();
        String key = MailingListWindows.occurrenceKey(frequency, today);
        List<MailingListSubscription> due = subscriptions.findByActiveTrueAndFrequency(frequency);
        int sent = 0;
        int skipped = 0;
        int empty = 0;
        int failed = 0;
        for (MailingListSubscription subscription : due) {
            if (key.equals(subscription.getLastOccurrenceKey())) {
                skipped++;
                continue;
            }
            try {
                switch (deliver(subscription, eastern, ThreadLocalRandom.current(), SendOrigin.SCHEDULED)) {
                    case SENT -> {
                        subscription.setLastOccurrenceKey(key);
                        subscriptions.save(subscription);
                        sent++;
                    }
                    case EMPTY -> {
                        subscription.setLastOccurrenceKey(key);
                        subscriptions.save(subscription);
                        empty++;
                    }
                    case NOT_SENT -> failed++;
                }
            } catch (RuntimeException ex) {
                failed++;
                logger.warn("Scheduled mailing list send failed for {} {}: {}",
                        subscription.getEmail(), subscription.getTopic(), safeError(ex));
            }
        }
        logger.info("Scheduled {} mailing list for {}: sent {}, already sent {}, no books {}, not sent {}",
                frequency.word(), today, sent, skipped, empty, failed);
    }

    /**
     * Active lists for this address, in list order. Inactive rows stay hidden.
     * The address is matched the same way signup stores it.
     */
    public List<MailingListSubscriptionsResponse.Line> activeSubscriptions(String email) {
        String normalized = normalizeEmail(email);
        if (normalized.isBlank()) {
            return List.of();
        }
        List<MailingListSubscriptionsResponse.Line> lines = new ArrayList<>();
        for (MailingListSubscription row : subscriptions.findByEmail(normalized)) {
            if (!row.isActive() || row.getTopic() == null) {
                continue;
            }
            MailingListSubscriptionsResponse.Line line = new MailingListSubscriptionsResponse.Line();
            line.setList(row.getTopic());
            line.setDisplayName(row.getTopic().getDisplayName());
            line.setFrequency(row.getFrequency());
            lines.add(line);
        }
        lines.sort(Comparator.comparingInt(line -> line.getList().ordinal()));
        return lines;
    }

    /**
     * Unsubscribes immediately. A second call with the same token reports that
     * the patron is already unsubscribed. The token is not logged.
     */
    @Transactional
    public MailingListUnsubscribe unsubscribe(String token) {
        if (token == null || token.isBlank()) {
            return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.UNKNOWN, "");
        }
        Optional<MailingListSubscription> found = subscriptions.findByUnsubscribeToken(token);
        if (found.isEmpty()) {
            logger.info("Unsubscribe link did not match a subscription");
            return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.UNKNOWN, "");
        }
        return deactivate(found.get());
    }

    /**
     * Leaves one list for the account email. A missing row is unknown.
     * An inactive row is already unsubscribed. The token is not used or logged.
     */
    @Transactional
    public MailingListUnsubscribe unsubscribeAccount(String email, MailingListTopic topic) {
        if (topic == null) {
            return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.UNKNOWN, "");
        }
        String normalized = normalizeEmail(email);
        if (normalized.isBlank()) {
            return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.UNKNOWN, topic.getDisplayName());
        }
        Optional<MailingListSubscription> found = subscriptions.findByEmailAndTopic(normalized, topic);
        if (found.isEmpty()) {
            return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.UNKNOWN, topic.getDisplayName());
        }
        return deactivate(found.get());
    }

    private MailingListUnsubscribe deactivate(MailingListSubscription subscription) {
        String listName = subscription.getTopic().getDisplayName();
        if (!subscription.isActive()) {
            return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.ALREADY, listName);
        }
        subscription.setActive(false);
        subscription.setUnsubscribedAt(LocalDateTime.now(ZoneOffset.UTC));
        subscriptions.save(subscription);
        logger.info("Unsubscribed a patron from {}", listName);
        return new MailingListUnsubscribe(MailingListUnsubscribe.Kind.UNSUBSCRIBED, listName);
    }

    /**
     * Move this address's list rows onto the new account email.
     * A blank new address turns the old rows off so mail stops.
     * A list already stored at the new address stays; the old row is turned off
     * when it was active, and an inactive destination is turned back on.
     */
    @Transactional
    public void moveEmail(String oldEmail, String newEmail) {
        if (oldEmail == null || oldEmail.isBlank()) {
            return;
        }
        if (newEmail == null || newEmail.isBlank()) {
            deactivateEmail(oldEmail);
            return;
        }
        if (oldEmail.equals(newEmail)) {
            return;
        }
        List<MailingListSubscription> rows = new ArrayList<>(subscriptions.findByEmail(oldEmail));
        for (MailingListSubscription row : rows) {
            Optional<MailingListSubscription> clash = subscriptions.findByEmailAndTopic(newEmail, row.getTopic());
            if (clash.isPresent() && !sameRow(clash.get(), row)) {
                keepListAtNewAddress(row, clash.get());
                continue;
            }
            row.setEmail(newEmail);
            subscriptions.save(row);
        }
    }

    private void keepListAtNewAddress(MailingListSubscription oldRow, MailingListSubscription kept) {
        if (oldRow.isActive() && !kept.isActive()) {
            kept.setActive(true);
            kept.setFrequency(oldRow.getFrequency());
            kept.setUnsubscribedAt(null);
            subscriptions.save(kept);
        }
        if (oldRow.isActive()) {
            oldRow.setActive(false);
            oldRow.setUnsubscribedAt(LocalDateTime.now(ZoneOffset.UTC));
            subscriptions.save(oldRow);
        }
    }

    private void deactivateEmail(String email) {
        for (MailingListSubscription row : subscriptions.findByEmail(email)) {
            if (!row.isActive()) {
                continue;
            }
            row.setActive(false);
            row.setUnsubscribedAt(LocalDateTime.now(ZoneOffset.UTC));
            subscriptions.save(row);
        }
    }

    private static boolean sameRow(MailingListSubscription left, MailingListSubscription right) {
        if (left == right) {
            return true;
        }
        return left.getId() != null && left.getId().equals(right.getId());
    }

    private MailingListSignupResponse.Line subscribeOne(String email,
                                                        MailingListTopic topic,
                                                        MailingFrequency frequency,
                                                        ZonedDateTime now,
                                                        Random random) {
        MailingListSignupResponse.Line line = new MailingListSignupResponse.Line();
        line.setList(topic);
        line.setDisplayName(topic.getDisplayName());
        Optional<MailingListSubscription> existing = subscriptions.findByEmailAndTopic(email, topic);
        if (existing.isPresent() && existing.get().isActive()) {
            MailingListSubscription current = existing.get();
            line.setFrequency(current.getFrequency());
            line.setStatus(MailingListSignupResponse.ALREADY_SUBSCRIBED);
            line.setMessage("Already subscribed to " + topic.getDisplayName()
                    + ". Unsubscribe first to change frequency.");
            line.setSent(false);
            return line;
        }

        boolean reactivated = existing.isPresent();
        MailingListSubscription subscription = existing.orElseGet(MailingListSubscription::new);
        if (!reactivated) {
            subscription.setEmail(email);
            subscription.setTopic(topic);
            subscription.setUnsubscribeToken(newToken());
        } else if (subscription.getUnsubscribeToken() == null || subscription.getUnsubscribeToken().isBlank()) {
            subscription.setUnsubscribeToken(newToken());
        }
        subscription.setFrequency(frequency);
        subscription.setActive(true);
        subscription.setUnsubscribedAt(null);
        subscription.setSubscribedAt(LocalDateTime.now(ZoneOffset.UTC));
        subscription.setLastOccurrenceKey(null);
        try {
            subscription = subscriptions.save(subscription);
        } catch (DataIntegrityViolationException ex) {
            Optional<MailingListSubscription> raced = subscriptions.findByEmailAndTopic(email, topic);
            if (raced.isPresent() && raced.get().isActive()) {
                line.setFrequency(raced.get().getFrequency());
                line.setStatus(MailingListSignupResponse.ALREADY_SUBSCRIBED);
                line.setMessage("Already subscribed to " + topic.getDisplayName()
                        + ". Unsubscribe first to change frequency.");
                line.setSent(false);
                return line;
            }
            throw ex;
        }

        line.setFrequency(frequency);
        line.setStatus(reactivated ? MailingListSignupResponse.RESUBSCRIBED : MailingListSignupResponse.CREATED);
        ZonedDateTime eastern = now.withZoneSameInstant(MailingListWindows.ZONE);
        try {
            boolean sent = deliver(subscription, eastern, random, SendOrigin.SIGNUP) == Delivery.SENT;
            line.setSent(sent);
            if (sent) {
                subscription.setLastOccurrenceKey(
                        MailingListWindows.occurrenceKey(frequency, eastern.toLocalDate()));
                subscriptions.save(subscription);
            } else {
                line.setMessage("Subscribed, but the first issue could not be sent.");
            }
        } catch (RuntimeException ex) {
            line.setSent(false);
            line.setMessage("Subscribed, but the first issue could not be sent.");
            logger.warn("Mailing list signup send failed for {}: {}", topic, safeError(ex));
        }
        return line;
    }

    private enum Delivery {
        SENT,
        EMPTY,
        NOT_SENT
    }

    private Delivery deliver(MailingListSubscription subscription,
                            ZonedDateTime easternNow,
                            Random random,
                            SendOrigin origin) {
        GlobalSettings settings = globalSettingsService.settingsForEmail();
        EmailMethod method = settings.getEmailMethod() != null ? settings.getEmailMethod() : EmailMethod.DISABLED;
        if (method == EmailMethod.DISABLED) {
            logger.info("Mailing list issue not sent; email method is disabled");
            return Delivery.NOT_SENT;
        }
        EmailSender sender = senders.get(method);
        if (sender == null || !sender.isConfigured(settings)) {
            logger.info("Mailing list issue not sent; {}",
                    sender == null ? "no sender" : sender.describeStatus(settings));
            return Delivery.NOT_SENT;
        }
        LocalDate today = easternNow.toLocalDate();
        String site = outgoingEmail.website();
        MailingListIssues.Issue issue = issueFor(subscription, origin, today, site, random);
        if (origin == SendOrigin.SCHEDULED && issue.bookCount() == 0) {
            logger.info("Mailing list issue not sent; no books for {}", subscription.getTopic());
            return Delivery.EMPTY;
        }
        EmailMessage message = messageFor(subscription, issue, site, settings);
        sender.send(message, settings);
        return Delivery.SENT;
    }

    private EmailMessage messageFor(MailingListSubscription subscription,
                                   MailingListIssues.Issue issue,
                                   String site,
                                   GlobalSettings settings) {
        String unsubscribeUrl = site + "/mailing-lists/unsubscribe/" + subscription.getUnsubscribeToken();

        EmailMessage message = new EmailMessage();
        message.getTo().add(subscription.getEmail());
        if (settings.getEmailFromAddress() != null) {
            message.setFromAddress(settings.getEmailFromAddress().trim());
        }
        if (settings.getEmailFromName() != null) {
            message.setFromName(settings.getEmailFromName().trim());
        }
        message.setEvent("library.mailing-list");
        message.setSubject(subscription.getTopic().getDisplayName() + " (" + subscription.getFrequency().word() + ")");
        message.getEventPayload().put("list", subscription.getTopic().name());
        message.getEventPayload().put("frequency", subscription.getFrequency().name());
        message.setListUnsubscribe(unsubscribeUrl);
        outgoingEmail.composeMailingList(
                message,
                subscription.getTopic().getDisplayName(),
                subscription.getFrequency().sentence(),
                issue.text(),
                issue.html(),
                unsubscribeUrl);
        return message;
    }

    private MailingListIssues.Issue issueFor(MailingListSubscription subscription,
                                            SendOrigin origin,
                                            LocalDate today,
                                            String site,
                                            Random random) {
        MailingFrequency frequency = subscription.getFrequency();
        MailingListTopic topic = subscription.getTopic();
        return switch (topic) {
            case LIVES_OF_SAINTS -> MailingListIssues.saints(
                    catalog.feastBooks(),
                    MailingListWindows.saintDays(frequency, origin, today),
                    site);
            case LIVES_OF_MEN_SAINTS -> MailingListIssues.saints(
                    catalog.feastBooks(),
                    MailingListWindows.saintDays(frequency, origin, today),
                    site,
                    MainCharacterSex.MALE);
            case LIVES_OF_WOMEN_SAINTS -> MailingListIssues.saints(
                    catalog.feastBooks(),
                    MailingListWindows.saintDays(frequency, origin, today),
                    site,
                    MainCharacterSex.FEMALE);
            case NEW_CATALOG_ENTRIES -> {
                InstantWindow window = MailingListWindows.catalogAdded(frequency, origin, today);
                yield MailingListIssues.catalog(
                        catalog.addedBetween(window.startUtcInclusive(), window.endUtcExclusive()),
                        window,
                        site);
            }
            case CHILDRENS_FICTION, READ_ALOUD_BOOKS, ADULT_FICTION -> MailingListIssues.oneRandom(
                    catalog.tagged(topic.requiredTags()),
                    topic.requiredTags(),
                    site,
                    random);
            case MARIAN_SONGS -> MailingListIssues.marianSongs(
                    catalog.marianMusic(),
                    today.plusDays(1),
                    site);
        };
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static List<MailingListTopic> distinct(List<MailingListTopic> lists) {
        if (lists == null || lists.isEmpty()) {
            return List.of();
        }
        Set<MailingListTopic> unique = new LinkedHashSet<>();
        for (MailingListTopic topic : lists) {
            if (topic != null) {
                unique.add(topic);
            }
        }
        return new ArrayList<>(unique);
    }

    static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String safeError(Throwable error) {
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        return message.replaceAll("(/mailing-lists/unsubscribe/)[^\\s\"'<>]+", "$1[redacted]");
    }
}
