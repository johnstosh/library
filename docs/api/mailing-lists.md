# Mailing lists

Controller: `MailingListController`.

Base path: `(none)`.

Dates and times in JSON are ISO-8601 strings. This file documents the API in the current source tree.

A subscription is one email, one list, and one frequency (`DAILY`, `WEEKLY`, or `MONTHLY`). Signup requires a logged-in user. The address is that user's account email. An address already on a list keeps that frequency. Changing it means unsubscribing and signing up again. The unsubscribe token is a random secret stored on the subscription. It is not logged. The account page reads active lists with `GET /api/mailing-lists/subscriptions` and leaves one list with `DELETE /api/mailing-lists/subscriptions/{topic}`. Those calls do not return the token.

## GET /api/mailing-lists/subscriptions

Auth: Authenticated. method `@PreAuthorize("isAuthenticated()")`; HTTP `/api/mailing-lists/**` requires a logged-in user.

Parameters:

None. The address is the logged-in user's account email.

Response: `200 OK` body `MailingListSubscriptionsResponse` field `subscriptions`, a list of active lines. Each line has `list`, `displayName`, and `frequency`. Inactive rows are omitted. An account with no email returns an empty list. `401 Unauthorized` when the caller is not logged in. The unsubscribe token is not in the body.

Paging: None.

Ordering: Lines follow `MailingListTopic` declaration order.

Notes:

This is what the mailing-lists page uses to mark a list Subscribed and to show its frequency.

## POST /api/mailing-lists/subscriptions

Auth: Authenticated. method `@PreAuthorize("isAuthenticated()")`; HTTP `/api/mailing-lists/**` requires a logged-in user.

Parameters:

- Body `MailingListSignupRequest` fields: `lists` (`MailingListTopic` list, required, one or more), `frequency` (`MailingFrequency`, required). Any `email` in the body is ignored.

`MailingListTopic` values: `LIVES_OF_SAINTS`, `LIVES_OF_MEN_SAINTS`, `LIVES_OF_WOMEN_SAINTS`, `CHILDRENS_FICTION`, `READ_ALOUD_BOOKS`, `NEW_CATALOG_ENTRIES`, `ADULT_FICTION`, `MARIAN_SONGS`. `LIVES_OF_SAINTS` includes every saint in the window. The men and women lists keep that sex and every book whose main character is blank. A book marked male stays off the women's list, and a book marked female stays off the men's list. `MARIAN_SONGS` keeps item type music, language English, and genre `marian`. A title stored as `Latin, English` matches. `Old English` does not.

Response: `200 OK` body `MailingListSignupResponse` field `results`, a list of lines. Each line has `list`, `displayName`, `frequency`, `status` (`created`, `resubscribed`, or `already_subscribed`), `message`, and `sent`. `401 Unauthorized` when the caller is not logged in. `400 Bad Request` body `ErrorResponse` when the frequency or list selection is missing or invalid, or the account has no email address. An SSO account cannot add an email here.

Paging: None.

Ordering: Results follow the distinct lists in the request.

Notes:

Creates one subscription per selected list for the logged-in user's account email. A new or reactivated subscription is sent an issue immediately, including when that issue has no books. A later scheduled issue is not sent when it has no books, and that occurrence is still marked so it is not tried again. Weekly Lives of Saints, Lives of Men Saints, and Lives of Women Saints, for both that signup letter and the Sunday send, list feast days from the day after the send through eight days later. An email sent for December 5 lists December 6 through December 13. Those books are one table with columns Title, Saint, and Feast day. The Saint cell is a name taken from the title when the title names one, and otherwise the related feast-day explanation. It is blank when both are blank. Daily saint mail stays tomorrow for the scheduled send and yesterday for signup. Monthly saint mail stays the run's month for the scheduled send and the previous month for signup. Marian Songs, at every frequency and for both the signup letter and the scheduled send, lists titles whose feast day is the next Eastern day. An email sent for December 23 lists December 24. Those titles are one table with columns Title, Saint, and Feast day. When that day has no such title, every subscriber of the list receives the same title from the Marian English music pool. The other lists still send the previous period. An active subscription is left unchanged, including its frequency, and `message` says to unsubscribe first to change frequency. Changing the account email in user settings moves that address's subscriptions onto the new email. Email is disabled by default, so `sent` is false until outbound mail is configured.

## DELETE /api/mailing-lists/subscriptions/{topic}

Auth: Authenticated. method `@PreAuthorize("isAuthenticated()")`; HTTP `/api/mailing-lists/**` requires a logged-in user.

Parameters:

- Path `topic` (`MailingListTopic`, required). One list name, for example `ADULT_FICTION`.

Response: `200 OK` body `MailingListAccountUnsubscribeResponse` fields `list`, `displayName`, and `status` (`unsubscribed` or `already_unsubscribed`). `400 Bad Request` body `ErrorResponse` when `topic` is not a list name, or the account has no email address. `404 Not Found` body `ErrorResponse` when that email has no row for the list. `401 Unauthorized` when the caller is not logged in.

Paging: None.

Ordering: Not specified by this endpoint.

Notes:

Turns that account's row off. A second delete of the same inactive row stays `already_unsubscribed`. This is the button on the mailing-lists page. It does not use or return the public unsubscribe token. The public token links stay on the GET and POST below.

## GET /mailing-lists/unsubscribe/{token}

Auth: Public. no `@PreAuthorize`; HTTP `/mailing-lists/unsubscribe/**` is permitAll. No login and no confirmation step.

Parameters:

- Path `token` (`String`, required). The subscription's unguessable unsubscribe secret.

Response: `200 OK` `text/html`. The page says the patron has been unsubscribed from that list, or is already unsubscribed. The page sets the viewport to the phone width and uses a readable type size. `404 Not Found` `text/html` when the token matches no subscription.

Paging: None.

Ordering: Not specified by this endpoint.

Notes:

Unsubscribes immediately. A second GET with the same token is idempotent and says the patron is already unsubscribed. The row and token stay so the link still resolves.

## POST /mailing-lists/unsubscribe/{token}

Auth: Public. no `@PreAuthorize`; HTTP `/mailing-lists/unsubscribe/**` is permitAll. No login and no confirmation step.

Parameters:

- Path `token` (`String`, required). The same secret as the GET link. A body is not required. Mail clients may POST `List-Unsubscribe=One-Click`.

Response: `200 OK` `text/plain` with the same sentence as the HTML page. `404 Not Found` `text/plain` when the token matches no subscription.

Paging: None.

Ordering: Not specified by this endpoint.

Notes:

One-click unsubscribe. A repeated POST stays unsubscribed. The token is not written to the log.
