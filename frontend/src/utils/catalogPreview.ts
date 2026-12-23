// (c) Copyright 2025 by Muczynski
import { readingDifficultyLabel } from '@/utils/readingDifficulty'

export interface CatalogPreviewBook {
  itemType?: string | null
  readingDifficulty?: string | null
  massPart?: readonly string[] | null
  liturgicalSeason?: readonly string[] | null
}

export function isMusicItem(itemType?: string | null): boolean {
  return (itemType ?? '').trim().toLowerCase() === 'music'
}

/** Additional authors shown when the representative author is blank. */
const PREVIEW_ADDITIONAL_AUTHOR_LIMIT = 2

function listed(values?: readonly string[] | null): string[] {
  if (!values) return []
  const kept: string[] = []
  for (const value of values) {
    const trimmed = value?.trim()
    if (trimmed) kept.push(trimmed)
  }
  return kept
}

/**
 * Name under a title. A set author is used as stored.
 * A blank author shows the first additional authors, with "..." when more remain.
 */
export function previewAuthorCredit(
  author?: string | null,
  additionalAuthors?: readonly string[] | null,
): string {
  const name = author?.trim() ?? ''
  if (name) return name
  const extras = listed(additionalAuthors)
  if (extras.length === 0) return ''
  const shown = extras.slice(0, PREVIEW_ADDITIONAL_AUTHOR_LIMIT)
  const text = shown.join(' · ')
  return extras.length > shown.length ? `${text}...` : text
}

/** Mass part, liturgical season, or both. Empty when a music title has neither. */
export function musicCatalogPreview(
  massPart?: readonly string[] | null,
  liturgicalSeason?: readonly string[] | null,
): string {
  const parts: string[] = []
  const mass = listed(massPart)
  const season = listed(liturgicalSeason)
  if (mass.length > 0) parts.push(`Mass part: ${mass.join(', ')}`)
  if (season.length > 0) parts.push(`Liturgical season: ${season.join(', ')}`)
  return parts.join(' · ')
}

/**
 * Third line under a title. Music shows Mass part and/or Liturgical season.
 * Every other item type shows reading difficulty.
 */
export function catalogPreviewText(book: CatalogPreviewBook): string {
  if (isMusicItem(book.itemType)) {
    return musicCatalogPreview(book.massPart, book.liturgicalSeason)
  }
  return readingDifficultyLabel(book.readingDifficulty)
}
