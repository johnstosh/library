/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.repository;

import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.ItemType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookRepository extends JpaRepository<Title, Long> {

    /**
     * Interface projection for efficient saved book queries.
     * Avoids N+1 by using a single query with joins.
     */
    interface SavedBookProjection {
        Long getId();
        String getTitle();
        Long getAuthorId();
        String getAuthorName();
        String getLibraryName();
        Long getPhotoCount();
        String getLocNumber();
        String getStatus();
        String getGrokipediaUrl();
    }

    /**
     * Interface projection for book summaries (id + lastModified).
     * Used for cache validation with filter endpoints.
     */
    interface BookSummaryProjection {
        Long getId();
        LocalDateTime getLastModified();
    }

    /** Filtered list summaries, including the date the books page sorts on. */
    interface DatedBookSummaryProjection extends BookSummaryProjection {
        LocalDateTime getDateAddedToLibrary();
    }

    /**
     * Find books from most recent 2 days OR with temporary titles (date-pattern titles).
     * Uses native query for regex support and efficient projection.
     * Temporary titles match pattern: YYYY-M-D or YYYY-MM-DD at start of title.
     */
    @Query(value = """
        WITH most_recent_date AS (
            SELECT DATE(MAX(date_added_to_library)) as max_date FROM book
        )
        SELECT
            b.id as id,
            b.title as title,
            a.id as authorId,
            a.name as authorName,
            l.name as libraryName,
            COALESCE(p.photo_count, 0) as photoCount,
            b.loc_number as locNumber,
            b.status as status,
            b.grokipedia_url as grokipediaUrl
        FROM book b
        LEFT JOIN author a ON b.author_id = a.id
        LEFT JOIN library l ON b.library_id = l.id
        LEFT JOIN (
            SELECT book_id, COUNT(*) as photo_count
            FROM photo
            WHERE book_id IS NOT NULL
            GROUP BY book_id
        ) p ON b.id = p.book_id
        CROSS JOIN most_recent_date mrd
        WHERE DATE(b.date_added_to_library) >= mrd.max_date - INTERVAL '1 day'
           OR b.title ~ '^[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}'
        ORDER BY b.date_added_to_library DESC
        """, nativeQuery = true)
    List<SavedBookProjection> findSavedBooksWithProjection();

    /**
     * Find book IDs with temporary titles (date-pattern titles like YYYY-M-D).
     * Efficient query that only returns IDs for batch processing.
     */
    @Query(value = "SELECT id FROM book WHERE title ~ '^[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}'", nativeQuery = true)
    List<Long> findBookIdsWithTemporaryTitles();

    @Query("SELECT DISTINCT b FROM Title b LEFT JOIN FETCH b.author LEFT JOIN FETCH b.library")
    List<Title> findAllWithAuthorAndLibrary();

    /**
     * Batch query for streaming export: books with id > :lastId, ordered by id.
     * Two-step to safely combine keyset pagination with JOIN FETCH (avoids Hibernate limit issues).
     * First finds IDs (Pageable limit applied), then fetches full entities.
     */
    @Query("SELECT b.id FROM Title b WHERE b.id > :lastId ORDER BY b.id ASC")
    List<Long> findBookIdsAfterId(@Param("lastId") Long lastId, Pageable pageable);

    /**
     * Fetch full books (with JOIN FETCH) for given IDs. Used in streaming export batching.
     */
    @Query("SELECT DISTINCT b FROM Title b LEFT JOIN FETCH b.author LEFT JOIN FETCH b.library WHERE b.id IN :ids ORDER BY b.id ASC")
    List<Title> findBooksByIdsWithAuthorAndLibrary(@Param("ids") List<Long> ids);
    Page<Title> findByTitleContainingIgnoreCase(String title, Pageable pageable);
    Page<Title> findByTitleContainingIgnoreCaseAndFreeTextUrlIsNotNull(String title, Pageable pageable);
    Page<Title> findByTitleContainingIgnoreCaseAndElectronicResourceTrue(String title, Pageable pageable);
    Page<Title> findByTitleContainingIgnoreCaseAndLocNumberIsNotNull(String title, Pageable pageable);
    void deleteByPublisher(String publisher);
    long countByAuthorId(Long authorId);
    List<Title> findByAuthorIdOrderByTitleAsc(Long authorId);
    /** @deprecated Use findAllByTitleAndAuthor_NameOrderByIdAsc() instead to handle duplicates safely. */
    @Deprecated
    Optional<Title> findByTitleAndAuthor_Name(String title, String authorName);
    List<Title> findAllByTitleAndAuthor_NameOrderByIdAsc(String title, String authorName);
    /** @deprecated Use findAllByTitleAndAuthorIsNullOrderByIdAsc() instead to handle duplicates safely. */
    @Deprecated
    Optional<Title> findByTitleAndAuthorIsNull(String title);
    List<Title> findAllByTitleAndAuthorIsNullOrderByIdAsc(String title);
    List<Title> findAllByTitleOrderByIdAsc(String title);

    @Modifying
    @Query("UPDATE Title b SET b.lastModified = :now WHERE b.lastModified IS NULL")
    int backfillLastModified(@Param("now") LocalDateTime now);

    @Query("SELECT MAX(b.dateAddedToLibrary) FROM Title b")
    LocalDateTime findMaxDateAddedToLibrary();

    @Query("SELECT b FROM Title b WHERE b.dateAddedToLibrary >= :startOfDay AND b.dateAddedToLibrary < :endOfDay ORDER BY b.dateAddedToLibrary DESC")
    List<Title> findByDateAddedToLibraryBetweenOrderByDateAddedDesc(LocalDateTime startOfDay, LocalDateTime endOfDay);

    @Query("SELECT DISTINCT b FROM Title b LEFT JOIN FETCH b.author LEFT JOIN FETCH b.library WHERE b.status = com.muczynski.library.domain.BookStatus.ACTIVE AND (b.locNumber IS NULL OR b.locNumber = '') AND (b.electronicResource IS NULL OR b.electronicResource = false)")
    List<Title> findBooksWithoutLocNumber();

    @Query("SELECT DISTINCT b FROM Title b LEFT JOIN FETCH b.author LEFT JOIN FETCH b.library WHERE b.grokipediaUrl IS NULL OR b.grokipediaUrl = '' OR b.grokipediaUrl = '-'")
    List<Title> findBooksWithoutGrokipediaUrl();

    boolean existsByTitle(String title);
    boolean existsByTitleAndIdNot(String title, Long id);

    @Query("SELECT b.title FROM Title b WHERE b.title = :title OR b.title LIKE :titlePattern")
    List<String> findTitlesByBasePattern(String title, String titlePattern);

    long countByLibraryId(Long libraryId);
    List<Title> findAllByLibraryId(Long libraryId);

    /**
     * Get summaries (id + lastModified) for all books.
     * Avoids loading full entities — used by /summaries endpoint for cache validation.
     */
    @Query("SELECT b.id as id, b.lastModified as lastModified FROM Title b")
    List<BookSummaryProjection> findAllSummaries();

    /**
     * Get summaries (id + lastModified) for ACTIVE books without LOC number.
     * Excludes electronic resources (not shelved) and non-ACTIVE statuses
     * (lost, withdrawn, on order, requested) per issue #337.
     */
    @Query("SELECT b.id as id, b.lastModified as lastModified FROM Title b WHERE b.status = com.muczynski.library.domain.BookStatus.ACTIVE AND (b.locNumber IS NULL OR b.locNumber = '') AND (b.electronicResource IS NULL OR b.electronicResource = false)")
    List<BookSummaryProjection> findSummariesWithoutLocNumber();

    /**
     * Get summaries (id + lastModified) for books without Grokipedia URL.
     */
    @Query("SELECT b.id as id, b.lastModified as lastModified FROM Title b WHERE b.grokipediaUrl IS NULL OR b.grokipediaUrl = '' OR b.grokipediaUrl = '-'")
    List<BookSummaryProjection> findSummariesWithoutGrokipediaUrl();

    /**
     * Active books for the checkout form. Each searched field adds 10 when the
     * text contains the term and 20 more when it is an exact match. Terms are
     * already trimmed and lowercased; the call-number term has no whitespace.
     * A zero flag ignores that field. At most {@code matchLimit} rows, best score first.
     */
    interface CheckoutMatchProjection {
        Long getId();
        String getTitle();
        String getAuthor();
        String getLocNumber();
        String getStatus();
    }

    @Query(value = """
        SELECT
            b.id AS "id",
            b.title AS "title",
            a.name AS "author",
            b.loc_number AS "locNumber",
            b.status AS "status"
        FROM book b
        LEFT JOIN author a ON a.id = b.author_id
        WHERE b.status = 'ACTIVE'
          AND (
            (:useTitle = 1 AND (
                strpos(lower(b.title), :title) > 0
                OR EXISTS (
                    SELECT 1 FROM unnest(b.alternate_titles) AS alt
                    WHERE alt IS NOT NULL AND strpos(lower(alt), :title) > 0
                )
            ))
            OR (:useAuthor = 1 AND (
                (a.name IS NOT NULL AND strpos(lower(a.name), :author) > 0)
                OR EXISTS (
                    SELECT 1 FROM unnest(a.alternate_names) AS alt
                    WHERE alt IS NOT NULL AND strpos(lower(alt), :author) > 0
                )
            ))
            OR (:useLoc = 1 AND strpos(regexp_replace(lower(coalesce(b.loc_number, '')), '\\s+', '', 'g'), :loc) > 0)
          )
        ORDER BY (
            (CASE WHEN :useTitle = 1 AND (
                strpos(lower(b.title), :title) > 0
                OR EXISTS (
                    SELECT 1 FROM unnest(b.alternate_titles) AS alt
                    WHERE alt IS NOT NULL AND strpos(lower(alt), :title) > 0
                )
            ) THEN 10 ELSE 0 END)
            + (CASE WHEN :useTitle = 1 AND (
                lower(b.title) = :title
                OR EXISTS (
                    SELECT 1 FROM unnest(b.alternate_titles) AS alt
                    WHERE alt IS NOT NULL AND lower(alt) = :title
                )
            ) THEN 20 ELSE 0 END)
            + (CASE WHEN :useAuthor = 1 AND (
                (a.name IS NOT NULL AND strpos(lower(a.name), :author) > 0)
                OR EXISTS (
                    SELECT 1 FROM unnest(a.alternate_names) AS alt
                    WHERE alt IS NOT NULL AND strpos(lower(alt), :author) > 0
                )
            ) THEN 10 ELSE 0 END)
            + (CASE WHEN :useAuthor = 1 AND (
                (a.name IS NOT NULL AND lower(a.name) = :author)
                OR EXISTS (
                    SELECT 1 FROM unnest(a.alternate_names) AS alt
                    WHERE alt IS NOT NULL AND lower(alt) = :author
                )
            ) THEN 20 ELSE 0 END)
            + (CASE WHEN :useLoc = 1 AND strpos(regexp_replace(lower(coalesce(b.loc_number, '')), '\\s+', '', 'g'), :loc) > 0 THEN 10 ELSE 0 END)
            + (CASE WHEN :useLoc = 1 AND regexp_replace(lower(coalesce(b.loc_number, '')), '\\s+', '', 'g') = :loc THEN 20 ELSE 0 END)
        ) DESC, b.title ASC, b.id ASC
        LIMIT :matchLimit
        """, nativeQuery = true)
    List<CheckoutMatchProjection> findCheckoutMatches(
            @Param("useTitle") int useTitle,
            @Param("title") String title,
            @Param("useAuthor") int useAuthor,
            @Param("author") String author,
            @Param("useLoc") int useLoc,
            @Param("loc") String loc,
            @Param("matchLimit") int matchLimit);

    /**
     * Get summaries (id + lastModified) for books from most recent 2 days OR with temporary titles.
     * Uses native query for regex support and PostgreSQL compatibility.
     */
    @Query(value = """
        WITH most_recent_date AS (
            SELECT DATE(MAX(date_added_to_library)) as max_date FROM book
        )
        SELECT b.id as id, b.last_modified as lastModified
        FROM book b
        CROSS JOIN most_recent_date mrd
        WHERE DATE(b.date_added_to_library) >= mrd.max_date - INTERVAL '1 day'
           OR b.title ~ '^[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}'
        """, nativeQuery = true)
    List<BookSummaryProjection> findSummariesFromMostRecentDay();

    @Query("SELECT b.id, b.title, a.name FROM Title b LEFT JOIN b.author a WHERE b.id IN :ids")
    List<Object[]> findTitleAndAuthorByIds(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT b.author.id FROM Title b WHERE b.author IS NOT NULL AND b.dateAddedToLibrary >= :start AND b.dateAddedToLibrary < :end")
    List<Long> findAuthorIdsAddedBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    /**
     * Count books that have the specified tag in their tagsList.
     */
    @Query("SELECT COUNT(DISTINCT b) FROM Title b JOIN b.tagsList t WHERE t = :tag")
    long countByTag(@Param("tag") String tag);

    long countByElectronicResourceTrue();

    /** Rows whose item type is exactly {@code itemType}. Null is not counted. */
    @Query("SELECT COUNT(b) FROM Title b WHERE b.itemType = :itemType")
    long countByItemType(@Param("itemType") ItemType itemType);

    /** Literature, including a null item type, which is stored as literature. */
    @Query("SELECT COUNT(b) FROM Title b WHERE b.itemType IS NULL OR b.itemType = com.muczynski.library.domain.ItemType.LITERATURE")
    long countLiterature();

    /** Distinct non-blank language strings, including combined values such as {@code Latin, English}. */
    @Query("SELECT DISTINCT b.language FROM Title b WHERE b.language IS NOT NULL AND TRIM(b.language) <> ''")
    java.util.List<String> findDistinctLanguages();

    /** Distinct mass-part names. Blank elements and titles with no mass part are omitted. */
    @Query(value = """
            SELECT DISTINCT btrim(part)
            FROM book
            CROSS JOIN LATERAL unnest(mass_part) AS part
            WHERE part IS NOT NULL AND btrim(part) <> ''
            """, nativeQuery = true)
    java.util.List<String> findDistinctMassParts();

    /**
     * Item type, stored language string, and how many titles share that pair.
     * A combined value such as {@code Latin, English} is still one row here.
     * Callers split it into individual languages.
     */
    @Query("SELECT b.itemType, b.language, COUNT(b) FROM Title b GROUP BY b.itemType, b.language")
    java.util.List<Object[]> countGroupedByTypeAndLanguage();

    /**
     * Count books with a non-blank LOC call number, excluding WITHDRAWN and REQUESTED.
     */
    @Query("SELECT COUNT(b) FROM Title b WHERE b.locNumber IS NOT NULL AND TRIM(b.locNumber) <> '' "
            + "AND b.status <> com.muczynski.library.domain.BookStatus.WITHDRAWN "
            + "AND b.status <> com.muczynski.library.domain.BookStatus.REQUESTED")
    long countWithCallNumber();

    @Query("SELECT COUNT(b) FROM Title b WHERE b.freeTextUrl IS NOT NULL AND TRIM(b.freeTextUrl) <> ''")
    long countWithFreeOnlineText();

    @Query("SELECT COUNT(b) FROM Title b WHERE b.freeTextUrl IS NOT NULL AND LOWER(b.freeTextUrl) LIKE '%librivox%'")
    long countWithFreeOnlineAudio();

    long countByStatus(BookStatus status);

    long countByYdlPaperAvailableTrue();

    long countByYdlEbookAvailableTrue();

    long countByYdlAudioAvailableTrue();

    long countByEmuPaperAvailableTrue();

    long countByEmuEbookAvailableTrue();

    long countByEmuAudioAvailableTrue();

    long countByAclaPaperAvailableTrue();

    long countByAclaEbookAvailableTrue();

    long countByAclaAudioAvailableTrue();

    long countByWccPaperAvailableTrue();
    long countByMsuPaperAvailableTrue();

    long countByWccEbookAvailableTrue();
    long countByMsuEbookAvailableTrue();

    long countByWccAudioAvailableTrue();
    long countByMsuAudioAvailableTrue();

    @Query("SELECT COUNT(b) FROM Title b WHERE b.ydlPaperAvailable = true OR b.ydlEbookAvailable = true OR b.ydlAudioAvailable = true")
    long countAvailableAtYdl();

    @Query("SELECT COUNT(b) FROM Title b WHERE b.emuPaperAvailable = true OR b.emuEbookAvailable = true OR b.emuAudioAvailable = true")
    long countAvailableAtEmu();

    @Query("SELECT COUNT(b) FROM Title b WHERE b.aclaPaperAvailable = true OR b.aclaEbookAvailable = true OR b.aclaAudioAvailable = true")
    long countAvailableAtAcla();

    @Query("SELECT COUNT(b) FROM Title b WHERE b.wccPaperAvailable = true OR b.wccEbookAvailable = true OR b.wccAudioAvailable = true")
    long countAvailableAtWcc();
    @Query("SELECT COUNT(b) FROM Title b WHERE b.msuPaperAvailable = true OR b.msuEbookAvailable = true OR b.msuAudioAvailable = true")
    long countAvailableAtMsu();

    /**
     * Per-author counts of books held as paper/ebook/audio at YDL, EMU, ACLA, WCC, and MSU.
     * Authors with no matching books are omitted (treat missing as all false).
     */
    interface AuthorAvailabilityProjection {
        Long getAuthorId();
        Long getYdlPaperCount();
        Long getYdlEbookCount();
        Long getYdlAudioCount();
        Long getEmuPaperCount();
        Long getEmuEbookCount();
        Long getEmuAudioCount();
        Long getAclaPaperCount();
        Long getAclaEbookCount();
        Long getAclaAudioCount();
        Long getWccPaperCount();
        Long getWccEbookCount();
        Long getWccAudioCount();
        Long getMsuPaperCount();
        Long getMsuEbookCount();
        Long getMsuAudioCount();
    }

    @Query("""
            SELECT b.author.id as authorId,
                   SUM(CASE WHEN b.ydlPaperAvailable = true THEN 1 ELSE 0 END) as ydlPaperCount,
                   SUM(CASE WHEN b.ydlEbookAvailable = true THEN 1 ELSE 0 END) as ydlEbookCount,
                   SUM(CASE WHEN b.ydlAudioAvailable = true THEN 1 ELSE 0 END) as ydlAudioCount,
                   SUM(CASE WHEN b.emuPaperAvailable = true THEN 1 ELSE 0 END) as emuPaperCount,
                   SUM(CASE WHEN b.emuEbookAvailable = true THEN 1 ELSE 0 END) as emuEbookCount,
                   SUM(CASE WHEN b.emuAudioAvailable = true THEN 1 ELSE 0 END) as emuAudioCount,
                   SUM(CASE WHEN b.aclaPaperAvailable = true THEN 1 ELSE 0 END) as aclaPaperCount,
                   SUM(CASE WHEN b.aclaEbookAvailable = true THEN 1 ELSE 0 END) as aclaEbookCount,
                   SUM(CASE WHEN b.aclaAudioAvailable = true THEN 1 ELSE 0 END) as aclaAudioCount,
                   SUM(CASE WHEN b.wccPaperAvailable = true THEN 1 ELSE 0 END) as wccPaperCount,
                   SUM(CASE WHEN b.wccEbookAvailable = true THEN 1 ELSE 0 END) as wccEbookCount,
                   SUM(CASE WHEN b.wccAudioAvailable = true THEN 1 ELSE 0 END) as wccAudioCount,
                   SUM(CASE WHEN b.msuPaperAvailable = true THEN 1 ELSE 0 END) as msuPaperCount,
                   SUM(CASE WHEN b.msuEbookAvailable = true THEN 1 ELSE 0 END) as msuEbookCount,
                   SUM(CASE WHEN b.msuAudioAvailable = true THEN 1 ELSE 0 END) as msuAudioCount
            FROM Title b
            WHERE b.author IS NOT NULL
            GROUP BY b.author.id
            """)
    List<AuthorAvailabilityProjection> countAvailabilityByAuthor();

    // Lightweight projection for photo ZIP import — skips @Lob fields (plotEssay, etc.)
    List<BookZipImportProjection> findBy();

    /**
     * One row per genre tag, without loading book essays or other large columns.
     * A book with no tags has one row and a null tag. The service groups rows by
     * book id. Selecting the collection itself returned one partial list per tag,
     * so a book was counted once per genre and cleaned as if that genre were its
     * whole list.
     */
    @Query("SELECT b.id, b.title, t FROM Title b LEFT JOIN b.tagsList t")
    List<Object[]> findGenreMaintenanceRows();

    /**
     * Lightweight projection for duplicate-title scan (Issue #351).
     * Call number and the electronic flag are small columns used to name the
     * Books-page filter and to choose Fix titles versus Merge titles.
     * Free-text URLs and essays are not loaded here.
     */
    interface DuplicateTitleProjection {
        Long getId();
        String getTitle();
        List<String> getAlternateTitles();
        String getAuthorName();
        BookStatus getStatus();
        Long getAuthorId();
        String getLocNumber();
        Boolean getElectronicResource();
    }

    /**
     * Books for duplicate-title matching, excluding WITHDRAWN.
     * A null status is included. Avoids LOBs and full entities.
     */
    @Query("SELECT b.id as id, b.title as title, b.alternateTitles as alternateTitles, a.name as authorName, b.status as status, "
            + "a.id as authorId, b.locNumber as locNumber, b.electronicResource as electronicResource "
            + "FROM Title b LEFT JOIN b.author a "
            + "WHERE b.status IS NULL OR b.status <> com.muczynski.library.domain.BookStatus.WITHDRAWN")
    List<DuplicateTitleProjection> findAllForDuplicateTitleScan();

    /**
     * Free-text URLs for the Duplicate Titles rows already chosen.
     * Loaded after the scan so the full catalog's URL text is not read up front.
     */
    @Query("SELECT b.id, b.freeTextUrl FROM Title b WHERE b.id IN :ids")
    List<Object[]> findDuplicateTitleFreeText(@Param("ids") java.util.Collection<Long> ids);

    /**
     * Primary titles for the Data Management Chicago title-case preview.
     * Essays and free-text URLs are not loaded.
     */
    interface TitleMaintenanceProjection {
        Long getId();
        String getTitle();
    }

    @Query("SELECT b.id as id, b.title as title FROM Title b ORDER BY b.id ASC")
    List<TitleMaintenanceProjection> findAllTitlesForMaintenance();

    /**
     * Books with no real Grokipedia URL. "-" counts as missing, matching the catalog filter.
     */
    @Query("SELECT b.id FROM Title b WHERE b.grokipediaUrl IS NULL OR b.grokipediaUrl = '' OR b.grokipediaUrl = '-' ORDER BY b.id ASC")
    List<Long> findIdsMissingGrokipediaUrl();

    @Query("SELECT b.id FROM Title b ORDER BY b.id ASC")
    List<Long> findAllIdsOrderById();

    /**
     * Ordering rows for the free-text maintenance search.
     * Primary title and the last-searched time only. Essays, URLs, and authors stay out.
     * Null last-searched sorts before any stored time, then oldest first.
     */
    interface FreeTextCandidateRow {
        Long getId();
        String getTitle();
        LocalDateTime getFreeTextLastSearched();
    }

    @Query("SELECT b.id as id, b.title as title, b.freeTextLastSearched as freeTextLastSearched "
            + "FROM Title b ORDER BY b.freeTextLastSearched ASC NULLS FIRST, b.id ASC")
    List<FreeTextCandidateRow> findFreeTextCandidates();

    /**
     * Search rows for one free-text batch. Scalars only, so plot essays and
     * author biographies are not loaded. Alternate titles and author alternate
     * names are included because the lookup searches them.
     */
    interface FreeTextSearchRow {
        Long getId();
        String getTitle();
        List<String> getAlternateTitles();
        String getFreeTextUrl();
        String getAuthorName();
        List<String> getAuthorAlternateNames();
    }

    @Query("SELECT b.id as id, b.title as title, b.alternateTitles as alternateTitles, "
            + "b.freeTextUrl as freeTextUrl, a.name as authorName, a.alternateNames as authorAlternateNames "
            + "FROM Title b LEFT JOIN b.author a WHERE b.id IN :ids")
    List<FreeTextSearchRow> findFreeTextSearchRows(@Param("ids") java.util.Collection<Long> ids);

    /** Stamp a finished search that did not change the stored links. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Title b SET b.freeTextLastSearched = :searchedAt WHERE b.id = :id")
    int updateFreeTextSearched(@Param("id") Long id, @Param("searchedAt") LocalDateTime searchedAt);

    /** Store a merged free-text URL and stamp the search that found it. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Title b SET b.freeTextUrl = :url, b.freeTextLastSearched = :searchedAt, b.lastModified = :searchedAt "
            + "WHERE b.id = :id")
    int updateFreeTextFound(@Param("id") Long id, @Param("url") String url, @Param("searchedAt") LocalDateTime searchedAt);

    @Query("SELECT b FROM Title b WHERE b.relatedFeastDay IS NOT NULL")
    List<Title> findBooksWithFeastDay();

    @Query("SELECT b FROM Title b WHERE b.dateAddedToLibrary >= :start AND b.dateAddedToLibrary < :end")
    List<Title> findAddedToLibraryBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT DISTINCT b.id FROM Title b JOIN b.tagsList t WHERE t IN :tags")
    List<Long> findIdsByAnyTag(@Param("tags") java.util.Collection<String> tags);

    /**
     * Music titles that carry one canonical genre tag, such as {@code marian}.
     * Language is filtered by the caller because a stored value may list several names.
     */
    @Query("SELECT DISTINCT b.id FROM Title b JOIN b.tagsList t "
            + "WHERE b.itemType = com.muczynski.library.domain.ItemType.MUSIC AND t = :tag")
    List<Long> findMusicIdsByTag(@Param("tag") String tag);
}
