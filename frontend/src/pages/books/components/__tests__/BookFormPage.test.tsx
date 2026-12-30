// (c) Copyright 2025 by Muczynski
import { StrictMode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { BookFormPage } from '../BookFormPage'
import { ApiError } from '@/api/client'
import type { BookDto } from '@/types/dtos'
import { FIRST_LINE_TOOLTIP, LAST_LINE_TOOLTIP } from '../../bookLines'

const { mocks } = vi.hoisted(() => ({
  mocks: {
    titleAuthorFromPhoto: vi.fn(),
    updateBook: vi.fn(),
  },
}))

const idleMutation = () => ({ isPending: false, mutateAsync: vi.fn() })

vi.mock('@/api/authors', () => ({
  useAuthor: () => ({ data: undefined, isLoading: false }),
  useCreateAuthor: () => idleMutation(),
}))

vi.mock('@/api/branches', () => ({
  useBranches: () => ({
    data: [
      { id: 5, branchName: 'Main Branch', librarySystemName: 'Sys' },
      { id: 9, branchName: 'East Branch', librarySystemName: 'Sys' },
    ],
    isLoading: false,
  }),
}))

vi.mock('@/api/books', () => ({
  useCreateBook: () => idleMutation(),
  useUpdateBook: () => ({ isPending: false, mutateAsync: mocks.updateBook }),
  useSuggestLocNumber: () => idleMutation(),
  useDeleteBook: () => idleMutation(),
  useCloneBook: () => idleMutation(),
  useBookFromImage: () => idleMutation(),
  useBookFromFirstPhoto: () => idleMutation(),
  useTitleAuthorFromPhoto: () => ({ isPending: false, mutateAsync: mocks.titleAuthorFromPhoto }),
  useBookFromTitleAuthor: () => idleMutation(),
  useBulkBookFromTitleAuthor: () => idleMutation(),
  useLookupGenres: () => idleMutation(),
}))

vi.mock('@/api/loc-lookup', () => ({
  useLookupSingleBook: () => idleMutation(),
}))

vi.mock('@/api/grokipedia-lookup', () => ({
  useLookupSingleBookGrokipedia: () => idleMutation(),
}))

vi.mock('@/api/free-text-lookup', () => ({
  useLookupSingleFreeText: () => idleMutation(),
}))

vi.mock('@/api/ydl-lookup', () => ({
  useLookupSingleYdl: () => idleMutation(),
}))

vi.mock('@/api/emu-lookup', () => ({
  useLookupSingleEmu: () => idleMutation(),
}))

vi.mock('@/api/acla-lookup', () => ({
  useLookupSingleAcla: () => idleMutation(),
}))

vi.mock('@/api/wcc-lookup', () => ({
  useLookupSingleWcc: () => idleMutation(),
}))
vi.mock('@/api/msu-lookup', () => ({
  useLookupSingleMsu: () => idleMutation(),
}))

vi.mock('@/api/labels', () => ({
  generateLabelsPdf: vi.fn(),
}))

vi.mock('@/components/ui/TryAgainDialog', () => ({
  TryAgainDialog: ({
    isOpen,
    onTryAgain,
  }: {
    isOpen: boolean
    onTryAgain: () => void
  }) =>
    isOpen ? (
      <button type="button" data-test="try-again-button" onClick={onTryAgain}>
        Try Again
      </button>
    ) : null,
}))

vi.mock('@/stores/authStore', () => ({
  useAuthStore: () => ({
    user: { id: 1, username: 'librarian', authority: 'LIBRARIAN' },
  }),
}))

vi.mock('@/components/photos/PhotoSection', () => ({
  PhotoSection: () => null,
}))

vi.mock('../AuthorCombobox', () => ({
  AuthorCombobox: ({ value, onChange }: { value: string; onChange: (value: string) => void }) => (
    <select data-test="book-author" value={value} onChange={(e) => onChange(e.target.value)}>
      <option value="">Select Author</option>
      <option value="1">Original Author</option>
      <option value="2">Extracted Author</option>
    </select>
  ),
}))

const editedBook: BookDto = {
  id: 1,
  title: 'Edited Book',
  status: 'ACTIVE',
  lastModified: '2026-01-01T00:00:00',
  authorId: 1,
  libraryId: 9,
}

function renderForm(props: { book?: BookDto; onSuccess?: () => void; onCancel?: () => void } = {}) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <StrictMode>
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <BookFormPage
            title={props.book ? 'Edit Title' : 'Add New Title'}
            book={props.book}
            onSuccess={props.onSuccess ?? (() => {})}
            onCancel={props.onCancel ?? (() => {})}
          />
        </MemoryRouter>
      </QueryClientProvider>
    </StrictMode>,
  )
}

afterEach(() => {
  vi.clearAllMocks()
})

describe('BookFormPage add new book', () => {
  it('defaults the branch to the first branch', () => {
    renderForm()

    expect(screen.getByTestId('book-branch')).toHaveValue('5')
  })

  it('defaults binding to Unknown', () => {
    renderForm()

    expect(screen.getByTestId('book-binding')).toHaveValue('UNKNOWN')
  })

  it('leaves the main character blank until one is chosen', () => {
    renderForm()

    expect(screen.getByTestId('book-main-character')).toHaveValue('')
  })

  it('shows a saved main character when editing', () => {
    renderForm({ book: { ...editedBook, mainCharacterSex: 'FEMALE' } })

    expect(screen.getByTestId('book-main-character')).toHaveValue('FEMALE')
  })

  it('names the incipit First Line and keeps the typed spelling', async () => {
    const line = '“Shew me thy ways, O Lord.”'
    mocks.updateBook.mockResolvedValue({ ...editedBook, incipit: line })
    const onSuccess = vi.fn()

    renderForm({
      book: {
        ...editedBook,
        incipit: 'Call me Ishmael.',
        firstLineLocation: 'Prologue',
        explicit: 'So  it  goes.',
      },
      onSuccess,
    })

    expect(screen.getByText('First Line')).toHaveAttribute('title', FIRST_LINE_TOOLTIP)
    expect(screen.getByText('Last Line')).toHaveAttribute('title', LAST_LINE_TOOLTIP)
    expect(screen.getByTestId('book-first-line')).toHaveValue('Call me Ishmael.')
    expect(screen.getByTestId('book-first-line-location')).toHaveValue('Prologue')
    expect(screen.getByTestId('book-last-line')).toHaveValue('So  it  goes.')

    fireEvent.change(screen.getByTestId('book-first-line'), { target: { value: line } })
    fireEvent.click(screen.getByTestId('book-form-submit'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledWith(
        expect.objectContaining({
          id: 1,
          book: expect.objectContaining({
            incipit: line,
            firstLineLocation: 'Prologue',
            explicit: 'So  it  goes.',
          }),
        }),
      )
    })
    expect(onSuccess).toHaveBeenCalled()
  })

  it('keeps the book branch when editing', () => {
    renderForm({ book: editedBook })

    expect(screen.getByTestId('book-branch')).toHaveValue('9')
  })
})

describe('BookFormPage title and author from photo', () => {
  it('fills the form from the photo but does not persist when Cancel is clicked', async () => {
    mocks.titleAuthorFromPhoto.mockResolvedValue({
      ...editedBook,
      title: 'Extracted Title',
      authorId: 2,
    })
    const onCancel = vi.fn()
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(true)

    renderForm({ book: editedBook, onCancel })

    fireEvent.click(screen.getByTestId('book-operation-title-author-from-photo'))

    await waitFor(() => {
      expect(screen.getByTestId('book-title')).toHaveValue('Extracted Title')
    })
    expect(screen.getByTestId('book-author')).toHaveValue('2')

    fireEvent.click(screen.getByTestId('book-form-cancel'))

    expect(confirmSpy).toHaveBeenCalled()
    expect(onCancel).toHaveBeenCalled()
    expect(mocks.updateBook).not.toHaveBeenCalled()

    confirmSpy.mockRestore()
  })

  it('persists extracted title and author only when the form is submitted', async () => {
    mocks.titleAuthorFromPhoto.mockResolvedValue({
      ...editedBook,
      title: 'Extracted Title',
      authorId: 2,
    })
    mocks.updateBook.mockResolvedValue({
      ...editedBook,
      title: 'Extracted Title',
      authorId: 2,
    })
    const onSuccess = vi.fn()

    renderForm({ book: editedBook, onSuccess })

    fireEvent.click(screen.getByTestId('book-operation-title-author-from-photo'))

    await waitFor(() => {
      expect(screen.getByTestId('book-title')).toHaveValue('Extracted Title')
    })

    fireEvent.click(screen.getByTestId('book-form-submit'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledWith(
        expect.objectContaining({
          id: 1,
          book: expect.objectContaining({
            title: 'Extracted Title',
            authorId: 2,
          }),
        }),
      )
    })
    expect(onSuccess).toHaveBeenCalled()
  })
})

describe('BookFormPage availability checkboxes', () => {
  it('sends false when a checked EMU, YDL, ACLA, WCC, or MSU box is cleared', async () => {
    mocks.updateBook.mockResolvedValue(editedBook)
    renderForm({
      book: {
        ...editedBook,
        alternateTitles: ['Confessiones', 'De diligendo Deo'],
        ydlAudioAvailable: true,
        ydlPaperAvailable: true,
        ydlEbookAvailable: true,
        emuAudioAvailable: true,
        emuPaperAvailable: true,
        emuEbookAvailable: true,
        aclaAudioAvailable: true,
        aclaPaperAvailable: true,
        aclaEbookAvailable: true,
        wccAudioAvailable: true,
        wccPaperAvailable: true,
        wccEbookAvailable: true,
        msuAudioAvailable: true,
        msuPaperAvailable: true,
        msuEbookAvailable: true,
      },
    })

    fireEvent.click(screen.getByTestId('book-emu-paper-available'))
    fireEvent.click(screen.getByTestId('book-ydl-audio-available'))
    fireEvent.click(screen.getByTestId('book-acla-ebook-available'))
    fireEvent.click(screen.getByTestId('book-wcc-paper-available'))
    fireEvent.click(screen.getByTestId('book-msu-paper-available'))
    fireEvent.click(screen.getByTestId('book-form-submit'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledWith(
        expect.objectContaining({
          id: 1,
          book: expect.objectContaining({
            alternateTitles: ['Confessiones', 'De diligendo Deo'],
            ydlAudioAvailable: false,
            ydlPaperAvailable: true,
            ydlEbookAvailable: true,
            emuAudioAvailable: true,
            emuPaperAvailable: false,
            emuEbookAvailable: true,
            aclaAudioAvailable: true,
            aclaPaperAvailable: true,
            aclaEbookAvailable: false,
            wccAudioAvailable: true,
            wccPaperAvailable: false,
            wccEbookAvailable: true,
            msuAudioAvailable: true,
            msuPaperAvailable: false,
            msuEbookAvailable: true,
          }),
        }),
      )
    })
  })

  it('sends both alternate lines again after a transient save failure', async () => {
    mocks.updateBook
      .mockRejectedValueOnce(new ApiError('unavailable', 503, 'Service Unavailable'))
      .mockResolvedValueOnce(editedBook)
    renderForm({
      book: {
        ...editedBook,
        alternateTitles: ['Confessiones', 'De diligendo Deo'],
      },
    })

    expect(screen.getByTestId('book-alternate-titles')).toHaveValue(
      'Confessiones\nDe diligendo Deo',
    )
    fireEvent.click(screen.getByTestId('book-form-submit'))
    fireEvent.click(await screen.findByTestId('try-again-button'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledTimes(2)
    })
    for (const call of mocks.updateBook.mock.calls) {
      expect(call[0].book.alternateTitles).toEqual(['Confessiones', 'De diligendo Deo'])
    }
  })
})

describe('BookFormPage music author', () => {
  it('saves a music title that has no author', async () => {
    mocks.updateBook.mockResolvedValue(editedBook)
    renderForm({
      book: {
        ...editedBook,
        itemType: 'music',
        authorId: undefined,
      },
    })

    fireEvent.click(screen.getByTestId('book-form-submit'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledTimes(1)
    })
    expect(mocks.updateBook.mock.calls[0][0].book.authorId).toBeUndefined()
    expect(mocks.updateBook.mock.calls[0][0].book.itemType).toBe('music')
    expect(screen.queryByText('Title, Author, and Library are required')).not.toBeInTheDocument()
  })

  it('still requires an author for literature', () => {
    renderForm({
      book: {
        ...editedBook,
        authorId: undefined,
      },
    })

    fireEvent.click(screen.getByTestId('book-form-submit'))

    expect(screen.getByText('Title, Author, and Library are required')).toBeInTheDocument()
    expect(mocks.updateBook).not.toHaveBeenCalled()
  })
})

describe('BookFormPage music fields', () => {
  it('sends literature by default and shows music lines after Music is chosen', async () => {
    mocks.updateBook.mockResolvedValue(editedBook)
    renderForm({ book: editedBook })

    expect(screen.getByTestId('book-item-type')).toHaveValue('literature')
    expect(screen.queryByTestId('book-feast-day')).not.toBeInTheDocument()
    expect(screen.getByTestId('book-additional-authors')).toBeInTheDocument()

    fireEvent.change(screen.getByTestId('book-item-type'), { target: { value: 'music' } })
    fireEvent.change(screen.getByTestId('book-feast-day'), { target: { value: 'Corpus Christi' } })
    fireEvent.change(screen.getByTestId('book-additional-authors'), { target: { value: 'Thomas Aquinas' } })
    fireEvent.click(screen.getByTestId('book-form-submit'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledWith(
        expect.objectContaining({
          book: expect.objectContaining({
            itemType: 'music',
            feastDay: ['Corpus Christi'],
            additionalAuthors: ['Thomas Aquinas'],
            liturgicalSeason: [],
          }),
        }),
      )
    })
  })
})

describe('BookFormPage ecclesiastical approvals', () => {
  it('sends every approval row, including a second one added on the form', async () => {
    mocks.updateBook.mockResolvedValue(editedBook)
    renderForm({
      book: {
        ...editedBook,
        ecclesiasticalApprovals: [
          {
            type: 'nihil_obstat',
            authorityName: 'John M. A. Fearns',
            date: '1954',
          },
        ],
      },
    })

    expect(screen.getByTestId('book-ecclesiastical-approval-type-0')).toHaveValue('nihil_obstat')
    expect(screen.getByTestId('book-ecclesiastical-approval-authority-name-0')).toHaveValue('John M. A. Fearns')
    fireEvent.click(screen.getByTestId('book-ecclesiastical-approval-add'))
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-type-1'), { target: { value: 'imprimatur' } })
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-authority-name-1'), {
      target: { value: 'Francis Cardinal Spellman' },
    })
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-authority-title-1'), {
      target: { value: 'Archbishop of New York' },
    })
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-jurisdiction-1'), {
      target: { value: 'Archdiocese of New York' },
    })
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-date-1'), { target: { value: '1954-03-19' } })
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-edition-note-1'), {
      target: { value: 'Granted for 1948 ed.' },
    })
    fireEvent.click(screen.getByTestId('book-form-submit'))

    await waitFor(() => {
      expect(mocks.updateBook).toHaveBeenCalledWith(
        expect.objectContaining({
          book: expect.objectContaining({
            ecclesiasticalApprovals: [
              { type: 'nihil_obstat', authorityName: 'John M. A. Fearns', date: '1954' },
              {
                type: 'imprimatur',
                authorityName: 'Francis Cardinal Spellman',
                authorityTitle: 'Archbishop of New York',
                jurisdiction: 'Archdiocese of New York',
                date: '1954-03-19',
                editionNote: 'Granted for 1948 ed.',
              },
            ],
          }),
        }),
      )
    })
  })

  it('does not save a date that is not a year or a full date', () => {
    renderForm({ book: editedBook })
    fireEvent.click(screen.getByTestId('book-ecclesiastical-approval-add'))
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-type-0'), { target: { value: 'imprimatur' } })
    fireEvent.change(screen.getByTestId('book-ecclesiastical-approval-date-0'), { target: { value: 'March 19, 1954' } })
    fireEvent.click(screen.getByTestId('book-form-submit'))

    expect(screen.getByText('Approval date must be a year (YYYY) or a full date (YYYY-MM-DD).')).toBeInTheDocument()
    expect(mocks.updateBook).not.toHaveBeenCalled()
  })
})

describe('BookFormPage catalog links', () => {
  it('labels the YDL and EMU catalog links as Go to, not Check', () => {
    renderForm({ book: editedBook })

    expect(screen.getByTestId('book-form-ydl-check-link')).toHaveTextContent('Go to YDL')
    expect(screen.getByTestId('book-form-emu-check-link')).toHaveTextContent('Go to EMU')
    expect(screen.getByTestId('book-form-acla-check-link')).toHaveTextContent('Go to ACLA')
    expect(screen.queryByText('Check YDL')).not.toBeInTheDocument()
    expect(screen.queryByText('Check EMU')).not.toBeInTheDocument()
  })
})
