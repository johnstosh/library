# Import/Export System Design

## Overview
The application supports importing and exporting library data for backup, migration, and data management.

## JSON Database Import/Export

### Endpoints
- `GET /api/import/json` - Export database to JSON
- `POST /api/import/json` - Import database from JSON
- `GET /api/import/stats` - Get database statistics (total counts)
- **Authentication**: Librarian only

### What's Included
The JSON export includes:
- Branches
- Authors
- Users (including hashed passwords)
- Books
- Loans
- **Favorites** (per-user list names, referenced by book title+author or author name)
- **Prices** (AbeBooks listings: book title+author, cover including library binding, price, shipping, condition, date, URL)
- Book `binding` (`HARDCOVER`, `SOFTCOVER`, `LIBRARY_BINDING`, `OTHER`, `UNKNOWN`; missing on legacy JSON imports as `UNKNOWN`)
- Book `readingDifficulty` and `desireToPurchase`. Export writes both. Import stores them on create and on an existing title when the JSON includes them. A missing field leaves the stored value unchanged.
- Rejected matches: author `invalidGrokipediaUrls`; book `invalidGrokipediaUrls`, `invalidFreeTextUrls`, `invalidFreeAudioUrls`, and `invalidHoldings` (`library` is `YDL`, `EMU`, `ACLA`, `WCC`, or `MSU`, plus `recordKey`, optional `url`, `reason`, `date`, `by`). Export omits a list when it is empty. Import of a missing field leaves the stored list unchanged. A present list, including `[]`, replaces it. Imported `by` and `date` are kept.
- **Photo metadata** (permanent IDs, captions, ordering, export status)

### What's NOT Included
- **Photo binary data** (actual image bytes) - too large for JSON export
- **How to backup photo images**: Use the separate Photo Export feature (Google Photos sync) to backup/restore photo binary data
- **Complete backup workflow**:
  1. Export JSON for metadata (libraries, authors, books, users, loans, photo metadata)
  2. Export photos to Google Photos using `/api/photo-export/export-all` (creates cloud backup with permanent IDs)
  3. To restore: Import JSON first, then import photos from Google Photos using `/api/photo-export/import-all`

### Photo Metadata in Export
Photo metadata is now included in JSON export for complete backup:
- `permanentId` - Google Photos permanent ID for reconnecting to cloud storage
- `contentType` - MIME type (image/jpeg, image/png, etc.)
- `caption` - User-provided caption
- `photoOrder` - Position in photo list
- `imageChecksum` - SHA-256 hash for photo identification/matching
- `exportStatus` - Status of Google Photos export
- `exportedAt` - Timestamp when photo was backed up
- `bookTitle` / `bookAuthorName` - Reference to associated book
- `authorName` - Reference to associated author (for author-only photos)

### Database Statistics Display
The Data Management page displays real-time database statistics showing:
- **Branches** - Total number of library branches
- **Titles** - Total number of titles in the catalog
- **Literature** - Titles whose type is literature, including a missing type
- **Music** - Titles whose type is music
- **Art** - Titles whose type is art
- **Authors** - Total number of authors
- **Users** - Total number of user accounts
- **Loans** - Total number of loan records
- **Favorites** - Total number of favorite-list membership rows
- **Prices** - Unique books with at least one usable AbeBooks listing (failed lookups and duplicate covers for the same book are not extra counts)

These statistics are fetched from the `/api/import/stats` endpoint which returns actual database counts (not cached/paginated data from the frontend). The statistics are displayed in a grid format below the "Database Export/Import" header, providing a quick overview of the database contents before export. The same counts are used in the export filename.

Literature and music each have their own section immediately above Titles by Genre, in the same card layout as that section. A title stored as `Latin, English` counts once toward Latin and once toward English. Languages are alphabetical. A blank language is shown as Unset and sorts with that word. Every section on the page uses the same green header bar.

### Titles Availability (Data Management)

The Data Management page (`/data-management`) includes a **Titles Availability** section with named counts from `GET /api/import/availability-stats`.

- **Layout**: Availability chips are a **single column on phone** (`grid-cols-1`) so labels such as "In-library materials" can be read in full. Labels wrap (no `truncate`). From `sm` the grid uses 2 columns, and from `md` it uses 3.
- **In-library materials** (`hasCallNumber`): books with a non-blank LOC call number, **excluding** status `WITHDRAWN` and `REQUESTED`. Other statuses with a call number (ACTIVE, LOST, ON_ORDER) are counted.

**API Response (DatabaseStatsDto)**:
```json
{
  "branchCount": 5,
  "bookCount": 300,
  "authorCount": 150,
  "userCount": 25,
  "loanCount": 50,
  "favoriteCount": 18,
  "priceCount": 12,
  "literatureCount": 280,
  "musicCount": 15,
  "artCount": 5,
  "literatureByLanguage": [{ "language": "English", "count": 278 }, { "language": "Latin", "count": 4 }],
  "musicByLanguage": [{ "language": "English", "count": 2 }, { "language": "Latin", "count": 12 }, { "language": "", "count": 3 }]
}
```

### Export Format
- DTO: `ImportRequestDto`
- Contains collections of each entity type
- **Reference-based format**: Entities reference other entities by natural keys instead of embedding full objects
  - Books: Use `authorName` (string) instead of embedded author object
  - Loans: Use `bookTitle`, `bookAuthorName`, `username` instead of embedded book/user objects
  - Photos: Use `imageChecksum` (SHA-256) for photo identification
- **Filename Format**: `{date}-{library-name}-{book-count}-books-{author-count}-authors-{user-count}-users-{loan-count}-loans-{photo-count}-photos.json`
  - Example: `2025-12-29-st-martin-de-porres-125-titles-47-authors-12-users-18-loans-42-photos.json`
  - Library name is sanitized (lowercase, special chars replaced with hyphens)
  - Photo count represents the total photo records in the database (photo-metadata, not binary data which is stored in Google Photos)

### Null/Empty String Handling
- **Export**: Empty strings are converted to null, and null fields are omitted from JSON
  - Uses `@JsonInclude(JsonInclude.Include.NON_EMPTY)` on all DTOs
  - Produces cleaner, smaller JSON without `":null"` or `":""` fields
- **Import**: Null values are converted back to empty strings for fields that require it
  - User fields like `xaiApiKey`, `googleApiKey`, `googlePhotosApiKey`, etc. are initialized to empty strings if null
  - `useXaiApiKey` and `useGoogleApiKey` are always exported, including false, so a round trip keeps the selected provider

### Book-Specific Fields
- **`electronicResource`**: Only present in JSON when `true`; absence means `false` (the default).
  This keeps the export compact since most books are not electronic resources.
- **`tagsList`**: Exported only when non-empty (list of strings such as `["theology", "fiction"]`).
  When absent from JSON (old exports), existing tags on the target book are preserved during import.

### Excluded from Export
- **`lastModified` fields**: Not exported because they are automatically updated during import
  - Both Book and Author entities have `@PreUpdate` hooks that set `lastModified`
  - Exporting these fields would be misleading since they change on import

### User Field Ordering
- **`userIdentifier`** appears at the end of each user object in JSON export
  - Uses `@JsonPropertyOrder` annotation to ensure consistent ordering
  - Makes JSON more readable with identifying info (username) first

### New vs Old Format
The export format changed to use lightweight references instead of embedded objects:

**New Format (Current - Export Only):**
```json
{
  "books": [{
    "title": "Book Title",
    "alternateTitles": ["On Loving God"],
    "authorName": "Author Name",
    "libraryName": "Library Name",
    "electronicResource": true,
    "tagsList": ["theology", "fiction"]
  }],
  "loans": [{
    "bookTitle": "Book Title",
    "bookAuthorName": "Author Name",
    "username": "johndoe",
    "loanDate": "2025-01-01"
  }]
}
```

**Old Format (Deprecated - Import Only):**
```json
{
  "books": [{
    "title": "Book Title",
    "author": {"name": "Author Name", "dateOfBirth": "..."},
    "libraryName": "Library Name"
  }],
  "loans": [{
    "book": {"title": "Book Title", "author": {"name": "Author Name"}},
    "user": {"username": "johndoe", "authorities": ["USER"]},
    "loanDate": "2025-01-01"
  }]
}
```

**Backward Compatibility:**
- **Import**: Supports BOTH old format (embedded objects) and new format (references)
- **Export**: Only exports new format (references)

### Import Behavior
- **Merges** data with existing records (doesn't delete existing data)
- **Format detection**: Automatically detects and handles both old and new formats
  - For books: Checks `authorName` first, falls back to `author.name`
  - For loans: Checks reference fields first (`bookTitle`, `username`), falls back to embedded objects
  - For photos: Matches by `imageChecksum` (SHA-256) first, then `permanentId`, then book/author + photoOrder
- Matches entities by natural keys:
  - Branches: by name
  - Authors: by name. On an existing author, a missing or null field stays as stored, including `alternateNames`. A value present in the payload replaces that field. An empty `alternateNames` list clears the stored list.
  - Books: by title (not title+author; aligns with uk_book_title). Export writes `alternateTitles` and omits it when the list is empty. Import accepts that list and the legacy string `alternateTitle`, and combines them. A missing field, null, or an empty list clears the stored titles. A JSON string in `alternateTitles`, or an array in `alternateTitle`, is rejected. Export always writes `itemType` (`music`, `literature`, or `art`). A missing `itemType` on import leaves the stored value, or `literature` when the row has none. `language` is a free-form string. Export omits it when blank. A missing `language` on import leaves the stored value. `additionalAuthors` and the music lists (`liturgicalSeason`, `feastDay`, `massPart`, `chantModeMeter`, `metricalIndex`, `tuneCopyrightStatus`, `lyricsCopyrightStatus`, `scoreFormatsAndNotation`, `satb`) are omitted when empty. A missing list leaves the stored list. An empty list clears it. `ecclesiasticalApprovals` is a list of imprimi potest, nihil obstat, imprimatur, concordat, and permissu superiorum records (`type`, `authorityName`, `authorityTitle`, `jurisdiction`, `date` as YYYY or YYYY-MM-DD, `editionNote`). It is omitted when empty. A missing list leaves the stored list. An empty list clears it. Score PDFs, images, and recordings stay in `freeTextUrl`. Lyrics and history stay in `detailedDescription`. Other titles stay in `alternateTitles`. Related pieces stay in `relatedWorks`. `incipit` is the first sentence of the first chapter (shown as First Line). Skip an editor's preface, a table of contents, epigraphs, and an introduction. Do not skip a prologue. `explicit` is the last line of the last chapter (shown as Last Line). `firstLineLocation` records where the first line was taken from when it is not the opening of Chapter 1. All three keep the original spelling, capitalization, and punctuation. Export omits each when blank. Import writes each field, so a missing value clears it.
  - Users: by username
  - Loans: by book ID + user ID + loan date
  - Photos: by imageChecksum, permanentId, or book/author + photoOrder
- Handles missing references gracefully
- Logs warnings for unresolved references

### Implementation
- `ImportService.exportData()` - Creates export DTO (includes photo metadata)
- `ImportService.importData()` - Processes import DTO
- Photo metadata exported via `PhotoMetadataProjection` (excludes binary data for performance)

## Photo Export (Google Photos Sync System)

### Endpoints
- `/api/photo-export/**` - Google Photos sync endpoints
- **Authentication**: Mostly librarian-only (some endpoints currently public ⚠️ security issue)
- See `endpoints.md` for complete endpoint documentation

### Purpose
- **Cloud sync system** for bidirectional photo synchronization with Google Photos
- **NOT a local ZIP download system** - syncs with Google Photos cloud storage
- Photos contain large binary data that cannot be included in JSON export
- Allows incremental photo sync without exporting entire database
- **Batch processing** for improved performance:
  - Export: Processes up to 50 photos per batch (Google Photos API limit)
  - Import: Processes up to 20 photos per batch
  - Significantly faster than one-at-a-time processing

### Key Features
1. **Upload to Google Photos** (`export-all`, `export/{id}`)
   - **Batch export** (`export-all`): Processes photos in batches of up to 50
     - Uploads all photos in batch
     - Creates all media items in single Google Photos API request
     - Tracks success/failure for each photo individually
   - **Single export** (`export/{id}`): Exports individual photo
   - Stores permanent ID for each photo
   - Enables cloud backup of photo binary data

2. **Download from Google Photos** (`import-all`, `import/{id}`)
   - **Batch import** (`import-all`): Processes photos in batches of 20
     - Downloads multiple photos concurrently
     - Reduces total import time significantly
     - Tracks success/failure for each photo individually
   - **Single import** (`import/{id}`): Imports individual photo
   - Fetches photos from Google Photos using permanent IDs
   - Updates local database with downloaded photo bytes
   - Enables restore from cloud backup

3. **Sync Management** (`verify/{id}`, `unlink/{id}`)
   - Verify photo existence in Google Photos
   - Unlink photos to prepare for re-upload
   - Troubleshoot sync issues

4. **Status Tracking** (`stats`, `photos`)
   - View photo sync statistics
   - Identify photos needing backup
   - Monitor sync progress

### Implementation Details
- **No ZIP download endpoint** - photos are synced to/from Google Photos, not packaged as ZIP
- **Permanent IDs**: Photos store Google Photos permanent IDs for cloud linking
- **Bidirectional sync**: Can upload (export) and download (import)
- **Per-photo operations**: Can sync individual photos or all photos in bulk
- **Status tracking**: Photo entity tracks sync status with permanent ID field

### Google Photos API Fallback
When fetching a photo from Google Photos for import, the system uses a fallback strategy:
1. **Primary**: `GET /v1/mediaItems/{id}` - Single-item endpoint
2. **Fallback**: `POST /v1/mediaItems:batchGet` - Batch endpoint (if primary returns 404)

This fallback is necessary because sometimes the single-item endpoint returns 404 while the batch endpoint succeeds. This can happen when:
- The photo was uploaded with a different OAuth client
- The photo's permissions differ between access methods
- Google Photos API inconsistencies

The `GooglePhotosLibraryClient.getMediaItem()` method automatically handles this fallback internally.

### React UI (Photo Import/Export Status Section)
The Data Management page includes a "Photo Import/Export Status" section with:

**Statistics Cards** (6-column grid):
- Total Photos - total count
- Exported - photos uploaded to Google Photos (green)
- Imported - photos downloaded from Google Photos (blue)
- Pending Export - photos with local data but no permanentId, excluding FAILED (yellow)
- Pending Import - photos with permanentId but no local data, excluding FAILED (gray)
- Failed - photos with FAILED export status (red)

**Status Derivation Logic**:
The photo status displayed in the list is derived from actual data to ensure it matches the statistics counts exactly:
1. **FAILED** - if `exportStatus == FAILED` (preserves failure for troubleshooting)
2. **IN_PROGRESS** - if `exportStatus == IN_PROGRESS` (preserves in-progress state)
3. **COMPLETED** - if photo has both `permanentId` AND `imageChecksum` (fully synced)
4. **PENDING_IMPORT** - if photo has `permanentId` but no `imageChecksum` (needs download from Google Photos)
5. **PENDING** - if photo has `imageChecksum` but no `permanentId` (has image, needs export to Google Photos)
6. **NO_IMAGE** - if photo has neither `imageChecksum` nor `permanentId` (no data to export)

**Note on Counting**: Pending Export and Pending Import counts exclude FAILED photos to prevent double-counting. A failed photo is counted in "Failed" only, not in both "Failed" and its pending category.

**Action Buttons**:
- **Export All Pending Photos** - batch upload pending photos to Google Photos
- **Import All Pending Photos** - batch download photos from Google Photos
- **Refresh Status** - reload statistics and photo list

**Photo Details Table** with columns:
- Photo thumbnail (loads sequentially to avoid overwhelming server with concurrent requests)
- Title/Author (book title + author OR author name)
- Status badge (Completed/Failed/In Progress/Pending Import/Pending/No Image)
- Exported At timestamp
- Permanent ID (truncated with tooltip)
- Actions per photo:
  - **Paste Image** (always available) - paste an image from clipboard (Ctrl+V) to update photo
  - Export (if hasImage && !permanentId)
  - Import (if permanentId && !hasImage)
  - View in Google Photos (if permanentId)
  - Verify (if permanentId)
  - Unlink (if permanentId)
  - Delete

**Paste Image Feature**:
- Click the upload icon (↑) button in the Actions column to enter paste mode
- A blue notification banner appears with instructions
- Press Ctrl+V (or Cmd+V on Mac) to paste an image from clipboard
- The image is automatically uploaded to replace/update the photo
- Click "Cancel" in the notification banner to exit paste mode
- Uses the `/api/photos/{id}/crop` endpoint to update the photo image

**Status Messages and Notifications**:
- Success/error messages appear in a **floating box at the top of the window**
- Messages remain visible while scrolling through the photo table
- Error messages include detailed information (e.g., "Failed to import photo #42: Photo not found in Google Photos")
- Messages use position: fixed with z-50 to stay above page content
- Shadow styling provides clear visual separation from content below

**Data-test Attributes**:
- `photo-export-section` - main section wrapper
- `photos-header` - section title
- `export-all-photos-btn`, `import-all-photos-btn`, `refresh-photos-btn`
- `export-stats` - statistics grid
- `stats-total`, `stats-exported`, `stats-imported`, `stats-pending-export`, `stats-pending-import`, `stats-failed`
- `photos-table`, `photos-table-body`
- `paste-photo-{id}` - paste image button for specific photo

## LOC Bulk Lookup Import/Export

### Purpose
- Import/export LOC call number lookup results
- Allows batch processing of books for LOC lookup
- Shares lookup results between instances

### Functionality
- Export books with/without LOC numbers
- Import LOC numbers from external source
- Bulk update books with LOC call numbers

## Books from Google Photos Feed

### Endpoint
- `/api/books-from-feed/**` - Import books from Google Photos
- **Authentication**: Librarian only

### Purpose
- Import books directly from Google Photos feed
- Automatically associates photos with imported books
- Streamlines book cataloging workflow

### Process
1. Fetch photos from Google Photos feed
2. Extract book information (title, author) from photo metadata or AI
   - **All photos** for a book are analyzed by AI (not just the first photo)
   - This provides more comprehensive information from cover, spine, back cover, table of contents, etc.
3. Create book records
4. Associate photos with books
5. Download and store photos locally

## Data Integrity

### Foreign Key Handling
- Import resolves references by natural keys
- Missing references logged as warnings
- Import continues even if some references can't be resolved

### Duplicate Prevention
- Import uses "find or create" pattern
- Existing entities matched by natural keys
- Updates existing entities rather than creating duplicates

### Error Messages
- **Frontend**: Shows specific error messages from backend when import fails
  - Changed from generic "Failed to import JSON data. Please check the file format and try again."
  - Now shows: "Failed to import JSON data: {specific error from backend}"
  - Examples: "Author not found for book: The Red Dog Runs - Unknown Author"
  - Helps users identify and fix issues in their import files

## Testing

### Integration Test
- `ImportExportRoundTripTest.java` - Comprehensive export/import round-trip test
  - Creates 20 authors with all fields populated
  - Creates 20 books with all fields populated
  - Creates 20 users with all fields populated
  - Creates 20 loans (half with return dates)
  - Creates photos for half the books and authors
  - Verifies export contains all data
  - Verifies re-import doesn't create duplicates (merge behavior)
  - Verifies null/empty string handling
  - Verifies userIdentifier ordering in JSON

## Photo ZIP Export/Import

### Endpoints
- `GET /api/photo-export/zip-parts` - Compute how the collection splits into ZIP parts (returns list of `PhotoZipPartDto`)
- `GET /api/photo-export/zip/{partNumber}` - Stream one alphabetic ZIP part (1-based)
- `GET /api/photo-export` - Legacy: stream all photos as a single ZIP (no size limit)
- `PUT /api/photos/import-zip-chunk` - Import photos from a ZIP file, one chunk at a time
- **Authentication**: Librarian only

### Multi-Part ZIP Splitting
Because the full photo collection exceeds 400 MB, the backend splits photos into alphabetically-bounded parts:

**Algorithm** (`PhotoExportService.computeZipPartsFromSortData`):
1. Each photo's sort key is derived from its associated name — book title (preferred), author name, or loan's book title — after stripping leading articles ("The ", "An ", "A ").  Digits and symbols all group under `'0'` (displayed as "0-9").
2. Assumes **1 MB per photo**. Number of parts = `ceil(totalPhotos × 1 MB / 400 MB)`.
3. Target photos per part = `ceil(totalPhotos / numParts)` (even split; last part is smaller).
4. Letters are assigned to parts greedily in sorted order (`0 < A < B … < Z`) until the target count is reached, then the next part begins.

**Current production split** (836 photos → 3 parts):
- Part 1: `0-9, A-H` (~316 photos, ~316 MB)
- Part 2: `I-R` (~291 photos, ~291 MB)
- Part 3: `S-Y` (~229 photos, ~229 MB)

The split recalculates dynamically each time `/zip-parts` is called, so it adjusts automatically as the collection grows.

### ZIP Filename Format
**Partitioned downloads:**
`{date}-library-photos-{branch}-part{N}of{M}-{partCount}-of-{totalCount}-photos-{range}.zip`
Example: `2026-05-09-library-photos-muczynski-part1of3-316-of-836-photos-0-9-a-h.zip`

**Legacy all-in-one download:**
`{date}-library-photos-{branch}-{count}-photos.zip`

**Within the ZIP**, photo filenames use the complete entity name:
- `book-{Book Title}[-{n}].{ext}`
- `author-{Author Name}[-{n}].{ext}`
- `loan-{Book Title}-{Username}[-{n}].{ext}`

Invalid filename characters (`/\:*?"<>|`) are replaced with dashes.

### ZIP Export Behavior
- Only exports photos that have local image data (`imageChecksum IS NOT NULL`)
- Photos that only have `permanentId` (uploaded to Google Photos) but no local image need to be imported first
- To export all photos: first use "Import All" to download from Google Photos, then export ZIP
- Logs show how many photos have local data vs. how many need import

### ZIP Import with Merge/Deduplication
The photo ZIP import uses merge behavior based on checksum and photo order:
- **Match by entity**: Find book/author by name (case-insensitive partial match)
- **Match by order**: The `-{n}` suffix indicates photo position (1-based in filename, 0-based internally)
- **Deduplication by checksum**: SHA-256 hash of image bytes

**Merge logic for each photo:**
1. If photo exists at same order with **same checksum** → Skip (duplicate)
2. If photo exists at same order with **different checksum** → Replace existing
3. If no photo exists at that order → Add new photo

This allows re-importing a ZIP without creating duplicates, and updating changed photos.

### Chunked Upload Error Handling
The chunked ZIP import (`PUT /api/photos/import-zip-chunk`) preserves accumulated stats when errors occur:

- **Background thread failure**: If the ZIP processing thread fails (OOM, timeout, etc.), the response includes `errorMessage` alongside the accumulated stats (`totalProcessedSoFar`, `totalSuccessSoFar`, etc.) and `complete=true`. This allows the frontend to display partial results.
- **Trailing chunks after cleanup**: If a chunk arrives after the upload session was cleaned up (`chunkIndex > 0` with no active state), a graceful response with `complete=true` and `errorMessage` is returned instead of a 500 error.
- **`ChunkUploadResultDto.errorMessage`**: When non-null, indicates the upload ended due to an error. The response still contains valid stats for all photos processed before the failure.

### Chunked Upload Lifecycle
Upload state is **not** automatically removed on completion or error. The frontend is responsible for cleanup:

1. Upload chunks via `PUT /api/photos/import-zip-chunk`
2. Read the final response with stats (state remains available for re-reads)
3. Call `DELETE /api/photos/import-zip-chunk/{uploadId}` to release server-side state
4. The scheduled `cleanupStaleUploads` task removes any sessions older than 30 minutes as a safety net

## Related Files
- `ImportService.java` - Core import/export logic
- `ImportController.java` - REST API
- `ImportRequestDto.java` - JSON structure
- `PhotoExportService.java` - Photo export functionality
- `PhotoZipImportService.java` - Photo ZIP import with merge support
- `BooksFromFeedController.java` - Google Photos feed import
- `RandomBook.java`, `RandomAuthor.java`, `RandomUser.java`, `RandomPhoto.java` - Test data generators
- `ImportExportRoundTripTest.java` - Comprehensive integration test
- `endpoints.md` - API documentation
- `feature-design-photos.md` - Photo storage details
