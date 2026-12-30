// (c) Copyright 2025 by Muczynski
import type { EcclesiasticalApproval } from '@/types/dtos'
import { EcclesiasticalApprovalType, type EcclesiasticalApprovalType as ApprovalType } from '@/types/enums'

export const APPROVAL_DATE_MESSAGE =
  'Approval date must be a year (YYYY) or a full date (YYYY-MM-DD).'
export const APPROVAL_TYPE_MESSAGE = 'Choose the kind of approval.'

export const APPROVAL_TYPE_OPTIONS: { value: string; label: string }[] = [
  { value: '', label: 'Choose type' },
  { value: EcclesiasticalApprovalType.IMPRIMI_POTEST, label: 'Imprimi potest' },
  { value: EcclesiasticalApprovalType.NIHIL_OBSTAT, label: 'Nihil obstat' },
  { value: EcclesiasticalApprovalType.IMPRIMATUR, label: 'Imprimatur' },
  { value: EcclesiasticalApprovalType.CONCORDAT, label: 'Concordat' },
  { value: EcclesiasticalApprovalType.PERMISSU_SUPERIORUM, label: 'Permissu superiorum' },
]

export interface EcclesiasticalApprovalForm {
  type: string
  authorityName: string
  authorityTitle: string
  jurisdiction: string
  date: string
  editionNote: string
}

export function emptyApprovalForm(): EcclesiasticalApprovalForm {
  return {
    type: '',
    authorityName: '',
    authorityTitle: '',
    jurisdiction: '',
    date: '',
    editionNote: '',
  }
}

export function approvalTypeLabel(type?: string | null): string {
  return APPROVAL_TYPE_OPTIONS.find((option) => option.value === type)?.label ?? type ?? ''
}

export function approvalFormsFrom(rows?: EcclesiasticalApproval[] | null): EcclesiasticalApprovalForm[] {
  return (rows ?? []).map((row) => ({
    type: row.type ?? '',
    authorityName: row.authorityName ?? '',
    authorityTitle: row.authorityTitle ?? '',
    jurisdiction: row.jurisdiction ?? '',
    date: row.date ?? '',
    editionNote: row.editionNote ?? '',
  }))
}

/** Lines under the type name. Blank fields are left out. */
export function approvalDetailLines(row: {
  authorityName?: string | null
  authorityTitle?: string | null
  jurisdiction?: string | null
  date?: string | null
  editionNote?: string | null
}): string[] {
  const who = [row.authorityName, row.authorityTitle]
    .map((part) => part?.trim())
    .filter((part): part is string => !!part)
    .join(', ')
  return [who, row.jurisdiction, row.date, row.editionNote]
    .map((part) => part?.trim() ?? '')
    .filter((part) => part.length > 0)
}

export interface ApprovalSaveResult {
  rows: EcclesiasticalApproval[]
  error?: string
}

/**
 * Drop a blank row. A row with text and no type, or a date that is not
 * YYYY or YYYY-MM-DD, is an error. Order is kept.
 */
export function approvalsForSave(forms: EcclesiasticalApprovalForm[]): ApprovalSaveResult {
  const rows: EcclesiasticalApproval[] = []
  for (const form of forms) {
    const authorityName = form.authorityName.trim()
    const authorityTitle = form.authorityTitle.trim()
    const jurisdiction = form.jurisdiction.trim()
    const date = form.date.trim()
    const editionNote = form.editionNote.trim()
    const type = form.type.trim()
    const blank = !type && !authorityName && !authorityTitle && !jurisdiction && !date && !editionNote
    if (blank) continue
    if (!type) return { rows: [], error: APPROVAL_TYPE_MESSAGE }
    const dateError = approvalDateError(date)
    if (dateError) return { rows: [], error: dateError }
    const row: EcclesiasticalApproval = { type: type as ApprovalType }
    if (authorityName) row.authorityName = authorityName
    if (authorityTitle) row.authorityTitle = authorityTitle
    if (jurisdiction) row.jurisdiction = jurisdiction
    if (date) row.date = date
    if (editionNote) row.editionNote = editionNote
    rows.push(row)
  }
  return { rows }
}

export function approvalDateError(value: string): string | undefined {
  if (!value) return undefined
  if (/^\d{4}$/.test(value)) {
    return value === '0000' ? APPROVAL_DATE_MESSAGE : undefined
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return APPROVAL_DATE_MESSAGE
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  const date = new Date(Date.UTC(year, month - 1, day))
  if (
    date.getUTCFullYear() !== year
    || date.getUTCMonth() !== month - 1
    || date.getUTCDate() !== day
  ) {
    return APPROVAL_DATE_MESSAGE
  }
  return undefined
}
