// (c) Copyright 2026 by Muczynski
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { MailingListsPage } from '../MailingListsPage'
import type { MailingListSubscription } from '@/api/mailing-lists'

const join = vi.hoisted(() => vi.fn())
const unsubscribe = vi.hoisted(() => vi.fn())
const subscriptions = vi.hoisted(() => ({
  rows: [
    {
      list: 'ADULT_FICTION',
      displayName: 'Adult Fiction',
      frequency: 'MONTHLY',
    },
    {
      list: 'READ_ALOUD_BOOKS',
      displayName: 'Read-aloud Titles',
      frequency: 'WEEKLY',
    },
  ] as MailingListSubscription[],
}))

vi.mock('@/api/settings', () => ({
  useUserSettings: () => ({
    data: { email: 'pat@example.com', ssoProvider: 'local' },
    isLoading: false,
    isError: false,
  }),
  useUpdateUserSettings: () => ({ mutateAsync: vi.fn(), isPending: false }),
}))

vi.mock('@/api/mailing-lists', async () => {
  const actual = await vi.importActual<typeof import('@/api/mailing-lists')>('@/api/mailing-lists')
  return {
    ...actual,
    useMailingListSubscriptions: () => ({
      data: { subscriptions: subscriptions.rows },
      isLoading: false,
      isError: false,
    }),
    useJoinMailingLists: () => ({ mutateAsync: join, isPending: false }),
    useUnsubscribeMailingList: () => ({ mutateAsync: unsubscribe, isPending: false }),
  }
})

describe('MailingListsPage', () => {
  beforeEach(() => {
    join.mockReset()
    unsubscribe.mockReset()
    subscriptions.rows = [
      { list: 'ADULT_FICTION', displayName: 'Adult Fiction', frequency: 'MONTHLY' },
      { list: 'READ_ALOUD_BOOKS', displayName: 'Read-aloud Titles', frequency: 'WEEKLY' },
    ]
    unsubscribe.mockImplementation(async (list: MailingListSubscription['list']) => {
      const row = subscriptions.rows.find((item) => item.list === list)
      subscriptions.rows = subscriptions.rows.filter((item) => item.list !== list)
      return {
        list,
        displayName: row?.displayName ?? list,
        status: 'unsubscribed' as const,
      }
    })
  })

  it('marks current lists and puts unsubscribe on the right of those rows', async () => {
    render(<MailingListsPage />)

    const adultButton = screen.getByTestId('mailing-list-unsubscribe-ADULT_FICTION')
    const adultRow = adultButton.parentElement
    const adultMarker = screen.getByTestId('mailing-list-subscribed-ADULT_FICTION')
    expect(adultMarker).toHaveTextContent('Subscribed')
    expect(adultMarker.parentElement).toHaveTextContent('Adult Fiction — Monthly')
    expect(screen.queryByTestId('mailing-list-ADULT_FICTION')).not.toBeInTheDocument()
    expect(adultRow?.lastElementChild).toBe(adultButton)

    expect(screen.getByTestId('mailing-list-subscribed-READ_ALOUD_BOOKS')).toBeInTheDocument()
    expect(screen.getByTestId('mailing-list-unsubscribe-READ_ALOUD_BOOKS')).toBeInTheDocument()

    const openList = screen.getByTestId('mailing-list-LIVES_OF_SAINTS')
    expect(screen.getByTestId('mailing-list-MARIAN_SONGS').parentElement).toHaveTextContent(
      "Marian Songs — Tomorrow's English Marian music",
    )
    expect(openList).not.toBeChecked()
    expect(screen.queryByTestId('mailing-list-unsubscribe-LIVES_OF_SAINTS')).not.toBeInTheDocument()

    fireEvent.click(adultButton)

    await waitFor(() => {
      expect(screen.getByTestId('mailing-list-ADULT_FICTION')).toBeInTheDocument()
    })
    expect(unsubscribe).toHaveBeenCalledWith('ADULT_FICTION')
    expect(screen.queryByTestId('mailing-list-unsubscribe-ADULT_FICTION')).not.toBeInTheDocument()
    expect(screen.queryByTestId('mailing-list-subscribed-ADULT_FICTION')).not.toBeInTheDocument()
    expect(screen.getByTestId('mailing-list-unsubscribed')).toHaveTextContent('Unsubscribed from Adult Fiction.')
    expect(screen.getByTestId('mailing-list-subscribed-READ_ALOUD_BOOKS')).toBeInTheDocument()
  })

  it('signs up only for lists that are not already subscribed', async () => {
    join.mockResolvedValue({ results: [] })
    render(<MailingListsPage />)

    fireEvent.click(screen.getByTestId('mailing-list-CHILDRENS_FICTION'))
    fireEvent.click(screen.getByTestId('mailing-list-submit'))

    await waitFor(() => {
      expect(join).toHaveBeenCalledWith({
        lists: ['CHILDRENS_FICTION'],
        frequency: 'WEEKLY',
      })
    })
  })
})
