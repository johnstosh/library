// (c) Copyright 2025 by Muczynski
import { useNavigate, useParams } from 'react-router-dom'
import { Button } from '@/components/ui/Button'
import { PhotoSection } from '@/components/photos/PhotoSection'
import { useBook, useCloneBook, useDeleteBook } from '@/api/books'
import { useTitleLoaned } from '@/api/loans'
import { useLookupSingleYdl } from '@/api/ydl-lookup'
import { useLookupSingleEmu } from '@/api/emu-lookup'
import { useLookupSingleAcla } from '@/api/acla-lookup'
import { useLookupSingleWcc } from '@/api/wcc-lookup'
import { useLookupSingleMsu } from '@/api/msu-lookup'
import { formatBookStatus, formatDateTime, parseISODateSafe, parseSpaceSeparatedUrls, grokipediaUrls, extractDomain } from '@/utils/formatters'
import { formatFeastDay } from '@/utils/feastDay'
import { formatBookLabel } from './components/BookLabelFilters'
import { aclaCatalogSearchUrl, emuCatalogSearchUrl, msuCatalogSearchUrl, wccCatalogSearchUrl, ydlCatalogSearchUrl } from '@/utils/bookTitle'
import { loansNewPathFromBook } from '@/utils/loanCheckout'
import { PageLoading } from '@/components/progress/PageLoading'
import { PiCopy, PiPencil, PiTrash, PiMagnifyingGlass, PiCheckCircle, PiXCircle, PiBookOpen } from 'react-icons/pi'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { bookStatusTone } from '@/utils/status'
import { EntityLink } from '@/components/ui/EntityLink'
import { TEXT_LINK_UNDERLINE_CLASS } from '@/components/ui/IconButton'
import { BackLink } from '@/components/ui/BackLink'
import { EntityNotFound } from '@/components/ui/EntityNotFound'
import { MarkdownText } from '@/components/ui/MarkdownText'
import { PageCard } from '@/components/ui/PageCard'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { FavoriteStar } from '@/components/favorites/FavoriteStar'
import { useAuthStore, useIsAuthenticated, useIsLibrarian } from '@/stores/authStore'
import { useState } from 'react'
import { ErrorMessage } from '@/components/ui/ErrorMessage'
import { TransientFetchErrorBanner } from '@/components/ui/TransientFetchErrorBanner'
import { useQueryClient } from '@tanstack/react-query'
import { queryKeys } from '@/config/queryClient'
import { DESIRE_TO_PURCHASE_LABELS } from '@/utils/desireToPurchase'
import { bookBindingDisplay } from '@/utils/bookBinding'
import { readingDifficultyLabel } from '@/utils/readingDifficulty'
import { approvalDetailLines, approvalTypeLabel } from '@/utils/ecclesiasticalApprovals'
import {
  FIRST_LINE_LABEL,
  FIRST_LINE_LOCATION_LABEL,
  FIRST_LINE_LOCATION_TOOLTIP,
  FIRST_LINE_TOOLTIP,
  LAST_LINE_LABEL,
  LAST_LINE_TOOLTIP,
} from './bookLines'

function CatalogText({ label, value, tooltip, testId }: { label: string; value?: string | null; tooltip: string; testId: string }) {
  if (!value) return null
  return (
    <div className="mt-4 pt-4 border-t border-gray-200">
      <p className="text-sm font-medium text-gray-500 cursor-help" title={tooltip}>{label}</p>
      <p className="text-gray-900 whitespace-pre-wrap" data-test={testId}>{value}</p>
    </div>
  )
}

function holdingStatus(available: boolean | null | undefined) {
  if (available == null) {
    return 'Unknown'
  }
  if (available) {
    return (
      <>
        <PiCheckCircle className="text-green-600" /> Available
      </>
    )
  }
  return (
    <>
      <PiXCircle className="text-gray-400" /> Not available
    </>
  )
}

const itemTypeLabels: Record<string, string> = { music: 'Music', literature: 'Literature', art: 'Art' }
const desirePurchaseLabels = DESIRE_TO_PURCHASE_LABELS

function itemTypeLabel(value?: string | null) {
  if (!value) return 'Literature'
  return itemTypeLabels[value] ?? value
}

function CatalogLines({ label, values, testId }: { label: string; values?: string[]; testId: string }) {
  if (!values || values.length === 0) return null
  return (
    <div className="mt-4 pt-4 border-t border-gray-200">
      <p className="text-sm font-medium text-gray-500">{label}</p>
      <p className="text-gray-900 whitespace-pre-wrap" data-test={testId}>{values.join('\n')}</p>
    </div>
  )
}

export function BookViewPage() {
  const navigate = useNavigate()
  const { id } = useParams<{ id: string }>()
  const bookId = id ? parseInt(id, 10) : 0
  const queryClient = useQueryClient()
  const { data: book, isLoading, error: bookError } = useBook(bookId)
  const { data: titleLoaned, isError: titleLoanedError } = useTitleLoaned(bookId)
  const cloneBook = useCloneBook()
  const deleteBook = useDeleteBook()
  const lookupYdl = useLookupSingleYdl()
  const lookupEmu = useLookupSingleEmu()
  const lookupAcla = useLookupSingleAcla()
  const lookupWcc = useLookupSingleWcc()
  const lookupMsu = useLookupSingleMsu()
  const isLibrarian = useIsLibrarian()
  const isAuthenticated = useIsAuthenticated()
  const currentUser = useAuthStore((state) => state.user)
  const loaned = titleLoaned?.loaned === true
  const canCheckout = isAuthenticated && book?.status === 'ACTIVE' && titleLoaned != null && !loaned
  const canView = isLibrarian || book?.status !== 'REQUESTED'
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
  const [error, setError] = useState('')

  const handleYdlLookup = async () => {
    try {
      await lookupYdl.mutateAsync(bookId)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up YDL availability')
    }
  }

  const handleEmuLookup = async () => {
    try {
      await lookupEmu.mutateAsync(bookId)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up EMU availability')
    }
  }

  const handleAclaLookup = async () => {
    try {
      await lookupAcla.mutateAsync(bookId)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up ACLA availability')
    }
  }

  const handleWccLookup = async () => {
    try {
      await lookupWcc.mutateAsync(bookId)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up WCC availability')
    }
  }
  const handleMsuLookup = async () => {
    try {
      await lookupMsu.mutateAsync(bookId)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up MSU availability')
    }
  }

  const handleClone = async () => {
    try {
      await cloneBook.mutateAsync(bookId)
      navigate('/titles')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to clone book')
    }
  }

  const handleDelete = async () => {
    try {
      await deleteBook.mutateAsync(bookId)
      navigate('/titles')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete title')
      setShowDeleteConfirm(false)
    }
  }

  const handleEdit = () => {
    navigate(`/titles/${bookId}/edit`)
  }

  const handleCheckoutThisBook = () => {
    if (!book) return
    navigate(loansNewPathFromBook(book, currentUser?.username))
  }

  const handleBack = () => {
    navigate(isAuthenticated ? '/titles' : '/search')
  }

  if (isLoading) {
    return <PageLoading />
  }

  if (!book || !canView) {
    return (
      <EntityNotFound
        title="Title Not Found"
        entityLabel="title"
        onBack={handleBack}
        backLabel={isAuthenticated ? 'Return to Titles' : 'Return to Search'}
      />
    )
  }

  return (
    <div className="max-w-4xl mx-auto">
      {isAuthenticated ? (
        <BackLink onClick={handleBack} data-test="back-to-books">
          Back to Titles
        </BackLink>
      ) : (
        <BackLink onClick={handleBack} data-test="back-to-search">
          Back to Search
        </BackLink>
      )}

      <PageCard padding={false}>
        {/* Header */}
        <div className="px-6 py-4 border-b border-gray-200">
          <div className="flex items-start justify-between">
            <h1 className="text-2xl font-bold text-gray-900 flex items-center gap-2" data-test="book-title">
              <span>{book.title}</span>
              <FavoriteStar itemType="BOOK" itemId={book.id} />
            </h1>
            {book.alternateTitles && book.alternateTitles.length > 0 && (
              <p className="text-gray-600 text-lg -mt-1 pl-0.5" data-test="book-alternate-title">
                {book.alternateTitles.join(' · ')}
              </p>
            )}
            {(canCheckout || isLibrarian) && (
              <div className="flex flex-wrap gap-3 justify-end">
                {canCheckout && (
                  <Button
                    variant="primary"
                    onClick={handleCheckoutThisBook}
                    leftIcon={<PiBookOpen />}
                    data-test="checkout-this-book"
                  >
                    Checkout this title
                  </Button>
                )}
                {isLibrarian && (
                  <>
                    <Button
                      variant="outline"
                      onClick={handleEdit}
                      leftIcon={<PiPencil />}
                      data-test="book-view-edit"
                    >
                      Edit
                    </Button>
                    <Button
                      variant="outline"
                      onClick={handleClone}
                      isLoading={cloneBook.isPending}
                      leftIcon={<PiCopy />}
                      data-test="book-view-clone"
                    >
                      Clone
                    </Button>
                    <Button
                      variant="danger"
                      onClick={() => setShowDeleteConfirm(true)}
                      leftIcon={<PiTrash />}
                      data-test="book-view-delete"
                    >
                      Delete
                    </Button>
                  </>
                )}
              </div>
            )}
          </div>
        </div>

        {/* Body */}
        <div className="px-6 py-6 space-y-6">
          {bookError && (
            <TransientFetchErrorBanner
              error={bookError}
              onRetry={() => {
                queryClient.invalidateQueries({ queryKey: queryKeys.books.detail(bookId) })
              }}
              className="mb-4"
            />
          )}
          {error && <ErrorMessage message={error} />}

          {/* Book Info */}
          <div className="bg-gray-50 rounded-lg p-6">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <p className="text-sm font-medium text-gray-500">Author</p>
                <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                  {book.authorId ? (
                    <EntityLink to={`/authors/${book.authorId}`} data-test="book-author-link">
                      {book.author}
                    </EntityLink>
                  ) : (
                    <p className="text-gray-900">{book.author}</p>
                  )}
                  {grokipediaUrls(book.authorGrokipediaUrl).map((url, index) => (
                    <a
                      key={url}
                      href={url}
                      target="_blank"
                      rel="noopener noreferrer"
                      className={TEXT_LINK_UNDERLINE_CLASS}
                      data-test={index === 0 ? 'book-author-grokipedia-link' : `book-author-grokipedia-link-${index}`}
                    >
                      Grokipedia
                    </a>
                  ))}
                </div>
              </div>
              <div>
                <p className="text-sm font-medium text-gray-500">Branch</p>
                <p className="text-gray-900">{book.library}</p>
              </div>
              <div data-test="book-binding">
                <p className="text-sm font-medium text-gray-500">Binding</p>
                <p className="text-gray-900">{bookBindingDisplay(book)}</p>
              </div>
              <div data-test="book-item-type">
                <p className="text-sm font-medium text-gray-500">Item type</p>
                <p className="text-gray-900">{itemTypeLabel(book.itemType)}</p>
              </div>
              <div data-test="book-language">
                <p className="text-sm font-medium text-gray-500">Language</p>
                <p className="text-gray-900">{book.language?.trim() ? book.language : 'Unset'}</p>
              </div>
              {book.additionalAuthors && book.additionalAuthors.length > 0 && (
                <div className="sm:col-span-2" data-test="book-additional-authors">
                  <p className="text-sm font-medium text-gray-500">Additional authors</p>
                  <p className="text-gray-900 whitespace-pre-wrap">{book.additionalAuthors.join('\n')}</p>
                </div>
              )}
              {book.readingDifficulty && (
                <div data-test="book-reading-difficulty">
                  <p className="text-sm font-medium text-gray-500">Reading Difficulty</p>
                  <p className="text-gray-900">{readingDifficultyLabel(book.readingDifficulty)}</p>
                </div>
              )}
              {book.desireToPurchase != null && (
                <div data-test="book-desire-to-purchase">
                  <p className="text-sm font-medium text-gray-500">Desire to Purchase</p>
                  <p className="text-gray-900">{book.desireToPurchase} — {desirePurchaseLabels[book.desireToPurchase]}</p>
                </div>
              )}
              {book.publicationYear && (
                <div>
                  <p className="text-sm font-medium text-gray-500">Publication Year</p>
                  <p className="text-gray-900">{book.publicationYear}</p>
                </div>
              )}
              {book.publisher && (
                <div>
                  <p className="text-sm font-medium text-gray-500">Publisher</p>
                  <p className="text-gray-900">{book.publisher}</p>
                </div>
              )}
              {book.ecclesiasticalApprovals && book.ecclesiasticalApprovals.length > 0 && (
                <div className="sm:col-span-2" data-test="book-ecclesiastical-approvals">
                  <p className="text-sm font-medium text-gray-500">Ecclesiastical approvals</p>
                  <div className="mt-1 space-y-3">
                    {book.ecclesiasticalApprovals.map((approval, index) => (
                      <div key={index} data-test="book-ecclesiastical-approval">
                        <p className="text-gray-900">{approvalTypeLabel(approval.type)}</p>
                        {approvalDetailLines(approval).map((line, lineIndex) => (
                          <p key={lineIndex} className="text-gray-700">{line}</p>
                        ))}
                      </div>
                    ))}
                  </div>
                </div>
              )}
              {book.locNumber && (
                <div>
                  <p className="text-sm font-medium text-gray-500">LOC Call Number</p>
                  <p className="text-gray-900 font-mono">{book.locNumber}</p>
                </div>
              )}
              {grokipediaUrls(book.grokipediaUrl).length > 0 && (
                <div>
                  <p className="text-sm font-medium text-gray-500">Grokipedia</p>
                  <div className="flex flex-col gap-1">
                    {grokipediaUrls(book.grokipediaUrl).map((url, index) => (
                      <a
                        key={url}
                        href={url}
                        target="_blank"
                        rel="noopener noreferrer"
                        className={TEXT_LINK_UNDERLINE_CLASS}
                        data-test={index === 0 ? 'book-grokipedia-link' : `book-grokipedia-link-${index}`}
                      >
                        View on Grokipedia
                      </a>
                    ))}
                  </div>
                </div>
              )}
              {book.freeTextUrl && parseSpaceSeparatedUrls(book.freeTextUrl).length > 0 && (
                <div>
                  <p className="text-sm font-medium text-gray-500">Free Online Text</p>
                  <div className="flex flex-wrap gap-2">
                    {parseSpaceSeparatedUrls(book.freeTextUrl).map((url, index) => (
                      <a
                        key={index}
                        href={url}
                        target="_blank"
                        rel="noopener noreferrer"
                        className={TEXT_LINK_UNDERLINE_CLASS}
                        data-test={`book-free-text-link-${index}`}
                      >
                        {extractDomain(url)}
                      </a>
                    ))}
                  </div>
                </div>
              )}
              <p className="text-xs text-gray-500" data-test="free-text-last-searched">
                Last searched: {book.freeTextLastSearched ? formatDateTime(book.freeTextLastSearched) : 'never'}
              </p>
              <div>
                <p className="text-sm font-medium text-gray-500">Electronic Resource</p>
                <p className="text-gray-900" data-test="book-electronic-resource">
                  {book.electronicResource ? 'Yes' : 'No'}
                </p>
              </div>
              <div>
                <p className="text-sm font-medium text-gray-500">Status</p>
                <StatusBadge tone={bookStatusTone(book.status)}>
                  {formatBookStatus(book.status)}
                </StatusBadge>
              </div>
              {book.dateAddedToLibrary && (
                <div>
                  <p className="text-sm font-medium text-gray-500">Date Added</p>
                  <p className="text-gray-900">
                    {formatDateTime(book.dateAddedToLibrary)}
                  </p>
                </div>
              )}
              {book.lastModified && (
                <div data-test="book-last-modified">
                  <p className="text-sm font-medium text-gray-500">Last Modified</p>
                  <p className="text-gray-900">
                    {parseISODateSafe(book.lastModified).toLocaleDateString()}
                  </p>
                </div>
              )}
              <div data-test="book-loan-status">
                <p className="text-sm font-medium text-gray-500">Availability</p>
                {titleLoanedError ? (
                  <p className="text-gray-500">Could not check availability</p>
                ) : titleLoaned == null ? (
                  <p className="text-gray-500">Checking…</p>
                ) : (
                  <StatusBadge tone={loaned ? 'info' : 'success'} data-test="book-loaned-badge">
                    {loaned ? 'Currently on loan' : 'Available'}
                  </StatusBadge>
                )}
              </div>
              {isLibrarian && (
                <div data-test="book-loan-count">
                  <p className="text-sm font-medium text-gray-500">Active Loans</p>
                  <p className="text-gray-900">{book.loanCount ?? 0}</p>
                </div>
              )}
              {book.tagsList && book.tagsList.length > 0 && (
                <div>
                  <p className="text-sm font-medium text-gray-500">Genres</p>
                  <div className="flex flex-wrap gap-1 mt-1">
                    {book.tagsList.map((tag) => (
                      <StatusBadge
                        key={tag}
                        tone="accent"
                        shape="rounded"
                        data-test={`book-tag-${tag}`}
                      >
                        {formatBookLabel(tag)}
                      </StatusBadge>
                    ))}
                  </div>
                </div>
              )}
            </div>

            {book.statusReason && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Status Reason</p>
                <p className="text-gray-900">{book.statusReason}</p>
              </div>
            )}

            {book.mainCharacterSex && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Main Character</p>
                <p className="text-gray-900" data-test="book-main-character">
                  {book.mainCharacterSex === 'MALE' ? 'Male' : 'Female'}
                </p>
              </div>
            )}

            <CatalogText label={FIRST_LINE_LABEL} value={book.incipit} tooltip={FIRST_LINE_TOOLTIP} testId="book-view-first-line" />
            <CatalogText label={FIRST_LINE_LOCATION_LABEL} value={book.firstLineLocation} tooltip={FIRST_LINE_LOCATION_TOOLTIP} testId="book-view-first-line-location" />
            <CatalogText label={LAST_LINE_LABEL} value={book.explicit} tooltip={LAST_LINE_TOOLTIP} testId="book-view-last-line" />

            {book.plotSummary && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Plot Summary</p>
                <p className="text-gray-900 whitespace-pre-wrap">{book.plotSummary}</p>
              </div>
            )}

            {book.relatedWorks && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Related Works</p>
                <p className="text-gray-900 whitespace-pre-wrap">{book.relatedWorks}</p>
              </div>
            )}

            {book.relatedFeastDay && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Related Feast Day</p>
                <p className="text-gray-900" data-test="book-related-feast-day">{formatFeastDay(book.relatedFeastDay)}</p>
              </div>
            )}

            {book.relatedFeastDayExplanation && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Related Feast Day Explanation</p>
                <p className="text-gray-900 whitespace-pre-wrap" data-test="book-related-feast-day-explanation">{book.relatedFeastDayExplanation}</p>
              </div>
            )}

            {book.detailedDescription && (
              <div className="mt-4 pt-4 border-t border-gray-200">
                <p className="text-sm font-medium text-gray-500">Detailed Description</p>
                <MarkdownText markdown={book.detailedDescription} dataTest="book-detailed-description" />
              </div>
            )}
            <CatalogLines label="Liturgical season" values={book.liturgicalSeason} testId="book-liturgical-season" />
            <CatalogLines label="Feast day" values={book.feastDay} testId="book-feast-day" />
            <CatalogLines label="Mass part" values={book.massPart} testId="book-mass-part" />
            <CatalogLines label="Chant mode or meter" values={book.chantModeMeter} testId="book-chant-mode-meter" />
            <CatalogLines label="Metrical index" values={book.metricalIndex} testId="book-metrical-index" />
            <CatalogLines label="Tune copyright" values={book.tuneCopyrightStatus} testId="book-tune-copyright" />
            <CatalogLines label="Lyrics copyright" values={book.lyricsCopyrightStatus} testId="book-lyrics-copyright" />
            <CatalogLines label="Score formats" values={book.scoreFormatsAndNotation} testId="book-score-formats" />
            <CatalogLines label="Vocal parts" values={book.satb} testId="book-satb" />
          </div>

          {/* YDL Availability */}
          <div className="bg-gray-50 rounded-lg p-6" data-test="ydl-availability-section">
            <div className="flex items-start justify-between mb-4">
              <h2 className="text-sm font-semibold text-gray-700">YDL Availability</h2>
              <div className="flex items-center gap-3">
                <a
                  href={ydlCatalogSearchUrl(book.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`${TEXT_LINK_UNDERLINE_CLASS} text-sm`}
                  data-test="book-view-ydl-check-link"
                >
                  Go to YDL
                </a>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={handleYdlLookup}
                  isLoading={lookupYdl.isPending}
                  disabled={lookupYdl.isPending}
                  leftIcon={<PiMagnifyingGlass />}
                  data-test="book-view-ydl-lookup"
                >
                  {book.ydlLastChecked ? 'Retry YDL Lookup' : 'Lookup YDL Availability'}
                </Button>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div data-test="ydl-audio-status">
                <p className="text-sm font-medium text-gray-500">Audio Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.ydlAudioAvailable)}
                </p>
              </div>
              <div data-test="ydl-paper-status">
                <p className="text-sm font-medium text-gray-500">Paper Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.ydlPaperAvailable)}
                </p>
              </div>
              <div data-test="ydl-ebook-status">
                <p className="text-sm font-medium text-gray-500">Ebook</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.ydlEbookAvailable)}
                </p>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-3" data-test="ydl-last-checked">
              Last checked: {book.ydlLastChecked ? formatDateTime(book.ydlLastChecked) : 'never'}
            </p>
            {book.ydlLookupError && (
              <p className="text-xs text-red-600 mt-1" data-test="ydl-lookup-error">
                {book.ydlLookupError}
              </p>
            )}
          </div>

          {/* EMU Availability */}
          <div className="bg-gray-50 rounded-lg p-6" data-test="emu-availability-section">
            <div className="flex items-start justify-between mb-4">
              <h2 className="text-sm font-semibold text-gray-700">EMU Availability</h2>
              <div className="flex items-center gap-3">
                <a
                  href={emuCatalogSearchUrl(book.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`${TEXT_LINK_UNDERLINE_CLASS} text-sm`}
                  data-test="book-view-emu-check-link"
                >
                  Go to EMU
                </a>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={handleEmuLookup}
                  isLoading={lookupEmu.isPending}
                  disabled={lookupEmu.isPending}
                  leftIcon={<PiMagnifyingGlass />}
                  data-test="book-view-emu-lookup"
                >
                  {book.emuLastChecked ? 'Retry EMU Lookup' : 'Lookup EMU Availability'}
                </Button>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div data-test="emu-audio-status">
                <p className="text-sm font-medium text-gray-500">Audio Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.emuAudioAvailable)}
                </p>
              </div>
              <div data-test="emu-paper-status">
                <p className="text-sm font-medium text-gray-500">Paper Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.emuPaperAvailable)}
                </p>
              </div>
              <div data-test="emu-ebook-status">
                <p className="text-sm font-medium text-gray-500">Ebook</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.emuEbookAvailable)}
                </p>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-3" data-test="emu-last-checked">
              Last checked: {book.emuLastChecked ? formatDateTime(book.emuLastChecked) : 'never'}
            </p>
            {book.emuLookupError && (
              <p className="text-xs text-red-600 mt-1" data-test="emu-lookup-error">
                {book.emuLookupError}
              </p>
            )}
          </div>

          {/* ACLA Availability */}
          <div className="bg-gray-50 rounded-lg p-6" data-test="acla-availability-section">
            <div className="flex items-start justify-between mb-4">
              <h2 className="text-sm font-semibold text-gray-700">ACLA Availability</h2>
              <div className="flex items-center gap-3">
                <a
                  href={aclaCatalogSearchUrl(book.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`${TEXT_LINK_UNDERLINE_CLASS} text-sm`}
                  data-test="book-view-acla-check-link"
                >
                  Go to ACLA
                </a>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={handleAclaLookup}
                  isLoading={lookupAcla.isPending}
                  disabled={lookupAcla.isPending}
                  leftIcon={<PiMagnifyingGlass />}
                  data-test="book-view-acla-lookup"
                >
                  {book.aclaLastChecked ? 'Retry ACLA Lookup' : 'Lookup ACLA Availability'}
                </Button>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div data-test="acla-audio-status">
                <p className="text-sm font-medium text-gray-500">Audio Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.aclaAudioAvailable)}
                </p>
              </div>
              <div data-test="acla-paper-status">
                <p className="text-sm font-medium text-gray-500">Paper Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.aclaPaperAvailable)}
                </p>
              </div>
              <div data-test="acla-ebook-status">
                <p className="text-sm font-medium text-gray-500">Ebook</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.aclaEbookAvailable)}
                </p>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-3" data-test="acla-last-checked">
              Last checked: {book.aclaLastChecked ? formatDateTime(book.aclaLastChecked) : 'never'}
            </p>
            {book.aclaLookupError && (
              <p className="text-xs text-red-600 mt-1" data-test="acla-lookup-error">
                {book.aclaLookupError}
              </p>
            )}
          </div>

          <div className="bg-gray-50 rounded-lg p-6" data-test="wcc-availability-section">
            <div className="flex items-start justify-between mb-4">
              <h2 className="text-sm font-semibold text-gray-700">WCC Availability</h2>
              <div className="flex items-center gap-3">
                <a
                  href={wccCatalogSearchUrl(book.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`${TEXT_LINK_UNDERLINE_CLASS} text-sm`}
                  data-test="book-view-wcc-check-link"
                >
                  Go to WCC
                </a>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={handleWccLookup}
                  isLoading={lookupWcc.isPending}
                  disabled={lookupWcc.isPending}
                  leftIcon={<PiMagnifyingGlass />}
                  data-test="book-view-wcc-lookup"
                >
                  {book.wccLastChecked ? 'Retry WCC Lookup' : 'Lookup WCC Availability'}
                </Button>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div data-test="wcc-audio-status">
                <p className="text-sm font-medium text-gray-500">Audio Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.wccAudioAvailable)}
                </p>
              </div>
              <div data-test="wcc-paper-status">
                <p className="text-sm font-medium text-gray-500">Paper Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.wccPaperAvailable)}
                </p>
              </div>
              <div data-test="wcc-ebook-status">
                <p className="text-sm font-medium text-gray-500">Ebook</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.wccEbookAvailable)}
                </p>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-3" data-test="wcc-last-checked">
              Last checked: {book.wccLastChecked ? formatDateTime(book.wccLastChecked) : 'never'}
            </p>
            {book.wccLookupError && (
              <p className="text-xs text-red-600 mt-1" data-test="wcc-lookup-error">
                {book.wccLookupError}
              </p>
            )}
          </div>
          <div className="bg-gray-50 rounded-lg p-6" data-test="msu-availability-section">
            <div className="flex items-start justify-between mb-4">
              <h2 className="text-sm font-semibold text-gray-700">MSU Availability</h2>
              <div className="flex items-center gap-3">
                <a
                  href={msuCatalogSearchUrl(book.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`${TEXT_LINK_UNDERLINE_CLASS} text-sm`}
                  data-test="book-view-msu-check-link"
                >
                  Go to MSU
                </a>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={handleMsuLookup}
                  isLoading={lookupMsu.isPending}
                  disabled={lookupMsu.isPending}
                  leftIcon={<PiMagnifyingGlass />}
                  data-test="book-view-msu-lookup"
                >
                  {book.msuLastChecked ? 'Retry MSU Lookup' : 'Lookup MSU Availability'}
                </Button>
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div data-test="msu-audio-status">
                <p className="text-sm font-medium text-gray-500">Audio Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.msuAudioAvailable)}
                </p>
              </div>
              <div data-test="msu-paper-status">
                <p className="text-sm font-medium text-gray-500">Paper Book</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.msuPaperAvailable)}
                </p>
              </div>
              <div data-test="msu-ebook-status">
                <p className="text-sm font-medium text-gray-500">Ebook</p>
                <p className="text-gray-900 flex items-center gap-1">
                  {holdingStatus(book.msuEbookAvailable)}
                </p>
              </div>
            </div>
            <p className="text-xs text-gray-500 mt-3" data-test="msu-last-checked">
              Last checked: {book.msuLastChecked ? formatDateTime(book.msuLastChecked) : 'never'}
            </p>
            {book.msuLookupError && (
              <p className="text-xs text-red-600 mt-1" data-test="msu-lookup-error">
                {book.msuLookupError}
              </p>
            )}
          </div>

          {/* Photos */}
          <PhotoSection
            entityType="book"
            entityId={book.id}
            entityName={book.title}
          />
        </div>
      </PageCard>

      <ConfirmDialog
        isOpen={showDeleteConfirm}
        onClose={() => setShowDeleteConfirm(false)}
        onConfirm={handleDelete}
        title="Delete Title"
        message="Are you sure you want to delete this title? This action cannot be undone."
        confirmText="Yes, Delete"
        variant="danger"
        isLoading={deleteBook.isPending}
        confirmDataTest="confirm-delete-book"
        cancelDataTest="cancel-delete-book"
      />
    </div>
  )
}
