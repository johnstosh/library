/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.dto;

import com.muczynski.library.domain.MailingFrequency;
import com.muczynski.library.domain.MailingListTopic;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * Active mailing lists for the logged-in account. Tokens are not included.
 */
@Getter
@Setter
public class MailingListSubscriptionsResponse {

    private List<Line> subscriptions = new ArrayList<>();

    @Getter
    @Setter
    public static class Line {
        private MailingListTopic list;
        private String displayName;
        private MailingFrequency frequency;
    }
}
