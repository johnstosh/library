/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.dto;

import com.muczynski.library.domain.MailingListTopic;
import lombok.Getter;
import lombok.Setter;

/**
 * Result of leaving one list from the logged-in mailing-lists page.
 */
@Getter
@Setter
public class MailingListAccountUnsubscribeResponse {

    public static final String UNSUBSCRIBED = "unsubscribed";
    public static final String ALREADY_UNSUBSCRIBED = "already_unsubscribed";

    private MailingListTopic list;
    private String displayName;
    private String status;
}
