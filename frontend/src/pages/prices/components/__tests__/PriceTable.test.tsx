// (c) Copyright 2025 by Muczynski
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { BookPriceDto } from '@/types/dtos'
import { formatDateTime } from '@/utils/formatters'
import { PriceTable } from '../PriceTable'

const lookedUpAt = '2026-09-10T12:00:00'

const price: BookPriceDto = {
  id: 11,
  bookId: 1,
  bookTitle: 'Pride and Prejudice',
  author: 'Jane Austen',
  sellerId: 7,
  sellerName: 'ThriftBooks',
  cover: 'LIBRARY_BINDING',
  priceDollars: 4.86,
  shippingDollars: 0,
  totalDollars: 4.86,
  condition: 'Used - Good',
  lookedUpAt,
  detailsUrl: 'https://www.abebooks.com/pride/bd',
}

function renderTable(prices: BookPriceDto[] = [price]) {
  return render(
    <MemoryRouter>
      <PriceTable prices={prices} isLoading={false} />
    </MemoryRouter>,
  )
}

describe('PriceTable column widths', () => {
  it('sets Book to half its previous share and Seller to 60% of Book', () => {
    renderTable()

    const headers = screen.getAllByRole('columnheader')
    const header = (name: string) => headers.find((cell) => cell.textContent === name)

    expect(header('Title')).toHaveStyle({ width: '32.75%' })
    expect(header('Seller')).toHaveStyle({ width: '19.65%' })
    expect(header('Cover')).toHaveStyle({ width: '8.8%' })
    expect(header('Condition')).toHaveStyle({ width: '6.2%' })
    expect(header('Price')).toHaveStyle({ width: '11.3%' })
    expect(header('Looked up')).toHaveStyle({ width: '6.9%' })
    expect(header('Status')).toHaveStyle({ width: '8.9%' })
    expect(header('Listing')).toHaveStyle({ width: '5.5%' })
    expect(header('Shipping')).toBeUndefined()
    expect(header('Total')).toBeUndefined()

    expect(header('Price')).toHaveAttribute('title', 'Item price, shipping, and total')
    expect(screen.getByTestId('price-cover-11')).toHaveTextContent('LB')
    expect(screen.getByTestId('price-cover-11')).toHaveAttribute('title', 'Library Binding')
    expect(screen.getByTestId('price-total-11')).toHaveTextContent('$4.86')
    expect(screen.getByText('+ $0.00')).toBeInTheDocument()
    expect(screen.getByText('9/10/26')).toHaveAttribute('title', formatDateTime(lookedUpAt))
    expect(screen.queryByTestId('price-catalog-preview-11')).not.toBeInTheDocument()
  })

  it('shows mass part and liturgical season for a music title', () => {
    renderTable([
      {
        ...price,
        id: 20,
        bookTitle: 'Kyrie Eleison',
        author: undefined,
        itemType: 'music',
        massPart: ['Kyrie'],
        liturgicalSeason: ['Advent', 'Lent'],
      },
      {
        ...price,
        id: 21,
        bookTitle: 'Untitled Chant',
        itemType: 'music',
        massPart: [],
        liturgicalSeason: [],
      },
    ])

    expect(screen.getByTestId('price-catalog-preview-20')).toHaveTextContent(
      'Mass part: Kyrie · Liturgical season: Advent, Lent',
    )
    expect(screen.queryByTestId('price-catalog-preview-21')).not.toBeInTheDocument()
    expect(screen.queryByText(/Unset/)).not.toBeInTheDocument()
  })

  it('names an electronic resource by item type and fills a blank author from additional authors', () => {
    renderTable([
      price,
      {
        ...price,
        id: 30,
        bookTitle: 'O sacred head now wounded',
        author: '  ',
        itemType: 'music',
        electronicResource: true,
        additionalAuthors: [
          'St. Bernard of Clairvaux',
          'Arnulf, Abbot of Villers-la-Ville',
          'Paul Gerhardt',
        ],
      },
      {
        ...price,
        id: 31,
        bookTitle: 'Online Summa',
        author: 'Thomas Aquinas',
        itemType: 'literature',
        electronicResource: true,
        additionalAuthors: ['Anonymous'],
      },
      {
        ...price,
        id: 32,
        bookTitle: 'Sketchbook',
        author: undefined,
        itemType: 'art',
        electronicResource: true,
      },
    ])

    expect(screen.getByTestId('price-author-30')).toHaveTextContent(
      'St. Bernard of Clairvaux · Arnulf, Abbot of Villers-la-Ville...',
    )
    expect(screen.getByTestId('price-binding-30')).toHaveTextContent('Music electronic resource')
    expect(screen.getByTestId('price-author-31')).toHaveTextContent('Thomas Aquinas')
    expect(screen.getByTestId('price-author-31')).not.toHaveTextContent('Anonymous')
    expect(screen.getByTestId('price-binding-31')).toHaveTextContent('Literature electronic resource')
    expect(screen.queryByTestId('price-author-32')).not.toBeInTheDocument()
    expect(screen.getByTestId('price-binding-32')).toHaveTextContent('Art electronic resource')
    expect(screen.queryByTestId('price-binding-11')).not.toBeInTheDocument()
  })
})
