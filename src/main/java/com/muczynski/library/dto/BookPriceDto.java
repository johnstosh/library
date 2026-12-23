/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.dto;

import com.muczynski.library.domain.BookCoverType;
import com.muczynski.library.domain.ItemType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookPriceDto {
    private Long id;
    private Long bookId;
    private String bookTitle;
    private String author;
    /** Names used in the title preview when the author is blank. */
    private List<String> additionalAuthors;
    /** Catalog item type of the priced title. Null when the price has no book. */
    private ItemType itemType;
    /** True when the priced title is an electronic resource. */
    private Boolean electronicResource;
    private List<String> massPart;
    private List<String> liturgicalSeason;
    private Long sellerId;
    private String sellerName;
    private BookCoverType cover;
    private BigDecimal priceDollars;
    private BigDecimal shippingDollars;
    private BigDecimal totalDollars;
    private String condition;
    private LocalDateTime lookedUpAt;
    private String detailsUrl;
    private String lookupError;
    private LocalDateTime lastModified;
}
