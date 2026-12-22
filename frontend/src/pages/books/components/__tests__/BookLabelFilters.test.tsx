// (c) Copyright 2025 by Muczynski
import { fireEvent, render, screen } from '@testing-library/react'
import { vi } from 'vitest'
import {
  BookLabelFilters,
  formatBookLabel,
  GenreChips,
  standardGenresFrom,
} from '../BookLabelFilters'

describe('formatBookLabel', () => {
  it('uses title case and special names instead of slugs', () => {
    expect(formatBookLabel('childrens')).toBe("Children's")
    expect(formatBookLabel('read-aloud')).toBe('Read Aloud')
    expect(formatBookLabel('slice-of-life')).toBe('Slice of Life')
    expect(formatBookLabel('talking-animals')).toBe('Talking Animals')
    expect(formatBookLabel('hagiography')).toBe('Hagiography')
    expect(formatBookLabel('marian')).toBe('Marian')
    expect(formatBookLabel('fiction')).toBe('Fiction')
  })
})

describe('BookLabelFilters', () => {
  it('lists genres alphabetically so phones wrap in A–Z order', () => {
    render(
      <BookLabelFilters
        selectedLabels={[]}
        onToggleLabel={() => {}}
        onClearLabels={() => {}}
      />,
    )

    const wrap = screen.getByTestId('label-filter-wrap')
    const labels = Array.from(wrap.querySelectorAll('button')).map((button) => button.textContent)
    const sorted = [...labels].sort((a, b) => a!.localeCompare(b!))
    expect(labels).toEqual(sorted)
    expect(labels.slice(0, 3)).toEqual(['Adult', 'Adventure', 'Biography'])
  })

  it('shows user-facing names on chips while keeping slug test ids', () => {
    render(
      <BookLabelFilters
        selectedLabels={[]}
        onToggleLabel={() => {}}
        onClearLabels={() => {}}
      />,
    )

    expect(screen.getByTestId('label-filter-childrens')).toHaveTextContent("Children's")
    expect(screen.getByTestId('label-filter-read-aloud')).toHaveTextContent('Read Aloud')
    expect(screen.getByTestId('label-filter-slice-of-life')).toHaveTextContent('Slice of Life')
    expect(screen.getByTestId('label-filter-talking-animals')).toHaveTextContent('Talking Animals')
    expect(screen.getByTestId('label-filter-hagiography')).toHaveTextContent('Hagiography')
  })

  it('hides No genres from patrons', () => {
    render(
      <BookLabelFilters
        selectedLabels={[]}
        onToggleLabel={() => {}}
        onClearLabels={() => {}}
      />,
    )
    expect(screen.queryByTestId('filter-without-genres')).not.toBeInTheDocument()
  })

  it('shows a librarian No genres chip with the genre filters', () => {
    const onToggleNone = vi.fn()
    const onClearLabels = vi.fn()
    render(
      <BookLabelFilters
        selectedLabels={['fiction']}
        onToggleLabel={() => {}}
        onClearLabels={onClearLabels}
        showNone
        noneSelected
        onToggleNone={onToggleNone}
      />,
    )

    const chip = screen.getByTestId('filter-without-genres')
    expect(screen.getByTestId('book-label-filters')).toContainElement(chip)
    expect(chip).toHaveTextContent('No genres')
    expect(chip).toHaveAttribute('aria-pressed', 'true')
    fireEvent.click(chip)
    expect(onToggleNone).toHaveBeenCalledTimes(1)

    fireEvent.click(screen.getByTestId('label-filter-clear'))
    expect(onClearLabels).toHaveBeenCalledTimes(1)
  })
})

describe('standardGenresFrom', () => {
  it('keeps only the standard list and drops invented names', () => {
    expect(standardGenresFrom(['Fiction', 'made-up', 'theology', 'theology', 'read-aloud'])).toEqual([
      'fiction',
      'theology',
      'read-aloud',
    ])
  })
})

describe('GenreChips', () => {
  it('renders only the standard genres', () => {
    render(
      <GenreChips selected={['fiction']} onToggle={() => {}} dataTest="book-tags" />,
    )
    expect(screen.getByTestId('book-tags').querySelectorAll('button')).toHaveLength(25)
    expect(screen.getByTestId('genre-chip-marian')).toHaveTextContent('Marian')
    expect(screen.queryByText('made-up')).not.toBeInTheDocument()
  })
})

