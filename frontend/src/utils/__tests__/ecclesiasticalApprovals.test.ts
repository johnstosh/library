// (c) Copyright 2025 by Muczynski
import { describe, expect, it } from 'vitest'
import {
  APPROVAL_DATE_MESSAGE,
  APPROVAL_TYPE_MESSAGE,
  approvalDetailLines,
  approvalFormsFrom,
  approvalsForSave,
  approvalTypeLabel,
} from '@/utils/ecclesiasticalApprovals'

describe('ecclesiastical approvals', () => {
  it('keeps the example and a year-only nihil obstat', () => {
    const saved = approvalsForSave(approvalFormsFrom([
      {
        type: 'imprimatur',
        authorityName: ' Francis Cardinal Spellman ',
        authorityTitle: 'Archbishop of New York',
        jurisdiction: 'Archdiocese of New York',
        date: '1954-03-19',
        editionNote: 'Granted for 1948 ed.',
      },
      {
        type: 'nihil_obstat',
        authorityName: 'John M. A. Fearns',
        date: '1954',
      },
    ]))

    expect(saved.error).toBeUndefined()
    expect(saved.rows).toEqual([
      {
        type: 'imprimatur',
        authorityName: 'Francis Cardinal Spellman',
        authorityTitle: 'Archbishop of New York',
        jurisdiction: 'Archdiocese of New York',
        date: '1954-03-19',
        editionNote: 'Granted for 1948 ed.',
      },
      {
        type: 'nihil_obstat',
        authorityName: 'John M. A. Fearns',
        date: '1954',
      },
    ])
    expect(approvalTypeLabel('imprimatur')).toBe('Imprimatur')
    expect(approvalTypeLabel('nihil_obstat')).toBe('Nihil obstat')
    expect(approvalDetailLines(saved.rows[0])).toEqual([
      'Francis Cardinal Spellman, Archbishop of New York',
      'Archdiocese of New York',
      '1954-03-19',
      'Granted for 1948 ed.',
    ])
  })

  it('drops a blank row and rejects text without a type or a bad date', () => {
    expect(approvalsForSave([
      {
        type: '',
        authorityName: '  ',
        authorityTitle: '',
        jurisdiction: '',
        date: '',
        editionNote: '',
      },
    ]).rows).toEqual([])

    expect(approvalsForSave([
      {
        type: '',
        authorityName: 'Francis Cardinal Spellman',
        authorityTitle: '',
        jurisdiction: '',
        date: '',
        editionNote: '',
      },
    ]).error).toBe(APPROVAL_TYPE_MESSAGE)

    for (const date of ['1954-03', 'March 19, 1954', '1954-02-29', '0000']) {
      expect(approvalsForSave([
        {
          type: 'imprimatur',
          authorityName: '',
          authorityTitle: '',
          jurisdiction: '',
          date,
          editionNote: '',
        },
      ]).error).toBe(APPROVAL_DATE_MESSAGE)
    }
  })
})
