# Favorites Feature Design

## Overview
Logged-in patrons and librarians can mark books and authors as favorites using a star icon. Favorites are stored per user as named lists. Guests do not see the star.

## Star UI
- **Not a favorite** (no lists selected): black outline star (`PiStar`, `w-5 h-5`)
- **Favorite** (one or more lists): red filled star (`PiStarFill`, `w-6 h-6`)
- Clicking the star opens a modal. There is no Cancel/Save; the modal closes with the header **(X)** (`data-test="modal-close"`). Checkbox changes persist immediately.
- The modal checkbox list is derived from the already-loaded `GET /api/favorites/summary` payload. It does **not** wait on `GET /api/favorites/item`.

Stars appear for authenticated users on:
- Book and author view pages (next to the title/name)
- Books table, Authors table, and an author’s book list
- Search result rows for books and authors

`data-test`: `favorite-star-book-{id}`, `favorite-star-author-{id}`

## Lists
Built-in patron lists:
- Have Read
- Want to Read
- Want to Recommend

Librarian-only lists (in addition to the patron lists):
- Needs Review
- Need to Locate

**Add Favorite List** creates a custom list name for that user. The new list is added to the checkbox list and **automatically checked**, then saved immediately.

This version does not delete or rename lists. Unchecking a list removes the item from it. A custom name remains in the user’s available lists while they still have memberships on it.

## Data model
Runtime storage uses **book ID** or **author ID** plus **user ID** and **list name**. Exactly one of book or author is set.

`favorites` indexes:
- `user_id`, `book_id`, `author_id`, `list_name`
- composite `(user_id, book_id)` and `(user_id, author_id)` for per-item list lookups

Summary and item reads use ID/list-name projections (or `existsById`) so they do not load Book/Author entities.

JSON export/import uses natural keys:
- `username`
- `listName`
- book favorites: `bookTitle` + `bookAuthorName`
- author favorites: `authorName`

## API
- `GET /api/favorites/summary` — current user’s favorited book/author IDs, per-list memberships, and `availableLists` (built-in for the caller’s role plus custom names)
- `GET /api/favorites/item?itemType=BOOK|AUTHOR&itemId=` — selected lists and available lists (kept for API clients; the star editor uses summary)
- `PUT /api/favorites/item` — replace selected lists for that item (immediate)
- `GET /api/import/favorite-stats` — librarian; global counts per list name, books and authors separate, sorted by total descending

Authentication: summary/item require login. Stats require `LIBRARIAN`.

## Filters
Logged-in users see a **Favorites** chip row on Search, Books, and Authors. Each chip is `{count} {list name}`. Only lists with a count greater than zero for that page appear (a selected empty list still shows so it can be turned off).

- **Search** count = books + authors in that list. Filter applies to both result lists.
- **Books** count/filter = books only.
- **Authors** count/filter = authors only.
- Multiple favorite-list chips **OR** together.
- Favorite lists **AND** with the other filters on the page.
- Search **Open in Titles** copies selected favorite lists onto `/books?favoriteLists=`.
- List names are one comma-separated `favoriteLists` value. A name that contains a comma, or that starts with `~`, is written as `~` plus a percent-encoded name so the comma stays inside that name. `Have Read,Saints` stays plain.

## Data Management
The top-of-page database statistics include **Favorites**, a raw count of favorite-list membership rows, after Loans and before Prices.

**Favorites Statistics** shows each list name with book count and author count, highest total first.
