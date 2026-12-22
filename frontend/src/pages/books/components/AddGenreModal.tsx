// (c) Copyright 2025 by Muczynski
import { useEffect, useState } from 'react'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import type { AddGenreResultDto } from '@/types/dtos'
import { formatBookLabel, GenreChips } from './BookLabelFilters'

export function describeAddGenreResult(result: AddGenreResultDto): string {
  const name = formatBookLabel(result.genre)
  if (result.addedCount === 0 && result.missingCount === 0) {
    if (result.alreadyHadCount === 1) {
      return `${name} was already on the selected title.`
    }
    return `${name} was already on all ${result.alreadyHadCount} selected titles.`
  }
  const added = result.addedCount === 1 ? '1 title' : `${result.addedCount} titles`
  const notes: string[] = []
  if (result.alreadyHadCount > 0) {
    notes.push(
      result.alreadyHadCount === 1 ? '1 already had it' : `${result.alreadyHadCount} already had it`,
    )
  }
  if (result.missingCount > 0) {
    notes.push(result.missingCount === 1 ? '1 was not found' : `${result.missingCount} were not found`)
  }
  const base = `Added ${name} to ${added}`
  return notes.length === 0 ? `${base}.` : `${base}. ${notes.join('. ')}.`
}

interface AddGenreModalProps {
  isOpen: boolean
  selectedCount: number
  isSaving: boolean
  onClose: () => void
  onConfirm: (genre: string) => void
}

export function AddGenreModal({
  isOpen,
  selectedCount,
  isSaving,
  onClose,
  onConfirm,
}: AddGenreModalProps) {
  const [genre, setGenre] = useState<string | null>(null)

  useEffect(() => {
    if (isOpen) {
      setGenre(null)
    }
  }, [isOpen])

  const titleWord = selectedCount === 1 ? 'title' : 'titles'

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="Add Genre"
      size="xl"
      data-test="add-genre-modal"
      footer={
        <div className="flex justify-end gap-2">
          <Button variant="ghost" onClick={onClose} data-test="add-genre-cancel" disabled={isSaving}>
            Cancel
          </Button>
          <Button
            variant="primary"
            data-test="add-genre-confirm"
            disabled={genre == null}
            isLoading={isSaving}
            onClick={() => {
              if (genre != null) onConfirm(genre)
            }}
          >
            {genre == null ? 'Add genre' : `Add ${formatBookLabel(genre)}`}
          </Button>
        </div>
      }
    >
      <p className="text-sm text-gray-600 mb-3">
        Choose one genre to add to {selectedCount} selected {titleWord}. A title that already has that genre is left
        unchanged.
      </p>
      <GenreChips
        selected={genre == null ? [] : [genre]}
        onToggle={(next) => setGenre((current) => (current === next ? null : next))}
        dataTest="add-genre-chips"
        chipDataTestPrefix="add-genre-chip"
        rows={6}
      />
    </Modal>
  )
}
