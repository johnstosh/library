// (c) Copyright 2025 by Muczynski
import { catalogPreviewText, type CatalogPreviewBook } from '@/utils/catalogPreview'

interface CatalogPreviewLineProps {
  book: CatalogPreviewBook
  testId: string
  className?: string
}

/** Preview line under a title. Hidden when a music title has neither Mass part nor season. */
export function CatalogPreviewLine({
  book,
  testId,
  className = 'text-sm text-gray-500',
}: CatalogPreviewLineProps) {
  const text = catalogPreviewText(book)
  if (!text) return null
  return (
    <div className={className} data-test={testId}>
      {text}
    </div>
  )
}
