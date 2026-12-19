// (c) Copyright 2025 by Muczynski
import { QueryClient } from '@tanstack/react-query'

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 1000 * 60 * 5, // 5 minutes default
      gcTime: 1000 * 60 * 30, // 30 minutes garbage collection
      retry: 1,
      refetchOnWindowFocus: false,
      refetchOnMount: 'always',
    },
    mutations: {
      retry: 0,
    },
  },
})

// Query key factory pattern
export const queryKeys = {
  books: {
    all: ['books'] as const,
    count: () => [...queryKeys.books.all, 'count'] as const,
    summaries: () => [...queryKeys.books.all, 'summaries'] as const,
    filterSummaries: (filter: string) => [...queryKeys.books.all, 'filterSummaries', filter] as const,
    filteredSummaries: (query: string) => [...queryKeys.books.all, 'filteredSummaries', query] as const,
    labelSummaries: (labels: string[]) => [...queryKeys.books.all, 'labelSummaries', labels.slice().sort().join(',')] as const,
    byIds: (ids: number[], filter?: string) => [...queryKeys.books.all, 'byIds', ids.join(','), filter] as const,
    list: (filter?: string) => [...queryKeys.books.all, 'list', filter] as const,
    detail: (id: number) => [...queryKeys.books.all, 'detail', id] as const,
    photos: (id: number) => [...queryKeys.books.all, id, 'photos'] as const,
  },
  authors: {
    all: ['authors'] as const,
    count: () => [...queryKeys.authors.all, 'count'] as const,
    summaries: () => [...queryKeys.authors.all, 'summaries'] as const,
    filterSummaries: (filter: string) => [...queryKeys.authors.all, 'filterSummaries', filter] as const,
    filteredSummaries: (query: string) => [...queryKeys.authors.all, 'filteredSummaries', query] as const,
    byIds: (ids: number[], filter?: string) => [...queryKeys.authors.all, 'byIds', ids.join(','), filter] as const,
    availability: () => [...queryKeys.authors.all, 'availability'] as const,
    list: (filter?: string) => [...queryKeys.authors.all, 'list', filter] as const,
    detail: (id: number) => [...queryKeys.authors.all, 'detail', id] as const,
    photos: (id: number) => [...queryKeys.authors.all, id, 'photos'] as const,
    books: (id: number) => [...queryKeys.authors.all, id, 'books'] as const,
  },
  branches: {
    all: ['branches'] as const,
    list: () => [...queryKeys.branches.all, 'list'] as const,
    detail: (id: number) => [...queryKeys.branches.all, 'detail', id] as const,
  },
  loans: {
    all: ['loans'] as const,
    list: (showAll?: boolean) => [...queryKeys.loans.all, 'list', showAll] as const,
    detail: (id: number) => [...queryKeys.loans.all, 'detail', id] as const,
    titleLoaned: (bookId: number) => [...queryKeys.loans.all, 'title-loaned', bookId] as const,
  },
  users: {
    all: ['users'] as const,
    me: () => [...queryKeys.users.all, 'me'] as const,
    list: () => [...queryKeys.users.all, 'list'] as const,
    detail: (id: number) => [...queryKeys.users.all, 'detail', id] as const,
  },
  photos: {
    all: ['photos'] as const,
    summaries: () => [...queryKeys.photos.all, 'summaries'] as const,
    byIds: (ids: number[]) => [...queryKeys.photos.all, 'byIds', ids.join(',')] as const,
    detail: (id: number) => [...queryKeys.photos.all, 'detail', id] as const,
    exportList: () => [...queryKeys.photos.all, 'exportList'] as const, // deprecated: use summaries + detail
    exportStats: () => [...queryKeys.photos.all, 'exportStats'] as const,
    book: (bookId: number) => [...queryKeys.photos.all, 'book', bookId] as const,
    author: (authorId: number) => [...queryKeys.photos.all, 'author', authorId] as const,
  },
  libraryCards: {
    all: ['library-cards'] as const,
    me: () => [...queryKeys.libraryCards.all, 'me'] as const,
    designs: () => [...queryKeys.libraryCards.all, 'designs'] as const,
    applications: () => [...queryKeys.libraryCards.all, 'applications'] as const,
  },
  settings: {
    all: ['settings'] as const,
    global: () => [...queryKeys.settings.all, 'global'] as const,
  },
  favorites: {
    all: ['favorites'] as const,
    summary: () => [...queryKeys.favorites.all, 'summary'] as const,
    item: (itemType: string, itemId: number) => [...queryKeys.favorites.all, 'item', itemType, itemId] as const,
    stats: () => [...queryKeys.favorites.all, 'stats'] as const,
  },
  prices: {
    all: ['prices'] as const,
    summaries: () => [...queryKeys.prices.all, 'summaries'] as const,
    byIds: (ids: number[]) => [...queryKeys.prices.all, 'byIds', ids.join(',')] as const,
    detail: (id: number) => [...queryKeys.prices.all, 'detail', id] as const,
    list: () => [...queryKeys.prices.all, 'list'] as const,
  },
  sellers: {
    all: ['sellers'] as const,
    list: () => [...queryKeys.sellers.all, 'list'] as const,
    detail: (id: number) => [...queryKeys.sellers.all, 'detail', id] as const,
  },
  mailingLists: {
    all: ['mailingLists'] as const,
    subscriptions: () => [...queryKeys.mailingLists.all, 'subscriptions'] as const,
  },
}
