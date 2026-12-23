// (c) Copyright 2025 by Muczynski
import { DataTable } from '@/components/table/DataTable'
import type { Column } from '@/components/table/DataTable'
import type { UserDto } from '@/types/dtos'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { IconButton } from '@/components/ui/IconButton'
import { DeleteIcon, ViewIcon } from '@/components/ui/Icons'

function AllowsEmails({ user }: { user: UserDto }) {
  const allows = user.receiveEmails !== false
  return (
    <span className="inline-flex items-center gap-2 text-sm text-gray-700" data-test={`user-allows-emails-${user.id}`}>
      <input
        type="checkbox"
        checked={allows}
        disabled
        readOnly
        aria-label="Allows emails"
        className="h-4 w-4"
      />
      {allows ? 'Yes' : 'No'}
    </span>
  )
}

interface UserTableProps {
  users: UserDto[]
  isLoading: boolean
  onView: (user: UserDto) => void
  onDelete: (user: UserDto) => void
  selectedIds: Set<number>
  onSelectToggle: (id: number) => void
  onSelectAll: () => void
  selectAll: boolean
}

export function UserTable({
  users,
  isLoading,
  onView,
  onDelete,
  selectedIds,
  onSelectToggle,
  onSelectAll,
  selectAll,
}: UserTableProps) {
  const columns: Column<UserDto>[] = [
    {
      key: 'username',
      header: 'Name',
      accessor: (user) => (
        <div className="flex items-center gap-2">
          <span className="font-medium text-gray-900">{user.username}</span>
          {user.ssoSubjectId && (
            <StatusBadge tone="info" shape="rounded">SSO</StatusBadge>
          )}
        </div>
      ),
      width: '18%',
    },
    {
      key: 'email',
      header: 'Email',
      accessor: (user) => (
        <span className="text-gray-700" data-test={`user-email-${user.id}`}>
          {user.email?.trim() ? user.email : '—'}
        </span>
      ),
      width: '18%',
      hideOnMobile: true,
    },
    {
      key: 'phone',
      header: 'Phone',
      accessor: (user) => (
        <span className="text-gray-700" data-test={`user-phone-${user.id}`}>
          {user.phone?.trim() ? user.phone : '—'}
        </span>
      ),
      width: '16%',
      hideOnMobile: true,
    },
    {
      key: 'authorities',
      header: 'Authority',
      accessor: (user) => {
        const isLibrarian = user.authorities?.includes('LIBRARIAN')
        const displayAuthority = user.authorities?.[0] || 'USER'
        return (
          <StatusBadge tone={isLibrarian ? 'emphasis' : 'neutral'}>
            {displayAuthority}
          </StatusBadge>
        )
      },
      width: '15%',
    },
    {
      key: 'activeLoansCount',
      header: 'Active Loans',
      accessor: (user) => (
        <span
          className={`text-sm ${
            (user.activeLoansCount ?? 0) > 0
              ? 'text-primary-600 font-medium'
              : 'text-gray-500'
          }`}
        >
          {user.activeLoansCount ?? 0}
        </span>
      ),
      width: '12%',
    },
    {
      key: 'receiveEmails',
      header: 'Allows emails',
      accessor: (user) => <AllowsEmails user={user} />,
      width: '16%',
    },
  ]

  return (
    <DataTable
      data={users}
      columns={columns}
      keyExtractor={(user) => user.id}
      selectable
      selectedIds={selectedIds}
      onSelectToggle={onSelectToggle}
      onSelectAll={onSelectAll}
      selectAll={selectAll}
      onRowClick={onView}
      actions={(user) => (
        <>
          <IconButton
            to={`/users/${user.id}`}
            icon={<ViewIcon />}
            label="View Details"
            onClick={(e) => e.stopPropagation()}
            data-test={`view-user-${user.id}`}
          />
          <IconButton
            icon={<DeleteIcon />}
            label="Delete"
            tone="danger"
            onClick={(e) => {
              e.stopPropagation()
              onDelete(user)
            }}
            data-test={`delete-user-${user.id}`}
          />
        </>
      )}
      isLoading={isLoading}
      emptyMessage="No users found"
    />
  )
}
