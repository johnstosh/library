/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;

import com.muczynski.library.domain.BookStatus;
import com.muczynski.library.dto.BookAvailabilityStatsDto;
import com.muczynski.library.dto.DatabaseStatsDto;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.BookPriceRepository;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.BranchRepository;
import com.muczynski.library.repository.FavoriteRepository;
import com.muczynski.library.repository.LoanRepository;
import com.muczynski.library.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImportServiceTest {

    @Mock
    private BookRepository bookRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private AuthorRepository authorRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private BookPriceRepository bookPriceRepository;

    @InjectMocks
    private ImportService importService;

    @Test
    void getDatabaseStats_CountsFavoriteRowsAndUniqueBooksWithValidPrices() {
        when(branchRepository.count()).thenReturn(1L);
        when(bookRepository.count()).thenReturn(10L);
        when(authorRepository.count()).thenReturn(5L);
        when(userRepository.count()).thenReturn(3L);
        when(loanRepository.count()).thenReturn(2L);
        when(favoriteRepository.count()).thenReturn(7L);
        when(bookPriceRepository.countDistinctBooksWithValidPrices()).thenReturn(4L);
        when(bookRepository.countLiterature()).thenReturn(7L);
        when(bookRepository.countByItemType(com.muczynski.library.domain.ItemType.MUSIC)).thenReturn(2L);
        when(bookRepository.countByItemType(com.muczynski.library.domain.ItemType.ART)).thenReturn(1L);
        when(bookRepository.countGroupedByTypeAndLanguage()).thenReturn(java.util.List.of(
                new Object[]{com.muczynski.library.domain.ItemType.LITERATURE, "English", 6L},
                new Object[]{null, "English", 1L},
                new Object[]{com.muczynski.library.domain.ItemType.MUSIC, "Latin", 2L},
                new Object[]{com.muczynski.library.domain.ItemType.ART, "English", 1L}));

        DatabaseStatsDto stats = importService.getDatabaseStats();

        assertEquals(1L, stats.getBranchCount());
        assertEquals(10L, stats.getBookCount());
        assertEquals(5L, stats.getAuthorCount());
        assertEquals(3L, stats.getUserCount());
        assertEquals(2L, stats.getLoanCount());
        assertEquals(7L, stats.getFavoriteCount());
        assertEquals(4L, stats.getPriceCount());
        assertEquals(7L, stats.getLiteratureCount());
        assertEquals(2L, stats.getMusicCount());
        assertEquals(1L, stats.getArtCount());
        assertEquals(1, stats.getLiteratureByLanguage().size());
        assertEquals("English", stats.getLiteratureByLanguage().get(0).getLanguage());
        assertEquals(7L, stats.getLiteratureByLanguage().get(0).getCount());
        assertEquals("Latin", stats.getMusicByLanguage().get(0).getLanguage());
        assertEquals(2L, stats.getMusicByLanguage().get(0).getCount());
        verify(bookPriceRepository).countDistinctBooksWithValidPrices();
        verify(bookPriceRepository, never()).count();
        verify(favoriteRepository).count();
    }

    @Test
    void getAvailabilityStats_MapsRepositoryCountsToNamedFields() {
        when(bookRepository.countByElectronicResourceTrue()).thenReturn(3L);
        when(bookRepository.countWithCallNumber()).thenReturn(8L);
        when(bookRepository.countWithFreeOnlineText()).thenReturn(7L);
        when(bookRepository.countWithFreeOnlineAudio()).thenReturn(2L);
        when(bookRepository.countByStatus(BookStatus.WITHDRAWN)).thenReturn(1L);
        when(bookRepository.countByStatus(BookStatus.REQUESTED)).thenReturn(9L);
        when(bookRepository.countAvailableAtYdl()).thenReturn(5L);
        when(bookRepository.countByYdlPaperAvailableTrue()).thenReturn(2L);
        when(bookRepository.countByYdlEbookAvailableTrue()).thenReturn(4L);
        when(bookRepository.countByYdlAudioAvailableTrue()).thenReturn(1L);
        when(bookRepository.countAvailableAtEmu()).thenReturn(6L);
        when(bookRepository.countByEmuPaperAvailableTrue()).thenReturn(3L);
        when(bookRepository.countByEmuEbookAvailableTrue()).thenReturn(2L);
        when(bookRepository.countByEmuAudioAvailableTrue()).thenReturn(1L);

        BookAvailabilityStatsDto stats = importService.getAvailabilityStats();

        assertEquals(3L, stats.getElectronicResource());
        assertEquals(8L, stats.getHasCallNumber());
        assertEquals(7L, stats.getHasFreeOnlineText());
        assertEquals(2L, stats.getHasFreeOnlineAudio());
        assertEquals(1L, stats.getWithdrawn());
        assertEquals(9L, stats.getRequested());
        assertEquals(5L, stats.getAvailableAtYdl());
        assertEquals(2L, stats.getYdlPaper());
        assertEquals(4L, stats.getYdlEbook());
        assertEquals(1L, stats.getYdlAudio());
        assertEquals(6L, stats.getAvailableAtEmu());
        assertEquals(3L, stats.getEmuPaper());
        assertEquals(2L, stats.getEmuEbook());
        assertEquals(1L, stats.getEmuAudio());
        verify(bookRepository, never()).findAll();
    }
}
