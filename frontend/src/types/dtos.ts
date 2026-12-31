// (c) Copyright 2025 by Muczynski
import type {
  BookCoverType,
  BookStatus,
  EcclesiasticalApprovalType,
  ItemType,
  MainCharacterSex,
  ReadingDifficulty,
} from './enums'

// API Error Response
export interface ErrorResponse {
  error: string
  message: string
  timestamp: string
  entityType?: string
  entityName?: string
  existingEntityId?: number
}

// Library Card Design Type — open string; backend is the source of truth
export type LibraryCardDesign = string

export interface LibraryCardDesignDto {
  name: string
  displayName: string
  description: string
  imageUrl: string
}

// Common
export interface IdDto {
  id: number
}

export interface SummaryDto {
  id: number
  lastModified: string
}

// Library DTOs
export interface BranchDto {
  id: number
  branchName: string
  librarySystemName: string
}

export interface BranchStatisticsDto {
  branchId: number
  branchName: string
  bookCount: number
  activeLoansCount: number
}

// Author DTOs
export type PublicLibrary = 'YDL' | 'EMU' | 'ACLA' | 'WCC' | 'MSU'

/** A URL that was checked and rejected. Date and by are filled in on save. */
export interface RejectedUrl {
  url: string
  reason?: string
  date?: string
  by?: string
}

/** A catalog record that was checked and rejected for one public library. */
export interface RejectedHolding {
  library: PublicLibrary
  recordKey: string
  url?: string
  reason?: string
  date?: string
  by?: string
}

/** A catalog record that set availability flags on the last lookup. */
export interface CatalogMatchRef {
  recordKey: string
  url?: string
}

export interface AuthorDto {
  id: number
  name: string
  /** Other catalog forms of this person, such as a pen name or a Latin name. */
  alternateNames?: string[]
  dateOfBirth?: string
  dateOfDeath?: string
  religiousAffiliation?: string
  birthCountry?: string
  nationality?: string
  briefBiography?: string
  grokipediaUrl?: string
  invalidGrokipediaUrls?: RejectedUrl[]
  firstPhotoId?: number
  firstPhotoChecksum?: string
  bookCount?: number
  lastModified: string
  books?: BookDto[]
}

export interface AuthorSummaryDto {
  id: number
  lastModified: string
  name?: string
}

/** Per-author YDL/EMU/ACLA/WCC holdings rolled up from that author's books. */
export interface AuthorAvailabilityDto {
  authorId: number
  hasYdlBook?: boolean
  hasYdlEbook?: boolean
  hasYdlAudio?: boolean
  hasEmuBook?: boolean
  hasEmuEbook?: boolean
  hasEmuAudio?: boolean
  hasAclaBook?: boolean
  hasAclaEbook?: boolean
  hasAclaAudio?: boolean
  hasWccBook?: boolean
  hasWccEbook?: boolean
  hasWccAudio?: boolean
  hasMsuBook?: boolean
  hasMsuEbook?: boolean
  hasMsuAudio?: boolean
}

export interface AuthorEnrichmentResultDto {
  authorId: number
  name: string
  success: boolean
  skipped: boolean
  filledFields: string[]
  errorMessage?: string
  updatedAuthor?: AuthorDto
}

/**
 * One imprimi potest, nihil obstat, imprimatur, concordat, or permissu superiorum.
 * `date` is `YYYY` or `YYYY-MM-DD` when the page gives one.
 */
export interface EcclesiasticalApproval {
  type: EcclesiasticalApprovalType
  authorityName?: string
  authorityTitle?: string
  jurisdiction?: string
  date?: string
  editionNote?: string
}

// Book DTOs
export interface BookDto {
  id: number
  title: string
  /** music, literature, or art. Absent on a legacy row means literature. */
  itemType?: ItemType
  /** Free-form language. Blank or absent means unset. */
  language?: string
  alternateTitles?: string[]
  additionalAuthors?: string[]
  liturgicalSeason?: string[]
  feastDay?: string[]
  massPart?: string[]
  chantModeMeter?: string[]
  metricalIndex?: string[]
  tuneCopyrightStatus?: string[]
  lyricsCopyrightStatus?: string[]
  scoreFormatsAndNotation?: string[]
  satb?: string[]
  /** Ecclesiastical permissions printed in this title. Empty when none are recorded. */
  ecclesiasticalApprovals?: EcclesiasticalApproval[]
  publicationYear?: number
  publisher?: string
  plotSummary?: string
  /** Incipit. First sentence of the first chapter. Spelling, capitalization, and punctuation are kept. */
  incipit?: string
  /** Where the incipit was taken from when it is not the opening of Chapter 1. */
  firstLineLocation?: string
  /** Explicit. Last line of the last chapter. Spelling, capitalization, and punctuation are kept. */
  explicit?: string
  relatedWorks?: string
  /** Yearless month and day, `--MM-DD` (for example `--08-11`). Absent when unset. */
  relatedFeastDay?: string
  /** Why more than one feast date exists. Empty when the feast has only one date. */
  relatedFeastDayExplanation?: string
  /** Male or female main character. Absent when unknown, mixed, or not one story. */
  mainCharacterSex?: MainCharacterSex | null
  detailedDescription?: string
  grokipediaUrl?: string
  invalidGrokipediaUrls?: RejectedUrl[]
  freeTextUrl?: string
  invalidFreeTextUrls?: RejectedUrl[]
  invalidFreeAudioUrls?: RejectedUrl[]
  invalidHoldings?: RejectedHolding[]
  /** When a free-text search last finished. Absent means never searched. */
  freeTextLastSearched?: string
  dateAddedToLibrary?: string
  status: BookStatus
  statusReason?: string
  locNumber?: string
  electronicResource?: boolean
  libraryId?: number
  library?: string
  authorId?: number
  author?: string
  authorGrokipediaUrl?: string
  firstPhotoId?: number
  firstPhotoChecksum?: string
  loanCount?: number
  lastModified: string
  tagsList?: string[]
  ydlAudioAvailable?: boolean
  ydlPaperAvailable?: boolean
  ydlEbookAvailable?: boolean
  ydlLastChecked?: string
  ydlLookupError?: string
  emuAudioAvailable?: boolean
  emuPaperAvailable?: boolean
  emuEbookAvailable?: boolean
  emuLastChecked?: string
  emuLookupError?: string
  aclaAudioAvailable?: boolean
  aclaPaperAvailable?: boolean
  aclaEbookAvailable?: boolean
  aclaLastChecked?: string
  aclaLookupError?: string
  wccAudioAvailable?: boolean
  wccPaperAvailable?: boolean
  wccEbookAvailable?: boolean
  wccLastChecked?: string
  wccLookupError?: string
  msuAudioAvailable?: boolean
  msuPaperAvailable?: boolean
  msuEbookAvailable?: boolean
  msuLastChecked?: string
  msuLookupError?: string
  readingDifficulty?: ReadingDifficulty
  binding?: BookCoverType
  desireToPurchase?: number | null
}

export interface BookSummaryDto {
  id: number
  lastModified: string
  dateAddedToLibrary?: string
}

export interface BookPriceDto {
  id: number
  bookId: number
  bookTitle?: string
  author?: string
  /** Names used in the title preview when the author is blank. */
  additionalAuthors?: string[]
  itemType?: ItemType
  /** True when the priced title is an electronic resource. */
  electronicResource?: boolean
  massPart?: string[]
  liturgicalSeason?: string[]
  sellerId?: number | null
  sellerName?: string | null
  cover: BookCoverType
  priceDollars?: number | null
  shippingDollars?: number | null
  totalDollars?: number | null
  condition?: string
  lookedUpAt?: string
  detailsUrl?: string
  lookupError?: string
  lastModified?: string
}

export type AdditionalShippingSource = 'PARSED' | 'LIBRARIAN' | 'FREE' | 'UNKNOWN'

export interface SellerReparseResult {
  examined: number
  updated: number
  unchanged: number
  keptLibrarian: number
}

export interface AbeSellerDto {
  id: number
  vendorId: number
  name?: string | null
  city?: string | null
  region?: string | null
  country?: string | null
  starRating?: number | null
  storefrontUrl?: string | null
  shipRatesUrl?: string | null
  sampleStandardShipping?: number | null
  samplePriorityShipping?: number | null
  shippingTerms?: string | null
  additionalShippingDollars?: number | null
  additionalShippingSource: AdditionalShippingSource
  listingCount: number
  lookedUpAt?: string | null
  ratesLookedUpAt?: string | null
  lastModified?: string | null
}

export interface BookListingDto {
  id: number
  bookId: number
  catalogTitle?: string | null
  listingTitle?: string | null
  sellerId: number
  vendorId?: number | null
  sellerName?: string | null
  storefrontUrl?: string | null
  shipRatesUrl?: string | null
  priceDollars?: number | null
  shippingDollars?: number | null
  priorityShippingDollars?: number | null
  additionalShippingDollars?: number | null
  additionalShippingSource?: AdditionalShippingSource | null
  condition?: string | null
  binding?: BookCoverType | null
  isbn13?: string | null
  quantity?: number | null
  detailsUrl?: string | null
  lookedUpAt?: string | null
}

export interface BookPriceLookupResultDto {
  bookId: number
  bookTitle?: string
  success: boolean
  rateLimited?: boolean
  cancelled?: boolean
  hardcover?: BookPriceDto
  softcover?: BookPriceDto
  libraryBinding?: BookPriceDto
  errorMessage?: string
}

// Photo DTOs
export interface PhotoDto {
  id: number
  checksum: string
  displayOrder: number
  rotation: number
  bookId?: number
  authorId?: number
  dateTaken?: string
}

// User DTOs
export interface UserDto {
  id: number
  username: string
  authorities: string[]
  xaiApiKey?: string
  googleApiKey?: string
  useXaiApiKey?: boolean
  useGoogleApiKey?: boolean
  ssoProvider?: string
  ssoSubjectId?: string
  email?: string
  phone?: string
  receiveEmails?: boolean
  libraryCardDesign?: LibraryCardDesign
  activeLoansCount?: number
  googlePhotosApiKey?: string
  googlePhotosRefreshToken?: string
  googlePhotosTokenExpiry?: string
  googleClientSecret?: string
  googlePhotosAlbumId?: string
  lastPhotoTimestamp?: string
  lastModified: string
  createdAt?: string
}

// Loan DTOs
export interface LoanDto {
  id: number
  bookId: number
  bookTitle?: string
  userId: number
  userName?: string
  loanDate: string
  dueDate: string
  returnDate?: string
  lastModified: string
  // Checkout card photo (from loan-by-photo feature)
  photoId?: number
  photoChecksum?: string
}

export interface TitleLoanedDto {
  bookId: number
  title: string
  loaned: boolean
}

export interface CheckoutCardTranscriptionDto {
  title: string
  author: string
  callNumber: string
  lastDate: string
  lastIssuedTo: string
  lastDue: string
}

// Library Card DTOs
export interface ApplicationDto {
  id: number
  userId: number
  username?: string
  status: string
  appliedDate: string
  processedDate?: string
}

// Bulk Delete Result DTOs
export interface BulkDeleteFailureDto {
  id: number
  title: string
  errorMessage: string
}

export interface BulkDeleteResultDto {
  deletedCount: number
  failedCount: number
  deletedIds: number[]
  failures: BulkDeleteFailureDto[]
}

// Genre Lookup DTOs
export interface GenreLookupResultDto {
  bookId: number
  title?: string
  success: boolean
  suggestedGenres?: string[]
  errorMessage?: string
  /** Populated on success so the frontend can seed the book cache without a follow-up by-ids fetch. */
  updatedBook?: BookDto
}

/**
 * What the First & Last Lines reading found. The catalog write is
 * PATCH /books/{id}/lines. A known null is stored blank.
 */
export interface BookLinesLookupResultDto {
  bookId: number
  title?: string
  success: boolean
  errorMessage?: string
  /** The opening question returned JSON. The PATCH writes the first line, its location, and the approvals. */
  openingKnown?: boolean
  /** The ending question returned JSON. The PATCH writes the last line. */
  endingKnown?: boolean
  incipit?: string
  firstLineLocation?: string
  explicit?: string
  chapterCount?: number
  explicitLocation?: string
  ecclesiasticalApprovals?: EcclesiasticalApproval[]
  /** Set by the caller after PATCH /books/{id}/lines. */
  updatedBook?: BookDto
}

/** Result of adding one genre to the selected titles. */
export interface AddGenreResultDto {
  genre: string
  addedCount: number
  alreadyHadCount: number
  missingCount: number
}

export interface AuthorNameNormalizationResultDto {
  authorId: number
  name?: string
  before?: string
  after?: string
  changed: boolean
  success: boolean
  errorMessage?: string
  /** Set when this author was merged into another row and deleted. */
  mergedIntoAuthorId?: number
  /** Set when this same row was renamed, so the client can refresh it. */
  updatedAuthor?: AuthorDto
}

export interface NameNormalizationResultDto {
  bookId: number
  title?: string
  before?: string
  after?: string
  changed: boolean
  success: boolean
  errorMessage?: string
  /** Set when this book changed, so the client can refresh that row. */
  updatedBook?: BookDto
}

export interface ReadingDifficultyLookupResultDto {
  bookId: number
  title?: string
  success: boolean
  suggestedDifficulty?: ReadingDifficulty
  errorMessage?: string
  /** Populated on success so the frontend can seed the book cache without a follow-up by-ids fetch. */
  updatedBook?: BookDto
}

// Chunked Upload DTOs
export interface ChunkUploadResultDto {
  uploadId: string
  chunkIndex: number
  processedPhotos: PhotoZipImportItemDto[]
  totalProcessedSoFar: number
  totalSuccessSoFar: number
  totalFailureSoFar: number
  totalSkippedSoFar: number
  complete: boolean
  finalResult?: PhotoZipImportResultDto
}

export interface PhotoZipImportItemDto {
  filename: string
  status: 'SUCCESS' | 'FAILURE' | 'SKIPPED'
  entityType?: string
  entityName?: string
  entityId?: number
  photoId?: number
  errorMessage?: string
}

export interface PhotoZipImportResultDto {
  totalFiles: number
  successCount: number
  failureCount: number
  skippedCount: number
  items: PhotoZipImportItemDto[]
}

export interface ChunkUploadProgress {
  mbSent: number
  totalMb: number
  percentage: number
  imagesProcessed: number
  imagesSuccess: number
  imagesFailure: number
  imagesSkipped: number
  isUploading: boolean
  currentItems: PhotoZipImportItemDto[]
}

export type EmailMethod = 'DISABLED' | 'LOG' | 'SMTP' | 'SENDGRID' | 'WEBHOOK'

export type SettingsSource = 'env' | 'database' | 'none'

export interface TestEmailResultDto {
  sent: boolean
  method: EmailMethod
  message: string
  recipients: string[]
}

// Settings DTOs
export interface GlobalSettingsDto {
  googleClientSecret?: string
  googleClientSecretPartial?: string
  googleClientSecretUpdatedAt?: string
  googleClientId?: string
  redirectUri?: string
  googleSsoClientId?: string
  googleSsoClientSecret?: string
  googleSsoClientSecretPartial?: string
  googleSsoCredentialsUpdatedAt?: string
  googleSsoClientSecretConfigured: boolean
  googleSsoClientIdConfigured: boolean
  googleSsoClientSecretValidation?: string
  lastUpdated?: string
  googleClientSecretConfigured: boolean
  googleClientSecretValidation?: string
  emailMethod?: EmailMethod
  emailFromAddress?: string
  emailFromName?: string
  emailNotifyLibrariansOnPending?: boolean
  emailNotifyApplicantOnPending?: boolean
  emailLibrarianRecipients?: string
  emailIncludeLibrarianUserEmails?: boolean
  emailNotifyLibrariansOnLoanChange?: boolean
  emailNotifyBorrowerOnLoanChange?: boolean
  smtpHost?: string
  smtpPort?: number
  smtpUsername?: string
  smtpUsernameSource?: SettingsSource
  smtpPassword?: string
  smtpPasswordPartial?: string
  smtpPasswordConfigured?: boolean
  smtpPasswordSource?: SettingsSource
  smtpStartTls?: boolean
  smtpSsl?: boolean
  sendGridApiKey?: string
  sendGridApiKeyPartial?: string
  sendGridApiKeyConfigured?: boolean
  webhookUrl?: string
  webhookBearerToken?: string
  webhookBearerTokenPartial?: string
  webhookBearerTokenConfigured?: boolean
  emailMethodConfigured?: boolean
  emailMethodStatus?: string
}
