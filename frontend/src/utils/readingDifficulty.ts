// (c) Copyright 2025 by Muczynski
import { ReadingDifficulty } from '@/types/enums'

/** Enum keys in form order, with Unset last so empty books can be included. */
export const READING_DIFFICULTY_FILTER_VALUES: ReadingDifficulty[] = [
  ReadingDifficulty.CHILDREN,
  ReadingDifficulty.ACCESSIBLE,
  ReadingDifficulty.MODERATE,
  ReadingDifficulty.DEMANDING,
  ReadingDifficulty.ADVANCED,
  ReadingDifficulty.UNSET,
]

/** Short chip labels. The book preview uses the longer editor wording. */
export const READING_DIFFICULTY_FILTER_LABELS: Record<ReadingDifficulty, string> = {
  [ReadingDifficulty.CHILDREN]: 'Children',
  [ReadingDifficulty.ACCESSIBLE]: 'Accessible',
  [ReadingDifficulty.MODERATE]: 'Moderate',
  [ReadingDifficulty.DEMANDING]: 'Demanding',
  [ReadingDifficulty.ADVANCED]: 'Advanced',
  [ReadingDifficulty.UNSET]: 'Unset',
}

/** Full wording from the book editor combo box. */
export const READING_DIFFICULTY_DISPLAY_LABELS: Record<ReadingDifficulty, string> = {
  [ReadingDifficulty.CHILDREN]: 'Children — kids / read-aloud',
  [ReadingDifficulty.ACCESSIBLE]: 'Accessible — clear for teens & adults',
  [ReadingDifficulty.MODERATE]: 'Moderate — takes patience; notes help',
  [ReadingDifficulty.DEMANDING]: 'Demanding — serious study; guide recommended',
  [ReadingDifficulty.ADVANCED]: 'Advanced — steep; best with direction',
  [ReadingDifficulty.UNSET]: 'Unset — not yet reviewed',
}

const KNOWN_KEYS = new Set<string>(READING_DIFFICULTY_FILTER_VALUES)

export function isReadingDifficultyKey(value: string): value is ReadingDifficulty {
  return KNOWN_KEYS.has(value)
}

/** null, blank, and unknown values count as Unset, matching other book pages. */
export function normalizeReadingDifficulty(
  value: string | null | undefined,
): ReadingDifficulty {
  if (!value || value.trim() === '') return ReadingDifficulty.UNSET
  const key = value.trim().toLowerCase()
  return isReadingDifficultyKey(key) ? key : ReadingDifficulty.UNSET
}

/** Full editor wording for a book preview. Null, blank, and unknown map to Unset. */
export function readingDifficultyLabel(value: string | null | undefined): string {
  return READING_DIFFICULTY_DISPLAY_LABELS[normalizeReadingDifficulty(value)]
}

export function readingDifficultiesFromSearchParams(params: URLSearchParams): ReadingDifficulty[] {
  const raw = params.get('readingDifficulty')
  if (!raw) return []
  const seen = new Set<ReadingDifficulty>()
  const selected: ReadingDifficulty[] = []
  for (const part of raw.split(',')) {
    const key = part.trim().toLowerCase()
    if (!isReadingDifficultyKey(key) || seen.has(key)) continue
    seen.add(key)
    selected.push(key)
  }
  return selected
}

export function matchesReadingDifficultyFilter(
  value: string | null | undefined,
  selected: string[],
): boolean {
  if (!selected.length) return true
  return selected.includes(normalizeReadingDifficulty(value))
}

export function applyReadingDifficultyFilter<T extends { readingDifficulty?: string | null }>(
  books: T[],
  selected: string[],
): T[] {
  if (!selected.length) return books
  return books.filter((book) => matchesReadingDifficultyFilter(book.readingDifficulty, selected))
}
