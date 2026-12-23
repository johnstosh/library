// (c) Copyright 2025 by Muczynski
import { useQuery } from '@tanstack/react-query'
import { api } from './client'

/** Distinct mass-part names for the catalog filter chips. */
export function useBookMassParts() {
  return useQuery({
    queryKey: ['book-mass-parts'],
    queryFn: () => api.get<string[]>('/books/mass-parts', { requireAuth: false }),
    staleTime: 1000 * 60,
  })
}
