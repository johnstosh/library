// (c) Copyright 2025 by Muczynski
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Input } from '@/components/ui/Input'
import { Button } from '@/components/ui/Button'
import { Spinner } from '@/components/progress/Spinner'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { useSearch, type SearchFilters } from '@/api/search'
import { BookFilters } from '@/pages/books/components/BookFilters'
import { CatalogPreviewLine } from '@/pages/books/components/CatalogPreviewLine'
import { BookLabelFilters } from '@/pages/books/components/BookLabelFilters'
import { ItemTypeFilters } from '@/pages/books/components/ItemTypeFilters'
import { LanguageFilters } from '@/pages/books/components/LanguageFilters'
import { ReadingDifficultyFilters } from '@/pages/books/components/ReadingDifficultyFilters'
import { useBookLanguages } from '@/api/languages'
import { StatusFilters } from '@/pages/books/components/StatusFilters'
import {
  clearFreeOnlineTextChips,
  clearGenreSelection,
  clearLibraryChips,
  isAnyChipActive,
  toggleBookChip,
  toggleGenreLabel,
  toggleWithoutGenres,
  withoutGenresForViewer,
} from '@/utils/bookChipFilters'
import {
  bookFilterParamsForUrl,
  booksPathFromFilters,
  chipsFromSearchParams,
  favoriteListsFromSearchParams,
  labelsFromSearchParams,
  languagesFromSearchParams,
  libraryCheckedOlderDaysFromSearchParams,
  libraryCheckedOlderFromSearchParams,
  libraryLookupErrorFromSearchParams,
  pageFromSearchParams,
} from '@/utils/bookFilterParams'
import { previewBindingLabel } from '@/utils/bookBinding'
import { itemTypesFromSearchParams } from '@/utils/itemType'
import { readingDifficultiesFromSearchParams } from '@/utils/readingDifficulty'
import {
  bookStatusesFromSearchParams,
  type BookStatusFilter,
} from '@/utils/bookStatus'
import { FavoriteListFilters } from '@/pages/books/components/FavoriteListFilters'
import { favoriteListChips, useFavoriteSummary } from '@/api/favorites'
import type { ItemType, ReadingDifficulty } from '@/types/enums'
import { formatBookStatus, parseSpaceSeparatedUrls, grokipediaUrls, extractDomain, isFreeAudioUrl } from '@/utils/formatters'
import { PiMagnifyingGlass, PiBook, PiBooks, PiUser } from 'react-icons/pi'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { bookStatusTone } from '@/utils/status'
import { IconButton } from '@/components/ui/IconButton'
import { EntityLink } from '@/components/ui/EntityLink'
import {
  AuthorIcon,
  BookIcon,
  BooksIcon,
  DeleteIcon,
  EditIcon,
  FreeAudioIcon,
  FreeTextIcon,
  GrokipediaIcon,
} from '@/components/ui/Icons'
import { PageHeader } from '@/components/ui/PageHeader'
import { useToast } from '@/hooks/useToast'
import { PageCard } from '@/components/ui/PageCard'
import { CoverThumbnail } from '@/components/ui/CoverThumbnail'
import { BookAuthorLine } from '@/pages/books/components/BookAuthorLine'
import { FavoriteStar } from '@/components/favorites/FavoriteStar'
import { TransientFetchErrorBanner } from '@/components/ui/TransientFetchErrorBanner'
import { useQueryClient } from '@tanstack/react-query'
import { EmptyState } from '@/components/ui/EmptyState'
import { useIsLibrarian } from '@/stores/authStore'
import { useDeleteBook } from '@/api/books'
import { useDeleteAuthor } from '@/api/authors'
import type { BookDto, AuthorDto } from '@/types/dtos'

// ─── Main search page ─────────────────────────────────────────────────────────

export function SearchPage() {
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useSearchParams()
  const isLibrarian = useIsLibrarian()
  const urlQuery = searchParams.get('q') ?? ''
  const bookPage = pageFromSearchParams(searchParams, 'bookPage')
  const authorPage = pageFromSearchParams(searchParams, 'authorPage')

  const filters: SearchFilters = withoutGenresForViewer(
    chipsFromSearchParams(searchParams, 'search'),
    isLibrarian,
  )
  const selectedLabels = labelsFromSearchParams(searchParams)
  const selectedDifficulties = readingDifficultiesFromSearchParams(searchParams)
  const selectedItemTypes = itemTypesFromSearchParams(searchParams)
  const selectedStatuses = bookStatusesFromSearchParams(searchParams)
  const selectedLanguages = languagesFromSearchParams(searchParams)
  const { data: languageOptions = [] } = useBookLanguages()
  const selectedFavoriteLists = favoriteListsFromSearchParams(searchParams)
  const libraryCheckedOlder = libraryCheckedOlderFromSearchParams(searchParams)
  const libraryCheckedOlderDays = libraryCheckedOlderDaysFromSearchParams(searchParams)
  const libraryLookupError = libraryLookupErrorFromSearchParams(searchParams)
  const { data: favoriteSummary } = useFavoriteSummary()
  const favoriteChips = favoriteListChips(favoriteSummary?.lists, 'search')

  const [inputValue, setInputValue] = useState(urlQuery)
  const pageSize = 20

  useEffect(() => {
    setInputValue(urlQuery)
  }, [urlQuery])

  const hasSearched = searchParams.has('q')
  const hasFilters =
    isAnyChipActive(filters)
    || selectedLabels.length > 0
    || selectedDifficulties.length > 0
    || selectedItemTypes.length > 0
    || selectedStatuses.length > 0
    || selectedLanguages.length > 0
    || selectedFavoriteLists.length > 0
    || libraryCheckedOlder !== ''
    || libraryLookupError !== ''

  const { data, isLoading, error } = useSearch(
    urlQuery,
    bookPage,
    authorPage,
    pageSize,
    filters,
    hasSearched || hasFilters,
    selectedLabels,
    selectedDifficulties,
    selectedFavoriteLists,
    selectedStatuses,
    libraryCheckedOlder,
    libraryCheckedOlderDays,
    libraryLookupError,
    selectedLanguages,
    selectedItemTypes,
  )

  const writeUrl = (next: {
    chips?: SearchFilters
    labels?: string[]
    readingDifficulties?: string[]
    itemTypes?: string[]
    statuses?: string[]
    languages?: string[]
    favoriteLists?: string[]
    q?: string
    includeQ?: boolean
    bookPage?: number
    authorPage?: number
    libraryCheckedOlder?: string
    libraryCheckedOlderDays?: number
    libraryLookupError?: string
  }) => {
    const includeQ = next.includeQ ?? hasSearched
    setSearchParams(
      bookFilterParamsForUrl(
        {
          chips: next.chips ?? filters,
          labels: next.labels ?? selectedLabels,
          readingDifficulties: next.readingDifficulties ?? selectedDifficulties,
          itemTypes: next.itemTypes ?? selectedItemTypes,
          statuses: next.statuses ?? selectedStatuses,
          languages: next.languages ?? selectedLanguages,
          favoriteLists: next.favoriteLists ?? selectedFavoriteLists,
          q: next.q !== undefined ? next.q : urlQuery,
          bookPage: next.bookPage ?? 0,
          authorPage: next.authorPage ?? 0,
          includeBlankQuery: includeQ,
          libraryCheckedOlder: next.libraryCheckedOlder !== undefined
            ? next.libraryCheckedOlder
            : libraryCheckedOlder,
          libraryCheckedOlderDays: next.libraryCheckedOlderDays ?? libraryCheckedOlderDays,
          libraryLookupError: next.libraryLookupError !== undefined
            ? next.libraryLookupError
            : libraryLookupError,
        },
        'search',
      ),
    )
  }

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault()
    writeUrl({ q: inputValue.trim(), includeQ: true })
  }

  const handleFilterToggle = (key: keyof SearchFilters) => {
    writeUrl({ chips: toggleBookChip(filters, key) })
  }

  const handleToggleLabel = (label: string) => {
    writeUrl(toggleGenreLabel(filters, selectedLabels, label))
  }

  const handleClearLabels = () => {
    writeUrl(clearGenreSelection(filters))
  }

  const handleToggleDifficulty = (value: ReadingDifficulty) => {
    const next = selectedDifficulties.includes(value)
      ? selectedDifficulties.filter((item) => item !== value)
      : [...selectedDifficulties, value]
    writeUrl({ readingDifficulties: next })
  }

  const handleClearDifficulties = () => {
    writeUrl({ readingDifficulties: [] })
  }

  const handleToggleStatus = (value: BookStatusFilter) => {
    const next = selectedStatuses.includes(value)
      ? selectedStatuses.filter((item) => item !== value)
      : [...selectedStatuses, value]
    writeUrl({ statuses: next })
  }

  const handleClearStatuses = () => {
    writeUrl({ statuses: [] })
  }

  const handleToggleFavoriteList = (listName: string) => {
    const next = selectedFavoriteLists.includes(listName)
      ? selectedFavoriteLists.filter((name) => name !== listName)
      : [...selectedFavoriteLists, listName]
    writeUrl({ favoriteLists: next })
  }

  const handleClearFavoriteLists = () => {
    writeUrl({ favoriteLists: [] })
  }

  const handleBookPageChange = (newPage: number) => {
    writeUrl({ bookPage: newPage, authorPage, includeQ: hasSearched })
  }

  const handleAuthorPageChange = (newPage: number) => {
    writeUrl({ bookPage, authorPage: newPage, includeQ: hasSearched })
  }

  const openInBooksTo = booksPathFromFilters({
    chips: filters,
    labels: selectedLabels,
    readingDifficulties: selectedDifficulties,
    itemTypes: selectedItemTypes,
    statuses: selectedStatuses,
    languages: selectedLanguages,
    favoriteLists: selectedFavoriteLists,
    q: inputValue.trim() || urlQuery,
    libraryCheckedOlder,
    libraryCheckedOlderDays,
    libraryLookupError,
  })

  const hasResults = data && (data.books.length > 0 || data.authors.length > 0)
  const noResults = (hasSearched || hasFilters) && !isLoading && data && data.books.length === 0 && data.authors.length === 0

  return (
    <div className="max-w-4xl mx-auto">
      <PageHeader
        title="Search Library"
        description={
          <>
            Search for titles and authors by title or name.
            <br />
            Use the filters to browse.
          </>
        }
      />

      {/* Search Form */}
      <PageCard padding={false} className="mb-8">
        <form onSubmit={handleSearch} className="p-4 space-y-3">
          <div className="flex gap-2 items-start" data-test="search-controls">
            <div className="flex-1 min-w-0">
              <Input
                type="search"
                value={inputValue}
                onChange={(e) => setInputValue(e.target.value)}
                placeholder="Enter a title or author name..."
                data-test="search-input"
              />
            </div>
            <Button
              type="submit"
              variant="primary"
              disabled={isLoading}
              leftIcon={<PiMagnifyingGlass />}
              data-test="search-button"
            >
              Search
            </Button>
          </div>
          {isLibrarian && (
            <Button
              variant="outline"
              to={openInBooksTo}
              leftIcon={<PiBooks />}
              data-test="open-in-books"
            >
              Open in Titles
            </Button>
          )}

          <div data-test="search-filter-chips">
            <BookFilters
              chips={filters}
              onToggle={handleFilterToggle}
              showAvailabilityFilters
              showCatalogerFilters={false}
              onClearLibraries={() =>
                writeUrl({
                  chips: clearLibraryChips(filters),
                  libraryCheckedOlder: '',
                  libraryLookupError: '',
                })
              }
              onClearFreeText={() => writeUrl({ chips: clearFreeOnlineTextChips(filters) })}
              showRecentArrivals={false}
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
          </div>

          {/* Label Filter Buttons */}
          <BookLabelFilters
            selectedLabels={selectedLabels}
            onToggleLabel={handleToggleLabel}
            onClearLabels={handleClearLabels}
            showNone={isLibrarian}
            noneSelected={filters.withoutGenres}
            onToggleNone={() => writeUrl(toggleWithoutGenres(filters, selectedLabels))}
          />
          <StatusFilters
            selected={selectedStatuses}
            onToggle={handleToggleStatus}
            onClear={handleClearStatuses}
          />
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
          <ReadingDifficultyFilters
            selected={selectedDifficulties}
            onToggle={handleToggleDifficulty}
            onClear={handleClearDifficulties}
          />
          <FavoriteListFilters
            lists={favoriteChips}
            selected={selectedFavoriteLists}
            onToggle={handleToggleFavoriteList}
            onClear={handleClearFavoriteLists}
          />
        </form>
      </PageCard>

      {/* Loading State */}
      {isLoading && (
        <div className="flex justify-center py-12">
          <Spinner size="lg" />
        </div>
      )}

      {/* Error State */}
      {error && (
        <TransientFetchErrorBanner
          error={error}
          onRetry={() => {
            queryClient.invalidateQueries({ queryKey: ['search'] })
          }}
          className="mb-4"
        />
      )}

      {/* No Results */}
      {noResults && (
        <EmptyState
          message={urlQuery ? `No titles or authors found for "${urlQuery}"` : 'No titles or authors found'}
        />
      )}

      {/* Search Results */}
      {hasResults && (
        <div className="space-y-8">
          {/* Books Results */}
          {data.books.length > 0 && (
            <div data-test="search-results-books">
              <div className="flex items-center gap-2 mb-4">
                <PiBook className="w-6 h-6 text-primary-600" />
                <h2 className="text-2xl font-bold text-gray-900">
                  Titles
                  <span className="ml-2 text-base font-normal text-gray-500">
                    ({data.bookPage.totalElements} {data.bookPage.totalElements === 1 ? 'result' : 'results'})
                  </span>
                </h2>
              </div>

              <PageCard padding={false} className="overflow-hidden">
                <div className="divide-y divide-gray-200">
                  {data.books.map((book) => (
                    <BookResult
                      key={book.id}
                      book={book}
                      isLibrarian={isLibrarian}
                    />
                  ))}
                </div>

                {/* Books Pagination */}
                {data.bookPage.totalPages > 1 && (
                  <div className="px-4 py-3 bg-gray-50 border-t border-gray-200 flex items-center justify-between" data-test="search-pagination-books">
                    <div className="text-sm text-gray-700">
                      Page {data.bookPage.currentPage + 1} of {data.bookPage.totalPages}
                    </div>
                    <div className="flex gap-2">
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => handleBookPageChange(bookPage - 1)}
                        disabled={bookPage === 0}
                        data-test="books-prev-page"
                      >
                        Previous
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => handleBookPageChange(bookPage + 1)}
                        disabled={bookPage >= data.bookPage.totalPages - 1}
                        data-test="books-next-page"
                      >
                        Next
                      </Button>
                    </div>
                  </div>
                )}
              </PageCard>
            </div>
          )}

          {/* Authors Results */}
          {data.authors.length > 0 && (
            <div data-test="search-results-authors">
              <div className="flex items-center gap-2 mb-4">
                <PiUser className="w-6 h-6 text-purple-600" />
                <h2 className="text-2xl font-bold text-gray-900">
                  Authors
                  <span className="ml-2 text-base font-normal text-gray-500">
                    ({data.authorPage.totalElements} {data.authorPage.totalElements === 1 ? 'result' : 'results'})
                  </span>
                </h2>
              </div>

              <PageCard padding={false} className="overflow-hidden">
                <div className="divide-y divide-gray-200">
                  {data.authors.map((author) => (
                    <AuthorResult
                      key={author.id}
                      author={author}
                      isLibrarian={isLibrarian}
                    />
                  ))}
                </div>

                {/* Authors Pagination */}
                {data.authorPage.totalPages > 1 && (
                  <div className="px-4 py-3 bg-gray-50 border-t border-gray-200 flex items-center justify-between" data-test="search-pagination-authors">
                    <div className="text-sm text-gray-700">
                      Page {data.authorPage.currentPage + 1} of {data.authorPage.totalPages}
                    </div>
                    <div className="flex gap-2">
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => handleAuthorPageChange(authorPage - 1)}
                        disabled={authorPage === 0}
                        data-test="authors-prev-page"
                      >
                        Previous
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => handleAuthorPageChange(authorPage + 1)}
                        disabled={authorPage >= data.authorPage.totalPages - 1}
                        data-test="authors-next-page"
                      >
                        Next
                      </Button>
                    </div>
                  </div>
                )}
              </PageCard>
            </div>
          )}
        </div>
      )}
    </div>
  )
}

// ─── Book Result Component ────────────────────────────────────────────────────

interface BookResultProps {
  book: BookDto
  isLibrarian: boolean
}

function BookResult({ book, isLibrarian }: BookResultProps) {
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
  const deleteBook = useDeleteBook()
  const toast = useToast()

  const handleDelete = async () => {
    try {
      await deleteBook.mutateAsync(book.id)
      setShowDeleteConfirm(false)
    } catch (error) {
      console.error('Failed to delete title:', error)
      toast.error('Failed to delete title')
    }
  }

  const freeTextUrls = parseSpaceSeparatedUrls(book.freeTextUrl)

  return (
    <>
      <div className="p-4 hover:bg-gray-50 transition-colors" data-test={`book-result-${book.id}`}>
        <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-3">
          <div className="flex items-start gap-3 flex-1 min-w-0">
            <CoverThumbnail
              photoId={book.firstPhotoId}
              checksum={book.firstPhotoChecksum}
              alt={`Cover of ${book.title}`}
              dataTest={`book-result-cover-${book.id}`}
            />
            <div className="flex-1 min-w-0">
              <h3 className="text-lg font-semibold text-gray-900">
                <EntityLink to={`/titles/${book.id}`} data-test={`book-result-title-${book.id}`}>
                  {book.title}
                </EntityLink>
              </h3>
              <BookAuthorLine
                book={book}
                linkTestId={`book-result-author-name-${book.id}`}
                grokipediaTestId={`book-result-author-grokipedia-${book.id}`}
                className="text-gray-600 mt-1 flex items-center gap-1 flex-wrap"
              />
              <CatalogPreviewLine
                book={book}
                testId={`book-result-reading-difficulty-${book.id}`}
                className="text-sm text-gray-500 mt-1"
              />
              <div className="text-sm text-gray-500" data-test={`book-result-binding-${book.id}`}>
                {previewBindingLabel(book)}
              </div>
              {(book.publicationYear || book.publisher || book.library) && (
                <div
                  className="hidden sm:flex items-center gap-4 mt-2 text-sm text-gray-500"
                  data-test={`book-result-meta-${book.id}`}
                >
                  {book.publicationYear && <span>{book.publicationYear}</span>}
                  {book.publisher && <span>{book.publisher}</span>}
                  {book.library && <span className="font-medium">{book.library}</span>}
                </div>
              )}
              {book.locNumber && (
                <div className="mt-2 text-sm text-gray-500">
                  <span className="font-medium">LOC:</span> {book.locNumber}
                </div>
              )}
            </div>
          </div>
          <div className="flex flex-row flex-wrap sm:flex-col sm:items-end items-center gap-2 sm:gap-1">
            <StatusBadge tone={bookStatusTone(book.status)}>
              {formatBookStatus(book.status)}
            </StatusBadge>
            {(freeTextUrls.length > 0 || grokipediaUrls(book.grokipediaUrl).length > 0) && (
              <div className="flex gap-1">
                {freeTextUrls.map((url, index) => {
                  const audio = isFreeAudioUrl(url)
                  return (
                  <IconButton
                    key={index}
                    href={url}
                    icon={audio ? <FreeAudioIcon /> : <FreeTextIcon />}
                    label={`${audio ? 'Free audio' : 'Free text'}: ${extractDomain(url)}`}
                    tone="success"
                    data-test={`book-result-${audio ? 'free-audio' : 'free-text'}-${book.id}-${index}`}
                  />
                  )
                })}
                {grokipediaUrls(book.grokipediaUrl).map((url, index) => (
                  <IconButton
                    key={url}
                    href={url}
                    icon={<GrokipediaIcon />}
                    label="View on Grokipedia"
                    tone="warning"
                    data-test={index === 0 ? `book-result-grokipedia-${book.id}` : `book-result-grokipedia-${book.id}-${index}`}
                  />
                ))}
              </div>
            )}
            <div className="flex gap-1 items-center">
              <FavoriteStar itemType="BOOK" itemId={book.id} />
              <IconButton
                to={`/titles/${book.id}`}
                icon={<BookIcon />}
                label="View Details"
                data-test={`book-result-view-${book.id}`}
              />
              {book.authorId && (
                <IconButton
                  to={`/authors/${book.authorId}`}
                  icon={<AuthorIcon />}
                  label="See Author"
                  tone="info"
                  data-test={`book-result-author-${book.id}`}
                />
              )}
            </div>
            {isLibrarian && (
              <div className="flex gap-1">
                <IconButton
                  to={`/titles/${book.id}/edit`}
                  icon={<EditIcon />}
                  label="Edit"
                  tone="primary"
                  data-test={`book-result-edit-${book.id}`}
                />
                <IconButton
                  icon={<DeleteIcon />}
                  label="Delete"
                  tone="danger"
                  onClick={() => setShowDeleteConfirm(true)}
                  data-test={`book-result-delete-${book.id}`}
                />
              </div>
            )}
          </div>
        </div>
      </div>

      <ConfirmDialog
        isOpen={showDeleteConfirm}
        onClose={() => setShowDeleteConfirm(false)}
        onConfirm={handleDelete}
        title="Delete Title"
        message="Are you sure you want to delete this title? This action cannot be undone."
        confirmText="Delete"
        variant="danger"
        isLoading={deleteBook.isPending}
      />
    </>
  )
}

// ─── Author Result Component ──────────────────────────────────────────────────

interface AuthorResultProps {
  author: AuthorDto
  isLibrarian: boolean
}

function AuthorResult({ author, isLibrarian }: AuthorResultProps) {
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
  const deleteAuthor = useDeleteAuthor()
  const toast = useToast()

  const handleDelete = async () => {
    try {
      await deleteAuthor.mutateAsync(author.id)
      setShowDeleteConfirm(false)
    } catch (error) {
      console.error('Failed to delete author:', error)
      toast.error('Failed to delete author')
    }
  }

  return (
    <>
      <div className="p-4 hover:bg-gray-50 transition-colors" data-test={`author-result-${author.id}`}>
        <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-3">
          <div className="flex items-start gap-3 flex-1 min-w-0">
            <CoverThumbnail
              photoId={author.firstPhotoId}
              checksum={author.firstPhotoChecksum}
              alt={`Photo of ${author.name}`}
              dataTest={`author-result-cover-${author.id}`}
            />
            <div className="flex-1 min-w-0">
              <h3 className="text-lg font-semibold text-gray-900">
                <EntityLink to={`/authors/${author.id}`} data-test={`author-result-name-${author.id}`}>
                  {author.name}
                </EntityLink>
              </h3>
              {(author.dateOfBirth || author.dateOfDeath) && (
                <p className="text-gray-600 mt-1">
                  {author.dateOfBirth && <span>{author.dateOfBirth.split('-')[0]}</span>}
                  {author.dateOfBirth && author.dateOfDeath && <span> - </span>}
                  {author.dateOfDeath && <span>{author.dateOfDeath.split('-')[0]}</span>}
                </p>
              )}
              {author.briefBiography && (
                <p className="text-gray-700 mt-2 line-clamp-2">{author.briefBiography}</p>
              )}
            </div>
          </div>
          <div className="flex flex-row flex-wrap sm:flex-col sm:items-end items-center gap-2 sm:gap-1">
            {author.bookCount !== undefined && (
              <StatusBadge tone="emphasis">
                {author.bookCount} {author.bookCount === 1 ? 'title' : 'titles'}
              </StatusBadge>
            )}
            <div className="flex items-center gap-1">
              <FavoriteStar itemType="AUTHOR" itemId={author.id} />
              <IconButton
                to={`/authors/${author.id}`}
                icon={<AuthorIcon />}
                label="View Details"
                data-test={`author-result-view-${author.id}`}
              />
              {grokipediaUrls(author.grokipediaUrl).map((url, index) => (
                <IconButton
                  key={url}
                  href={url}
                  icon={<GrokipediaIcon />}
                  label="View on Grokipedia"
                  tone="warning"
                  data-test={index === 0 ? `author-result-grokipedia-${author.id}` : `author-result-grokipedia-${author.id}-${index}`}
                />
              ))}
              <IconButton
                to={`/authors/${author.id}`}
                icon={<BooksIcon />}
                label="See Titles"
                tone="info"
                data-test={`author-result-see-books-${author.id}`}
              />
              {isLibrarian && (
                <>
                  <IconButton
                    to={`/authors/${author.id}/edit`}
                    icon={<EditIcon />}
                    label="Edit"
                    tone="primary"
                    data-test={`author-result-edit-${author.id}`}
                  />
                  <IconButton
                    icon={<DeleteIcon />}
                    label="Delete"
                    tone="danger"
                    onClick={() => setShowDeleteConfirm(true)}
                    data-test={`author-result-delete-${author.id}`}
                  />
                </>
              )}
            </div>
          </div>
        </div>
      </div>

      <ConfirmDialog
        isOpen={showDeleteConfirm}
        onClose={() => setShowDeleteConfirm(false)}
        onConfirm={handleDelete}
        title="Delete Author"
        message="Are you sure you want to delete this author? This action cannot be undone."
        confirmText="Delete"
        variant="danger"
        isLoading={deleteAuthor.isPending}
      />
    </>
  )
}
