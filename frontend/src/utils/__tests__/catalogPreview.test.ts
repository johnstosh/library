// (c) Copyright 2025 by Muczynski
import { describe, expect, it } from 'vitest'
import { catalogPreviewText, musicCatalogPreview } from '@/utils/catalogPreview'

describe('musicCatalogPreview', () => {
  it('joins mass part and liturgical season when both are set', () => {
    expect(musicCatalogPreview(['Kyrie', ' Gloria '], ['Advent', 'Lent'])).toBe(
      'Mass part: Kyrie, Gloria · Liturgical season: Advent, Lent',
    )
  })

  it('shows whichever list is present', () => {
    expect(musicCatalogPreview(['Communion'], [])).toBe('Mass part: Communion')
    expect(musicCatalogPreview(null, ['Easter'])).toBe('Liturgical season: Easter')
    expect(musicCatalogPreview(['  '], [''])).toBe('')
  })
})

describe('catalogPreviewText', () => {
  it('uses reading difficulty for literature and art', () => {
    expect(catalogPreviewText({ itemType: 'literature', readingDifficulty: 'demanding' })).toBe(
      'Demanding — serious study; guide recommended',
    )
    expect(catalogPreviewText({ itemType: 'art', readingDifficulty: null })).toBe(
      'Unset — not yet reviewed',
    )
    expect(catalogPreviewText({ readingDifficulty: 'children' })).toBe('Children — kids / read-aloud')
  })

  it('replaces reading difficulty for music', () => {
    expect(
      catalogPreviewText({
        itemType: 'music',
        readingDifficulty: 'children',
        massPart: ['Kyrie'],
        liturgicalSeason: ['Advent'],
      }),
    ).toBe('Mass part: Kyrie · Liturgical season: Advent')
    expect(catalogPreviewText({ itemType: 'MUSIC', readingDifficulty: 'demanding' })).toBe('')
  })
})
