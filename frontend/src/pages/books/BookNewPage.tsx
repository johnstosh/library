// (c) Copyright 2025 by Muczynski
import { useNavigate } from 'react-router-dom'
import { BookFormPage } from './components/BookFormPage'

export function BookNewPage() {
  const navigate = useNavigate()

  const handleSuccess = () => {
    navigate('/titles')
  }

  const handleCancel = () => {
    navigate('/titles')
  }

  return (
    <div className="max-w-4xl mx-auto">
      <BookFormPage
        title="Add New Title"
        onSuccess={handleSuccess}
        onCancel={handleCancel}
      />
    </div>
  )
}
