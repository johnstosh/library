// (c) Copyright 2025 by Muczynski

export const MASS_PART_UNSET = 'unset'

interface MassPartFiltersProps {
  options: string[]
  selected: string[]
  onToggle: (value: string) => void
  onClear: () => void
}

function chipLabel(value: string): string {
  return value === MASS_PART_UNSET ? 'Unset' : value
}

function chipTestId(value: string): string {
  const slug = value.trim().toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')
  return `mass-part-filter-${slug || 'blank'}`
}

export function MassPartFilters({
  options,
  selected,
  onToggle,
  onClear,
}: MassPartFiltersProps) {
  const names = options.filter((value) => value.trim().toLowerCase() !== MASS_PART_UNSET)
  const chips = [MASS_PART_UNSET, ...names]
  const selectedSet = new Set(selected.map((value) => value.toLowerCase()))

  return (
    <div className="mt-3" data-test="mass-part-filters">
      <div className="flex items-center gap-2 mb-2">
        <span className="text-sm font-medium text-gray-700">Mass part</span>
        {selected.length > 0 && (
          <button
            type="button"
            onClick={onClear}
            data-test="mass-part-filter-clear"
            className="px-2.5 py-0.5 rounded-full text-xs font-medium border border-red-300 text-red-600 bg-white hover:bg-red-50 transition-colors"
          >
            Clear mass part
          </button>
        )}
      </div>
      <div className="flex flex-wrap gap-1.5" data-test="mass-part-filter-wrap">
        {chips.map((value) => {
          const isSelected = selectedSet.has(value.toLowerCase())
          return (
            <button
              key={value}
              type="button"
              onClick={() => onToggle(value)}
              data-test={chipTestId(value)}
              className={[
                'px-2.5 py-0.5 rounded-full text-xs font-medium border transition-colors whitespace-nowrap',
                isSelected
                  ? 'bg-primary-600 text-white border-primary-600 hover:bg-primary-700'
                  : 'bg-white text-gray-600 border-gray-300 hover:bg-gray-50 hover:border-gray-400',
              ].join(' ')}
              aria-pressed={isSelected}
            >
              {chipLabel(value)}
            </button>
          )
        })}
      </div>
    </div>
  )
}
