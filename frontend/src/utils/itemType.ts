// (c) Copyright 2025 by Muczynski
import { ItemType } from '@/types/enums'

export const ITEM_TYPE_FILTER_VALUES: ItemType[] = [
  ItemType.MUSIC,
  ItemType.LITERATURE,
  ItemType.ART,
]

export const ITEM_TYPE_FILTER_LABELS: Record<ItemType, string> = {
  [ItemType.MUSIC]: 'Music',
  [ItemType.LITERATURE]: 'Literature',
  [ItemType.ART]: 'Art',
}

const KNOWN = new Set<string>(ITEM_TYPE_FILTER_VALUES)

/** Unique known item types from `itemType=music,literature`. Unknown tokens are ignored. */
export function itemTypesFromSearchParams(params: URLSearchParams): ItemType[] {
  const raw = params.get('itemType')
  if (!raw) return []
  const selected: ItemType[] = []
  for (const part of raw.split(',')) {
    const token = part.trim().toLowerCase()
    if (KNOWN.has(token) && !selected.includes(token as ItemType)) {
      selected.push(token as ItemType)
    }
  }
  return selected
}
