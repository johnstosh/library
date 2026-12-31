// (c) Copyright 2025 by Muczynski
package com.muczynski.library.repository;

import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.BookPrice;
import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.domain.BookStatusFilter;
import com.muczynski.library.domain.Photo;
import com.muczynski.library.domain.ReadingDifficulty;
import com.muczynski.library.service.CatalogFilterService;
import com.muczynski.library.service.CatalogFilterService.AuthorCatalogFilter;
import com.muczynski.library.service.CatalogFilterService.BookCatalogFilter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.hibernate.query.NullPrecedence;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.hibernate.query.criteria.JpaCriteriaQuery;
import org.hibernate.query.criteria.JpaExpression;
import org.hibernate.query.criteria.JpaRoot;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Locale;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Catalog and search filters as a Criteria tree. Hibernate parses every
 * {@code @Query} HQL string while creating repository beans; these filters
 * are not HQL strings.
 */
@Component
public class CatalogCriteria {

    private static final LocalDateTime EPOCH = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final int DEFAULT_PRICE_OLDER_DAYS = 90;
    private static final String NO_MATCHING_LISTING = "No matching listing";
    /** Joins mass-part elements so a whole element can be matched, not a substring. */
    private static final String MASS_PART_SEPARATOR = "\u001f";
    private static final Set<BookStatusFilter> ALL_STATUSES = EnumSet.allOf(BookStatusFilter.class);

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Titles for the search page. Item type matches the titles list: any
     * selected type, and literature also matches a null stored type. Order
     * matches that list: date added descending, missing dates last, then id.
     */
    public Page<Title> searchBooks(BookCatalogFilter filter, Pageable pageable) {
        HibernateCriteriaBuilder cb = builder();
        JpaCriteriaQuery<Title> data = cb.createQuery(Title.class);
        JpaRoot<Title> book = data.from(Title.class);
        data.select(book);
        data.where(bookSearchWhere(cb, data, book, filter));
        List<Order> orders = new ArrayList<>();
        orders.add(cb.desc(book.get("dateAddedToLibrary")).nullPrecedence(NullPrecedence.LAST));
        orders.add(cb.asc(book.get("id")));
        orders.addAll(pageableOrders(cb, book, pageable));
        applyOrders(data, orders);

        JpaCriteriaQuery<Long> count = cb.createQuery(Long.class);
        JpaRoot<Title> countRoot = count.from(Title.class);
        count.select(cb.count(countRoot));
        count.where(bookSearchWhere(cb, count, countRoot, filter));
        return page(data, count, pageable);
    }

    /**
     * Authors who have at least one book matching the search-page chips.
     * Favorite-author ids apply only when that flag is on. Order is LOWER(name),
     * then any sort the caller put on the pageable.
     */
    public Page<Author> searchAuthorsOfMatchingBooks(BookCatalogFilter filter, Pageable pageable) {
        HibernateCriteriaBuilder cb = builder();
        JpaCriteriaQuery<Author> data = cb.createQuery(Author.class);
        JpaRoot<Author> author = data.from(Author.class);
        data.select(author);
        data.where(authorOfMatchingBooksWhere(cb, data, author, filter));
        List<Order> orders = new ArrayList<>();
        orders.add(cb.asc(cb.lower(author.get("name"))));
        orders.addAll(pageableOrders(cb, author, pageable));
        applyOrders(data, orders);

        JpaCriteriaQuery<Long> count = cb.createQuery(Long.class);
        JpaRoot<Author> countRoot = count.from(Author.class);
        count.select(cb.count(countRoot));
        count.where(authorOfMatchingBooksWhere(cb, count, countRoot, filter));
        return page(data, count, pageable);
    }

    /** Name or alternate name contains the query. No order unless the pageable has one. */
    public Page<Author> searchAuthorsByName(String query, Pageable pageable) {
        HibernateCriteriaBuilder cb = builder();
        String text = query == null ? "" : query;
        JpaCriteriaQuery<Author> data = cb.createQuery(Author.class);
        JpaRoot<Author> author = data.from(Author.class);
        data.select(author);
        if (!text.isEmpty()) {
            data.where(nameContains(cb, author, text));
        }
        applyOrders(data, pageableOrders(cb, author, pageable));

        JpaCriteriaQuery<Long> count = cb.createQuery(Long.class);
        JpaRoot<Author> countRoot = count.from(Author.class);
        count.select(cb.count(countRoot));
        if (!text.isEmpty()) {
            count.where(nameContains(cb, countRoot, text));
        }
        return page(data, count, pageable);
    }

    /** Id in the list, and name or alternate name contains the query when it is non-blank. */
    public Page<Author> searchAuthorsByIdsAndName(List<Long> ids, String query, Pageable pageable) {
        HibernateCriteriaBuilder cb = builder();
        String text = query == null ? "" : query;
        JpaCriteriaQuery<Author> data = cb.createQuery(Author.class);
        JpaRoot<Author> author = data.from(Author.class);
        data.select(author);
        data.where(idsAndName(cb, author, ids, text));
        List<Order> orders = new ArrayList<>();
        orders.add(cb.asc(cb.lower(author.get("name"))));
        orders.addAll(pageableOrders(cb, author, pageable));
        applyOrders(data, orders);

        JpaCriteriaQuery<Long> count = cb.createQuery(Long.class);
        JpaRoot<Author> countRoot = count.from(Author.class);
        count.select(cb.count(countRoot));
        count.where(idsAndName(cb, countRoot, ids, text));
        return page(data, count, pageable);
    }

    public List<BookRepository.DatedBookSummaryProjection> bookSummaries(BookCatalogFilter filter) {
        HibernateCriteriaBuilder cb = builder();
        JpaCriteriaQuery<Tuple> data = cb.createTupleQuery();
        JpaRoot<Title> book = data.from(Title.class);
        String text = text(filter.query);
        Join<Title, Author> author = text.isEmpty() ? null : book.join("author", JoinType.LEFT);
        data.multiselect(book.get("id"), book.get("lastModified"), book.get("dateAddedToLibrary"));
        data.where(bookSummaryWhere(cb, data, book, author, filter));
        data.orderBy(
                cb.desc(book.get("dateAddedToLibrary")).nullPrecedence(NullPrecedence.LAST),
                cb.asc(book.get("id")));
        List<BookRepository.DatedBookSummaryProjection> rows = new ArrayList<>();
        for (Tuple tuple : entityManager.createQuery(data).getResultList()) {
            rows.add(new DatedSummary(
                    asLong(tuple.get(0)),
                    tuple.get(1, LocalDateTime.class),
                    tuple.get(2, LocalDateTime.class)));
        }
        return rows;
    }

    public List<AuthorRepository.NamedAuthorSummaryProjection> authorSummaries(AuthorCatalogFilter filter) {
        HibernateCriteriaBuilder cb = builder();
        JpaCriteriaQuery<Tuple> data = cb.createTupleQuery();
        JpaRoot<Author> author = data.from(Author.class);
        data.multiselect(author.get("id"), author.get("lastModified"), author.get("name"));
        data.where(authorSummaryWhere(cb, data, author, filter));
        List<AuthorRepository.NamedAuthorSummaryProjection> rows = new ArrayList<>();
        for (Tuple tuple : entityManager.createQuery(data).getResultList()) {
            rows.add(new NamedSummary(asLong(tuple.get(0)), tuple.get(1, LocalDateTime.class), tuple.get(2, String.class)));
        }
        return rows;
    }

    private Predicate bookSearchWhere(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book,
            BookCatalogFilter filter) {
        List<Predicate> parts = new ArrayList<>();
        addBookText(cb, book, null, filter, false, parts);
        parts.add(bookChips(cb, query, book, filter));
        addLabels(cb, query, book, filter, parts);
        addLanguages(cb, book, filter, parts);
        addItemTypes(cb, book, filter, parts);
        return and(cb, parts);
    }

    private Predicate bookSummaryWhere(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book,
            Join<Title, Author> author, BookCatalogFilter filter) {
        List<Predicate> parts = new ArrayList<>();
        addBookText(cb, book, author, filter, true, parts);
        parts.add(bookChips(cb, query, book, filter));
        addDescriptionLength(cb, book, filter, parts);
        addLabels(cb, query, book, filter, parts);
        parts.add(listExtras(cb, query, book, filter));
        return and(cb, parts);
    }

    private Predicate authorOfMatchingBooksWhere(HibernateCriteriaBuilder cb, AbstractQuery<?> query,
            Root<Author> author, BookCatalogFilter filter) {
        List<Predicate> parts = new ArrayList<>();
        if (filter.favoriteAuthors) {
            parts.add(idsIn(cb, author.get("id"), filter.favoriteAuthorIds));
        }
        Subquery<Integer> books = query.subquery(Integer.class);
        Root<Title> book = books.from(Title.class);
        List<Predicate> bookParts = new ArrayList<>();
        bookParts.add(cb.equal(book.get("author"), author));
        addBookText(cb, book, null, filter, false, bookParts);
        bookParts.add(bookChips(cb, books, book, filter));
        addLabels(cb, books, book, filter, bookParts);
        addLanguages(cb, book, filter, bookParts);
        addItemTypes(cb, book, filter, bookParts);
        books.select(cb.literal(1));
        books.where(and(cb, bookParts));
        parts.add(cb.exists(books));
        return and(cb, parts);
    }

    /**
     * Status arms OR. Every status chip on: no status constraint. Every status
     * chip off: hide WITHDRAWN and REQUESTED. Other chips AND, and only when on.
     * Audio, Book, and Ebook OR within one public library and AND across
     * libraries. A Without chip requires that flag to be false or unset.
     */
    private Predicate bookChips(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book,
            BookCatalogFilter filter) {
        List<Predicate> parts = new ArrayList<>();
        parts.add(statusPredicate(cb, book, filter));
        Path<String> freeText = book.get("freeTextUrl");
        if (filter.freeText) {
            parts.add(cb.and(cb.isNotNull(freeText), cb.notEqual(freeText, "")));
        }
        if (filter.audio) {
            parts.add(cb.and(cb.isNotNull(freeText), cb.like(cb.lower(freeText), "%librivox%")));
        }
        if (filter.mostRecent) {
            parts.add(mostRecent(cb, book, filter));
        }
        if (filter.threeLetterLoc) {
            parts.add(threeLetterLoc(cb, book.get("locNumber")));
        }
        Path<String> grokipedia = book.get("grokipediaUrl");
        if (filter.withoutGrokipedia) {
            parts.add(grokipediaMissing(cb, grokipedia));
        }
        if (filter.withGrokipedia) {
            parts.add(grokipediaPresent(cb, grokipedia));
        }
        if (filter.withoutGenres) {
            parts.add(cb.not(cb.exists(tagsExist(cb, query, book))));
        }
        if (filter.withoutFreeTextUrls) {
            parts.add(cb.or(cb.isNull(freeText), cb.equal(freeText, "")));
        }
        if (filter.noIncipit) {
            parts.add(blankText(cb, book.get("incipit")));
        }
        if (filter.noExplicit) {
            parts.add(blankText(cb, book.get("explicit")));
        }
        if (filter.noEcclesiasticalApprovals) {
            parts.add(noEcclesiasticalApprovals(cb, book));
        }
        if (filter.withoutProperPlotOrDescription) {
            parts.add(cb.or(
                    improperText(cb, book.get("plotEssay")),
                    improperText(cb, book.get("detailedDescription"))));
        }
        addLibraryHoldings(cb, book, parts,
                filter.ydlAudio, filter.ydlBook, filter.ydlEbook,
                filter.withoutYdlAudio, filter.withoutYdlBook, filter.withoutYdlEbook,
                "ydlAudioAvailable", "ydlPaperAvailable", "ydlEbookAvailable");
        addLibraryHoldings(cb, book, parts,
                filter.emuAudio, filter.emuBook, filter.emuEbook,
                filter.withoutEmuAudio, filter.withoutEmuBook, filter.withoutEmuEbook,
                "emuAudioAvailable", "emuPaperAvailable", "emuEbookAvailable");
        addLibraryHoldings(cb, book, parts,
                filter.aclaAudio, filter.aclaBook, filter.aclaEbook,
                filter.withoutAclaAudio, filter.withoutAclaBook, filter.withoutAclaEbook,
                "aclaAudioAvailable", "aclaPaperAvailable", "aclaEbookAvailable");
        addLibraryHoldings(cb, book, parts,
                filter.wccAudio, filter.wccBook, filter.wccEbook,
                filter.withoutWccAudio, filter.withoutWccBook, filter.withoutWccEbook,
                "wccAudioAvailable", "wccPaperAvailable", "wccEbookAvailable");
        addLibraryHoldings(cb, book, parts,
                filter.msuAudio, filter.msuBook, filter.msuEbook,
                filter.withoutMsuAudio, filter.withoutMsuBook, filter.withoutMsuEbook,
                "msuAudioAvailable", "msuPaperAvailable", "msuEbookAvailable");
        addLibraryCheckedOlder(cb, book, filter, parts);
        addFreeTextSearchedOlder(cb, book, filter, parts);
        addLibraryLookupError(cb, book, filter, parts);
        addReadingDifficulty(cb, book, filter, parts);
        if (filter.favoriteBooks) {
            parts.add(idsIn(cb, book.get("id"), filter.favoriteBookIds));
        }
        return and(cb, parts);
    }

    /**
     * Inclusive bounds on the trimmed detailed description. Either side may
     * be unset. Null and blank count as 0. Search does not use this predicate.
     */
    private void addDescriptionLength(HibernateCriteriaBuilder cb, Root<Title> book,
            BookCatalogFilter filter, List<Predicate> parts) {
        if (filter.descriptionMinChars == null && filter.descriptionMaxChars == null) {
            return;
        }
        Expression<Integer> length = trimmedDescriptionLength(cb, book.get("detailedDescription"));
        if (filter.descriptionMinChars != null) {
            parts.add(cb.greaterThanOrEqualTo(length, filter.descriptionMinChars));
        }
        if (filter.descriptionMaxChars != null) {
            parts.add(cb.lessThanOrEqualTo(length, filter.descriptionMaxChars));
        }
    }

    /**
     * Character length after stripping {@link CatalogFilterService#DESCRIPTION_TRIM_CHARS}
     * from both ends. A null column counts as 0.
     */
    private Expression<Integer> trimmedDescriptionLength(HibernateCriteriaBuilder cb, Path<String> field) {
        Expression<String> trimmed = cb.function(
                "btrim",
                String.class,
                field,
                cb.literal(CatalogFilterService.DESCRIPTION_TRIM_CHARS));
        return cb.coalesce(cb.length(trimmed), 0);
    }

    /**
     * Null or shorter than {@link CatalogFilterService#PROPER_TEXT_MIN_CHARS}
     * after trim. PostgreSQL {@code btrim} strips spaces, which is what the
     * catalog essays and the unit test use.
     */
    private Predicate improperText(HibernateCriteriaBuilder cb, Path<String> field) {
        return cb.or(
                cb.isNull(field),
                cb.lessThan(cb.length(cb.trim(field)), CatalogFilterService.PROPER_TEXT_MIN_CHARS));
    }

    private Predicate statusPredicate(HibernateCriteriaBuilder cb, Root<Title> book, BookCatalogFilter filter) {
        EnumSet<BookStatusFilter> selected = EnumSet.noneOf(BookStatusFilter.class);
        if (filter.statuses != null) {
            selected.addAll(filter.statuses);
        }
        if (selected.isEmpty()) {
            return cb.and(
                    cb.notEqual(book.get("status"), BookStatus.WITHDRAWN),
                    cb.notEqual(book.get("status"), BookStatus.REQUESTED));
        }
        if (selected.containsAll(ALL_STATUSES)) {
            return cb.conjunction();
        }
        List<Predicate> arms = new ArrayList<>();
        Path<String> loc = book.get("locNumber");
        if (selected.contains(BookStatusFilter.IN_LIBRARY)) {
            arms.add(cb.and(
                    cb.equal(book.get("status"), BookStatus.ACTIVE),
                    cb.isNotNull(loc),
                    cb.notEqual(loc, "")));
        }
        if (selected.contains(BookStatusFilter.ELECTRONIC_RESOURCE)) {
            arms.add(cb.and(
                    cb.equal(book.get("status"), BookStatus.ACTIVE),
                    cb.isTrue(book.get("electronicResource"))));
        }
        if (selected.contains(BookStatusFilter.WITHOUT_LOC)) {
            arms.add(cb.and(
                    cb.equal(book.get("status"), BookStatus.ACTIVE),
                    cb.or(cb.isNull(loc), cb.equal(loc, "")),
                    cb.or(cb.isNull(book.get("electronicResource")), cb.isFalse(book.get("electronicResource")))));
        }
        if (selected.contains(BookStatusFilter.LOST)) {
            arms.add(cb.equal(book.get("status"), BookStatus.LOST));
        }
        if (selected.contains(BookStatusFilter.WITHDRAWN)) {
            arms.add(cb.equal(book.get("status"), BookStatus.WITHDRAWN));
        }
        if (selected.contains(BookStatusFilter.ON_ORDER)) {
            arms.add(cb.equal(book.get("status"), BookStatus.ON_ORDER));
        }
        if (selected.contains(BookStatusFilter.REQUESTED)) {
            arms.add(cb.equal(book.get("status"), BookStatus.REQUESTED));
        }
        return or(cb, arms);
    }

    /**
     * A missing last check is older than any cutoff. A stored check matches
     * only when it is strictly before the cutoff. An unknown library code
     * adds no predicate.
     */
    private void addLibraryCheckedOlder(HibernateCriteriaBuilder cb, Root<Title> book,
            BookCatalogFilter filter, List<Predicate> parts) {
        String field = lastCheckedField(filter.libraryCheckedOlder);
        if (field == null) {
            return;
        }
        LocalDateTime cutoff = filter.libraryCheckedOlderCutoff;
        if (cutoff == null) {
            int days = filter.libraryCheckedOlderDays > 0
                    ? filter.libraryCheckedOlderDays
                    : CatalogFilterService.DEFAULT_LIBRARY_CHECKED_OLDER_DAYS;
            cutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(days);
        }
        Path<LocalDateTime> checked = book.get(field);
        parts.add(cb.or(cb.isNull(checked), cb.lessThan(checked, cutoff)));
    }

    /**
     * Never searched, or last searched strictly before the cutoff.
     * Days of 0 or less leaves the filter off. Search and Prices leave the days at 0.
     */
    private void addFreeTextSearchedOlder(HibernateCriteriaBuilder cb, Root<Title> book,
            BookCatalogFilter filter, List<Predicate> parts) {
        if (filter.freeTextSearchedOlderDays <= 0) {
            return;
        }
        LocalDateTime cutoff = filter.freeTextSearchedOlderCutoff;
        if (cutoff == null) {
            cutoff = LocalDateTime.now(ZoneOffset.UTC).minusDays(filter.freeTextSearchedOlderDays);
        }
        Path<LocalDateTime> searched = book.get("freeTextLastSearched");
        parts.add(cb.or(cb.isNull(searched), cb.lessThan(searched, cutoff)));
    }

    /**
     * One public library's stored failure, the messages that start with
     * {@code Error:}. Not-held and not-ready results stay out. An unknown
     * library code adds no predicate.
     */
    private void addLibraryLookupError(HibernateCriteriaBuilder cb, Root<Title> book,
            BookCatalogFilter filter, List<Predicate> parts) {
        String field = lookupErrorField(filter.libraryLookupError);
        if (field == null) {
            return;
        }
        Path<String> error = book.get(field);
        parts.add(cb.like(error, CatalogFilterService.LIBRARY_LOOKUP_ERROR_PREFIX + "%"));
    }

    private static String lastCheckedField(String raw) {
        String code = CatalogFilterService.libraryCheckedOlderCode(raw);
        if (code == null) {
            return null;
        }
        return switch (code) {
            case "YDL" -> "ydlLastChecked";
            case "EMU" -> "emuLastChecked";
            case "ACLA" -> "aclaLastChecked";
            case "WCC" -> "wccLastChecked";
            case "MSU" -> "msuLastChecked";
            default -> null;
        };
    }

    private static String lookupErrorField(String raw) {
        String code = CatalogFilterService.libraryCheckedOlderCode(raw);
        if (code == null) {
            return null;
        }
        return switch (code) {
            case "YDL" -> "ydlLookupError";
            case "EMU" -> "emuLookupError";
            case "ACLA" -> "aclaLookupError";
            case "WCC" -> "wccLookupError";
            case "MSU" -> "msuLookupError";
            default -> null;
        };
    }

    private Predicate mostRecent(HibernateCriteriaBuilder cb, Root<Title> book, BookCatalogFilter filter) {
        List<Predicate> arms = new ArrayList<>();
        if (filter.mostRecentCutoff != null) {
            arms.add(cb.greaterThanOrEqualTo(book.get("dateAddedToLibrary"), filter.mostRecentCutoff));
        }
        if (filter.mostRecentTempTitleIds != null && !filter.mostRecentTempTitleIds.isEmpty()) {
            arms.add(book.get("id").in(filter.mostRecentTempTitleIds));
        }
        return or(cb, arms);
    }

    private Predicate threeLetterLoc(HibernateCriteriaBuilder cb, Path<String> loc) {
        return cb.and(
                cb.isNotNull(loc),
                cb.notEqual(loc, ""),
                cb.equal(cb.length(cb.substring(loc, 1, 3)), 3),
                cb.between(cb.substring(loc, 1, 1), "A", "Z"),
                cb.between(cb.substring(loc, 2, 1), "A", "Z"),
                cb.between(cb.substring(loc, 3, 1), "A", "Z"));
    }

    private void addReadingDifficulty(HibernateCriteriaBuilder cb, Root<Title> book, BookCatalogFilter filter,
            List<Predicate> parts) {
        List<ReadingDifficulty> values = filter.readingDifficulties == null ? List.of() : filter.readingDifficulties;
        if (values.isEmpty()) {
            return;
        }
        Predicate match = book.get("readingDifficulty").in(values);
        if (values.contains(ReadingDifficulty.UNSET)) {
            Expression<String> stored = castToString(cb, book.get("readingDifficulty"));
            match = cb.or(
                    match,
                    cb.isNull(book.get("readingDifficulty")),
                    cb.equal(book.get("readingDifficulty"), ReadingDifficulty.UNSET),
                    cb.equal(cb.trim(stored), ""));
        }
        parts.add(match);
    }

    /**
     * Selected item types match any of them. Literature also matches a null
     * stored type. An empty selection adds no predicate.
     */
    private void addItemTypes(HibernateCriteriaBuilder cb, Root<Title> book, BookCatalogFilter filter,
            List<Predicate> parts) {
        if (filter.itemTypes == null || filter.itemTypes.isEmpty()) {
            return;
        }
        Predicate itemTypes = book.get("itemType").in(filter.itemTypes);
        if (filter.itemTypes.contains(com.muczynski.library.domain.ItemType.LITERATURE)) {
            itemTypes = cb.or(itemTypes, cb.isNull(book.get("itemType")));
        }
        parts.add(itemTypes);
    }

    /**
     * A selected language matches one comma-separated part of the stored value.
     * Spaces are removed before the comparison, so {@code Old English} does not
     * match {@code English}. {@code languageUnset} matches null or blank.
     * The same packing is {@link com.muczynski.library.domain.MusicLanguage#matchesToken}.
     */
    private void addLanguages(HibernateCriteriaBuilder cb, Root<Title> book, BookCatalogFilter filter,
            List<Predicate> parts) {
        List<String> tokens = filter.languages == null ? List.of() : filter.languages;
        if (tokens.isEmpty() && !filter.languageUnset) {
            return;
        }
        List<Predicate> matches = new ArrayList<>();
        if (filter.languageUnset) {
            matches.add(cb.or(
                    cb.isNull(book.get("language")),
                    cb.equal(cb.trim(book.get("language")), "")));
        }
        if (!tokens.isEmpty()) {
            Expression<String> packed = cb.concat(
                    ",",
                    cb.concat(
                            cb.function(
                                    "replace",
                                    String.class,
                                    cb.lower(cb.trim(book.get("language"))),
                                    cb.literal(" "),
                                    cb.literal("")),
                            ","));
            for (String token : tokens) {
                if (token == null || token.isBlank()) {
                    continue;
                }
                String needle = "," + com.muczynski.library.domain.MusicLanguage.pack(token) + ",";
                matches.add(cb.like(packed, "%" + needle.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%", '\\'));
            }
        }
        if (!matches.isEmpty()) {
            parts.add(matches.size() == 1 ? matches.get(0) : cb.or(matches.toArray(Predicate[]::new)));
        }
    }

    /**
     * A selected mass part matches one stored element, ignoring case.
     * {@code Gloria} does not match {@code Gloria Patri}. {@code massPartUnset}
     * matches a null or empty list. Selected values OR together.
     */
    private void addMassParts(HibernateCriteriaBuilder cb, Root<Title> book, BookCatalogFilter filter,
            List<Predicate> parts) {
        List<String> tokens = filter.massParts == null ? List.of() : filter.massParts;
        if (tokens.isEmpty() && !filter.massPartUnset) {
            return;
        }
        List<Predicate> matches = new ArrayList<>();
        if (filter.massPartUnset) {
            // Postgres cardinality: null array is null, empty array is 0.
            Expression<Integer> length = cb.function("array_length", Integer.class, book.get("massPart"));
            matches.add(cb.or(cb.isNull(length), cb.equal(length, 0)));
        }
        if (!tokens.isEmpty()) {
            Expression<String> packed = cb.concat(
                    MASS_PART_SEPARATOR,
                    cb.concat(
                            cb.lower(cb.coalesce(
                                    cb.function(
                                            "array_to_string",
                                            String.class,
                                            book.get("massPart"),
                                            cb.literal(MASS_PART_SEPARATOR)),
                                    "")),
                            MASS_PART_SEPARATOR));
            for (String token : tokens) {
                if (token == null || token.isBlank()) {
                    continue;
                }
                String needle = MASS_PART_SEPARATOR + token.toLowerCase(Locale.ROOT).trim() + MASS_PART_SEPARATOR;
                String escaped = needle.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                matches.add(cb.like(packed, "%" + escaped + "%", '\\'));
            }
        }
        if (!matches.isEmpty()) {
            parts.add(matches.size() == 1 ? matches.get(0) : cb.or(matches.toArray(Predicate[]::new)));
        }
    }

    /** Books and Prices list filters. Omitted entirely when the flag is off. */
    private Predicate listExtras(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book,
            BookCatalogFilter filter) {
        List<Predicate> parts = new ArrayList<>();
        if (filter.bindings != null && !filter.bindings.isEmpty()) {
            Predicate bindings = book.get("binding").in(filter.bindings);
            if (filter.bindings.contains(BookCoverType.UNKNOWN)) {
                bindings = cb.or(bindings, cb.isNull(book.get("binding")));
            }
            parts.add(bindings);
        }
        addItemTypes(cb, book, filter, parts);
        addLanguages(cb, book, filter, parts);
        addMassParts(cb, book, filter, parts);
        boolean hasDesire = filter.desireValues != null && !filter.desireValues.isEmpty();
        if (hasDesire || filter.desireUnset) {
            List<Predicate> desire = new ArrayList<>();
            if (hasDesire) {
                desire.add(book.get("desireToPurchase").in(filter.desireValues));
            }
            if (filter.desireUnset) {
                desire.add(cb.isNull(book.get("desireToPurchase")));
            }
            parts.add(or(cb, desire));
        }
        if (filter.hideRequested) {
            parts.add(cb.notEqual(book.get("status"), BookStatus.REQUESTED));
        }
        if (filter.withPrices) {
            parts.add(cb.exists(savedPrices(cb, query, book)));
        }
        parts.add(priceAge(cb, query, book, filter));
        if (filter.lookupErrors) {
            parts.add(cb.exists(lookupErrors(cb, query, book)));
        }
        return and(cb, parts);
    }

    /**
     * The four no-prices / price-older combinations. Both off adds nothing.
     * Both on keeps books with no saved price or whose newest saved price is
     * older than the cutoff (a null looked-up time counts as the epoch).
     */
    private Predicate priceAge(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book,
            BookCatalogFilter filter) {
        if (!filter.noPrices && !filter.priceOlder) {
            return cb.conjunction();
        }
        if (filter.noPrices && filter.priceOlder) {
            return cb.not(cb.and(
                    cb.exists(savedPrices(cb, query, book)),
                    cb.greaterThanOrEqualTo(newestSavedLookup(cb, query, book), priceCutoff(filter))));
        }
        if (filter.noPrices) {
            return cb.not(cb.exists(savedPrices(cb, query, book)));
        }
        return cb.and(
                cb.exists(savedPrices(cb, query, book)),
                cb.lessThan(newestSavedLookup(cb, query, book), priceCutoff(filter)));
    }

    private Subquery<Integer> savedPrices(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book) {
        Subquery<Integer> prices = query.subquery(Integer.class);
        Root<BookPrice> price = prices.from(BookPrice.class);
        prices.select(cb.literal(1));
        prices.where(savedPrice(cb, price, book));
        return prices;
    }

    private Expression<LocalDateTime> newestSavedLookup(HibernateCriteriaBuilder cb, AbstractQuery<?> query,
            Root<Title> book) {
        Subquery<LocalDateTime> newest = query.subquery(LocalDateTime.class);
        Root<BookPrice> price = newest.from(BookPrice.class);
        Expression<LocalDateTime> lookedUpAt = price.get("lookedUpAt");
        newest.select(cb.greatest(lookedUpAt));
        newest.where(savedPrice(cb, price, book));
        return cb.coalesce(newest, EPOCH);
    }

    private Predicate savedPrice(HibernateCriteriaBuilder cb, Root<BookPrice> price, Root<Title> book) {
        Path<String> error = price.get("lookupError");
        return cb.and(
                cb.equal(price.get("book"), book),
                cb.isNotNull(price.get("priceDollars")),
                cb.or(cb.isNull(error), cb.equal(cb.trim(error), "")));
    }

    private Subquery<Integer> lookupErrors(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book) {
        Subquery<Integer> prices = query.subquery(Integer.class);
        Root<BookPrice> price = prices.from(BookPrice.class);
        Path<String> error = price.get("lookupError");
        Expression<String> trimmed = cb.trim(error);
        prices.select(cb.literal(1));
        prices.where(
                cb.equal(price.get("book"), book),
                cb.isNotNull(error),
                cb.notEqual(trimmed, ""),
                cb.notEqual(trimmed, NO_MATCHING_LISTING));
        return prices;
    }

    private void addLabels(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book,
            BookCatalogFilter filter, List<Predicate> parts) {
        if (filter.labels == null || filter.labels.isEmpty()) {
            return;
        }
        Subquery<Long> counted = query.subquery(Long.class);
        Root<Title> labeled = counted.from(Title.class);
        Join<Title, String> tag = labeled.join("tagsList");
        counted.select(cb.count(tag));
        counted.where(cb.equal(labeled, book), tag.in(filter.labels));
        parts.add(cb.equal(counted, (long) filter.labels.size()));
    }

    private Subquery<Integer> tagsExist(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Title> book) {
        Subquery<Integer> tags = query.subquery(Integer.class);
        Root<Title> tagged = tags.from(Title.class);
        tagged.join("tagsList");
        tags.select(cb.literal(1));
        tags.where(cb.equal(tagged, book));
        return tags;
    }

    private Predicate authorSummaryWhere(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Author> author,
            AuthorCatalogFilter filter) {
        List<Predicate> parts = new ArrayList<>();
        String text = text(filter.query);
        if (!text.isEmpty()) {
            parts.add(nameContains(cb, author, text));
        }
        if (filter.mostRecent) {
            parts.add(idsIn(cb, author.get("id"), filter.mostRecentAuthorIds));
        }
        if (filter.withoutDescription) {
            parts.add(cb.isNull(author.get("biographicalEssay")));
        }
        Path<String> grokipedia = author.get("grokipediaUrl");
        if (filter.withoutGrokipedia) {
            parts.add(grokipediaMissing(cb, grokipedia));
        }
        if (filter.withGrokipedia) {
            parts.add(grokipediaPresent(cb, grokipedia));
        }
        if (filter.zeroBooks) {
            parts.add(cb.not(cb.exists(authorBooks(cb, query, author, null))));
        }
        if (filter.withoutPhotos) {
            parts.add(cb.not(cb.exists(authorPhotos(cb, query, author))));
        }
        if (filter.withPhotos) {
            parts.add(cb.exists(authorPhotos(cb, query, author)));
        }
        if (filter.withoutBirthDate) {
            parts.add(cb.isNull(author.get("dateOfBirth")));
        }
        if (filter.withoutDeathDate) {
            parts.add(cb.isNull(author.get("dateOfDeath")));
        }
        if (filter.favorites) {
            parts.add(idsIn(cb, author.get("id"), filter.favoriteAuthorIds));
        }
        addAuthorLibrary(cb, query, author, parts,
                filter.ydlAudio, filter.ydlBook, filter.ydlEbook,
                filter.withoutYdlAudio, filter.withoutYdlBook, filter.withoutYdlEbook,
                "ydlAudioAvailable", "ydlPaperAvailable", "ydlEbookAvailable");
        addAuthorLibrary(cb, query, author, parts,
                filter.emuAudio, filter.emuBook, filter.emuEbook,
                filter.withoutEmuAudio, filter.withoutEmuBook, filter.withoutEmuEbook,
                "emuAudioAvailable", "emuPaperAvailable", "emuEbookAvailable");
        addAuthorLibrary(cb, query, author, parts,
                filter.aclaAudio, filter.aclaBook, filter.aclaEbook,
                filter.withoutAclaAudio, filter.withoutAclaBook, filter.withoutAclaEbook,
                "aclaAudioAvailable", "aclaPaperAvailable", "aclaEbookAvailable");
        addAuthorLibrary(cb, query, author, parts,
                filter.wccAudio, filter.wccBook, filter.wccEbook,
                filter.withoutWccAudio, filter.withoutWccBook, filter.withoutWccEbook,
                "wccAudioAvailable", "wccPaperAvailable", "wccEbookAvailable");
        addAuthorLibrary(cb, query, author, parts,
                filter.msuAudio, filter.msuBook, filter.msuEbook,
                filter.withoutMsuAudio, filter.withoutMsuBook, filter.withoutMsuEbook,
                "msuAudioAvailable", "msuPaperAvailable", "msuEbookAvailable");
        return and(cb, parts);
    }

    /**
     * Positive Audio, Book, and Ebook chips OR: the author has at least one
     * book with any selected format. A Without chip means no book has that
     * flag true. Unset flags are not holdings.
     */
    private void addAuthorLibrary(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Author> author,
            List<Predicate> parts,
            boolean audio, boolean paper, boolean ebook,
            boolean withoutAudio, boolean withoutPaper, boolean withoutEbook,
            String audioAttr, String paperAttr, String ebookAttr) {
        List<String> held = new ArrayList<>();
        if (audio) {
            held.add(audioAttr);
        }
        if (paper) {
            held.add(paperAttr);
        }
        if (ebook) {
            held.add(ebookAttr);
        }
        if (!held.isEmpty()) {
            parts.add(cb.exists(authorBooksWithAnyFlag(cb, query, author, held)));
        }
        if (withoutAudio) {
            parts.add(cb.not(cb.exists(authorBooks(cb, query, author, audioAttr))));
        }
        if (withoutPaper) {
            parts.add(cb.not(cb.exists(authorBooks(cb, query, author, paperAttr))));
        }
        if (withoutEbook) {
            parts.add(cb.not(cb.exists(authorBooks(cb, query, author, ebookAttr))));
        }
    }

    private Subquery<Integer> authorBooksWithAnyFlag(HibernateCriteriaBuilder cb, AbstractQuery<?> query,
            Root<Author> author, List<String> trueFlags) {
        Subquery<Integer> books = query.subquery(Integer.class);
        Root<Title> book = books.from(Title.class);
        books.select(cb.literal(1));
        List<Predicate> arms = new ArrayList<>();
        for (String flag : trueFlags) {
            arms.add(cb.isTrue(book.get(flag)));
        }
        books.where(cb.equal(book.get("author"), author), or(cb, arms));
        return books;
    }

    private Subquery<Integer> authorBooks(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Author> author,
            String trueFlag) {
        Subquery<Integer> books = query.subquery(Integer.class);
        Root<Title> book = books.from(Title.class);
        books.select(cb.literal(1));
        if (trueFlag == null) {
            books.where(cb.equal(book.get("author"), author));
        } else {
            books.where(cb.equal(book.get("author"), author), cb.isTrue(book.get(trueFlag)));
        }
        return books;
    }

    private Subquery<Integer> authorPhotos(HibernateCriteriaBuilder cb, AbstractQuery<?> query, Root<Author> author) {
        Subquery<Integer> photos = query.subquery(Integer.class);
        Root<Photo> photo = photos.from(Photo.class);
        photos.select(cb.literal(1));
        photos.where(cb.equal(photo.get("author"), author), cb.isNull(photo.get("book")));
        return photos;
    }

    private Predicate idsAndName(HibernateCriteriaBuilder cb, Root<Author> author, List<Long> ids, String query) {
        List<Predicate> parts = new ArrayList<>();
        parts.add(idsIn(cb, author.get("id"), ids));
        if (query != null && !query.isEmpty()) {
            parts.add(nameContains(cb, author, query));
        }
        return and(cb, parts);
    }

    private void addBookText(HibernateCriteriaBuilder cb, Root<Title> book, Join<Title, Author> author,
            BookCatalogFilter filter, boolean matchAuthorName, List<Predicate> parts) {
        String text = text(filter == null ? null : filter.query);
        if (text.isEmpty()) {
            return;
        }
        parts.add(bookText(cb, book, author, text, matchAuthorName));
    }

    private Predicate bookText(HibernateCriteriaBuilder cb, Root<Title> book, Join<Title, Author> author, String text,
            boolean matchAuthorName) {
        List<Predicate> parts = new ArrayList<>();
        parts.add(contains(cb, book.get("title"), text));
        parts.add(contains(cb, cb.coalesce(joinedArray(cb, book, "alternateTitles"), ""), text));
        for (String attribute : List.of(
                "additionalAuthors",
                "liturgicalSeason",
                "feastDay",
                "massPart",
                "chantModeMeter",
                "metricalIndex",
                "tuneCopyrightStatus",
                "lyricsCopyrightStatus",
                "scoreFormatsAndNotation",
                "satb")) {
            parts.add(contains(cb, cb.coalesce(joinedArray(cb, book, attribute), ""), text));
        }
        if (matchAuthorName && author != null) {
            parts.add(contains(cb, cb.coalesce(author.get("name"), ""), text));
            parts.add(contains(cb, cb.coalesce(joinedArray(cb, author, "alternateNames"), ""), text));
        }
        parts.add(contains(cb, approvalSearchText(cb, book), text));
        return or(cb, parts);
    }

    /** JSON text of the approval list, or an empty string when the title has none. */
    private Expression<String> approvalSearchText(HibernateCriteriaBuilder cb, Root<Title> book) {
        return cb.sql("coalesce(cast(? as text), '')", String.class, book.get("ecclesiasticalApprovals"));
    }

    private Predicate nameContains(HibernateCriteriaBuilder cb, Path<?> author, String text) {
        return cb.or(
                contains(cb, author.get("name"), text),
                contains(cb, cb.coalesce(joinedArray(cb, author, "alternateNames"), ""), text));
    }

    private Expression<String> joinedArray(HibernateCriteriaBuilder cb, Path<?> owner, String attribute) {
        return cb.function("array_to_string", String.class, owner.get(attribute), cb.literal("||"));
    }

    private Predicate contains(HibernateCriteriaBuilder cb, Expression<String> field, String text) {
        Expression<String> pattern = cb.lower(cb.concat("%", cb.concat(cb.literal(text), "%")));
        return cb.like(cb.lower(field), pattern);
    }

    /** Null, empty, or whitespace-only. */
    private Predicate blankText(HibernateCriteriaBuilder cb, Path<String> field) {
        return cb.or(cb.isNull(field), cb.equal(cb.trim(field), ""));
    }

    /**
     * No approval list. A missing value, JSON null, a non-array, or {@code []} matches.
     * A non-empty array does not.
     */
    private Predicate noEcclesiasticalApprovals(HibernateCriteriaBuilder cb, Root<Title> book) {
        return cb.isTrue(cb.sql(
                "(jsonb_typeof(?) is distinct from 'array' or ? = '[]'::jsonb)",
                Boolean.class,
                book.get("ecclesiasticalApprovals"),
                book.get("ecclesiasticalApprovals")));
    }

    private Predicate grokipediaMissing(HibernateCriteriaBuilder cb, Path<String> url) {
        return cb.or(cb.isNull(url), cb.equal(url, ""), cb.equal(url, "-"));
    }

    private Predicate grokipediaPresent(HibernateCriteriaBuilder cb, Path<String> url) {
        return cb.and(cb.isNotNull(url), cb.notEqual(url, ""), cb.notEqual(url, "-"));
    }

    /**
     * Selected formats OR. Without chips AND, and a null flag matches Without
     * the same way false does.
     */
    private void addLibraryHoldings(HibernateCriteriaBuilder cb, Root<Title> book, List<Predicate> parts,
            boolean audio, boolean paper, boolean ebook,
            boolean withoutAudio, boolean withoutPaper, boolean withoutEbook,
            String audioAttr, String paperAttr, String ebookAttr) {
        List<Predicate> formats = new ArrayList<>();
        if (audio) {
            formats.add(cb.isTrue(book.get(audioAttr)));
        }
        if (paper) {
            formats.add(cb.isTrue(book.get(paperAttr)));
        }
        if (ebook) {
            formats.add(cb.isTrue(book.get(ebookAttr)));
        }
        if (!formats.isEmpty()) {
            parts.add(or(cb, formats));
        }
        if (withoutAudio) {
            parts.add(notHeld(cb, book.get(audioAttr)));
        }
        if (withoutPaper) {
            parts.add(notHeld(cb, book.get(paperAttr)));
        }
        if (withoutEbook) {
            parts.add(notHeld(cb, book.get(ebookAttr)));
        }
    }

    private Predicate notHeld(HibernateCriteriaBuilder cb, Path<?> flag) {
        @SuppressWarnings("unchecked")
        Expression<Boolean> value = (Expression<Boolean>) flag;
        return cb.or(cb.isNull(value), cb.isFalse(value));
    }

    private Predicate idsIn(HibernateCriteriaBuilder cb, Expression<?> id, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return cb.disjunction();
        }
        return id.in(ids);
    }

    private static void applyOrders(CriteriaQuery<?> query, List<Order> orders) {
        if (!orders.isEmpty()) {
            query.orderBy(orders);
        }
    }

    private LocalDateTime priceCutoff(BookCatalogFilter filter) {
        if (filter.priceOlderCutoff != null) {
            return filter.priceOlderCutoff;
        }
        int days = filter.priceOlderDays > 0 ? filter.priceOlderDays : DEFAULT_PRICE_OLDER_DAYS;
        return LocalDateTime.now(ZoneOffset.UTC).minusDays(days);
    }

    private static String text(String query) {
        return query == null ? "" : query.trim();
    }

    @SuppressWarnings("unchecked")
    private Expression<String> castToString(HibernateCriteriaBuilder cb, Path<?> path) {
        return cb.cast((JpaExpression<Object>) path, String.class);
    }

    private List<Order> pageableOrders(HibernateCriteriaBuilder cb, Root<?> root, Pageable pageable) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return List.of();
        }
        List<Order> orders = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            Path<Object> path = root.get(order.getProperty());
            orders.add(order.isAscending() ? cb.asc(path) : cb.desc(path));
        }
        return orders;
    }

    private Predicate and(HibernateCriteriaBuilder cb, List<Predicate> parts) {
        if (parts.isEmpty()) {
            return cb.conjunction();
        }
        return cb.and(parts.toArray(Predicate[]::new));
    }

    private Predicate or(HibernateCriteriaBuilder cb, List<Predicate> parts) {
        if (parts.isEmpty()) {
            return cb.disjunction();
        }
        return cb.or(parts.toArray(Predicate[]::new));
    }

    private <T> Page<T> page(CriteriaQuery<T> dataQuery, CriteriaQuery<Long> countQuery, Pageable pageable) {
        var data = entityManager.createQuery(dataQuery);
        if (pageable.isPaged()) {
            data.setFirstResult((int) pageable.getOffset());
            data.setMaxResults(pageable.getPageSize());
        }
        List<T> content = data.getResultList();
        long total = entityManager.createQuery(countQuery).getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }

    private HibernateCriteriaBuilder builder() {
        return (HibernateCriteriaBuilder) entityManager.getCriteriaBuilder();
    }

    private static Long asLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private record DatedSummary(Long id, LocalDateTime lastModified, LocalDateTime dateAddedToLibrary)
            implements BookRepository.DatedBookSummaryProjection {
        @Override
        public Long getId() {
            return id;
        }

        @Override
        public LocalDateTime getLastModified() {
            return lastModified;
        }

        @Override
        public LocalDateTime getDateAddedToLibrary() {
            return dateAddedToLibrary;
        }
    }

    private record NamedSummary(Long id, LocalDateTime lastModified, String name)
            implements AuthorRepository.NamedAuthorSummaryProjection {
        @Override
        public Long getId() {
            return id;
        }

        @Override
        public LocalDateTime getLastModified() {
            return lastModified;
        }

        @Override
        public String getName() {
            return name;
        }
    }
}
