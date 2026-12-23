// (c) Copyright 2026 by Muczynski
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { UserDto } from '@/types/dtos'
import { UserTable } from '../UserTable'

function user(id: number, receiveEmails: boolean): UserDto {
  return {
    id,
    username: id === 1 ? 'Ada Lovelace' : 'Grace Hopper',
    authorities: ['USER'],
    email: id === 1 ? 'ada@example.com' : 'grace@example.com',
    receiveEmails,
    lastModified: '2026-01-01T00:00:00',
  }
}

function renderTable(users: UserDto[]) {
  return render(
    <MemoryRouter>
      <UserTable
        users={users}
        isLoading={false}
        onView={() => {}}
        onDelete={() => {}}
        selectedIds={new Set()}
        onSelectToggle={() => {}}
        onSelectAll={() => {}}
        selectAll={false}
      />
    </MemoryRouter>,
  )
}

describe('UserTable', () => {
  it('shows whether each user allows emails and has no ID column', () => {
    renderTable([user(1, true), user(2, false)])

    const headers = screen.getAllByRole('columnheader').map((cell) => cell.textContent)
    expect(headers).toContain('Allows emails')
    expect(headers).not.toContain('ID')
    expect(screen.getByTestId('user-allows-emails-1').textContent).toContain('Yes')
    expect(screen.getByTestId('user-allows-emails-2').textContent).toContain('No')
    expect(screen.getByTestId('user-allows-emails-1').querySelector('input')).toBeChecked()
    expect(screen.getByTestId('user-allows-emails-2').querySelector('input')).not.toBeChecked()
  })
})
