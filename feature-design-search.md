# Search Feature Design

## Overview

The Search page provides global search functionality across books and authors in the library catalog. Users can search by entering a query that matches against book titles and author names using case-insensitive partial matching. Filter chips narrow book results by physical presence, resource type, or online availability. A blank search (empty query) is valid and returns all books (subject to active filters).

## Purpose

- **Catalog Discovery**: Find books and authors across the entire library collection
- **Public Access**: No authentication required - anyone can search the catalog
- **Filter-Based Refinement**: Filter chips let users narrow results without requiring a text query
- **Paginated Results**: Efficient handling of large result sets with separate pagination for books and authors

## Domain Model

### Entities

Search operates on existing domain entities:

- **Book**: Searches the `title` field; filtered by `locNumber`, `electronicResource`, and `freeTextUrl`
- **Author**: Searches the `name` field

### DTOs

**SearchResponseDto** - Search results wrapper
```java
public class SearchResponseDto {
    private List<BookDto> books;           // Matching books
    private List<AuthorDto> authors;       // Matching authors
    private PageInfoDto bookPage;          // Book pagination info
    private PageInfoDto authorPage;        // Author pagination info
}
```

**PageInfoDto** - Reusable pagination metadata
```java
public class PageInfoDto {
    private int totalPages;       // Total number of pages
    private long totalElements;   // Total number of matching results
    private int currentPage;      // Current page number (zero-based)
    private int pageSize;         // Results per page
}
```

## API Endpoint

**Base Path**: `/api/search`

### GET /api/search

Returns paginated search results for books and authors.

**Authentication**: Public (no authentication required)

**Query Parameters**:
- `query` (string, optional, default `""`) - Search term to match against book titles and author names. Empty query returns all results.
- `page` (int, optional) - Legacy zero-based page number used for both lists when `bookPage`/`authorPage` are omitted
- `bookPage` (int, optional, default `0`) - Zero-based page number for book results
- `authorPage` (int, optional, default `0`) - Zero-based page number for author results
- `size` (int, required) - Number of results per page (default: 20)
- `filterInLibrary` (boolean, optional, default `false`) - Legacy: Active books with a LOC call number. Prefer `status`.
- `filterElectronic` (boolean, optional, default `false`) - Legacy: Active electronic resources. Prefer `status`.
- `filterFreeText` (boolean, optional, default `false`) - Limit books to those with a free online text URL (`freeTextUrl IS NOT NULL`)
- `filterAudio` (boolean, optional, default `false`) - Limit books to those with a LibriVox audio recording (`freeTextUrl LIKE '%librivox%'`)
- `labels` (string, optional, multi-value) - Limit books to those tagged with all specified labels
- `status` (string, optional, multi-value) - Limit books to those matching any listed status-filter key (`in-library`, `electronic-resource`, `without-loc`, `lost`, `withdrawn`, `on-order`, `requested`). `in-library`, `electronic-resource`, and `without-loc` are Active-only (`without-loc` also excludes electronic resources). When omitted, WITHDRAWN and REQUESTED stay hidden. When every key is selected, status is unconstrained. See issue #337.
- `readingDifficulty` (string, optional, multi-value) - Limit books to those whose reading difficulty is any of the listed enum keys (`children`, `accessible`, `moderate`, `demanding`, `advanced`, `unset`). Null or blank stored values match `unset`.
- `itemType` (string, optional, multi-value) - Limit books to `music`, `literature`, or `art`. `literature` also matches a null stored type. Unknown tokens are ignored.

Multiple boolean filters use AND logic: a book must satisfy **all** active filters to be included. Selected status values and selected reading-difficulty values are each ORed with each other, then ANDed with the other filters.

**Response**: `SearchResponseDto` containing books, authors, and pagination info for each

**HTTP Status Codes**:
- `200 OK` - Search completed successfully
- `400 Bad Request` - Missing required `page` parameter
- `500 Internal Server Error` - Search failed (e.g., database error)

**Controller**: `src/main/java/com/muczynski/library/controller/SearchController.java`
**Service**: `src/main/java/com/muczynski/library/service/SearchService.java`

## Search Algorithm

### Search Strategy

1. **Case-Insensitive Matching**: `LOWER(...) LIKE LOWER(CONCAT('%', query, '%'))`, built with the JPA Criteria API
2. **Partial Matching**: Searches for the query string anywhere within the field
3. **Separate Queries**: Books and authors are searched independently with separate pagination
4. **Blank Query Allowed**: An empty or missing `query` param returns all books (subject to filters)
5. **Filter Logic (AND)**: When any filter is active, books must satisfy every active filter. When no filter is active, all books are eligible.
6. **Author Query**: Depends on whether any filter/label is active:
   - **Filters, labels, reading difficulty, or item type active** → Authors who wrote at least one matching book. The text query matches book titles, not author names. Favorite-author ids also apply when a favorite list is selected.
   - **Favorite lists only** → Authors whose id is in those lists. A non-blank query still matches the name or an alternate name.
   - **No filters, non-empty query** → name or alternate-name search
   - **No filters, empty query** → `findAll` (all authors)

### Repository Methods

`CatalogCriteria` builds these filters (no HQL `@Query` strings). `SearchService` calls:

- `searchBooks` — title and every alternate title, chip filters, every selected label, language, and item type. Order is date added descending, missing dates last, then id, the same order as the titles list
- `searchAuthorsOfMatchingBooks` — when any book chip, label, or reading difficulty is active
- `searchAuthorsByIdsAndName` — favorite lists only
- `searchAuthorsByName` — text query only
- `AuthorRepository.findAll` — no text and no filters

Books and Prices summaries use `bookSummaries` (the text query also matches the author name and alternate names). The Authors page uses `authorSummaries`.

### Filter Semantics

| Filter | Condition |
|--------|-----------|
| In-library (status) | `status = ACTIVE AND locNumber IS NOT NULL AND locNumber <> ''` |
| Electronic resource (status) | `status = ACTIVE AND electronicResource = true` |
| Lost / Withdrawn / On Order / Requested | matching `BookStatus` |
| Without LOC (status) | `status = ACTIVE AND (locNumber IS NULL OR locNumber = '') AND (electronicResource IS NULL OR electronicResource = false)` |
| Has free online text | `freeTextUrl IS NOT NULL` |
| Has free online audio | `freeTextUrl IS NOT NULL AND LOWER(freeTextUrl) LIKE '%librivox%'` |

### Fields Searched

- **Books**: `title` field only (NOT publisher, NOT description)
- **Authors**: `name`, and each `alternateNames` entry (other catalog forms of the same person)

## Pagination

- **Independent Pagination**: Books and authors have separate page counts, totals, and request params (`bookPage`, `authorPage`)
- **Default Page Size**: 20 results per page
- **Zero-Based Pages**: Page numbers start at 0
- **Page Metadata**: Each result type includes total pages, total elements, current page, and page size
- **Legacy `page`**: If `bookPage`/`authorPage` are omitted, `page` is used for both lists

## User Interface

**Location**: `frontend/src/pages/search/SearchPage.tsx`
**Technology**: React 18+ with TypeScript, TanStack Query, Tailwind CSS

### URL-Based Search State

Search state is persisted in the URL for better UX and shareability:

**URL Pattern**: `/search?q=<query>&bookPage=<n>&authorPage=<n>&status=<csv>&freeText=<bool>&audio=<bool>&labels=<csv>`

Search and Books share the same chip/label query-key vocabulary (`bookFilterParams.ts`) but **not** the same URL or state. Search is the public catalog; Books is the inventory table.

**Parameters**:
- `q` (string) - Search query text
- `bookPage` (number, optional) - Zero-based book results page (omitted when 0)
- `authorPage` (number, optional) - Zero-based author results page (omitted when 0)
- `page` (number, optional) - Legacy fallback applied to both lists when the named page params are absent
- `freeText`, `audio`, `ydlAudio`, `ydlBook`, `ydlEbook`, `emuAudio`, `emuBook`, `emuEbook`, `aclaAudio`, `aclaBook`, `aclaEbook`, `wccAudio`, `wccBook`, `wccEbook`, `msuAudio`, `msuBook`, `msuEbook`, `withoutYdlAudio`, `withoutYdlBook`, `withoutYdlEbook`, `withoutEmuAudio`, `withoutEmuBook`, `withoutEmuEbook`, `withoutAclaAudio`, `withoutAclaBook`, `withoutAclaEbook`, `withoutWccAudio`, `withoutWccBook`, `withoutWccEbook`, `withoutMsuAudio`, `withoutMsuBook`, `withoutMsuEbook` (boolean, optional) - Discovery chips. Audio, Book, and Ebook OR within one public library and AND across libraries. A Without chip matches when that flag is false or unset, and turning it on clears the matching format chip.
- `status` (string, optional) - Comma-separated status-filter keys (OR with each other; in-library, electronic-resource, and without-loc are Active-only; without-loc additionally excludes electronic resources). Selecting every key leaves status unconstrained. Legacy `inLib`/`elec`/`withoutLoc`/`requestedStatus`/`notActiveStatus` still read. See issue #337.
- `labels` (string, optional) - Comma-separated genre tags (AND). `read-aloud` is books meant to be read aloud to children. `childrens` is books a child reads on their own.
- `readingDifficulty` (string, optional) - Comma-separated reading-difficulty keys (OR with each other; Unset matches null/blank)
- `favoriteLists` (string, optional) - Comma-separated favorite list names for the current user. A name that contains a comma is `~` plus a percent-encoded name. Selected lists OR together, then AND with the other filters. Ignored when the caller is not logged in.

Cataloger chips (`withoutGrokipedia`, `withGrokipedia`, `withoutFreeTextUrls`, `titleNotChicago`, `authorNotCanonical`) are **not** shown or written on Search. They remain on `/books` (and on `/prices` and `/savings`, which share that cataloger row). `withoutGenres` is the librarian **No genres** chip beside the genre filters on Search, Books, Prices, and Savings (`data-test="filter-without-genres"`). It keeps titles that have no genre tags. Turning it on clears selected genres, and selecting a genre turns it off. Search reads and writes `withoutGenres=true`. A patron does not see the chip, and Search and Books ignore that parameter unless the viewer is a librarian. Open in Titles copies it. Recent Arrivals (`mostRecent`) is shown on Search, Books, Prices, and Savings, and it starts off on those pages and on Authors. Open in Titles copies `mostRecent=true` only when the chip is already on. `titleNotChicago` keeps books whose title is not Chicago title case, including a title that still ends with a catalog credit such as `by Jack Stong`. `authorNotCanonical` keeps books whose author is comma-inverted, has birth or death years, has initials that can be expanded, still carries an editor or translator credit, still has a `[from old catalog]` note, or is written in all capitals or all lowercase. A comma inside a phrase, such as a community name, is left in place. Edition notes stay on the name. Status chips (including Without LOC) are shown on Search, Books, and Prices.

**Examples**:
- `/search?q=Augustine` - Search for "Augustine" (no filter)
- `/search?status=in-library` - Active in-library books (blank query with filter)
- `/search?q=Augustine&status=in-library,electronic-resource` - "Augustine" in Active in-library OR Active electronic books
- `/search?audio=true` - All LibriVox audio books
- `/search?q=Narnia&labels=fiction,classic` - Query plus genre filters
- `/search?withoutGenres=true` - Librarian: titles with no genres
- `/search?readingDifficulty=children,unset` - Children or Unset (including books with a blank difficulty)
- `/search?q=Augustine&bookPage=1&authorPage=0` - Independent list pages

Librarians can copy the current Search filters onto Books with **Open in Titles** (`data-test="open-in-books"`). It is a React Router link to `/books?...` (not a `navigate()` button) so it can be opened in a new tab. That is a one-way handoff, not live sync.

**Benefits**:
- Bookmarkable search URLs
- Browser back/forward navigation works correctly
- Shareable search links
- Page refresh preserves search state

**Implementation**:
- Uses `useSearchParams` hook from React Router
- Filter chips read/write URL params directly, triggering immediate search
- Search executes whenever `hasSearched || hasFilters` is true

### Page Structure

#### 1. Search Input

- Text input field synced with URL `q` parameter
- Search row matches the Books page: the input sits in `flex-1 min-w-0` with the Search button using the default `md` size (not `lg` / `text-lg`)
- Search button is **always enabled** — blank search is valid and returns all books
- Search executes on form submit (Enter key or Search button click)
- The query field is `type="search"` (`data-test="search-input"`), so the browser’s native (x) clears the typed text the same way the Books title filter does. There is no separate Clear button. The (x) only clears the field; apply it with Search or Enter. Filter chips stay until toggled off individually.
- **Open in Titles** (librarians only) is on its own line below the search controls (`outline` variant, default `md` size, `data-test="open-in-books"`). It is an `<a href>` (Button `to=`) so right-click / Ctrl-click / middle-click can open Books in a new tab.

#### 2. Filter Chips

Discovery chips only (availability + type). Cataloger chips stay on the Books page. Clicking a chip immediately updates the URL and triggers a search. Genre chips write `labels=` the same way.

| Chip | `data-test` |
|------|-------------|
| YDL / EMU / ACLA Audio, Book, Ebook, Without Audio, Without Book, Without Ebook | `filter-has-ydl-*`, `filter-without-ydl-*`, and the same for `emu` and `acla` |
| Library data older than (YDL, EMU, ACLA, WCC, or MSU) plus a days field, default 90 | `filter-library-checked-older`, `filter-library-checked-older-days` |
| Library lookup error (YDL, EMU, ACLA, WCC, or MSU) | `filter-library-lookup-error` |
| Status (In-library, Electronic resource, Without LOC, Lost, Withdrawn, On Order, Requested) | `status-filter-<key>` |
| Has free online text | `filter-free-text` |
| Has free online audio | `filter-audio` |
| Genres | `label-filter-<genre>` |
| No genres (librarians only) | `filter-without-genres` |

Note: When any filter chip, label, library-data age, or library lookup error is active, the author list shows only authors who have at least one book in the filtered book result set — not authors matching the search string by name. The age filter matches a title whose chosen library was last checked more than that many days ago, including a not-held or error result, and a title that has never been checked for that library. The lookup-error filter matches a stored message that starts with `Error:` for the chosen library. Not-held and not-ready messages stay out. The two filters AND. A blank query with either library selected still searches. Open in Titles keeps the library, the days, and the lookup-error library.

#### 3. Results Display

**Books Section**:
- Table showing matching books with a Cover thumbnail (same `CoverThumbnail` as the Books table: 70px, `firstPhotoId` / `firstPhotoChecksum`, placeholder dash when no photo) plus Title, `by` and the author name, and a third line for reading difficulty (`data-test="book-result-reading-difficulty-{id}"`). The difficulty line uses the book editor wording, such as `Demanding — serious study; guide recommended`. A blank value shows `Unset — not yet reviewed`. A blank author omits the word `by`.
- Year, publisher, and branch sit under the difficulty line (`data-test="book-result-meta-{id}"`) and are hidden on phone widths (`hidden sm:flex`). LOC number stays visible on all sizes.
- Cover links open `/photos/{id}` in a new tab (`data-test="book-result-cover-{id}"`)
- Book count and pagination controls
- "No books found" message when empty

**Authors Section**:
- Table showing matching authors with a photo thumbnail (same cover component as books; `data-test="author-result-cover-{id}"`) plus Name, Brief biography, Birth/death dates, Book count
- Author count and pagination controls
- "No authors found" message when empty

#### 4. Empty State

- Displayed when no query has been entered and no filter chip is active
- Search button click (or filter chip click) triggers first search

#### 5. Clear Button

Visible when `hasSearched || hasFilters`. Resets all state: clears input, deactivates all filter chips, clears URL params. Uses the same default `md` button size as Books. On phones it sits below the input+Search row rather than shrinking the text field.

### React Query Integration

**API Function**: `frontend/src/api/search.ts`

```typescript
export type SearchFilters = BookChipFilters

export const useSearch = (
  query: string,
  bookPage: number,
  authorPage: number,
  size: number,
  filters: SearchFilters,
  enabled: boolean,
  selectedLabels?: string[],
  selectedDifficulties?: string[],
  favoriteLists?: string[],
  selectedStatuses?: string[],
)
```

**Query Key**: `['search', query, bookPage, authorPage, size, filters, labels, difficulties, favoriteLists, statuses]` — cache is keyed by all filter values

## Security

- **Public Access**: `/api/search` endpoint has `@PreAuthorize("permitAll()")`
- **No Authentication Required**: Anyone can search the catalog
- **Read-Only**: Search endpoint is a read-only operation with no side effects
- **Action-Based Security**: Actions in search results mirror those on the Books and Authors pages; role is determined via `useIsLibrarian()` hook
  - **View, author link, see-books link, free text / Grokipedia links** - Available to all users (public)
  - **Edit, LOC Lookup, Clone, Delete** - Librarian only

## Testing

### Backend Tests

**SearchServiceTest.java** - Service layer unit tests
- `searchWithResultsFound()` - Basic search returns matching results
- `searchWithNoResults()` - Empty results when nothing matches
- `searchEmptyQueryReturnsAllBooks()` - Empty query returns everything
- `searchWithInLibraryFilterPassesTrueToRepository()` - filterInLibrary flag forwarded; author query uses EXISTS-based method
- `searchWithElectronicFilterPassesTrueToRepository()` - filterElectronic flag forwarded; author query uses EXISTS-based method
- `searchWithFreeTextFilterPassesTrueToRepository()` - filterFreeText flag forwarded; author query uses EXISTS-based method
- `searchWithAudioFilterPassesTrueToRepository()` - filterAudio flag forwarded; author query uses EXISTS-based method
- `searchWithMultipleFiltersPassesAllTrueToRepository()` - multiple flags forwarded correctly
- `searchWithFilterActive_authorsAreFromFilteredBooks_notNameSearch()` - verifies that when a filter is active, authors from the filtered book set are returned even if their name doesn't match the query

**SearchControllerTest.java** - Controller integration tests
- Tests HTTP endpoint behavior with all four filter boolean params
- Mocks SearchService for isolation
- Verifies HTTP status codes and response structure
- `testSearch_WithInLibraryFilter()`, `testSearch_WithElectronicFilter()`, etc.
- `testSearch_DefaultFiltersAreFalse()` - no filter params → all booleans default to false

### UI Tests

**Location**: `src/test/java/com/muczynski/library/ui/SearchUITest.java`

Playwright UI test coverage:
- `testSearchPageLayout()` - Search form displays correctly; all four filter chips present; button enabled
- `testSearchForBooks()` - Search returns book results
- `testSearchForAuthors()` - Search returns author results
- `testSearchForBooksAndAuthors()` - Search returns both types
- `testNoResultsFound()` - No results message displayed
- `testClearSearch()` - Query field is `type="search"` (native (x)); no Clear button
- `testSearchButtonAlwaysEnabled()` - Button enabled with empty, filled, or cleared input
- `testBlankSearchReturnsResults()` - Clicking search with empty input returns all books
- `testBookResultDetails()` - Book details displayed correctly, including reading difficulty and year/publisher/branch on desktop
- `testBookResultHidesYearPublisherBranchOnPhone()` - Phone results keep title, author, and difficulty but hide year, publisher, and branch
- `testBookResultsShowCoverThumbnails()` - Book results with photos show the same cover thumbnail as the Books table
- `testBookResultsShowCoverPlaceholderWhenNoPhoto()` - Books without photos show a dash placeholder
- `testAuthorResultsShowPhotoThumbnails()` - Author results with photos show a thumbnail
- `testAuthorResultDetails()` - Author details displayed correctly
- `testSearchUpdatesUrl()` - Search updates URL with `?q=` parameter
- `testSearchFromUrlParameter()` - URL with `?q=` loads search results
- `testClearSearchUpdatesUrl()` - Search after clearing the query field applies the empty query
- `testViewBookNavigatesToPage()` - View navigates to `/books/{id}`
- `testViewAuthorNavigatesToPage()` - View navigates to `/authors/{id}`
- `testFilterChipsVisible()` - Discovery chips plus Status section visible
- `testInLibraryFilterChipUpdatesUrl()` - Clicking In-library sets `status=in-library` in URL and returns books
- `testInLibraryAndElectronicStatusChipsOrTogether()` - In-library and electronic-resource OR together
- `testAudioFilterReturnsLibriVoxBooks()` - Audio filter returns only LibriVox book
- `testFreeTextFilterReturnsOnlineTextBooks()` - Free-text filter returns 2 books with URLs
- `testFilterChipStateRestoredFromUrl()` - Navigating with filter params shows active chips
- `testClearRemovesFilterChips()` - Clearing the query field does not remove filter params from URL

## Performance Considerations

1. **Database Indexes**: Ensure indexes on `book.title` and `author.name` for fast searching
2. **Pagination**: Limits result size to prevent large data transfers
3. **Query Caching**: TanStack Query reduces redundant API calls keyed by query + page + filters
4. **Case-Insensitive Search**: Uses JPQL LOWER() for database-portable case folding

## Limitations

- **Search Fields**: Only searches title and name fields (NOT publisher, NOT description, NOT other metadata)
- **No Advanced Search**: No boolean operators (AND/OR), no phrase matching, no wildcards
- **No Fuzzy Matching**: Exact substring matching only (no typo tolerance)
- **No Full-Text Search**: Not using PostgreSQL full-text search capabilities
- **Single Query**: Books and authors searched with same query (can't search different terms)
- **Contradictory Filters**: Combining mutually exclusive AND chips (e.g., With Grokipedia + Without Grokipedia) yields zero results. Status chips OR together, so In-library + Without LOC is the union of those sets.

## Future Enhancements (Not Implemented)

- ❌ **Publisher Search**: Searching books by publisher name
- ❌ **Advanced Search**: Boolean operators, phrase matching
- ❌ **Fuzzy Search**: Typo tolerance and similarity matching
- ❌ **Full-Text Search**: PostgreSQL `tsvector` for better relevance ranking
- ❌ **Search Suggestions**: Autocomplete based on popular searches
- ❌ **Search History**: User search history and recent searches
- ✅ **Filter AND Logic**: All active filters must be satisfied simultaneously (implemented)

## CRUD Operations in Search Results

### Actions Column

Each search result includes an actions area on the right side that mirrors the actions available on the Books and Authors pages, controlled by the user's role.

#### Book Results

Actions are arranged in up to three rows (rows omitted when empty):

**Row 1 — URL links** (shown only when present; all users)
- **Free text links** (open-book icon, green) — one per URL in `freeTextUrl`; opens in new tab; `data-test="book-result-free-text-{id}-{index}"`
- **Grokipedia** (🅶, orange) — links to `grokipediaUrl`; `data-test="book-result-grokipedia-{id}"`

Author line — Grokipedia (🅶, orange) next to the author name when `authorGrokipediaUrl` is a valid URL; `data-test="book-result-author-grokipedia-{id}"`

**Row 2 — Navigation** (all users)
- **View** (eye icon, gray) — navigates to `/books/{id}`; `data-test="book-result-view-{id}"`
- **Author** (👤, teal) — shown when `authorId` present; links to author edit page for librarians, view page for regular users; `data-test="book-result-author-{id}"`
- **LOC Lookup** (🗃️, purple) — librarian only; triggers LOC call number lookup and opens `LocLookupResultsModal`; `data-test="book-result-lookup-loc-{id}"`

**Row 3 — Librarian actions** (librarian only)
- **Clone** (copy icon, green) — clones the book via `useCloneBook`; `data-test="book-result-clone-{id}"`
- **Edit** (pencil icon, blue) — navigates to `/books/{id}/edit`; `data-test="book-result-edit-{id}"`
- **Delete** (trash icon, red) — opens `ConfirmDialog` then deletes via `useDeleteBook`; `data-test="book-result-delete-{id}"`

#### Author Results

Actions are displayed in a single row:

**All users**
- **View** (eye icon, gray) — navigates to `/authors/{id}`; `data-test="author-result-view-{id}"`
- **Grokipedia** (🅶, orange) — shown when `grokipediaUrl` present; `data-test="author-result-grokipedia-{id}"`
- **See Books** (📚, teal) — navigates to `/authors/{id}`; `data-test="author-result-see-books-{id}"`

**Librarian only**
- **Edit** (pencil icon, blue) — navigates to `/authors/{id}/edit`; `data-test="author-result-edit-{id}"`
- **Delete** (trash icon, red) — opens `ConfirmDialog` then deletes via `useDeleteAuthor`; `data-test="author-result-delete-{id}"`

## Related Documentation

- **API Endpoints**: See `endpoints/` for complete endpoint documentation
- **CLAUDE.md**: Main project overview and architecture
- **feature-design-frontend.md**: React architecture and URL-based CRUD pattern
