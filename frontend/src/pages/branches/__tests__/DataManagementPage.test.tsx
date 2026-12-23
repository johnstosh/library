// (c) Copyright 2025 by Muczynski
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import { DataManagementPage } from '../DataManagementPage'

const {
  dismissDuplicatePair,
  restoreDuplicatePair,
  mergeAuthors,
  undoAuthorMerge,
  mergeTitles,
  undoTitleMerge,
  fixTitles,
  undoFixTitles,
  duplicateFindResult,
  previewChicago,
  applyChicago,
  undoChicagoTitles,
  fetchChicagoUndoable,
  fetchGrokipediaCandidateIds,
  previewGrokipedia,
  applyGrokipedia,
  undoGrokipedia,
  fetchGrokipediaUndoable,
  fetchGrokipediaAuthorCandidateIds,
  previewGrokipediaAuthors,
  applyGrokipediaAuthors,
  undoGrokipediaAuthors,
  fetchGrokipediaAuthorUndoable,
  fetchFreeTextCandidateIds,
  searchFreeText,
} = vi.hoisted(() => ({
  dismissDuplicatePair: vi.fn().mockResolvedValue(undefined),
  restoreDuplicatePair: vi.fn().mockResolvedValue(undefined),
  mergeAuthors: vi.fn().mockResolvedValue({
    actionId: 11,
    actionKind: 'MERGE_AUTHORS',
    summary: 'Authors merged.',
  }),
  undoAuthorMerge: vi.fn().mockResolvedValue({
    actionId: 12,
    actionKind: 'UNDO_MERGE_AUTHORS',
    summary: 'Authors restored.',
  }),
  mergeTitles: vi.fn().mockResolvedValue({
    actionId: 13,
    actionKind: 'MERGE_TITLES',
    summary: 'Titles merged.',
  }),
  undoTitleMerge: vi.fn().mockResolvedValue({
    actionId: 14,
    actionKind: 'UNDO_MERGE_TITLES',
    summary: 'Titles restored.',
  }),
  fixTitles: vi.fn().mockResolvedValue({
    actionId: 15,
    actionKind: 'FIX_TITLES',
    summary: 'Titles fixed.',
  }),
  undoFixTitles: vi.fn().mockResolvedValue({
    actionId: 16,
    actionKind: 'UNDO_FIX_TITLES',
    summary: 'Titles put back.',
  }),
  duplicateFindResult: {
    pairs: [] as Array<Record<string, unknown>>,
    booksScanned: 10,
    representativesCompared: 9,
    message: '1 pairs found.',
  },
  previewChicago: vi.fn().mockResolvedValue({
    booksScanned: 2,
    changeCount: 1,
    changes: [{ bookId: 7, title: 'the hobbit', before: 'the hobbit', after: 'The Hobbit' }],
    skipped: [{ bookId: 8, title: 'the silmarillion', before: 'the silmarillion', after: 'The Silmarillion', reason: 'Chicago form "The Silmarillion" is already used by another title' }],
    message: '1 title will change. 1 title was left alone because the Chicago form is already used.',
  }),
  applyChicago: vi.fn().mockResolvedValue({
    actionId: 41,
    actionKind: 'CHICAGO_TITLES',
    applied: 1,
    skipped: 0,
    message: 'Rewrote 1 title into Chicago title case.',
    changes: [{ bookId: 7, title: 'the hobbit', before: 'the hobbit', after: 'The Hobbit' }],
    skippedChanges: [],
  }),
  undoChicagoTitles: vi.fn().mockResolvedValue({
    actionId: 42,
    applied: 1,
    skipped: 0,
    message: 'Restored 1 book.',
    changes: [{ bookId: 7, before: 'The Hobbit', after: 'the hobbit' }],
    skippedChanges: [],
  }),
  fetchChicagoUndoable: vi.fn().mockResolvedValue({ actionId: null }),
  fetchGrokipediaCandidateIds: vi.fn().mockResolvedValue({ bookIds: [3, 4] }),
  previewGrokipedia: vi.fn().mockResolvedValue({
    booksScanned: 2,
    changeCount: 1,
    changes: [{ bookId: 3, title: 'The Hobbit', before: '', after: 'https://grokipedia.com/page/The_Hobbit' }],
    skipped: [],
    message: '1 book would gain a Grokipedia URL.',
  }),
  applyGrokipedia: vi.fn().mockResolvedValue({
    actionId: 51,
    applied: 1,
    skipped: 0,
    message: 'Added a Grokipedia URL on 1 book.',
    changes: [{ bookId: 3, title: 'The Hobbit', before: null, after: 'https://grokipedia.com/page/The_Hobbit' }],
    skippedChanges: [],
  }),
  undoGrokipedia: vi.fn().mockResolvedValue({
    actionId: 52,
    applied: 1,
    skipped: 0,
    message: 'Restored 1 book.',
    changes: [],
    skippedChanges: [],
  }),
  fetchGrokipediaUndoable: vi.fn().mockResolvedValue({ actionId: null }),
  fetchGrokipediaAuthorCandidateIds: vi.fn().mockResolvedValue({ authorIds: [8] }),
  previewGrokipediaAuthors: vi.fn().mockResolvedValue({
    booksScanned: 1,
    changeCount: 1,
    changes: [{
      authorId: 8,
      title: 'Jane Austen',
      before: 'https://grokipedia.com/page/Jane_Austen',
      after: 'https://grokipedia.com/page/Jane_Austen https://grokipedia.com/page/Jane_Austen_novelist',
      added: 'https://grokipedia.com/page/Jane_Austen_novelist',
    }],
    skipped: [],
    message: '1 author would gain a Grokipedia link.',
  }),
  applyGrokipediaAuthors: vi.fn().mockResolvedValue({
    actionId: 71,
    applied: 1,
    skipped: 0,
    message: 'Added Grokipedia links on 1 author.',
    changes: [{ authorId: 8, title: 'Jane Austen', added: 'https://grokipedia.com/page/Jane_Austen_novelist' }],
    skippedChanges: [],
  }),
  undoGrokipediaAuthors: vi.fn().mockResolvedValue({
    actionId: 72,
    applied: 1,
    skipped: 0,
    message: 'Restored 1 author.',
    changes: [],
    skippedChanges: [],
  }),
  fetchGrokipediaAuthorUndoable: vi.fn().mockResolvedValue({ actionId: null }),
  fetchFreeTextCandidateIds: vi.fn().mockResolvedValue({ bookIds: [9] }),
  searchFreeText: vi.fn().mockResolvedValue({
    booksScanned: 1,
    changeCount: 1,
    changes: [{ bookId: 9, title: 'The Hobbit', before: 'https://a.example/old', after: 'https://a.example/old https://b.example/new', added: 'https://b.example/new' }],
    skipped: [],
    message: '1 title gained a free-text link.',
  }),
}))

vi.mock('@/api/data-management', () => ({
  exportJsonData: vi.fn(),
  useImportJsonData: () => ({
    mutateAsync: vi.fn(),
    isPending: false,
    progress: { percentage: 0, bytesRead: 0, totalBytes: 0, isImporting: false },
  }),
  useDatabaseStats: () => ({
    data: {
      branchCount: 1,
      bookCount: 10,
      authorCount: 5,
      userCount: 3,
      loanCount: 2,
      favoriteCount: 7,
      priceCount: 4,
      literatureCount: 6,
      musicCount: 3,
      artCount: 1,
      literatureByLanguage: [
        { language: 'English', count: 6 },
        { language: 'Latin', count: 2 },
      ],
      musicByLanguage: [
        { language: 'German', count: 4 },
        { language: 'Latin', count: 2 },
        { language: '', count: 1 },
      ],
    },
  }),
  usePhotoExportStats: () => ({
    data: { total: 0 },
  }),
  useLabelCounts: () => ({
    data: [],
  }),
  useAvailabilityStats: () => ({
    data: {
      electronicResource: 1,
      hasCallNumber: 8,
      hasFreeOnlineText: 2,
      hasFreeOnlineAudio: 1,
      withdrawn: 1,
      requested: 1,
      availableAtYdl: 3,
      ydlPaper: 1,
      ydlEbook: 1,
      ydlAudio: 1,
      availableAtEmu: 2,
      emuPaper: 1,
      emuEbook: 1,
      emuAudio: 0,
      availableAtAcla: 2,
      aclaPaper: 1,
      aclaEbook: 1,
      aclaAudio: 0,
      availableAtWcc: 1,
      wccPaper: 1,
      wccEbook: 0,
      wccAudio: 0,
      availableAtMsu: 1,
      msuPaper: 1,
      msuEbook: 0,
      msuAudio: 0,
    },
    isLoading: false,
  }),
  usePhotoZipParts: () => ({
    data: [],
    isLoading: false,
    isError: false,
  }),
  // Maintenance mocks for Issue #347 - full shape to prevent render errors in useMutation
  useRecalcIllegalGenres: () => ({
    mutateAsync: vi.fn().mockResolvedValue({
      booksAffected: 3,
      message: '3 title(s) have illegal or mismatched genre tags.',
      changes: [
        { kind: 'DROP', summary: '4 titles drop not-a-genre' },
        { kind: 'CHANGE', summary: 'The Hobbit and The Silmarillion get children changed to childrens' },
      ],
    }),
    isPending: false,
  }),
  useCleanupIllegalGenres: () => ({
    mutateAsync: vi.fn().mockResolvedValue({
      booksAffected: 0,
      booksScanned: 42,
      booksUpdated: 5,
      pluralCorrections: 7,
      illegalRemoved: 12,
      actionId: 81,
      message: 'Scanned 42 books. Updated 5. Corrected 7 plural/spelling variants. Removed 12 illegal tags.',
    }),
    isPending: false,
  }),
  fetchIllegalGenresUndoable: vi.fn().mockResolvedValue({ actionId: null }),
  undoIllegalGenres: vi.fn().mockResolvedValue({
    booksAffected: 0,
    booksUpdated: 5,
    message: 'Restored 5 books.',
    changes: [],
  }),
  // Duplicate titles mocks for Issue #351
  useFindDuplicateTitles: () => ({
    mutateAsync: vi.fn().mockImplementation(async () => ({
      ...duplicateFindResult,
      pairs: duplicateFindResult.pairs.map((pair) => ({ ...pair })),
    })),
    isPending: false,
  }),
  useDismissDuplicateTitlePair: () => ({
    mutateAsync: dismissDuplicatePair,
    isPending: false,
  }),
  useRestoreDuplicateTitlePair: () => ({
    mutateAsync: restoreDuplicatePair,
    isPending: false,
  }),
  useMergeDuplicateTitleAuthors: () => ({
    mutateAsync: mergeAuthors,
    isPending: false,
  }),
  useUndoDuplicateTitleAuthorMerge: () => ({
    mutateAsync: undoAuthorMerge,
    isPending: false,
  }),
  useMergeDuplicateTitles: () => ({
    mutateAsync: mergeTitles,
    isPending: false,
  }),
  useUndoDuplicateTitleMerge: () => ({
    mutateAsync: undoTitleMerge,
    isPending: false,
  }),
  useFixDuplicateTitles: () => ({
    mutateAsync: fixTitles,
    isPending: false,
  }),
  useUndoDuplicateTitleFix: () => ({
    mutateAsync: undoFixTitles,
    isPending: false,
  }),
  previewChicago,
  applyChicago,
  undoChicago: undoChicagoTitles,
  fetchChicagoUndoable,
  fetchGrokipediaCandidateIds,
  previewGrokipedia,
  applyGrokipedia,
  undoGrokipedia,
  fetchGrokipediaUndoable,
  fetchGrokipediaAuthorCandidateIds,
  previewGrokipediaAuthors,
  applyGrokipediaAuthors,
  undoGrokipediaAuthors,
  fetchGrokipediaAuthorUndoable,
  fetchFreeTextCandidateIds,
  searchFreeText,
}))

vi.mock('@/api/branches', () => ({
  useBranches: () => ({
    data: [],
  }),
}))

vi.mock('@/api/favorites', () => ({
  useFavoriteStats: () => ({
    data: [
      { listName: 'Have Read', bookCount: 4, authorCount: 1 },
      { listName: 'Want to Read', bookCount: 2, authorCount: 0 },
    ],
    isLoading: false,
  }),
}))

vi.mock('@/api/photos', () => ({
  useImportPhotosFromZipChunked: () => ({
    progress: {
      mbSent: 0,
      totalMb: 0,
      percentage: 0,
      imagesProcessed: 0,
      imagesSuccess: 0,
      imagesFailure: 0,
      imagesSkipped: 0,
      isUploading: false,
    },
    mutateAsync: vi.fn(),
    isPending: false,
  }),
}))

function renderPage() {
  return render(
    <MemoryRouter>
      <DataManagementPage />
    </MemoryRouter>
  )
}

describe('DataManagementPage Titles Availability', () => {
  it('uses a single column on phone and does not truncate in-library labels', () => {
    renderPage()

    const grid = screen.getByTestId('availability-stats-grid')
    expect(grid).toHaveClass('grid-cols-1')
    expect(grid).not.toHaveClass('grid-cols-2')

    const inLibrary = screen.getByTestId('availability-count-in-library')
    expect(inLibrary).toHaveTextContent('In-library materials')

    const label = inLibrary.querySelector('span')
    expect(label).not.toBeNull()
    expect(label!.className.split(/\s+/)).not.toContain('truncate')
  })
})

describe('DataManagementPage Favorites Statistics', () => {
  it('lists favorite counts split by books and authors', () => {
    renderPage()

    expect(screen.getByTestId('favorite-stats-section')).toHaveTextContent('Favorites Statistics')
    expect(screen.getByTestId('favorite-stat-Have Read')).toHaveTextContent('Have Read')
    expect(screen.getByTestId('favorite-stat-books-Have Read')).toHaveTextContent('4 titles')
    expect(screen.getByTestId('favorite-stat-authors-Have Read')).toHaveTextContent('1 authors')
  })
})

function compactRows(testId: string) {
  return screen.getAllByTestId(testId).map((row) =>
    Array.from(row.querySelectorAll('span'))
      .map((span) => span.textContent?.trim() ?? '')
      .join(' '),
  )
}

function sectionBar(name: string) {
  const heading = screen.getByRole('heading', { name })
  return heading.parentElement?.parentElement?.parentElement ?? null
}

describe('DataManagementPage section layout', () => {
  it('places language sections above Titles by Genre and uses one green bar', () => {
    renderPage()

    const music = screen.getByTestId('music-by-language')
    const literature = screen.getByTestId('literature-by-language')
    const genre = screen.getByRole('heading', { name: 'Titles by Genre' })

    expect(music.compareDocumentPosition(literature) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(literature.compareDocumentPosition(genre) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()

    for (const name of [
      'Database Export/Import',
      'Photo Export/Import',
      'Music by Language',
      'Literature by Language',
      'Titles by Genre',
      'Titles Availability',
      'Favorites Statistics',
      'Duplicate Titles',
      'Maintenance',
    ]) {
      const bar = sectionBar(name)
      expect(bar).toHaveClass('bg-green-700')
      expect(bar?.className ?? '').not.toMatch(/bg-(primary|purple|teal|rose|amber|indigo)-/)
    }
  })
})

describe('DataManagementPage database statistics', () => {
  it('shows Favorites after Loans and before Prices', () => {
    renderPage()

    const loans = screen.getByTestId('stat-loans')
    const favorites = screen.getByTestId('stat-favorites')
    const prices = screen.getByTestId('stat-prices')

    expect(favorites).toHaveTextContent('7')
    expect(favorites).toHaveTextContent('Favorites')
    expect(prices).toHaveTextContent('4')
    expect(prices).toHaveTextContent('Prices')
    expect(screen.getByTestId('stat-literature')).toHaveTextContent('6')
    expect(screen.getByTestId('stat-literature')).toHaveTextContent('Literature')
    expect(screen.getByTestId('database-stats').contains(screen.getByTestId('literature-by-language'))).toBe(false)
    expect(screen.getByTestId('literature-by-language')).toHaveTextContent('Literature by Language')
    expect(screen.getByTestId('literature-by-language')).toHaveTextContent('English')
    expect(screen.getByTestId('literature-by-language')).toHaveTextContent('6')
    expect(compactRows('literature-by-language-row')).toEqual(['English 6', 'Latin 2'])
    expect(screen.getByTestId('music-by-language')).toHaveTextContent('Music by Language')
    expect(screen.getByTestId('music-by-language')).toHaveTextContent('Latin')
    expect(screen.getByTestId('music-by-language')).toHaveTextContent('Unset')
    expect(compactRows('music-by-language-row')).toEqual([
      'German 4',
      'Latin 2',
      'Unset 1',
    ])
    const musicRow = screen.getAllByTestId('music-by-language-row')[0]
    expect(musicRow).toHaveClass('bg-gray-50', 'border', 'rounded-lg', 'justify-between')
    expect(musicRow.parentElement).toHaveClass('grid', 'grid-cols-2', 'sm:grid-cols-3', 'md:grid-cols-4')
    expect(screen.getByTestId('stat-music')).toHaveTextContent('3')
    expect(screen.getByTestId('stat-music')).toHaveTextContent('Music')
    expect(screen.getByTestId('stat-art')).toHaveTextContent('1')
    expect(screen.getByTestId('stat-art')).toHaveTextContent('Art')

    expect(loans.compareDocumentPosition(favorites) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(favorites.compareDocumentPosition(prices) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })
})

describe('DataManagementPage Maintenance Section (Issue #347 / #366)', () => {
  it('renders the maintenance table at the bottom with Illegal genres cleanup row, Count as "-", and Recalc/Clean buttons', () => {
    renderPage()

    expect(screen.getByTestId('maintenance-section')).toHaveTextContent('Maintenance')
    const row = screen.getByTestId('maintenance-row-illegal-genres')
    expect(row).toBeInTheDocument()
    expect(within(row).getByText('Clean Genres')).toBeInTheDocument()
    expect(within(row).getByText('Recalc')).toBeInTheDocument()
    expect(screen.getByTestId('undo-illegal-genres')).toBeDisabled()
    expect(screen.getByText(/Fixes genre names that use the wrong plural/)).toBeInTheDocument()
    // Count shows "-" before any Recalc (per spec)
    expect(within(row).getByText('-')).toBeInTheDocument()
    expect(within(row).getByText(/Click Recalc or Clean Genres to see results here/)).toBeInTheDocument()
  })

  it('shows Clean Genres success once in the green box without bullet or duplicate secondary text (#366)', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('cleanup-illegal-genres'))

    const success = await screen.findByTestId('maintenance-illegal-genres-success')
    expect(success).toHaveTextContent(
      'Scanned 42 books. Updated 5. Corrected 7 plural/spelling variants. Removed 12 illegal tags.',
    )
    // No SuccessMessage checkmark SVG inside the Results success box
    expect(success.querySelector('svg')).toBeNull()
    // No duplicate reconstructed secondary field below the green box
    const results = screen.getByTestId('maintenance-illegal-genres-results')
    const lookedAtMatches = results.textContent?.match(/Looked at/g) ?? []
    expect(lookedAtMatches.length).toBe(0)
    // Message appears exactly once, in the Results cell, not in the stay-on-top banner.
    const msg = 'Scanned 42 books. Updated 5. Corrected 7 plural/spelling variants. Removed 12 illegal tags.'
    expect(results.textContent?.split(msg).length - 1).toBe(1)
    expect(screen.getAllByText(msg)).toHaveLength(1)
    expect(document.querySelector('.fixed.top-16')).toBeNull()
  })

  it('shows Recalc success once without a duplicate secondary field (#366)', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('recalc-illegal-genres'))

    const success = await screen.findByTestId('maintenance-illegal-genres-success')
    expect(success).toHaveTextContent('3 title(s) have illegal or mismatched genre tags.')
    expect(success.querySelector('svg')).toBeNull()
    const results = screen.getByTestId('maintenance-illegal-genres-results')
    expect(results.textContent?.match(/Looked at/g) ?? []).toHaveLength(0)
    const drop = screen.getByTestId('maintenance-illegal-genres-change-0')
    const rename = screen.getByTestId('maintenance-illegal-genres-change-1')
    expect(drop).toHaveTextContent('4 titles drop not-a-genre')
    expect(rename).toHaveTextContent('The Hobbit and The Silmarillion get children changed to childrens')
    expect(drop.compareDocumentPosition(rename) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.getByTestId('maintenance-illegal-genres-changes')).toHaveTextContent('What would change')
  })

  it('enables Undo after Clean Genres and posts the action id', async () => {
    renderPage()

    expect(screen.getByTestId('undo-illegal-genres')).toBeDisabled()
    fireEvent.click(screen.getByTestId('cleanup-illegal-genres'))
    expect(await screen.findByTestId('undo-illegal-genres')).toBeEnabled()
    fireEvent.click(screen.getByTestId('undo-illegal-genres'))
    expect(await screen.findByTestId('maintenance-illegal-genres-success')).toHaveTextContent('Restored 5 books.')
  })
})

function samplePair(overrides: Record<string, unknown> = {}) {
  return {
    score: 0.950123,
    bookAId: 1,
    bookATitle: 'Confessions',
    bookAAlternateTitles: null,
    bookAAuthorName: 'Augustine',
    bookAStatus: 'ACTIVE',
    bookACatalogLabels: ['Without LOC'],
    bookBId: 2,
    bookBTitle: 'Confession',
    bookBAlternateTitles: null,
    bookBAuthorName: 'Augustine',
    bookBStatus: 'LOST',
    bookBCatalogLabels: ['Lost'],
    titleDifference: 'Titles differ by a one-letter misspelling.',
    authorDifference: 'Authors match exactly.',
    titleAction: 'MERGE_TITLES',
    titleChangeNeeded: true,
    titlePlan: 'Merge titles keeps the shelf copy and combines URLs.',
    authorMergeAvailable: true,
    authorPlan: 'Author names already match. Alternate names are combined.',
    ...overrides,
  }
}

describe('DataManagementPage Duplicate catalog entries (Issue #351)', () => {
  beforeEach(() => {
    duplicateFindResult.pairs = [samplePair()]
    duplicateFindResult.booksScanned = 10
    duplicateFindResult.representativesCompared = 9
    dismissDuplicatePair.mockReset()
    dismissDuplicatePair.mockResolvedValue(undefined)
    restoreDuplicatePair.mockReset()
    restoreDuplicatePair.mockResolvedValue(undefined)
    mergeAuthors.mockReset()
    mergeAuthors.mockResolvedValue({
      actionId: 11,
      actionKind: 'MERGE_AUTHORS',
      summary: 'Authors merged.',
    })
    undoAuthorMerge.mockReset()
    undoAuthorMerge.mockResolvedValue({
      actionId: 12,
      actionKind: 'UNDO_MERGE_AUTHORS',
      summary: 'Authors restored.',
    })
  })

  it('renders the duplicate titles section with a Find button', () => {
    renderPage()

    expect(screen.getByTestId('duplicate-titles-section')).toHaveTextContent('Duplicate Titles')
    expect(screen.getByTestId('duplicate-titles-section')).toHaveTextContent('Withdrawn titles are left out')
    expect(screen.getByTestId('find-duplicate-titles')).toHaveTextContent('Find')
    expect(screen.getByText(/Click Find to scan the catalog for near-duplicate titles/)).toBeInTheDocument()
  })

  it('shows book status in results, links to book pages, and hides scores', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('find-duplicate-titles'))

    await waitFor(() => {
      expect(screen.getByTestId('duplicate-titles-results')).toBeInTheDocument()
    })
    expect(screen.getByTestId('dup-book-a-kind')).toHaveTextContent('Without LOC')
    expect(screen.getByTestId('dup-book-b-kind')).toHaveTextContent('Lost')
    expect(screen.getByTestId('dup-title-diff-1-2')).toHaveTextContent('one-letter misspelling')
    expect(screen.getByTestId('dup-author-diff-1-2')).toHaveTextContent('Authors match exactly.')
    const table = screen.getByTestId('duplicate-titles-table')
    expect(table).toHaveClass('table-fixed')
    const cols = table.querySelectorAll('col')
    expect(cols[0]?.className).toBe(cols[1]?.className)
    expect(cols[0]?.className).toContain('w-[34%]')
    expect(screen.getByTestId('dup-actions-1-2')).toHaveTextContent('Merge authors')
    expect(screen.getByTestId('dup-merge-titles-1-2')).toHaveTextContent('Merge titles')
    expect(screen.queryByText(/Matched:/)).not.toBeInTheDocument()
    // No Score column or numeric score display
    expect(screen.queryByText('Score')).not.toBeInTheDocument()
    expect(screen.queryByText('0.950123')).not.toBeInTheDocument()
    // No score/threshold language in banner or summary
    expect(screen.queryByText(/score/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/threshold/i)).not.toBeInTheDocument()
    expect(screen.getByTestId('duplicate-titles-scan-summary')).toHaveTextContent('1 pairs found.')
    // Book links go to detail pages
    const linkA = screen.getByTestId('dup-book-a-link-1')
    const linkB = screen.getByTestId('dup-book-b-link-2')
    expect(linkA).toHaveAttribute('href', '/titles/1')
    expect(linkB).toHaveAttribute('href', '/titles/2')
    expect(screen.getByTestId('dup-not-duplicate-1-2')).toHaveTextContent('Not a duplicate')
  })

  it('joins every alternate title on a duplicate row', async () => {
    duplicateFindResult.pairs = [
      samplePair({
        bookAAlternateTitles: ['The Confessions', 'Confessiones'],
        bookBAlternateTitles: ['Confession'],
      }),
    ]
    renderPage()

    fireEvent.click(screen.getByTestId('find-duplicate-titles'))

    expect(await screen.findByTestId('dup-book-a-alternates')).toHaveTextContent(
      'Alt: The Confessions · Confessiones',
    )
    expect(screen.getByTestId('dup-book-b-alternates')).toHaveTextContent('Alt: Confession')
  })

  it('marks a pair as not a duplicate and keeps the row until Find', async () => {
    dismissDuplicatePair.mockReset()
    dismissDuplicatePair.mockResolvedValue(undefined)
    restoreDuplicatePair.mockReset()
    restoreDuplicatePair.mockResolvedValue(undefined)
    renderPage()

    fireEvent.click(screen.getByTestId('find-duplicate-titles'))
    const mark = await screen.findByTestId('dup-not-duplicate-1-2')
    fireEvent.click(mark)

    await waitFor(() => {
      expect(screen.getByTestId('dup-not-duplicate-1-2')).toHaveTextContent('Undo not a duplicate')
    })
    expect(dismissDuplicatePair).toHaveBeenCalledWith({
      titleA: 'Confessions',
      authorA: 'Augustine',
      titleB: 'Confession',
      authorB: 'Augustine',
    })
    expect(screen.getByTestId('dup-book-a-link-1')).toBeInTheDocument()
    expect(screen.getByTestId('dup-book-b-link-2')).toBeInTheDocument()
    expect(screen.getByTestId('dup-pair-1-2')).toHaveClass('bg-gray-100')
    expect(screen.getByTestId('dup-not-duplicate-1-2')).toHaveAttribute('aria-pressed', 'true')

    fireEvent.click(screen.getByTestId('dup-not-duplicate-1-2'))
    await waitFor(() => {
      expect(screen.getByTestId('dup-not-duplicate-1-2')).toHaveTextContent(/^Not a duplicate$/)
    })
    expect(restoreDuplicatePair).toHaveBeenCalledWith({
      titleA: 'Confessions',
      authorA: 'Augustine',
      titleB: 'Confession',
      authorB: 'Augustine',
    })
    expect(screen.getByTestId('dup-book-a-link-1')).toBeInTheDocument()
    expect(screen.getByTestId('dup-pair-1-2')).not.toHaveClass('bg-gray-100')
  })

  it('leaves the button unchanged when the mark fails', async () => {
    dismissDuplicatePair.mockReset()
    dismissDuplicatePair.mockRejectedValueOnce(new Error('Could not save'))
    renderPage()

    fireEvent.click(screen.getByTestId('find-duplicate-titles'))
    fireEvent.click(await screen.findByTestId('dup-not-duplicate-1-2'))

    expect(await screen.findByTestId('duplicate-titles-mark-error')).toHaveTextContent('Could not save')
    expect(screen.getByTestId('dup-not-duplicate-1-2')).toHaveTextContent(/^Not a duplicate$/)
    expect(screen.getByTestId('dup-book-a-link-1')).toBeInTheDocument()
  })

  it('switches merge authors to undo and shows the server summary', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('find-duplicate-titles'))
    fireEvent.click(await screen.findByTestId('dup-merge-authors-1-2'))

    await waitFor(() => {
      expect(screen.getByTestId('dup-merge-authors-1-2')).toHaveTextContent('Undo merge authors')
    })
    expect(mergeAuthors).toHaveBeenCalledWith({ bookAId: 1, bookBId: 2 })
    expect(screen.getByTestId('dup-author-plan-1-2')).toHaveTextContent('Authors merged.')
    expect(screen.getByTestId('dup-pair-1-2')).toBeInTheDocument()

    fireEvent.click(screen.getByTestId('dup-merge-authors-1-2'))
    await waitFor(() => {
      expect(screen.getByTestId('dup-merge-authors-1-2')).toHaveTextContent(/^Merge authors$/)
    })
    expect(undoAuthorMerge).toHaveBeenCalledWith({ actionId: 11 })
    expect(screen.getByTestId('dup-author-plan-1-2')).toHaveTextContent('Author names already match.')
  })

  it('disables Fix titles when the copy numbers are already in place', async () => {
    duplicateFindResult.pairs = [
      samplePair({
        bookAId: 3,
        bookBId: 4,
        bookACatalogLabels: ['In-library'],
        bookBCatalogLabels: ['In-library'],
        titleAction: 'FIX_TITLES',
        titleChangeNeeded: false,
        titlePlan: 'Both titles already show the copy number.',
        authorMergeAvailable: false,
        authorPlan: 'Same author record, so Merge authors is not offered.',
      }),
    ]
    renderPage()

    fireEvent.click(screen.getByTestId('find-duplicate-titles'))
    const fix = await screen.findByTestId('dup-fix-titles-3-4')
    expect(fix).toBeDisabled()
    expect(fix).toHaveTextContent('Fix titles')
    expect(screen.queryByTestId('dup-merge-authors-3-4')).not.toBeInTheDocument()
    expect(screen.queryByTestId('dup-merge-titles-3-4')).not.toBeInTheDocument()
  })
})

describe('DataManagementPage catalog tools (Issue #386)', () => {
  it('shows Recalc, Do It, and Undo for the three tools, with Do It and Undo off', () => {
    renderPage()

    for (const key of ['grokipedia', 'grokipedia-authors', 'chicago']) {
      const row = screen.getByTestId(`maintenance-row-${key}`)
      expect(within(row).getByText('Recalc')).toBeInTheDocument()
      expect(screen.getByTestId(`apply-${key}`)).toBeDisabled()
      expect(screen.getByTestId(`undo-${key}`)).toBeDisabled()
      expect(screen.getByTestId(`maintenance-${key}-count`)).toHaveTextContent('-')
    }
    expect(screen.getByTestId('search-free-text')).toBeInTheDocument()
    expect(screen.getByTestId('free-text-limit')).toHaveValue('100')
    expect(screen.queryByTestId('recalc-free-text')).not.toBeInTheDocument()
    expect(screen.queryByTestId('apply-free-text')).not.toBeInTheDocument()
    expect(screen.queryByTestId('undo-free-text')).not.toBeInTheDocument()
    const freeText = screen.getByTestId('maintenance-row-free-text')
    expect(within(freeText).getByText(/each alternate title/)).toBeInTheDocument()
    expect(within(freeText).getByText(/never been searched/)).toBeInTheDocument()
    expect(within(screen.getByTestId('maintenance-row-grokipedia')).getByText(/each alternate title/)).toBeInTheDocument()
    expect(screen.getByText(/each alternate name/)).toBeInTheDocument()
    expect(screen.getByText(/lists each title that will change/)).toBeInTheDocument()
    expect(within(freeText).getByText(/Does not replace or remove a link/)).toBeInTheDocument()
  })

  it('lists every Chicago title change and the title that will be left alone', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('recalc-chicago'))

    expect(await screen.findByTestId('maintenance-chicago-change-7')).toHaveTextContent('the hobbit → The Hobbit')
    expect(screen.getByTestId('maintenance-chicago-skipped-8')).toHaveTextContent('already used')
    expect(screen.getByTestId('maintenance-chicago-count')).toHaveTextContent('1')
    expect(screen.getByTestId('apply-chicago')).toBeEnabled()
  })

  it('sends the Grokipedia preview to Do It and then undoes that action', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('recalc-grokipedia'))

    expect(await screen.findByTestId('maintenance-grokipedia-change-3')).toHaveTextContent(
      'The Hobbit: add https://grokipedia.com/page/The_Hobbit',
    )
    expect(fetchGrokipediaCandidateIds).toHaveBeenCalled()
    expect(previewGrokipedia).toHaveBeenCalledWith([3, 4])

    fireEvent.click(screen.getByTestId('apply-grokipedia'))
    expect(await screen.findByTestId('maintenance-grokipedia-success')).toHaveTextContent(
      'Added a Grokipedia URL on 1 book.',
    )
    expect(applyGrokipedia).toHaveBeenCalledWith([
      { bookId: 3, title: 'The Hobbit', before: '', after: 'https://grokipedia.com/page/The_Hobbit' },
    ])
    expect(screen.getByTestId('apply-grokipedia')).toBeDisabled()
    expect(screen.getByTestId('undo-grokipedia')).toBeEnabled()

    fireEvent.click(screen.getByTestId('undo-grokipedia'))
    await waitFor(() => {
      expect(undoGrokipedia).toHaveBeenCalledWith(51)
    })
  })

  it('adds an author Grokipedia page without dropping the name that already has one', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('recalc-grokipedia-authors'))

    expect(await screen.findByTestId('maintenance-grokipedia-authors-change-8')).toHaveTextContent(
      'Jane Austen: add https://grokipedia.com/page/Jane_Austen_novelist',
    )
    expect(screen.getByTestId('maintenance-grokipedia-authors-change-8')).toHaveTextContent(
      'https://grokipedia.com/page/Jane_Austen',
    )
    expect(previewGrokipediaAuthors).toHaveBeenCalledWith([8])

    fireEvent.click(screen.getByTestId('apply-grokipedia-authors'))
    expect(await screen.findByTestId('maintenance-grokipedia-authors-success')).toHaveTextContent(
      'Added Grokipedia links on 1 author.',
    )
    expect(applyGrokipediaAuthors).toHaveBeenCalledWith([
      expect.objectContaining({
        authorId: 8,
        added: 'https://grokipedia.com/page/Jane_Austen_novelist',
        before: 'https://grokipedia.com/page/Jane_Austen',
      }),
    ])
  })

  it('stores the free-text link it finds and does not replace the old one', async () => {
    renderPage()

    fireEvent.click(screen.getByTestId('search-free-text'))

    expect(await screen.findByTestId('maintenance-free-text-change-9')).toHaveTextContent(
      'The Hobbit: add https://b.example/new',
    )
    expect(screen.getByTestId('maintenance-free-text-change-9')).not.toHaveTextContent('replace')
    expect(fetchFreeTextCandidateIds).toHaveBeenCalledWith(100)
    expect(searchFreeText).toHaveBeenCalledWith([9])
    expect(screen.queryByTestId('apply-free-text')).not.toBeInTheDocument()
  })

  it('keeps links already stored when a later free-text batch fails', async () => {
    const ids = Array.from({ length: 9 }, (_, index) => index + 1)
    searchFreeText.mockClear()
    fetchFreeTextCandidateIds.mockClear()
    fetchFreeTextCandidateIds.mockResolvedValueOnce({ bookIds: ids })
    searchFreeText
      .mockResolvedValueOnce({
        booksScanned: 8,
        changeCount: 1,
        changes: [{ bookId: 1, title: 'The Hobbit', added: 'https://b.example/new', before: 'https://a.example/old' }],
        skipped: [],
      })
      .mockRejectedValueOnce(new Error('Service Unavailable'))
    renderPage()

    fireEvent.click(screen.getByTestId('search-free-text'))

    expect(await screen.findByTestId('maintenance-free-text-change-1')).toHaveTextContent(
      'The Hobbit: add https://b.example/new',
    )
    expect(screen.getByText('Service Unavailable')).toBeInTheDocument()
    expect(searchFreeText).toHaveBeenCalledTimes(2)
  })
})
