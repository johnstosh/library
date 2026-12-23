// (c) Copyright 2025 by Muczynski
import { useEffect, useState, useRef, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/Button'
import { SuccessMessage } from '@/components/ui/SuccessMessage'
import { ErrorMessage } from '@/components/ui/ErrorMessage'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { jobStatusTone } from '@/utils/status'
import { formatBookLabel } from '@/pages/books/components/BookLabelFilters'
import { buildExportFilename } from '@/utils/exportFilename'
import { PageHeader } from '@/components/ui/PageHeader'
import {
  exportJsonData,
  useImportJsonData,
  useDatabaseStats,
  usePhotoExportStats,
  useLabelCounts,
  useAvailabilityStats,
  usePhotoZipParts,
  useRecalcIllegalGenres,
  useCleanupIllegalGenres,
  fetchIllegalGenresUndoable,
  undoIllegalGenres,
  useFindDuplicateTitles,
  useDismissDuplicateTitlePair,
  useRestoreDuplicateTitlePair,
  useMergeDuplicateTitleAuthors,
  useUndoDuplicateTitleAuthorMerge,
  useMergeDuplicateTitles,
  useUndoDuplicateTitleMerge,
  useFixDuplicateTitles,
  useUndoDuplicateTitleFix,
  type BookAvailabilityStatsDto,
  type PhotoZipPartDto,
  type IllegalGenresMaintenanceDto,
  type DuplicateTitlesResultDto,
  type DuplicateTitlePairDto,
  type LanguageCount,
} from '@/api/data-management'
import { useBranches } from '@/api/branches'
import { useImportPhotosFromZipChunked, type PhotoZipImportResultDto } from '@/api/photos'
import { useFavoriteStats } from '@/api/favorites'
import {
  ChicagoTitleMaintenanceRow,
  FreeTextMaintenanceRow,
  GrokipediaAuthorMaintenanceRow,
  GrokipediaMaintenanceRow,
} from './CatalogToolMaintenance'
import { Spinner } from '@/components/progress/Spinner'
import {
  PiDownload,
  PiUpload,
  PiDatabase,
  PiFileArrowDown,
  PiFileArrowUp,
  PiImage,
  PiTag,
  PiBooks,
  PiBookOpen,
  PiMusicNotes,
  PiStar,
  PiWrench,
  PiArrowClockwise,
  PiArrowCounterClockwise,
  PiTrash,
  PiMagnifyingGlass,
  PiCopy,
} from 'react-icons/pi'

const AVAILABILITY_COUNT_ITEMS: {
  key: keyof BookAvailabilityStatsDto
  label: string
  test: string
}[] = [
  { key: 'hasCallNumber', label: 'In-library materials', test: 'availability-count-in-library' },
  { key: 'electronicResource', label: 'Electronic resource', test: 'availability-count-electronic' },
  { key: 'hasFreeOnlineText', label: 'Has free online text', test: 'availability-count-free-text' },
  { key: 'hasFreeOnlineAudio', label: 'Has free online audio', test: 'availability-count-free-audio' },
  { key: 'withdrawn', label: 'Withdrawn', test: 'availability-count-withdrawn' },
  { key: 'requested', label: 'Requested', test: 'availability-count-requested' },
  { key: 'availableAtYdl', label: 'Available at YDL', test: 'availability-count-ydl' },
  { key: 'ydlPaper', label: 'YDL paper', test: 'availability-count-ydl-paper' },
  { key: 'ydlEbook', label: 'YDL ebook', test: 'availability-count-ydl-ebook' },
  { key: 'ydlAudio', label: 'YDL audio', test: 'availability-count-ydl-audio' },
  { key: 'availableAtEmu', label: 'Available at EMU', test: 'availability-count-emu' },
  { key: 'emuPaper', label: 'EMU paper', test: 'availability-count-emu-paper' },
  { key: 'emuEbook', label: 'EMU ebook', test: 'availability-count-emu-ebook' },
  { key: 'emuAudio', label: 'EMU audio', test: 'availability-count-emu-audio' },
  { key: 'availableAtAcla', label: 'Available at ACLA', test: 'availability-count-acla' },
  { key: 'aclaPaper', label: 'ACLA paper', test: 'availability-count-acla-paper' },
  { key: 'aclaEbook', label: 'ACLA ebook', test: 'availability-count-acla-ebook' },
  { key: 'aclaAudio', label: 'ACLA audio', test: 'availability-count-acla-audio' },
  { key: 'availableAtWcc', label: 'Available at WCC', test: 'availability-count-wcc' },
  { key: 'wccPaper', label: 'WCC paper', test: 'availability-count-wcc-paper' },
  { key: 'wccEbook', label: 'WCC ebook', test: 'availability-count-wcc-ebook' },
  { key: 'wccAudio', label: 'WCC audio', test: 'availability-count-wcc-audio' },
  { key: 'availableAtMsu', label: 'Available at MSU', test: 'availability-count-msu' },
  { key: 'msuPaper', label: 'MSU paper', test: 'availability-count-msu-paper' },
  { key: 'msuEbook', label: 'MSU ebook', test: 'availability-count-msu-ebook' },
  { key: 'msuAudio', label: 'MSU audio', test: 'availability-count-msu-audio' },
]

interface AppliedDuplicateAction {
  actionId: number
  summary: string
}

function ActionChip({
  children,
  pressed,
  disabled,
  busy,
  onClick,
  testId,
}: {
  children: string
  pressed?: boolean
  disabled?: boolean
  busy?: boolean
  onClick: () => void
  testId: string
}) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      aria-busy={busy || undefined}
      disabled={disabled || busy}
      onClick={onClick}
      data-test={testId}
      className={
        'inline-flex items-center border border-gray-400 px-2 py-1 text-xs font-medium text-gray-800 rounded-sm hover:bg-gray-50 disabled:opacity-50 disabled:cursor-not-allowed ' +
        (pressed ? 'bg-gray-100' : 'bg-white')
      }
    >
      {children}
    </button>
  )
}

function DuplicateBookCell({
  bookId,
  title,
  alternateTitles,
  authorName,
  authorAlternates,
  kinds,
  side,
}: {
  bookId: number
  title?: string
  alternateTitles?: string[]
  authorName?: string
  authorAlternates?: string[]
  kinds: string[]
  side: 'a' | 'b'
}) {
  const alternates = (authorAlternates ?? []).filter((name) => name && name.trim())
  const titles = (alternateTitles ?? []).filter((name) => name && name.trim())
  return (
    <td className="px-4 py-3 align-top break-words">
      <Link
        to={`/titles/${bookId}`}
        className="text-indigo-700 hover:underline font-medium"
        data-test={`dup-book-${side}-link-${bookId}`}
      >
        #{bookId} {title || '(no title)'}
      </Link>
      {titles.length > 0 && (
        <div className="text-xs text-gray-500 mt-0.5" data-test={`dup-book-${side}-alternates`}>
          Alt: {titles.join(' · ')}
        </div>
      )}
      {authorName && <div className="text-xs text-gray-600 mt-0.5">{authorName}</div>}
      {alternates.length > 0 && (
        <div className="text-xs text-gray-500 mt-0.5">Alt names: {alternates.join('; ')}</div>
      )}
      {kinds.length > 0 && (
        <div className="text-xs text-gray-500 mt-0.5" data-test={`dup-book-${side}-kind`}>
          {kinds.join(', ')}
        </div>
      )}
    </td>
  )
}

/** One green bar for every section on this page. */
const SECTION_BAR = 'bg-green-700 px-6 py-4 text-white'
const SECTION_CAPTION = 'text-sm text-green-100'

function LanguageBreakdown({
  title,
  description,
  icon,
  rows,
  testId,
}: {
  title: string
  description: string
  icon: ReactNode
  rows?: LanguageCount[]
  testId: string
}) {
  const items = rows ?? []
  return (
    <div className="bg-white rounded-lg shadow overflow-hidden mb-6" data-test={testId}>
      <div className={SECTION_BAR}>
        <div className="flex items-center gap-3">
          {icon}
          <div>
            <h2 className="text-xl font-bold">{title}</h2>
            <p className={SECTION_CAPTION}>{description}</p>
          </div>
        </div>
      </div>
      <div className="p-6">
        {items.length === 0 ? (
          <p className="text-gray-500 text-sm">No language data available.</p>
        ) : (
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3">
            {items.map((row) => {
              const name = row.language?.trim() ? row.language : 'Unset'
              return (
                <div
                  key={name}
                  data-test={`${testId}-row`}
                  className="flex items-center justify-between bg-gray-50 border border-gray-200 rounded-lg px-4 py-3"
                >
                  <span className="text-sm font-medium text-gray-700 truncate mr-2">{name}</span>
                  <span className={`text-lg font-bold tabular-nums flex-shrink-0 ${row.count > 0 ? 'text-green-700' : 'text-gray-400'}`}>
                    {row.count}
                  </span>
                </div>
              )
            })}
          </div>
        )}
      </div>
    </div>
  )
}

export function DataManagementPage() {
  const [isExportingJson, setIsExportingJson] = useState(false)
  const [jsonExportProgress, setJsonExportProgress] = useState(0)
  const [successMessage, setSuccessMessage] = useState('')
  const [errorMessage, setErrorMessage] = useState('')
  const [zipImportResult, setZipImportResult] = useState<PhotoZipImportResultDto | null>(null)

  // Maintenance state (Issue #347 - Illegal genre names)
  const [illegalGenresCount, setIllegalGenresCount] = useState<number | null>(null)
  const [illegalGenresResult, setIllegalGenresResult] = useState<IllegalGenresMaintenanceDto | null>(null)
  const [genrePhase, setGenrePhase] = useState<'idle' | 'preview' | 'done'>('idle')
  const [genreUndoId, setGenreUndoId] = useState<number | null>(null)
  const [isRecalcing, setIsRecalcing] = useState(false)
  const [isCleaning, setIsCleaning] = useState(false)
  const [isUndoingGenres, setIsUndoingGenres] = useState(false)

  // Duplicate titles (Issue #351). Marks stay on the row until the next Find.
  const [duplicateTitlesResult, setDuplicateTitlesResult] = useState<DuplicateTitlesResultDto | null>(null)
  const [isFindingDuplicates, setIsFindingDuplicates] = useState(false)
  const [markedDuplicatePairIds, setMarkedDuplicatePairIds] = useState<Set<string>>(new Set())
  const [appliedAuthorMerges, setAppliedAuthorMerges] = useState<Record<string, AppliedDuplicateAction>>({})
  const [appliedTitleActions, setAppliedTitleActions] = useState<Record<string, AppliedDuplicateAction>>({})
  const [pendingDuplicatePairId, setPendingDuplicatePairId] = useState<string | null>(null)
  const [duplicateMarkError, setDuplicateMarkError] = useState('')

  const fileInputRef = useRef<HTMLInputElement>(null)
  const zipFileInputRef = useRef<HTMLInputElement>(null)
  const { progress: jsonImportProgress, ...importJsonData } = useImportJsonData()
  const { progress: zipUploadProgress, ...importPhotosFromZip } = useImportPhotosFromZipChunked()

  // Fetch database statistics (total counts from backend)
  const { data: dbStats } = useDatabaseStats()
  // Fetch label counts for the Titles by Label section
  const { data: labelCounts = [] } = useLabelCounts()
  const { data: availabilityStats, isLoading: isLoadingAvailabilityStats } = useAvailabilityStats()
  const { data: favoriteStats = [], isLoading: isLoadingFavoriteStats } = useFavoriteStats()
  // Fetch branches for filename generation (this is a small list)
  const { data: branches = [] } = useBranches()

  // Photo stats for filename generation
  const { data: photoStats } = usePhotoExportStats()
  const { data: zipParts, isLoading: isLoadingZipParts, isError: isZipPartsError } = usePhotoZipParts()

  const recalcIllegalGenres = useRecalcIllegalGenres()
  const cleanupIllegalGenres = useCleanupIllegalGenres()

  useEffect(() => {
    let cancelled = false
    fetchIllegalGenresUndoable()
      .then((result) => {
        if (!cancelled && result.actionId != null) {
          setGenreUndoId(result.actionId)
        }
      })
      .catch(() => {
        // Undo stays off when the lookup fails. Recalc and Clean Genres still work.
      })
    return () => {
      cancelled = true
    }
  }, [])
  const findDuplicateTitles = useFindDuplicateTitles()
  const dismissDuplicateTitlePair = useDismissDuplicateTitlePair()
  const restoreDuplicateTitlePair = useRestoreDuplicateTitlePair()
  const mergeDuplicateAuthors = useMergeDuplicateTitleAuthors()
  const undoDuplicateAuthorMerge = useUndoDuplicateTitleAuthorMerge()
  const mergeDuplicateTitles = useMergeDuplicateTitles()
  const undoDuplicateTitleMerge = useUndoDuplicateTitleMerge()
  const fixDuplicateTitles = useFixDuplicateTitles()
  const undoDuplicateTitleFix = useUndoDuplicateTitleFix()

  const handleExportJson = async () => {
    setIsExportingJson(true)
    setJsonExportProgress(0)
    setSuccessMessage('')
    setErrorMessage('')

    try {
      const blob = await exportJsonData((progress) => {
        setJsonExportProgress(progress.percentage)
      })

      const filename = buildExportFilename({
        branchName: branches[0]?.branchName ?? 'branch',
        bookCount: dbStats?.bookCount ?? 0,
        authorCount: dbStats?.authorCount ?? 0,
        userCount: dbStats?.userCount ?? 0,
        loanCount: dbStats?.loanCount ?? 0,
        favoriteCount: dbStats?.favoriteCount ?? 0,
        priceCount: dbStats?.priceCount ?? 0,
        photoCount: photoStats?.total ?? 0,
      })

      // Create download link
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = filename
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)

      setSuccessMessage('JSON export downloaded successfully')
    } catch (error) {
      console.error('Failed to export JSON:', error)
      const msg = error instanceof Error ? error.message : 'Failed to export JSON data. Please try again.'
      setErrorMessage(msg)
    } finally {
      setIsExportingJson(false)
      setJsonExportProgress(0)
    }
  }

  const handleImportClick = () => {
    fileInputRef.current?.click()
  }

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return

    setSuccessMessage('')
    setErrorMessage('')

    try {
      await importJsonData.mutateAsync(file)
      setSuccessMessage('JSON import completed successfully')

      // Reset file input
      if (fileInputRef.current) {
        fileInputRef.current.value = ''
      }
    } catch (error) {
      console.error('Failed to import JSON:', error)
      const errorMessage = error instanceof Error ? error.message : 'Unknown error occurred'
      setErrorMessage(`Failed to import JSON data: ${errorMessage}`)
    }
  }

  const handleZipImportClick = () => {
    zipFileInputRef.current?.click()
  }

  const handleZipFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return

    setSuccessMessage('')
    setErrorMessage('')
    setZipImportResult(null)

    try {
      const result = await importPhotosFromZip.mutateAsync(file)
      setZipImportResult(result)

      if (result.failureCount === 0 && result.successCount > 0) {
        setSuccessMessage(
          `Successfully imported ${result.successCount} photo(s)${result.skippedCount > 0 ? `, ${result.skippedCount} skipped` : ''}`
        )
      } else if (result.failureCount > 0) {
        setErrorMessage(
          `Import completed: ${result.successCount} succeeded, ${result.failureCount} failed, ${result.skippedCount} skipped`
        )
      } else {
        setSuccessMessage(`Import completed: ${result.skippedCount} files skipped (no photos imported)`)
      }

      // Reset file input
      if (zipFileInputRef.current) {
        zipFileInputRef.current.value = ''
      }
    } catch (error) {
      console.error('Failed to import photos from ZIP:', error)
      const errorMessage = error instanceof Error ? error.message : 'Unknown error occurred'
      setErrorMessage(errorMessage)
    }
  }

  // Maintenance handlers for Illegal Genres (Issue #347)
  const handleRecalcIllegalGenres = async () => {
    setIsRecalcing(true)
    try {
      const result = await recalcIllegalGenres.mutateAsync()
      setIllegalGenresCount(result.booksAffected)
      setIllegalGenresResult(result)
      setGenrePhase('preview')
    } catch (error) {
      console.error('Failed to recalc illegal genres:', error)
      const msg = error instanceof Error ? error.message : 'Failed to recalculate'
      setIllegalGenresResult({ booksAffected: 0, error: msg } as IllegalGenresMaintenanceDto)
    } finally {
      setIsRecalcing(false)
    }
  }

  const handleCleanupIllegalGenres = async () => {
    setIsCleaning(true)
    try {
      const result = await cleanupIllegalGenres.mutateAsync()
      setIllegalGenresCount(result.booksAffected ?? 0)
      setIllegalGenresResult(result)
      setGenrePhase('done')
      if (result.actionId != null) {
        setGenreUndoId(result.actionId)
      }
    } catch (error) {
      console.error('Failed to cleanup illegal genres:', error)
      const msg = error instanceof Error ? error.message : 'Cleanup failed'
      setIllegalGenresResult({ booksAffected: 0, error: msg } as IllegalGenresMaintenanceDto)
    } finally {
      setIsCleaning(false)
    }
  }

  const handleUndoIllegalGenres = async () => {
    if (genreUndoId == null) return
    setIsUndoingGenres(true)
    try {
      const result = await undoIllegalGenres(genreUndoId)
      setIllegalGenresResult(result)
      setGenrePhase('done')
      if (!result.error) {
        setGenreUndoId(null)
      }
    } catch (error) {
      console.error('Failed to undo genre cleanup:', error)
      const msg = error instanceof Error ? error.message : 'Undo failed'
      setIllegalGenresResult({ booksAffected: illegalGenresCount ?? 0, error: msg } as IllegalGenresMaintenanceDto)
    } finally {
      setIsUndoingGenres(false)
    }
  }


  const handleFindDuplicateTitles = async () => {
    setIsFindingDuplicates(true)
    setErrorMessage('')
    setSuccessMessage('')
    try {
      const result = await findDuplicateTitles.mutateAsync()
      setDuplicateTitlesResult(result)
      setMarkedDuplicatePairIds(new Set())
      setAppliedAuthorMerges({})
      setAppliedTitleActions({})
      setDuplicateMarkError('')
      if (result.error) {
        setErrorMessage(result.error)
      }
      // Do not surface result.message as a success banner (no score/threshold language).
    } catch (error) {
      console.error('Failed to find duplicate titles:', error)
      const msg = error instanceof Error ? error.message : 'Find duplicates failed'
      setErrorMessage(msg)
      setDuplicateTitlesResult({
        pairs: [],
        booksScanned: 0,
        representativesCompared: 0,
        error: msg,
      })
    } finally {
      setIsFindingDuplicates(false)
    }
  }

  const duplicatePairRowId = (pair: DuplicateTitlePairDto) => `${pair.bookAId}-${pair.bookBId}`

  const duplicateActionError = (error: unknown, fallback: string) => {
    console.error(fallback, error)
    const msg = error instanceof Error ? error.message : fallback
    setDuplicateMarkError(msg)
  }

  const handleToggleNotDuplicate = async (pair: DuplicateTitlePairDto) => {
    const rowId = duplicatePairRowId(pair)
    const marked = markedDuplicatePairIds.has(rowId)
    setPendingDuplicatePairId(`mark:${rowId}`)
    setDuplicateMarkError('')
    const body = {
      titleA: pair.bookATitle ?? '',
      authorA: pair.bookAAuthorName ?? '',
      titleB: pair.bookBTitle ?? '',
      authorB: pair.bookBAuthorName ?? '',
    }
    try {
      if (marked) {
        await restoreDuplicateTitlePair.mutateAsync(body)
        setMarkedDuplicatePairIds((prev) => {
          const next = new Set(prev)
          next.delete(rowId)
          return next
        })
      } else {
        await dismissDuplicateTitlePair.mutateAsync(body)
        setMarkedDuplicatePairIds((prev) => new Set(prev).add(rowId))
      }
    } catch (error) {
      duplicateActionError(error, 'Could not update this pair')
    } finally {
      setPendingDuplicatePairId(null)
    }
  }

  const handleToggleAuthorMerge = async (pair: DuplicateTitlePairDto) => {
    const rowId = duplicatePairRowId(pair)
    const applied = appliedAuthorMerges[rowId]
    setPendingDuplicatePairId(`authors:${rowId}`)
    setDuplicateMarkError('')
    try {
      if (applied) {
        await undoDuplicateAuthorMerge.mutateAsync({ actionId: applied.actionId })
        setAppliedAuthorMerges((prev) => {
          const next = { ...prev }
          delete next[rowId]
          return next
        })
      } else {
        const result = await mergeDuplicateAuthors.mutateAsync({
          bookAId: pair.bookAId,
          bookBId: pair.bookBId,
        })
        setAppliedAuthorMerges((prev) => ({
          ...prev,
          [rowId]: { actionId: result.actionId, summary: result.summary },
        }))
      }
    } catch (error) {
      duplicateActionError(error, 'Could not merge these authors')
    } finally {
      setPendingDuplicatePairId(null)
    }
  }

  const handleToggleTitleAction = async (pair: DuplicateTitlePairDto) => {
    const rowId = duplicatePairRowId(pair)
    const applied = appliedTitleActions[rowId]
    const fixing = pair.titleAction === 'FIX_TITLES'
    setPendingDuplicatePairId(`titles:${rowId}`)
    setDuplicateMarkError('')
    try {
      if (applied) {
        if (fixing) {
          await undoDuplicateTitleFix.mutateAsync({ actionId: applied.actionId })
        } else {
          await undoDuplicateTitleMerge.mutateAsync({ actionId: applied.actionId })
        }
        setAppliedTitleActions((prev) => {
          const next = { ...prev }
          delete next[rowId]
          return next
        })
      } else {
        const request = { bookAId: pair.bookAId, bookBId: pair.bookBId }
        const result = fixing
          ? await fixDuplicateTitles.mutateAsync(request)
          : await mergeDuplicateTitles.mutateAsync(request)
        setAppliedTitleActions((prev) => ({
          ...prev,
          [rowId]: { actionId: result.actionId, summary: result.summary },
        }))
      }
    } catch (error) {
      duplicateActionError(error, fixing ? 'Could not fix these titles' : 'Could not merge these titles')
    } finally {
      setPendingDuplicatePairId(null)
    }
  }

  return (
    <div className="max-w-4xl mx-auto">
      {/* Floating Status Messages - Fixed at top of viewport */}
      {(successMessage || errorMessage) && (
        <div className="fixed top-16 left-0 right-0 z-50 flex justify-center px-4">
          <div className="max-w-4xl w-full">
            {/* Success/Error Messages */}
            {successMessage && (
              <div className="mb-3">
                <SuccessMessage message={successMessage} className="shadow-lg" />
              </div>
            )}
            {errorMessage && (
              <div className="mb-3">
                <ErrorMessage message={errorMessage} className="shadow-lg" />
              </div>
            )}
          </div>
        </div>
      )}

      <PageHeader
        title="Data Management"
        description="Export and import branch data for backup or migration"
      />

      {/* JSON Export/Import Section */}
      <div className="bg-white rounded-lg shadow overflow-hidden mb-6">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiDatabase className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Database Export/Import</h2>
              <p className={SECTION_CAPTION}>
                Export all branch data to JSON or import from a backup file
              </p>
            </div>
          </div>
        </div>

        {/* Database Statistics */}
        <div className="px-6 py-4 bg-gray-50 border-b border-gray-200">
          <div className="grid grid-cols-3 sm:grid-cols-4 lg:grid-cols-7 gap-4 text-center" data-test="database-stats">
            <div data-test="stat-branches">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.branchCount ?? 0}</div>
              <div className="text-sm text-gray-600">Branches</div>
            </div>
            <div data-test="stat-books">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.bookCount ?? 0}</div>
              <div className="text-sm text-gray-600">Titles</div>
            </div>
            <div data-test="stat-authors">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.authorCount ?? 0}</div>
              <div className="text-sm text-gray-600">Authors</div>
            </div>
            <div data-test="stat-users">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.userCount ?? 0}</div>
              <div className="text-sm text-gray-600">Users</div>
            </div>
            <div data-test="stat-loans">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.loanCount ?? 0}</div>
              <div className="text-sm text-gray-600">Loans</div>
            </div>
            <div data-test="stat-favorites">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.favoriteCount ?? 0}</div>
              <div className="text-sm text-gray-600">Favorites</div>
            </div>
            <div data-test="stat-prices">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.priceCount ?? 0}</div>
              <div className="text-sm text-gray-600">Prices</div>
            </div>
          </div>
          <div className="grid grid-cols-3 gap-4 text-center mt-4" data-test="title-type-stats">
            <div data-test="stat-literature">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.literatureCount ?? 0}</div>
              <div className="text-sm text-gray-600">Literature</div>
            </div>
            <div data-test="stat-music">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.musicCount ?? 0}</div>
              <div className="text-sm text-gray-600">Music</div>
            </div>
            <div data-test="stat-art">
              <div className="text-2xl font-bold text-gray-900">{dbStats?.artCount ?? 0}</div>
              <div className="text-sm text-gray-600">Art</div>
            </div>
          </div>
        </div>

        <div className="p-6 grid md:grid-cols-2 gap-6">
          {/* Export JSON */}
          <div className="border border-gray-200 rounded-lg p-6">
            <div className="flex items-start gap-3 mb-4">
              <PiFileArrowDown className="w-6 h-6 text-primary-600 mt-1" />
              <div className="flex-1">
                <h3 className="text-lg font-semibold text-gray-900 mb-2">
                  Export Data
                </h3>
                <p className="text-sm text-gray-600 mb-4">
                  Download all branch data as a JSON file. Includes branches, authors,
                  titles, users, loans, and favorites. Photos are excluded.
                </p>
                <Button
                  variant="primary"
                  onClick={handleExportJson}
                  isLoading={isExportingJson}
                  leftIcon={<PiDownload />}
                  data-test="export-json"
                >
                  {isExportingJson
                    ? `Export JSON (${Math.round(jsonExportProgress)}%)`
                    : 'Export JSON'}
                </Button>
              </div>
            </div>
          </div>

          {/* Import JSON */}
          <div className="border border-gray-200 rounded-lg p-6">
            <div className="flex items-start gap-3 mb-4">
              <PiFileArrowUp className="w-6 h-6 text-green-600 mt-1" />
              <div className="flex-1">
                <h3 className="text-lg font-semibold text-gray-900 mb-2">
                  Import Data
                </h3>
                <p className="text-sm text-gray-600 mb-4">
                  Upload a JSON export file to import data. This will merge with existing
                  data (does not delete existing records).
                </p>
                <input
                  ref={fileInputRef}
                  type="file"
                  accept=".json"
                  onChange={handleFileChange}
                  className="hidden"
                  data-test="import-json-input"
                />
                <Button
                  variant="secondary"
                  onClick={handleImportClick}
                  isLoading={importJsonData.isPending}
                  leftIcon={<PiUpload />}
                  data-test="import-json"
                >
                  {importJsonData.isPending
                    ? `Import JSON (${Math.round(jsonImportProgress.percentage)}%)`
                    : 'Import JSON'}
                </Button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Photo Export/Import Section */}
      <div className="bg-white rounded-lg shadow overflow-hidden mb-6">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiImage className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Photo Export/Import</h2>
              <p className={SECTION_CAPTION}>
                Export or import title, author, and loan photos as a ZIP file
              </p>
            </div>
          </div>
        </div>

        <div className="p-6 grid md:grid-cols-2 gap-6">
          {/* Export Photos - ZIP Download */}
          <div className="border border-gray-200 rounded-lg p-6">
            <div className="flex items-start gap-3">
              <PiFileArrowDown className="w-6 h-6 text-purple-600 mt-1" />
              <div className="flex-1">
                <h3 className="text-lg font-semibold text-gray-900 mb-2">
                  Export Photos
                </h3>
                <p className="text-sm text-gray-600 mb-4">
                  Download all photos as ZIP archives. Separate from the JSON export
                  and can be used for complete backup.
                </p>
                {isLoadingZipParts ? (
                  <Button variant="primary" isLoading disabled data-test="zip-parts-loading-btn">
                    Preparing downloads…
                  </Button>
                ) : isZipPartsError ? (
                  <ErrorMessage message="Failed to load ZIP download options. Please refresh the page." />
                ) : zipParts && zipParts.length > 0 ? (
                  <div>
                    {zipParts[0].totalParts > 1 && (
                      <p className="text-xs text-gray-500 mb-2">
                        Collection split into {zipParts[0].totalParts} parts by title.
                      </p>
                    )}
                    <div className="flex flex-wrap gap-2">
                      {zipParts.map((part: PhotoZipPartDto) => (
                        <a
                          key={part.partNumber}
                          href={`/api/photo-export/zip/${part.partNumber}`}
                          className="inline-flex items-center gap-2 px-4 py-2 bg-purple-600 hover:bg-purple-700 text-white text-sm font-medium rounded-lg transition-colors"
                          data-test={`zip-download-part-${part.partNumber}`}
                        >
                          <PiDownload className="w-4 h-4" />
                          {part.totalParts === 1
                            ? `Download ZIP (${part.photoCount} photos, ~${part.estimatedMb} MB)`
                            : `Part ${part.partNumber}: ${part.rangeLabel} (${part.photoCount} photos, ~${part.estimatedMb} MB)`}
                        </a>
                      ))}
                    </div>
                  </div>
                ) : (
                  <p className="text-sm text-gray-500">No photos available for download.</p>
                )}
              </div>
            </div>
          </div>

          {/* Import Photos from ZIP */}
          <div className="border border-gray-200 rounded-lg p-6">
            <div className="flex items-start gap-3">
              <PiFileArrowUp className="w-6 h-6 text-green-600 mt-1" />
              <div className="flex-1">
                <h3 className="text-lg font-semibold text-gray-900 mb-2">
                  Import Photos from ZIP
                </h3>
                <p className="text-sm text-gray-600 mb-4">
                  Upload a ZIP file with photos to import. Filenames must follow the format:
                </p>
                <ul className="text-xs text-gray-500 mb-4 space-y-1">
                  <li><code className="bg-gray-100 px-1 rounded">book-{'{title}'}.jpg</code> - Title photo</li>
                  <li><code className="bg-gray-100 px-1 rounded">author-{'{name}'}.jpg</code> - Author photo</li>
                  <li><code className="bg-gray-100 px-1 rounded">loan-{'{title}'}-{'{username}'}.jpg</code> - Loan photo</li>
                </ul>
                <input
                  ref={zipFileInputRef}
                  type="file"
                  accept=".zip"
                  onChange={handleZipFileChange}
                  className="hidden"
                  data-test="import-zip-input"
                />
                <Button
                  variant="secondary"
                  onClick={handleZipImportClick}
                  isLoading={importPhotosFromZip.isPending}
                  leftIcon={<PiUpload />}
                  data-test="import-photos-zip"
                >
                  Import Photos ZIP
                </Button>
              </div>
            </div>
          </div>
        </div>

        {/* ZIP Upload Progress */}
        {zipUploadProgress.isUploading && (
          <div className="px-6 pb-4">
            <div className="border border-primary-200 rounded-lg p-4 bg-primary-50">
              <div className="flex items-center justify-between mb-2">
                <span className="text-sm font-medium text-primary-900">
                  Uploading ZIP file...
                </span>
                <span className="text-sm text-primary-700">
                  {zipUploadProgress.mbSent.toFixed(1)} / {zipUploadProgress.totalMb.toFixed(1)} MB ({zipUploadProgress.percentage.toFixed(0)}%)
                </span>
              </div>
              <div className="w-full bg-primary-200 rounded-full h-3 mb-2">
                <div
                  className="bg-primary-600 h-3 rounded-full transition-all duration-300"
                  style={{ width: `${zipUploadProgress.percentage}%` }}
                />
              </div>
              <div className="text-xs text-primary-700">
                {zipUploadProgress.imagesProcessed} images processed: {zipUploadProgress.imagesSuccess} updated, {zipUploadProgress.imagesFailure} failed, {zipUploadProgress.imagesSkipped} skipped
              </div>
            </div>
          </div>
        )}

        {/* ZIP Import Results */}
        {zipImportResult && (
          <div className="px-6 pb-6">
            <div className="border border-gray-200 rounded-lg overflow-hidden">
              <div className="bg-gray-50 px-4 py-3 border-b border-gray-200">
                <h4 className="font-medium text-gray-900">
                  Import Results: {zipImportResult.totalFiles} file(s) processed
                </h4>
                <div className="text-sm text-gray-600 mt-1">
                  {zipImportResult.successCount} updated, {zipImportResult.failureCount} failed, {zipImportResult.skippedCount} skipped
                </div>
              </div>
              <div className="max-h-64 overflow-y-auto">
                <table className="min-w-full divide-y divide-gray-200">
                  <thead className="bg-gray-50 sticky top-0">
                    <tr>
                      <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Filename</th>
                      <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Status</th>
                      <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Entity</th>
                      <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Details</th>
                    </tr>
                  </thead>
                  <tbody className="bg-white divide-y divide-gray-200">
                    {zipImportResult.items.map((item, index) => (
                      <tr key={index}>
                        <td className="px-4 py-2 text-sm font-mono text-gray-900">{item.filename}</td>
                        <td className="px-4 py-2">
                          <StatusBadge tone={jobStatusTone(item.status)}>
                            {item.status}
                          </StatusBadge>
                        </td>
                        <td className="px-4 py-2 text-sm text-gray-600">
                          {item.entityType && `${item.entityType}: ${item.entityName || '-'}`}
                        </td>
                        <td className="px-4 py-2 text-sm text-gray-500">
                          {item.errorMessage || (item.photoId ? `Photo #${item.photoId}` : '-')}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Important Notes */}
      <div className="bg-yellow-50 border border-yellow-200 rounded-lg p-6 mb-6">
        <h3 className="text-sm font-medium text-yellow-900 mb-3">Important Notes:</h3>
        <ul className="text-sm text-yellow-800 space-y-2 list-disc list-inside">
          <li>
            <strong>JSON Export does NOT include photos</strong> - Use Photo Export
            separately for a complete backup
          </li>
          <li>
            <strong>Import merges data</strong> - It does not delete existing records,
            only adds or updates
          </li>
          <li>
            <strong>Regular backups recommended</strong> - Export data periodically to
            prevent data loss
          </li>
        </ul>
      </div>

      <LanguageBreakdown
        title="Music by Language"
        description="Number of music titles in each language, in alphabetical order"
        icon={<PiMusicNotes className="w-8 h-8" />}
        rows={dbStats?.musicByLanguage}
        testId="music-by-language"
      />
      <LanguageBreakdown
        title="Literature by Language"
        description="Number of literature titles in each language, in alphabetical order"
        icon={<PiBookOpen className="w-8 h-8" />}
        rows={dbStats?.literatureByLanguage}
        testId="literature-by-language"
      />

      {/* Titles by Label Section */}
      <div className="bg-white rounded-lg shadow overflow-hidden mb-6">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiTag className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Titles by Genre</h2>
              <p className={SECTION_CAPTION}>
                Number of titles tagged with each genre, sorted by most popular
              </p>
            </div>
          </div>
        </div>

        <div className="p-6">
          {labelCounts.length === 0 ? (
            <p className="text-gray-500 text-sm">No genre data available.</p>
          ) : (
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3" data-test="label-counts-grid">
              {labelCounts.map(({ label, count }) => (
                <div
                  key={label}
                  data-test={`label-count-${label}`}
                  className="flex items-center justify-between bg-gray-50 border border-gray-200 rounded-lg px-4 py-3"
                >
                  <span className="text-sm font-medium text-gray-700 truncate mr-2">{formatBookLabel(label)}</span>
                  <span className={`text-lg font-bold tabular-nums ${count > 0 ? 'text-green-700' : 'text-gray-400'}`}>
                    {count}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Titles Availability Section */}
      <div className="bg-white rounded-lg shadow overflow-hidden mb-6" data-test="availability-stats-section">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiBooks className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Titles Availability</h2>
              <p className={SECTION_CAPTION}>
                Title counts by resource type, call number, status, and library availability
              </p>
            </div>
          </div>
        </div>

        <div className="p-6">
          {isLoadingAvailabilityStats ? (
            <div className="flex justify-center py-4">
              <Spinner />
            </div>
          ) : !availabilityStats ? (
            <p className="text-gray-500 text-sm">No availability data available.</p>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-3" data-test="availability-stats-grid">
              {AVAILABILITY_COUNT_ITEMS.map(({ key, label, test }) => {
                const count = availabilityStats[key]
                return (
                  <div
                    key={key}
                    data-test={test}
                    className="flex items-center justify-between bg-gray-50 border border-gray-200 rounded-lg px-4 py-3"
                  >
                    <span className="text-sm font-medium text-gray-700 mr-2 min-w-0">{label}</span>
                    <span className={`text-lg font-bold tabular-nums flex-shrink-0 ${count > 0 ? 'text-teal-700' : 'text-gray-400'}`}>
                      {count}
                    </span>
                  </div>
                )
              })}
            </div>
          )}
        </div>
      </div>

      <div className="bg-white rounded-lg shadow overflow-hidden mb-6" data-test="favorite-stats-section">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiStar className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Favorites Statistics</h2>
              <p className={SECTION_CAPTION}>
                Favorite-list memberships across all users, titles and authors counted separately
              </p>
            </div>
          </div>
        </div>
        <div className="p-6">
          {isLoadingFavoriteStats ? (
            <div className="flex justify-center py-4">
              <Spinner />
            </div>
          ) : favoriteStats.length === 0 ? (
            <p className="text-gray-500 text-sm">No favorites data available.</p>
          ) : (
            <div className="space-y-2" data-test="favorite-stats-list">
              {favoriteStats.map((row) => (
                <div
                  key={row.listName}
                  data-test={`favorite-stat-${row.listName}`}
                  className="flex items-center justify-between bg-gray-50 border border-gray-200 rounded-lg px-4 py-3"
                >
                  <span className="text-sm font-medium text-gray-700 mr-2">{row.listName}</span>
                  <span className="text-sm tabular-nums text-gray-800">
                    <span data-test={`favorite-stat-books-${row.listName}`}>{row.bookCount} {row.bookCount === 1 ? 'title' : 'titles'}</span>
                    <span className="text-gray-400 mx-2">·</span>
                    <span data-test={`favorite-stat-authors-${row.listName}`}>{row.authorCount} authors</span>
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>


      {/* Duplicate Titles (Issue #351) */}
      <div className="bg-white rounded-lg shadow overflow-hidden mb-6" data-test="duplicate-titles-section">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiCopy className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Duplicate Titles</h2>
              <p className={SECTION_CAPTION}>
                Find near-duplicate titles and alternate titles using keyword overlap and
                Jaro–Winkler closeness. Copy suffixes like &quot;, c. 2&quot; are collapsed so
                only one copy is considered. Withdrawn titles are left out. Shows the top 100
                closest pairs. Mark a pair Not a duplicate to hide those titles for that
                author, including every extra copy. Merge authors, merge titles, or fix
                titles when both copies have call numbers. The row stays until the next Find.
                Undo is available on the row until then. Each merge or fix is kept in the
                action table.
              </p>
            </div>
          </div>
        </div>

        <div className="p-6">
          <div className="flex flex-wrap items-center gap-3 mb-4">
            <Button
              variant="primary"
              onClick={handleFindDuplicateTitles}
              isLoading={isFindingDuplicates}
              leftIcon={<PiMagnifyingGlass className="w-4 h-4" />}
              data-test="find-duplicate-titles"
            >
              Find
            </Button>
            {duplicateTitlesResult && !duplicateTitlesResult.error && (
              <span className="text-sm text-gray-600" data-test="duplicate-titles-scan-summary">
                Scanned {duplicateTitlesResult.booksScanned} titles
                ({duplicateTitlesResult.representativesCompared} representatives).
                {duplicateTitlesResult.pairs.length > 0
                  ? ` ${duplicateTitlesResult.pairs.length} pairs found.`
                  : ''}
              </span>
            )}
          </div>

          {duplicateTitlesResult?.error && (
            <ErrorMessage message={duplicateTitlesResult.error} />
          )}
          {duplicateMarkError && (
            <div className="mb-3">
              <ErrorMessage message={duplicateMarkError} data-test="duplicate-titles-mark-error" />
            </div>
          )}

          {duplicateTitlesResult && !duplicateTitlesResult.error && (
            <div className="overflow-x-auto" data-test="duplicate-titles-results">
              {duplicateTitlesResult.pairs.length === 0 ? (
                <p className="text-sm text-gray-500">No near-duplicate pairs found.</p>
              ) : (
                <table
                  className="w-full min-w-[52rem] table-fixed divide-y divide-gray-200 text-sm"
                  data-test="duplicate-titles-table"
                >
                  <colgroup>
                    <col className="w-[34%]" />
                    <col className="w-[34%]" />
                    <col className="w-[32%]" />
                  </colgroup>
                  <thead className="bg-gray-50">
                    <tr>
                      <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase tracking-wider">
                        Title A
                      </th>
                      <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase tracking-wider">
                        Title B
                      </th>
                      <th className="px-3 py-2 text-left text-xs font-medium text-gray-500 uppercase tracking-wider">
                        Actions
                      </th>
                    </tr>
                  </thead>
                  <tbody className="bg-white divide-y divide-gray-200">
                    {duplicateTitlesResult.pairs.map((pair) => {
                      const rowId = duplicatePairRowId(pair)
                      const marked = markedDuplicatePairIds.has(rowId)
                      const authorApplied = appliedAuthorMerges[rowId]
                      const titleApplied = appliedTitleActions[rowId]
                      const fixing = pair.titleAction === 'FIX_TITLES'
                      const actionsBusy = isFindingDuplicates || pendingDuplicatePairId !== null
                      const titleChipLabel = fixing
                        ? (titleApplied ? 'Undo fix titles' : 'Fix titles')
                        : (titleApplied ? 'Undo merge titles' : 'Merge titles')
                      const titleChipDisabled = actionsBusy
                        || !pair.titleAction
                        || (fixing && !pair.titleChangeNeeded && !titleApplied)
                      return (
                        <tr
                          key={rowId}
                          data-test={`dup-pair-${rowId}`}
                          className={marked ? 'bg-gray-100' : undefined}
                        >
                        <DuplicateBookCell
                          bookId={pair.bookAId}
                          title={pair.bookATitle}
                          alternateTitles={pair.bookAAlternateTitles}
                          authorName={pair.bookAAuthorName}
                          authorAlternates={pair.bookAAuthorAlternateNames}
                          kinds={pair.bookACatalogLabels ?? []}
                          side="a"
                        />
                        <DuplicateBookCell
                          bookId={pair.bookBId}
                          title={pair.bookBTitle}
                          alternateTitles={pair.bookBAlternateTitles}
                          authorName={pair.bookBAuthorName}
                          authorAlternates={pair.bookBAuthorAlternateNames}
                          kinds={pair.bookBCatalogLabels ?? []}
                          side="b"
                        />
                        <td className="px-3 py-3 align-top break-words" data-test={`dup-actions-${rowId}`}>
                          {pair.titleDifference && (
                            <p className="text-xs text-gray-700 mb-1" data-test={`dup-title-diff-${rowId}`}>
                              {pair.titleDifference}
                            </p>
                          )}
                          {pair.authorDifference && (
                            <p className="text-xs text-gray-700 mb-1" data-test={`dup-author-diff-${rowId}`}>
                              {pair.authorDifference}
                            </p>
                          )}
                          {(titleApplied?.summary || pair.titlePlan) && (
                            <p className="text-xs text-gray-600 mb-1" data-test={`dup-title-plan-${rowId}`}>
                              {titleApplied?.summary ?? pair.titlePlan}
                            </p>
                          )}
                          {(authorApplied?.summary || pair.authorPlan) && (
                            <p className="text-xs text-gray-600 mb-2" data-test={`dup-author-plan-${rowId}`}>
                              {authorApplied?.summary ?? pair.authorPlan}
                            </p>
                          )}
                          <div className="flex flex-wrap gap-2">
                            <ActionChip
                              pressed={marked}
                              busy={pendingDuplicatePairId === `mark:${rowId}`}
                              disabled={actionsBusy && pendingDuplicatePairId !== `mark:${rowId}`}
                              onClick={() => handleToggleNotDuplicate(pair)}
                              testId={`dup-not-duplicate-${rowId}`}
                            >
                              {marked ? 'Undo not a duplicate' : 'Not a duplicate'}
                            </ActionChip>
                            {(pair.authorMergeAvailable || authorApplied) && (
                              <ActionChip
                                pressed={Boolean(authorApplied)}
                                busy={pendingDuplicatePairId === `authors:${rowId}`}
                                disabled={actionsBusy && pendingDuplicatePairId !== `authors:${rowId}`}
                                onClick={() => handleToggleAuthorMerge(pair)}
                                testId={`dup-merge-authors-${rowId}`}
                              >
                                {authorApplied ? 'Undo merge authors' : 'Merge authors'}
                              </ActionChip>
                            )}
                            {pair.titleAction && (
                              <ActionChip
                                pressed={Boolean(titleApplied)}
                                busy={pendingDuplicatePairId === `titles:${rowId}`}
                                disabled={titleChipDisabled && pendingDuplicatePairId !== `titles:${rowId}`}
                                onClick={() => handleToggleTitleAction(pair)}
                                testId={fixing ? `dup-fix-titles-${rowId}` : `dup-merge-titles-${rowId}`}
                              >
                                {titleChipLabel}
                              </ActionChip>
                            )}
                          </div>
                        </td>
                      </tr>
                      )
                    })}
                  </tbody>
                </table>
              )}
            </div>
          )}

          {!duplicateTitlesResult && (
            <p className="text-sm text-gray-400">Click Find to scan the catalog for near-duplicate titles.</p>
          )}
        </div>
      </div>

      {/* Maintenance Section - Illegal Genres Cleanup (Issue #347) */}
      <div className="bg-white rounded-lg shadow overflow-hidden mb-6" data-test="maintenance-section">
        <div className={SECTION_BAR}>
          <div className="flex items-center gap-3">
            <PiWrench className="w-8 h-8" />
            <div>
              <h2 className="text-xl font-bold">Maintenance</h2>
              <p className={SECTION_CAPTION}>
                Cleanup tasks for the catalog. The count stays blank as a dash until you click Recalc.
              </p>
            </div>
          </div>
        </div>

        <div className="p-6">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-gray-200">
              <thead className="bg-gray-50">
                <tr>
                  <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase tracking-wider w-20">
                    Count
                  </th>
                  <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase tracking-wider w-48">
                    Action
                  </th>
                  <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase tracking-wider">
                    Description
                  </th>
                  <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase tracking-wider w-64">
                    Results
                  </th>
                </tr>
              </thead>
              <tbody className="bg-white divide-y divide-gray-200">
                {/* Illegal Genres Cleanup Row */}
                <tr data-test="maintenance-row-illegal-genres">
                  <td className="px-6 py-4 whitespace-nowrap text-sm font-medium text-gray-900">
                    {illegalGenresCount === null ? (
                      <span className="text-gray-400 text-xl font-light">-</span>
                    ) : (
                      <span className="text-lg font-bold tabular-nums text-indigo-700">
                        {illegalGenresCount}
                      </span>
                    )}
                  </td>
                  <td className="px-6 py-4">
                    <div className="flex flex-wrap gap-2">
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={handleRecalcIllegalGenres}
                        isLoading={isRecalcing}
                        leftIcon={<PiArrowClockwise className="w-4 h-4" />}
                        data-test="recalc-illegal-genres"
                      >
                        Recalc
                      </Button>
                      <Button
                        variant="primary"
                        size="sm"
                        onClick={handleCleanupIllegalGenres}
                        isLoading={isCleaning}
                        leftIcon={<PiTrash className="w-4 h-4" />}
                        data-test="cleanup-illegal-genres"
                      >
                        Clean Genres
                      </Button>
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={handleUndoIllegalGenres}
                        isLoading={isUndoingGenres}
                        disabled={genreUndoId == null || isRecalcing || isCleaning || isUndoingGenres}
                        leftIcon={<PiArrowCounterClockwise className="w-4 h-4" />}
                        data-test="undo-illegal-genres"
                      >
                        Undo
                      </Button>
                    </div>
                  </td>
                  <td className="px-6 py-4 text-sm text-gray-600">
                    Fixes genre names that use the wrong plural (for example, histories becomes history,
                    or biographies becomes biography) and other near-miss spellings so they match the
                    standard list. Drops any genre that is not on that list. Updates titles in place.
                    Recalc lists every change before anything is saved. Drops are at the top.
                    One, two, or three titles are named. Larger groups are a count, such as
                    "101 titles get children changed to childrens". Undo puts the previous genres back.
                    The count is how many titles still have at least one bad genre tag.
                  </td>
                  <td className="px-6 py-4 text-sm" data-test="maintenance-illegal-genres-results">
                    {illegalGenresResult ? (
                      illegalGenresResult.error ? (
                        <ErrorMessage message={illegalGenresResult.error} />
                      ) : (
                        // Issue #366: one green success box only — no SuccessMessage checkmark/bullet,
                        // no duplicate plain-text summary below the box.
                        <div
                          className="bg-green-50 border border-green-200 text-green-700 px-4 py-3 rounded"
                          role="alert"
                          data-test="maintenance-illegal-genres-success"
                        >
                          {illegalGenresResult.message || 'Cleanup finished'}
                        </div>
                      )
                    ) : (
                      <span className="text-gray-400 text-sm">Click Recalc or Clean Genres to see results here.</span>
                    )}
                    {(illegalGenresResult?.changes?.length ?? 0) > 0 ? (
                      <table className="mt-3 min-w-full text-sm" data-test="maintenance-illegal-genres-changes">
                        <thead>
                          <tr>
                            <th className="text-left text-xs font-medium text-gray-500 uppercase tracking-wider pb-1">
                              {genrePhase === 'preview' ? 'What would change' : 'What changed'}
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {illegalGenresResult?.changes?.map((line, index) => (
                            <tr key={`${line.kind}-${line.summary}`} data-test={`maintenance-illegal-genres-change-${index}`}>
                              <td className="py-1 text-gray-800 break-words">{line.summary}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    ) : null}
                  </td>
                </tr>
                <GrokipediaMaintenanceRow />
                <GrokipediaAuthorMaintenanceRow />
                <ChicagoTitleMaintenanceRow />
                <FreeTextMaintenanceRow />
              </tbody>
            </table>
          </div>
          <p className="mt-4 text-xs text-gray-500">
            More cleanup tasks can be added to this list later.
          </p>
        </div>
      </div>
    </div>
  )
}
