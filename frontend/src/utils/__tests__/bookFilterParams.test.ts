// (c) Copyright 2025 by Muczynski
import { describe, expect, it } from 'vitest'
import { defaultBookChipFilters, type BookChipFilters } from '@/utils/bookChipFilters'
import {
  bookFilterParamsForUrl,
  booksPathFromFilters,
  CHIP_URL_KEYS,
  booksPathFromPriceFilters,
  pricesPathFromFilters,
  chipsFromSearchParams,
  freeTextSearchedOlderDaysFromSearchParams,
  isSearchVisibleChip,
  labelsFromSearchParams,
  libraryCheckedOlderFromSearchParams,
  massPartsFromSearchParams,
  libraryLookupErrorFromSearchParams,
  matchesBookQuery,
  pageFromSearchParams,
  priceOlderDaysFromSearchParams,
  SEARCH_VISIBLE_CHIPS,
} from '@/utils/bookFilterParams'
import { bookListFilterQuery } from '@/api/books'

function chips(overrides: Partial<BookChipFilters> = {}): BookChipFilters {
  return { ...defaultBookChipFilters, ...overrides }
}

describe('isSearchVisibleChip', () => {
  it('keeps discovery chips and rejects cataloger chips', () => {
    expect(isSearchVisibleChip('freeText')).toBe(true)
    expect(isSearchVisibleChip('hasYdlAudio')).toBe(true)
    expect(isSearchVisibleChip('withoutYdlAudio')).toBe(true)
    expect(isSearchVisibleChip('withoutAclaEbook')).toBe(true)
    expect(isSearchVisibleChip('hasAclaAudio')).toBe(true)
    expect(isSearchVisibleChip('hasWccBook')).toBe(true)
    expect(isSearchVisibleChip('withoutWccEbook')).toBe(true)
    expect(isSearchVisibleChip('hasMsuBook')).toBe(true)
    expect(isSearchVisibleChip('withoutMsuEbook')).toBe(true)
    expect(isSearchVisibleChip('withoutFreeTextUrls')).toBe(true)
    expect(isSearchVisibleChip('withoutGrokipedia')).toBe(false)
    expect(isSearchVisibleChip('withoutGenres')).toBe(false)
    expect(isSearchVisibleChip('withoutProperPlotOrDescription')).toBe(false)
    expect(isSearchVisibleChip('titleNotChicago')).toBe(false)
    expect(isSearchVisibleChip('authorNotCanonical')).toBe(false)
    expect(isSearchVisibleChip('mostRecent')).toBe(true)
    expect(isSearchVisibleChip('withPrices')).toBe(false)
    expect(isSearchVisibleChip('noPrices')).toBe(false)
    expect(isSearchVisibleChip('priceOlder')).toBe(false)
    expect(isSearchVisibleChip('lookupErrors')).toBe(false)
    expect(SEARCH_VISIBLE_CHIPS).not.toContain('withGrokipedia')
    expect(SEARCH_VISIBLE_CHIPS).not.toContain('withoutProperPlotOrDescription')
  })
})

describe('labelsFromSearchParams', () => {
  it('parses a comma-separated labels param', () => {
    expect(labelsFromSearchParams(new URLSearchParams('labels=fiction,classic'))).toEqual([
      'fiction',
      'classic',
    ])
  })

  it('returns empty when labels are missing', () => {
    expect(labelsFromSearchParams(new URLSearchParams('q=narnia'))).toEqual([])
  })
})

describe('pageFromSearchParams', () => {
  it('reads the named page and falls back to page', () => {
    expect(pageFromSearchParams(new URLSearchParams('bookPage=2'), 'bookPage')).toBe(2)
    expect(pageFromSearchParams(new URLSearchParams('page=3'), 'bookPage')).toBe(3)
    expect(pageFromSearchParams(new URLSearchParams('bookPage=1&page=9'), 'bookPage')).toBe(1)
    expect(pageFromSearchParams(new URLSearchParams(''), 'authorPage')).toBe(0)
  })
})

describe('chipsFromSearchParams search mode', () => {
  it('reads discovery chips and ignores cataloger params', () => {
    const params = new URLSearchParams(
      'freeText=true&withoutFreeTextUrls=true&withoutGrokipedia=true&mostRecent=true',
    )
    const result = chipsFromSearchParams(params, 'search')
    expect(result.freeText).toBe(true)
    expect(result.withoutFreeTextUrls).toBe(true)
    expect(result.withoutGrokipedia).toBe(false)
    expect(result.mostRecent).toBe(true)
  })

  it('reads the librarian No genres chip and still ignores other cataloger params', () => {
    const result = chipsFromSearchParams(
      new URLSearchParams('withoutGenres=true&withoutGrokipedia=true'),
      'search',
    )
    expect(result.withoutGenres).toBe(true)
    expect(result.withoutGrokipedia).toBe(false)
  })
})

describe('chipsFromSearchParams books mode', () => {
  it('leaves Recent Arrivals off when the URL is empty', () => {
    expect(chipsFromSearchParams(new URLSearchParams(), 'books').mostRecent).toBe(false)
    expect(chipsFromSearchParams(new URLSearchParams(), 'prices').mostRecent).toBe(false)
    expect(chipsFromSearchParams(new URLSearchParams(), 'search').mostRecent).toBe(false)
  })

  it('leaves Recent Arrivals off when mostRecent=false', () => {
    expect(
      chipsFromSearchParams(new URLSearchParams('mostRecent=false'), 'books').mostRecent,
    ).toBe(false)
  })

  it('turns Recent Arrivals on only when mostRecent=true', () => {
    expect(
      chipsFromSearchParams(
        new URLSearchParams('status=without-loc&mostRecent=true'),
        'books',
      ).mostRecent,
    ).toBe(true)
    expect(
      chipsFromSearchParams(new URLSearchParams('labels=fiction&mostRecent=true'), 'books').mostRecent,
    ).toBe(true)
    expect(
      chipsFromSearchParams(
        new URLSearchParams('readingDifficulty=children&mostRecent=true'),
        'books',
      ).mostRecent,
    ).toBe(true)
    expect(
      chipsFromSearchParams(new URLSearchParams('binding=HARDCOVER&mostRecent=true'), 'books')
        .mostRecent,
    ).toBe(true)
    expect(
      chipsFromSearchParams(new URLSearchParams('q=narnia&mostRecent=true'), 'books').mostRecent,
    ).toBe(true)
    expect(
      chipsFromSearchParams(new URLSearchParams('noPrices=true&mostRecent=true'), 'books')
        .mostRecent,
    ).toBe(true)
  })

  it('leaves Recent Arrivals off when other filters are present and the param is absent', () => {
    expect(chipsFromSearchParams(new URLSearchParams('status=without-loc'), 'books').mostRecent).toBe(
      false,
    )
    expect(chipsFromSearchParams(new URLSearchParams('labels=fiction'), 'books').mostRecent).toBe(
      false,
    )
    expect(
      chipsFromSearchParams(new URLSearchParams('q=narnia'), 'books').mostRecent,
    ).toBe(false)
  })
})

describe('priceOlderDaysFromSearchParams', () => {
  it('defaults to 90', () => {
    expect(priceOlderDaysFromSearchParams(new URLSearchParams())).toBe(90)
  })

  it('reads a positive integer', () => {
    expect(priceOlderDaysFromSearchParams(new URLSearchParams('priceOlderDays=30'))).toBe(30)
  })
})

describe('bookFilterParamsForUrl price chips', () => {
  it('emits noPrices and priceOlderDays when those chips are on', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips({ noPrices: true, priceOlder: true }),
        labels: [],
        q: '',
        priceOlderDays: 45,
      },
      'books',
    )
    expect(params.noPrices).toBe('true')
    expect(params.priceOlder).toBe('true')
    expect(params.priceOlderDays).toBe('45')
  })

  it('emits desireToPurchase when those chips are on', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips(),
        labels: [],
        q: '',
        desireToPurchase: [0, 'unset'],
      },
      'prices',
    )
    expect(params.desireToPurchase).toBe('0,unset')
  })

  it('emits withPrices when that chip is on', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips({ withPrices: true }),
        labels: [],
        q: '',
      },
      'books',
    )
    expect(params.withPrices).toBe('true')
  })
})

describe('bookFilterParamsForUrl', () => {
  it('writes mostRecent=true when the chip is on and omits it when the chip is off', () => {
    expect(
      bookFilterParamsForUrl(
        { chips: chips({ mostRecent: true }), labels: [], q: '' },
        'books',
      ),
    ).toEqual({ mostRecent: 'true' })

    expect(
      bookFilterParamsForUrl(
        { chips: chips({ mostRecent: false }), labels: [], q: '' },
        'books',
      ),
    ).toEqual({})

    expect(
      bookFilterParamsForUrl(
        { chips: chips({ mostRecent: true, withoutGrokipedia: true, withoutProperPlotOrDescription: true }), labels: [], q: '' },
        'books',
      ),
    ).toEqual({ mostRecent: 'true', withoutGrokipedia: 'true', withoutProperPlotOrDescription: 'true' })
  })

  it('writes binding chips', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips({ mostRecent: false }),
        labels: [],
        bindings: ['HARDCOVER', 'UNKNOWN'],
        q: '',
      },
      'books',
    )
    expect(params.binding).toBe('HARDCOVER,UNKNOWN')
  })

  it('writes discovery chips, labels, and q for Search and omits cataloger chips', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips({ freeText: true, withoutGrokipedia: true, mostRecent: true }),
        labels: ['fiction'],
        readingDifficulties: ['children', 'unset'],
        statuses: ['in-library'],
        q: 'Augustine',
        bookPage: 2,
        authorPage: 1,
      },
      'search',
    )
    expect(params).toEqual({
      q: 'Augustine',
      labels: 'fiction',
      readingDifficulty: 'children,unset',
      status: 'in-library',
      freeText: 'true',
      mostRecent: 'true',
      bookPage: '2',
      authorPage: '1',
    })
  })

  it('writes Without Free-Text URLs on Search and still omits other cataloger chips', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips({ withoutFreeTextUrls: true, withoutGrokipedia: true }),
        labels: [],
        q: '',
      },
      'search',
    )
    expect(params).toEqual({ withoutFreeTextUrls: 'true' })
  })

  it('writes No genres on Search and still omits other cataloger chips', () => {
    const params = bookFilterParamsForUrl(
      {
        chips: chips({ withoutGenres: true, withoutGrokipedia: true }),
        labels: [],
        q: '',
      },
      'search',
    )
    expect(params).toEqual({ withoutGenres: 'true' })
  })

  it('emits a blank q when includeBlankQuery is set', () => {
    expect(
      bookFilterParamsForUrl(
        { chips: chips(), labels: [], q: '', includeBlankQuery: true },
        'search',
      ),
    ).toEqual({ q: '' })
  })
})

describe('item type on every catalog URL', () => {
  it('writes itemType for Books, Search, and Prices', () => {
    const state = {
      chips: chips(),
      labels: [] as string[],
      itemTypes: ['music', 'art'],
      q: '',
    }
    expect(bookFilterParamsForUrl(state, 'books')).toEqual({ itemType: 'music,art' })
    expect(bookFilterParamsForUrl(state, 'search')).toEqual({ itemType: 'music,art' })
    expect(bookFilterParamsForUrl(state, 'prices')).toEqual({ itemType: 'music,art' })
    expect(booksPathFromFilters(state)).toBe('/titles?itemType=music%2Cart')
    expect(pricesPathFromFilters(state)).toBe('/prices?itemType=music%2Cart')
    expect(booksPathFromPriceFilters(state)).toBe('/titles?itemType=music%2Cart')
  })
})

describe('mass part on titles and prices', () => {
  it('writes massPart, including unset, onto both pages and the summaries query', () => {
    const state = {
      chips: chips(),
      labels: [] as string[],
      massParts: ['Kyrie', 'unset'],
      q: '',
    }
    expect(bookFilterParamsForUrl(state, 'books')).toEqual({ massPart: 'Kyrie,unset' })
    expect(bookFilterParamsForUrl(state, 'prices')).toEqual({ massPart: 'Kyrie,unset' })
    expect(pricesPathFromFilters(state)).toBe('/prices?massPart=Kyrie%2Cunset')
    expect(booksPathFromPriceFilters(state)).toBe('/titles?massPart=Kyrie%2Cunset')
    expect(massPartsFromSearchParams(new URLSearchParams('massPart=Kyrie,unset,Kyrie'))).toEqual([
      'Kyrie',
      'unset',
    ])
    expect(bookListFilterQuery({
      chips: chips(),
      massParts: ['Gloria', 'unset'],
    })).toBe('massPart=Gloria%2Cunset')
  })
})

describe('booksPathFromFilters', () => {
  it('opens intake when Search has nothing to copy', () => {
    expect(booksPathFromFilters({ chips: chips(), labels: [], q: '' })).toBe('/titles')
  })

  it('copies discovery filters and query onto /books without turning Recent Arrivals on', () => {
    expect(
      booksPathFromFilters({
        chips: chips({ withoutGrokipedia: true }),
        labels: ['classic'],
        readingDifficulties: ['demanding'],
        statuses: ['in-library'],
        favoriteLists: ['Have Read'],
        q: 'Summa',
      }),
    ).toBe('/titles?q=Summa&labels=classic&readingDifficulty=demanding&status=in-library&favoriteLists=Have+Read')
  })

  it('copies mostRecent=true from Search even if other filters present (now combinable)', () => {
    expect(
      booksPathFromFilters({
        chips: chips({ mostRecent: true, freeText: true }),
        labels: [],
        q: '',
      }),
    ).toBe('/titles?freeText=true&mostRecent=true')
  })

  it('copies Without Free-Text URLs onto Books', () => {
    expect(
      booksPathFromFilters({
        chips: chips({ withoutFreeTextUrls: true }),
        labels: [],
        q: '',
      }),
    ).toBe('/titles?withoutFreeTextUrls=true')
  })

  it('copies No genres onto Books', () => {
    expect(
      booksPathFromFilters({
        chips: chips({ withoutGenres: true }),
        labels: [],
        q: 'Summa',
      }),
    ).toBe('/titles?q=Summa&withoutGenres=true')
  })
})

describe('pricesPathFromFilters', () => {
  it('opens /prices with no query when nothing is set', () => {
    expect(pricesPathFromFilters({ chips: chips({ mostRecent: false }), labels: [], q: '' })).toBe('/prices')
  })

  it('copies books filters including mostRecent onto /prices', () => {
    expect(
      pricesPathFromFilters({
        chips: chips({ mostRecent: true }),
        labels: ['classic'],
        statuses: ['in-library'],
        q: 'Summa',
      }),
    ).toBe('/prices?q=Summa&labels=classic&status=in-library&mostRecent=true')
  })

  it('copies Pricing chips and days onto /prices', () => {
    expect(
      pricesPathFromFilters({
        chips: chips({ noPrices: true, priceOlder: true }),
        labels: [],
        q: '',
        priceOlderDays: 45,
      }),
    ).toBe('/prices?noPrices=true&priceOlder=true&priceOlderDays=45')
  })

  it('copies Lookup Errors onto /prices', () => {
    expect(
      pricesPathFromFilters({
        chips: chips({ lookupErrors: true }),
        labels: [],
        q: '',
      }),
    ).toBe('/prices?lookupErrors=true')
  })

  it('copies Titles with Pricing onto /prices', () => {
    expect(
      pricesPathFromFilters({
        chips: chips({ withPrices: true }),
        labels: [],
        q: '',
      }),
    ).toBe('/prices?withPrices=true')
  })
})

describe('booksPathFromPriceFilters', () => {
  it('opens /books with Recent Arrivals off when Prices has no filters', () => {
    expect(
      booksPathFromPriceFilters({ chips: chips({ mostRecent: false }), labels: [], q: '' }),
    ).toBe('/titles')
  })

  it('copies Prices inventory filters onto /books', () => {
    expect(
      booksPathFromPriceFilters({
        chips: chips({ lookupErrors: true, noPrices: true }),
        labels: ['classic'],
        readingDifficulties: ['demanding'],
        statuses: ['in-library'],
        q: 'Summa',
      }),
    ).toBe(
      '/titles?q=Summa&labels=classic&readingDifficulty=demanding&status=in-library&noPrices=true&lookupErrors=true',
    )
  })
})

describe('matchesBookQuery', () => {
  it('matches title or author case-insensitively', () => {
    const book = { title: 'City of God', author: 'Augustine of Hippo' }
    expect(matchesBookQuery(book, 'city')).toBe(true)
    expect(matchesBookQuery(book, 'HIPPO')).toBe(true)
    expect(matchesBookQuery(book, 'narnia')).toBe(false)
    expect(matchesBookQuery(book, '  ')).toBe(true)
  })

  it('matches a later alternate title', () => {
    const book = {
      title: 'Unrelated Holding',
      alternateTitles: ['On Loving God', 'De diligendo Deo'],
    }
    expect(matchesBookQuery(book, 'diligendo')).toBe(true)
    expect(matchesBookQuery(book, 'loving')).toBe(true)
    expect(matchesBookQuery(book, 'narnia')).toBe(false)
  })
})

describe('library data older than', () => {
  it('reads a known library and ignores anything else', () => {
    expect(libraryCheckedOlderFromSearchParams(new URLSearchParams('libraryCheckedOlder=msu'))).toBe('MSU')
    expect(libraryCheckedOlderFromSearchParams(new URLSearchParams('libraryCheckedOlder=LOC'))).toBe('')
  })

  it('leaves Recent Arrivals off when a library is selected', () => {
    const chips = chipsFromSearchParams(
      new URLSearchParams('libraryCheckedOlder=WCC&libraryCheckedOlderDays=14'),
      'books',
    )
    expect(chips.mostRecent).toBe(false)
  })

  it('emits the library and days only when a library is selected', () => {
    expect(bookFilterParamsForUrl({
      chips: chips({ mostRecent: false }),
      labels: [],
      q: '',
      libraryCheckedOlder: 'emu',
      libraryCheckedOlderDays: 30,
    }, 'search')).toEqual({
      libraryCheckedOlder: 'EMU',
      libraryCheckedOlderDays: '30',
    })
    expect(bookFilterParamsForUrl({
      chips: chips(),
      labels: [],
      q: '',
      libraryCheckedOlder: 'nope',
    }, 'search')).toEqual({})
  })

  it('copies the filter onto Books, Prices, and the summaries query', () => {
    const shared = {
      chips: chips({ mostRecent: false }),
      labels: [] as string[],
      q: '',
      libraryCheckedOlder: 'ACLA',
      libraryCheckedOlderDays: 45,
    }
    expect(booksPathFromFilters(shared)).toBe(
      '/titles?libraryCheckedOlder=ACLA&libraryCheckedOlderDays=45',
    )
    expect(pricesPathFromFilters(shared)).toBe(
      '/prices?libraryCheckedOlder=ACLA&libraryCheckedOlderDays=45',
    )
    expect(booksPathFromPriceFilters(shared)).toBe(
      '/titles?libraryCheckedOlder=ACLA&libraryCheckedOlderDays=45',
    )
    expect(bookListFilterQuery({
      chips: chips(),
      libraryCheckedOlder: 'ydl',
      libraryCheckedOlderDays: 12,
    })).toBe('libraryCheckedOlder=YDL&libraryCheckedOlderDays=12')
  })
})

describe('free text not searched recently', () => {
  it('reads a positive day count and ignores anything else', () => {
    expect(freeTextSearchedOlderDaysFromSearchParams(new URLSearchParams('freeTextSearchedOlderDays=30'))).toBe(30)
    expect(freeTextSearchedOlderDaysFromSearchParams(new URLSearchParams('freeTextSearchedOlderDays=0'))).toBeNull()
    expect(freeTextSearchedOlderDaysFromSearchParams(new URLSearchParams(''))).toBeNull()
  })

  it('leaves Recent Arrivals off when the chip is on', () => {
    const parsed = chipsFromSearchParams(new URLSearchParams('freeTextSearchedOlderDays=90'), 'books')
    expect(parsed.mostRecent).toBe(false)
  })

  it('emits the day count only on the Books URL and the books summaries query', () => {
    const state = {
      chips: chips({ mostRecent: false }),
      labels: [] as string[],
      q: '',
      freeTextSearchedOlderDays: 90,
    }
    expect(bookFilterParamsForUrl(state, 'books')).toEqual({
      freeTextSearchedOlderDays: '90',
    })
    expect(bookFilterParamsForUrl(state, 'search')).toEqual({})
    expect(bookFilterParamsForUrl(state, 'prices')).toEqual({})
    expect(booksPathFromFilters(state)).toBe('/titles')
    expect(pricesPathFromFilters(state)).toBe('/prices')
    expect(booksPathFromPriceFilters(state)).toBe('/titles')
    expect(bookListFilterQuery({
      chips: chips(),
      freeTextSearchedOlderDays: 45,
    })).toBe('freeTextSearchedOlderDays=45')
    expect(bookListFilterQuery({ chips: chips() })).toBe('')
  })
})

describe('library lookup error', () => {
  it('reads a known library and ignores anything else', () => {
    expect(libraryLookupErrorFromSearchParams(new URLSearchParams('libraryLookupError=emu'))).toBe('EMU')
    expect(libraryLookupErrorFromSearchParams(new URLSearchParams('libraryLookupError=LOC'))).toBe('')
  })

  it('leaves Recent Arrivals off when a library is selected', () => {
    const chips = chipsFromSearchParams(
      new URLSearchParams('libraryLookupError=WCC'),
      'books',
    )
    expect(chips.mostRecent).toBe(false)
  })

  it('emits the library only when one is selected', () => {
    expect(bookFilterParamsForUrl({
      chips: chips({ mostRecent: false }),
      labels: [],
      q: '',
      libraryLookupError: 'msu',
    }, 'search')).toEqual({
      libraryLookupError: 'MSU',
    })
    expect(bookFilterParamsForUrl({
      chips: chips(),
      labels: [],
      q: '',
      libraryLookupError: 'nope',
    }, 'search')).toEqual({})
  })

  it('copies the filter onto Books, Prices, and the summaries query', () => {
    const shared = {
      chips: chips({ mostRecent: false }),
      labels: [] as string[],
      q: '',
      libraryLookupError: 'YDL',
    }
    expect(booksPathFromFilters(shared)).toBe(
      '/titles?libraryLookupError=YDL',
    )
    expect(pricesPathFromFilters(shared)).toBe('/prices?libraryLookupError=YDL')
    expect(booksPathFromPriceFilters(shared)).toBe(
      '/titles?libraryLookupError=YDL',
    )
    expect(bookListFilterQuery({
      chips: chips(),
      libraryLookupError: 'acla',
    })).toBe('libraryLookupError=ACLA')
  })
})

describe('description length stays off the pages', () => {
  it('does not send descriptionMinChars or descriptionMaxChars', () => {
    const allOn = chips(
      Object.fromEntries(
        (Object.keys(defaultBookChipFilters) as (keyof BookChipFilters)[]).map((key) => [key, true]),
      ) as BookChipFilters,
    )
    const query = bookListFilterQuery({
      chips: allOn,
      labels: ['fiction'],
      q: 'augustine',
      statuses: ['in-library'],
      readingDifficulties: ['advanced'],
      bindings: ['HARDCOVER'],
      favoriteLists: ['mine'],
      desireToPurchase: [1],
      priceOlderDays: 30,
      libraryCheckedOlder: 'YDL',
      libraryCheckedOlderDays: 10,
      libraryLookupError: 'EMU',
      freeTextSearchedOlderDays: 20,
    })
    expect(query).not.toContain('descriptionMinChars')
    expect(query).not.toContain('descriptionMaxChars')
    expect(booksPathFromFilters({ chips: allOn, labels: [], q: '' })).not.toContain('descriptionMinChars')
    expect(pricesPathFromFilters({ chips: allOn, labels: [], q: '' })).not.toContain('descriptionMaxChars')
    expect(Object.values(CHIP_URL_KEYS).join(' ')).not.toMatch(/descriptionMinChars|descriptionMaxChars/)
  })
})
