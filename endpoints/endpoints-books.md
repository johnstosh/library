# Book Endpoints

## Book Filtering Endpoints

All book filter endpoints return **BookSummaryDto** (id + lastModified) for cache validation. Use `/api/books/by-ids` to fetch full book data for the IDs you need.

### GET /api/books/most-recent-day
Returns book summaries for books from the most recent 2 days OR books with temporary titles (date-pattern titles like "2025-01-10_14:30:00").

**Note:** This endpoint returns lightweight summaries for cache validation. Use `/api/books/by-ids` to fetch full book data. Includes 2 days to handle timezone differences.

**Authentication:** Public (permitAll)

**Response:** Array of BookSummaryDto
```json
[
  {
    "id": 123,
    "lastModified": "2025-01-10T14:30:00"
  },
  {
    "id": 124,
    "lastModified": "2025-01-10T15:00:00"
  }
]
```

**Use Case:**
- Books page "Recent Arrivals" filter
- Cache validation: compare lastModified with cached data, fetch only changed books

---

### GET /api/books/without-loc
Returns book summaries for **ACTIVE** books without a Library of Congress call number, excluding electronic resources and non-ACTIVE statuses (lost, withdrawn, on-order, requested). See issue #337.

**Authentication:** Public (permitAll)

**Response:** Array of BookSummaryDto
```json
[
  {
    "id": 123,
    "lastModified": "2025-01-10T14:30:00"
  }
]
```

**Use Case:**
- Identify books that need LOC number assignment
- Status chip "Without LOC" filters the in-memory book list; this endpoint is the summary query for the same set

---

### GET /api/books/without-grokipedia
Returns book summaries for books without a Grokipedia URL.

**Authentication:** Public (permitAll)

**Response:** Array of BookSummaryDto
```json
[
  {
    "id": 123,
    "lastModified": "2025-01-10T14:30:00"
  }
]
```

**Use Case:**
- Books page "Without Grokipedia" filter
- Identify books that need Grokipedia lookup
- Includes books whose `grokipediaUrl` is `"-"` (N/A after a slow lookup found no working URL)

---

### POST /api/books/grokipedia-lookup-bulk
Looks up Grokipedia URLs for selected books.

**Authentication:** Librarian only (`hasAuthority('LIBRARIAN')`)

**Query Parameters:**
- `slow` (boolean, default `false`) — `false` is quick lookup (generated URL only). `true` is slow lookup (generated URL, then Grok candidates, then HTTP checks).

**Request Body:** Array of book IDs
```json
[1, 2, 3]
```

**Response:** Array of `GrokipediaLookupResultDto`

**Behavior:**
- Quick: HEAD-check `https://grokipedia.com/page/{Title_With_Underscores}` after stripping a trailing copy suffix (`", c. 3"`). Save on 2xx; save nothing on 4xx.
- Slow: same first. If that is not 2xx, ask Grok to search Grokipedia by title only (author is context, not in `q=`). Keep 2xx `grokipedia.com/page/...` URLs; discard 4xx. Save `"-"` only when no working URL is found.
- `invalidGrokipediaUrls` on GET and PUT skips a rejected page. If every working candidate was rejected, the stored URL stays and `"-"` is not saved. A null or omitted list on PUT leaves the stored list. `[]` clears it. `date` and `by` are stamped on the server for a new or changed row.

---

## Book Caching Endpoints

### GET /api/books/summaries
Returns lightweight book summaries (ID and lastModified timestamp) for browser caching.

**Authentication:** Public (permitAll)

**Response:** Array of BookSummaryDto
```json
[
  {
    "id": 1,
    "lastModified": "2025-01-01T12:00:00"
  },
  {
    "id": 2,
    "lastModified": "2025-01-02T12:00:00"
  }
]
```

---

### POST /api/books/by-ids
Fetches full book data for a list of book IDs.

**Authentication:** Public (permitAll)

**Request Body:** Array of Long (book IDs), at most 100. A larger array is rejected with 400. The browser loads a longer id list as one batch after another.
```json
[1, 2, 3]
```

**Response:** Array of BookDto (full book objects). Includes `authorGrokipediaUrl` copied from the related author so book tables and search can show the author's Grokipedia link. Includes `binding` (`HARDCOVER`, `SOFTCOVER`, `LIBRARY_BINDING`, `OTHER`, `UNKNOWN`; missing on legacy rows is treated as `UNKNOWN`).

**Use Case:**
- Frontend fetches summaries to check what's changed
- Only requests full data for books that are new or modified
- Reduces bandwidth and improves performance

---

### GET /api/books/filtered-summaries
Returns the same `BookSummaryDto` rows as `/summaries`, after every Books and Prices catalog filter. The browser still loads full rows with `/by-ids`, but only for these ids.

**Authentication:** Public (permitAll)

**Query Parameters:** All optional. Boolean chips default to `false`. Send `true` only for chips that are on. Chips AND together, except `hasYdlAudio` / `hasYdlBook` / `hasYdlEbook` (and the EMU, ACLA, WCC, and MSU sets), which OR within that library. `withoutYdlAudio` and the other Without chips match when that flag is false or unset, and AND with the rest.
- `q` — title, any alternate title, additional authors, the music string lists, or author name
- `itemType` — comma-separated OR group (`music`, `literature`, `art`). A missing stored value counts as `literature`. Unknown tokens are ignored. The Books page sends this. Search and Prices do not.
- `labels` — comma-separated; the book must have every label
- `status` — comma-separated OR group (`in-library`, `electronic-resource`, `without-loc`, `lost`, `withdrawn`, `on-order`, `requested`). Empty hides WITHDRAWN and REQUESTED
- `readingDifficulty` — comma-separated OR group; `unset` also matches a null difficulty
- `binding` — comma-separated OR group (`HARDCOVER`, `SOFTCOVER`, `LIBRARY_BINDING`, `OTHER`, `UNKNOWN`); `UNKNOWN` also matches a null binding
- `favoriteLists` — comma-separated list names for the signed-in user. A name that contains a comma is `~` plus a percent-encoded name. Applied only when those lists resolve to at least one book
- `desireToPurchase` — comma-separated `0`–`10` and/or `unset` (Prices)
- `priceOlderDays` — days for `priceOlder` (default 90)
- `libraryCheckedOlder` — `YDL`, `EMU`, `ACLA`, `WCC`, or `MSU`. Keeps titles whose last check for that library is older than `libraryCheckedOlderDays`. A not-held result or a lookup error still counts. A title that has never been checked for that library matches, because a missing check is older than any cutoff. Any other value is ignored.
- `libraryCheckedOlderDays` — days for `libraryCheckedOlder` (default 90). The cutoff is now in UTC minus that many days, and a stored last check must be strictly earlier. A missing last check matches at any day count.
- `libraryLookupError` — `YDL`, `EMU`, `ACLA`, `WCC`, or `MSU`. Keeps titles whose stored lookup message for that library starts with `Error:` (HTTP failures, timeouts, and other exceptions). Not-held messages and `Not Ready - Temporary title` stay out. A title that has never been checked stays out. Any other value is ignored. It ANDs with `libraryCheckedOlder`.
- `freeTextSearchedOlderDays` — Books page only. Absent, or not a positive integer, leaves the filter off. A positive count keeps a book whose `freeTextLastSearched` is null or strictly earlier than now in UTC minus that many days. Turning this chip on does not change Recent Arrivals. Search does not accept the parameter. Prices uses this endpoint and does not send it.
- `descriptionMinChars` — API only. Optional integer. Inclusive minimum length of `detailedDescription` after trim. Null, empty, and whitespace-only count as 0. Spaces, tabs, and newlines at either end are not counted. The plot is not measured. Omitted leaves the minimum off. Zero is allowed. A negative value is HTTP 400. Books, Prices, Search, and Savings have no control for it and do not send it. Search does not accept the parameter.
- `descriptionMaxChars` — API only. Optional integer. Inclusive maximum, with the same rules as `descriptionMinChars`. The two bounds AND together and AND with the other filters, including `freeText`. The check is a SQL length comparison and does not load the essay.
- Boolean chips: `freeText`, `audio`, `mostRecent`, `withoutGrokipedia`, `withGrokipedia`, `withoutGenres`, `withoutFreeTextUrls`, `withoutProperPlotOrDescription`, `titleNotChicago`, `authorNotCanonical`, `hasYdlAudio`, `hasYdlBook`, `hasYdlEbook`, `hasEmuAudio`, `hasEmuBook`, `hasEmuEbook`, `hasAclaAudio`, `hasAclaBook`, `hasAclaEbook`, `withoutYdlAudio`, `withoutYdlBook`, `withoutYdlEbook`, `withoutEmuAudio`, `withoutEmuBook`, `withoutEmuEbook`, `withoutAclaAudio`, `withoutAclaBook`, `withoutAclaEbook`, `hasWccAudio`, `hasWccBook`, `hasWccEbook`, `withoutWccAudio`, `withoutWccBook`, `withoutWccEbook`, `hasMsuAudio`, `hasMsuBook`, `hasMsuEbook`, `withoutMsuAudio`, `withoutMsuBook`, `withoutMsuEbook`, `withPrices`, `noPrices`, `priceOlder`, `lookupErrors`

**Response:** Array of BookSummaryDto

**Behavior:**
- `mostRecent` uses the catalog-wide recent window (the latest add date, the day before it, and temporary date titles), AND the other filters.
- Patrons never receive REQUESTED books from this list.
- `withoutProperPlotOrDescription` keeps a book unless both the plot and the detailed description are at least 400 characters after trim. The check is a SQL length comparison and does not load the essays. Those columns are PostgreSQL `text`. Startup copies any remaining large objects into them before Hibernate updates the schema, including values that were reduced to the object id.
- `descriptionMinChars` and `descriptionMaxChars` measure only `detailedDescription`. A long plot does not satisfy a description minimum, and a long description is not kept by a description maximum. Callers can sort the returned ids and load full rows with `/by-ids`.
- `titleNotChicago` keeps books whose title, including the subtitle after a colon and the sentence after a period, question mark, or exclamation point, is not Chicago title case. A trailing catalog credit (`by Jack Stong`, `[by] Name`, `translated by Name`) counts as not Chicago and is removed by the bulk tool. A `by` that belongs to the title (`Day by Day`, `by the Holy See`, `written by herself`, `appointed by Christ`) stays. Major words such as `altar` are capitalized. `authorNotCanonical` keeps books whose author name is not already given-name then family-name (comma-inverted, appended years, initials with a parenthetical expansion, an editor or translator credit, a `[from old catalog]` note, or a name in all capitals or all lowercase). A comma inside a phrase is not an inversion. The two chips AND together. Blank titles and blank author names are not flagged.
- Each row includes `dateAddedToLibrary`. The list is most-recent first, with missing dates last.
- The Books page loads full rows for the first 100 matches, then the next 100 when the user scrolls to the bottom or clicks Load more. Each `/by-ids` request stays at most 100 ids.

### GET /api/books/checkout-matches
Active books for the checkout form. Returns at most 10 rows, best match first. A title, author, or call number shorter than 3 characters is ignored. The response is empty when every field is shorter than that. A book matches when any searched field contains the text. The title field matches the primary title or any alternate title. A containing match scores 10 and an exact match scores 20 more. A hit on the primary title or an alternate title scores once, so both matching does not add the points twice. Call numbers are compared with whitespace removed. Plot and description are not included.

**Authentication:** Public (permitAll)

**Query Parameters:** `title`, `author`, `locNumber`. All optional.

**Response:** Array of `{ id, title, author, locNumber, status }`

---

## AI-Assisted Cataloging

### POST /api/books/suggest-loc
Uses Grok AI to suggest a Library of Congress call number for a book.

**Authentication:** Librarian only (`hasAuthority('LIBRARIAN')`)

**Request Body:**
```json
{
  "title": "The Great Gatsby",
  "author": "F. Scott Fitzgerald"
}
```

**Response:**
```json
{
  "suggestion": "PS3511.I9 G7"
}
```

**Requirements:**
- User must have xAI API key configured in user settings
- Uses Grok-3-latest model
- 10-minute timeout for API calls

**Error Responses:**
- 400: Title is required
- 500: xAI API key not configured or API call failed

**Use Case:**
- AI-powered assistance for cataloging books
- Suggests LOC call numbers when title/author lookup fails

---

### PUT /api/books/{id}/book-by-photo
Uses Grok AI to extract book metadata from all of the book's photos (cover, spine, back cover, table of contents, etc.).

**Authentication:** Librarian only (`hasAuthority('LIBRARIAN')`)

**Path Parameters:**
- `id` - Book ID

**Response:** BookDto with AI-populated fields:
```json
{
  "id": 1,
  "title": "AI-extracted title",
  "authorId": 123,
  "publicationYear": 2020,
  "publisher": "AI-extracted publisher",
  "plotSummary": "AI-generated plot summary",
  "detailedDescription": "AI-generated detailed description",
  "relatedWorks": "Other works by the same author"
}
```

**Requirements:**
- Book must have at least one photo
- User must have xAI API key configured in user settings
- Uses Grok-4 model for vision
- 10-minute timeout for API calls

**Photo Analysis:**
- **All photos** associated with the book are analyzed together by AI (not just the first photo)
- This provides more comprehensive information from cover, spine, back cover, table of contents, etc.
- AI receives all images in a single request for better context
- Photos with missing or null image data are automatically skipped without causing errors

**Error Responses:**
- 400: Book has no photos. The book is left unchanged (no placeholder title or random author).
  Body: `{"error": "This book has no photos, so Book from Image has nothing to read.", "message": "...", "code": "BOOK_HAS_NO_PHOTOS"}`
- 402: Grok is out of credits (see "Grok out of credits" below). The book is left unchanged.
- 500: Book not found, xAI API key not configured, or other API failure
  - Returns error message as plain text body (e.g., "xAI API key not configured for user ID: 1")
- `PUT /api/books/{id}/book-from-first-photo` behaves the same (400 message: "This book has no photos, so Book from First Photo has nothing to read.")

**Use Case:**
- Bulk process books from photos selected in the Books page
- Extracts title, author, publication year, publisher, and descriptions
- Creates new author if not found in database

---

### PUT /api/books/{id}/title-author-from-photo
Uses Grok AI vision to extract only the book title and author name from the book's first photo. Returns a preview BookDto for the edit form. **Does not persist the book.** The user must click Update to save, or Cancel to discard. A new Author record may be created if the extracted name is not already in the catalog.

**Authentication:** Librarian only (`hasAuthority('LIBRARIAN')`)

**Path Parameters:**
- `id` - Book ID

**Response:** BookDto with extracted `title` and `authorId` (other fields unchanged from the current book):
```json
{
  "id": 1,
  "title": "Extracted title",
  "authorId": 123,
  "author": "Extracted Author"
}
```

**Requirements:**
- Book must have at least one photo
- User must have xAI API key configured in user settings
- Uses Grok flagship vision model
- 10-minute timeout for API calls

**Error Responses:**
- 402: Grok is out of credits (see "Grok out of credits" below)
- 500: Book not found, no photos found, xAI API key not configured, or API call failed

**Use Case:**
- Book edit page "Title & Author from First Photo" button
- Preview extracted catalog fields in the form before saving

---

### Background Grok jobs (start + poll)
A Grok call can take minutes (grok-4.7 ~200s). One fetch held open that long can fail in the browser
("Failed to fetch") even when the server succeeds, so the frontend uses start-and-poll endpoints.
The synchronous endpoints remain for other callers with unchanged response shapes.

| Start endpoint (POST, LIBRARIAN) | Same work / result as |
|---|---|
| `/api/books/{id}/book-by-photo/start` | `PUT /api/books/{id}/book-by-photo` |
| `/api/books/{id}/book-from-first-photo/start` | `PUT /api/books/{id}/book-from-first-photo` |
| `/api/books/{id}/title-author-from-photo/start` | `PUT /api/books/{id}/title-author-from-photo` |
| `/api/books/{id}/book-from-title-author/start` (body `{"title", "authorName"}`) | `PUT /api/books/{id}/book-from-title-author` |
| `/api/authors/{id}/generate-missing/start` | `PUT /api/authors/{id}/generate-missing` |
| `/api/books-from-feed/process-single/{bookId}/start` | `POST /api/books-from-feed/process-single/{bookId}` |

**Start response:** `202 Accepted`, `Location: /api/grok-jobs/{jobId}`
```json
{"jobId": "3f2c...", "kind": "book-from-title-author", "status": "RUNNING"}
```

### GET /api/grok-jobs/{jobId}
Poll every few seconds (frontend: 3s). Authenticated; a job is visible only to the user who started it.
- `{"status": "RUNNING"}` - keep polling
- `{"status": "SUCCEEDED", "result": {...}}` - `result` is exactly what the synchronous endpoint returns
- `{"status": "FAILED", "httpStatus": 402, "error": "Grok is out of credits..."}` - `error`/`httpStatus`
  match the synchronous endpoint (402 out of credits, 400 no photos, 422 business rule, 500 other)
- `404 {"error": "This Grok request is no longer available..."}` - unknown, expired, or another user's job

**Limits (in memory, 512Mi container):** at most 50 jobs kept, 3 run at once with a queue of 20
(`503 {"code": "GROK_JOBS_BUSY"}` when full); finished jobs expire after 15 minutes. Only the result
DTO / error text is kept, never photo bytes. Relies on a single Cloud Run instance
(deploy.sh `--max-instances 1`). CPU is allocated only while a request is in progress, so the job
advances during polls and pauses between them. A restart drops running jobs (poll returns 404).
The Grok call holds no DB transaction: photo/book data is read and results are saved in short transactions.

---

### Grok out of credits (all Grok-backed endpoints)
When xAI refuses a Grok call because the team is out of credits or hit its monthly spending limit
(HTTP 402, or HTTP 403/429 whose body mentions credits or a spending limit), `AskGrok` throws
`GrokCreditsExhaustedException`. A plain 429 rate limit without that wording is not treated this way.

- Single-book endpoints (`book-from-title-author`, `book-by-photo`, `book-from-first-photo`,
  `title-author-from-photo`, `suggest-loc`, `/api/loans/transcribe-checkout-card`) return **HTTP 402**:
  ```json
  {"error": "Grok is out of credits. Add credits or raise the spending limit at console.x.ai, then try again.",
   "message": "Grok is out of credits. Add credits or raise the spending limit at console.x.ai, then try again.",
   "code": "GROK_CREDITS_EXHAUSTED"}
  ```
- Per-item result endpoints (lookup genres, reading difficulty, author generate-missing, Grokipedia slow
  lookup, LOC bulk AI fallback) return 200 with the same message in each failed item's `errorMessage`.

---

## Bulk Operations

### POST /api/books/delete-bulk
Deletes multiple books with partial success handling. Books that can be deleted are deleted; books with active loans are skipped.

**Authentication:** Librarian only (`hasAuthority('LIBRARIAN')`)

**Request Body:** Array of Long (book IDs)
```json
[1, 2, 3]
```

**Response:** BulkDeleteResultDto
```json
{
  "deletedCount": 2,
  "failedCount": 1,
  "deletedIds": [1, 3],
  "failures": [
    {
      "id": 2,
      "title": "Book Title",
      "errorMessage": "Cannot delete book because it is currently checked out with 1 loan(s)."
    }
  ]
}
```

**Fields:**
- `deletedCount` - Number of books successfully deleted
- `failedCount` - Number of books that could not be deleted
- `deletedIds` - Array of IDs for successfully deleted books
- `failures` - Array of failure details for books that couldn't be deleted
  - `id` - Book ID
  - `title` - Book title
  - `errorMessage` - Reason deletion failed

**Behavior:**
- Deletes books in order, skipping any that have active loans
- Returns 200 OK even if some deletions fail (partial success)
- Frontend shows results modal with success/failure details

**Use Case:**
- Bulk delete books from the Books page
- Safe for books with loans - they are skipped, not blocking other deletions

---

### POST /api/books/lookup-reading-difficulty-bulk
Fills reading difficulty on selected books using Grok AI. The frontend sends up to 10 IDs per request; the backend also batches unset books into groups of 10 per Grok prompt.

**Authentication:** Librarian only (`hasAuthority('LIBRARIAN')`)

**Request Body:** Array of Long (book IDs)
```json
[1, 2, 3]
```

**Response:** Array of ReadingDifficultyLookupResultDto
```json
[
  {
    "bookId": 1,
    "title": "Little Women",
    "success": true,
    "suggestedDifficulty": "children",
    "updatedBook": { "id": 1, "title": "Little Women", "readingDifficulty": "children" }
  },
  {
    "bookId": 2,
    "title": "Summa Theologica",
    "success": false,
    "errorMessage": "Already has a reading difficulty"
  }
]
```

**Behavior:**
- Books that already have a non-`unset` difficulty are skipped
- Missing IDs are reported as `"Book not found"`
- Grok is asked for a JSON array of candidate difficulty keys per book (most appropriate first); the first assignable key is stored
- Valid keys: `children`, `accessible`, `moderate`, `demanding`, `advanced`
- On success, `updatedBook` is returned so the frontend can seed its cache without a follow-up fetch

---

## POST /api/acla-lookup/lookup/{bookId}
Looks up paper/ebook/audio holdings for one book at the Allegheny County Library Association catalog (`acl.bibliocommons.com`) and stores the result on the book.

**Authentication:** Public (`permitAll`)

**Path Parameters:**
- `bookId` - Book ID to look up

**Response:** `AclaLookupResultDto`
```json
{
  "bookId": 1,
  "success": true,
  "audioAvailable": true,
  "paperAvailable": true,
  "ebookAvailable": false,
  "matchedTitle": "Pride and Prejudice"
}
```

**Behavior:**
- Temporary date-format titles are skipped (`Not Ready - Temporary title`)
- Title matching is exact after normalization; short titles (4 words or fewer) also require an author last-name match
- A completed search that finds no match clears stale holdings and returns `Not held by ACLA`
- YDL, EMU, ACLA, WCC, and MSU skip a record whose id is in `invalidHoldings` for that library. YDL uses the format-group `id`. EMU and WCC use Primo `pnx.control.recordid`. ACLA uses the BiblioCommons bib id. MSU uses the VuFind `id`. A record with no id cannot be rejected. If every match for the title was rejected, the lookup writes the same not-held result as a miss. The result `matches` list holds the record ids that set the flags so the edit page can reject them. An unknown `library` value on PUT is HTTP 400.
- HTTP and other lookup failures are stored on the book as `aclaLookupError` (max 255 characters) and returned as `success: false`. HTTP errors are recorded as `Error: HTTP {status}` without the response body, so a block/error page cannot overflow the column.
- HTTP 403/429/502/503/504 and I/O timeouts are retried with exponential backoff (`acla.lookup.retries`, `acla.lookup.backoff-ms`). A `Retry-After` header is honored when it asks for a longer wait, capped at 60 seconds. A pause (`acla.lookup.request-delay-ms`) is inserted between outbound searches, and the last failed try reserves that wait so the next title does not go out immediately. YDL and EMU use the same `ydl.lookup.*` and `emu.lookup.*` settings.
- Follow-up format searches that still fail after retries are skipped: holdings already found on the unfiltered title search are kept instead of recording `Error: HTTP 403 Forbidden` for the whole book.
- Same pattern as `/api/ydl-lookup/lookup/{bookId}` and `/api/emu-lookup/lookup/{bookId}`

**Use Case:**
- Books page bulk-action carousel "Lookup ACLA Availability"
- Book edit/view page "Lookup ACLA Availability"

---

## POST /api/wcc-lookup/lookup/{bookId}
Looks up paper/ebook/audio holdings for one book at Washtenaw Community College's Richard W. Bailey Library (Ex Libris Primo VE, `wccnet.primo.exlibrisgroup.com`, vid `01WCCO_INST:01WCCO`, scope `MyInst_and_CI`) and stores the result on the book.

**Authentication:** Public (`permitAll`)

**Path Parameters:**
- `bookId` - Book ID to look up

**Response:** `WccLookupResultDto`
```json
{
  "bookId": 1,
  "success": true,
  "audioAvailable": false,
  "paperAvailable": true,
  "ebookAvailable": true,
  "matchedTitle": "The Hobbit"
}
```

**Behavior:**
- Temporary date-format titles are skipped (`Not Ready - Temporary title`)
- Only local holdings (`context == "L"`) count. Central-index results are ignored
- Title matching is exact after normalization; short titles (4 words or fewer) also require an author last-name match
- A completed search that finds no match clears stale holdings and returns `Not held by Washtenaw Community College`
- HTTP and other lookup failures are stored on the book as `wccLookupError` (max 255 characters) and returned as `success: false` only after retries are exhausted
- HTTP 403/429/502/503/504 and I/O timeouts are retried with exponential backoff (`wcc.lookup.retries`, `wcc.lookup.backoff-ms`). A `Retry-After` header is honored when it asks for a longer wait, capped at 60 seconds. A pause (`wcc.lookup.request-delay-ms`) is inserted between outbound searches, and the last failed try reserves that wait for the next title.
- Same pattern as `/api/emu-lookup/lookup/{bookId}`

**Use Case:**
- Books page bulk-action carousel "Lookup WCC Availability"
- Book edit/view page "Lookup WCC Availability"

---


## POST /api/msu-lookup/lookup/{bookId}
Looks up paper/ebook/audio holdings for one book at Michigan State University Libraries (VuFind 11 at `catalog.lib.msu.edu`, `GET /api/v1/search`, `type=Title`) and stores the result on the book.

**Authentication:** Public (`permitAll`)

**Path Parameters:**
- `bookId` - Book ID to look up

**Response:** `MsuLookupResultDto`
```json
{
  "bookId": 1,
  "success": true,
  "audioAvailable": false,
  "paperAvailable": true,
  "ebookAvailable": true,
  "matchedTitle": "The Hobbit"
}
```

**Behavior:**
- Temporary date-format titles are skipped (`Not Ready - Temporary title`)
- A hit in the primary VuFind index counts as held by MSU. The public catalog link is `Search/Results?type=Title`
- Format labels follow MSU's catalog map: `Book` is paper, `eBook` or `Book` plus `Electronic` is an ebook, and `Audio`, `CD`, `Cassette`, `Vinyl Record`, and `Shellac Record` are audio
- Title matching is exact after normalization (short title, full title, title before ` / `, or title before a subtitle colon). Short titles (4 words or fewer) also require an author last-name word match
- A completed search that finds no match clears stale holdings and returns `Not held by Michigan State University`
- An HTML block page or other non-JSON response is a lookup error, not a "not held" result
- HTTP 403/429/502/503/504 and I/O timeouts are retried with exponential backoff (`msu.lookup.retries`, `msu.lookup.backoff-ms`). A `Retry-After` header is honored when it asks for a longer wait, capped at 60 seconds. A pause (`msu.lookup.request-delay-ms`) is inserted between outbound searches so the Books-page bulk carousel does not keep tripping the catalog rate limit
- HTTP and other lookup failures are stored on the book as `msuLookupError` (max 255 characters) and returned as `success: false` only after retries are exhausted. A rate limit that survives every try is stored as `Error: HTTP 429 Too Many Requests after N attempts`, with ` (go-away filter)` when the catalog's go-away proxy sent the 429 (`Via` header)
- Same pattern as `/api/wcc-lookup/lookup/{bookId}`

**Use Case:**
- Books page bulk-action carousel "Lookup MSU Availability"
- Book edit/view page "Lookup MSU Availability"

---

## POST /api/books/add-genre-bulk
Appends one genre from the predefined list to every selected title. A title that already has that genre is left unchanged.

**Authentication:** Librarian

**Request Body:**
```json
{
  "bookIds": [1, 2, 3],
  "genre": "marian"
}
```

**Response:** `AddGenreResultDto`
```json
{
  "genre": "marian",
  "addedCount": 2,
  "alreadyHadCount": 1,
  "missingCount": 0
}
```

**Behavior:**
- `genre` must be a canonical label, or a spelling that normalizes to one (`Marian` becomes `marian`)
- An unknown genre or an empty `bookIds` list returns 422
- Duplicate ids are applied once
- Existing genres on the title stay in place. The new genre is appended
- A missing id increments `missingCount` and does not fail the rest of the selection

**Use Case:** Books page bulk-action carousel "Add Genre"

---

## POST /api/books/normalize-titles-bulk
Rewrites the selected books' titles into Chicago title case, including the subtitle after a colon, semicolon, or slash. Short function words stay lower unless they start or end the title, the subtitle, or a sentence. A sentence starts again after a period, question mark, or exclamation point. Periods in initials (`J.`) and abbreviations (`St.`, `U.S.`, `Mr.`) do not. An alternative title after `or,` stays capitalized. Name particles (`de`, `di`, `van`, `von`, and `de la`) stay lower. Ordinals (`21st`), possessives on roman numerals (`II's`), `Mc` names, French `d'` / `l'`, and short acronyms (`HTML`, `YOUCAT`, `SS.`) keep their shape. A trailing catalog copy suffix (`, c. N`) is preserved. A trailing statement of responsibility (`by Jack Stong`, `[by] Name`, `translated by Name`, and a chain of those credits) is removed before title case. A `by` that belongs to the title stays.

**Authentication:** Librarian

**Request Body:** JSON array of book IDs

**Response:** Array of `NameNormalizationResultDto` (`bookId`, `title`, `before`, `after`, `changed`, `success`, `errorMessage`, `updatedBook`)

**Behavior:**
- A title that already conforms is returned with `changed: false` and is not saved
- A title that would match another book's title is skipped (`success: false`) and left unchanged
- `updatedBook` is present only when the title changed

**Use Case:** Books page bulk-action carousel "Chicago Title Case". Data Management runs the same rewrite on every book, shows each change first, and saves only on Do It (`POST /api/maintenance/chicago-titles/preview`).

Canonical author names are rewritten from the Authors page (`POST /api/authors/normalize-names-bulk`). The Books page keeps the `authorNotCanonical` filter.

---

## POST /api/books/{id}/fill-lines/start
Reads the title's free-text link and fills the first line (`incipit`), where that line was taken from (`firstLineLocation`), the last line (`explicit`), and `ecclesiasticalApprovals`.

**Authentication:** Librarian

**Response:** `202 Accepted` with a `GrokJobDto`. Poll `GET /api/grok-jobs/{jobId}`. The finished `result` is a `BookLinesLookupResultDto`.

**Behavior:**
- Gutenberg and Internet Archive links are read as plain text. A LibriVox link is skipped. The Project Gutenberg license wrapper is dropped. Spelling, capitalization, and internal spaces in the book text stay as printed.
- The model is qwen3.5:4b on the local Ollama server, with a 64k context. It answers JSON.
- The opening question sends the first 5,000 characters and asks for the chapter count, the first sentence of the first chapter, where that sentence came from, and the ecclesiastical approvals. An editor's preface, table of contents, epigraphs, and introduction are skipped. A prologue is not. When the first line is missing, the same question is asked of the first 10,000 characters and then the first 20,000.
- The ending question sends the last 10,000 characters and asks for the last line of the last chapter and which chapter it came from. That chapter has to be the chapter count from the opening, when the opening found one. When the last line is missing or the chapter does not match, the last 20,000 characters are tried.
- The job does not write. `PATCH /api/books/{id}/lines` stores the reading and updates only those columns. `openingKnown` writes the first line, its location, and the approvals. `endingKnown` writes the last line. A known null is stored blank. A false flag leaves that side unchanged.
- The title is left unchanged when the link cannot be read or the model does not answer.
- One title at a time. The Books page carousel shows progress and the lines it stored.
- `GET /api/books/filtered-summaries` accepts `noEcclesiasticalApprovals`, `noIncipit`, and `noExplicit`. They AND with the other filters. `firstLineLocation` is ignored. `fill-book-lines.sh` uses them with `itemType=literature` and `freeText=true`.

**Use Case:** Books page bulk-action carousel "First & Last Lines"

---

**Related:** BookController.java, BookService.java, BookLinesCarouselService.java, CatalogNameNormalizationService.java, AskGrok.java, BookDto.java, BookSummaryDto.java, BulkDeleteResultDto.java, ReadingDifficultyLookupResultDto.java, BookLinesLookupResultDto.java, NameNormalizationResultDto.java, AddGenreRequestDto.java, AddGenreResultDto.java, BookLabels.java
