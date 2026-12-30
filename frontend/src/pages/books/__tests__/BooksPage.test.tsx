// (c) Copyright 2025 by Muczynski
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, useLocation, useSearchParams } from 'react-router-dom'
import { BooksPage } from '../BooksPage'
import type { BookDto } from '@/types/dtos'

const { catalog, librarianState, filterCatalog, favoriteState, lastBookFilters } = vi.hoisted(() => {
  const catalog: BookDto[] = [
    {
      id: 1,
      title: 'Initial Book',
      author: 'Lewis',
      status: 'ACTIVE',
      lastModified: '2026-01-01T00:00:00',
      dateAddedToLibrary: '2026-08-30T00:00:00',
      readingDifficulty: 'children',
      binding: 'HARDCOVER',
      massPart: ['Kyrie'],
    },
    {
      id: 2,
      title: 'Other Book',
      author: 'Tolkien',
      status: 'ACTIVE',
      lastModified: '2026-01-01T00:00:00',
      dateAddedToLibrary: '2026-08-30T00:00:00',
    },
  ]
  const favoriteState = {
    current: { lists: [] as { listName: string; bookIds: number[]; authorIds: number[] }[] },
  }
  const lastBookFilters = {
    current: null as {
      favoriteLists?: readonly string[]
      chips?: { withoutGenres?: boolean; mostRecent?: boolean }
    } | null,
  }
  function filterCatalog(filters?: {
    q?: string
    readingDifficulties?: readonly string[]
    bindings?: readonly string[]
    itemTypes?: readonly string[]
    massParts?: readonly string[]
    favoriteLists?: readonly string[]
  }) {
    lastBookFilters.current = filters ?? null
    if (!filters) return catalog
    const q = (filters.q ?? '').trim().toLowerCase()
    const difficulties = filters.readingDifficulties ?? []
    const bindings = filters.bindings ?? []
    const itemTypes = filters.itemTypes ?? []
    const massParts = (filters.massParts ?? []).map((part) => part.toLowerCase())
    return catalog.filter((book) => {
      if (q) {
        const title = (book.title ?? '').toLowerCase()
        const author = (book.author ?? '').toLowerCase()
        if (!title.includes(q) && !author.includes(q)) return false
      }
      if (difficulties.length > 0) {
        const value = book.readingDifficulty?.trim()
          ? book.readingDifficulty.trim().toLowerCase()
          : 'unset'
        if (!difficulties.includes(value)) return false
      }
      if (bindings.length > 0) {
        const value = book.binding?.trim() ? book.binding.trim().toUpperCase() : 'UNKNOWN'
        if (!bindings.includes(value)) return false
      }
      if (itemTypes.length > 0) {
        const value = book.itemType?.trim() ? book.itemType.trim().toLowerCase() : 'literature'
        if (!itemTypes.includes(value)) return false
      }
      if (massParts.length > 0) {
        const stored = (book.massPart ?? []).map((part) => part.toLowerCase())
        const match = massParts.some((part) =>
          part === 'unset' ? stored.length === 0 : stored.includes(part),
        )
        if (!match) return false
      }
      return true
    })
  }
  return { catalog, librarianState: { current: true }, filterCatalog, favoriteState, lastBookFilters }
})

vi.mock('@/stores/authStore', () => ({
  useIsLibrarian: () => librarianState.current,
}))

vi.mock('@/api/languages', () => ({
  useBookLanguages: () => ({ data: ['English', 'Latin'] }),
}))

vi.mock('@/api/massParts', () => ({
  useBookMassParts: () => ({ data: ['Gloria', 'Kyrie'] }),
}))

vi.mock('@/api/books', () => ({
  useBooks: (filters?: Parameters<typeof filterCatalog>[0]) => {
    const data = filterCatalog(filters)
    return {
      data,
      total: data.length,
      isLoading: false,
      isFetching: false,
      error: null,
    }
  },
  useBookCount: () => ({ data: { count: 2 } }),
}))

vi.mock('../components/BookTable', () => ({
  BookTable: ({ books }: { books: BookDto[] }) => (
    <div data-test="mocked-book-table">
      {books.map((row) => (
        <div key={row.id} data-test={`book-row-${row.id}`}>
          {row.title}
        </div>
      ))}
    </div>
  ),
}))

vi.mock('../components/BulkActionsToolbar', () => ({
  BulkActionsToolbar: () => null,
}))

vi.mock('@/api/prices', () => ({
  usePrices: () => ({
    data: [],
    isLoading: false,
    isFetching: false,
    error: null,
  }),
}))

vi.mock('@/api/favorites', () => ({
  useFavoriteSummary: () => ({ data: favoriteState.current }),
  favoriteListChips: (
    lists: { listName: string; bookIds: number[] }[] | undefined,
    mode: string,
  ) => {
    if (!lists) return []
    return lists
      .map((list) => ({
        listName: list.listName,
        count: mode === 'books' ? list.bookIds.length : 0,
      }))
      .filter((list) => list.count > 0)
  },
  favoriteItemIdsForLists: () => new Set(),
  listNameToTestId: (listName: string) =>
    listName.trim().toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, ''),
}))

function UrlQuery() {
  const [params, setSearchParams] = useSearchParams()
  const location = useLocation()
  return (
    <>
      <div data-test="url-q">{params.get('q') ?? ''}</div>
      <button type="button" data-test="set-url-q" onClick={() => setSearchParams({ q: 'FromUrl' })}>
        set url
      </button>
      <div data-test="url-reading-difficulty">{params.get('readingDifficulty') ?? ''}</div>
      <div data-test="url-binding">{params.get('binding') ?? ''}</div>
      <div data-test="url-item-type">{params.get('itemType') ?? ''}</div>
      <div data-test="url-mass-part">{params.get('massPart') ?? ''}</div>
      <div data-test="url-status">{params.get('status') ?? ''}</div>
      <div data-test="location">{`${location.pathname}${location.search}`}</div>
    </>
  )
}

function renderBooksPage(path = '/titles') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <BooksPage />
        <UrlQuery />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  librarianState.current = true
})

describe('BooksPage No genres', () => {
  it('shows the chip to a librarian and selects titles with no genres', () => {
    renderBooksPage('/titles?mostRecent=false&labels=fiction')

    const chip = screen.getByTestId('filter-without-genres')
    expect(screen.getByTestId('book-label-filters')).toContainElement(chip)
    expect(screen.getByTestId('book-source-filter-chips')).not.toContainElement(chip)
    expect(chip).toHaveTextContent('No genres')

    fireEvent.click(chip)

    const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
    expect(params.get('withoutGenres')).toBe('true')
    expect(params.get('labels')).toBeNull()
    expect(lastBookFilters.current?.chips?.withoutGenres).toBe(true)
  })

  it('hides the chip from a patron and ignores the URL flag', () => {
    librarianState.current = false
    renderBooksPage('/titles?mostRecent=false&withoutGenres=true')

    expect(screen.queryByTestId('filter-without-genres')).not.toBeInTheDocument()
    expect(lastBookFilters.current?.chips?.withoutGenres).toBe(false)
  })
})

describe('BooksPage Pricing filters', () => {
  it('shows Prices at the bottom of the filters for librarians', () => {
    librarianState.current = true
    renderBooksPage('/titles?mostRecent=false')
    expect(screen.getByTestId('book-price-filters-title')).toHaveTextContent('Prices')
    const openInPrices = screen.getByTestId('open-in-prices')
    expect(screen.getByTestId('book-price-filters')).toContainElement(openInPrices)
    expect(
      screen.getByTestId('book-price-filters-title').compareDocumentPosition(openInPrices)
        & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy()
    expect(screen.queryByTestId('book-price-filter-clear')).not.toBeInTheDocument()
    expect(screen.getByTestId('filter-with-prices')).toBeInTheDocument()
    expect(screen.getByTestId('filter-no-prices')).toHaveTextContent('Titles without Pricing')
    expect(screen.getByTestId('filter-lookup-errors')).toHaveTextContent('Lookup Errors')
    expect(screen.getByTestId('filter-price-older')).toBeInTheDocument()
    expect(screen.getByTestId('filter-library-checked-older')).toBeInTheDocument()
    expect(screen.getByTestId('filter-library-checked-older-days')).toHaveValue(90)
    expect(screen.getByTestId('filter-library-lookup-error')).toHaveValue('')
    expect(screen.queryByTestId('filter-price-hardcover')).not.toBeInTheDocument()
    expect(screen.queryByTestId('filter-price-other-unknown')).not.toBeInTheDocument()

    fireEvent.click(screen.getByTestId('filter-with-prices'))
    fireEvent.click(screen.getByTestId('filter-no-prices'))
    const clear = screen.getByTestId('book-price-filter-clear')
    expect(clear).toHaveTextContent('Clear Prices')
    expect(
      screen.getByTestId('open-in-prices').compareDocumentPosition(clear)
        & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy()

    fireEvent.click(clear)
    const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
    expect(params.get('withPrices')).toBeNull()
    expect(params.get('noPrices')).toBeNull()
    expect(screen.queryByTestId('book-price-filter-clear')).not.toBeInTheDocument()
  })

  it('does not show price statistics on the books page', () => {
    librarianState.current = true
    renderBooksPage('/titles?mostRecent=false')
    expect(screen.queryByTestId('price-statistics')).not.toBeInTheDocument()
  })
})

describe('BooksPage Recent Arrivals', () => {
  it('hides the chip and leaves the filter off on an empty Books URL', () => {
    renderBooksPage('/titles')
    expect(screen.queryByTestId('filter-most-recent')).not.toBeInTheDocument()
    expect(screen.queryByText('Recent Arrivals')).not.toBeInTheDocument()
    expect(lastBookFilters.current?.chips?.mostRecent).toBe(false)
  })

  it('still applies mostRecent from the URL', () => {
    renderBooksPage('/titles?mostRecent=true')
    expect(screen.queryByTestId('filter-most-recent')).not.toBeInTheDocument()
    expect(lastBookFilters.current?.chips?.mostRecent).toBe(true)
  })
})

describe('BooksPage library data age', () => {
  it('selecting a library does not turn Recent Arrivals on', () => {
    librarianState.current = true
    renderBooksPage('/titles')

    fireEvent.change(screen.getByTestId('filter-library-checked-older'), { target: { value: 'MSU' } })

    const location = screen.getByTestId('location').textContent ?? ''
    expect(location).toContain('libraryCheckedOlder=MSU')
    expect(location).toContain('libraryCheckedOlderDays=90')
    expect(location).not.toContain('mostRecent')
    expect(lastBookFilters.current).toMatchObject({
      libraryCheckedOlder: 'MSU',
      libraryCheckedOlderDays: 90,
    })
    expect(lastBookFilters.current?.chips?.mostRecent).toBe(false)
  })

  it('selecting a lookup error does not turn Recent Arrivals on', () => {
    librarianState.current = true
    renderBooksPage('/titles')

    fireEvent.change(screen.getByTestId('filter-library-lookup-error'), { target: { value: 'WCC' } })

    const location = screen.getByTestId('location').textContent ?? ''
    expect(location).toContain('libraryLookupError=WCC')
    expect(location).not.toContain('mostRecent')
    expect(location).not.toContain('libraryCheckedOlder=')
    expect(lastBookFilters.current).toMatchObject({
      libraryLookupError: 'WCC',
    })
    expect(lastBookFilters.current?.chips?.mostRecent).toBe(false)
  })
})

describe('BooksPage free text age', () => {
  it('turning the chip on does not turn Recent Arrivals on', () => {
    librarianState.current = true
    renderBooksPage('/titles')

    fireEvent.click(screen.getByTestId('filter-free-text-searched-older'))

    const location = screen.getByTestId('location').textContent ?? ''
    expect(location).toContain('freeTextSearchedOlderDays=90')
    expect(location).not.toContain('mostRecent')
    expect(lastBookFilters.current).toMatchObject({
      freeTextSearchedOlderDays: 90,
    })
    expect(lastBookFilters.current?.chips?.mostRecent).toBe(false)
  })
})

describe('BooksPage header actions', () => {
  it('puts Titles from Feed to the right of Add Title', () => {
    renderBooksPage('/titles')
    const add = screen.getByTestId('add-book')
    const feed = screen.getByTestId('books-from-feed')
    expect(add).toHaveTextContent('Add Title')
    expect(feed).toHaveTextContent('Titles from Feed')
    expect(add.compareDocumentPosition(feed) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })
})

describe('BooksPage library and free-text sections', () => {
  it('puts Item type above the libraries and titles those sections', () => {
    renderBooksPage('/titles')
    const itemType = screen.getByTestId('item-type-filters')
    const libraries = screen.getByTestId('book-library-filters')
    expect(itemType.compareDocumentPosition(libraries) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.getByTestId('book-library-filters-title')).toHaveTextContent('Libraries')
    expect(screen.getByTestId('book-free-text-filters-title')).toHaveTextContent('Free Online Text')
    expect(screen.queryByTestId('library-filter-clear')).not.toBeInTheDocument()
    expect(screen.queryByTestId('free-text-filter-clear')).not.toBeInTheDocument()
  })

  it('clears library chips and the library age filters', () => {
    renderBooksPage('/titles?ydlBook=true&libraryCheckedOlder=YDL&libraryLookupError=EMU')
    fireEvent.click(screen.getByTestId('library-filter-clear'))
    const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
    expect(params.get('ydlBook')).toBeNull()
    expect(params.get('libraryCheckedOlder')).toBeNull()
    expect(params.get('libraryLookupError')).toBeNull()
    expect(screen.queryByTestId('library-filter-clear')).not.toBeInTheDocument()
  })

  it('clears free online text chips and the age filter', () => {
    renderBooksPage('/titles?freeText=true&audio=true&withoutFreeTextUrls=true&freeTextSearchedOlderDays=30')
    const row = screen.getByTestId('book-type-filter-chips')
    expect(row).toContainElement(screen.getByTestId('filter-without-free-text-urls'))
    const clear = screen.getByTestId('free-text-filter-clear')
    expect(clear).toHaveTextContent('Clear free online text')
    fireEvent.click(clear)
    const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
    expect(params.get('freeText')).toBeNull()
    expect(params.get('audio')).toBeNull()
    expect(params.get('withoutFreeTextUrls')).toBeNull()
    expect(params.get('freeTextSearchedOlderDays')).toBeNull()
  })
})

describe('BooksPage Open in Prices', () => {
  it('hands current filters to /prices as a URL', () => {
    librarianState.current = true
    renderBooksPage('/titles?q=Initial&status=in-library')

    const link = screen.getByTestId('open-in-prices')
    expect(link).toHaveTextContent('Open in Prices')
    expect(link.closest('form')).toBeNull()
    expect(link).toHaveAttribute('href', '/prices?q=Initial&status=in-library')
    fireEvent.click(link)
    expect(screen.getByTestId('location')).toHaveTextContent('/prices?q=Initial&status=in-library')
  })
})

describe('BooksPage title filter', () => {
  it('does not search until Enter or the Search button', () => {
    renderBooksPage()

    const input = screen.getByTestId('books-title-filter')
    fireEvent.change(input, { target: { value: 'Initial' } })

    expect(screen.getByTestId('url-q').textContent).toBe('')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()
    expect(screen.getByTestId('book-row-2')).toBeInTheDocument()

    fireEvent.click(screen.getByTestId('books-search-button'))

    expect(screen.getByTestId('url-q')).toHaveTextContent('Initial')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()
    expect(screen.queryByTestId('book-row-2')).not.toBeInTheDocument()

    fireEvent.change(input, { target: { value: 'NoSuchTitleZZZ' } })
    expect(screen.getByTestId('url-q')).toHaveTextContent('Initial')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()

    fireEvent.keyDown(input, { key: 'Enter' })

    expect(screen.getByTestId('url-q')).toHaveTextContent('NoSuchTitleZZZ')
    expect(screen.queryByTestId('book-row-1')).not.toBeInTheDocument()
    expect(screen.queryByTestId('book-row-2')).not.toBeInTheDocument()
  })

  it('replaces a typed title when the URL query changes', () => {
    renderBooksPage('/titles?q=Initial')
    const input = screen.getByTestId('books-title-filter')
    expect(input).toHaveValue('Initial')

    fireEvent.change(input, { target: { value: 'Typed' } })
    expect(input).toHaveValue('Typed')

    fireEvent.click(screen.getByTestId('set-url-q'))
    expect(input).toHaveValue('FromUrl')
  })
})

describe('BooksPage reading difficulty filter', () => {
  it('ORs selected difficulties and treats a missing value as Unset', () => {
    renderBooksPage('/titles?readingDifficulty=children')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()
    expect(screen.queryByTestId('book-row-2')).not.toBeInTheDocument()
  })

  it('keeps Unset books when Unset is selected', () => {
    renderBooksPage('/titles?readingDifficulty=unset')
    expect(screen.queryByTestId('book-row-1')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-row-2')).toBeInTheDocument()
  })

  it('writes the selected chip into the URL', () => {
    renderBooksPage('/titles?mostRecent=false')
    fireEvent.click(screen.getByTestId('reading-difficulty-filter-children'))
    expect(screen.getByTestId('url-reading-difficulty')).toHaveTextContent('children')
  })
})

describe('BooksPage binding filter', () => {
  it('ORs selected bindings and treats a missing value as Unknown', () => {
    renderBooksPage('/titles?binding=HARDCOVER')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()
    expect(screen.queryByTestId('book-row-2')).not.toBeInTheDocument()
  })

  it('keeps Unknown titles when Unknown is selected', () => {
    renderBooksPage('/titles?binding=UNKNOWN')
    expect(screen.queryByTestId('book-row-1')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-row-2')).toBeInTheDocument()
  })

  it('writes the selected chip into the URL', () => {
    renderBooksPage('/titles?mostRecent=false')
    fireEvent.click(screen.getByTestId('binding-filter-library-binding'))
    expect(screen.getByTestId('url-binding')).toHaveTextContent('LIBRARY_BINDING')
  })
})

describe('BooksPage item type filter', () => {
  it('treats a missing item type as literature', () => {
    renderBooksPage('/titles?itemType=music')
    expect(screen.queryByTestId('book-row-1')).not.toBeInTheDocument()
    expect(screen.queryByTestId('book-row-2')).not.toBeInTheDocument()

    renderBooksPage('/titles?itemType=literature')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()
    expect(screen.getByTestId('book-row-2')).toBeInTheDocument()
  })

  it('writes the selected chip into the URL', () => {
    renderBooksPage('/titles?mostRecent=false')
    fireEvent.click(screen.getByTestId('item-type-filter-music'))
    expect(screen.getByTestId('url-item-type')).toHaveTextContent('music')
  })
})

describe('BooksPage mass part filter', () => {
  it('matches a stored part', () => {
    renderBooksPage('/titles?massPart=Kyrie')
    expect(screen.getByTestId('book-row-1')).toBeInTheDocument()
    expect(screen.queryByTestId('book-row-2')).not.toBeInTheDocument()
  })

  it('treats a missing list as Unset', () => {
    renderBooksPage('/titles?massPart=unset')
    expect(screen.queryByTestId('book-row-1')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-row-2')).toBeInTheDocument()
  })

  it('writes the selected chip into the URL', () => {
    renderBooksPage('/titles?mostRecent=false')
    fireEvent.click(screen.getByTestId('mass-part-filter-gloria'))
    expect(screen.getByTestId('url-mass-part')).toHaveTextContent('Gloria')
    fireEvent.click(screen.getByTestId('mass-part-filter-unset'))
    expect(screen.getByTestId('url-mass-part')).toHaveTextContent('Gloria,unset')
  })
})

describe('BooksPage status filter', () => {
  it('writes the selected status chip into the URL', () => {
    renderBooksPage('/titles?mostRecent=false')
    fireEvent.click(screen.getByTestId('status-filter-requested'))
    expect(screen.getByTestId('url-status')).toHaveTextContent('requested')
  })
})

describe('BooksPage favorite list filter', () => {
  it('lights up a list whose name contains a comma and sends that name', () => {
    favoriteState.current = {
      lists: [{ listName: 'ACLA, read in Pittsburgh', bookIds: [1], authorIds: [] }],
    }
    renderBooksPage('/titles?mostRecent=false')
    const chip = screen.getByTestId('favorite-filter-acla-read-in-pittsburgh')
    expect(chip).toHaveTextContent('1 ACLA, read in Pittsburgh')
    expect(chip.className).not.toContain('border-primary-500')

    fireEvent.click(chip)

    expect(screen.getByTestId('favorite-filter-acla-read-in-pittsburgh').className).toContain('border-primary-500')
    expect(lastBookFilters.current?.favoriteLists).toEqual(['ACLA, read in Pittsburgh'])
    const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
    expect(params.get('favoriteLists')).toBe(`~${encodeURIComponent('ACLA, read in Pittsburgh')}`)
    favoriteState.current = { lists: [] }
  })
})
