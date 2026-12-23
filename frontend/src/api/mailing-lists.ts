// (c) Copyright 2026 by Muczynski
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import { queryKeys } from '@/config/queryClient'

export type MailingListId =
  | 'LIVES_OF_SAINTS'
  | 'LIVES_OF_MEN_SAINTS'
  | 'LIVES_OF_WOMEN_SAINTS'
  | 'CHILDRENS_FICTION'
  | 'READ_ALOUD_BOOKS'
  | 'NEW_CATALOG_ENTRIES'
  | 'ADULT_FICTION'
  | 'MARIAN_SONGS'

export type MailingFrequency = 'DAILY' | 'WEEKLY' | 'MONTHLY'

export interface MailingListSignupRequest {
  lists: MailingListId[]
  frequency: MailingFrequency
}

export interface MailingListSignupLine {
  list: MailingListId
  displayName: string
  frequency: MailingFrequency
  status: 'created' | 'resubscribed' | 'already_subscribed'
  message?: string
  sent: boolean
}

export interface MailingListSignupResponse {
  results: MailingListSignupLine[]
}

export interface MailingListSubscription {
  list: MailingListId
  displayName: string
  frequency: MailingFrequency
}

export interface MailingListSubscriptionsResponse {
  subscriptions: MailingListSubscription[]
}

export interface MailingListUnsubscribeResponse {
  list: MailingListId
  displayName: string
  status: 'unsubscribed' | 'already_unsubscribed'
}

export function useMailingListSubscriptions() {
  return useQuery({
    queryKey: queryKeys.mailingLists.subscriptions(),
    queryFn: () => api.get<MailingListSubscriptionsResponse>('/mailing-lists/subscriptions'),
  })
}

export function useJoinMailingLists() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (data: MailingListSignupRequest) =>
      api.post<MailingListSignupResponse>('/mailing-lists/subscriptions', data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.mailingLists.subscriptions() })
    },
  })
}

export function useUnsubscribeMailingList() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (list: MailingListId) =>
      api.delete<MailingListUnsubscribeResponse>(`/mailing-lists/subscriptions/${list}`),
    onSuccess: (_response, list) => {
      queryClient.setQueryData<MailingListSubscriptionsResponse>(
        queryKeys.mailingLists.subscriptions(),
        (current) =>
          current
            ? { subscriptions: current.subscriptions.filter((row) => row.list !== list) }
            : current,
      )
    },
  })
}
