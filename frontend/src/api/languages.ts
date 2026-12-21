// (c) Copyright 2025 by Muczynski
import { useQuery } from '@tanstack/react-query'
import { api } from './client'

/** Distinct language names for the catalog filter chips. */
export function useBookLanguages() {
  return useQuery({
    queryKey: ['book-languages'],
    queryFn: () => api.get<string[]>('/books/languages', { requireAuth: false }),
    staleTime: 1000 * 60,
  })
}
