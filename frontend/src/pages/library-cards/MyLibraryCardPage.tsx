// (c) Copyright 2025 by Muczynski
import { useState } from 'react'
import { Button } from '@/components/ui/Button'
import { useAuthStore } from '@/stores/authStore'
import { printLibraryCard, printAllLibraryCards } from '@/api/library-cards'
import { PiIdentificationCard, PiFilePdf } from 'react-icons/pi'
import { LibraryCardDesignPicker } from '@/components/LibraryCardDesignPicker'
import { PageHeader } from '@/components/ui/PageHeader'
import { useToast } from '@/hooks/useToast'
import { useUserSettings, useUpdateUserSettings } from '@/api/settings'
import type { LibraryCardDesign } from '@/types/dtos'

export function memberSinceLabel(createdAt?: string | null): string {
  if (!createdAt) return 'Member'
  const year = new Date(createdAt).getFullYear()
  return Number.isFinite(year) ? `Member Since ${year}` : 'Member'
}

export function MyLibraryCardPage() {
  const [isGenerating, setIsGenerating] = useState(false)
  const [isGeneratingAll, setIsGeneratingAll] = useState(false)
  const [cardDesignSuccess, setCardDesignSuccess] = useState('')
  const [cardDesignError, setCardDesignError] = useState('')
  const toast = useToast()
  const user = useAuthStore((state) => state.user)

  const { data: userSettings } = useUserSettings()
  const updateUserSettings = useUpdateUserSettings()

  const handlePrintCard = async () => {
    setIsGenerating(true)
    try {
      const blob = await printLibraryCard()

      // Create download link
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = 'library-card.pdf'
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)
    } catch (error) {
      console.error('Failed to generate library card PDF:', error)
      toast.error('Failed to generate library card PDF. Please try again.')
    } finally {
      setIsGenerating(false)
    }
  }

  const handlePrintAllCards = async () => {
    setIsGeneratingAll(true)
    try {
      const blob = await printAllLibraryCards()

      // Create download link
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = 'library-cards-all.pdf'
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)
    } catch (error) {
      console.error('Failed to generate all library card PDFs:', error)
      toast.error('Failed to generate all library card PDFs. Please try again.')
    } finally {
      setIsGeneratingAll(false)
    }
  }

  const handleLibraryCardDesignChange = async (design: LibraryCardDesign) => {
    setCardDesignSuccess('')
    setCardDesignError('')

    try {
      await updateUserSettings.mutateAsync({ libraryCardDesign: design })
      setCardDesignSuccess('Library card design updated successfully')
    } catch (error) {
      setCardDesignError(error instanceof Error ? error.message : 'Failed to update library card design')
    }
  }

  return (
    <div className="max-w-2xl mx-auto">
      <PageHeader
        title="My Library Card"
        description="View and download your personalized library card"
      />

      <div className="bg-white rounded-lg shadow overflow-hidden">
        {/* Card Preview Section */}
        <div className="bg-gradient-to-br from-primary-600 to-primary-800 p-8 text-white">
          <div className="flex items-center gap-4 mb-6">
            <PiIdentificationCard className="w-16 h-16" />
            <div>
              <h2 className="text-2xl font-bold">Library Card</h2>
              <p className="text-primary-100" data-test="member-since">{memberSinceLabel(user?.createdAt)}</p>
            </div>
          </div>

          <div className="bg-white/10 backdrop-blur-sm rounded-lg p-6">
            <div className="grid gap-4">
              <div>
                <p className="text-sm text-primary-100 mb-1">Cardholder Name</p>
                <p className="text-2xl font-bold">{user?.username}</p>
              </div>
              <div>
                <p className="text-sm text-primary-100 mb-1">Member ID</p>
                <p className="text-lg font-mono">{user?.id?.toString().padStart(8, '0')}</p>
              </div>
              <div>
                <p className="text-sm text-primary-100 mb-1">Status</p>
                <p className="text-lg">
                  <span className="inline-flex items-center px-3 py-1 rounded-full bg-green-500 text-white font-medium">
                    Active
                  </span>
                </p>
              </div>
            </div>
          </div>
        </div>

        {/* Actions Section */}
        <div className="p-6 border-t border-gray-200 bg-gray-50">
          <div className="flex items-center justify-between">
            <div>
              <h3 className="text-lg font-semibold text-gray-900 mb-1">
                Download Your Card
              </h3>
              <p className="text-sm text-gray-600">
                Download a wallet-sized PDF version of your library card
              </p>
            </div>
            <div className="flex items-center gap-3">
              <Button
                variant="primary"
                size="lg"
                onClick={handlePrintCard}
                isLoading={isGenerating}
                leftIcon={<PiFilePdf />}
                data-test="print-library-card"
              >
                Download PDF
              </Button>
              <Button
                variant="secondary"
                size="lg"
                onClick={handlePrintAllCards}
                isLoading={isGeneratingAll}
                leftIcon={<PiFilePdf />}
                data-test="print-all-library-cards"
              >
                Download All Card Designs
              </Button>
            </div>
          </div>
        </div>
      </div>

      {/* Card Design Section */}
      <div className="mt-6 bg-white rounded-lg shadow p-6">
        <h2 className="text-xl font-semibold text-gray-900 mb-4">Card Design</h2>
        <LibraryCardDesignPicker
          currentDesign={userSettings?.libraryCardDesign}
          onDesignChange={handleLibraryCardDesignChange}
          successMessage={cardDesignSuccess}
          errorMessage={cardDesignError}
        />
      </div>

      {/* Information Section */}
      <div className="mt-6 bg-primary-50 border border-primary-200 rounded-lg p-4">
        <h3 className="text-sm font-medium text-primary-900 mb-2">Using Your Library Card:</h3>
        <ul className="text-sm text-primary-800 space-y-1 list-disc list-inside">
          <li>Present your card when checking out titles</li>
          <li>Keep your card in a safe place</li>
          <li>Report lost or stolen cards to a librarian immediately</li>
          <li>Your card is non-transferable</li>
        </ul>
      </div>
    </div>
  )
}
