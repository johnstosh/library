// (c) Copyright 2026 by Muczynski
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import { Navigation } from './Navigation'
import { useAuthStore } from '@/stores/authStore'
import { api } from '@/api/client'

vi.mock('@headlessui/react', async () => {
  const actual = await vi.importActual<typeof import('@headlessui/react')>('@headlessui/react')
  return {
    ...actual,
    MenuItems: ({ children }: { children: React.ReactNode }) => <div>{children}</div>,
    MenuItem: ({ children }: { children: React.ReactNode | ((bag: { focus: boolean }) => React.ReactNode) }) =>
      <>{typeof children === 'function' ? children({ focus: false }) : children}</>,
  }
})

function renderNav() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <Navigation />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.spyOn(api, 'get').mockResolvedValue([])
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  useAuthStore.setState({ user: null, isAuthenticated: false, isLoading: false })
})

describe('account menu', () => {
  it('puts Receive emails above Logout and saves the choice', async () => {
    const put = vi.spyOn(api, 'put').mockResolvedValue({
      id: 2,
      username: 'Pat Reader',
      receiveEmails: false,
    })
    useAuthStore.setState({
      isAuthenticated: true,
      isLoading: false,
      user: { id: 2, username: 'Pat Reader', authority: 'USER', receiveEmails: true },
    })
    renderNav()
    const box = screen.getByTestId('receive-emails') as HTMLInputElement
    const logout = screen.getByTestId('nav-logout')
    expect(box.checked).toBe(true)
    expect(box.labels?.[0]?.textContent).toContain('Receive emails')
    expect(box.compareDocumentPosition(logout) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    fireEvent.click(box)
    await waitFor(() => {
      expect(put).toHaveBeenCalledWith('/user-settings', { receiveEmails: false })
      expect(useAuthStore.getState().user?.receiveEmails).toBe(false)
    })
  })

  it('leaves the box unchecked when the user has turned mail off', async () => {
    useAuthStore.setState({
      isAuthenticated: true,
      isLoading: false,
      user: { id: 2, username: 'Pat Reader', authority: 'USER', receiveEmails: false },
    })
    renderNav()
    const box = screen.getByTestId('receive-emails') as HTMLInputElement
    expect(box.checked).toBe(false)
  })
})
