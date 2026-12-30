// (c) Copyright 2025 by Muczynski
import type { ReactNode } from 'react'
import {
  hasFreeOnlineTextChip,
  hasLibraryChip,
  type BookChipFilters,
} from '@/utils/bookChipFilters'
import {
  DEFAULT_FREE_TEXT_SEARCHED_OLDER_DAYS,
  DEFAULT_LIBRARY_CHECKED_OLDER_DAYS,
  LIBRARY_CHECKED_OLDER_CODES,
  libraryCheckedOlderCode,
} from '@/utils/bookFilterParams'

const LIBRARY_FULL_NAMES: Record<(typeof LIBRARY_CHECKED_OLDER_CODES)[number], string> = {
  YDL: 'Ypsilanti District Library',
  EMU: 'EMU Halle Library',
  ACLA: 'Allegheny County Library Association',
  WCC: 'Washtenaw Community College',
  MSU: 'Michigan State University',
}
import { FilterChip } from '@/components/ui/FilterChip'
import { AclaIcon, EmuIcon, MsuIcon, WccIcon, YdlIcon } from '@/components/ui/Icons'

const clearChipClass =
  'px-2.5 py-0.5 rounded-full text-xs font-medium border border-red-300 text-red-600 bg-white hover:bg-red-50 transition-colors'

// ─── BookFilters ──────────────────────────────────────────────────────────────

interface AvailabilityGroupProps {
  icon: ReactNode
  libraryAbbr: string
  libraryFull: string
  dataTest: string
  items: {
    chip: keyof BookChipFilters
    label: string
    tooltip: string
    dataTest: string
  }[]
  chips: BookChipFilters
  onToggle: (chip: keyof BookChipFilters) => void
}

function AvailabilityGroup({ icon, libraryAbbr, libraryFull, dataTest, items, chips, onToggle }: AvailabilityGroupProps) {
  return (
    <div
      className="flex flex-wrap items-center gap-2 rounded-lg border border-gray-200 bg-gray-50 px-3 py-2"
      data-test={dataTest}
    >
      <span
        className="inline-flex items-center gap-1.5 shrink-0 text-sm font-medium text-gray-600"
        title={libraryFull}
        aria-label={libraryFull}
      >
        {icon}
        {libraryAbbr}
      </span>
      {items.map((item) => (
        <FilterChip
          key={item.chip}
          label={item.label}
          active={chips[item.chip]}
          onClick={() => onToggle(item.chip)}
          tooltip={item.tooltip}
          dataTest={item.dataTest}
        />
      ))}
    </div>
  )
}

function libraryChips(
  library: 'Ydl' | 'Emu' | 'Acla' | 'Wcc' | 'Msu',
  libraryName: string,
  slug: 'ydl' | 'emu' | 'acla' | 'wcc' | 'msu',
): AvailabilityGroupProps['items'] {
  const formats = [
    { label: 'Audio', flag: 'Audio', kind: 'audio', noun: 'an audiobook' },
    { label: 'Book', flag: 'Book', kind: 'book', noun: 'a physical copy' },
    { label: 'Ebook', flag: 'Ebook', kind: 'ebook', noun: 'an ebook' },
  ] as const
  const positive = formats.map((format) => ({
    chip: `has${library}${format.flag}` as keyof BookChipFilters,
    label: format.label,
    tooltip: `${libraryName} ${format.label.toLowerCase()} — titles with ${format.noun}. Audio, Book, and Ebook in this box match if any selected format is held.`,
    dataTest: `filter-has-${slug}-${format.kind}`,
  }))
  const without = formats.map((format) => ({
    chip: `without${library}${format.flag}` as keyof BookChipFilters,
    label: `Without ${format.label}`,
    tooltip: `Without ${libraryName} ${format.label.toLowerCase()} — that flag is false or unset. Turns off ${format.label}.`,
    dataTest: `filter-without-${slug}-${format.kind}`,
  }))
  return [...positive, ...without]
}

interface BookFiltersProps {
  chips: BookChipFilters
  onToggle: (chip: keyof BookChipFilters) => void
  showAvailabilityFilters?: boolean
  /** Search page: hide cataloger-only chips (Without *). */
  showCatalogerFilters?: boolean
  /** Blank means the library-data age filter is off. */
  libraryCheckedOlder?: string
  libraryCheckedOlderDays?: number
  /** Blank means the library lookup-error filter is off. */
  libraryLookupError?: string
  /** Books, Search, and Prices pass these. Savings and Authors do not. */
  onLibraryCheckedOlderChange?: (library: string, days: number) => void
  onLibraryLookupErrorChange?: (library: string) => void
  /** Books page only. Search, Prices, and Savings leave this off. */
  showFreeTextAge?: boolean
  /** Null means the free-text age chip is off. */
  freeTextSearchedOlderDays?: number | null
  onFreeTextSearchedOlderChange?: (on: boolean, days: number) => void
  /** Catalog pages hide this chip. A mostRecent URL still filters. */
  showRecentArrivals?: boolean
  onClearLibraries?: () => void
  onClearFreeText?: () => void
}

export function BookFilters({
  chips,
  onToggle,
  showAvailabilityFilters = false,
  showCatalogerFilters = true,
  libraryCheckedOlder = '',
  libraryCheckedOlderDays = DEFAULT_LIBRARY_CHECKED_OLDER_DAYS,
  libraryLookupError = '',
  onLibraryCheckedOlderChange,
  onLibraryLookupErrorChange,
  showFreeTextAge = false,
  freeTextSearchedOlderDays = null,
  onFreeTextSearchedOlderChange,
  showRecentArrivals = true,
  onClearLibraries,
  onClearFreeText,
}: BookFiltersProps) {
  const toggle = (chip: keyof BookChipFilters) => onToggle(chip)
  const selectedLibrary = libraryCheckedOlderCode(libraryCheckedOlder)
  const selectedErrorLibrary = libraryCheckedOlderCode(libraryLookupError)
  const days = libraryCheckedOlderDays >= 1 ? libraryCheckedOlderDays : DEFAULT_LIBRARY_CHECKED_OLDER_DAYS
  const showLibraryAge = showAvailabilityFilters && onLibraryCheckedOlderChange != null
  const freeTextOn = freeTextSearchedOlderDays != null && freeTextSearchedOlderDays >= 1
  const freeTextDays = freeTextOn && freeTextSearchedOlderDays != null
    ? freeTextSearchedOlderDays
    : DEFAULT_FREE_TEXT_SEARCHED_OLDER_DAYS
  const librariesActive = hasLibraryChip(chips) || selectedLibrary !== '' || selectedErrorLibrary !== ''
  const freeTextActive = hasFreeOnlineTextChip(chips) || freeTextOn

  return (
    <div className="space-y-2">
      {showAvailabilityFilters && (
        <div data-test="book-library-filters">
          <div className="flex items-center gap-2 mb-2">
            <span className="text-sm font-medium text-gray-700" data-test="book-library-filters-title">
              Libraries
            </span>
            {onClearLibraries && librariesActive && (
              <button
                type="button"
                onClick={onClearLibraries}
                data-test="library-filter-clear"
                className={clearChipClass}
              >
                Clear Libraries
              </button>
            )}
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 2xl:grid-cols-5 gap-2">
          <AvailabilityGroup
            icon={<YdlIcon />}
            libraryAbbr="YDL"
            libraryFull="Ypsilanti District Library"
            dataTest="book-filter-ydl"
            chips={chips}
            onToggle={onToggle}
            items={libraryChips('Ydl', 'YDL', 'ydl')}
          />
          <AvailabilityGroup
            icon={<EmuIcon />}
            libraryAbbr="EMU"
            libraryFull="EMU Halle Library"
            dataTest="book-filter-emu"
            chips={chips}
            onToggle={onToggle}
            items={libraryChips('Emu', 'EMU', 'emu')}
          />
          <AvailabilityGroup
            icon={<AclaIcon />}
            libraryAbbr="ACLA"
            libraryFull="Allegheny County Library Association"
            dataTest="book-filter-acla"
            chips={chips}
            onToggle={onToggle}
            items={libraryChips('Acla', 'ACLA', 'acla')}
          />
          <AvailabilityGroup
            icon={<WccIcon />}
            libraryAbbr="WCC"
            libraryFull="Washtenaw Community College"
            dataTest="book-filter-wcc"
            chips={chips}
            onToggle={onToggle}
            items={libraryChips('Wcc', 'WCC', 'wcc')}
          />
          <AvailabilityGroup
            icon={<MsuIcon />}
            libraryAbbr="MSU"
            libraryFull="Michigan State University"
            dataTest="book-filter-msu"
            chips={chips}
            onToggle={onToggle}
            items={libraryChips('Msu', 'MSU', 'msu')}
          />
          </div>
          {showLibraryAge && (
        <div className="mt-2 flex flex-wrap items-center gap-2" data-test="library-checked-older">
          <label className="inline-flex items-center gap-2 text-sm text-gray-600">
            Library data older than
            <select
              value={selectedLibrary}
              onChange={(e) => onLibraryCheckedOlderChange?.(e.target.value, days)}
              className="px-2 py-1 border border-gray-300 rounded-md text-sm bg-white"
              data-test="filter-library-checked-older"
              aria-label="Library data older than"
            >
              <option value="">Off</option>
              {LIBRARY_CHECKED_OLDER_CODES.map((code) => (
                <option key={code} value={code} title={LIBRARY_FULL_NAMES[code]}>
                  {code}
                </option>
              ))}
            </select>
          </label>
          <label className="inline-flex items-center gap-1 text-sm text-gray-600">
            <input
              type="number"
              min={1}
              step={1}
              value={days}
              disabled={selectedLibrary === ''}
              onChange={(e) => {
                const n = parseInt(e.target.value, 10)
                if (Number.isFinite(n) && n >= 1) {
                  onLibraryCheckedOlderChange?.(selectedLibrary, n)
                }
              }}
              className="w-16 px-2 py-1 border border-gray-300 rounded-md text-sm disabled:bg-gray-100 disabled:cursor-not-allowed"
              data-test="filter-library-checked-older-days"
              aria-label="Library data older than days"
            />
            days
          </label>
          {onLibraryLookupErrorChange != null && (
            <label className="inline-flex items-center gap-2 text-sm text-gray-600">
              Library lookup error
              <select
                value={selectedErrorLibrary}
                onChange={(e) => onLibraryLookupErrorChange(e.target.value)}
                className="px-2 py-1 border border-gray-300 rounded-md text-sm bg-white"
                data-test="filter-library-lookup-error"
                aria-label="Library lookup error"
                title="Titles whose lookup for that library failed. Not-held results stay out."
              >
                <option value="">Off</option>
                {LIBRARY_CHECKED_OLDER_CODES.map((code) => (
                  <option key={code} value={code} title={LIBRARY_FULL_NAMES[code]}>
                    {code}
                  </option>
                ))}
              </select>
            </label>
          )}
        </div>
          )}
        </div>
      )}

      <div data-test="book-free-text-filters">
        <div className="flex items-center gap-2 mb-2">
          <span className="text-sm font-medium text-gray-700" data-test="book-free-text-filters-title">
            Free Online Text
          </span>
          {onClearFreeText && freeTextActive && (
            <button
              type="button"
              onClick={onClearFreeText}
              data-test="free-text-filter-clear"
              className={clearChipClass}
            >
              Clear free online text
            </button>
          )}
        </div>
        {showFreeTextAge && onFreeTextSearchedOlderChange != null && (
          <div className="mb-2 flex flex-wrap items-center gap-2" data-test="free-text-searched-older">
            <label className="inline-flex items-center gap-2 text-sm text-gray-600">
              <input
                type="checkbox"
                checked={freeTextOn}
                onChange={(e) => onFreeTextSearchedOlderChange(e.target.checked, freeTextDays)}
                data-test="filter-free-text-searched-older"
              />
              Free text not searched recently
            </label>
            <label className="inline-flex items-center gap-1 text-sm text-gray-600">
              <input
                type="number"
                min={1}
                step={1}
                value={freeTextDays}
                disabled={!freeTextOn}
                onChange={(e) => {
                  const n = parseInt(e.target.value, 10)
                  if (Number.isFinite(n) && n >= 1) {
                    onFreeTextSearchedOlderChange(true, n)
                  }
                }}
                className="w-16 px-2 py-1 border border-gray-300 rounded-md text-sm disabled:bg-gray-100 disabled:cursor-not-allowed"
                data-test="filter-free-text-searched-older-days"
                aria-label="Free text not searched recently days"
              />
              days
            </label>
          </div>
        )}
        <div className="flex flex-wrap gap-2" data-test="book-type-filter-chips">
          <FilterChip
            label="Has free online text"
            active={chips.freeText}
            onClick={() => toggle('freeText')}
            tooltip="Only titles that have a free online text URL (e.g., Project Gutenberg, Internet Archive)"
            dataTest="filter-free-text"
          />
          <FilterChip
            label="Has free online audio"
            active={chips.audio}
            onClick={() => toggle('audio')}
            tooltip="Only titles with a free LibriVox audio recording"
            dataTest="filter-audio"
          />
          <FilterChip
            label="Without Free-Text URLs"
            active={chips.withoutFreeTextUrls}
            onClick={() => toggle('withoutFreeTextUrls')}
            tooltip="Only titles that have no free online text URL"
            dataTest="filter-without-free-text-urls"
          />
        </div>
      </div>

      {showRecentArrivals && (
        <div className="flex flex-wrap gap-2" data-test="book-recent-filter-chips">
          {/* Recent Arrivals combines with the other filters on the server. */}
          <FilterChip
            label="Recent Arrivals"
            active={chips.mostRecent}
            onClick={() => toggle('mostRecent')}
            tooltip="Only titles added on the most recent day (or with a temporary date-format title)"
            dataTest="filter-most-recent"
          />
        </div>
      )}

      {showCatalogerFilters && (
      <div className="flex flex-wrap gap-2" data-test="book-source-filter-chips">
        <FilterChip
          label="Without Grokipedia"
          active={chips.withoutGrokipedia}
          onClick={() => toggle('withoutGrokipedia')}
          tooltip="Only titles without a Grokipedia URL"
          dataTest="filter-without-grokipedia"
        />
        <FilterChip
          label="With Grokipedia"
          active={chips.withGrokipedia}
          onClick={() => toggle('withGrokipedia')}
          tooltip="Only titles that have a Grokipedia URL"
          dataTest="filter-with-grokipedia"
        />
        <FilterChip
          label="Without proper plot/description"
          active={chips.withoutProperPlotOrDescription}
          onClick={() => toggle('withoutProperPlotOrDescription')}
          tooltip="Cataloger filter: titles missing a proper plot summary OR detailed description (proper = trimmed length ≥ 400 characters in both fields)"
          dataTest="filter-without-proper-plot-or-description"
        />
        <FilterChip
          label="Title not Chicago case"
          active={chips.titleNotChicago}
          onClick={() => toggle('titleNotChicago')}
          tooltip="Only titles whose title, including the subtitle, is not Chicago title case"
          dataTest="filter-title-not-chicago"
        />
        <FilterChip
          label="Author not canonical"
          active={chips.authorNotCanonical}
          onClick={() => toggle('authorNotCanonical')}
          tooltip="Only titles whose author is comma-inverted, has years, expandable initials, a catalog note, or is all capitals or all lowercase"
          dataTest="filter-author-not-canonical"
        />
      </div>
      )}
    </div>
  )
}
