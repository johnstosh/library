// (c) Copyright 2025 by Muczynski
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { EntityLink } from '@/components/ui/EntityLink'
import type { GenreLookupResultDto } from '@/types/dtos'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { formatBookLabel } from './BookLabelFilters'

interface GenreLookupResultsModalProps {
  isOpen: boolean
  onClose: () => void
  results: GenreLookupResultDto[]
  isRunning?: boolean
}

export function GenreLookupResultsModal({ isOpen, onClose, results, isRunning }: GenreLookupResultsModalProps) {
  const successCount = results.filter((r) => r.success).length
  const failedCount = results.filter((r) => !r.success).length

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="Genre Lookup Results"
      size="lg"
      footer={
        <div className="flex justify-end">
          <Button variant="primary" onClick={onClose} data-test="genre-lookup-results-close">
            Close
          </Button>
        </div>
      }
    >
      <div className="space-y-4">
        {results.length === 0 && isRunning ? (
          <p className="text-primary-800 font-medium" data-test="genre-lookup-standby">Please stand by...</p>
        ) : (
          <>
        <div className="bg-primary-50 border border-primary-200 rounded-lg p-3">
          <p className="text-primary-800 font-medium">
            {successCount} {successCount === 1 ? 'title' : 'titles'} processed successfully
            {failedCount > 0 && `, ${failedCount} skipped or failed`}
          </p>
        </div>

        <div className="max-h-96 overflow-y-auto space-y-3">
          {results.map((result) => (
            <div
              key={result.bookId}
              className={`rounded-lg p-3 border ${
                result.success
                  ? 'bg-green-50 border-green-200'
                  : 'bg-yellow-50 border-yellow-200'
              }`}
            >
              <div className="flex items-start justify-between">
                <div className="flex-1">
                  <p className="font-medium">
                    <EntityLink to={`/titles/${result.bookId}`}>
                      {result.title || `Title #${result.bookId}`}
                    </EntityLink>
                  </p>
                  {result.success && result.suggestedGenres && result.suggestedGenres.length > 0 ? (
                    <div className="flex flex-wrap gap-1 mt-2">
                      {result.suggestedGenres.map((genre) => (
                        <StatusBadge key={genre} tone="accent" shape="rounded">
                          {formatBookLabel(genre)}
                        </StatusBadge>
                      ))}
                    </div>
                  ) : (
                    <p className="text-sm text-yellow-700 mt-1">
                      {result.errorMessage || 'No genres suggested'}
                    </p>
                  )}
                </div>
                <span className={`text-sm ${result.success ? 'text-green-600' : 'text-yellow-600'}`}>
                  {result.success ? 'Suggested' : 'Skipped'}
                </span>
              </div>
            </div>
          ))}
        </div>
          </>
        )}
      </div>
    </Modal>
  )
}
