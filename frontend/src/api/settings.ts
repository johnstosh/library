// (c) Copyright 2025 by Muczynski
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import { queryKeys } from '@/config/queryClient'
import type { GlobalSettingsDto, TestEmailResultDto, UserDto, LibraryCardDesign } from '@/types/dtos'

export interface UserSettingsDto {
  username?: string
  currentPassword?: string  // For password verification
  password?: string
  xaiApiKey?: string
  googleApiKey?: string
  useXaiApiKey?: boolean
  useGoogleApiKey?: boolean
  googlePhotosApiKey?: string
  googlePhotosRefreshToken?: string
  googlePhotosTokenExpiry?: string
  googleClientSecret?: string
  googlePhotosAlbumId?: string
  lastPhotoTimestamp?: string
  libraryCardDesign?: LibraryCardDesign
  email?: string
  phone?: string
  receiveEmails?: boolean
}

// Global Settings API

export function useGlobalSettings() {
  return useQuery({
    queryKey: ['global-settings'],
    queryFn: () => api.get<GlobalSettingsDto>('/global-settings'),
  })
}

export function useUpdateGlobalSettings() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (settings: Partial<GlobalSettingsDto>) =>
      api.put<GlobalSettingsDto>('/global-settings', settings),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['global-settings'] })
    },
  })
}

export function useSendTestEmail() {
  return useMutation({
    mutationFn: (to?: string) =>
      api.post<TestEmailResultDto>('/global-settings/test-email', { to: to || undefined }),
  })
}

export function useSsoStatus() {
  return useQuery({
    queryKey: ['sso-status'],
    queryFn: () => api.get<{ ssoConfigured: boolean }>('/global-settings/sso-status', { requireAuth: false }),
  })
}

// User Settings API

export function useUserSettings() {
  return useQuery({
    queryKey: ['user-settings'],
    queryFn: () => api.get<UserDto>('/user-settings'),
  })
}

export function useUpdateUserSettings() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (settings: UserSettingsDto) =>
      api.put<UserDto>('/user-settings', settings),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['user-settings'] })
      queryClient.invalidateQueries({ queryKey: ['users', 'me'] })
      queryClient.invalidateQueries({ queryKey: queryKeys.mailingLists.subscriptions() })
    },
  })
}
