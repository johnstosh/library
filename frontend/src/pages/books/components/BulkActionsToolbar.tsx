// (c) Copyright 2025 by Muczynski
import { useState } from 'react'
import { Button } from '@/components/ui/Button'
import { useToast } from '@/hooks/useToast'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { Modal } from '@/components/ui/Modal'
import {
  useDeleteBooks,
  useBulkBookFromImage,
  useBulkBookFromTitleAuthor,
  useLookupBulkGenresWithProgress,
  useLookupBulkReadingDifficultyWithProgress,
  useFillBookLinesWithProgress,
  useAddGenreBulk,
  useNormalizeTitlesBulk,
} from '@/api/books'
import { useLookupBulkBooksWithProgress, type LocLookupResultDto } from '@/api/loc-lookup'
import { useLookupBulkBooksGrokipediaWithProgress, type GrokipediaLookupResultDto } from '@/api/grokipedia-lookup'
import { useLookupBulkFreeTextWithProgress, type FreeTextLookupResultDto } from '@/api/free-text-lookup'
import { useLookupBulkYdlWithProgress, type YdlLookupResultDto } from '@/api/ydl-lookup'
import { useLookupBulkEmuWithProgress, type EmuLookupResultDto } from '@/api/emu-lookup'
import { useLookupBulkAclaWithProgress, type AclaLookupResultDto } from '@/api/acla-lookup'
import { useLookupBulkWccWithProgress, type WccLookupResultDto } from '@/api/wcc-lookup'
import { useLookupBulkMsuWithProgress, type MsuLookupResultDto } from '@/api/msu-lookup'
import { generateLabelsPdf } from '@/api/labels'
import { useBranches } from '@/api/branches'
import { LocLookupResultsModal } from './LocLookupResultsModal'
import { GrokipediaLookupResultsModal } from '@/components/GrokipediaLookupResultsModal'
import { FreeTextLookupResultsModal } from '@/components/FreeTextLookupResultsModal'
import { BookFromImageResultsModal } from './BookFromImageResultsModal'
import { GenreLookupResultsModal } from './GenreLookupResultsModal'
import { ReadingDifficultyLookupResultsModal } from './ReadingDifficultyLookupResultsModal'
import { BookLinesLookupResultsModal } from './BookLinesLookupResultsModal'
import { YdlLookupResultsModal } from './YdlLookupResultsModal'
import { EmuLookupResultsModal } from './EmuLookupResultsModal'
import { AclaLookupResultsModal } from './AclaLookupResultsModal'
import { WccLookupResultsModal } from './WccLookupResultsModal'
import { MsuLookupResultsModal } from './MsuLookupResultsModal'
import { NameNormalizationResultsModal } from './NameNormalizationResultsModal'
import { AddGenreModal, describeAddGenreResult } from './AddGenreModal'
import { useLookupBulkPricesWithProgress } from '@/api/prices'
import { PriceLookupResultsModal } from '@/pages/prices/components/PriceLookupResultsModal'
import { PiFilePdf } from 'react-icons/pi'
import { PiCamera } from 'react-icons/pi'
import { PiBookOpen } from 'react-icons/pi'
import { PiCurrencyDollar } from 'react-icons/pi'
import { PiTag } from 'react-icons/pi'
import { PiTextAa } from 'react-icons/pi'
import { PiQuotes } from 'react-icons/pi'
import { AclaIcon, AiIcon, EmuIcon, GrokipediaIcon, LocIcon, MsuIcon, WccIcon, YdlIcon } from '@/components/ui/Icons'
import type {
  BookDto,
  BookPriceLookupResultDto,
  BulkDeleteResultDto,
  GenreLookupResultDto,
  NameNormalizationResultDto,
  BookLinesLookupResultDto,
  ReadingDifficultyLookupResultDto,
} from '@/types/dtos'
import { ActionCarousel, SelectionSummary, SelectionToolbar, TableCountPlaceholder } from '@/components/table/SelectionToolbar'

interface BulkActionsToolbarProps {
  selectedIds: Set<number>
  onClearSelection: () => void
  tableCount: number
  searchResultsCount?: number
  totalCount?: number
  isLoading?: boolean
}

export type BookFromImageResult = { id: number; success: boolean; book?: BookDto; error?: string }

function progressLabel(idle: string, running: string, isPending: boolean, completed: number, total: number) {
  return isPending ? `${running} (${completed}/${total})` : idle
}

export function BulkActionsToolbar({
  selectedIds,
  onClearSelection,
  tableCount,
  searchResultsCount,
  totalCount,
  isLoading = false,
}: BulkActionsToolbarProps) {
  const toast = useToast()
  const { data: branches = [] } = useBranches()
  const firstBranch = branches[0]
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
  const [showDeleteResults, setShowDeleteResults] = useState(false)
  const [deleteResults, setDeleteResults] = useState<BulkDeleteResultDto | null>(null)
  const [showResults, setShowResults] = useState(false)
  const [lookupResults, setLookupResults] = useState<LocLookupResultDto[]>([])
  const [showGrokipediaResults, setShowGrokipediaResults] = useState(false)
  const [grokipediaResults, setGrokipediaResults] = useState<GrokipediaLookupResultDto[]>([])
  const [showBookFromImageResults, setShowBookFromImageResults] = useState(false)
  const [bookFromImageResults, setBookFromImageResults] = useState<BookFromImageResult[]>([])
  const [showBookFromTitleAuthorResults, setShowBookFromTitleAuthorResults] = useState(false)
  const [bookFromTitleAuthorResults, setBookFromTitleAuthorResults] = useState<BookFromImageResult[]>([])
  const [isGeneratingLabels, setIsGeneratingLabels] = useState(false)
  const [showFreeTextResults, setShowFreeTextResults] = useState(false)
  const [freeTextResults, setFreeTextResults] = useState<FreeTextLookupResultDto[]>([])
  const [locProgress, setLocProgress] = useState(0)
  const [grokipediaQuickProgress, setGrokipediaQuickProgress] = useState(0)
  const [grokipediaSlowProgress, setGrokipediaSlowProgress] = useState(0)
  const [bookFromImageProgress, setBookFromImageProgress] = useState(0)
  const [bookFromTitleAuthorProgress, setBookFromTitleAuthorProgress] = useState(0)
  const [freeTextProgress, setFreeTextProgress] = useState(0)
  const [showGenreResults, setShowGenreResults] = useState(false)
  const [genreResults, setGenreResults] = useState<GenreLookupResultDto[]>([])
  const [genreProgress, setGenreProgress] = useState(0)
  const [showYdlResults, setShowYdlResults] = useState(false)
  const [ydlResults, setYdlResults] = useState<YdlLookupResultDto[]>([])
  const [ydlProgress, setYdlProgress] = useState(0)
  const [showEmuResults, setShowEmuResults] = useState(false)
  const [emuResults, setEmuResults] = useState<EmuLookupResultDto[]>([])
  const [emuProgress, setEmuProgress] = useState(0)
  const [showAclaResults, setShowAclaResults] = useState(false)
  const [aclaResults, setAclaResults] = useState<AclaLookupResultDto[]>([])
  const [aclaProgress, setAclaProgress] = useState(0)
  const [showWccResults, setShowWccResults] = useState(false)
  const [showMsuResults, setShowMsuResults] = useState(false)
  const [wccResults, setWccResults] = useState<WccLookupResultDto[]>([])
  const [msuResults, setMsuResults] = useState<MsuLookupResultDto[]>([])
  const [wccProgress, setWccProgress] = useState(0)
  const [msuProgress, setMsuProgress] = useState(0)
  const [showReadingDifficultyResults, setShowReadingDifficultyResults] = useState(false)
  const [readingDifficultyResults, setReadingDifficultyResults] = useState<ReadingDifficultyLookupResultDto[]>([])
  const [readingDifficultyProgress, setReadingDifficultyProgress] = useState(0)
  const [showBookLinesResults, setShowBookLinesResults] = useState(false)
  const [bookLinesResults, setBookLinesResults] = useState<BookLinesLookupResultDto[]>([])
  const [bookLinesProgress, setBookLinesProgress] = useState(0)
  const [showPriceResults, setShowPriceResults] = useState(false)
  const [priceResults, setPriceResults] = useState<BookPriceLookupResultDto[]>([])
  const [priceProgress, setPriceProgress] = useState(0)
  const [showTitleNormalization, setShowTitleNormalization] = useState(false)
  const [titleNormalizationResults, setTitleNormalizationResults] = useState<NameNormalizationResultDto[]>([])
  const [showAddGenre, setShowAddGenre] = useState(false)

  const deleteBooks = useDeleteBooks()
  const lookupBulk = useLookupBulkBooksWithProgress((completed) => {
    setLocProgress(completed)
  })
  const lookupGrokipediaQuick = useLookupBulkBooksGrokipediaWithProgress((completed) => {
    setGrokipediaQuickProgress(completed)
  })
  const lookupGrokipediaSlow = useLookupBulkBooksGrokipediaWithProgress((completed) => {
    setGrokipediaSlowProgress(completed)
  })
  const lookupFreeText = useLookupBulkFreeTextWithProgress((completed) => {
    setFreeTextProgress(completed)
  })
  const bulkBookFromImage = useBulkBookFromImage((completed) => {
    setBookFromImageProgress(completed)
  })
  const bulkBookFromTitleAuthor = useBulkBookFromTitleAuthor((completed) => {
    setBookFromTitleAuthorProgress(completed)
  })
  const lookupGenres = useLookupBulkGenresWithProgress((completed) => {
    setGenreProgress(completed)
  })
  const lookupYdl = useLookupBulkYdlWithProgress((completed) => {
    setYdlProgress(completed)
  })
  const lookupEmu = useLookupBulkEmuWithProgress((completed) => {
    setEmuProgress(completed)
  })
  const lookupAcla = useLookupBulkAclaWithProgress((completed) => {
    setAclaProgress(completed)
  })
  const lookupWcc = useLookupBulkWccWithProgress((completed) => {
    setWccProgress(completed)
  })
  const lookupMsu = useLookupBulkMsuWithProgress((completed) => {
    setMsuProgress(completed)
  })
  const lookupReadingDifficulty = useLookupBulkReadingDifficultyWithProgress((completed) => {
    setReadingDifficultyProgress(completed)
  })
  const fillBookLines = useFillBookLinesWithProgress((completed) => {
    setBookLinesProgress(completed)
  })
  const lookupPrices = useLookupBulkPricesWithProgress((completed) => {
    setPriceProgress(completed)
  })
  const normalizeTitles = useNormalizeTitlesBulk()
  const addGenre = useAddGenreBulk()

  const selectedCount = selectedIds.size

  const handleAddGenre = async (genre: string) => {
    try {
      const result = await addGenre.mutateAsync({
        bookIds: Array.from(selectedIds),
        genre,
      })
      setShowAddGenre(false)
      toast.success(describeAddGenreResult(result))
    } catch (error) {
      console.error('Failed to add genre:', error)
      toast.error(error instanceof Error ? error.message : 'Failed to add genre')
    }
  }

  const handleNormalizeTitles = async () => {
    try {
      const results = await normalizeTitles.mutateAsync(Array.from(selectedIds))
      setTitleNormalizationResults(results)
      setShowTitleNormalization(true)
    } catch (error) {
      console.error('Failed to rewrite titles:', error)
      toast.error('Failed to rewrite titles')
    }
  }

  const handleBulkDelete = async () => {
    try {
      const result = await deleteBooks.mutateAsync(Array.from(selectedIds))
      setShowDeleteConfirm(false)
      onClearSelection()
      // Show results if there were any failures
      if (result.failedCount > 0) {
        setDeleteResults(result)
        setShowDeleteResults(true)
      }
    } catch (error) {
      console.error('Failed to delete titles:', error)
      setShowDeleteConfirm(false)
      toast.error('Failed to delete titles')
    }
  }

  const handleBulkLookup = async () => {
    setLocProgress(0)
    try {
      const results = await lookupBulk.mutateAsync(Array.from(selectedIds))
      setLookupResults(results)
      setShowResults(true)
    } catch (error) {
      console.error('Failed to lookup LOC:', error)
      toast.error('Failed to lookup LOC')
    }
  }

  const handleGrokipediaLookup = async (slow: boolean) => {
    if (slow) {
      setGrokipediaSlowProgress(0)
    } else {
      setGrokipediaQuickProgress(0)
    }
    const lookup = slow ? lookupGrokipediaSlow : lookupGrokipediaQuick
    try {
      const results = await lookup.mutateAsync({ ids: Array.from(selectedIds), slow })
      setGrokipediaResults(results)
      setShowGrokipediaResults(true)
    } catch (error) {
      console.error('Failed to lookup Grokipedia URLs:', error)
      toast.error('Failed to lookup Grokipedia URLs')
    }
  }

  const handleGenerateLabels = async () => {
    if (selectedIds.size === 0) return

    setIsGeneratingLabels(true)
    try {
      const { blob, filename } = await generateLabelsPdf(Array.from(selectedIds))

      // Create download link
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = filename
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)
    } catch (error) {
      console.error('Failed to generate labels PDF:', error)
      toast.error('Failed to generate labels PDF. Please try again.')
    } finally {
      setIsGeneratingLabels(false)
    }
  }

  const handleBookFromImage = async () => {
    setBookFromImageProgress(0)
    try {
      const results = await bulkBookFromImage.mutateAsync(Array.from(selectedIds))
      setBookFromImageResults(results)
      setShowBookFromImageResults(true)
    } catch (error) {
      console.error('Failed to process books from images:', error)
      toast.error('Failed to process books from images')
    }
  }

  const handleBookFromTitleAuthor = async () => {
    setBookFromTitleAuthorProgress(0)
    try {
      const results = await bulkBookFromTitleAuthor.mutateAsync(Array.from(selectedIds))
      setBookFromTitleAuthorResults(results)
      setShowBookFromTitleAuthorResults(true)
    } catch (error) {
      console.error('Failed to process books from title & author:', error)
      toast.error('Failed to catalog books from title & author')
    }
  }

  const handleFreeTextLookup = async () => {
    setFreeTextProgress(0)
    try {
      const results = await lookupFreeText.mutateAsync(Array.from(selectedIds))
      setFreeTextResults(results)
      setShowFreeTextResults(true)
    } catch (error) {
      console.error('Failed to lookup free online text:', error)
      toast.error('Failed to lookup free online text')
    }
  }

  const handleGenreLookup = async () => {
    setGenreProgress(0)
    try {
      const results = await lookupGenres.mutateAsync(Array.from(selectedIds))
      setGenreResults(results)
      setShowGenreResults(true)
    } catch (error) {
      console.error('Failed to lookup genres:', error)
      toast.error('Failed to lookup genres')
    }
  }

  const handleYdlLookup = async () => {
    setYdlProgress(0)
    try {
      const results = await lookupYdl.mutateAsync(Array.from(selectedIds))
      setYdlResults(results)
      setShowYdlResults(true)
    } catch (error) {
      console.error('Failed to lookup YDL availability:', error)
      toast.error('Failed to lookup YDL availability')
    }
  }

  const handleEmuLookup = async () => {
    setEmuProgress(0)
    try {
      const results = await lookupEmu.mutateAsync(Array.from(selectedIds))
      setEmuResults(results)
      setShowEmuResults(true)
    } catch (error) {
      console.error('Failed to lookup EMU availability:', error)
      toast.error('Failed to lookup EMU availability')
    }
  }

  const handleAclaLookup = async () => {
    setAclaProgress(0)
    try {
      const results = await lookupAcla.mutateAsync(Array.from(selectedIds))
      setAclaResults(results)
      setShowAclaResults(true)
    } catch (error) {
      console.error('Failed to lookup ACLA availability:', error)
      toast.error('Failed to lookup ACLA availability')
    }
  }

  const handleWccLookup = async () => {
    setWccProgress(0)
    try {
      const results = await lookupWcc.mutateAsync(Array.from(selectedIds))
      setWccResults(results)
      setShowWccResults(true)
    } catch (error) {
      console.error('Failed to lookup WCC availability:', error)
      toast.error('Failed to lookup WCC availability')
    }
  }
  const handleMsuLookup = async () => {
    setMsuProgress(0)
    try {
      const results = await lookupMsu.mutateAsync(Array.from(selectedIds))
      setMsuResults(results)
      setShowMsuResults(true)
    } catch (error) {
      console.error('Failed to lookup MSU availability:', error)
      toast.error('Failed to lookup MSU availability')
    }
  }

  const handlePriceLookup = async () => {
    setPriceProgress(0)
    try {
      const results = await lookupPrices.mutateAsync(Array.from(selectedIds))
      setPriceResults(results)
      setShowPriceResults(true)
    } catch (error) {
      console.error('Failed to lookup AbeBooks prices:', error)
      toast.error('Failed to lookup AbeBooks prices')
    }
  }

  const handleReadingDifficultyLookup = async () => {
    setReadingDifficultyProgress(0)
    try {
      const results = await lookupReadingDifficulty.mutateAsync(Array.from(selectedIds))
      setReadingDifficultyResults(results)
      setShowReadingDifficultyResults(true)
    } catch (error) {
      console.error('Failed to fill reading difficulty:', error)
      toast.error('Failed to fill reading difficulty')
    }
  }

  const handleFillBookLines = async () => {
    setBookLinesProgress(0)
    setBookLinesResults([])
    setShowBookLinesResults(true)
    try {
      const results = await fillBookLines.mutateAsync(Array.from(selectedIds))
      setBookLinesResults(results)
    } catch (error) {
      console.error('Failed to fill first and last lines:', error)
      toast.error('Failed to fill first and last lines')
    }
  }

  if (selectedIds.size === 0) {
    return (
      <SelectionToolbar dataTest="bulk-actions-toolbar" selected={false}>
        <TableCountPlaceholder
          tableCount={tableCount}
          searchResultsCount={searchResultsCount}
          totalCount={totalCount}
          singular="title"
          plural="titles"
          isLoading={isLoading}
          branchName={firstBranch?.branchName}
          librarySystemName={firstBranch?.librarySystemName}
        />
      </SelectionToolbar>
    )
  }

  return (
    <>
      <SelectionToolbar dataTest="bulk-actions-toolbar" selected>
        <div className="flex flex-col sm:flex-row sm:items-center gap-3 w-full min-w-0">
          <SelectionSummary
            count={selectedIds.size}
            singular="title"
            plural="titles"
            onClear={onClearSelection}
          />
          <ActionCarousel>
            <Button
              variant="outline"
              size="sm"
              onClick={handleBulkLookup}
              isLoading={lookupBulk.isPending}
              disabled={lookupBulk.isPending}
              leftIcon={<LocIcon />}
              data-test="bulk-lookup-loc"
            >
              {progressLabel('Lookup LOC', 'LOC...', lookupBulk.isPending, locProgress, selectedCount)}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => handleGrokipediaLookup(false)}
              isLoading={lookupGrokipediaQuick.isPending}
              disabled={lookupGrokipediaQuick.isPending || lookupGrokipediaSlow.isPending}
              leftIcon={<GrokipediaIcon />}
              data-test="bulk-lookup-grokipedia-quick"
            >
              {progressLabel(
                'Quick Grokipedia lookup',
                'Quick lookup...',
                lookupGrokipediaQuick.isPending,
                grokipediaQuickProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => handleGrokipediaLookup(true)}
              isLoading={lookupGrokipediaSlow.isPending}
              disabled={lookupGrokipediaQuick.isPending || lookupGrokipediaSlow.isPending}
              leftIcon={<GrokipediaIcon />}
              data-test="bulk-lookup-grokipedia-slow"
            >
              {progressLabel(
                'Slow Grokipedia lookup',
                'Slow lookup...',
                lookupGrokipediaSlow.isPending,
                grokipediaSlowProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleFillBookLines}
              isLoading={fillBookLines.isPending}
              disabled={fillBookLines.isPending}
              leftIcon={<PiQuotes />}
              data-test="bulk-fill-lines"
            >
              {progressLabel(
                'First & Last Lines',
                'Lines...',
                fillBookLines.isPending,
                bookLinesProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleFreeTextLookup}
              isLoading={lookupFreeText.isPending}
              disabled={lookupFreeText.isPending}
              leftIcon={<PiBookOpen />}
              data-test="bulk-lookup-free-text"
            >
              {progressLabel(
                'Find links to free online text',
                'Finding...',
                lookupFreeText.isPending,
                freeTextProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleGenerateLabels}
              isLoading={isGeneratingLabels}
              disabled={isGeneratingLabels}
              leftIcon={<PiFilePdf />}
              data-test="bulk-generate-labels"
            >
              Generate Labels
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleBookFromImage}
              isLoading={bulkBookFromImage.isPending}
              disabled={bulkBookFromImage.isPending}
              leftIcon={<PiCamera />}
              data-test="bulk-book-from-images"
            >
              {progressLabel(
                'Title from Images',
                'Images...',
                bulkBookFromImage.isPending,
                bookFromImageProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleBookFromTitleAuthor}
              isLoading={bulkBookFromTitleAuthor.isPending}
              disabled={bulkBookFromTitleAuthor.isPending}
              leftIcon={<AiIcon />}
              data-test="bulk-book-from-title-author"
            >
              {progressLabel(
                'Title from Title & Author',
                'Catalog...',
                bulkBookFromTitleAuthor.isPending,
                bookFromTitleAuthorProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleGenreLookup}
              isLoading={lookupGenres.isPending}
              disabled={lookupGenres.isPending}
              leftIcon={<AiIcon />}
              data-test="bulk-lookup-genres"
            >
              {progressLabel('Lookup Genres', 'Genres...', lookupGenres.isPending, genreProgress, selectedCount)}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setShowAddGenre(true)}
              disabled={addGenre.isPending}
              leftIcon={<PiTag />}
              data-test="bulk-add-genre"
            >
              Add Genre
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleReadingDifficultyLookup}
              isLoading={lookupReadingDifficulty.isPending}
              disabled={lookupReadingDifficulty.isPending}
              leftIcon={<AiIcon />}
              data-test="bulk-fill-reading-difficulty"
            >
              {progressLabel(
                'Fill Reading Difficulty',
                'Difficulty...',
                lookupReadingDifficulty.isPending,
                readingDifficultyProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handlePriceLookup}
              isLoading={lookupPrices.isPending}
              disabled={lookupPrices.isPending}
              leftIcon={<PiCurrencyDollar />}
              data-test="bulk-lookup-prices"
            >
              {progressLabel(
                'Lookup Prices',
                'Prices...',
                lookupPrices.isPending,
                priceProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleYdlLookup}
              isLoading={lookupYdl.isPending}
              disabled={lookupYdl.isPending}
              leftIcon={<YdlIcon />}
              data-test="bulk-lookup-ydl"
            >
              {progressLabel(
                'Lookup YDL Availability',
                'Checking YDL...',
                lookupYdl.isPending,
                ydlProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleEmuLookup}
              isLoading={lookupEmu.isPending}
              disabled={lookupEmu.isPending}
              leftIcon={<EmuIcon />}
              data-test="bulk-lookup-emu"
            >
              {progressLabel(
                'Lookup EMU Availability',
                'Checking EMU...',
                lookupEmu.isPending,
                emuProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleAclaLookup}
              isLoading={lookupAcla.isPending}
              disabled={lookupAcla.isPending}
              leftIcon={<AclaIcon />}
              data-test="bulk-lookup-acla"
            >
              {progressLabel(
                'Lookup ACLA Availability',
                'Checking ACLA...',
                lookupAcla.isPending,
                aclaProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleWccLookup}
              isLoading={lookupWcc.isPending}
              disabled={lookupWcc.isPending}
              leftIcon={<WccIcon />}
              data-test="bulk-lookup-wcc"
            >
              {progressLabel(
                'Lookup WCC Availability',
                'Checking WCC...',
                lookupWcc.isPending,
                wccProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleMsuLookup}
              isLoading={lookupMsu.isPending}
              disabled={lookupMsu.isPending}
              leftIcon={<MsuIcon />}
              data-test="bulk-lookup-msu"
            >
              {progressLabel(
                'Lookup MSU Availability',
                'Checking MSU...',
                lookupMsu.isPending,
                msuProgress,
                selectedCount
              )}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={handleNormalizeTitles}
              isLoading={normalizeTitles.isPending}
              disabled={normalizeTitles.isPending}
              leftIcon={<PiTextAa />}
              data-test="bulk-chicago-title"
            >
              Chicago Title Case
            </Button>
            <Button
              variant="danger"
              size="sm"
              onClick={() => setShowDeleteConfirm(true)}
              data-test="bulk-delete"
            >
              Delete Selected
            </Button>
          </ActionCarousel>
        </div>
      </SelectionToolbar>

      <NameNormalizationResultsModal
        isOpen={showTitleNormalization}
        onClose={() => setShowTitleNormalization(false)}
        title="Chicago Title Case"
        results={titleNormalizationResults}
      />

      <AddGenreModal
        isOpen={showAddGenre}
        selectedCount={selectedCount}
        isSaving={addGenre.isPending}
        onClose={() => setShowAddGenre(false)}
        onConfirm={handleAddGenre}
      />

      <ConfirmDialog
        isOpen={showDeleteConfirm}
        onClose={() => setShowDeleteConfirm(false)}
        onConfirm={handleBulkDelete}
        title="Delete Titles"
        message={`Are you sure you want to delete ${selectedIds.size} ${
          selectedIds.size === 1 ? 'title' : 'titles'
        }? This action cannot be undone.`}
        confirmText="Delete"
        variant="danger"
        isLoading={deleteBooks.isPending}
      />

      <LocLookupResultsModal
        isOpen={showResults}
        onClose={() => setShowResults(false)}
        results={lookupResults}
      />

      <GrokipediaLookupResultsModal
        isOpen={showGrokipediaResults}
        onClose={() => setShowGrokipediaResults(false)}
        results={grokipediaResults}
        entityType="book"
      />

      <BookFromImageResultsModal
        isOpen={showBookFromImageResults}
        onClose={() => setShowBookFromImageResults(false)}
        results={bookFromImageResults}
      />

      <BookFromImageResultsModal
        isOpen={showBookFromTitleAuthorResults}
        onClose={() => setShowBookFromTitleAuthorResults(false)}
        results={bookFromTitleAuthorResults}
        title="Title from Title & Author Results"
      />

      <FreeTextLookupResultsModal
        isOpen={showFreeTextResults}
        onClose={() => setShowFreeTextResults(false)}
        results={freeTextResults}
      />

      <GenreLookupResultsModal
        isOpen={showGenreResults}
        onClose={() => setShowGenreResults(false)}
        results={genreResults}
      />

      <ReadingDifficultyLookupResultsModal
        isOpen={showReadingDifficultyResults}
        onClose={() => setShowReadingDifficultyResults(false)}
        results={readingDifficultyResults}
      />

      <BookLinesLookupResultsModal
        isOpen={showBookLinesResults}
        onClose={() => setShowBookLinesResults(false)}
        results={bookLinesResults}
        isRunning={fillBookLines.isPending}
      />

      <YdlLookupResultsModal
        isOpen={showYdlResults}
        onClose={() => setShowYdlResults(false)}
        results={ydlResults}
      />

      <EmuLookupResultsModal
        isOpen={showEmuResults}
        onClose={() => setShowEmuResults(false)}
        results={emuResults}
      />

      <AclaLookupResultsModal
        isOpen={showAclaResults}
        onClose={() => setShowAclaResults(false)}
        results={aclaResults}
      />

      <WccLookupResultsModal
        isOpen={showWccResults}
        onClose={() => setShowWccResults(false)}
        results={wccResults}
      />
      <MsuLookupResultsModal
        isOpen={showMsuResults}
        onClose={() => setShowMsuResults(false)}
        results={msuResults}
      />

      <PriceLookupResultsModal
        isOpen={showPriceResults}
        onClose={() => setShowPriceResults(false)}
        results={priceResults}
      />

      <Modal
        isOpen={showDeleteResults}
        onClose={() => setShowDeleteResults(false)}
        title="Delete Results"
        size="md"
        footer={
          <div className="flex justify-end">
            <Button variant="primary" onClick={() => setShowDeleteResults(false)} data-test="delete-results-close">
              Close
            </Button>
          </div>
        }
      >
        {deleteResults && (
          <div className="space-y-4">
            {deleteResults.deletedCount > 0 && (
              <div className="bg-green-50 border border-green-200 rounded-lg p-3">
                <p className="text-green-800 font-medium">
                  {deleteResults.deletedCount} {deleteResults.deletedCount === 1 ? 'title' : 'titles'} deleted successfully
                </p>
              </div>
            )}
            {deleteResults.failedCount > 0 && (
              <div className="bg-red-50 border border-red-200 rounded-lg p-3">
                <p className="text-red-800 font-medium mb-2">
                  {deleteResults.failedCount} {deleteResults.failedCount === 1 ? 'title' : 'titles'} could not be deleted:
                </p>
                <ul className="list-disc list-inside space-y-1">
                  {deleteResults.failures.map((failure) => (
                    <li key={failure.id} className="text-red-700 text-sm">
                      <span className="font-medium">{failure.title}</span>: {failure.errorMessage}
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>
        )}
      </Modal>
    </>
  )
}
