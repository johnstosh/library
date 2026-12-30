// (c) Copyright 2025 by Muczynski
import { useEffect, useMemo, useRef, useState, useTransition } from 'react'
import { useSearchParams } from 'react-router-dom'
import { PiBooks, PiMagnifyingGlass } from 'react-icons/pi'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { PageHeader } from '@/components/ui/PageHeader'
import { PageCard } from '@/components/ui/PageCard'
import { LoadingOverlay } from '@/components/progress/LoadingOverlay'
import { CatalogLoadMore } from '@/components/table/CatalogLoadMore'
import { PriceStatisticsSummary } from '@/components/table/PriceStatisticsSummary'
import { SelectionToolbar, TableCountPlaceholder } from '@/components/table/SelectionToolbar'
import { TableSummary } from '@/components/table/TableSummary'
import { TransientFetchErrorBanner } from '@/components/ui/TransientFetchErrorBanner'
import { queryKeys } from '@/config/queryClient'
import { useQueryClient } from '@tanstack/react-query'
import { BookFilters } from '@/pages/books/components/BookFilters'
import { BookLabelFilters } from '@/pages/books/components/BookLabelFilters'
import { DesireToPurchaseFilters } from '@/pages/books/components/DesireToPurchaseFilters'
import { BindingFilters } from '@/pages/books/components/BindingFilters'
import { ItemTypeFilters } from '@/pages/books/components/ItemTypeFilters'
import { LanguageFilters } from '@/pages/books/components/LanguageFilters'
import { MassPartFilters } from '@/pages/books/components/MassPartFilters'
import { useBookLanguages } from '@/api/languages'
import { useBookMassParts } from '@/api/massParts'
import { ReadingDifficultyFilters } from '@/pages/books/components/ReadingDifficultyFilters'
import { StatusFilters } from '@/pages/books/components/StatusFilters'
import { FavoriteListFilters } from '@/pages/books/components/FavoriteListFilters'
import { PriceFilters } from './components/PriceFilters'
import { PriceTable } from './components/PriceTable'
import { usePrices } from '@/api/prices'
import { CATALOG_PAGE_SIZE } from '@/api/byIds'
import { useBookCount, useFilteredBookIds, type BookListFilters } from '@/api/books'
import { useBranches } from '@/api/branches'
import {
  clearFreeOnlineTextChips,
  clearGenreSelection,
  clearLibraryChips,
  isLookupError,
  toggleBookChip,
  toggleGenreLabel,
  toggleWithoutGenres,
  withoutGenresForViewer,
  type BookChipFilters,
} from '@/utils/bookChipFilters'
import {
  bookFilterParamsForUrl,
  booksPathFromPriceFilters,
  chipsFromSearchParams,
  favoriteListsFromSearchParams,
  labelsFromSearchParams,
  languagesFromSearchParams,
  massPartsFromSearchParams,
  libraryCheckedOlderDaysFromSearchParams,
  libraryCheckedOlderFromSearchParams,
  libraryLookupErrorFromSearchParams,
  priceOlderDaysFromSearchParams,
} from '@/utils/bookFilterParams'
import { BookPriceFilters } from '@/pages/books/components/BookPriceFilters'
import {
  desireToPurchaseFromSearchParams,
  type DesireToPurchaseFilter,
} from '@/utils/desireToPurchase'
import { bindingsFromSearchParams } from '@/utils/bookBinding'
import { itemTypesFromSearchParams } from '@/utils/itemType'
import { readingDifficultiesFromSearchParams } from '@/utils/readingDifficulty'
import {
  bookStatusesFromSearchParams,
  type BookStatusFilter,
} from '@/utils/bookStatus'
import type { BookCoverType, ItemType, ReadingDifficulty } from '@/types/enums'
import { favoriteListChips, useFavoriteSummary } from '@/api/favorites'
import { useIsLibrarian } from '@/stores/authStore'
import {
  applyPriceFilters,
  maxTotalFromSearchParams,
  priceChipsFromSearchParams,
  priceFilterParamsForUrl,
  recentHoursFromSearchParams,
  type PriceChipFilters,
} from '@/utils/priceFilters'
import { summarizeBookPrices } from '@/utils/priceStatistics'

export function PricesPage() {
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useSearchParams()
  const isLibrarian = useIsLibrarian()
  const chips = useMemo(
    () => withoutGenresForViewer(chipsFromSearchParams(searchParams, 'prices'), isLibrarian),
    [searchParams, isLibrarian],
  )
  const priceOlderDays = priceOlderDaysFromSearchParams(searchParams)
  const libraryCheckedOlder = libraryCheckedOlderFromSearchParams(searchParams)
  const libraryCheckedOlderDays = libraryCheckedOlderDaysFromSearchParams(searchParams)
  const libraryLookupError = libraryLookupErrorFromSearchParams(searchParams)
  const selectedLabels = labelsFromSearchParams(searchParams)
  const selectedDifficulties = readingDifficultiesFromSearchParams(searchParams)
  const selectedBindings = bindingsFromSearchParams(searchParams)
  const selectedItemTypes = itemTypesFromSearchParams(searchParams)
  const selectedLanguages = languagesFromSearchParams(searchParams)
  const selectedMassParts = massPartsFromSearchParams(searchParams)
  const { data: languageOptions = [] } = useBookLanguages()
  const { data: massPartOptions = [] } = useBookMassParts()
  const selectedDesireToPurchase = desireToPurchaseFromSearchParams(searchParams)
  const selectedStatuses = bookStatusesFromSearchParams(searchParams)
  const selectedFavoriteLists = favoriteListsFromSearchParams(searchParams)
  const urlQuery = searchParams.get('q') ?? ''
  const [inputValue, setInputValue] = useState(urlQuery)
  const priceChips = priceChipsFromSearchParams(searchParams)
  const maxTotal = maxTotalFromSearchParams(searchParams)
  const [maxTotalInput, setMaxTotalInput] = useState(maxTotal)
  const recentHours = recentHoursFromSearchParams(searchParams)
  const { data: favoriteSummary } = useFavoriteSummary()
  const [, startTransition] = useTransition()

  useEffect(() => {
    setInputValue(urlQuery)
  }, [urlQuery])

  useEffect(() => {
    setMaxTotalInput(maxTotal)
  }, [maxTotal])
  const favoriteChips = favoriteListChips(favoriteSummary?.lists, 'books')

  const writeUrl = (next: {
    chips?: BookChipFilters
    labels?: string[]
    readingDifficulties?: string[]
    bindings?: string[]
    itemTypes?: string[]
    languages?: string[]
    massParts?: string[]
    desireToPurchase?: DesireToPurchaseFilter[]
    statuses?: string[]
    favoriteLists?: string[]
    q?: string
    priceChips?: PriceChipFilters
    maxTotal?: string
    priceOlderDays?: number
    recentHours?: number
    libraryCheckedOlder?: string
    libraryCheckedOlderDays?: number
    libraryLookupError?: string
  }) => {
    startTransition(() => {
      const bookParams = bookFilterParamsForUrl(
        {
          chips: next.chips ?? chips,
          labels: next.labels ?? selectedLabels,
          readingDifficulties: next.readingDifficulties ?? selectedDifficulties,
          bindings: next.bindings ?? selectedBindings,
          itemTypes: next.itemTypes ?? selectedItemTypes,
          languages: next.languages ?? selectedLanguages,
          massParts: next.massParts ?? selectedMassParts,
          desireToPurchase: next.desireToPurchase ?? selectedDesireToPurchase,
          statuses: next.statuses ?? selectedStatuses,
          favoriteLists: next.favoriteLists ?? selectedFavoriteLists,
          q: next.q !== undefined ? next.q : urlQuery,
          priceOlderDays: next.priceOlderDays ?? priceOlderDays,
          libraryCheckedOlder: next.libraryCheckedOlder !== undefined
            ? next.libraryCheckedOlder
            : libraryCheckedOlder,
          libraryCheckedOlderDays: next.libraryCheckedOlderDays ?? libraryCheckedOlderDays,
          libraryLookupError: next.libraryLookupError !== undefined
            ? next.libraryLookupError
            : libraryLookupError,
        },
        'prices',
      )
      const priceParams = priceFilterParamsForUrl({
        chips: next.priceChips ?? priceChips,
        maxTotal: next.maxTotal !== undefined ? next.maxTotal : maxTotal,
        recentHours: next.recentHours ?? recentHours,
      })
      setSearchParams({ ...bookParams, ...priceParams })
    })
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
    desireToPurchase: desireToPurchaseFromSearchParams(searchParams),
    favoriteLists: favoriteListsFromSearchParams(searchParams),
    priceOlderDays: priceOlderDaysFromSearchParams(searchParams),
    libraryCheckedOlder: libraryCheckedOlderFromSearchParams(searchParams),
    libraryCheckedOlderDays: libraryCheckedOlderDaysFromSearchParams(searchParams),
    libraryLookupError: libraryLookupErrorFromSearchParams(searchParams),
    chips,
  }), [searchParams, chips])

  const {
    ids: matchingBookIdsList,
    total: searchResultsCount = 0,
    hasMore = false,
    loadMore = () => {},
    isLoading: booksLoading,
    isFetching: booksFetching,
    error: booksError,
  } = useFilteredBookIds(listFilters, { pageSize: CATALOG_PAGE_SIZE })
  const { data: bookCount } = useBookCount()
  const { data: branches = [] } = useBranches()
  const firstBranch = branches[0]

  // Book-level chips, including price chips, are applied by filtered-summaries.
  // Price rows (max total, recent hours, cover chips) stay in the browser.
  // Full book rows are not loaded; the price row already carries title and author.
  // Prices are requested only for the current 100-book window.
  const {
    data: scopedPrices = [],
    isLoading: pricesLoading,
    isFetching: pricesFetching,
    isPlaceholderData: pricesPlaceholder = false,
    error,
  } = usePrices({
    bookIds: matchingBookIdsList,
    enabled: !booksLoading,
  })

  // While the next page is in flight, keep statistics on the books already loaded.
  // Unloaded matches must not be counted as books without prices.
  const settledWindowRef = useRef<number[]>([])
  if (!pricesFetching) settledWindowRef.current = matchingBookIdsList
  const statisticsBookIds = pricesFetching ? settledWindowRef.current : matchingBookIdsList

  const priceStatistics = useMemo(
    () => summarizeBookPrices(statisticsBookIds.map((id) => ({ id })), scopedPrices),
    [statisticsBookIds, scopedPrices],
  )

  const prices = useMemo(() => {
    const matchingBookIds = new Set(matchingBookIdsList)
    // Scope price rows to the filtered book ids (restores pre-#342 noPrices/withPrices/etc behavior).
    // lookupErrors row filter applies on top (shows only error rows, not real listings for those books).
    let rows = scopedPrices.filter((price) => matchingBookIds.has(price.bookId))
    if (chips.lookupErrors) {
      rows = rows.filter(isLookupError)
    }
    return applyPriceFilters(rows, priceChips, maxTotal, Date.now(), recentHours)
  }, [scopedPrices, matchingBookIdsList, chips.lookupErrors, priceChips, maxTotal, recentHours])

  const displayedBookCount = useMemo(() => {
    const ids = new Set<number>()
    for (const price of prices) {
      ids.add(price.bookId)
    }
    return ids.size
  }, [prices])

  const isLoading = pricesLoading || booksLoading
  // The id window grows in memory before the price request returns. Hold the
  // next page until that request has left the placeholder and finished, or a
  // short table keeps asking for the next 100 on every scroll event.
  const [pendingMore, setPendingMore] = useState(false)
  const priceWindowLoading = pricesFetching || pricesPlaceholder
  const loadingMorePrices = pendingMore || priceWindowLoading
  const isFilterPending = !isLoading && !loadingMorePrices && (pricesFetching || booksFetching)

  useEffect(() => {
    if (!pendingMore || priceWindowLoading) return
    setPendingMore(false)
  }, [pendingMore, priceWindowLoading])

  const requestMore = () => {
    if (pendingMore || priceWindowLoading || booksFetching || !hasMore) return
    setPendingMore(true)
    loadMore()
  }

  return (
    <div>
      <PageHeader
        title="Prices"
        description="AbeBooks used-book prices for hardcover, softcover, and library-binding copies in good condition or better."
      />

      {(booksError || error) && (
        <TransientFetchErrorBanner
          error={booksError ?? error}
          onRetry={() => {
            queryClient.invalidateQueries({ queryKey: queryKeys.books.all })
            queryClient.invalidateQueries({ queryKey: queryKeys.prices.all })
          }}
          className="mb-4"
        />
      )}

      <PageCard padding={false} className="relative">
        <div className="p-4 border-b border-gray-200 space-y-3">
          <form
            onSubmit={(e) => {
              e.preventDefault()
              writeUrl({ q: inputValue.trim(), maxTotal: maxTotalInput.trim() })
            }}
            className="flex flex-col sm:flex-row gap-2 items-start"
          >
            <div className="flex-1 w-full">
              <Input
                type="search"
                label="Filter by title or author"
                hideLabel
                placeholder="Filter by title or author..."
                value={inputValue}
                onChange={(e) => setInputValue(e.target.value)}
                data-test="prices-title-filter"
              />
            </div>
            <Button
              type="submit"
              variant="primary"
              leftIcon={<PiMagnifyingGlass />}
              data-test="prices-search-button"
            >
              Search
            </Button>
          </form>
          <Button
            variant="outline"
            to={booksPathFromPriceFilters({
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
            leftIcon={<PiBooks />}
            data-test="open-in-books"
          >
            Open in Titles
          </Button>
          <Button
            variant="outline"
            to="/sellers?multiBook=1"
            data-test="find-multi-book-discounts"
          >
            Multi-title discounts
          </Button>
          <ItemTypeFilters
            selected={selectedItemTypes}
            onToggle={(value: ItemType) => {
              const next = selectedItemTypes.includes(value)
                ? selectedItemTypes.filter((item) => item !== value)
                : [...selectedItemTypes, value]
              writeUrl({ itemTypes: next })
            }}
            onClear={() => writeUrl({ itemTypes: [] })}
          />
          <BookFilters
            chips={chips}
            onToggle={(key) => writeUrl({ chips: toggleBookChip(chips, key) })}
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
            onClearFreeText={() => writeUrl({ chips: clearFreeOnlineTextChips(chips) })}
            libraryCheckedOlder={libraryCheckedOlder}
            libraryCheckedOlderDays={libraryCheckedOlderDays}
            libraryLookupError={libraryLookupError}
            onLibraryCheckedOlderChange={(library, days) =>
              writeUrl({ libraryCheckedOlder: library, libraryCheckedOlderDays: days })
            }
            onLibraryLookupErrorChange={(library) =>
              writeUrl({ libraryLookupError: library })
            }
          />
          <BookLabelFilters
            selectedLabels={selectedLabels}
            onToggleLabel={(label) => writeUrl(toggleGenreLabel(chips, selectedLabels, label))}
            onClearLabels={() => writeUrl(clearGenreSelection(chips))}
            showNone={isLibrarian}
            noneSelected={chips.withoutGenres}
            onToggleNone={() => writeUrl(toggleWithoutGenres(chips, selectedLabels))}
          />
          <StatusFilters
            selected={selectedStatuses}
            onToggle={(value: BookStatusFilter) => {
              const next = selectedStatuses.includes(value)
                ? selectedStatuses.filter((item) => item !== value)
                : [...selectedStatuses, value]
              writeUrl({ statuses: next })
            }}
            onClear={() => writeUrl({ statuses: [] })}
          />
          <BindingFilters
            selected={selectedBindings}
            onToggle={(value: BookCoverType) => {
              const next = selectedBindings.includes(value)
                ? selectedBindings.filter((item) => item !== value)
                : [...selectedBindings, value]
              writeUrl({ bindings: next })
            }}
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
            onToggle={(value: ReadingDifficulty) => {
              const next = selectedDifficulties.includes(value)
                ? selectedDifficulties.filter((item) => item !== value)
                : [...selectedDifficulties, value]
              writeUrl({ readingDifficulties: next })
            }}
            onClear={() => writeUrl({ readingDifficulties: [] })}
          />
          <DesireToPurchaseFilters
            selected={selectedDesireToPurchase}
            onToggle={(value: DesireToPurchaseFilter) => {
              const next = selectedDesireToPurchase.includes(value)
                ? selectedDesireToPurchase.filter((item) => item !== value)
                : [...selectedDesireToPurchase, value]
              writeUrl({ desireToPurchase: next })
            }}
            onClear={() => writeUrl({ desireToPurchase: [] })}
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
          <BookPriceFilters
            chips={chips}
            onToggle={(key) => writeUrl({ chips: { ...chips, [key]: !chips[key] } })}
            priceOlderDays={priceOlderDays}
            onPriceOlderDaysChange={(days) =>
              writeUrl({ chips: { ...chips, priceOlder: true }, priceOlderDays: days })
            }
            listingFilters={
              <PriceFilters
                chips={priceChips}
                onToggle={(key) => writeUrl({ priceChips: { ...priceChips, [key]: !priceChips[key] } })}
                recentHours={recentHours}
                onRecentHoursChange={(hours) =>
                  writeUrl({ priceChips: { ...priceChips, recent: true }, recentHours: hours })
                }
              />
            }
            maxTotal={maxTotalInput}
            onMaxTotalChange={(value) => {
              setMaxTotalInput(value)
              writeUrl({ maxTotal: value.trim() })
            }}
          />
        </div>

        <div className="p-4">
          <SelectionToolbar dataTest="prices-stats" selected={false}>
            <TableCountPlaceholder
              tableCount={displayedBookCount}
              searchResultsCount={searchResultsCount}
              totalCount={bookCount?.count}
              singular="title"
              plural="titles"
              isLoading={isLoading}
              branchName={firstBranch?.branchName}
              librarySystemName={firstBranch?.librarySystemName}
              extraTableCounts={[
                {
                  count: prices.length,
                  singular: 'price',
                  plural: 'prices',
                  dataTest: 'price-row-count',
                },
              ]}
            />
          </SelectionToolbar>
          <PriceTable prices={prices} isLoading={isLoading} />
        </div>

        <CatalogLoadMore
          hasMore={hasMore}
          isLoadingMore={loadingMorePrices}
          shownCount={matchingBookIdsList.length}
          onLoadMore={requestMore}
          data-test="prices-load-more"
        />
        <LoadingOverlay show={isFilterPending} />
        <TableSummary
          count={matchingBookIdsList.length}
          total={searchResultsCount}
          singular="title"
          plural="titles"
          isLoading={isLoading}
        />
        <PriceStatisticsSummary stats={priceStatistics} isLoading={isLoading} />
      </PageCard>
    </div>
  )
}
