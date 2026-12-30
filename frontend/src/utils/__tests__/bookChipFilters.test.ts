// (c) Copyright 2025 by Muczynski
import { describe, expect, it } from 'vitest'
import type { BookDto, BookPriceDto } from '@/types/dtos'
import {
  applyBookPriceFilters,
  applyChipFilters,
  clearFreeOnlineTextChips,
  clearGenreSelection,
  clearLibraryChips,
  clearPriceChips,
  hasFreeOnlineTextChip,
  hasLibraryChip,
  hasPriceChip,
  toggleBookChip,
  toggleGenreLabel,
  toggleWithoutGenres,
  withoutGenresForViewer,
  defaultBookChipFilters,
  isAnyChipActive,
  isOtherBookChipActive,
  type BookChipFilters,
} from '@/utils/bookChipFilters'

function book(overrides: Partial<BookDto> = {}): BookDto {
  return {
    id: 1,
    title: 'Test Book',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    ...overrides,
  }
}

const allOff: BookChipFilters = { ...defaultBookChipFilters }

function chips(overrides: Partial<BookChipFilters>): BookChipFilters {
  return { ...allOff, ...overrides }
}

describe('defaultBookChipFilters', () => {
  it('defaults every chip to off, including mostRecent', () => {
    // Recent Arrivals stays off until a page URL has mostRecent=true.
    expect(defaultBookChipFilters.mostRecent).toBe(false)
    expect(defaultBookChipFilters.withPrices).toBe(false)
    expect(defaultBookChipFilters.noPrices).toBe(false)
    expect(defaultBookChipFilters.priceOlder).toBe(false)
    expect(isAnyChipActive(defaultBookChipFilters)).toBe(false)
  })
})

describe('section clear helpers', () => {
  it('clears library chips and leaves the other chips', () => {
    const next = clearLibraryChips(chips({ hasYdlBook: true, withoutEmuAudio: true, freeText: true, withPrices: true }))
    expect(hasLibraryChip(next)).toBe(false)
    expect(next.freeText).toBe(true)
    expect(next.withPrices).toBe(true)
  })

  it('clears price chips and leaves library chips', () => {
    const next = clearPriceChips(chips({ withPrices: true, noPrices: true, priceOlder: true, lookupErrors: true, hasMsuEbook: true }))
    expect(hasPriceChip(next)).toBe(false)
    expect(next.hasMsuEbook).toBe(true)
  })

  it('clears free online text chips and leaves audio-library chips', () => {
    const next = clearFreeOnlineTextChips(chips({
      freeText: true,
      audio: true,
      withoutFreeTextUrls: true,
      hasYdlAudio: true,
    }))
    expect(hasFreeOnlineTextChip(next)).toBe(false)
    expect(next.freeText).toBe(false)
    expect(next.audio).toBe(false)
    expect(next.withoutFreeTextUrls).toBe(false)
    expect(next.hasYdlAudio).toBe(true)
  })

  it('treats Without Free-Text URLs as a free online text chip', () => {
    expect(hasFreeOnlineTextChip(chips({ withoutFreeTextUrls: true }))).toBe(true)
  })
})

describe('isOtherBookChipActive', () => {
  it('ignores mostRecent and detects any other chip', () => {
    expect(isOtherBookChipActive(chips({ mostRecent: true }))).toBe(false)
    expect(isOtherBookChipActive(chips({ withoutGrokipedia: true }))).toBe(true)
    expect(isOtherBookChipActive(chips({ titleNotChicago: true }))).toBe(true)
    expect(isOtherBookChipActive(chips({ authorNotCanonical: true }))).toBe(true)
    expect(isOtherBookChipActive(chips({ hasYdlAudio: true }))).toBe(true)
    expect(isOtherBookChipActive(chips({ mostRecent: true, freeText: true }))).toBe(true)
  })
})

describe('applyChipFilters', () => {
  it('freeText keeps only books with a non-blank freeTextUrl', () => {
    const withUrl = book({ id: 1, freeTextUrl: 'https://gutenberg.org/1' })
    const blank = book({ id: 2, freeTextUrl: '' })
    const result = applyChipFilters([withUrl, blank], chips({ freeText: true }))
    expect(result.map((b) => b.id)).toEqual([1])
  })

  it('audio keeps only librivox URLs, case-insensitive', () => {
    const audio = book({ id: 1, freeTextUrl: 'https://LibriVox.org/city-of-god' })
    const gutenberg = book({ id: 2, freeTextUrl: 'https://gutenberg.org/1' })
    const result = applyChipFilters([audio, gutenberg], chips({ audio: true }))
    expect(result.map((b) => b.id)).toEqual([1])
  })

  it('withoutGrokipedia keeps books with no grokipediaUrl', () => {
    const withUrl = book({ id: 1, grokipediaUrl: 'https://grokipedia.com/x' })
    const without = book({ id: 2, grokipediaUrl: '' })
    const result = applyChipFilters([withUrl, without], chips({ withoutGrokipedia: true }))
    expect(result.map((b) => b.id)).toEqual([2])
  })

  it('withoutGrokipedia treats "-" as N/A', () => {
    const withUrl = book({ id: 1, grokipediaUrl: 'https://grokipedia.com/x' })
    const na = book({ id: 2, grokipediaUrl: '-' })
    const result = applyChipFilters([withUrl, na], chips({ withoutGrokipedia: true }))
    expect(result.map((b) => b.id)).toEqual([2])
  })

  it('withGrokipedia keeps books that have a grokipediaUrl', () => {
    const withUrl = book({ id: 1, grokipediaUrl: 'https://grokipedia.com/x' })
    const without = book({ id: 2, grokipediaUrl: '' })
    const na = book({ id: 3, grokipediaUrl: '-' })
    const result = applyChipFilters([withUrl, without, na], chips({ withGrokipedia: true }))
    expect(result.map((b) => b.id)).toEqual([1])
  })

  it('withoutGenres keeps books with no tags', () => {
    const tagged = book({ id: 1, tagsList: ['fiction'] })
    const untagged = book({ id: 2, tagsList: [] })
    const missing = book({ id: 3, tagsList: undefined })
    const result = applyChipFilters([tagged, untagged, missing], chips({ withoutGenres: true }))
    expect(result.map((b) => b.id)).toEqual([2, 3])
  })

  it('No genres is librarian-only and clears selected genres', () => {
    const on = chips({ withoutGenres: true })
    expect(withoutGenresForViewer(on, false).withoutGenres).toBe(false)
    expect(withoutGenresForViewer(on, true)).toBe(on)

    const turnedOn = toggleWithoutGenres(chips(), ['fiction'])
    expect(turnedOn.chips.withoutGenres).toBe(true)
    expect(turnedOn.labels).toEqual([])

    const genre = toggleGenreLabel(chips({ withoutGenres: true }), [], 'fiction')
    expect(genre.labels).toEqual(['fiction'])
    expect(genre.chips.withoutGenres).toBe(false)

    expect(clearGenreSelection(on)).toEqual({ chips: { ...on, withoutGenres: false }, labels: [] })
  })

  it('withoutFreeTextUrls keeps books with no freeTextUrl', () => {
    const withUrl = book({ id: 1, freeTextUrl: 'https://gutenberg.org/1' })
    const without = book({ id: 2 })
    const result = applyChipFilters([withUrl, without], chips({ withoutFreeTextUrls: true }))
    expect(result.map((b) => b.id)).toEqual([2])
  })

  describe('withoutProperPlotOrDescription', () => {
    const properPlot = 'x'.repeat(400)
    const properDesc = 'y'.repeat(450)
    const short = 'z'.repeat(399)
    const blank = '   '
    const nullVal = null as any

    it('keeps books where plotSummary OR detailedDescription is improper (length < 400 after trim)', () => {
      const bothProper = book({ id: 1, plotSummary: properPlot, detailedDescription: properDesc })
      const plotShort = book({ id: 2, plotSummary: short, detailedDescription: properDesc })
      const descShort = book({ id: 3, plotSummary: properPlot, detailedDescription: short })
      const bothShort = book({ id: 4, plotSummary: short, detailedDescription: short })
      const plotNull = book({ id: 5, plotSummary: nullVal, detailedDescription: properDesc })
      const descBlank = book({ id: 6, plotSummary: properPlot, detailedDescription: blank })

      const sample = [bothProper, plotShort, descShort, bothShort, plotNull, descBlank]
      const result = applyChipFilters(sample, chips({ withoutProperPlotOrDescription: true }))
      expect(result.map((b) => b.id)).toEqual([2, 3, 4, 5, 6])
    })

    it('excludes books where both fields are proper (>= 400 trimmed chars)', () => {
      const bothProper = book({ id: 1, plotSummary: properPlot, detailedDescription: properDesc })
      const result = applyChipFilters([bothProper], chips({ withoutProperPlotOrDescription: true }))
      expect(result).toEqual([])
    })

    it('treats null, undefined, blank, and whitespace-only as improper', () => {
      const cases = [
        book({ id: 1, plotSummary: nullVal, detailedDescription: nullVal }),
        book({ id: 2, plotSummary: '', detailedDescription: properDesc }),
        book({ id: 3, plotSummary: properPlot, detailedDescription: '   ' }),
        book({ id: 4, plotSummary: 'short', detailedDescription: undefined }),
      ]
      const result = applyChipFilters(cases, chips({ withoutProperPlotOrDescription: true }))
      expect(result.map((b) => b.id)).toEqual([1, 2, 3, 4])
    })

    it('distinguishes exact boundary 399 vs 400', () => {
      const exact399 = book({ id: 1, plotSummary: 'x'.repeat(399), detailedDescription: properDesc })
      const exact400 = book({ id: 2, plotSummary: properPlot, detailedDescription: 'y'.repeat(400) })
      const sample = [exact399, exact400]
      const result = applyChipFilters(sample, chips({ withoutProperPlotOrDescription: true }))
      expect(result.map((b) => b.id)).toEqual([1])
    })
  })

  it('YDL, EMU, ACLA, WCC, and MSU chips keep books with that holding', () => {
    const ydlAudio = book({ id: 1, ydlAudioAvailable: true })
    const ydlPaper = book({ id: 2, ydlPaperAvailable: true })
    const emuEbook = book({ id: 3, emuEbookAvailable: true })
    const aclaPaper = book({ id: 4, aclaPaperAvailable: true })
    const wccAudio = book({ id: 7, wccAudioAvailable: true })
    const msuAudio = book({ id: 8, msuAudioAvailable: true })
    const none = book({ id: 5 })
    const sample = [ydlAudio, ydlPaper, emuEbook, aclaPaper, wccAudio, msuAudio, none]
    expect(applyChipFilters(sample, chips({ hasYdlAudio: true })).map((b) => b.id)).toEqual([1])
    expect(applyChipFilters(sample, chips({ hasYdlBook: true })).map((b) => b.id)).toEqual([2])
    expect(applyChipFilters(sample, chips({ hasEmuEbook: true })).map((b) => b.id)).toEqual([3])
    expect(applyChipFilters(sample, chips({ hasAclaBook: true })).map((b) => b.id)).toEqual([4])
    expect(applyChipFilters(sample, chips({ hasWccAudio: true })).map((b) => b.id)).toEqual([7])
    expect(applyChipFilters(sample, chips({ withoutWccAudio: true })).map((b) => b.id)).toEqual([1, 2, 3, 4, 8, 5])
    expect(applyChipFilters(sample, chips({ hasMsuAudio: true })).map((b) => b.id)).toEqual([8])
    expect(applyChipFilters(sample, chips({ withoutMsuAudio: true })).map((b) => b.id)).toEqual([1, 2, 3, 4, 7, 5])
    expect(applyChipFilters(sample, chips({ hasYdlAudio: true, hasYdlBook: true })).map((b) => b.id)).toEqual([1, 2])
    expect(applyChipFilters(sample, chips({ hasYdlAudio: true, hasEmuEbook: true })).map((b) => b.id)).toEqual([])
    const unset = book({ id: 6, ydlPaperAvailable: false })
    expect(applyChipFilters([unset, ydlAudio], chips({ withoutYdlAudio: true })).map((b) => b.id)).toEqual([6])
    expect(applyChipFilters([unset], chips({ hasYdlAudio: true, withoutYdlBook: true })).map((b) => b.id)).toEqual([])
    expect(applyChipFilters([ydlAudio], chips({ hasYdlAudio: true, withoutYdlBook: true })).map((b) => b.id)).toEqual([1])
  })

  it('clears the opposite public-library format chip', () => {
    const audioOn = toggleBookChip(chips(), 'hasYdlAudio')
    expect(audioOn.hasYdlAudio).toBe(true)
    const without = toggleBookChip(audioOn, 'withoutYdlAudio')
    expect(without.withoutYdlAudio).toBe(true)
    expect(without.hasYdlAudio).toBe(false)
  })

  it('ANDs active chips so conflicting filters yield empty', () => {
    const withUrl = book({ id: 1, freeTextUrl: 'https://gutenberg.org/1' })
    const result = applyChipFilters([withUrl], chips({ freeText: true, withoutFreeTextUrls: true }))
    expect(result).toEqual([])
  })

  describe('mostRecent', () => {
    it('keeps books on the most recent UTC day and the prior UTC day', () => {
      const recent = book({
        id: 1,
        dateAddedToLibrary: '2026-08-26T15:00:00Z',
      })
      const previousDay = book({
        id: 2,
        dateAddedToLibrary: '2026-08-25T01:00:00Z',
      })
      const older = book({
        id: 3,
        dateAddedToLibrary: '2026-08-24T23:59:59Z',
      })
      const result = applyChipFilters(
        [recent, previousDay, older],
        chips({ mostRecent: true }),
      )
      expect(result.map((b) => b.id)).toEqual([1, 2])
    })

    it('keeps temporary date-format titles even without a recent date', () => {
      const temp = book({
        id: 1,
        title: '2026-8-1 untitled scan',
        dateAddedToLibrary: '2020-01-01T00:00:00Z',
      })
      const dated = book({
        id: 2,
        title: 'Ordinary title',
        dateAddedToLibrary: '2026-08-26T12:00:00Z',
      })
      const result = applyChipFilters([temp, dated], chips({ mostRecent: true }))
      expect(result.map((b) => b.id)).toEqual([1, 2])
    })
  })
})

function price(overrides: Partial<BookPriceDto> = {}): BookPriceDto {
  return {
    id: 1,
    bookId: 1,
    cover: 'HARDCOVER',
    lookedUpAt: '2026-01-01T00:00:00Z',
    ...overrides,
  }
}

describe('applyBookPriceFilters', () => {
  const books = [book({ id: 1 }), book({ id: 2 }), book({ id: 3 })]
  const now = Date.parse('2026-09-11T00:00:00Z')

  it('keeps all books when both chips are off', () => {
    expect(
      applyBookPriceFilters(books, [price({ bookId: 1 })], { noPrices: false, priceOlder: false, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([1, 2, 3])
  })

  it('withPrices keeps books with at least one usable listing', () => {
    const prices = [
      price({ bookId: 1, priceDollars: 4.86 }),
      price({ bookId: 2, priceDollars: null, lookupError: 'No matching listing' }),
    ]
    expect(
      applyBookPriceFilters(books, prices, { withPrices: true, noPrices: false, priceOlder: false, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([1])
  })

  it('withPrices and noPrices together match nothing', () => {
    const prices = [
      price({ bookId: 1, priceDollars: 4.86 }),
      price({ bookId: 2, priceDollars: null, lookupError: 'No matching listing' }),
    ]
    expect(
      applyBookPriceFilters(books, prices, { withPrices: true, noPrices: true, priceOlder: false, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([])
  })

  it('noPrices keeps books with no price rows', () => {
    expect(
      applyBookPriceFilters(books, [price({ bookId: 1, priceDollars: 4.86 })], { noPrices: true, priceOlder: false, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([2, 3])
  })

  it('noPrices keeps titles whose only rows are No matching listing or rate-limited', () => {
    const prices = [
      price({ bookId: 1, priceDollars: null, lookupError: 'No matching listing' }),
      price({ bookId: 2, priceDollars: null, lookupError: 'AbeBooks rate limited' }),
      price({ bookId: 3, priceDollars: 4.86, lookupError: undefined }),
    ]
    expect(
      applyBookPriceFilters(books, prices, { noPrices: true, priceOlder: false, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([1, 2])
  })

  it('noPrices is false when at least one cover has a listing', () => {
    const prices = [
      price({ bookId: 1, cover: 'HARDCOVER', priceDollars: 4.86 }),
      price({ bookId: 1, id: 2, cover: 'SOFTCOVER', priceDollars: null, lookupError: 'No matching listing' }),
    ]
    expect(
      applyBookPriceFilters(books, prices, { noPrices: true, priceOlder: false, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([2, 3])
  })

  it('priceOlder keeps titles whose latest lookup is older than N days', () => {
    const prices = [
      price({ id: 1, bookId: 1, priceDollars: 4.86, lookedUpAt: '2026-01-01T00:00:00Z' }),
      price({ id: 2, bookId: 2, priceDollars: 4.86, lookedUpAt: '2026-09-01T00:00:00Z' }),
    ]
    expect(
      applyBookPriceFilters(books, prices, { noPrices: false, priceOlder: true, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([1])
  })

  it('lookupErrors keeps rate-limited and HTTP errors but not No matching listing', () => {
    const prices = [
      price({ bookId: 1, priceDollars: null, lookupError: 'AbeBooks rate limited' }),
      price({ bookId: 2, priceDollars: null, lookupError: 'No matching listing' }),
      price({ bookId: 3, priceDollars: null, lookupError: 'AbeBooks HTTP 500' }),
    ]
    expect(
      applyBookPriceFilters(
        books,
        prices,
        { noPrices: false, priceOlder: false, priceOlderDays: 90, lookupErrors: true },
        now,
      ).map((b) => b.id),
    ).toEqual([1, 3])
  })

  it('ORs noPrices with priceOlder when both are on', () => {
    const prices = [
      price({ bookId: 1, priceDollars: 4.86, lookedUpAt: '2026-01-01T00:00:00Z' }),
      price({ bookId: 2, priceDollars: 4.86, lookedUpAt: '2026-09-01T00:00:00Z' }),
      price({ id: 4, bookId: 3, priceDollars: null, lookupError: 'No matching listing' }),
    ]
    expect(
      applyBookPriceFilters(books, prices, { noPrices: true, priceOlder: true, priceOlderDays: 90 }, now).map((b) => b.id),
    ).toEqual([1, 3])
  })
})
