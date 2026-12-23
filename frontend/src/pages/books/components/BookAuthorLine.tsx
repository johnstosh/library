// (c) Copyright 2025 by Muczynski
import { EntityLink } from '@/components/ui/EntityLink'
import { IconButton } from '@/components/ui/IconButton'
import { GrokipediaIcon } from '@/components/ui/Icons'
import type { BookDto } from '@/types/dtos'
import { previewAuthorCredit } from '@/utils/catalogPreview'
import { grokipediaUrls, truncate } from '@/utils/formatters'

interface BookAuthorLineProps {
  book: Pick<BookDto, 'id' | 'author' | 'authorId' | 'authorGrokipediaUrl' | 'additionalAuthors'>
  linkTestId: string
  /** First icon uses this id. Later icons append `-{index}`. */
  grokipediaTestId: string
  truncateAt?: number
  stopPropagation?: boolean
  className?: string
}

/**
 * Author credit under a title. A blank author shows additional authors.
 * A Grokipedia link can still appear when the name is missing.
 */
export function BookAuthorLine({
  book,
  linkTestId,
  grokipediaTestId,
  truncateAt,
  stopPropagation = false,
  className = 'text-sm flex items-center gap-1 min-w-0 flex-wrap',
}: BookAuthorLineProps) {
  const primary = book.author?.trim() ?? ''
  const name = previewAuthorCredit(book.author, book.additionalAuthors)
  const urls = grokipediaUrls(book.authorGrokipediaUrl)
  if (!name && urls.length === 0) return null
  const shown = name && truncateAt != null && primary ? truncate(name, truncateAt) : name

  return (
    <div className={className}>
      {name && (
        <>
          <span className="text-gray-500 shrink-0">by </span>
          {primary && book.authorId ? (
            <EntityLink to={`/authors/${book.authorId}`} data-test={linkTestId}>
              {shown}
            </EntityLink>
          ) : (
            <span className="text-gray-500" data-test={linkTestId}>{shown}</span>
          )}
        </>
      )}
      {urls.map((url, index) => (
        <IconButton
          key={url}
          href={url}
          icon={<GrokipediaIcon />}
          label={`View ${name || 'author'} on Grokipedia`}
          tone="warning"
          onClick={stopPropagation ? (event) => event.stopPropagation() : undefined}
          data-test={index === 0 ? grokipediaTestId : `${grokipediaTestId}-${index}`}
          className="!p-0.5 shrink-0"
        />
      ))}
    </div>
  )
}
