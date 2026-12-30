// (c) Copyright 2025 by Muczynski

export const BookStatus = {
  ACTIVE: 'ACTIVE',
  LOST: 'LOST',
  WITHDRAWN: 'WITHDRAWN',
  ON_ORDER: 'ON_ORDER',
  REQUESTED: 'REQUESTED',
} as const

export type BookStatus = (typeof BookStatus)[keyof typeof BookStatus]
export const ReadingDifficulty = {
  CHILDREN: 'children',
  ACCESSIBLE: 'accessible',
  MODERATE: 'moderate',
  DEMANDING: 'demanding',
  ADVANCED: 'advanced',
  UNSET: 'unset',
} as const

export type ReadingDifficulty = (typeof ReadingDifficulty)[keyof typeof ReadingDifficulty]

export const UserAuthority = {
  LIBRARIAN: 'LIBRARIAN',
  USER: 'USER',
} as const

export type UserAuthority = (typeof UserAuthority)[keyof typeof UserAuthority]

export const BookCoverType = {
  HARDCOVER: 'HARDCOVER',
  SOFTCOVER: 'SOFTCOVER',
  LIBRARY_BINDING: 'LIBRARY_BINDING',
  OTHER: 'OTHER',
  UNKNOWN: 'UNKNOWN',
} as const

export type BookCoverType = (typeof BookCoverType)[keyof typeof BookCoverType]

export const MainCharacterSex = {
  MALE: 'MALE',
  FEMALE: 'FEMALE',
} as const

export type MainCharacterSex = (typeof MainCharacterSex)[keyof typeof MainCharacterSex]

export const ItemType = {
  MUSIC: 'music',
  LITERATURE: 'literature',
  ART: 'art',
} as const

export type ItemType = (typeof ItemType)[keyof typeof ItemType]

export const EcclesiasticalApprovalType = {
  IMPRIMI_POTEST: 'imprimi_potest',
  NIHIL_OBSTAT: 'nihil_obstat',
  IMPRIMATUR: 'imprimatur',
  CONCORDAT: 'concordat',
  PERMISSU_SUPERIORUM: 'permissu_superiorum',
} as const

export type EcclesiasticalApprovalType =
  (typeof EcclesiasticalApprovalType)[keyof typeof EcclesiasticalApprovalType]
