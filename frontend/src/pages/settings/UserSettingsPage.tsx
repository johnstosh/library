// (c) Copyright 2025 by Muczynski
import { useState, useEffect, useRef } from 'react'
import { useForm } from 'react-hook-form'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { ErrorMessage } from '@/components/ui/ErrorMessage'
import { TryAgainDialog } from '@/components/ui/TryAgainDialog'
import { isTransientApiError } from '@/utils/api'
import { SuccessMessage } from '@/components/ui/SuccessMessage'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { PageHeader } from '@/components/ui/PageHeader'
import { PageCard } from '@/components/ui/PageCard'
import { Checkbox } from '@/components/ui/Checkbox'
import { useUserSettings, useUpdateUserSettings } from '@/api/settings'
import { hashPassword } from '@/utils/auth'
import { isValidOptionalEmail, isValidOptionalPhone } from '@/utils/contact'
import { isSsoAccount } from '@/utils/sso'
import { useAuthStore } from '@/stores/authStore'

interface PasswordChangeForm {
  currentPassword: string
  newPassword: string
  confirmPassword: string
}

export function UserSettingsPage() {
  const { user, setUser } = useAuthStore()
  const [successMessage, setSuccessMessage] = useState('')
  const [errorMessage, setErrorMessage] = useState('')
  const [showTryAgainDialog, setShowTryAgainDialog] = useState(false)
  const [pendingError, setPendingError] = useState<unknown>(null)
  const [isRetrying, setIsRetrying] = useState(false)
  const [retryHandler, setRetryHandler] = useState<(() => Promise<void>) | null>(null)
  const [xaiApiKey, setXaiApiKey] = useState('')
  const [googleApiKey, setGoogleApiKey] = useState('')
  const [useXaiApiKey, setUseXaiApiKey] = useState(true)
  const [useGoogleApiKey, setUseGoogleApiKey] = useState(false)
  const [googlePhotosAlbumId, setGooglePhotosAlbumId] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [receiveEmails, setReceiveEmails] = useState(true)

  const { data: userSettings, refetch } = useUserSettings()
  const updateUserSettings = useUpdateUserSettings()

  const {
    register,
    handleSubmit,
    formState: { errors },
    reset,
  } = useForm<PasswordChangeForm>()

  const isSsoUser = isSsoAccount(user) || isSsoAccount(userSettings)
  const isLibrarian = user?.authority === 'LIBRARIAN'

  const onSubmit = async (data: PasswordChangeForm) => {
    setSuccessMessage('')
    setErrorMessage('')

    // Validate passwords match
    if (data.newPassword !== data.confirmPassword) {
      setErrorMessage('New passwords do not match')
      return
    }

    // Hash passwords before sending
    const currentPasswordHashed = await hashPassword(data.currentPassword)
    const newPasswordHashed = await hashPassword(data.newPassword)

    try {
      await updateUserSettings.mutateAsync({
        currentPassword: currentPasswordHashed,
        password: newPasswordHashed,
      })
      setSuccessMessage('Password changed successfully')
      reset()
    } catch (error) {
      setPendingError(error)
      if (isTransientApiError(error)) {
        setRetryHandler(() => async () => { await handleSubmit(onSubmit)() })
        setShowTryAgainDialog(true)
      } else {
        setErrorMessage(error instanceof Error ? error.message : 'Failed to change password')
      }
    }
  }

  const handleAuthorizeGooglePhotos = () => {
    const origin = window.location.origin
    window.location.href = `/api/oauth/google/authorize?origin=${encodeURIComponent(origin)}`
  }

  const handleRevokeGooglePhotos = async () => {
    if (!confirm('Are you sure you want to revoke Google Photos access?')) {
      return
    }

    try {
      const response = await fetch('/api/oauth/google/revoke', {
        method: 'POST',
        credentials: 'include',
      })

      if (!response.ok) {
        throw new Error('Failed to revoke access')
      }

      // Refresh user settings to reflect the change
      await refetch()
      setSuccessMessage('Google Photos access revoked')
    } catch {
      setErrorMessage('Failed to revoke Google Photos access')
    }
  }

  const handleSaveXaiApiKey = async () => {
    setSuccessMessage('')
    setErrorMessage('')

    try {
      await updateUserSettings.mutateAsync({
        xaiApiKey: xaiApiKey || '',
      })
      setSuccessMessage('XAI API Key updated successfully')
    } catch (error) {
      setPendingError(error)
      if (isTransientApiError(error)) {
        setRetryHandler(() => async () => { await handleSaveXaiApiKey() })
        setShowTryAgainDialog(true)
      } else {
        setErrorMessage(error instanceof Error ? error.message : 'Failed to update XAI API Key')
      }
    }
  }

  const handleSaveGoogleApiKey = async () => {
    setSuccessMessage('')
    setErrorMessage('')

    try {
      await updateUserSettings.mutateAsync({
        googleApiKey: googleApiKey || '',
      })
      setSuccessMessage('Google API Key updated successfully')
    } catch (error) {
      setPendingError(error)
      if (isTransientApiError(error)) {
        setRetryHandler(() => async () => { await handleSaveGoogleApiKey() })
        setShowTryAgainDialog(true)
      } else {
        setErrorMessage(error instanceof Error ? error.message : 'Failed to update Google API Key')
      }
    }
  }

  const handleToggleAiProvider = async (provider: 'xai' | 'google', checked: boolean) => {
    setSuccessMessage('')
    setErrorMessage('')

    const nextXai = provider === 'xai' ? checked : checked ? false : useXaiApiKey
    const nextGoogle = provider === 'google' ? checked : checked ? false : useGoogleApiKey
    setUseXaiApiKey(nextXai)
    setUseGoogleApiKey(nextGoogle)

    try {
      await updateUserSettings.mutateAsync({
        useXaiApiKey: nextXai,
        useGoogleApiKey: nextGoogle,
      })
      setSuccessMessage('AI provider updated successfully')
    } catch (error) {
      setUseXaiApiKey(useXaiApiKey)
      setUseGoogleApiKey(useGoogleApiKey)
      setPendingError(error)
      if (isTransientApiError(error)) {
        setRetryHandler(() => async () => { await handleToggleAiProvider(provider, checked) })
        setShowTryAgainDialog(true)
      } else {
        setErrorMessage(error instanceof Error ? error.message : 'Failed to update AI provider')
      }
    }
  }

  const handleSaveGooglePhotosAlbumId = async () => {
    setSuccessMessage('')
    setErrorMessage('')

    try {
      await updateUserSettings.mutateAsync({
        googlePhotosAlbumId: googlePhotosAlbumId || '',
      })
      setSuccessMessage('Google Photos Album ID updated successfully')
    } catch (error) {
      setPendingError(error)
      if (isTransientApiError(error)) {
        setRetryHandler(() => async () => { await handleSaveGooglePhotosAlbumId() })
        setShowTryAgainDialog(true)
      } else {
        setErrorMessage(error instanceof Error ? error.message : 'Failed to update Album ID')
      }
    }
  }

  const handleSaveContactInfo = async () => {
    setSuccessMessage('')
    setErrorMessage('')

    if (!isSsoUser && !isValidOptionalEmail(email)) {
      setErrorMessage('Enter a valid email address or leave it blank')
      return
    }
    if (!isValidOptionalPhone(phone)) {
      setErrorMessage('Enter a valid phone number or leave it blank')
      return
    }

    try {
      const saved = await updateUserSettings.mutateAsync({
        ...(isSsoUser ? {} : { email: email.trim() }),
        phone: phone.trim(),
        receiveEmails,
      })
      if (user && setUser) {
        setUser({ ...user, receiveEmails: saved.receiveEmails !== false })
      }
      setSuccessMessage('Contact information updated successfully')
    } catch (error) {
      setPendingError(error)
      if (isTransientApiError(error)) {
        setRetryHandler(() => async () => { await handleSaveContactInfo() })
        setShowTryAgainDialog(true)
      } else {
        setErrorMessage(error instanceof Error ? error.message : 'Failed to update contact information')
      }
    }
  }

  const menuReceiveEmails = user?.receiveEmails
  const seenReceiveEmails = useRef(menuReceiveEmails)

  useEffect(() => {
    if (menuReceiveEmails === undefined) return
    if (seenReceiveEmails.current === menuReceiveEmails) return
    seenReceiveEmails.current = menuReceiveEmails
    setReceiveEmails(menuReceiveEmails !== false)
  }, [menuReceiveEmails])

  // Initialize form fields from userSettings
  useEffect(() => {
    if (!userSettings) return
    const next = userSettings.receiveEmails !== false
    setXaiApiKey(userSettings.xaiApiKey || '')
    setGoogleApiKey(userSettings.googleApiKey || '')
    setUseXaiApiKey(userSettings.useXaiApiKey ?? true)
    setUseGoogleApiKey(userSettings.useGoogleApiKey ?? false)
    setGooglePhotosAlbumId(userSettings.googlePhotosAlbumId || '')
    setEmail(userSettings.email || '')
    setPhone(userSettings.phone || '')
    setReceiveEmails(next)
    const current = useAuthStore.getState().user
    if (current && current.receiveEmails !== next) {
      useAuthStore.getState().setUser({ ...current, receiveEmails: next })
    }
  }, [userSettings])

  // Handle OAuth callback messages
  useEffect(() => {
    const params = new URLSearchParams(window.location.search)
    const oauthSuccess = params.get('oauth_success')
    const oauthError = params.get('oauth_error')

    if (oauthSuccess === 'true') {
      setSuccessMessage('Google Photos authorized successfully')
      refetch() // Reload user settings
      // Clean URL
      window.history.replaceState({}, '', '/settings')
    } else if (oauthError) {
      setErrorMessage(`OAuth error: ${oauthError}`)
      window.history.replaceState({}, '', '/settings')
    }
  }, [refetch])

  return (
    <div className="max-w-2xl mx-auto">
      <PageHeader title="User Settings" />

      <PageCard>
        <div className="mb-8">
          <h2 className="text-xl font-semibold text-gray-900 mb-4">Account Information</h2>
          <div className="space-y-2">
            <div>
              <span className="text-sm font-medium text-gray-500">Name:</span>
              <span className="ml-2 text-gray-900">{user?.username}</span>
            </div>
            {isSsoUser && (
              <div>
                <span className="text-sm font-medium text-gray-500">Account Type:</span>
                <StatusBadge tone="info" className="ml-2">Google SSO</StatusBadge>
              </div>
            )}
            <div>
              <span className="text-sm font-medium text-gray-500">Authority:</span>
              <span className="ml-2 text-gray-900">{user?.authority}</span>
            </div>
          </div>
        </div>

        {successMessage && <SuccessMessage message={successMessage} className="mb-4" />}
        {errorMessage && <ErrorMessage message={errorMessage} className="mb-4" />}

        <div className="border-t pt-6 mb-8">
          <h2 className="text-xl font-semibold text-gray-900 mb-4">Contact Information</h2>
          <p className="text-sm text-gray-600 mb-4">
            Email and phone are optional. Librarians use them to reach you about your library card and loans.
          </p>
          <div className="space-y-4">
            <Input
              label="Email address"
              type="email"
              value={email}
              onChange={isSsoUser ? undefined : (e) => setEmail(e.target.value)}
              readOnly={isSsoUser}
              disabled={isSsoUser}
              placeholder="you@example.com"
              data-test="settings-email"
              autoComplete="email"
              helpText={isSsoUser ? 'This email comes from your sign-in provider and cannot be changed here.' : undefined}
            />
            <Input
              label="Phone number"
              type="tel"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              placeholder="(555) 123-4567"
              data-test="settings-phone"
              autoComplete="tel"
            />
            <Checkbox
              label="Receive email notifications"
              checked={receiveEmails}
              onChange={(e) => setReceiveEmails(e.target.checked)}
              data-test="receive-emails"
            />
            <p className="text-sm text-gray-600">
              Loan and library card notices go to the email address above.
            </p>
            <div className="flex justify-end">
              <Button
                type="button"
                variant="primary"
                onClick={handleSaveContactInfo}
                isLoading={updateUserSettings.isPending}
                data-test="save-contact-info"
              >
                Save contact information
              </Button>
            </div>
          </div>
        </div>

        {isSsoUser ? (
          <div className="bg-primary-50 border border-primary-200 rounded-lg p-4 mb-6">
            <p className="text-sm text-primary-900">
              You are signed in with Google. Password changes are managed through your Google account.
            </p>
          </div>
        ) : (
          <div className="border-t pt-6">
            <h2 className="text-xl font-semibold text-gray-900 mb-4">Change Password</h2>

            <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
              <Input
                label="Current Password"
                type="password"
                {...register('currentPassword', { required: 'Current password is required' })}
                error={errors.currentPassword?.message}
                data-test="current-password"
                required
              />

              <Input
                label="New Password"
                type="password"
                {...register('newPassword', {
                  required: 'New password is required',
                  minLength: {
                    value: 8,
                    message: 'Password must be at least 8 characters',
                  },
                })}
                error={errors.newPassword?.message}
                data-test="new-password"
                helpText="Password must be at least 8 characters"
                required
              />

              <Input
                label="Confirm New Password"
                type="password"
                {...register('confirmPassword', { required: 'Please confirm your new password' })}
                error={errors.confirmPassword?.message}
                data-test="confirm-password"
                required
              />

              <div className="flex justify-end gap-3 pt-4">
                <Button
                  type="button"
                  variant="ghost"
                  onClick={() => {
                    reset()
                    setSuccessMessage('')
                    setErrorMessage('')
                  }}
                  data-test="cancel-password-change"
                >
                  Cancel
                </Button>
                <Button
                  type="submit"
                  variant="primary"
                  isLoading={updateUserSettings.isPending}
                  data-test="change-password-submit"
                >
                  Change Password
                </Button>
              </div>
            </form>
          </div>
        )}

        {isLibrarian && (
          <div className="border-t pt-6">
            <h2 className="text-xl font-semibold mb-4">XAI Configuration</h2>
            <div className="space-y-4">
              <div>
                <label htmlFor="xai-api-key" className="block text-sm font-medium mb-1">
                  XAI API Key
                </label>
                <div className="flex gap-3">
                  <Input
                    id="xai-api-key"
                    type="password"
                    placeholder="Enter XAI API key"
                    value={xaiApiKey}
                    onChange={(e) => setXaiApiKey(e.target.value)}
                    data-test="xai-api-key-input"
                    className="flex-1"
                  />
                  <Button onClick={handleSaveXaiApiKey} data-test="save-xai-api-key-button">
                    Save
                  </Button>
                </div>
                <p className="text-sm text-gray-600 mt-1">
                  API key for XAI integration (optional)
                </p>
              </div>
              <Checkbox
                label="Use xAI (Grok)"
                checked={useXaiApiKey}
                onChange={(e) => handleToggleAiProvider('xai', e.target.checked)}
                data-test="use-xai-api-key"
              />
            </div>
          </div>
        )}

        {isLibrarian && (
          <div className="border-t pt-6">
            <h2 className="text-xl font-semibold mb-4">Google API</h2>
            <div className="space-y-4">
              <div>
                <label htmlFor="google-api-key" className="block text-sm font-medium mb-1">
                  Google API Key
                </label>
                <div className="flex gap-3">
                  <Input
                    id="google-api-key"
                    type="password"
                    placeholder="Enter Google API key"
                    value={googleApiKey}
                    onChange={(e) => setGoogleApiKey(e.target.value)}
                    data-test="google-api-key-input"
                    className="flex-1"
                  />
                  <Button onClick={handleSaveGoogleApiKey} data-test="save-google-api-key-button">
                    Save
                  </Button>
                </div>
                <p className="text-sm text-gray-600 mt-1">
                  API key for Gemini. Calls use the free-tier model gemini-3.5-flash-lite.
                </p>
              </div>
              <Checkbox
                label="Use Google (Gemini)"
                checked={useGoogleApiKey}
                onChange={(e) => handleToggleAiProvider('google', e.target.checked)}
                data-test="use-google-api-key"
              />
              {useGoogleApiKey && !googleApiKey.trim() && (
                <p className="text-sm text-amber-700" data-test="google-api-key-missing">
                  Add a Google API key before Gemini calls can run.
                </p>
              )}
            </div>
          </div>
        )}

        {isLibrarian && (
          <div className="border-t pt-6">
            <h2 className="text-xl font-semibold mb-4">Google Photos Integration</h2>
            <div className="space-y-4">
              <div>
                <label className="block text-sm font-medium mb-2">
                  Authorization Status
                </label>
                {userSettings?.googlePhotosApiKey ? (
                  <div className="flex items-center gap-3">
                    <StatusBadge tone="success">Authorized</StatusBadge>
                    <Button
                      variant="secondary"
                      onClick={handleRevokeGooglePhotos}
                      data-test="revoke-google-photos-button"
                    >
                      Revoke Access
                    </Button>
                  </div>
                ) : (
                  <div className="flex items-center gap-3">
                    <StatusBadge tone="neutral">Not Authorized</StatusBadge>
                    <Button
                      onClick={handleAuthorizeGooglePhotos}
                      data-test="authorize-google-photos-button"
                    >
                      Authorize Google Photos
                    </Button>
                  </div>
                )}
                {userSettings?.googlePhotosTokenExpiry && (
                  <p className="text-sm text-gray-600 mt-2">
                    Token expires: {new Date(userSettings.googlePhotosTokenExpiry).toLocaleString()}
                  </p>
                )}
              </div>

              <div>
                <label htmlFor="google-photos-album-id" className="block text-sm font-medium mb-1">
                  Google Photos Album ID
                </label>
                <div className="flex gap-3">
                  <Input
                    id="google-photos-album-id"
                    type="text"
                    placeholder="Album ID from Google Photos"
                    value={googlePhotosAlbumId}
                    onChange={(e) => setGooglePhotosAlbumId(e.target.value)}
                    className="font-mono flex-1"
                    data-test="google-photos-album-id-input"
                  />
                  <Button onClick={handleSaveGooglePhotosAlbumId} data-test="save-album-id-button">
                    Save
                  </Button>
                </div>
                <p className="text-sm text-gray-600 mt-1">
                  Permanent album ID for photo exports
                </p>
              </div>

              {userSettings?.lastPhotoTimestamp && (
                <div>
                  <label className="block text-sm font-medium mb-1">
                    Last Photo Sync
                  </label>
                  <p className="text-sm text-gray-700">
                    {new Date(userSettings.lastPhotoTimestamp).toLocaleString()}
                  </p>
                </div>
              )}
            </div>
          </div>
        )}
      </PageCard>
      <TryAgainDialog
        isOpen={showTryAgainDialog}
        onClose={() => {
          setShowTryAgainDialog(false)
          setPendingError(null)
          setIsRetrying(false)
          setRetryHandler(null)
        }}
        onTryAgain={async () => {
          if (!retryHandler) return
          setIsRetrying(true)
          try {
            await retryHandler()
            setShowTryAgainDialog(false)
            setPendingError(null)
            setRetryHandler(null)
          } finally {
            setIsRetrying(false)
          }
        }}
        error={pendingError}
        isRetrying={isRetrying}
      />

    </div>

  )
}