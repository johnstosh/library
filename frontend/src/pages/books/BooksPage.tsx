// (c) Copyright 2025 by Muczynski
import { useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { PiCurrencyDollar, PiMagnifyingGlass } from 'react-icons/pi'
import { PageHeader } from '@/components/ui/PageHeader'
import { PageCard } from '@/components/ui/PageCard'
import { LoadingOverlay } from '@/components/progress/LoadingOverlay'
import { CatalogLoadMore } from '@/components/table/CatalogLoadMore'
import { TableSummary } from '@/components/table/TableSummary'
import { TransientFetchErrorBanner } from '@/components/ui/TransientFetchErrorBanner'
import { BookFilters } from './components/BookFilters'
import { BookPriceFilters } from './components/BookPriceFilters'
import { BookLabelFilters } from './components/BookLabelFilters'
import { BindingFilters } from './components/BindingFilters'
import { ItemTypeFilters } from './components/ItemTypeFilters'
import { LanguageFilters } from './components/LanguageFilters'
import { MassPartFilters } from './components/MassPartFilters'
import { useBookLanguages } from '@/api/languages'
import { useBookMassParts } from '@/api/massParts'
import { ReadingDifficultyFilters } from './components/ReadingDifficultyFilters'
import { StatusFilters } from './components/StatusFilters'
import { FavoriteListFilters } from './components/FavoriteListFilters'
import { BookTable } from './components/BookTable'
import { BulkActionsToolbar } from './components/BulkActionsToolbar'
import { CATALOG_PAGE_SIZE } from '@/api/byIds'
import { useBookCount, useBooks, type BookListFilters } from '@/api/books'
import { useUiStore, useBooksTableSelection } from '@/stores/uiStore'
import { useQueryClient } from '@tanstack/react-query'
import { queryKeys } from '@/config/queryClient'
import {
  bookFilterParamsForUrl,
  chipsFromSearchParams,
  favoriteListsFromSearchParams,
  freeTextSearchedOlderDaysFromSearchParams,
  labelsFromSearchParams,
  libraryCheckedOlderDaysFromSearchParams,
  libraryCheckedOlderFromSearchParams,
  languagesFromSearchParams,
  massPartsFromSearchParams,
  libraryLookupErrorFromSearchParams,
  priceOlderDaysFromSearchParams,
  pricesPathFromFilters,
} from '@/utils/bookFilterParams'
import { bindingsFromSearchParams } from '@/utils/bookBinding'
import { itemTypesFromSearchParams } from '@/utils/itemType'
import { readingDifficultiesFromSearchParams } from '@/utils/readingDifficulty'
import {
  bookStatusesFromSearchParams,
  type BookStatusFilter,
} from '@/utils/bookStatus'
import type { BookCoverType, ItemType, ReadingDifficulty } from '@/types/enums'
import { useIsLibrarian } from '@/stores/authStore'
import { favoriteListChips, useFavoriteSummary } from '@/api/favorites'
import {
  clearFreeOnlineTextChips,
  clearGenreSelection,
  clearLibraryChips,
  clearPriceChips,
  toggleBookChip,
  toggleGenreLabel,
  toggleWithoutGenres,
  withoutGenresForViewer,
  type BookChipFilters,
} from '@/utils/bookChipFilters'
import type { BookDto } from '@/types/dtos'

export function BooksPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const isLibrarian = useIsLibrarian()
  const chips = useMemo(
    () => withoutGenresForViewer(chipsFromSearchParams(searchParams, 'books'), isLibrarian),
    [searchParams, isLibrarian],
  )
  const priceOlderDays = priceOlderDaysFromSearchParams(searchParams)
  const libraryCheckedOlder = libraryCheckedOlderFromSearchParams(searchParams)
  const libraryCheckedOlderDays = libraryCheckedOlderDaysFromSearchParams(searchParams)
  const libraryLookupError = libraryLookupErrorFromSearchParams(searchParams)
  const freeTextSearchedOlderDays = freeTextSearchedOlderDaysFromSearchParams(searchParams)
  const selectedLabels = labelsFromSearchParams(searchParams)
  const selectedDifficulties = readingDifficultiesFromSearchParams(searchParams)
  const selectedBindings = bindingsFromSearchParams(searchParams)
  const selectedItemTypes = itemTypesFromSearchParams(searchParams)
  const selectedLanguages = languagesFromSearchParams(searchParams)
  const selectedMassParts = massPartsFromSearchParams(searchParams)
  const { data: languageOptions = [] } = useBookLanguages()
  const { data: massPartOptions = [] } = useBookMassParts()
  const selectedStatuses = bookStatusesFromSearchParams(searchParams)
  const selectedFavoriteLists = favoriteListsFromSearchParams(searchParams)
  const { data: favoriteSummary } = useFavoriteSummary()
  const favoriteChips = favoriteListChips(favoriteSummary?.lists, 'books')
  const urlQuery = searchParams.get('q') ?? ''
  const [inputValue, setInputValue] = useState(urlQuery)
  // React Router updates the address bar before this component renders. Copy an
  // outside query into the box. A query this page just wrote must not replace a
  // title typed after that search.
  const [syncedQuery, setSyncedQuery] = useState(urlQuery)
  const ownQuery = useRef<string | null>(null)
  if (urlQuery !== syncedQuery) {
    const own = ownQuery.current === urlQuery
    ownQuery.current = null
    setSyncedQuery(urlQuery)
    if (!own) setInputValue(urlQuery)
  }
  const { selectedIds, selectAll } = useBooksTableSelection()
  const { toggleRowSelection, toggleSelectAll, clearSelection, setSelectedIds } = useUiStore()
  const queryClient = useQueryClient()

  const writeUrl = (next: {
    chips?: BookChipFilters
    labels?: string[]
    readingDifficulties?: string[]
    bindings?: string[]
    itemTypes?: string[]
    languages?: string[]
    massParts?: string[]
    statuses?: string[]
    favoriteLists?: string[]
    q?: string
    priceOlderDays?: number
    libraryCheckedOlder?: string
    libraryCheckedOlderDays?: number
    libraryLookupError?: string
    freeTextSearchedOlderDays?: number | null
  }) => {
    const q = next.q !== undefined ? next.q : urlQuery
    if (next.q !== undefined) ownQuery.current = q
    setSearchParams(
      bookFilterParamsForUrl(
        {
          chips: next.chips ?? chips,
          labels: next.labels ?? selectedLabels,
          readingDifficulties: next.readingDifficulties ?? selectedDifficulties,
          bindings: next.bindings ?? selectedBindings,
          itemTypes: next.itemTypes ?? selectedItemTypes,
          languages: next.languages ?? selectedLanguages,
          massParts: next.massParts ?? selectedMassParts,
          statuses: next.statuses ?? selectedStatuses,
          favoriteLists: next.favoriteLists ?? selectedFavoriteLists,
          q,
          priceOlderDays: next.priceOlderDays ?? priceOlderDays,
          libraryCheckedOlder: next.libraryCheckedOlder !== undefined
            ? next.libraryCheckedOlder
            : libraryCheckedOlder,
          libraryCheckedOlderDays: next.libraryCheckedOlderDays ?? libraryCheckedOlderDays,
          libraryLookupError: next.libraryLookupError !== undefined
            ? next.libraryLookupError
            : libraryLookupError,
          freeTextSearchedOlderDays: next.freeTextSearchedOlderDays !== undefined
            ? next.freeTextSearchedOlderDays
            : freeTextSearchedOlderDays,
        },
        'books',
      ),
    )
  }

  const listFilters = useMemo((): BookListFilters => ({
    q: searchParams.get('q') ?? '',
    labels: labelsFromSearchParams(searchParams),
    statuses: bookStatusesFromSearchParams(searchParams),
    readingDifficulties: readingDifficultiesFromSearchParams(searchParams),
    bindings: bindingsFromSearchParams(searchParams),
    itemTypes: itemTypesFromSearchParams(searchParams),
    languages: languagesFromSearchParams(searchParams),
    massParts: massPartsFromSearchParams(searchParams),
    favoriteLists: favoriteListsFromSearchParams(searchParams),
    priceOlderDays: priceOlderDaysFromSearchParams(searchParams),
    libraryCheckedOlder: libraryCheckedOlderFromSearchParams(searchParams),
    libraryCheckedOlderDays: libraryCheckedOlderDaysFromSearchParams(searchParams),
    libraryLookupError: libraryLookupErrorFromSearchParams(searchParams),
    freeTextSearchedOlderDays: freeTextSearchedOlderDaysFromSearchParams(searchParams),
    chips,
  }), [searchParams, chips])

  const {
    data: books = [],
    total = 0,
    hasMore = false,
    loadMore = () => {},
    isLoadingMore = false,
    isLoading,
    isFetching,
    error,
  } = useBooks(listFilters, { pageSize: CATALOG_PAGE_SIZE })
  const { data: bookCount } = useBookCount()

  const isFilterPending = isFetching && !isLoading


  const handleSelectToggle = (id: number) => {
    toggleRowSelection('booksTable', id)
  }

  const handleSelectAll = () => {
    if (selectAll) {
      clearSelection('booksTable')
    } else {
      const allIds = new Set(books.map((b) => b.id))
      setSelectedIds('booksTable', allIds)
      toggleSelectAll('booksTable')
    }
  }

  const handleClearSelection = () => {
    clearSelection('booksTable')
  }

  const handleAddBook = () => {
    navigate('/titles/new')
  }

  const handleViewBook = (book: BookDto) => {
    navigate(`/titles/${book.id}`)
  }

  const handleToggleChip = (key: keyof BookChipFilters) => {
    writeUrl({ chips: toggleBookChip(chips, key) })
  }

  const handleToggleLabel = (label: string) => {
    writeUrl(toggleGenreLabel(chips, selectedLabels, label))
  }

  const handleToggleDifficulty = (value: ReadingDifficulty) => {
    const next = selectedDifficulties.includes(value)
      ? selectedDifficulties.filter((item) => item !== value)
      : [...selectedDifficulties, value]
    writeUrl({ readingDifficulties: next })
  }

  const handleToggleBinding = (value: BookCoverType) => {
    const next = selectedBindings.includes(value)
      ? selectedBindings.filter((item) => item !== value)
      : [...selectedBindings, value]
    writeUrl({ bindings: next })
  }

  const handleToggleItemType = (value: ItemType) => {
    const next = selectedItemTypes.includes(value)
      ? selectedItemTypes.filter((item) => item !== value)
      : [...selectedItemTypes, value]
    writeUrl({ itemTypes: next })
  }

  const handleToggleStatus = (value: BookStatusFilter) => {
    const next = selectedStatuses.includes(value)
      ? selectedStatuses.filter((item) => item !== value)
      : [...selectedStatuses, value]
    writeUrl({ statuses: next })
  }

  const handleSearch = (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault()
    const field = e.currentTarget.elements.namedItem('q')
    const typed = field instanceof HTMLInputElement ? field.value : inputValue
    writeUrl({ q: typed.trim() })
  }

  const handleSearchKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key !== 'Enter') return
    // Read the box, not React state. A fast Enter can arrive before onChange commits.
    e.preventDefault()
    writeUrl({ q: e.currentTarget.value.trim() })
  }

  return (
    <div>
      <PageHeader
        title="Titles"
        actions={
          isLibrarian ? (
            <>
              <Button variant="primary" onClick={handleAddBook} data-test="add-book">
                Add Title
              </Button>
              <Link to="/books-from-feed">
                <Button variant="outline" data-test="books-from-feed">
                  Titles from Feed
                </Button>
              </Link>
            </>
          ) : undefined
        }
      />

      {error && (
        <TransientFetchErrorBanner
          error={error}
          onRetry={() => {
            // Refetch both queries used by useBooks
            queryClient.invalidateQueries({ queryKey: queryKeys.books.summaries() })
            queryClient.invalidateQueries({ queryKey: queryKeys.books.all })
          }}
          className="mb-4"
          data-test="books-error-banner"
        />
      )}

      <PageCard padding={false} className="relative">
        <div className="p-4 border-b border-gray-200 space-y-3">
          <form onSubmit={handleSearch} className="flex gap-2 items-start">
            <div className="flex-1">
              <Input
                type="search"
                name="q"
                label="Filter by title or author"
                hideLabel
                placeholder="Filter by title or author..."
                value={inputValue}
                onChange={(e) => setInputValue(e.target.value)}
                onKeyDown={handleSearchKeyDown}
                data-test="books-title-filter"
              />
            </div>
            <Button
              type="submit"
              variant="primary"
              leftIcon={<PiMagnifyingGlass />}
              data-test="books-search-button"
            >
              Search
            </Button>
          </form>
          <ItemTypeFilters
            selected={selectedItemTypes}
            onToggle={handleToggleItemType}
            onClear={() => writeUrl({ itemTypes: [] })}
          />
          <BookFilters
            chips={chips}
            onToggle={handleToggleChip}
            showAvailabilityFilters
            showCatalogerFilters
            showRecentArrivals={false}
            onClearLibraries={() =>
              writeUrl({
                chips: clearLibraryChips(chips),
                libraryCheckedOlder: '',
                libraryLookupError: '',
              })
            }
            onClearFreeText={() =>
              writeUrl({
                chips: clearFreeOnlineTextChips(chips),
                freeTextSearchedOlderDays: null,
              })
            }
            libraryCheckedOlder={libraryCheckedOlder}
            libraryCheckedOlderDays={libraryCheckedOlderDays}
            libraryLookupError={libraryLookupError}
            onLibraryCheckedOlderChange={(library, days) => {
              writeUrl({
                libraryCheckedOlder: library,
                libraryCheckedOlderDays: days,
              })
            }}
            showFreeTextAge
            freeTextSearchedOlderDays={freeTextSearchedOlderDays}
            onFreeTextSearchedOlderChange={(on, days) => {
              writeUrl({
                freeTextSearchedOlderDays: on ? days : null,
              })
            }}
            onLibraryLookupErrorChange={(library) => {
              writeUrl({
                libraryLookupError: library,
              })
            }}
          />
          <BookLabelFilters
            selectedLabels={selectedLabels}
            onToggleLabel={handleToggleLabel}
            onClearLabels={() => writeUrl(clearGenreSelection(chips))}
            showNone={isLibrarian}
            noneSelected={chips.withoutGenres}
            onToggleNone={() => writeUrl(toggleWithoutGenres(chips, selectedLabels))}
          />
          <StatusFilters
            selected={selectedStatuses}
            onToggle={handleToggleStatus}
            onClear={() => writeUrl({ statuses: [] })}
          />
          <BindingFilters
            selected={selectedBindings}
            onToggle={handleToggleBinding}
            onClear={() => writeUrl({ bindings: [] })}
          />
          <LanguageFilters
            options={languageOptions}
            selected={selectedLanguages}
            onToggle={(value) => {
              const key = value.toLowerCase()
              const next = selectedLanguages.some((item) => item.toLowerCase() === key)
                ? selectedLanguages.filter((item) => item.toLowerCase() !== key)
                : [...selectedLanguages, value]
              writeUrl({ languages: next })
            }}
            onClear={() => writeUrl({ languages: [] })}
          />
          <MassPartFilters
            options={massPartOptions}
            selected={selectedMassParts}
            onToggle={(value) => {
              const key = value.toLowerCase()
              const next = selectedMassParts.some((item) => item.toLowerCase() === key)
                ? selectedMassParts.filter((item) => item.toLowerCase() !== key)
                : [...selectedMassParts, value]
              writeUrl({ massParts: next })
            }}
            onClear={() => writeUrl({ massParts: [] })}
          />
          <ReadingDifficultyFilters
            selected={selectedDifficulties}
            onToggle={handleToggleDifficulty}
            onClear={() => writeUrl({ readingDifficulties: [] })}
          />
          <FavoriteListFilters
            lists={favoriteChips}
            selected={selectedFavoriteLists}
            onToggle={(listName) => {
              const next = selectedFavoriteLists.includes(listName)
                ? selectedFavoriteLists.filter((name) => name !== listName)
                : [...selectedFavoriteLists, listName]
              writeUrl({ favoriteLists: next })
            }}
            onClear={() => writeUrl({ favoriteLists: [] })}
          />
          {isLibrarian && (
            <BookPriceFilters
              chips={chips}
              onToggle={handleToggleChip}
              priceOlderDays={priceOlderDays}
              onPriceOlderDaysChange={(days) =>
                writeUrl({ chips: { ...chips, priceOlder: true }, priceOlderDays: days })
              }
              onClear={() => writeUrl({ chips: clearPriceChips(chips) })}
              headerExtra={
                <Button
                  variant="outline"
                  to={pricesPathFromFilters({
                    chips,
                    labels: selectedLabels,
                    readingDifficulties: selectedDifficulties,
                    bindings: selectedBindings,
                    itemTypes: selectedItemTypes,
                    statuses: selectedStatuses,
                    favoriteLists: selectedFavoriteLists,
                    languages: selectedLanguages,
                    massParts: selectedMassParts,
                    q: inputValue.trim() || urlQuery,
                    priceOlderDays,
                    libraryCheckedOlder,
                    libraryCheckedOlderDays,
                    libraryLookupError,
                  })}
                  leftIcon={<PiCurrencyDollar />}
                  data-test="open-in-prices"
                >
                  Open in Prices
                </Button>
              }
            />
          )}
        </div>

        <div className="p-4">
          <BulkActionsToolbar
            selectedIds={selectedIds}
            onClearSelection={handleClearSelection}
            tableCount={books.length}
            searchResultsCount={total}
            totalCount={bookCount?.count}
            isLoading={isLoading}
          />

          <BookTable
            books={books}
            isLoading={isLoading}
            selectedIds={selectedIds}
            selectAll={selectAll}
            onSelectToggle={handleSelectToggle}
            onSelectAll={handleSelectAll}
            onView={handleViewBook}
          />
        </div>

        <CatalogLoadMore
          hasMore={hasMore}
          isLoadingMore={isLoadingMore}
          shownCount={books.length}
          onLoadMore={loadMore}
          data-test="books-load-more"
        />
        <LoadingOverlay show={isFilterPending} />
        <TableSummary
          count={books.length}
          total={total}
          singular="title"
          plural="titles"
          isLoading={isLoading}
        />
      </PageCard>

    </div>
  )
}
