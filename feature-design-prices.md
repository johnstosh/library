# Book Prices (AbeBooks)

## Overview
Librarians can look up used-book prices on AbeBooks for hardcover, softcover, and library-binding copies in **good condition or better**, store the cheapest listing per cover, browse them on a Prices page, and round-trip them through JSON import/export. Catalog books also store a binding (`HARDCOVER`, `SOFTCOVER`, `LIBRARY_BINDING`, `OTHER`, `UNKNOWN`).

## Lookup
- Trigger: **Lookup Prices** on the Books page bulk-action carousel (`data-test="bulk-lookup-prices"`).
- For each selected book the backend searches AbeBooks **once per query** (not once per cover). Binding is read from each listing instead of the `bi` filter, so unknown-binding copies are not dropped. Library-binding and other named bindings (leather, spiral, board book) are kept when they appear on the same pages.
- Search URL: `https://www.abebooks.com/servlet/SearchResults`
  - `tn` = title (copy-number and format suffixes stripped; slashes kept)
  - `an` = first author's last name (semicolons, `et al.`, honorifics, generational and religious-order suffixes stripped)
  - no `bi` parameter
  - `sortby=17` = lowest total price (item + shipping)
  - `cond=new an fine nf vg good` = good or better on the first search (excludes Fair, Poor, As Described). Title-only fallback omits `cond` so ungraded `Used` listings still appear.
  - `ds=30`; further pages use `p` / `spo`
- Query strategy:
  1. Title + author last name. When a next page exists, keep reading until **3 pages** even after both typed covers are filled (still stop at 5 pages, and stop when the pager has no next page). Library binding is saved when seen on those pages.
  2. If both covers still cannot be filled and the cleaned title has **more than 7 letter-bearing words**, retry title-only (`tn`, no `an`, no `cond`) with the same paging.
- Each listing's Attributes row sets the cover (`Hardcover`, `Softcover`, `Library Binding`, leather/spiral/board book → `OTHER`). Listings with no binding attribute are **unknown**: they fill hardcover/softcover that still lack a typed listing during search, and are saved as `UNKNOWN`.
- The cheapest remaining listing per cover is saved. The HTML parser keeps Good/Very Good/New **and** ungraded `Used`, and still rejects Fair, Poor, Acceptable, and As Described.
- HTTP 500 (and other non-rate-limit errors) are stored as `lookupError` `AbeBooks HTTP {code}` — not swallowed, and not shown as a listing.
- Politeness / rate limits:
  - 8s pause before each AbeBooks HTTP call (`abebooks.request-delay-ms`); every 10th call waits 30s (`abebooks.tenth-request-delay-ms`)
  - 1s pause between books in the bulk carousel; every 10th book waits 10s
  - HTTP 403/429/502/503/504, I/O timeout, or a captcha/block page is treated as rate-limited. A real SearchResults page with zero listings is not, even when it arrives in under 250ms.
  - The current book is retried with exponential backoff capped at 5 minutes (`abebooks.rate-limit-retries`, `abebooks.rate-limit-backoff-ms`)
  - If still rate-limited, remaining selected books are **cancelled** (not recorded as "no listing") so the batch stops hammering AbeBooks
  - AbeBooks HTTP and throttling sleeps run **outside** a database transaction so the Hikari pool (size 3) stays available for other tabs (Data Management) during a long bulk lookup

## Saved fields (`book_price`)
One row per book per cover (`uk_book_price_book_cover`). Latest lookup overwrites.

| Field | Meaning |
| --- | --- |
| book | Catalog book |
| cover | `HARDCOVER`, `SOFTCOVER`, `LIBRARY_BINDING`, `OTHER`, or `UNKNOWN` |
| priceDollars | Item price |
| shippingDollars | Shipping; `0` for free shipping |
| condition | AbeBooks condition text (e.g. `Used - Good`) |
| lookedUpAt | When the lookup ran |
| detailsUrl | Listing URL when a price was found; otherwise the last AbeBooks SearchResults URL used |
| lookupError | Set when no listing was found (`No matching listing`) or the request failed (`AbeBooks rate limited`, `AbeBooks HTTP 500`, …) |

Deleting a book cascades to its prices.

`book_price.book_id` is indexed (`idx_book_price_book` and unique `uk_book_price_book_cover`). Lookup slowness is the AbeBooks politeness delay (8s / 30s), not missing Book ID indexes.

## Prices page
- Route: `/prices` (librarian only)
- Nav: **Prices** (`data-test="nav-prices"`)
- The page loads matching book ids from `GET /api/books/filtered-summaries` and then the price rows for the current window of those ids. It does not load full book records. Title and author on each row come from the price.
- The window is 100 books, most recently added first, same as Books. Scroll or **Load more** (`data-test="prices-load-more"`) adds the next 100 only after the price request for the current window has finished. A scroll that reaches the bottom starts one page. The next automatic page waits until those prices are in and the user scrolls farther, so a short table cannot walk the whole catalog before the current 100 have loaded. Each step requests prices only for the books loaded so far.
- Table column shares: **Book** 32.75% (half of its previous 65.5% share) links to the catalog book. **Seller** 19.65% (60% of Book; `data-test="price-seller-{id}"`) links to Seller Info when the winning listing named a seller. **Cover** 8.8% shows HC, SC, LB, Oth, or Unk, with the full binding on hover. **Price** 11.3% is one column: item price, `+` shipping, and total (`data-test="price-total-{id}"`). **Looked up** 6.9% shows `M/d/yy`, with the full date and time on hover. Condition 6.2%, Status 8.9%, and Listing 5.5% share the remaining width in their previous proportion.
- **Status** (`data-test="price-status-{id}"`) shows `lookupError` (`No matching listing`, `AbeBooks rate limited`, `AbeBooks HTTP 500`, …); blank (`—`) when the row is a real listing
- **Listing** shows an AbeBooks URL: the listing when a price was found (`AbeBooks`), or the last search used when no price was found (`Search`)
- Filters:
  - The same book chips, labels, item type, reading difficulty, favorite lists, and title/author query as Books
  - **Library data older than** (`data-test="filter-library-checked-older"`) plus a days field (`data-test="filter-library-checked-older-days"`, default 90). One of YDL, EMU, ACLA, WCC, or MSU. A title matches when that library's last check is strictly older than that many days, or when that library has never been checked. Not-held and lookup errors count when their timestamp is older than the cutoff. Off sends no `libraryCheckedOlder` param. Open in Titles copies it.
  - **Library lookup error** (`data-test="filter-library-lookup-error"`). One of YDL, EMU, ACLA, WCC, or MSU. A title matches when that library's stored lookup message starts with `Error:`. Not-held results, not-ready titles, and never-checked titles stay out. Off sends no `libraryLookupError` param. It ANDs with the age filter. Open in Titles copies it.
  - **Desire to Purchase** (`data-test="desire-to-purchase-filters"`) — OR chips for 0–10 plus Unset, same pattern as Reading Difficulty (`desireToPurchase=0,10,unset`)
  - A bottom **Pricing** section (`data-test="book-price-filters"`) with:
    - **Looked up recently** chip (last **N hours**, default 24; `data-test="filter-price-recent"`) + hours input (FilterChip pattern)
    - **Titles with Pricing** / **Titles without Pricing** / **Lookup Errors** / **Price older than N days** (default 90) / **Total less than $X** (`data-test="prices-max-total"`) from BookPriceFilters
    - Binding filters (Hardcover/Softcover/Library Binding/Other/Unknown) are in the separate BindingFilters section (not in Pricing)
- Title/author filter submit is **Search** (`data-test="prices-search-button"`), matching Books and Search. Other list pages (Authors, Loans, Users, Applications) filter as you type and have no submit button. **Apply** is reserved for the library-card application form.
- Counts above the table (`data-test="prices-stats"`) match Books: unique books in the current rows (`table-count`), books matching the current search and filters (`search-results-count`), total books in the Sacred Heart Library System (`database-count`), plus price rows in the table (`price-row-count`). A max-total or recent-hours filter changes the table count and the price-row count. It does not change the search-results count.
- The line under the table matches Books: `Showing N books` when every match is loaded, otherwise `Showing N of M books`. N is the loaded window. M is the search-results count.
- Footer (`data-test="price-statistics"`) on Prices reports figures for books loaded in the table, not for matches still on later pages:
  - **Total cost** — sum of the cheaper hardcover/softcover/library-binding total (item + shipping) per loaded book. Other/Unknown listings are used only when none of those typed covers has a usable price.
  - **Over $20 / Over $40 / Over $80** — counts of loaded books whose cheapest total is strictly greater than that amount (cumulative).
  - **Total books** — books loaded in the table.
  - **Without prices** — loaded books with no usable listing (missing rows, `No matching listing`, rate-limited, or other lookup errors). Matches that have not been loaded are left out.
- Open in Prices (`data-test="open-in-prices"`) on Books copies the current Books filters onto `/prices?...` (one-way handoff, not live sync). Open in Titles (`data-test="open-in-books"`) on Prices copies the current Prices inventory filters onto `/books?...`. Both are React Router links (Button `to=`) so they can be opened in a new tab. Visiting `/prices` from the nav with no query shows every saved price. Direct loads and new-tab opens of `/prices` are forwarded to `index.html` by `SpaController` (same as `/books`).

## API
See `endpoints/endpoints-prices.md`.

- `GET /api/prices` — all saved listings
- `POST /api/prices/lookup/{bookId}` — lookup hardcover, softcover, and library binding for one book

Librarian only.

## Import/export
JSON export includes a `prices` array keyed by `bookTitle` + `bookAuthorName` + `cover`. Import merges on that key. Database stats `priceCount` is unique books with at least one usable listing (`priceDollars` present and no `lookupError`).

`sellers` (keyed by AbeBooks `vendorId`) and `listings` (keyed by AbeBooks listing id) follow `prices`. Sellers are imported before listings. A listing whose seller or book title is missing is skipped.

## Sellers and candidate listings
Lookup also stores the bookseller and up to 24 good-or-better offers per book (`book_listing`), plus the cover winners when they fall outside that cap. The cheapest row per cover on `book_price` is unchanged. Seller identity, item price, and first-book shipping come from the search JSON already downloaded. After the price rows are saved, one ShipRates fetch runs per seller whose terms are missing or older than 30 days. A ShipRates page is a normal response. It is not a search page, and it is not treated as a block. A real rate limit on that fetch keeps the saved prices and stops further ShipRates calls.

AbeBooks does not publish the extra-book rate on the search card or the ShipRates table (only “First book”, plus optional prose). The prose is read for the standard multi-book rate: a dollar amount for each additional book (including “$1 more for each additional” and “$1 each other”), or free additional books. Media mail, book rate, and standard shipping win over USPS Priority Mail. Priority Mail is kept only when the terms state no media, book-rate, or standard extra. A rate stated only for AbeBooks priority shipping, expedited or express shipping, the “Priority -” column, or international shipping is not stored. When standard or domestic shipping to the US is itself free, additional books are free, including ahead of a Priority Mail upcharge. “No extra charge” counts only when it names the extra book, so insurance or a dust-jacket cover included at no extra charge is not free shipping. A librarian amount on Seller Info is never replaced by a later fetch. Clearing it re-reads the stored terms and does not call AbeBooks.

## Seller Info and Savings
- **Sellers** (`/sellers`, `data-test="nav-sellers"`) lists captured booksellers and the storefront URL, 100 at a time (`data-test="sellers-load-more"`). Counts match Books with the nouns seller/sellers: rows in the table, sellers in the search results, and sellers in the library system. The seller list is one request. The library-system count is the full list. **Not published** (`data-test="filter-not-published"`) is a filter chip, off by default. Off hides sellers whose extra-book rate is not published. On includes them, and the search-results count follows that chip. **Multi-book discount** (`data-test="filter-multi-book"`, URL `?multiBook=1`) keeps sellers whose extra-book dollars are lower than that seller's stored first-book rate. **Re-parse terms** (`data-test="reparse-sellers"`, `POST /api/sellers/reparse`) reads the stored terms again and updates rates that no longer match. It does not call AbeBooks, and it leaves a rate entered on Seller Info alone. `/sellers/:id` shows terms and is the only place to enter each-additional-book dollars.
- **Prices** has **Multi-book discounts** (`data-test="find-multi-book-discounts"`), a link to `/sellers?multiBook=1`.
- **Savings** (`/savings`, `data-test="nav-savings"`) lets a librarian select any number of titles and compute basket savings from stored listings. It does not call AbeBooks. While the compute runs, `data-test="savings-timer"` shows elapsed seconds. There is no title cap.
- Savings uses the Books filters (title search on Search, chips, labels, status, binding, reading difficulty, favorites, and the pricing chips) and the same 100-book window (`data-test="savings-load-more"`), count lines, and `Showing N of M books` footer. Recent Arrivals starts off, as it does on Books, Search, Prices, and Authors. Full book rows are loaded only for the window. The title list uses the Books select-all checkbox (`data-test="select-all-checkbox"`). Checking it selects the titles currently loaded and leaves titles already selected on other pages selected. Unchecking it clears the selection. A checked title stays selected when the search or page changes, and compute includes those titles.
- **Show single books in the results** (`data-test="savings-show-singles"`) is off by default. Those titles are bought on their own and have no shared-shipping savings. Checking it shows the "Buy individually" section.
- A bundle’s shipping is first-book plus `(n − 1) × additional`. Savings are against the cheapest single-listing total for each book. A seller with an unpublished extra-book rate is not priced, unless every copy already has $0 first-book shipping. The report lists priced sellers by savings, then unpublished multi-book sellers, then titles to buy individually, then titles that still need a price lookup.
