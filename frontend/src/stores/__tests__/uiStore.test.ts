// (c) Copyright 2025 by Muczynski
import { afterEach, describe, expect, it } from 'vitest'
import { useUiStore } from '@/stores/uiStore'
import { defaultAuthorChipFilters } from '@/utils/authorChipFilters'
import { defaultApplicationChipFilters } from '@/utils/applicationChipFilters'

describe('authorsChips defaults', () => {
  afterEach(() => {
    useUiStore.getState().clearAuthorsChips()
  })

  it('leaves Recent Arrivals off', () => {
    expect(useUiStore.getState().authorsChips.mostRecent).toBe(false)
    expect(defaultAuthorChipFilters.mostRecent).toBe(false)
  })

  it('leaves Recent Arrivals off when another chip is turned on', () => {
    useUiStore.getState().toggleAuthorsChip('withoutDescription')
    expect(useUiStore.getState().authorsChips.withoutDescription).toBe(true)
    expect(useUiStore.getState().authorsChips.mostRecent).toBe(false)
  })

  it('can turn Recent Arrivals on and off independently', () => {
    useUiStore.getState().toggleAuthorsChip('mostRecent')
    expect(useUiStore.getState().authorsChips.mostRecent).toBe(true)
    useUiStore.getState().toggleAuthorsChip('mostRecent')
    expect(useUiStore.getState().authorsChips.mostRecent).toBe(false)
  })

  it('can turn Recent Arrivals on while other chips are active', () => {
    useUiStore.getState().toggleAuthorsChip('withoutDescription')
    useUiStore.getState().toggleAuthorsChip('mostRecent')
    expect(useUiStore.getState().authorsChips.withoutDescription).toBe(true)
    expect(useUiStore.getState().authorsChips.mostRecent).toBe(true)
  })
})

describe('applicationsChips defaults', () => {
  afterEach(() => {
    useUiStore.getState().clearApplicationsChips()
    useUiStore.getState().setApplicationsSearchQuery('')
  })

  it('turns Needs approval on so the page opens as a review queue', () => {
    expect(useUiStore.getState().applicationsChips.needsApproval).toBe(true)
    expect(defaultApplicationChipFilters.needsApproval).toBe(true)
  })

  it('toggles chips independently', () => {
    useUiStore.getState().toggleApplicationsChip('approved')
    expect(useUiStore.getState().applicationsChips.approved).toBe(true)
    expect(useUiStore.getState().applicationsChips.needsApproval).toBe(true)
  })
})
