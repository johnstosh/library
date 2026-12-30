// (c) Copyright 2025 by Muczynski
import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { queryKeys } from '@/config/queryClient'
import { Input } from '@/components/ui/Input'
import { Textarea } from '@/components/ui/Textarea'
import { Select } from '@/components/ui/Select'
import { Button } from '@/components/ui/Button'
import { ErrorMessage } from '@/components/ui/ErrorMessage'
import { SuccessMessage } from '@/components/ui/SuccessMessage'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { TryAgainDialog } from '@/components/ui/TryAgainDialog'
import { isTransientApiError } from '@/utils/api'
import { GrokipediaLookupResultsModal } from '@/components/GrokipediaLookupResultsModal'
import { FreeTextLookupResultsModal } from '@/components/FreeTextLookupResultsModal'
import { GenreLookupResultsModal } from './GenreLookupResultsModal'
import { PhotoSection } from '@/components/photos/PhotoSection'
import { AuthorCombobox } from './AuthorCombobox'
import { GenreChips, standardGenresFrom } from './BookLabelFilters'
import {
  FIRST_LINE_LABEL,
  FIRST_LINE_LOCATION_LABEL,
  FIRST_LINE_LOCATION_TOOLTIP,
  FIRST_LINE_TOOLTIP,
  LAST_LINE_LABEL,
  LAST_LINE_TOOLTIP,
} from '../bookLines'
import { useAuthor } from '@/api/authors'
import { useBranches } from '@/api/branches'
import { useCreateBook, useUpdateBook, useSuggestLocNumber, useDeleteBook, useCloneBook, useBookFromImage, useBookFromFirstPhoto, useTitleAuthorFromPhoto, useBookFromTitleAuthor, useLookupGenres } from '@/api/books'
import { useLookupSingleBook } from '@/api/loc-lookup'
import { useLookupSingleBookGrokipedia, type GrokipediaLookupResultDto } from '@/api/grokipedia-lookup'
import { useLookupSingleFreeText, type FreeTextLookupResultDto } from '@/api/free-text-lookup'
import { useLookupSingleYdl } from '@/api/ydl-lookup'
import { useLookupSingleEmu } from '@/api/emu-lookup'
import { useLookupSingleAcla } from '@/api/acla-lookup'
import { useLookupSingleWcc } from '@/api/wcc-lookup'
import { useLookupSingleMsu } from '@/api/msu-lookup'
import { generateLabelsPdf } from '@/api/labels'
import { useAuthStore } from '@/stores/authStore'
import { formatDateTime, parseISODateSafe } from '@/utils/formatters'
import { feastDayToWire, formatFeastDay } from '@/utils/feastDay'
import { aclaCatalogSearchUrl, emuCatalogSearchUrl, msuCatalogSearchUrl, wccCatalogSearchUrl, ydlCatalogSearchUrl } from '@/utils/bookTitle'
import type { BookDto, CatalogMatchRef, GenreLookupResultDto, PublicLibrary, RejectedHolding, RejectedUrl } from '@/types/dtos'
import { EcclesiasticalApprovalsEditor } from '@/components/EcclesiasticalApprovalsEditor'
import {
  approvalFormsFrom,
  approvalsForSave,
  type EcclesiasticalApprovalForm,
} from '@/utils/ecclesiasticalApprovals'
import { BookCoverType, BookStatus, ItemType, MainCharacterSex, ReadingDifficulty } from '@/types/enums'
import { BOOK_BINDING_FILTER_LABELS, BOOK_BINDING_FILTER_VALUES } from '@/utils/bookBinding'
import { DESIRE_TO_PURCHASE_LABELS } from '@/utils/desireToPurchase'
import { READING_DIFFICULTY_FILTER_VALUES, readingDifficultyLabel } from '@/utils/readingDifficulty'
import { PiCopy, PiFilePdf, PiBookOpen, PiCamera, PiTrash, PiHeadphones, PiGraduationCap } from 'react-icons/pi'
import { AclaIcon, AiIcon, AuthorIcon, GrokipediaIcon, LocIcon, MsuIcon, WccIcon } from '@/components/ui/Icons'
import { IconButton } from '@/components/ui/IconButton'
import { RejectedUrlList } from '@/components/RejectedUrlList'
import { RejectCatalogMatchesButton, RejectedHoldingsList } from '@/components/RejectedHoldingsList'
import { appendHoldings, appendRejectedUrls, httpUrls, isLibriVox } from '@/utils/rejectedMatches'

function linesToTitles(text: string): string[] {
  return text
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
}

function titlesToLines(titles?: string[] | null): string {
  return (titles ?? []).filter((title) => title && title.trim()).join('\n')
}

const MUSIC_TEXT_FIELDS = [
  { key: 'liturgicalSeason', label: 'Liturgical season', help: 'One per line. Advent, Christmas, Lent, Easter, Ordinary Time.', test: 'book-liturgical-season' },
  { key: 'feastDay', label: 'Feast day', help: 'Feast days, solemnities, or observances, one per line.', test: 'book-feast-day' },
  { key: 'massPart', label: 'Mass part', help: 'One per line. Kyrie, Gloria, Entrance, Offertory, Communion, and so on.', test: 'book-mass-part' },
  { key: 'chantModeMeter', label: 'Chant mode or meter', help: 'Gregorian or plainchant mode, and poetic hymn meter, one per line.', test: 'book-chant-mode-meter' },
  { key: 'metricalIndex', label: 'Metrical index', help: 'Metrical index codes for tune matching, one per line.', test: 'book-metrical-index' },
  { key: 'tuneCopyrightStatus', label: 'Tune copyright', help: 'Copyright, license, or public-domain notes for the melody, one per line.', test: 'book-tune-copyright' },
  { key: 'lyricsCopyrightStatus', label: 'Lyrics copyright', help: 'Copyright, license, or public-domain notes for the text, one per line.', test: 'book-lyrics-copyright' },
  { key: 'scoreFormatsAndNotation', label: 'Score formats', help: 'One per line. Gregorian neumes, modern notation, SATB, melody-only, lead sheet.', test: 'book-score-formats' },
  { key: 'satb', label: 'Vocal parts', help: 'One per line: Soprano, Alto, Tenor, Bass.', test: 'book-satb' },
] as const

type MusicTextKey = (typeof MUSIC_TEXT_FIELDS)[number]['key']

function emptyMusicForm() {
  return {
    itemType: ItemType.LITERATURE as ItemType,
    additionalAuthors: '',
    liturgicalSeason: '',
    feastDay: '',
    massPart: '',
    chantModeMeter: '',
    metricalIndex: '',
    tuneCopyrightStatus: '',
    lyricsCopyrightStatus: '',
    scoreFormatsAndNotation: '',
    satb: '',
  }
}

function musicFormFrom(book?: BookDto) {
  return {
    itemType: book?.itemType ?? ItemType.LITERATURE,
    additionalAuthors: titlesToLines(book?.additionalAuthors),
    liturgicalSeason: titlesToLines(book?.liturgicalSeason),
    feastDay: titlesToLines(book?.feastDay),
    massPart: titlesToLines(book?.massPart),
    chantModeMeter: titlesToLines(book?.chantModeMeter),
    metricalIndex: titlesToLines(book?.metricalIndex),
    tuneCopyrightStatus: titlesToLines(book?.tuneCopyrightStatus),
    lyricsCopyrightStatus: titlesToLines(book?.lyricsCopyrightStatus),
    scoreFormatsAndNotation: titlesToLines(book?.scoreFormatsAndNotation),
    satb: titlesToLines(book?.satb),
  }
}

function authorIdForSave(authorId: string): number | undefined {
  const parsed = Number.parseInt(authorId, 10)
  return Number.isInteger(parsed) && parsed > 0 ? parsed : undefined
}

function musicPayload(form: ReturnType<typeof emptyMusicForm>) {
  const lists = Object.fromEntries(
    MUSIC_TEXT_FIELDS.map((field) => [field.key, linesToTitles(form[field.key])]),
  ) as Record<MusicTextKey, string[]>
  return {
    itemType: form.itemType,
    additionalAuthors: linesToTitles(form.additionalAuthors),
    ...lists,
  }
}

function feastFields(day: string, explanation: string) {
  return {
    relatedFeastDay: feastDayToWire(day),
    relatedFeastDayExplanation: explanation.trim() || undefined,
  }
}

interface BookFormPageProps {
  title: string
  book?: BookDto
  onSuccess: () => void
  onCancel: () => void
}

const readingDifficultyOptions = READING_DIFFICULTY_FILTER_VALUES.map((value) => ({
  value,
  label: readingDifficultyLabel(value),
}))

const bindingOptions = BOOK_BINDING_FILTER_VALUES.map((value) => ({
  value,
  label: BOOK_BINDING_FILTER_LABELS[value],
}))

const itemTypeOptions = [
  { value: ItemType.LITERATURE, label: 'Literature' },
  { value: ItemType.MUSIC, label: 'Music' },
  { value: ItemType.ART, label: 'Art' },
]

const mainCharacterOptions = [
  { value: '', label: 'Blank' },
  { value: MainCharacterSex.MALE, label: 'Male' },
  { value: MainCharacterSex.FEMALE, label: 'Female' },
]

const desireLabels = DESIRE_TO_PURCHASE_LABELS

export function BookFormPage({ title, book, onSuccess, onCancel }: BookFormPageProps) {
  const navigate = useNavigate()
  const isEditing = !!book
  const { user } = useAuthStore()
  const isLibrarian = user?.authority === 'LIBRARIAN'

  const [formData, setFormData] = useState({
    title: '',
    alternateTitles: '',
    publicationYear: '',
    publisher: '',
    incipit: '',
    firstLineLocation: '',
    explicit: '',
    plotSummary: '',
    relatedWorks: '',
    relatedFeastDay: '',
    relatedFeastDayExplanation: '',
    mainCharacterSex: '' as '' | MainCharacterSex,
    detailedDescription: '',
    grokipediaUrl: '',
    freeTextUrl: '',
    status: BookStatus.ACTIVE as string,
    statusReason: '',
    locNumber: '',
    authorId: '',
    branchId: '',
    tagsList: [] as string[],
    dateAddedToLibrary: '',
    electronicResource: false,
    ydlAudioAvailable: false,
    ydlPaperAvailable: false,
    ydlEbookAvailable: false,
    emuAudioAvailable: false,
    emuPaperAvailable: false,
    emuEbookAvailable: false,
    aclaAudioAvailable: false,
    aclaPaperAvailable: false,
    aclaEbookAvailable: false,
    wccAudioAvailable: false,
    wccPaperAvailable: false,
    wccEbookAvailable: false,
    msuAudioAvailable: false,
    msuPaperAvailable: false,
    msuEbookAvailable: false,
    readingDifficulty: ReadingDifficulty.UNSET as ReadingDifficulty,
    binding: BookCoverType.UNKNOWN as BookCoverType,
    desireToPurchase: null as number | null,
    language: 'English',
    ...emptyMusicForm(),
  })
  const [invalidGrokipediaUrls, setInvalidGrokipediaUrls] = useState<RejectedUrl[]>([])
  const [invalidFreeTextUrls, setInvalidFreeTextUrls] = useState<RejectedUrl[]>([])
  const [invalidFreeAudioUrls, setInvalidFreeAudioUrls] = useState<RejectedUrl[]>([])
  const [invalidHoldings, setInvalidHoldings] = useState<RejectedHolding[]>([])
  const [ecclesiasticalApprovals, setEcclesiasticalApprovals] = useState<EcclesiasticalApprovalForm[]>([])
  const [catalogMatches, setCatalogMatches] = useState<Partial<Record<PublicLibrary, CatalogMatchRef[]>>>({})
  const [freeTextRejectReason, setFreeTextRejectReason] = useState('')
  const [error, setError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')
  const [hasUnsavedChanges, setHasUnsavedChanges] = useState(false)
  const [showTryAgainDialog, setShowTryAgainDialog] = useState(false)
  const [pendingError, setPendingError] = useState<unknown>(null)
  const [isRetrying, setIsRetrying] = useState(false)

  // Operations state
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
  const [showGrokipediaResults, setShowGrokipediaResults] = useState(false)
  const [grokipediaResults, setGrokipediaResults] = useState<GrokipediaLookupResultDto[]>([])
  const [showFreeTextResults, setShowFreeTextResults] = useState(false)
  const [freeTextResults, setFreeTextResults] = useState<FreeTextLookupResultDto[]>([])
  const [isGeneratingLabel, setIsGeneratingLabel] = useState(false)
  const [showGenreResults, setShowGenreResults] = useState(false)
  const [genreResults, setGenreResults] = useState<GenreLookupResultDto[]>([])

  const queryClient = useQueryClient()
  const selectedAuthorId = Number(formData.authorId)
  const { data: selectedAuthor } = useAuthor(
    Number.isInteger(selectedAuthorId) && selectedAuthorId > 0 ? selectedAuthorId : 0,
  )
  const { data: branches, isLoading: branchesLoading } = useBranches()
  const createBook = useCreateBook()
  const updateBook = useUpdateBook()
  const lookupLoc = useLookupSingleBook()
  const suggestLoc = useSuggestLocNumber()

  // Operations hooks
  const deleteBook = useDeleteBook()
  const cloneBook = useCloneBook()
  const bookFromImage = useBookFromImage()
  const bookFromFirstPhoto = useBookFromFirstPhoto()
  const titleAuthorFromPhoto = useTitleAuthorFromPhoto()
  const bookFromTitleAuthor = useBookFromTitleAuthor()
  const lookupGrokipediaQuick = useLookupSingleBookGrokipedia()
  const lookupGrokipediaSlow = useLookupSingleBookGrokipedia()
  const lookupFreeText = useLookupSingleFreeText()
  const lookupGenres = useLookupGenres()
  const lookupYdl = useLookupSingleYdl()
  const lookupEmu = useLookupSingleEmu()
  const lookupAcla = useLookupSingleAcla()
  const lookupWcc = useLookupSingleWcc()
  const lookupMsu = useLookupSingleMsu()

  useEffect(() => {
    if (book) {
      setFormData({
        ...formData,
        title: book.title,
        alternateTitles: titlesToLines(book.alternateTitles),
        publicationYear: book.publicationYear?.toString() || '',
        publisher: book.publisher || '',
        incipit: book.incipit || '',
        firstLineLocation: book.firstLineLocation || '',
        explicit: book.explicit || '',
        plotSummary: book.plotSummary || '',
        relatedWorks: book.relatedWorks || '',
        relatedFeastDay: formatFeastDay(book.relatedFeastDay),
        relatedFeastDayExplanation: book.relatedFeastDayExplanation || '',
        mainCharacterSex: book.mainCharacterSex || '',
        detailedDescription: book.detailedDescription || '',
        grokipediaUrl: book.grokipediaUrl || '',
        freeTextUrl: book.freeTextUrl || '',
        status: book.status,
        statusReason: book.statusReason || '',
        locNumber: book.locNumber || '',
        authorId: book.authorId?.toString() || '',
        branchId: book.libraryId?.toString() || '',
        tagsList: standardGenresFrom(book.tagsList),
        dateAddedToLibrary: book.dateAddedToLibrary ? book.dateAddedToLibrary.slice(0, 16) : '',
        electronicResource: book.electronicResource ?? false,
        ydlAudioAvailable: book.ydlAudioAvailable ?? false,
        ydlPaperAvailable: book.ydlPaperAvailable ?? false,
        ydlEbookAvailable: book.ydlEbookAvailable ?? false,
        emuAudioAvailable: book.emuAudioAvailable ?? false,
        emuPaperAvailable: book.emuPaperAvailable ?? false,
        emuEbookAvailable: book.emuEbookAvailable ?? false,
        aclaAudioAvailable: book.aclaAudioAvailable ?? false,
        aclaPaperAvailable: book.aclaPaperAvailable ?? false,
        aclaEbookAvailable: book.aclaEbookAvailable ?? false,
        wccAudioAvailable: book.wccAudioAvailable ?? false,
        wccPaperAvailable: book.wccPaperAvailable ?? false,
        wccEbookAvailable: book.wccEbookAvailable ?? false,
        msuAudioAvailable: book.msuAudioAvailable ?? false,
        msuPaperAvailable: book.msuPaperAvailable ?? false,
        msuEbookAvailable: book.msuEbookAvailable ?? false,
        readingDifficulty: book.readingDifficulty ?? ReadingDifficulty.UNSET,
        binding: book.binding ?? BookCoverType.UNKNOWN,
        desireToPurchase: book.desireToPurchase ?? null,
        language: book.language ?? '',
        ...musicFormFrom(book),
      })
      setInvalidGrokipediaUrls(book.invalidGrokipediaUrls ?? [])
      setInvalidFreeTextUrls(book.invalidFreeTextUrls ?? [])
      setInvalidFreeAudioUrls(book.invalidFreeAudioUrls ?? [])
      setInvalidHoldings(book.invalidHoldings ?? [])
      setEcclesiasticalApprovals(approvalFormsFrom(book.ecclesiasticalApprovals))
      setCatalogMatches({})
    } else {
      // Creating a new book: keep a branch already chosen (or the first branch
      // if the list is already loaded). A later effect fills branchId if branches
      // arrive after this reset.
      setFormData((prev) => ({
        title: '',
        alternateTitles: '',
        publicationYear: '',
        publisher: '',
        incipit: '',
        firstLineLocation: '',
        explicit: '',
        plotSummary: '',
        relatedWorks: '',
        relatedFeastDay: '',
        relatedFeastDayExplanation: '',
        mainCharacterSex: '' as '' | MainCharacterSex,
        detailedDescription: '',
        grokipediaUrl: '',
        freeTextUrl: '',
        status: BookStatus.ACTIVE,
        statusReason: '',
        locNumber: '',
        authorId: '',
        branchId: prev.branchId || (branches && branches.length > 0 ? branches[0].id.toString() : ''),
        tagsList: [],
        dateAddedToLibrary: '',
        electronicResource: false,
        ydlAudioAvailable: false,
        ydlPaperAvailable: false,
        ydlEbookAvailable: false,
        emuAudioAvailable: false,
        emuPaperAvailable: false,
        emuEbookAvailable: false,
        aclaAudioAvailable: false,
        aclaPaperAvailable: false,
        aclaEbookAvailable: false,
        wccAudioAvailable: false,
        wccPaperAvailable: false,
        wccEbookAvailable: false,
        msuAudioAvailable: false,
        msuPaperAvailable: false,
        msuEbookAvailable: false,
        readingDifficulty: ReadingDifficulty.UNSET as ReadingDifficulty,
        binding: BookCoverType.UNKNOWN as BookCoverType,
        desireToPurchase: null as number | null,
        language: 'English',
        ...emptyMusicForm(),
      }))
      setInvalidGrokipediaUrls([])
      setInvalidFreeTextUrls([])
      setInvalidFreeAudioUrls([])
      setInvalidHoldings([])
      setEcclesiasticalApprovals([])
      setCatalogMatches({})
    }
    // branches is read only if already loaded; the effect below fills branchId later.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [book])

  // Default branch to first branch when creating a new book. Must run after the
  // form reset above so Strict Mode remounts cannot wipe the default.
  useEffect(() => {
    if (!book && branches && branches.length > 0) {
      setFormData((prev) => {
        if (prev.branchId) return prev // don't override if already set
        return { ...prev, branchId: branches[0].id.toString() }
      })
    }
  }, [book, branches])

  // Warn user about unsaved changes
  useEffect(() => {
    const handleBeforeUnload = (e: BeforeUnloadEvent) => {
      if (hasUnsavedChanges) {
        e.preventDefault()
        e.returnValue = ''
      }
    }

    window.addEventListener('beforeunload', handleBeforeUnload)
    return () => window.removeEventListener('beforeunload', handleBeforeUnload)
  }, [hasUnsavedChanges])

  const handleFieldChange = (field: string, value: string) => {
    setFormData({ ...formData, [field]: value })
    setHasUnsavedChanges(true)
  }

  const handleToggleGenre = (genre: string) => {
    setFormData((prev) => ({
      ...prev,
      tagsList: prev.tagsList.includes(genre)
        ? prev.tagsList.filter((g) => g !== genre)
        : [...prev.tagsList, genre],
    }))
    setHasUnsavedChanges(true)
  }

  const handleLookupLoc = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupLoc.mutateAsync(book.id)
      if (result.success && result.locNumber) {
        setFormData({ ...formData, locNumber: result.locNumber })
        setSuccessMessage(`LOC call number found: ${result.locNumber}`)
        setHasUnsavedChanges(true)
      } else {
        setError(result.errorMessage || 'LOC call number not found')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to lookup LOC')
    }
  }

  const handleLookupYdl = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupYdl.mutateAsync(book.id)
      setCatalogMatches((prev) => ({ ...prev, YDL: result.matches ?? [] }))
      // The backend returns definite true/false availability whenever it completed a search
      // (whether or not a match was found) - only omits them on a hard error (network failure,
      // temporary title) where availability is genuinely unknown and shouldn't be touched.
      if (typeof result.audioAvailable === 'boolean') {
        setFormData({
        ...formData,
          ...formData,
          ydlAudioAvailable: result.audioAvailable,
          ydlPaperAvailable: result.paperAvailable ?? false,
          ydlEbookAvailable: result.ebookAvailable ?? false,
        })
        setHasUnsavedChanges(true)
      }
      if (result.success) {
        setSuccessMessage(`YDL availability updated for "${result.matchedTitle}"`)
      } else {
        setError(result.errorMessage || 'Not held by YDL')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up YDL availability')
    }
  }

  const handleLookupEmu = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupEmu.mutateAsync(book.id)
      setCatalogMatches((prev) => ({ ...prev, EMU: result.matches ?? [] }))
      // The backend returns definite true/false availability whenever it completed a search
      // (whether or not a match was found) - only omits them on a hard error (network failure,
      // temporary title) where availability is genuinely unknown and shouldn't be touched.
      if (typeof result.audioAvailable === 'boolean') {
        setFormData({
        ...formData,
          ...formData,
          emuAudioAvailable: result.audioAvailable,
          emuPaperAvailable: result.paperAvailable ?? false,
          emuEbookAvailable: result.ebookAvailable ?? false,
        })
        setHasUnsavedChanges(true)
      }
      if (result.success) {
        setSuccessMessage(`EMU availability updated for "${result.matchedTitle}"`)
      } else {
        setError(result.errorMessage || 'Not held by EMU Halle Library')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up EMU availability')
    }
  }

  const handleLookupAcla = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupAcla.mutateAsync(book.id)
      setCatalogMatches((prev) => ({ ...prev, ACLA: result.matches ?? [] }))
      // The backend returns definite true/false availability whenever it completed a search
      // (whether or not a match was found) - only omits them on a hard error (network failure,
      // temporary title) where availability is genuinely unknown and shouldn't be touched.
      if (typeof result.audioAvailable === 'boolean') {
        setFormData({
          ...formData,
          aclaAudioAvailable: result.audioAvailable,
          aclaPaperAvailable: result.paperAvailable ?? false,
          aclaEbookAvailable: result.ebookAvailable ?? false,
        })
        setHasUnsavedChanges(true)
      }
      if (result.success) {
        setSuccessMessage(`ACLA availability updated for "${result.matchedTitle}"`)
      } else {
        setError(result.errorMessage || 'Not held by ACLA')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up ACLA availability')
    }
  }

  const handleLookupWcc = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupWcc.mutateAsync(book.id)
      setCatalogMatches((prev) => ({ ...prev, WCC: result.matches ?? [] }))
      if (typeof result.audioAvailable === 'boolean') {
        setFormData({
          ...formData,
          wccAudioAvailable: result.audioAvailable,
          wccPaperAvailable: result.paperAvailable ?? false,
          wccEbookAvailable: result.ebookAvailable ?? false,
        })
        setHasUnsavedChanges(true)
      }
      if (result.success) {
        setSuccessMessage(`WCC availability updated for "${result.matchedTitle}"`)
      } else {
        setError(result.errorMessage || 'Not held by Washtenaw Community College')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up WCC availability')
    }
  }
  const handleLookupMsu = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupMsu.mutateAsync(book.id)
      setCatalogMatches((prev) => ({ ...prev, MSU: result.matches ?? [] }))
      if (typeof result.audioAvailable === 'boolean') {
        setFormData({
          ...formData,
          msuAudioAvailable: result.audioAvailable,
          msuPaperAvailable: result.paperAvailable ?? false,
          msuEbookAvailable: result.ebookAvailable ?? false,
        })
        setHasUnsavedChanges(true)
      }
      if (result.success) {
        setSuccessMessage(`MSU availability updated for "${result.matchedTitle}"`)
      } else {
        setError(result.errorMessage || 'Not held by Michigan State University')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to look up MSU availability')
    }
  }

  const handleSuggestLoc = async () => {
    setError('')
    setSuccessMessage('')

    if (!formData.title) {
      setError('Title is required to get LOC suggestion')
      return
    }

    try {
      // Get author name for better suggestions
      const authorName = selectedAuthor?.name

      const result = await suggestLoc.mutateAsync({
        title: formData.title,
        author: authorName,
      })

      if (result.suggestion) {
        setFormData({ ...formData, locNumber: result.suggestion })
        setSuccessMessage(`AI suggested LOC: ${result.suggestion}`)
        setHasUnsavedChanges(true)
      } else {
        setError('No LOC suggestion available')
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to get LOC suggestion')
    }
  }

  // Operations handlers
  const handleDelete = async () => {
    if (!book?.id) return

    try {
      await deleteBook.mutateAsync(book.id)
      setShowDeleteConfirm(false)
      navigate('/titles')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete title')
      setShowDeleteConfirm(false)
    }
  }

  const handleClone = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const cloned = await cloneBook.mutateAsync(book.id)
      setSuccessMessage('Title cloned successfully')
      // Navigate to the cloned book's edit page
      navigate(`/titles/${cloned.id}/edit`)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to clone book')
    }
  }

  const handleGenerateLabel = async () => {
    if (!book?.id) return

    setIsGeneratingLabel(true)
    try {
      const { blob, filename } = await generateLabelsPdf([book.id])
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = filename
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)
      setSuccessMessage('Label PDF generated')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to generate label PDF')
    } finally {
      setIsGeneratingLabel(false)
    }
  }

  const handleGrokipediaLookup = async (slow: boolean) => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    const lookup = slow ? lookupGrokipediaSlow : lookupGrokipediaQuick
    try {
      const result = await lookup.mutateAsync({ bookId: book.id, slow })
      setGrokipediaResults([result])
      setShowGrokipediaResults(true)
      if (result.grokipediaUrl != null) {
        setFormData({ ...formData, grokipediaUrl: result.grokipediaUrl })
        setHasUnsavedChanges(true)
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to lookup Grokipedia URL')
    }
  }

  const handleFreeTextLookup = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupFreeText.mutateAsync(book.id)
      setFreeTextResults([result])
      setShowFreeTextResults(true)
      if (result.success && result.freeTextUrl) {
        setFormData({ ...formData, freeTextUrl: result.freeTextUrl })
        setHasUnsavedChanges(true)
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to lookup free text URL')
    }
  }

  const handleBookFromImage = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const updated = await bookFromImage.mutateAsync(book.id)
      // Update form with the extracted data
      setFormData({
        ...formData,
        title: updated.title || formData.title,
        publicationYear: updated.publicationYear?.toString() || formData.publicationYear,
        publisher: updated.publisher || formData.publisher,
        incipit: updated.incipit || formData.incipit,
        firstLineLocation: updated.firstLineLocation || formData.firstLineLocation,
        explicit: updated.explicit || formData.explicit,
        plotSummary: updated.plotSummary || formData.plotSummary,
        relatedWorks: updated.relatedWorks || formData.relatedWorks,
        relatedFeastDay: updated.relatedFeastDay ? formatFeastDay(updated.relatedFeastDay) : formData.relatedFeastDay,
        relatedFeastDayExplanation: updated.relatedFeastDayExplanation || formData.relatedFeastDayExplanation,
        detailedDescription: updated.detailedDescription || formData.detailedDescription,
        grokipediaUrl: updated.grokipediaUrl || formData.grokipediaUrl,
        freeTextUrl: updated.freeTextUrl || formData.freeTextUrl,
        status: updated.status || formData.status,
        statusReason: updated.statusReason || formData.statusReason,
        locNumber: updated.locNumber || formData.locNumber,
        authorId: updated.authorId?.toString() || formData.authorId,
        branchId: updated.libraryId?.toString() || formData.branchId,
        tagsList: updated.tagsList ? standardGenresFrom(updated.tagsList) : formData.tagsList,
        dateAddedToLibrary: updated.dateAddedToLibrary ? updated.dateAddedToLibrary.slice(0, 16) : formData.dateAddedToLibrary,
        electronicResource: updated.electronicResource ?? formData.electronicResource,
        ydlAudioAvailable: formData.ydlAudioAvailable,
        ydlPaperAvailable: formData.ydlPaperAvailable,
        ydlEbookAvailable: formData.ydlEbookAvailable,
        emuAudioAvailable: formData.emuAudioAvailable,
        emuPaperAvailable: formData.emuPaperAvailable,
        emuEbookAvailable: formData.emuEbookAvailable,
        aclaAudioAvailable: formData.aclaAudioAvailable,
        aclaPaperAvailable: formData.aclaPaperAvailable,
        aclaEbookAvailable: formData.aclaEbookAvailable,
        wccAudioAvailable: formData.wccAudioAvailable,
        wccPaperAvailable: formData.wccPaperAvailable,
        wccEbookAvailable: formData.wccEbookAvailable,
        msuAudioAvailable: formData.msuAudioAvailable,
        msuPaperAvailable: formData.msuPaperAvailable,
        msuEbookAvailable: formData.msuEbookAvailable,
        readingDifficulty: formData.readingDifficulty,
        binding: formData.binding,
        desireToPurchase: formData.desireToPurchase,
      })
      setHasUnsavedChanges(true)
      setSuccessMessage('Title metadata extracted from image')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to extract title from image')
    }
  }

  const handleBookFromFirstPhoto = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const updated = await bookFromFirstPhoto.mutateAsync(book.id)
      // Update form with the extracted data
      setFormData({
        ...formData,
        title: updated.title || formData.title,
        publicationYear: updated.publicationYear?.toString() || formData.publicationYear,
        publisher: updated.publisher || formData.publisher,
        incipit: updated.incipit || formData.incipit,
        firstLineLocation: updated.firstLineLocation || formData.firstLineLocation,
        explicit: updated.explicit || formData.explicit,
        plotSummary: updated.plotSummary || formData.plotSummary,
        relatedWorks: updated.relatedWorks || formData.relatedWorks,
        relatedFeastDay: updated.relatedFeastDay ? formatFeastDay(updated.relatedFeastDay) : formData.relatedFeastDay,
        relatedFeastDayExplanation: updated.relatedFeastDayExplanation || formData.relatedFeastDayExplanation,
        detailedDescription: updated.detailedDescription || formData.detailedDescription,
        grokipediaUrl: updated.grokipediaUrl || formData.grokipediaUrl,
        freeTextUrl: updated.freeTextUrl || formData.freeTextUrl,
        status: updated.status || formData.status,
        statusReason: updated.statusReason || formData.statusReason,
        locNumber: updated.locNumber || formData.locNumber,
        authorId: updated.authorId?.toString() || formData.authorId,
        branchId: updated.libraryId?.toString() || formData.branchId,
        tagsList: updated.tagsList ? standardGenresFrom(updated.tagsList) : formData.tagsList,
        dateAddedToLibrary: updated.dateAddedToLibrary ? updated.dateAddedToLibrary.slice(0, 16) : formData.dateAddedToLibrary,
        electronicResource: updated.electronicResource ?? formData.electronicResource,
        ydlAudioAvailable: formData.ydlAudioAvailable,
        ydlPaperAvailable: formData.ydlPaperAvailable,
        ydlEbookAvailable: formData.ydlEbookAvailable,
        emuAudioAvailable: formData.emuAudioAvailable,
        emuPaperAvailable: formData.emuPaperAvailable,
        emuEbookAvailable: formData.emuEbookAvailable,
        aclaAudioAvailable: formData.aclaAudioAvailable,
        aclaPaperAvailable: formData.aclaPaperAvailable,
        aclaEbookAvailable: formData.aclaEbookAvailable,
        wccAudioAvailable: formData.wccAudioAvailable,
        wccPaperAvailable: formData.wccPaperAvailable,
        wccEbookAvailable: formData.wccEbookAvailable,
        msuAudioAvailable: formData.msuAudioAvailable,
        msuPaperAvailable: formData.msuPaperAvailable,
        msuEbookAvailable: formData.msuEbookAvailable,
        readingDifficulty: formData.readingDifficulty,
        binding: formData.binding,
        desireToPurchase: formData.desireToPurchase,
      })
      setHasUnsavedChanges(true)
      setSuccessMessage('Title metadata extracted from first photo')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to extract title from first photo')
    }
  }

  const handleTitleAuthorFromPhoto = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const updated = await titleAuthorFromPhoto.mutateAsync(book.id)
      // Preview only — persist on Update, discard on Cancel.
      setFormData({
        ...formData,
        ...formData,
        title: updated.title || formData.title,
        authorId: updated.authorId?.toString() || formData.authorId,
      })
      setHasUnsavedChanges(true)
      setSuccessMessage('Title and author extracted from photo')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to extract title and author from photo')
    }
  }

  const handleBookFromTitleAuthor = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    if (!formData.title) {
      setError('Title is required to generate title metadata')
      return
    }

    const authorName = selectedAuthor?.name || ''

    try {
      const updated = await bookFromTitleAuthor.mutateAsync({
        id: book.id,
        title: formData.title,
        authorName,
      })
      setFormData({
        ...formData,
        title: updated.title || formData.title,
        publicationYear: updated.publicationYear?.toString() || formData.publicationYear,
        publisher: updated.publisher || formData.publisher,
        incipit: updated.incipit || formData.incipit,
        firstLineLocation: updated.firstLineLocation || formData.firstLineLocation,
        explicit: updated.explicit || formData.explicit,
        plotSummary: updated.plotSummary || formData.plotSummary,
        relatedWorks: updated.relatedWorks || formData.relatedWorks,
        relatedFeastDay: updated.relatedFeastDay ? formatFeastDay(updated.relatedFeastDay) : formData.relatedFeastDay,
        relatedFeastDayExplanation: updated.relatedFeastDayExplanation || formData.relatedFeastDayExplanation,
        detailedDescription: updated.detailedDescription || formData.detailedDescription,
        grokipediaUrl: updated.grokipediaUrl || formData.grokipediaUrl,
        freeTextUrl: updated.freeTextUrl || formData.freeTextUrl,
        status: updated.status || formData.status,
        statusReason: updated.statusReason || formData.statusReason,
        locNumber: updated.locNumber || formData.locNumber,
        authorId: updated.authorId?.toString() || formData.authorId,
        branchId: updated.libraryId?.toString() || formData.branchId,
        tagsList: updated.tagsList ? standardGenresFrom(updated.tagsList) : formData.tagsList,
        dateAddedToLibrary: updated.dateAddedToLibrary ? updated.dateAddedToLibrary.slice(0, 16) : formData.dateAddedToLibrary,
        electronicResource: updated.electronicResource ?? formData.electronicResource,
        ydlAudioAvailable: formData.ydlAudioAvailable,
        ydlPaperAvailable: formData.ydlPaperAvailable,
        ydlEbookAvailable: formData.ydlEbookAvailable,
        emuAudioAvailable: formData.emuAudioAvailable,
        emuPaperAvailable: formData.emuPaperAvailable,
        emuEbookAvailable: formData.emuEbookAvailable,
        aclaAudioAvailable: formData.aclaAudioAvailable,
        aclaPaperAvailable: formData.aclaPaperAvailable,
        aclaEbookAvailable: formData.aclaEbookAvailable,
        wccAudioAvailable: formData.wccAudioAvailable,
        wccPaperAvailable: formData.wccPaperAvailable,
        wccEbookAvailable: formData.wccEbookAvailable,
        msuAudioAvailable: formData.msuAudioAvailable,
        msuPaperAvailable: formData.msuPaperAvailable,
        msuEbookAvailable: formData.msuEbookAvailable,
        readingDifficulty: formData.readingDifficulty,
        binding: formData.binding,
        desireToPurchase: formData.desireToPurchase,
      })
      setHasUnsavedChanges(true)
      setSuccessMessage('Title metadata generated from title and author')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to generate title metadata')
    }
  }

  const handleGenreLookup = async () => {
    if (!book?.id) return

    setError('')
    setSuccessMessage('')

    try {
      const result = await lookupGenres.mutateAsync(book.id)
      // Invalidate summaries now that the lookup is done (the hook no longer auto-invalidates).
      queryClient.invalidateQueries({ queryKey: queryKeys.books.summaries() })
      queryClient.invalidateQueries({ queryKey: queryKeys.books.all })
      setGenreResults([result])
      setShowGenreResults(true)
      if (result.success && result.suggestedGenres && result.suggestedGenres.length > 0) {
        const suggested = standardGenresFrom(result.suggestedGenres)
        const added = suggested.filter((genre) => !formData.tagsList.includes(genre))
        setFormData({ ...formData, tagsList: [...new Set([...formData.tagsList, ...suggested])] })
        setHasUnsavedChanges(true)
        if (added.length > 0) {
          setSuccessMessage(`Added ${added.length} suggested genre(s)`)
        }
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to lookup genres')
    }
  }

  const rememberRejection = () => setHasUnsavedChanges(true)

  const moveGrokipediaToRejected = (reason: string) => {
    const urls = httpUrls(formData.grokipediaUrl)
    if (!reason.trim() || urls.length === 0) return
    setInvalidGrokipediaUrls((rows) => appendRejectedUrls(rows, urls, reason))
    setFormData((prev) => ({ ...prev, grokipediaUrl: '' }))
    setHasUnsavedChanges(true)
  }

  const moveFreeTextToRejected = (reason: string) => {
    const urls = httpUrls(formData.freeTextUrl)
    if (!reason.trim() || urls.length === 0) return
    const text = urls.filter((url) => !isLibriVox(url))
    const audio = urls.filter((url) => isLibriVox(url))
    setInvalidFreeTextUrls((rows) => appendRejectedUrls(rows, text, reason))
    setInvalidFreeAudioUrls((rows) => appendRejectedUrls(rows, audio, reason))
    setFormData((prev) => ({ ...prev, freeTextUrl: '' }))
    setHasUnsavedChanges(true)
  }

  const rejectLibraryMatches = (library: PublicLibrary, reason: string) => {
    const matches = catalogMatches[library] ?? []
    if (!reason.trim() || matches.length === 0) return
    setInvalidHoldings((rows) => appendHoldings(rows, library, matches, reason))
    setFormData((prev) => {
      if (library === 'YDL') return { ...prev, ydlAudioAvailable: false, ydlPaperAvailable: false, ydlEbookAvailable: false }
      if (library === 'EMU') return { ...prev, emuAudioAvailable: false, emuPaperAvailable: false, emuEbookAvailable: false }
      if (library === 'ACLA') return { ...prev, aclaAudioAvailable: false, aclaPaperAvailable: false, aclaEbookAvailable: false }
      if (library === 'WCC') return { ...prev, wccAudioAvailable: false, wccPaperAvailable: false, wccEbookAvailable: false }
      return { ...prev, msuAudioAvailable: false, msuPaperAvailable: false, msuEbookAvailable: false }
    })
    setHasUnsavedChanges(true)
  }

  const rejectedLists = {
    invalidGrokipediaUrls,
    invalidFreeTextUrls,
    invalidFreeAudioUrls,
    invalidHoldings,
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')
    setSuccessMessage('')
    setPendingError(null)

    const authorOptional = formData.itemType === ItemType.MUSIC
    if (!formData.title || !formData.branchId || (!authorOptional && !formData.authorId)) {
      setError(authorOptional ? 'Title and Library are required' : 'Title, Author, and Library are required')
      return
    }

    let feast
    try {
      feast = feastFields(formData.relatedFeastDay, formData.relatedFeastDayExplanation)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Enter a month and day, such as August 11.')
      return
    }

    const approvals = approvalsForSave(ecclesiasticalApprovals)
    if (approvals.error) {
      setError(approvals.error)
      return
    }

    const bookData = {
      title: formData.title,
      alternateTitles: linesToTitles(formData.alternateTitles),
      publicationYear: formData.publicationYear ? parseInt(formData.publicationYear) : undefined,
      publisher: formData.publisher || undefined,
      incipit: formData.incipit || undefined,
      firstLineLocation: formData.firstLineLocation || undefined,
      explicit: formData.explicit || undefined,
      plotSummary: formData.plotSummary || undefined,
      relatedWorks: formData.relatedWorks || undefined,
      ...feast,
      detailedDescription: formData.detailedDescription || undefined,
      grokipediaUrl: formData.grokipediaUrl || undefined,
      freeTextUrl: formData.freeTextUrl || undefined,
      ...rejectedLists,
      status: formData.status as BookDto['status'],
      statusReason: formData.statusReason || undefined,
      locNumber: formData.locNumber || undefined,
      electronicResource: formData.electronicResource,
      ydlAudioAvailable: formData.ydlAudioAvailable,
      ydlPaperAvailable: formData.ydlPaperAvailable,
      ydlEbookAvailable: formData.ydlEbookAvailable,
      emuAudioAvailable: formData.emuAudioAvailable,
      emuPaperAvailable: formData.emuPaperAvailable,
      emuEbookAvailable: formData.emuEbookAvailable,
      aclaAudioAvailable: formData.aclaAudioAvailable,
      aclaPaperAvailable: formData.aclaPaperAvailable,
      aclaEbookAvailable: formData.aclaEbookAvailable,
      wccAudioAvailable: formData.wccAudioAvailable,
      wccPaperAvailable: formData.wccPaperAvailable,
      wccEbookAvailable: formData.wccEbookAvailable,
      msuAudioAvailable: formData.msuAudioAvailable,
      msuPaperAvailable: formData.msuPaperAvailable,
      msuEbookAvailable: formData.msuEbookAvailable,
      readingDifficulty: formData.readingDifficulty,
      binding: formData.binding,
      mainCharacterSex: formData.mainCharacterSex || undefined,
      desireToPurchase: formData.desireToPurchase,
      language: formData.language.trim(),
      ecclesiasticalApprovals: approvals.rows,
      ...musicPayload(formData),
      authorId: authorIdForSave(formData.authorId),
      libraryId: parseInt(formData.branchId),
      tagsList: standardGenresFrom(formData.tagsList),
      dateAddedToLibrary: formData.dateAddedToLibrary || undefined,
    }

    const saveFn = async () => {
      if (isEditing) {
        await updateBook.mutateAsync({ id: book.id, book: bookData })
      } else {
        await createBook.mutateAsync(bookData)
      }
    }

    try {
      await saveFn()
      setHasUnsavedChanges(false)
      onSuccess()
    } catch (err) {
      setPendingError(err)
      if (isTransientApiError(err)) {
        setShowTryAgainDialog(true)
      } else {
        setError(err instanceof Error ? err.message : 'An error occurred')
      }
    }
  }

  const handleCancel = () => {
    if (hasUnsavedChanges) {
      if (window.confirm('You have unsaved changes. Are you sure you want to leave?')) {
        onCancel()
      }
    } else {
      onCancel()
    }
  }

  const branchOptions = branches
    ? branches.map((l) => ({
        value: l.id,
        label: l.branchName,
      }))
    : []

  const statusOptions = [
    { value: BookStatus.ACTIVE, label: 'Active' },
    { value: BookStatus.LOST, label: 'Lost' },
    { value: BookStatus.WITHDRAWN, label: 'Withdrawn' },
    { value: BookStatus.ON_ORDER, label: 'On Order' },
    { value: BookStatus.REQUESTED, label: 'Requested' },
  ]

  const isLoading = createBook.isPending || updateBook.isPending
  const isLookingUp = lookupLoc.isPending
  const isSuggesting = suggestLoc.isPending

  const isOperationPending = cloneBook.isPending || deleteBook.isPending || bookFromImage.isPending ||
    bookFromFirstPhoto.isPending || titleAuthorFromPhoto.isPending || bookFromTitleAuthor.isPending ||
    lookupGrokipediaQuick.isPending || lookupGrokipediaSlow.isPending || lookupFreeText.isPending || lookupGenres.isPending || isGeneratingLabel ||
    lookupYdl.isPending || lookupEmu.isPending || lookupAcla.isPending || lookupWcc.isPending || lookupMsu.isPending || lookupLoc.isPending

  return (
    <div className="bg-white rounded-lg shadow">
      {/* Header */}
      <div className="px-6 py-4 border-b border-gray-200">
        <h1 className="text-2xl font-bold text-gray-900">{title}</h1>

        {/* Operations Toolbar - visible for librarians when editing */}
        {isEditing && isLibrarian && (
          <div className="mt-3 flex flex-wrap gap-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleClone}
              isLoading={cloneBook.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiCopy />}
              data-test="book-operation-clone"
            >
              Clone
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleLookupLoc}
              isLoading={lookupLoc.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<LocIcon />}
              data-test="book-operation-lookup-loc"
            >
              Lookup LOC
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => handleGrokipediaLookup(false)}
              isLoading={lookupGrokipediaQuick.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<GrokipediaIcon />}
              data-test="book-operation-grokipedia-quick"
            >
              Quick Grokipedia lookup
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => handleGrokipediaLookup(true)}
              isLoading={lookupGrokipediaSlow.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<GrokipediaIcon />}
              data-test="book-operation-grokipedia-slow"
            >
              Slow Grokipedia lookup
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleFreeTextLookup}
              isLoading={lookupFreeText.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiBookOpen />}
              data-test="book-operation-free-text"
            >
              Find links to free online text
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleGenerateLabel}
              isLoading={isGeneratingLabel}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiFilePdf />}
              data-test="book-operation-generate-label"
            >
              Generate Label
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleBookFromFirstPhoto}
              isLoading={bookFromFirstPhoto.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiCamera />}
              data-test="book-operation-book-from-first-photo"
            >
              Title from First Photo
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleBookFromImage}
              isLoading={bookFromImage.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiCamera />}
              data-test="book-operation-book-from-all-photos"
            >
              Title from Images
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleTitleAuthorFromPhoto}
              isLoading={titleAuthorFromPhoto.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiCamera />}
              data-test="book-operation-title-author-from-photo"
            >
              Title & Author from First Photo
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleBookFromTitleAuthor}
              isLoading={bookFromTitleAuthor.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<AiIcon />}
              data-test="book-operation-book-from-title-author"
            >
              Title from Title & Author
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleGenreLookup}
              isLoading={lookupGenres.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<AiIcon />}
              data-test="book-operation-lookup-genres"
            >
              Lookup Genres
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleLookupYdl}
              isLoading={lookupYdl.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiHeadphones />}
              data-test="book-operation-lookup-ydl"
            >
              Lookup YDL Availability
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleLookupEmu}
              isLoading={lookupEmu.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiGraduationCap />}
              data-test="book-operation-lookup-emu"
            >
              Lookup EMU Availability
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleLookupAcla}
              isLoading={lookupAcla.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<AclaIcon />}
              data-test="book-operation-lookup-acla"
            >
              Lookup ACLA Availability
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleLookupWcc}
              isLoading={lookupWcc.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<WccIcon />}
              data-test="book-operation-lookup-wcc"
            >
              Lookup WCC Availability
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleLookupMsu}
              isLoading={lookupMsu.isPending}
              disabled={isOperationPending || isLoading}
              leftIcon={<MsuIcon />}
              data-test="book-operation-lookup-msu"
            >
              Lookup MSU Availability
            </Button>
            <Button
              type="button"
              variant="danger"
              size="sm"
              onClick={() => setShowDeleteConfirm(true)}
              disabled={isOperationPending || isLoading}
              leftIcon={<PiTrash />}
              data-test="book-operation-delete"
            >
              Delete
            </Button>
          </div>
        )}
      </div>

      {/* Form */}
      <form onSubmit={handleSubmit} className="px-6 py-6 space-y-4">
        {error && <ErrorMessage message={error} />}
        {successMessage && <SuccessMessage message={successMessage} />}

        <Select
          label="Item type"
          value={formData.itemType}
          onChange={(e) => handleFieldChange('itemType', e.target.value)}
          options={itemTypeOptions}
          helpText="Literature is the default. Use Music for a hymn or other piece. Score PDFs, images, and recordings go in Free text URLs. Other language titles go in Alternate titles. Lyrics and history go in Detailed description. Related pieces go in Related works."
          data-test="book-item-type"
        />

        <Input
          label="Language"
          value={formData.language}
          onChange={(e) => handleFieldChange('language', e.target.value)}
          helpText="Free-form. Several languages are separated by commas, for example Latin, English."
          data-test="book-language"
        />

        <Input
          label="Title"
          value={formData.title}
          onChange={(e) => handleFieldChange('title', e.target.value)}
          required
          data-test="book-title"
        />

        <Textarea
          label="Alternate titles"
          value={formData.alternateTitles}
          onChange={(e) => handleFieldChange('alternateTitles', e.target.value)}
          rows={3}
          placeholder={'On Loving God\nDe diligendo Deo'}
          helpText="Other titles of this same work, one per line (original language, another English title, a cover or spine title). Search, checkout, and online lookups try every line."
          data-test="book-alternate-titles"
        />

        <Textarea
          label="Additional authors"
          value={formData.additionalAuthors}
          onChange={(e) => handleFieldChange('additionalAuthors', e.target.value)}
          rows={2}
          placeholder={'Thomas Aquinas\nAnonymous'}
          helpText="Other names for this work, one per line. The Author field stays the representative name and is not replaced by this list."
          data-test="book-additional-authors"
        />

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="flex items-end gap-2">
            <div className="flex-1">
              <AuthorCombobox
                value={formData.authorId}
                onChange={(value) => handleFieldChange('authorId', value)}
                required={formData.itemType !== ItemType.MUSIC}
                data-test="book-author"
              />
            </div>
            {formData.authorId && (
              <IconButton
                to={`/authors/${formData.authorId}`}
                icon={<AuthorIcon />}
                label="See Author"
                tone="info"
                className="mb-0.5"
                data-test="book-see-author"
              />
            )}
          </div>

          <Select
            label="Branch"
            value={formData.branchId}
            onChange={(e) => handleFieldChange('branchId', e.target.value)}
            options={[{ value: '', label: 'Select Branch' }, ...branchOptions]}
            required
            isLoading={branchesLoading}
            data-test="book-branch"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <Input
            label="Publication Year"
            type="number"
            value={formData.publicationYear}
            onChange={(e) => handleFieldChange('publicationYear', e.target.value)}
            data-test="book-year"
          />

          <Input
            label="Publisher"
            value={formData.publisher}
            onChange={(e) => handleFieldChange('publisher', e.target.value)}
            data-test="book-publisher"
          />
        </div>

        <EcclesiasticalApprovalsEditor
          rows={ecclesiasticalApprovals}
          onChange={(rows) => {
            setEcclesiasticalApprovals(rows)
            setHasUnsavedChanges(true)
          }}
        />

        <Select
          label="Main Character"
          value={formData.mainCharacterSex}
          onChange={(e) => handleFieldChange('mainCharacterSex', e.target.value)}
          options={mainCharacterOptions}
          helpText="Leave blank when the main character is unknown, mixed, or the book has more than one story."
          data-test="book-main-character"
        />

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <Select
            label="Binding"
            value={formData.binding}
            onChange={(e) => handleFieldChange('binding', e.target.value)}
            options={bindingOptions}
            data-test="book-binding"
          />
          <Select
            label="Reading Difficulty"
            value={formData.readingDifficulty}
            onChange={(e) => handleFieldChange('readingDifficulty', e.target.value)}
            options={readingDifficultyOptions}
            data-test="book-reading-difficulty"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <Input
            label="Desire to Purchase"
            type="number"
            min={0}
            max={10}
            step={1}
            value={formData.desireToPurchase ?? ''}
            onChange={(e) => {
              const value = e.target.value === '' ? null : Math.max(0, Math.min(10, parseInt(e.target.value, 10)))
              setFormData({ ...formData, desireToPurchase: Number.isNaN(value as number) ? null : value })
              setHasUnsavedChanges(true)
            }}
            helpText={formData.desireToPurchase == null ? 'Not set' : `${formData.desireToPurchase} — ${desireLabels[formData.desireToPurchase]}`}
            data-test="book-desire-to-purchase"
          />
        </div>

        <Textarea
          label={FIRST_LINE_LABEL}
          tooltip={FIRST_LINE_TOOLTIP}
          value={formData.incipit}
          onChange={(e) => handleFieldChange('incipit', e.target.value)}
          rows={2}
          data-test="book-first-line"
        />

        <Input
          label={FIRST_LINE_LOCATION_LABEL}
          tooltip={FIRST_LINE_LOCATION_TOOLTIP}
          value={formData.firstLineLocation}
          onChange={(e) => handleFieldChange('firstLineLocation', e.target.value)}
          data-test="book-first-line-location"
        />

        <Textarea
          label={LAST_LINE_LABEL}
          tooltip={LAST_LINE_TOOLTIP}
          value={formData.explicit}
          onChange={(e) => handleFieldChange('explicit', e.target.value)}
          rows={2}
          data-test="book-last-line"
        />

        <Textarea
          label="Plot Summary"
          value={formData.plotSummary}
          onChange={(e) => handleFieldChange('plotSummary', e.target.value)}
          rows={3}
          data-test="book-plot-summary"
        />

        <Textarea
          label="Related Works"
          value={formData.relatedWorks}
          onChange={(e) => handleFieldChange('relatedWorks', e.target.value)}
          rows={2}
          data-test="book-related-works"
        />

        <Input
          label="Related Feast Day"
          value={formData.relatedFeastDay}
          onChange={(e) => handleFieldChange('relatedFeastDay', e.target.value)}
          placeholder="August 11"
          helpText="Store the earliest month and day, and leave the explanation empty when the feast has only one date."
          data-test="book-related-feast-day"
        />

        <Textarea
          label="Related Feast Day Explanation"
          value={formData.relatedFeastDayExplanation}
          onChange={(e) => handleFieldChange('relatedFeastDayExplanation', e.target.value)}
          rows={2}
          data-test="book-related-feast-day-explanation"
        />

        <Textarea
          label="Detailed Description"
          value={formData.detailedDescription}
          onChange={(e) => handleFieldChange('detailedDescription', e.target.value)}
          rows={4}
          data-test="book-detailed-description"
        />

        {(formData.itemType === ItemType.MUSIC || MUSIC_TEXT_FIELDS.some((field) => formData[field.key].trim())) && (
          <div className="space-y-4 rounded-md border border-gray-200 p-4" data-test="book-music-fields">
            <h2 className="text-sm font-semibold text-gray-700">Music</h2>
            {MUSIC_TEXT_FIELDS.map((field) => (
              <Textarea
                key={field.key}
                label={field.label}
                value={formData[field.key]}
                onChange={(e) => handleFieldChange(field.key, e.target.value)}
                rows={2}
                helpText={field.help}
                data-test={field.test}
              />
            ))}
          </div>
        )}

        <div className="flex flex-wrap items-end gap-2">
          <div className="flex-1 min-w-[12rem]">
            <Input
              label="Grokipedia URL"
              value={formData.grokipediaUrl}
              onChange={(e) => handleFieldChange('grokipediaUrl', e.target.value)}
              placeholder="https://grokipedia.example.com/book/123"
              data-test="book-grokipedia-url"
            />
          </div>
          {isEditing && isLibrarian && (
            <>
              <Button
                type="button"
                variant="outline"
                size="md"
                onClick={() => handleGrokipediaLookup(false)}
                isLoading={lookupGrokipediaQuick.isPending}
                disabled={isOperationPending || isLoading}
                leftIcon={<GrokipediaIcon />}
                data-test="book-field-lookup-grokipedia-quick"
                className="mb-0"
              >
                Quick lookup
              </Button>
              <Button
                type="button"
                variant="outline"
                size="md"
                onClick={() => handleGrokipediaLookup(true)}
                isLoading={lookupGrokipediaSlow.isPending}
                disabled={isOperationPending || isLoading}
                leftIcon={<GrokipediaIcon />}
                data-test="book-field-lookup-grokipedia-slow"
                className="mb-0"
              >
                Slow lookup
              </Button>
            </>
          )}
        </div>
        <RejectedUrlList
          title="Rejected Grokipedia pages"
          testId="book-invalid-grokipedia"
          rows={invalidGrokipediaUrls}
          onChange={(rows) => {
            setInvalidGrokipediaUrls(rows)
            rememberRejection()
          }}
          liveValue={formData.grokipediaUrl}
          onMove={moveGrokipediaToRejected}
        />

        <div>
          <div className="flex items-end gap-2">
            <div className="flex-1">
              <Input
                label="Free Text URLs"
                value={formData.freeTextUrl}
                onChange={(e) => handleFieldChange('freeTextUrl', e.target.value)}
                placeholder="https://gutenberg.org/123 https://archive.org/456"
                data-test="book-free-text-url"
              />
            </div>
            {isEditing && isLibrarian && (
              <Button
                type="button"
                variant="outline"
                size="md"
                onClick={handleFreeTextLookup}
                isLoading={lookupFreeText.isPending}
                disabled={isOperationPending || isLoading}
                leftIcon={<PiBookOpen />}
                data-test="book-field-lookup-free-text"
                className="mb-0"
              >
                Find Free Text URL
              </Button>
            )}
          </div>
          <p className="text-xs text-gray-500 mt-1">Space-separated list of URLs where free online text can be found</p>
          <p className="text-xs text-gray-500 mt-1" data-test="book-free-text-last-searched">
            Last searched: {book?.freeTextLastSearched ? formatDateTime(book.freeTextLastSearched) : 'never'}
          </p>
          <div className="mt-2 flex flex-wrap items-end gap-2">
            <label className="flex-1 min-w-[12rem] text-sm text-gray-700">
              Reason
              <input
                value={freeTextRejectReason}
                onChange={(event) => setFreeTextRejectReason(event.target.value)}
                className="mt-1 block w-full px-3 py-2 border border-gray-300 rounded-md shadow-sm min-h-[44px]"
                data-test="book-invalid-free-text-move-reason"
              />
            </label>
            <Button
              type="button"
              variant="outline"
              size="md"
              disabled={!freeTextRejectReason.trim() || httpUrls(formData.freeTextUrl).length === 0}
              onClick={() => {
                moveFreeTextToRejected(freeTextRejectReason)
                setFreeTextRejectReason('')
              }}
              data-test="book-invalid-free-text-move"
            >
              Move to rejected
            </Button>
          </div>
          <div className="mt-2 space-y-2">
            <RejectedUrlList
              title="Rejected free text"
              testId="book-invalid-free-text"
              rows={invalidFreeTextUrls}
              onChange={(rows) => {
                setInvalidFreeTextUrls(rows)
                rememberRejection()
              }}
              liveValue={formData.freeTextUrl}
              liveKind="text"
            />
            <RejectedUrlList
              title="Rejected free audio"
              testId="book-invalid-free-audio"
              rows={invalidFreeAudioUrls}
              onChange={(rows) => {
                setInvalidFreeAudioUrls(rows)
                rememberRejection()
              }}
              liveValue={formData.freeTextUrl}
              liveKind="audio"
            />
          </div>
        </div>

        <div className="flex items-center gap-2">
          <input
            type="checkbox"
            id="electronicResource"
            checked={formData.electronicResource}
            onChange={(e) => {
              setFormData({ ...formData, electronicResource: e.target.checked })
              setHasUnsavedChanges(true)
            }}
            className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
            data-test="book-electronic-resource"
          />
          <label htmlFor="electronicResource" className="text-sm font-medium text-gray-700">
            Electronic Resource
          </label>
        </div>

        <RejectedHoldingsList
          rows={invalidHoldings}
          onChange={(rows) => {
            setInvalidHoldings(rows)
            rememberRejection()
          }}
        />

        <div>
          <div className="flex items-center justify-between mb-2">
            <p className="text-sm font-medium text-gray-700">YDL Availability</p>
            <div className="flex items-center gap-3">
              {formData.title && (
                <a
                  href={ydlCatalogSearchUrl(formData.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-primary-600 hover:text-primary-800 underline text-sm"
                  data-test="book-form-ydl-check-link"
                >
                  Go to YDL
                </a>
              )}
              {isEditing && isLibrarian && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleLookupYdl}
                  isLoading={lookupYdl.isPending}
                  disabled={isOperationPending || isLoading}
                  leftIcon={<PiHeadphones />}
                  data-test="book-field-lookup-ydl"
                >
                  {book?.ydlLastChecked ? 'Retry YDL Lookup' : 'Lookup YDL Availability'}
                </Button>
              )}
              <RejectCatalogMatchesButton
                testId="book-reject-ydl-matches"
                matches={catalogMatches.YDL}
                onReject={(reason) => rejectLibraryMatches('YDL', reason)}
              />
            </div>
          </div>
          <div className="flex flex-wrap gap-4">
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="ydlAudioAvailable"
                checked={formData.ydlAudioAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, ydlAudioAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-ydl-audio-available"
              />
              <label htmlFor="ydlAudioAvailable" className="text-sm text-gray-700">
                Audio Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="ydlPaperAvailable"
                checked={formData.ydlPaperAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, ydlPaperAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-ydl-paper-available"
              />
              <label htmlFor="ydlPaperAvailable" className="text-sm text-gray-700">
                Paper Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="ydlEbookAvailable"
                checked={formData.ydlEbookAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, ydlEbookAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-ydl-ebook-available"
              />
              <label htmlFor="ydlEbookAvailable" className="text-sm text-gray-700">
                Ebook
              </label>
            </div>
          </div>
          {book?.ydlLookupError && (
            <p className="text-xs text-red-600 mt-1" data-test="book-ydl-lookup-error">
              {book.ydlLookupError}
            </p>
          )}
        </div>

        <div>
          <div className="flex items-center justify-between mb-2">
            <p className="text-sm font-medium text-gray-700">EMU Availability</p>
            <div className="flex items-center gap-3">
              {formData.title && (
                <a
                  href={emuCatalogSearchUrl(formData.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-primary-600 hover:text-primary-800 underline text-sm"
                  data-test="book-form-emu-check-link"
                >
                  Go to EMU
                </a>
              )}
              {isEditing && isLibrarian && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleLookupEmu}
                  isLoading={lookupEmu.isPending}
                  disabled={isOperationPending || isLoading}
                  leftIcon={<PiGraduationCap />}
                  data-test="book-field-lookup-emu"
                >
                  {book?.emuLastChecked ? 'Retry EMU Lookup' : 'Lookup EMU Availability'}
                </Button>
              )}
              <RejectCatalogMatchesButton
                testId="book-reject-emu-matches"
                matches={catalogMatches.EMU}
                onReject={(reason) => rejectLibraryMatches('EMU', reason)}
              />
            </div>
          </div>
          <div className="flex flex-wrap gap-4">
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="emuAudioAvailable"
                checked={formData.emuAudioAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, emuAudioAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-emu-audio-available"
              />
              <label htmlFor="emuAudioAvailable" className="text-sm text-gray-700">
                Audio Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="emuPaperAvailable"
                checked={formData.emuPaperAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, emuPaperAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-emu-paper-available"
              />
              <label htmlFor="emuPaperAvailable" className="text-sm text-gray-700">
                Paper Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="emuEbookAvailable"
                checked={formData.emuEbookAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, emuEbookAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-emu-ebook-available"
              />
              <label htmlFor="emuEbookAvailable" className="text-sm text-gray-700">
                Ebook
              </label>
            </div>
          </div>
          {book?.emuLookupError && (
            <p className="text-xs text-red-600 mt-1" data-test="book-emu-lookup-error">
              {book.emuLookupError}
            </p>
          )}
        </div>

        <div>
          <div className="flex items-center justify-between mb-2">
            <p className="text-sm font-medium text-gray-700">ACLA Availability</p>
            <div className="flex items-center gap-3">
              {formData.title && (
                <a
                  href={aclaCatalogSearchUrl(formData.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-primary-600 hover:text-primary-800 underline text-sm"
                  data-test="book-form-acla-check-link"
                >
                  Go to ACLA
                </a>
              )}
              {isEditing && isLibrarian && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleLookupAcla}
                  isLoading={lookupAcla.isPending}
                  disabled={isOperationPending || isLoading}
                  leftIcon={<AclaIcon />}
                  data-test="book-field-lookup-acla"
                >
                  {book?.aclaLastChecked ? 'Retry ACLA Lookup' : 'Lookup ACLA Availability'}
                </Button>
              )}
              <RejectCatalogMatchesButton
                testId="book-reject-acla-matches"
                matches={catalogMatches.ACLA}
                onReject={(reason) => rejectLibraryMatches('ACLA', reason)}
              />
            </div>
          </div>
          <div className="flex flex-wrap gap-4">
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="aclaAudioAvailable"
                checked={formData.aclaAudioAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, aclaAudioAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-acla-audio-available"
              />
              <label htmlFor="aclaAudioAvailable" className="text-sm text-gray-700">
                Audio Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="aclaPaperAvailable"
                checked={formData.aclaPaperAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, aclaPaperAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-acla-paper-available"
              />
              <label htmlFor="aclaPaperAvailable" className="text-sm text-gray-700">
                Paper Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="aclaEbookAvailable"
                checked={formData.aclaEbookAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, aclaEbookAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-acla-ebook-available"
              />
              <label htmlFor="aclaEbookAvailable" className="text-sm text-gray-700">
                Ebook
              </label>
            </div>
          </div>
          {book?.aclaLookupError && (
            <p className="text-xs text-red-600 mt-1" data-test="book-acla-lookup-error">
              {book.aclaLookupError}
            </p>
          )}
        </div>

        <div>
          <div className="flex items-center justify-between mb-2">
            <p className="text-sm font-medium text-gray-700">WCC Availability</p>
            <div className="flex items-center gap-3">
              {formData.title && (
                <a
                  href={wccCatalogSearchUrl(formData.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-primary-600 hover:text-primary-800 underline text-sm"
                  data-test="book-form-wcc-check-link"
                >
                  Go to WCC
                </a>
              )}
              {isEditing && isLibrarian && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleLookupWcc}
                  isLoading={lookupWcc.isPending}
                  disabled={isOperationPending || isLoading}
                  leftIcon={<WccIcon />}
                  data-test="book-field-lookup-wcc"
                >
                  {book?.wccLastChecked ? 'Retry WCC Lookup' : 'Lookup WCC Availability'}
                </Button>
              )}
              <RejectCatalogMatchesButton
                testId="book-reject-wcc-matches"
                matches={catalogMatches.WCC}
                onReject={(reason) => rejectLibraryMatches('WCC', reason)}
              />
            </div>
          </div>
          <div className="flex flex-wrap gap-4">
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="wccAudioAvailable"
                checked={formData.wccAudioAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, wccAudioAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-wcc-audio-available"
              />
              <label htmlFor="wccAudioAvailable" className="text-sm text-gray-700">
                Audio Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="wccPaperAvailable"
                checked={formData.wccPaperAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, wccPaperAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-wcc-paper-available"
              />
              <label htmlFor="wccPaperAvailable" className="text-sm text-gray-700">
                Paper Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="wccEbookAvailable"
                checked={formData.wccEbookAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, wccEbookAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-wcc-ebook-available"
              />
              <label htmlFor="wccEbookAvailable" className="text-sm text-gray-700">
                Ebook
              </label>
            </div>
          </div>
          {book?.wccLookupError && (
            <p className="text-xs text-red-600 mt-1" data-test="book-wcc-lookup-error">
              {book.wccLookupError}
            </p>
          )}
        </div>
        <div>
          <div className="flex items-center justify-between mb-2">
            <p className="text-sm font-medium text-gray-700">MSU Availability</p>
            <div className="flex items-center gap-3">
              {formData.title && (
                <a
                  href={msuCatalogSearchUrl(formData.title)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-primary-600 hover:text-primary-800 underline text-sm"
                  data-test="book-form-msu-check-link"
                >
                  Go to MSU
                </a>
              )}
              {isEditing && isLibrarian && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleLookupMsu}
                  isLoading={lookupMsu.isPending}
                  disabled={isOperationPending || isLoading}
                  leftIcon={<MsuIcon />}
                  data-test="book-field-lookup-msu"
                >
                  {book?.msuLastChecked ? 'Retry MSU Lookup' : 'Lookup MSU Availability'}
                </Button>
              )}
              <RejectCatalogMatchesButton
                testId="book-reject-msu-matches"
                matches={catalogMatches.MSU}
                onReject={(reason) => rejectLibraryMatches('MSU', reason)}
              />
            </div>
          </div>
          <div className="flex flex-wrap gap-4">
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="msuAudioAvailable"
                checked={formData.msuAudioAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, msuAudioAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-msu-audio-available"
              />
              <label htmlFor="msuAudioAvailable" className="text-sm text-gray-700">
                Audio Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="msuPaperAvailable"
                checked={formData.msuPaperAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, msuPaperAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-msu-paper-available"
              />
              <label htmlFor="msuPaperAvailable" className="text-sm text-gray-700">
                Paper Book
              </label>
            </div>
            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="msuEbookAvailable"
                checked={formData.msuEbookAvailable}
                onChange={(e) => {
                  setFormData({ ...formData, msuEbookAvailable: e.target.checked })
                  setHasUnsavedChanges(true)
                }}
                className="h-4 w-4 rounded border-gray-300 text-primary-600 focus:ring-primary-500"
                data-test="book-msu-ebook-available"
              />
              <label htmlFor="msuEbookAvailable" className="text-sm text-gray-700">
                Ebook
              </label>
            </div>
          </div>
          {book?.msuLookupError && (
            <p className="text-xs text-red-600 mt-1" data-test="book-msu-lookup-error">
              {book.msuLookupError}
            </p>
          )}
        </div>

        <div>
          <div className="flex items-center justify-between gap-2 mb-2">
            <span className="text-sm font-medium text-gray-700">Genres</span>
            {isEditing && isLibrarian && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleGenreLookup}
                isLoading={lookupGenres.isPending}
                disabled={isOperationPending || isLoading}
                leftIcon={<AiIcon />}
                data-test="book-field-lookup-genres"
              >
                Lookup Genres
              </Button>
            )}
          </div>
          <GenreChips
            selected={formData.tagsList}
            onToggle={handleToggleGenre}
            dataTest="book-tags"
            chipDataTestPrefix="book-tag"
          />
        </div>

        <div className="space-y-4">
          <div className="flex items-end gap-2">
            <div className="flex-1">
              <Input
                label="LOC Call Number"
                value={formData.locNumber}
                onChange={(e) => handleFieldChange('locNumber', e.target.value)}
                data-test="book-loc"
              />
            </div>
            <Button
              type="button"
              variant="secondary"
              size="md"
              onClick={handleSuggestLoc}
              isLoading={isSuggesting}
              disabled={isLoading || isSuggesting || isLookingUp}
              leftIcon={<AiIcon />}
              data-test="suggest-loc-button"
              className="mb-0"
            >
              AI Suggest
            </Button>
            {isEditing && (
              <Button
                type="button"
                variant="outline"
                size="md"
                onClick={handleLookupLoc}
                isLoading={isLookingUp}
                disabled={isLoading || isLookingUp || isSuggesting}
                leftIcon={<LocIcon />}
                data-test="lookup-loc-button"
                className="mb-0"
              >
                Lookup
              </Button>
            )}
          </div>

          <Select
            label="Status"
            value={formData.status}
            onChange={(e) => handleFieldChange('status', e.target.value)}
            options={statusOptions}
            required
            data-test="book-status"
          />

          <Textarea
            label="Status Reason"
            value={formData.statusReason}
            onChange={(e) => handleFieldChange('statusReason', e.target.value)}
            rows={2}
            placeholder="Optional reason for status (e.g., why the title is withdrawn)"
            data-test="book-status-reason"
          />

          <Input
            label="Date Added to Library"
            type="datetime-local"
            value={formData.dateAddedToLibrary}
            onChange={(e) => handleFieldChange('dateAddedToLibrary', e.target.value)}
            data-test="book-date-added"
          />

          {isEditing && book && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div data-test="book-form-last-modified">
                <p className="text-sm font-medium text-gray-500">Last Modified</p>
                <p className="text-gray-900">
                  {book.lastModified ? parseISODateSafe(book.lastModified).toLocaleDateString() : 'N/A'}
                </p>
              </div>
              <div data-test="book-form-loan-count">
                <p className="text-sm font-medium text-gray-500">Active Loans</p>
                <p className="text-gray-900">{book.loanCount ?? 0}</p>
              </div>
            </div>
          )}
        </div>
      </form>

      {/* Footer */}
      <div className="px-6 py-4 bg-gray-50 border-t rounded-b-lg">
        <div className="flex justify-end gap-3">
          <Button
            variant="ghost"
            onClick={handleCancel}
            disabled={isLoading}
            data-test="book-form-cancel"
          >
            Cancel
          </Button>
          <Button
            variant="primary"
            onClick={handleSubmit}
            isLoading={isLoading}
            data-test="book-form-submit"
          >
            {isEditing ? 'Update' : 'Create'}
          </Button>
        </div>
      </div>

      {/* Operation Modals */}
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

      <TryAgainDialog
        isOpen={showTryAgainDialog}
        onClose={() => {
          setShowTryAgainDialog(false)
          setPendingError(null)
          setIsRetrying(false)
        }}
        onTryAgain={async () => {
          let feast
          try {
            feast = feastFields(formData.relatedFeastDay, formData.relatedFeastDayExplanation)
          } catch (err) {
            setError(err instanceof Error ? err.message : 'Enter a month and day, such as August 11.')
            setShowTryAgainDialog(false)
            setIsRetrying(false)
            return
          }
          const approvals = approvalsForSave(ecclesiasticalApprovals)
          if (approvals.error) {
            setError(approvals.error)
            setShowTryAgainDialog(false)
            setIsRetrying(false)
            return
          }
          setIsRetrying(true)
          try {
            if (pendingError) {
              // Re-execute the save with current form data
              const bookData = {
                title: formData.title,
                alternateTitles: linesToTitles(formData.alternateTitles),
                publicationYear: formData.publicationYear ? parseInt(formData.publicationYear) : undefined,
                publisher: formData.publisher || undefined,
                incipit: formData.incipit || undefined,
                firstLineLocation: formData.firstLineLocation || undefined,
                explicit: formData.explicit || undefined,
                plotSummary: formData.plotSummary || undefined,
                relatedWorks: formData.relatedWorks || undefined,
                ...feast,
                detailedDescription: formData.detailedDescription || undefined,
                grokipediaUrl: formData.grokipediaUrl || undefined,
                freeTextUrl: formData.freeTextUrl || undefined,
                ...rejectedLists,
                status: formData.status as BookDto['status'],
                statusReason: formData.statusReason || undefined,
                locNumber: formData.locNumber || undefined,
                electronicResource: formData.electronicResource,
                ydlAudioAvailable: formData.ydlAudioAvailable,
                ydlPaperAvailable: formData.ydlPaperAvailable,
                ydlEbookAvailable: formData.ydlEbookAvailable,
                emuAudioAvailable: formData.emuAudioAvailable,
                emuPaperAvailable: formData.emuPaperAvailable,
                emuEbookAvailable: formData.emuEbookAvailable,
                aclaAudioAvailable: formData.aclaAudioAvailable,
                aclaPaperAvailable: formData.aclaPaperAvailable,
                aclaEbookAvailable: formData.aclaEbookAvailable,
                wccAudioAvailable: formData.wccAudioAvailable,
                wccPaperAvailable: formData.wccPaperAvailable,
                wccEbookAvailable: formData.wccEbookAvailable,
                msuAudioAvailable: formData.msuAudioAvailable,
                msuPaperAvailable: formData.msuPaperAvailable,
                msuEbookAvailable: formData.msuEbookAvailable,
                readingDifficulty: formData.readingDifficulty,
                binding: formData.binding,
                mainCharacterSex: formData.mainCharacterSex || undefined,
                desireToPurchase: formData.desireToPurchase,
                ecclesiasticalApprovals: approvals.rows,
                ...musicPayload(formData),
                authorId: authorIdForSave(formData.authorId),
                libraryId: parseInt(formData.branchId),
                tagsList: standardGenresFrom(formData.tagsList),
                dateAddedToLibrary: formData.dateAddedToLibrary || undefined,
              }

              if (isEditing) {
                await updateBook.mutateAsync({ id: book.id, book: bookData })
              } else {
                await createBook.mutateAsync(bookData)
              }
            }
            setHasUnsavedChanges(false)
            onSuccess()
          } finally {
            setIsRetrying(false)
          }
        }}
        error={pendingError}
        title={isEditing ? 'Update failed' : 'Create failed'}
        isRetrying={isRetrying}
        data-test="book-try-again-dialog"
      />

      <GrokipediaLookupResultsModal
        isOpen={showGrokipediaResults}
        onClose={() => setShowGrokipediaResults(false)}
        results={grokipediaResults}
        entityType="book"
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

      {/* Photos Section - only show when editing */}
      {isEditing && book && (
        <div className="mt-8">
          <PhotoSection
            entityType="book"
            entityId={book.id}
            entityName={book.title}
          />
        </div>
      )}
    </div>
  )
}
