// (c) Copyright 2025 by Muczynski
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { Select } from '@/components/ui/Select'
import {
  APPROVAL_TYPE_OPTIONS,
  emptyApprovalForm,
  type EcclesiasticalApprovalForm,
} from '@/utils/ecclesiasticalApprovals'

interface EcclesiasticalApprovalsEditorProps {
  rows: EcclesiasticalApprovalForm[]
  onChange: (rows: EcclesiasticalApprovalForm[]) => void
}

export function EcclesiasticalApprovalsEditor({ rows, onChange }: EcclesiasticalApprovalsEditorProps) {
  const update = (index: number, patch: Partial<EcclesiasticalApprovalForm>) => {
    onChange(rows.map((row, i) => (i === index ? { ...row, ...patch } : row)))
  }

  return (
    <div className="space-y-4 rounded-md border border-gray-200 p-4" data-test="book-ecclesiastical-approvals">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-sm font-semibold text-gray-700">Ecclesiastical approvals</h2>
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => onChange([...rows, emptyApprovalForm()])}
          data-test="book-ecclesiastical-approval-add"
        >
          Add approval
        </Button>
      </div>
      <p className="text-sm text-gray-500">
        Imprimi potest, nihil obstat, imprimatur, concordat, or permissu superiorum. A title can have more than one.
      </p>
      {rows.map((row, index) => (
        <div
          key={index}
          className="space-y-3 rounded-md border border-gray-100 p-3"
          data-test="book-ecclesiastical-approval-row"
        >
          <Select
            label="Type"
            value={row.type}
            onChange={(e) => update(index, { type: e.target.value })}
            options={APPROVAL_TYPE_OPTIONS}
            data-test={`book-ecclesiastical-approval-type-${index}`}
          />
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Input
              label="Authority name"
              value={row.authorityName}
              onChange={(e) => update(index, { authorityName: e.target.value })}
              placeholder="Francis Cardinal Spellman"
              data-test={`book-ecclesiastical-approval-authority-name-${index}`}
            />
            <Input
              label="Authority title"
              value={row.authorityTitle}
              onChange={(e) => update(index, { authorityTitle: e.target.value })}
              placeholder="Archbishop of New York"
              helpText="Office held, when a vicar general signs instead of the bishop."
              data-test={`book-ecclesiastical-approval-authority-title-${index}`}
            />
            <Input
              label="Jurisdiction"
              value={row.jurisdiction}
              onChange={(e) => update(index, { jurisdiction: e.target.value })}
              placeholder="Archdiocese of New York"
              data-test={`book-ecclesiastical-approval-jurisdiction-${index}`}
            />
            <Input
              label="Date"
              value={row.date}
              onChange={(e) => update(index, { date: e.target.value })}
              placeholder="1954-03-19"
              helpText="A year (1954) or a full date (1954-03-19)."
              data-test={`book-ecclesiastical-approval-date-${index}`}
            />
          </div>
          <Input
            label="Edition note"
            value={row.editionNote}
            onChange={(e) => update(index, { editionNote: e.target.value })}
            placeholder="Granted for 1948 ed."
            helpText="Use this when the approval is for an earlier edition than the printing in hand."
            data-test={`book-ecclesiastical-approval-edition-note-${index}`}
          />
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={() => onChange(rows.filter((_, i) => i !== index))}
            data-test={`book-ecclesiastical-approval-remove-${index}`}
          >
            Remove
          </Button>
        </div>
      ))}
    </div>
  )
}
