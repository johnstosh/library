// (c) Copyright 2025 by Muczynski
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { BookTable } from '../BookTable'
import type { BookDto } from '@/types/dtos'

vi.mock('@/api/books', () => ({
  useDeleteBook: () => ({ mutateAsync: vi.fn(), isPending: false }),
}))

vi.mock('@/hooks/useToast', () => ({
  useToast: () => ({ success: vi.fn(), error: vi.fn() }),
}))

vi.mock('@/components/favorites/FavoriteStar', () => ({
  FavoriteStar: () => null,
}))

const books: BookDto[] = [
  {
    id: 1,
    title: 'Summa Theologica',
    author: 'Thomas Aquinas',
    authorId: 1,
    authorGrokipediaUrl: 'https://grokipedia.com/page/Thomas_Aquinas',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    readingDifficulty: 'demanding',
  },
  {
    id: 8,
    title: 'Canticle of the Sun',
    author: 'Francis of Assisi',
    authorId: 5,
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
  },
  {
    id: 9,
    title: 'Electronic Book Example',
    author: 'Test Author',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    electronicResource: true,
    binding: 'UNKNOWN',
  },
  {
    id: 10,
    title: 'Untitled Hymn',
    author: '   ',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
  },
  {
    id: 12,
    title: 'Kyrie Eleison',
    itemType: 'music',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    readingDifficulty: 'children',
    massPart: ['Kyrie', 'Gloria'],
    liturgicalSeason: ['Advent'],
  },
  {
    id: 13,
    title: 'Untitled Chant',
    itemType: 'music',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    readingDifficulty: 'demanding',
  },
  {
    id: 14,
    title: 'O sacred head now wounded',
    itemType: 'music',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    electronicResource: true,
    additionalAuthors: [
      'St. Bernard of Clairvaux',
      'Arnulf, Abbot of Villers-la-Ville',
      'Paul Gerhardt',
    ],
  },
  {
    id: 15,
    title: 'Online Summa',
    itemType: 'literature',
    author: 'Thomas Aquinas',
    authorId: 1,
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    electronicResource: true,
    additionalAuthors: ['Anonymous'],
  },
  {
    id: 16,
    title: 'Sketchbook',
    itemType: 'art',
    author: ' ',
    status: 'ACTIVE',
    lastModified: '2026-01-01T00:00:00',
    electronicResource: true,
    binding: 'HARDCOVER',
  },
]

function renderTable() {
  return render(
    <MemoryRouter>
      <BookTable
        books={books}
        isLoading={false}
        selectedIds={new Set()}
        selectAll={false}
        onSelectToggle={() => undefined}
        onSelectAll={() => undefined}
        onView={() => undefined}
      />
    </MemoryRouter>,
  )
}

describe('BookTable title column', () => {
  it('shows reading difficulty as a third line under title and author', () => {
    renderTable()

    expect(screen.getByTestId('book-title-link-1')).toHaveTextContent('Summa Theologica')
    expect(screen.getByTestId('book-author-link-1')).toHaveTextContent('Thomas Aquinas')
    expect(screen.getByTestId('book-title-link-1').parentElement).toHaveTextContent('by')
    expect(screen.getByTestId('book-reading-difficulty-1')).toHaveTextContent(
      'Demanding — serious study; guide recommended',
    )
    expect(screen.getByTestId('book-reading-difficulty-8')).toHaveTextContent('Unset — not yet reviewed')
    expect(screen.getByTestId('book-binding-1')).toHaveTextContent('Unknown')
    expect(screen.getByTestId('book-binding-8')).toHaveTextContent('Unknown')
    // electronic resources name the item type; a missing type is literature
    expect(screen.getByTestId('book-binding-9')).toHaveTextContent('Literature electronic resource')
    expect(screen.getByTestId('book-binding-14')).toHaveTextContent('Music electronic resource')
    expect(screen.getByTestId('book-author-link-14')).toHaveTextContent(
      'St. Bernard of Clairvaux · Arnulf, Abbot of Villers-la-Ville...',
    )
    expect(screen.getByTestId('book-title-link-14').parentElement).toHaveTextContent('by')
    expect(screen.getByTestId('book-binding-15')).toHaveTextContent('Literature electronic resource')
    expect(screen.getByTestId('book-author-link-15')).toHaveTextContent('Thomas Aquinas')
    expect(screen.getByTestId('book-binding-16')).toHaveTextContent('Art electronic resource')
    expect(screen.getByTestId('book-reading-difficulty-12')).toHaveTextContent(
      'Mass part: Kyrie, Gloria · Liturgical season: Advent',
    )
    expect(screen.getByTestId('book-reading-difficulty-12')).not.toHaveTextContent('Children')
    expect(screen.queryByTestId('book-reading-difficulty-13')).not.toBeInTheDocument()
  })

  it('shows a Grokipedia link next to the author when the author has a URL', () => {
    renderTable()

    const authorLink = screen.getByTestId('book-author-grokipedia-1')
    expect(authorLink).toHaveAttribute('href', 'https://grokipedia.com/page/Thomas_Aquinas')
    expect(screen.queryByTestId('book-author-grokipedia-8')).not.toBeInTheDocument()
  })

  it('skips the by credit when the author is blank', () => {
    renderTable()

    expect(screen.queryByTestId('book-author-link-10')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-title-link-10').parentElement).not.toHaveTextContent(/\bby\b/)
  })
})

describe('BookTable on a phone', () => {
  it('lays each book out as a card instead of a fixed table', () => {
    const previous = window.matchMedia
    window.matchMedia = vi.fn().mockImplementation((query: string) => ({
      matches: true,
      media: query,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }))

    renderTable()

    expect(screen.getByTestId('books-phone-list')).toBeInTheDocument()
    expect(screen.queryByTestId('data-table')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-title-link-1')).toHaveTextContent('Summa Theologica')
    expect(screen.getByTestId('book-author-link-1')).toHaveTextContent('Thomas Aquinas')
    expect(screen.getByTestId('edit-book-1')).toBeInTheDocument()
    expect(screen.getByTestId('select-checkbox-1')).toBeInTheDocument()
    expect(screen.queryByText('LOC')).not.toBeInTheDocument()
    expect(screen.queryByText('Date Added')).not.toBeInTheDocument()
    window.matchMedia = previous
  })
})
