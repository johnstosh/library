/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service.duplicate;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.EcclesiasticalApproval;
import com.muczynski.library.domain.EcclesiasticalApprovals;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.BookPrice;
import com.muczynski.library.domain.Favorite;
import com.muczynski.library.domain.Loan;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;

/**
 * Before-state stored on a Duplicate Titles action row so Undo can rebuild it.
 */
public final class DuplicateTitleSnapshots {

    private DuplicateTitleSnapshots() {
    }

    @Data
    @NoArgsConstructor
    public static class Payload {
        private String kind;
        private AuthorState keeperAuthor;
        private AuthorState sourceAuthor;
        private List<Long> movedBookIds = new ArrayList<>();
        private List<Long> movedAuthorPhotoIds = new ArrayList<>();
        private List<Long> movedAuthorFavoriteIds = new ArrayList<>();
        private BookState keeperBook;
        private BookState deletedBook;
        private List<Long> movedPhotoIds = new ArrayList<>();
        private List<Long> movedLoanIds = new ArrayList<>();
        private List<Long> movedPriceIds = new ArrayList<>();
        private List<Long> movedFavoriteIds = new ArrayList<>();
        private List<LoanState> removedLoans = new ArrayList<>();
        private List<PriceState> removedPrices = new ArrayList<>();
        private List<FavoriteState> removedFavorites = new ArrayList<>();
        private Long fixBookAId;
        private String fixBookATitle;
        @JsonDeserialize(using = StringOrListDeserializer.class)
        private List<String> fixBookAAlternate;
        private Long fixBookBId;
        private String fixBookBTitle;
        @JsonDeserialize(using = StringOrListDeserializer.class)
        private List<String> fixBookBAlternate;
    }

    @Data
    @NoArgsConstructor
    public static class AuthorState {
        private Long id;
        private String name;
        private List<String> alternateNames;
        private LocalDate dateOfBirth;
        private LocalDate dateOfDeath;
        private String religiousAffiliation;
        private String birthCountry;
        private String nationality;
        private String biographicalEssay;
        private String grokipediaUrl;
        private List<com.muczynski.library.domain.RejectedUrl> invalidGrokipediaUrls;

        static AuthorState from(Author author) {
            AuthorState state = new AuthorState();
            state.id = author.getId();
            state.name = author.getName();
            state.alternateNames = author.getAlternateNames() == null
                    ? null : new ArrayList<>(author.getAlternateNames());
            state.dateOfBirth = author.getDateOfBirth();
            state.dateOfDeath = author.getDateOfDeath();
            state.religiousAffiliation = author.getReligiousAffiliation();
            state.birthCountry = author.getBirthCountry();
            state.nationality = author.getNationality();
            state.biographicalEssay = author.getBiographicalEssay();
            state.grokipediaUrl = author.getGrokipediaUrl();
            state.invalidGrokipediaUrls = author.getInvalidGrokipediaUrls() == null
                    ? null : new ArrayList<>(author.getInvalidGrokipediaUrls());
            return state;
        }
    }

    @Data
    @NoArgsConstructor
    public static class BookState {
        private Long id;
        private String title;
        @JsonDeserialize(using = StringOrListDeserializer.class)
        @JsonAlias("alternateTitle")
        private List<String> alternateTitles;
        private Integer publicationYear;
        private String publisher;
        private String plotEssay;
        private String incipit;
        private String firstLineLocation;
        private String explicit;
        private String relatedWorks;
        private MonthDay relatedFeastDay;
        private String relatedFeastDayExplanation;
        private String mainCharacterSex;
        private String detailedDescription;
        private String grokipediaUrl;
        private List<com.muczynski.library.domain.RejectedUrl> invalidGrokipediaUrls;
        private String freeTextUrl;
        private List<com.muczynski.library.domain.RejectedUrl> invalidFreeTextUrls;
        private List<com.muczynski.library.domain.RejectedUrl> invalidFreeAudioUrls;
        private List<com.muczynski.library.domain.RejectedHolding> invalidHoldings;
        private LocalDateTime freeTextLastSearched;
        private LocalDateTime dateAddedToLibrary;
        private LocalDateTime lastModified;
        private String status;
        private String locNumber;
        private Boolean electronicResource;
        private String statusReason;
        private Boolean ydlAudioAvailable;
        private Boolean ydlPaperAvailable;
        private Boolean ydlEbookAvailable;
        private LocalDateTime ydlLastChecked;
        private String ydlLookupError;
        private Boolean emuAudioAvailable;
        private Boolean emuPaperAvailable;
        private Boolean emuEbookAvailable;
        private LocalDateTime emuLastChecked;
        private String emuLookupError;
        private Boolean aclaAudioAvailable;
        private Boolean aclaPaperAvailable;
        private Boolean aclaEbookAvailable;
        private LocalDateTime aclaLastChecked;
        private String aclaLookupError;
        private Boolean wccAudioAvailable;
        private Boolean wccPaperAvailable;
        private Boolean wccEbookAvailable;
        private LocalDateTime wccLastChecked;
        private String wccLookupError;
        private Boolean msuAudioAvailable;
        private Boolean msuPaperAvailable;
        private Boolean msuEbookAvailable;
        private LocalDateTime msuLastChecked;
        private String msuLookupError;
        private String readingDifficulty;
        private String binding;
        private String itemType;
        private String language;
        private List<String> additionalAuthors;
        private List<String> liturgicalSeason;
        private List<String> feastDay;
        private List<String> massPart;
        private List<String> chantModeMeter;
        private List<String> metricalIndex;
        private List<String> tuneCopyrightStatus;
        private List<String> lyricsCopyrightStatus;
        private List<String> scoreFormatsAndNotation;
        private List<String> satb;
        private List<EcclesiasticalApproval> ecclesiasticalApprovals;
        private Integer desireToPurchase;
        private Long authorId;
        private Long libraryId;
        private List<String> tags = new ArrayList<>();

        static BookState from(Title book) {
            BookState state = new BookState();
            state.id = book.getId();
            state.title = book.getTitle();
            state.alternateTitles = book.getAlternateTitles() == null
                    ? null : new ArrayList<>(book.getAlternateTitles());
            state.publicationYear = book.getPublicationYear();
            state.publisher = book.getPublisher();
            state.plotEssay = book.getPlotEssay();
            state.incipit = book.getIncipit();
            state.firstLineLocation = book.getFirstLineLocation();
            state.explicit = book.getExplicit();
            state.relatedWorks = book.getRelatedWorks();
            state.relatedFeastDay = book.getRelatedFeastDay();
            state.relatedFeastDayExplanation = book.getRelatedFeastDayExplanation();
            state.mainCharacterSex = book.getMainCharacterSex() == null
                    ? null : book.getMainCharacterSex().name();
            state.detailedDescription = book.getDetailedDescription();
            state.grokipediaUrl = book.getGrokipediaUrl();
            state.invalidGrokipediaUrls = book.getInvalidGrokipediaUrls() == null
                    ? null : new ArrayList<>(book.getInvalidGrokipediaUrls());
            state.freeTextUrl = book.getFreeTextUrl();
            state.invalidFreeTextUrls = book.getInvalidFreeTextUrls() == null
                    ? null : new ArrayList<>(book.getInvalidFreeTextUrls());
            state.invalidFreeAudioUrls = book.getInvalidFreeAudioUrls() == null
                    ? null : new ArrayList<>(book.getInvalidFreeAudioUrls());
            state.invalidHoldings = book.getInvalidHoldings() == null
                    ? null : new ArrayList<>(book.getInvalidHoldings());
            state.freeTextLastSearched = book.getFreeTextLastSearched();
            state.dateAddedToLibrary = book.getDateAddedToLibrary();
            state.lastModified = book.getLastModified();
            state.status = book.getStatus() == null ? null : book.getStatus().name();
            state.locNumber = book.getLocNumber();
            state.electronicResource = book.getElectronicResource();
            state.statusReason = book.getStatusReason();
            state.ydlAudioAvailable = book.getYdlAudioAvailable();
            state.ydlPaperAvailable = book.getYdlPaperAvailable();
            state.ydlEbookAvailable = book.getYdlEbookAvailable();
            state.ydlLastChecked = book.getYdlLastChecked();
            state.ydlLookupError = book.getYdlLookupError();
            state.emuAudioAvailable = book.getEmuAudioAvailable();
            state.emuPaperAvailable = book.getEmuPaperAvailable();
            state.emuEbookAvailable = book.getEmuEbookAvailable();
            state.emuLastChecked = book.getEmuLastChecked();
            state.emuLookupError = book.getEmuLookupError();
            state.aclaAudioAvailable = book.getAclaAudioAvailable();
            state.aclaPaperAvailable = book.getAclaPaperAvailable();
            state.aclaEbookAvailable = book.getAclaEbookAvailable();
            state.aclaLastChecked = book.getAclaLastChecked();
            state.aclaLookupError = book.getAclaLookupError();
            state.wccAudioAvailable = book.getWccAudioAvailable();
            state.wccPaperAvailable = book.getWccPaperAvailable();
            state.wccEbookAvailable = book.getWccEbookAvailable();
            state.wccLastChecked = book.getWccLastChecked();
            state.wccLookupError = book.getWccLookupError();
            state.msuAudioAvailable = book.getMsuAudioAvailable();
            state.msuPaperAvailable = book.getMsuPaperAvailable();
            state.msuEbookAvailable = book.getMsuEbookAvailable();
            state.msuLastChecked = book.getMsuLastChecked();
            state.msuLookupError = book.getMsuLookupError();
            state.readingDifficulty = book.getReadingDifficulty() == null
                    ? null : book.getReadingDifficulty().getKey();
            state.binding = book.getBinding() == null ? null : book.getBinding().name();
            state.itemType = book.getItemType() == null
                    ? com.muczynski.library.domain.ItemType.LITERATURE.getKey()
                    : book.getItemType().getKey();
            state.language = book.getLanguage();
            state.additionalAuthors = copyList(book.getAdditionalAuthors());
            state.liturgicalSeason = copyList(book.getLiturgicalSeason());
            state.feastDay = copyList(book.getFeastDay());
            state.massPart = copyList(book.getMassPart());
            state.chantModeMeter = copyList(book.getChantModeMeter());
            state.metricalIndex = copyList(book.getMetricalIndex());
            state.tuneCopyrightStatus = copyList(book.getTuneCopyrightStatus());
            state.lyricsCopyrightStatus = copyList(book.getLyricsCopyrightStatus());
            state.scoreFormatsAndNotation = copyList(book.getScoreFormatsAndNotation());
            state.satb = copyList(book.getSatb());
            state.ecclesiasticalApprovals = EcclesiasticalApprovals.copy(book.getEcclesiasticalApprovals());
            state.desireToPurchase = book.getDesireToPurchase();
            state.authorId = book.getAuthor() == null ? null : book.getAuthor().getId();
            state.libraryId = book.getLibrary() == null ? null : book.getLibrary().getId();
            state.tags = book.getTagsList() == null ? new ArrayList<>() : new ArrayList<>(book.getTagsList());
            return state;
        }

        private static List<String> copyList(List<String> values) {
            return values == null ? null : new ArrayList<>(values);
        }
    }

    @Data
    @NoArgsConstructor
    public static class LoanState {
        private Long id;
        private Long bookId;
        private Long userId;
        private LocalDate loanDate;
        private LocalDate dueDate;
        private LocalDate returnDate;
        private LocalDateTime lastModified;

        static LoanState from(Loan loan) {
            LoanState state = new LoanState();
            state.id = loan.getId();
            state.bookId = loan.getBook() == null ? null : loan.getBook().getId();
            state.userId = loan.getUser() == null ? null : loan.getUser().getId();
            state.loanDate = loan.getLoanDate();
            state.dueDate = loan.getDueDate();
            state.returnDate = loan.getReturnDate();
            state.lastModified = loan.getLastModified();
            return state;
        }
    }

    @Data
    @NoArgsConstructor
    public static class PriceState {
        private Long id;
        private Long bookId;
        private String cover;
        private BigDecimal priceDollars;
        private BigDecimal shippingDollars;
        private String condition;
        private LocalDateTime lookedUpAt;
        private String detailsUrl;
        private String lookupError;
        private LocalDateTime lastModified;

        static PriceState from(BookPrice price) {
            PriceState state = new PriceState();
            state.id = price.getId();
            state.bookId = price.getBook() == null ? null : price.getBook().getId();
            state.cover = price.getCover() == null ? null : price.getCover().name();
            state.priceDollars = price.getPriceDollars();
            state.shippingDollars = price.getShippingDollars();
            state.condition = price.getCondition();
            state.lookedUpAt = price.getLookedUpAt();
            state.detailsUrl = price.getDetailsUrl();
            state.lookupError = price.getLookupError();
            state.lastModified = price.getLastModified();
            return state;
        }
    }

    @Data
    @NoArgsConstructor
    public static class FavoriteState {
        private Long id;
        private Long userId;
        private Long bookId;
        private Long authorId;
        private String listName;
        private LocalDateTime lastModified;

        static FavoriteState from(Favorite favorite) {
            FavoriteState state = new FavoriteState();
            state.id = favorite.getId();
            state.userId = favorite.getUser() == null ? null : favorite.getUser().getId();
            state.bookId = favorite.getBook() == null ? null : favorite.getBook().getId();
            state.authorId = favorite.getAuthor() == null ? null : favorite.getAuthor().getId();
            state.listName = favorite.getListName();
            state.lastModified = favorite.getLastModified();
            return state;
        }
    }
}
