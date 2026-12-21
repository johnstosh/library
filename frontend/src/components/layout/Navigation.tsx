// (c) Copyright 2025 by Muczynski
import { useEffect, useState } from 'react'
import { Link, NavLink } from 'react-router-dom'
import { useAuthStore, useIsLibrarian } from '@/stores/authStore'
import { api } from '@/api/client'
import type { UserDto } from '@/types/dtos'
import { clsx } from 'clsx'
import { useFirstBranch } from '@/api/branches'
import {
  Disclosure,
  DisclosureButton,
  DisclosurePanel,
  Menu,
  MenuButton,
  MenuItems,
  MenuItem,
} from '@headlessui/react'
import { PiList, PiX } from 'react-icons/pi'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { BranchNameDisplay } from '@/components/layout/BranchNameDisplay'
import { libraryBrand } from '@/brand'

function getInitials(username: string | null | undefined): string {
  const name = (username ?? '').trim()
  if (!name) return '?'
  const parts = name.split(/\s+/).filter(Boolean)
  if (parts.length === 1) return parts[0].charAt(0).toUpperCase()
  return (parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase()
}

function desktopNavCls({ isActive }: { isActive: boolean }): string {
  return clsx(
    'px-3 py-1.5 rounded-md text-sm font-medium transition-colors',
    isActive ? 'bg-primary-100 text-primary-700' : 'text-gray-700 hover:bg-gray-100 hover:text-gray-900',
  )
}

function mobileNavCls({ isActive }: { isActive: boolean }): string {
  return clsx(
    'block px-3 py-2.5 rounded-md text-sm font-medium transition-colors',
    isActive ? 'bg-primary-100 text-primary-700' : 'text-gray-700 hover:bg-gray-100 hover:text-gray-900',
  )
}

function ReceiveEmailsToggle() {
  const user = useAuthStore((state) => state.user)
  const setUser = useAuthStore((state) => state.setUser)
  const [pending, setPending] = useState(false)
  if (!user) return null
  const checked = user.receiveEmails !== false
  return (
    <label className="mt-2 flex items-center gap-2 text-xs text-gray-700">
      <input
        type="checkbox"
        checked={checked}
        disabled={pending}
        data-test="receive-emails"
        onChange={async (e) => {
          const next = e.target.checked
          setPending(true)
          try {
            const updated = await api.put<UserDto>('/user-settings', { receiveEmails: next })
            const current = useAuthStore.getState().user
            if (current) {
              setUser({ ...current, receiveEmails: updated.receiveEmails !== false })
            }
          } finally {
            setPending(false)
          }
        }}
      />
      Receive emails
    </label>
  )
}

function accountMenuItemCls(focus: boolean): string {
  return clsx(
    'block w-full text-left px-4 py-2 text-sm text-gray-700 hover:bg-gray-100 hover:text-gray-900',
    focus && 'bg-gray-100 text-gray-900',
  )
}

export function Navigation() {
  const user = useAuthStore((state) => state.user)
  const logout = useAuthStore((state) => state.logout)
  const isLibrarian = useIsLibrarian()
  const isAuthenticated = !!user
  const { branchName, librarySystemName, hasBranch } = useFirstBranch()
  const brand = libraryBrand(
    hasBranch ? branchName : 'Library',
    hasBranch ? librarySystemName : '',
  )

  useEffect(() => {
    document.title = brand.name
  }, [brand.name])

  const handleLogout = () => {
    logout()
    window.location.href = '/login'
  }

  return (
    <Disclosure as="nav" className="bg-white shadow-sm border-b border-gray-200" data-test="navigation">
      {({ open, close }) => (
        <>
          <div className="mx-[2%]">
            <div className="flex items-center h-16 gap-4">

              {/* App name — left */}
              <Link to="/" className="flex flex-col items-start shrink-0" data-test="branch-name">
                <BranchNameDisplay name={brand.name} subName={brand.subName} />
              </Link>

              {/* Desktop nav — hidden on mobile */}
              <nav className="hidden md:flex items-center gap-1 ml-2" aria-label="Primary">
                <NavLink to="/search" className={desktopNavCls} data-test="nav-search">Search</NavLink>
                {isAuthenticated && (
                  <>
                    <NavLink to="/mailing-lists" className={desktopNavCls} data-test="nav-mailing-lists">Mailing Lists</NavLink>
                    <NavLink to="/titles"    className={desktopNavCls} data-test="nav-books">Titles</NavLink>
                    <NavLink to="/authors"  className={desktopNavCls} data-test="nav-authors">Authors</NavLink>
                    <NavLink to="/loans"    className={desktopNavCls} data-test="nav-loans">Loans</NavLink>
                  </>
                )}
                {isLibrarian && (
                  <>
                    <div className="w-px h-6 bg-gray-300 mx-1" />
                    <NavLink to="/data-management" className={desktopNavCls} data-test="nav-data">Data</NavLink>
                    <NavLink to="/prices" className={desktopNavCls} data-test="nav-prices">Prices</NavLink>
                    <NavLink to="/sellers" className={desktopNavCls} data-test="nav-sellers">Sellers</NavLink>
                    <NavLink to="/savings" className={desktopNavCls} data-test="nav-savings">Savings</NavLink>
                    <NavLink to="/photos-management" className={desktopNavCls} data-test="nav-photos">Photos</NavLink>
                  </>
                )}
              </nav>

              {/* Right side: hamburger (mobile) + user avatar */}
              <div className="ml-auto flex items-center gap-2">

                {/* Hamburger — mobile only */}
                <DisclosureButton
                  className="md:hidden flex items-center justify-center w-9 h-9 rounded-md text-gray-600 hover:bg-gray-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-primary-500"
                  aria-label={open ? 'Close menu' : 'Open menu'}
                  data-test="mobile-menu-button"
                >
                  {open ? <PiX className="w-5 h-5" /> : <PiList className="w-5 h-5" />}
                </DisclosureButton>

                {/* User avatar menu */}
                {isAuthenticated ? (
                  <Menu as="div" className="relative">
                    <MenuButton
                      aria-label="User menu"
                      data-test="nav-user-menu"
                      className="flex items-center justify-center w-8 h-8 rounded-full bg-primary-600 text-white text-xs font-semibold hover:opacity-90 focus:outline-none focus-visible:ring-2 focus-visible:ring-primary-500 focus-visible:ring-offset-2"
                    >
                      {getInitials(user?.username)}
                    </MenuButton>
                    <MenuItems
                      anchor="bottom end"
                      data-test="nav-account-menu"
                      className="w-60 rounded-md shadow-lg bg-white ring-1 ring-black/5 z-50 focus:outline-none [--anchor-gap:8px] [--anchor-padding:8px]"
                    >
                      <div className="px-4 py-3 border-b border-gray-100">
                        <p className="text-sm font-semibold text-gray-900 truncate" data-test="nav-username">
                          {user?.username}
                        </p>
                        <div className="mt-1 flex items-center gap-1.5 flex-wrap">
                          {user?.ssoSubjectId && (
                            <StatusBadge tone="info" shape="rounded">SSO</StatusBadge>
                          )}
                          {isLibrarian && (
                            <StatusBadge tone="emphasis" shape="rounded">Librarian</StatusBadge>
                          )}
                        </div>
                        <ReceiveEmailsToggle />
                      </div>
                      <div className="py-1">
                        <MenuItem>
                          {({ focus }) => (
                            <NavLink
                              to="/settings"
                              className={accountMenuItemCls(focus)}
                              data-test="nav-settings"
                            >
                              Settings
                            </NavLink>
                          )}
                        </MenuItem>
                        <MenuItem>
                          {({ focus }) => (
                            <NavLink
                              to="/my-card"
                              className={accountMenuItemCls(focus)}
                              data-test="nav-my-card"
                            >
                              My Card
                            </NavLink>
                          )}
                        </MenuItem>
                      </div>
                      {isLibrarian && (
                        <div className="py-1 border-t border-gray-100">
                          <MenuItem>
                            {({ focus }) => (
                              <NavLink
                                to="/branches"
                                className={accountMenuItemCls(focus)}
                                data-test="nav-branches"
                              >
                                Branches
                              </NavLink>
                            )}
                          </MenuItem>
                          <MenuItem>
                            {({ focus }) => (
                              <NavLink
                                to="/users"
                                className={accountMenuItemCls(focus)}
                                data-test="nav-users"
                              >
                                Users
                              </NavLink>
                            )}
                          </MenuItem>
                          <MenuItem>
                            {({ focus }) => (
                              <NavLink
                                to="/applications"
                                className={accountMenuItemCls(focus)}
                                data-test="nav-applications"
                              >
                                Applications
                              </NavLink>
                            )}
                          </MenuItem>
                          <MenuItem>
                            {({ focus }) => (
                              <NavLink
                                to="/global-settings"
                                className={accountMenuItemCls(focus)}
                                data-test="nav-global-settings"
                              >
                                Global Settings
                              </NavLink>
                            )}
                          </MenuItem>
                        </div>
                      )}
                      <div className="py-1 border-t border-gray-100">
                        <MenuItem>
                          {({ focus }) => (
                            <button
                              type="button"
                              onClick={handleLogout}
                              data-test="nav-logout"
                              className={accountMenuItemCls(focus)}
                            >
                              Logout
                            </button>
                          )}
                        </MenuItem>
                      </div>
                    </MenuItems>
                  </Menu>
                ) : (
                  <Link
                    to="/login"
                    className="text-sm text-gray-700 hover:underline"
                    data-test="nav-login"
                  >
                    Login
                  </Link>
                )}
              </div>
            </div>
          </div>

          {/* Mobile nav panel */}
          <DisclosurePanel className="md:hidden border-t border-gray-200 bg-white">
            <nav className="mx-[2%] py-2 space-y-1" aria-label="Primary mobile">
              <NavLink to="/search" className={mobileNavCls} data-test="nav-search-mobile" onClick={() => close()}>Search</NavLink>
              {isAuthenticated && (
                <>
                  <NavLink to="/mailing-lists" className={mobileNavCls} data-test="nav-mailing-lists-mobile" onClick={() => close()}>Mailing Lists</NavLink>
                  <NavLink to="/titles"    className={mobileNavCls} data-test="nav-books-mobile"    onClick={() => close()}>Titles</NavLink>
                  <NavLink to="/authors"  className={mobileNavCls} data-test="nav-authors-mobile"  onClick={() => close()}>Authors</NavLink>
                  <NavLink to="/loans"    className={mobileNavCls} data-test="nav-loans-mobile"    onClick={() => close()}>Loans</NavLink>
                </>
              )}
              {!isAuthenticated && (
                <NavLink to="/login" className={mobileNavCls} data-test="nav-login-mobile" onClick={() => close()}>Login</NavLink>
              )}
              {isLibrarian && (
                <>
                  <div className="border-t border-gray-200 my-1" />
                  <NavLink to="/data-management"   className={mobileNavCls} data-test="nav-data-mobile"          onClick={() => close()}>Data Management</NavLink>
                  <NavLink to="/prices"            className={mobileNavCls} data-test="nav-prices-mobile"        onClick={() => close()}>Prices</NavLink>
                  <NavLink to="/sellers"           className={mobileNavCls} data-test="nav-sellers-mobile"       onClick={() => close()}>Sellers</NavLink>
                  <NavLink to="/savings"           className={mobileNavCls} data-test="nav-savings-mobile"       onClick={() => close()}>Savings</NavLink>
                  <NavLink to="/photos-management" className={mobileNavCls} data-test="nav-photos-mobile"        onClick={() => close()}>Photos</NavLink>
                </>
              )}
            </nav>
          </DisclosurePanel>
        </>
      )}
    </Disclosure>
  )
}
