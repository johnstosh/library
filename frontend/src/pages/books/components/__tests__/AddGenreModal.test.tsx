// (c) Copyright 2025 by Muczynski
import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { AddGenreModal, describeAddGenreResult } from '../AddGenreModal'

describe('describeAddGenreResult', () => {
  it('reports how many titles gained the genre', () => {
    expect(
      describeAddGenreResult({ genre: 'marian', addedCount: 1, alreadyHadCount: 0, missingCount: 0 }),
    ).toBe('Added Marian to 1 title.')
    expect(
      describeAddGenreResult({ genre: 'marian', addedCount: 2, alreadyHadCount: 1, missingCount: 0 }),
    ).toBe('Added Marian to 2 titles. 1 already had it.')
  })

  it('says when every selected title already had the genre', () => {
    expect(
      describeAddGenreResult({ genre: 'prayer', addedCount: 0, alreadyHadCount: 3, missingCount: 0 }),
    ).toBe('Prayer was already on all 3 selected titles.')
  })
})

describe('AddGenreModal', () => {
  it('sends only the one genre the user picks', () => {
    const onConfirm = vi.fn()
    render(
      <AddGenreModal isOpen selectedCount={4} isSaving={false} onClose={() => {}} onConfirm={onConfirm} />,
    )

    fireEvent.click(screen.getByTestId('add-genre-chip-fiction'))
    fireEvent.click(screen.getByTestId('add-genre-chip-marian'))
    expect(screen.getByTestId('add-genre-chip-marian')).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByTestId('add-genre-chip-fiction')).toHaveAttribute('aria-pressed', 'false')
    fireEvent.click(screen.getByTestId('add-genre-confirm'))
    expect(onConfirm).toHaveBeenCalledWith('marian')
  })

  it('uses a wide popup and stacks six genres in each column', () => {
    render(
      <AddGenreModal isOpen selectedCount={2} isSaving={false} onClose={() => {}} onConfirm={() => {}} />,
    )

    expect(screen.getByTestId('add-genre-modal').className).toMatch(/max-w-4xl/)
    expect(screen.getByTestId('add-genre-chips').className).toMatch(/grid-rows-6/)
    expect(screen.getByTestId('add-genre-chips').className).not.toMatch(/overflow/)
  })
})
