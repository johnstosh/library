// (c) Copyright 2025 by Muczynski
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { CATALOG_PAGE_SIZE } from '@/api/byIds'
import { PricesPage } from '../PricesPage'

vi.mock('@/api/languages', () => ({
  useBookLanguages: () => ({ data: ['English', 'Latin'] }),
}))

vi.mock('@/api/massParts', () => ({
  useBookMassParts: () => ({ data: ['Gloria', 'Kyrie'] }),
}))
import { useAuthStore } from '@/stores/authStore'
import type { BookDto, BookPriceDto } from '@/types/dtos'

const { prices, books, filterBooks, priceHooks } = vi.hoisted(() => {
  const books: BookDto[] = [
    {
      id: 1,
      title: 'Pride and Prejudice',
      author: 'Jane Austen',
      status: 'ACTIVE',
      lastModified: '2026-01-01T00:00:00',
      locNumber: 'PR4034 .P7',
      desireToPurchase: 10,
      massPart: ['Kyrie'],
    },
    {
      id: 2,
      title: 'Expensive Tome',
      author: 'Someone',
      status: 'ACTIVE',
      lastModified: '2026-01-01T00:00:00',
      desireToPurchase: 1,
      massPart: ['Gloria Patri'],
    },
    {
      id: 3,
      title: 'Missing Listing',
      author: 'Unknown',
      status: 'ACTIVE',
      lastModified: '2026-01-01T00:00:00',
    },
    {
      id: 4,
      title: 'Rate Limited Book',
      author: 'Someone',
      status: 'ACTIVE',
      lastModified: '2026-01-01T00:00:00',
      desireToPurchase: 10,
    },
  ]
  const prices: BookPriceDto[] = [
    {
      id: 11,
      bookId: 1,
      bookTitle: 'Pride and Prejudice',
      author: 'Jane Austen',
      cover: 'HARDCOVER',
      priceDollars: 4.86,
      shippingDollars: 0,
      totalDollars: 4.86,
      condition: 'Used - Good',
      lookedUpAt: '2026-09-10T12:00:00',
      detailsUrl: 'https://www.abebooks.com/pride/bd',
    },
    {
      id: 12,
      bookId: 2,
      bookTitle: 'Expensive Tome',
      author: 'Someone',
      cover: 'SOFTCOVER',
      priceDollars: 40,
      shippingDollars: 5,
      totalDollars: 45,
      condition: 'Used - Very good',
      lookedUpAt: '2026-09-10T12:00:00',
    },
    {
      id: 13,
      bookId: 3,
      bookTitle: 'Missing Listing',
      author: 'Unknown',
      cover: 'HARDCOVER',
      priceDollars: null,
      shippingDollars: null,
      totalDollars: null,
      lookupError: 'No matching listing',
      lookedUpAt: '2026-09-10T12:00:00',
      detailsUrl: 'https://www.abebooks.com/servlet/SearchResults?tn=Missing',
    },
    {
      id: 15,
      bookId: 4,
      bookTitle: 'Rate Limited Book',
      author: 'Someone',
      cover: 'HARDCOVER',
      priceDollars: null,
      shippingDollars: null,
      totalDollars: null,
      lookupError: 'AbeBooks rate limited',
      lookedUpAt: '2026-09-10T12:00:00',
      detailsUrl: 'https://www.abebooks.com/servlet/SearchResults?tn=Rate',
    },
    {
      id: 14,
      bookId: 1,
      bookTitle: 'Pride and Prejudice',
      author: 'Jane Austen',
      cover: 'UNKNOWN',
      priceDollars: 6,
      shippingDollars: 0,
      totalDollars: 6,
      condition: 'Used - Good',
      lookedUpAt: '2026-09-10T12:00:00',
    },
  ]
  function isSaved(price: BookPriceDto) {
    return price.priceDollars != null && !price.lookupError
  }
  function isErrorRow(price: BookPriceDto) {
    const err = price.lookupError?.trim()
    return Boolean(err) && err !== 'No matching listing'
  }
  function filterBooks(filters?: {
    q?: string
    desireToPurchase?: readonly (string | number)[]
    massParts?: readonly string[]
    chips?: { withPrices?: boolean; noPrices?: boolean; lookupErrors?: boolean }
  }) {
    if (!filters) return books
    const q = (filters.q ?? '').trim().toLowerCase()
    const desires = filters.desireToPurchase ?? []
    const massParts = (filters.massParts ?? []).map((part) => part.toLowerCase())
    const chips = filters.chips
    return books.filter((book) => {
      if (q) {
        const title = (book.title ?? '').toLowerCase()
        const author = (book.author ?? '').toLowerCase()
        if (!title.includes(q) && !author.includes(q)) return false
      }
      if (desires.length > 0) {
        const value = book.desireToPurchase
        const match = value == null
          ? desires.some((item) => String(item).toLowerCase() === 'unset')
          : desires.includes(value)
        if (!match) return false
      }
      if (massParts.length > 0) {
        const stored = (book.massPart ?? []).map((part) => part.toLowerCase())
        const match = massParts.some((part) =>
          part === 'unset' ? stored.length === 0 : stored.includes(part),
        )
        if (!match) return false
      }
      if (chips?.withPrices || chips?.noPrices || chips?.lookupErrors) {
        const rows = prices.filter((price) => price.bookId === book.id)
        const saved = rows.some(isSaved)
        if (chips.withPrices && !saved) return false
        if (chips.noPrices && saved) return false
        if (chips.lookupErrors && !rows.some(isErrorRow)) return false
      }
      return true
    })
  }
  return {
    prices,
    books,
    filterBooks,
    priceHooks: {
      options: undefined as { pageSize?: number } | undefined,
      fetching: false,
      loadMore: vi.fn(),
      total: null as number | null,
      filters: undefined as {
        chips?: { withoutGenres?: boolean }
        itemTypes?: readonly string[]
        massParts?: readonly string[]
      } | undefined,
    },
  }
})

vi.mock('@/api/prices', () => ({
  usePrices: (options?: any) => ({
    data: prices,
    isLoading: false,
    isFetching: priceHooks.fetching,
    isPlaceholderData: false,
    error: null,
  }),
}))

vi.mock('@/api/books', () => ({
  useFilteredBookIds: (filters?: Parameters<typeof filterBooks>[0], options?: { pageSize?: number }) => {
    priceHooks.options = options
    priceHooks.filters = filters
    const data = filterBooks(filters)
    const pageSize = options?.pageSize
    const window = pageSize == null ? data : data.slice(0, pageSize)
    const total = priceHooks.total ?? data.length
    return {
      ids: window.map((book) => book.id),
      total,
      hasMore: pageSize != null && total > window.length,
      loadMore: priceHooks.loadMore,
      isLoadingMore: false,
      isLoading: false,
      isFetching: false,
      error: null,
    }
  },
  useBookCount: () => ({ data: { count: 12 } }),
}))

vi.mock('@/api/branches', () => ({
  useBranches: () => ({
    data: [{ id: 1, branchName: 'St. Martin de Porres', librarySystemName: 'Sacred Heart Library System' }],
  }),
}))

vi.mock('@/api/favorites', () => ({
  useFavoriteSummary: () => ({ data: { lists: [] } }),
  favoriteListChips: () => [],
  favoriteItemIdsForLists: () => new Set(),
  listNameToTestId: (name: string) => name,
}))

function LocationProbe() {
  const location = useLocation()
  return <div data-test="location">{`${location.pathname}${location.search}`}</div>
}

function pricesTree(path = '/prices') {
  return (
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={[path]}>
      <PricesPage />
      <LocationProbe />
    </MemoryRouter>
    </QueryClientProvider>
  )
}

function renderPrices(path = '/prices') {
  return render(pricesTree(path))
}

function nearBottom(scrollY: number) {
  Object.defineProperty(window, 'innerHeight', { configurable: true, value: 800 })
  Object.defineProperty(window, 'scrollY', { configurable: true, writable: true, value: scrollY })
  Object.defineProperty(document.documentElement, 'scrollHeight', {
    configurable: true,
    value: scrollY + 800 + 100,
  })
}

afterEach(() => {
  priceHooks.fetching = false
  priceHooks.total = null
  priceHooks.filters = undefined
  priceHooks.loadMore.mockClear()
  useAuthStore.setState({ user: null, isAuthenticated: false })
})

describe('PricesPage No genres', () => {
  it('shows the librarian chip with the genre filters', async () => {
    useAuthStore.setState({
      user: { id: 1, username: 'librarian', authority: 'LIBRARIAN' },
      isAuthenticated: true,
      isLoading: false,
    })
    renderPrices('/prices?labels=fiction')

    const chip = screen.getByTestId('filter-without-genres')
    expect(screen.getByTestId('book-label-filters')).toContainElement(chip)
    expect(chip).toHaveTextContent('No genres')

    fireEvent.click(chip)

    await waitFor(() => {
      const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
      expect(params.get('withoutGenres')).toBe('true')
      expect(params.get('labels')).toBeNull()
    })
    expect(priceHooks.filters?.chips?.withoutGenres).toBe(true)
  })
})

describe('PricesPage', () => {
  it('uses Search on the title filter like Books and Search', () => {
    renderPrices('/prices')
    expect(screen.getByTestId('prices-search-button')).toHaveTextContent('Search')
  })

  it('links to sellers whose extra book is cheaper than the first book', () => {
    renderPrices('/prices')
    expect(screen.getByTestId('find-multi-book-discounts')).toHaveAttribute('href', '/sellers?multiBook=1')
  })

  it('reports books in the table, search results, the library system, and price rows', () => {
    renderPrices('/prices')
    expect(screen.getByTestId('table-count')).toHaveTextContent('4 titles in this table')
    expect(screen.getByTestId('search-results-count')).toHaveTextContent('4 titles in the search results')
    expect(screen.getByTestId('database-count')).toHaveTextContent('12 titles in the Sacred Heart Library System')
    expect(screen.getByTestId('price-row-count')).toHaveTextContent('5 prices in this table')
    expect(screen.getByText('Showing 4 titles')).toBeInTheDocument()
    expect(screen.queryByTestId('prices-load-more')).not.toBeInTheDocument()
    expect(priceHooks.options).toEqual({ pageSize: CATALOG_PAGE_SIZE })
  })

  it('reports cheapest-cover totals and threshold counts at the bottom of the page', () => {
    renderPrices('/prices')
    expect(screen.getByTestId('price-statistics')).toHaveTextContent('Price statistics')
    expect(screen.getByTestId('price-stats-total-cost')).toHaveTextContent('$49.86')
    expect(screen.getByTestId('price-stats-over-20')).toHaveTextContent('1')
    expect(screen.getByTestId('price-stats-over-40')).toHaveTextContent('1')
    expect(screen.getByTestId('price-stats-over-80')).toHaveTextContent('0')
    expect(screen.getByTestId('price-stats-total-books')).toHaveTextContent('4')
    expect(screen.getByTestId('price-stats-without-prices')).toHaveTextContent('2')
  })

  it('renders listings and filters by max total', () => {
    renderPrices('/prices')

    expect(screen.getByTestId('price-total-11')).toHaveTextContent('$4.86')
    expect(screen.getByTestId('price-total-12')).toHaveTextContent('$45.00')

    expect(screen.getByTestId('book-price-filters-title')).toHaveTextContent('Prices')
    expect(screen.queryByTestId('open-in-prices')).not.toBeInTheDocument()
    expect(screen.queryByTestId('filter-most-recent')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-library-filters-title')).toHaveTextContent('Libraries')
    expect(screen.getByTestId('book-free-text-filters-title')).toHaveTextContent('Free Online Text')
    expect(
      screen.getByTestId('item-type-filters').compareDocumentPosition(screen.getByTestId('book-filter-ydl'))
        & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy()
    expect(screen.getByTestId('filter-with-prices')).toHaveTextContent('Titles with Pricing')
    expect(screen.getByTestId('filter-no-prices')).toHaveTextContent('Titles without Pricing')
    expect(screen.getByTestId('filter-price-older')).toBeInTheDocument()
    expect(screen.getByTestId('filter-library-checked-older')).toHaveValue('')
    expect(screen.getByTestId('filter-library-checked-older-days')).toBeDisabled()
    expect(screen.getByTestId('filter-library-lookup-error')).toHaveValue('')
    expect(screen.getByTestId('filter-lookup-errors')).toHaveTextContent('Lookup Errors')
    expect(screen.getByTestId('filter-price-recent')).toBeInTheDocument()
    expect(screen.getByTestId('filter-price-recent-hours')).toBeInTheDocument()
    expect(screen.getByTestId('desire-to-purchase-filters')).toHaveTextContent('Desire to Purchase')
    expect(screen.getByTestId('open-in-books')).toHaveTextContent('Open in Titles')
    expect(screen.getByTestId('open-in-books')).toHaveAttribute('href', '/titles')

    fireEvent.change(screen.getByTestId('prices-max-total'), { target: { value: '10' } })

    expect(screen.getByTestId('price-total-11')).toBeInTheDocument()
    expect(screen.queryByTestId('price-total-12')).not.toBeInTheDocument()
    expect(screen.getByTestId('price-stats-total-cost')).toHaveTextContent('$49.86')
    expect(screen.getByTestId('price-stats-total-books')).toHaveTextContent('4')
  })

  it('filters by looked up recently (old query params ignored)', () => {
    renderPrices('/prices?recent=true&recentHours=6&hardcover=true')
    const chip = screen.getByTestId('filter-price-recent')
    expect(chip).toHaveTextContent('Looked up recently')
    // active state is on the plain chip button itself (no FilterChip chrome)
    expect(chip).toHaveClass('bg-primary-600')
    expect(chip).toHaveClass('border-primary-600')
  })

  it('withPrices keeps books that have a usable listing', () => {
    renderPrices('/prices?withPrices=true')
    expect(screen.getByTestId('price-total-11')).toBeInTheDocument()
    expect(screen.getByTestId('price-total-12')).toBeInTheDocument()
    expect(screen.getByTestId('price-total-14')).toBeInTheDocument()
    expect(screen.queryByTestId('price-status-13')).not.toBeInTheDocument()
  })

  it('noPrices keeps No matching listing rows and hides real listings', () => {
    renderPrices('/prices?noPrices=true')
    expect(screen.queryByTestId('price-total-11')).not.toBeInTheDocument()
    expect(screen.queryByTestId('price-total-12')).not.toBeInTheDocument()
    expect(screen.getByTestId('price-status-13')).toHaveTextContent('No matching listing')
    expect(screen.getByTestId('price-listing-13')).toHaveTextContent('Search')
    expect(screen.getByTestId('price-status-15')).toHaveTextContent('AbeBooks rate limited')
  })

  it('lookupErrors keeps rate-limited rows and hides No matching listing', () => {
    renderPrices('/prices?lookupErrors=true')
    expect(screen.getByTestId('price-status-15')).toHaveTextContent('AbeBooks rate limited')
    expect(screen.queryByTestId('price-status-13')).not.toBeInTheDocument()
    expect(screen.queryByTestId('price-total-11')).not.toBeInTheDocument()
  })

  it('puts lookup status in the Status column and listing URL in Listing', () => {
    renderPrices('/prices')
    expect(screen.getByTestId('price-status-11')).toHaveTextContent('—')
    expect(screen.getByTestId('price-listing-11')).toHaveTextContent('AbeBooks')
    expect(screen.getByTestId('price-listing-11')).toHaveAttribute(
      'href',
      'https://www.abebooks.com/pride/bd',
    )
    expect(screen.getByTestId('price-status-13')).toHaveTextContent('No matching listing')
    expect(screen.getByTestId('price-listing-13')).toHaveTextContent('Search')
    expect(screen.getByTestId('price-listing-13')).toHaveAttribute(
      'href',
      'https://www.abebooks.com/servlet/SearchResults?tn=Missing',
    )
  })

  it('price statistics follow the current book filters', () => {
    renderPrices('/prices?q=Pride')
    expect(screen.getByTestId('price-stats-total-cost')).toHaveTextContent('$4.86')
    expect(screen.getByTestId('price-stats-over-20')).toHaveTextContent('0')
    expect(screen.getByTestId('price-stats-total-books')).toHaveTextContent('1')
    expect(screen.getByTestId('price-stats-without-prices')).toHaveTextContent('0')
  })

  it('filters by item type and copies it to Titles', async () => {
    renderPrices('/prices?itemType=music')
    expect(screen.getByTestId('item-type-filter-music')).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByTestId('item-type-filters')).toHaveTextContent('Item type')
    expect(priceHooks.filters?.itemTypes).toEqual(['music'])

    fireEvent.click(screen.getByTestId('item-type-filter-art'))

    await waitFor(() => {
      const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
      expect(params.get('itemType')).toBe('music,art')
    })
    expect(screen.getByTestId('open-in-books')).toHaveAttribute(
      'href',
      expect.stringContaining('itemType=music'),
    )
    expect(screen.getByTestId('open-in-books').getAttribute('href')).toContain('art')
  })

  it('filters by mass part, including Unset, and copies it to Titles', async () => {
    renderPrices('/prices?massPart=Kyrie')
    expect(screen.getByTestId('mass-part-filter-kyrie')).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByTestId('mass-part-filters')).toHaveTextContent('Mass part')
    expect(screen.getByTestId('mass-part-filter-unset')).toHaveTextContent('Unset')
    expect(priceHooks.filters?.massParts).toEqual(['Kyrie'])
    expect(screen.getByTestId('price-total-11')).toBeInTheDocument()
    expect(screen.queryByTestId('price-total-12')).not.toBeInTheDocument()

    fireEvent.click(screen.getByTestId('mass-part-filter-unset'))

    await waitFor(() => {
      const params = new URLSearchParams(screen.getByTestId('location').textContent?.split('?')[1])
      expect(params.get('massPart')).toBe('Kyrie,unset')
    })
    expect(screen.getByTestId('open-in-books').getAttribute('href')).toContain('massPart=Kyrie')
    expect(screen.getByTestId('open-in-books').getAttribute('href')).toContain('unset')
  })

  it('filters by Desire to Purchase like Reading Difficulty', () => {
    renderPrices('/prices?desireToPurchase=10')
    expect(screen.getByTestId('price-total-11')).toBeInTheDocument()
    expect(screen.getByTestId('price-status-15')).toBeInTheDocument()
    expect(screen.queryByTestId('price-total-12')).not.toBeInTheDocument()
    expect(screen.queryByTestId('price-status-13')).not.toBeInTheDocument()
  })

  it('Open in Titles copies current filters as a URL', () => {
    renderPrices('/prices?q=Pride&status=in-library&lookupErrors=true')
    const link = screen.getByTestId('open-in-books')
    expect(link.tagName).toBe('A')
    expect(link).toHaveAttribute(
      'href',
      '/titles?q=Pride&status=in-library&lookupErrors=true',
    )
  })

  it('does not load the next 100 while the current prices are still loading', () => {
    priceHooks.total = 250
    priceHooks.fetching = true
    nearBottom(0)
    const view = renderPrices('/prices')
    const button = screen.getByTestId('prices-load-more')
    expect(button).toBeDisabled()

    for (let i = 0; i < 6; i++) fireEvent.scroll(window)
    expect(priceHooks.loadMore).not.toHaveBeenCalled()

    priceHooks.fetching = false
    view.rerender(pricesTree('/prices'))
    priceHooks.loadMore.mockClear()
    nearBottom(100)
    for (let i = 0; i < 6; i++) fireEvent.scroll(window)
    expect(priceHooks.loadMore).toHaveBeenCalledTimes(1)
  })
})
