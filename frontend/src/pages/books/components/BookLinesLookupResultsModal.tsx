// (c) Copyright 2026 by Muczynski
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { EntityLink } from '@/components/ui/EntityLink'
import type { BookLinesLookupResultDto } from '@/types/dtos'
import { approvalTypeLabel } from '@/utils/ecclesiasticalApprovals'

interface BookLinesLookupResultsModalProps {
  isOpen: boolean
  onClose: () => void
  results: BookLinesLookupResultDto[]
  isRunning?: boolean
}

export function BookLinesLookupResultsModal({
  isOpen,
  onClose,
  results,
  isRunning,
}: BookLinesLookupResultsModalProps) {
  const successCount = results.filter((result) => result.success).length
  const failedCount = results.filter((result) => !result.success).length

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="First & Last Lines"
      size="lg"
      footer={
        <div className="flex justify-end">
          <Button variant="primary" onClick={onClose} data-test="book-lines-results-close">
            Close
          </Button>
        </div>
      }
    >
      <div className="space-y-4">
        {results.length === 0 && isRunning ? (
          <p className="text-primary-800 font-medium" data-test="book-lines-standby">Please stand by...</p>
        ) : (
          <>
            <div className="bg-primary-50 border border-primary-200 rounded-lg p-3">
              <p className="text-primary-800 font-medium">
                {successCount} {successCount === 1 ? 'title' : 'titles'} read
                {failedCount > 0 && `, ${failedCount} skipped or failed`}
              </p>
            </div>
            <div className="max-h-96 overflow-y-auto space-y-3">
              {results.map((result) => (
                <div
                  key={result.bookId}
                  className={`rounded-lg p-3 border ${
                    result.success ? 'bg-green-50 border-green-200' : 'bg-yellow-50 border-yellow-200'
                  }`}
                >
                  <p className="font-medium">
                    <EntityLink to={`/titles/${result.bookId}`}>
                      {result.title || `Title #${result.bookId}`}
                    </EntityLink>
                  </p>
                  {result.success ? (
                    <div className="text-sm mt-2 space-y-1 whitespace-pre-wrap">
                      <p data-test={`book-lines-first-${result.bookId}`}>
                        First line: {result.incipit || 'not found'}
                        {result.firstLineLocation ? ` (${result.firstLineLocation})` : ''}
                      </p>
                      <p data-test={`book-lines-last-${result.bookId}`}>
                        Last line: {result.explicit || 'not found'}
                        {result.explicitLocation ? ` (${result.explicitLocation})` : ''}
                      </p>
                      <p>
                        Approvals:{' '}
                        {result.ecclesiasticalApprovals && result.ecclesiasticalApprovals.length > 0
                          ? result.ecclesiasticalApprovals
                              .map((approval) =>
                                [approvalTypeLabel(approval.type), approval.authorityName].filter(Boolean).join(' — '),
                              )
                              .join('; ')
                          : 'not found'}
                      </p>
                    </div>
                  ) : (
                    <p className="text-sm text-yellow-700 mt-1">{result.errorMessage || 'Could not read this title'}</p>
                  )}
                </div>
              ))}
            </div>
          </>
        )}
      </div>
    </Modal>
  )
}
