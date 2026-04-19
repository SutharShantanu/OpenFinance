"use client"

import { useState, useCallback, useRef } from "react"

export interface FileMetadata {
  id: string
  name: string
  size: number
  type: string
  url: string
}

export interface FileWithPreview {
  id: string
  file: File
  preview: string
}

export function formatBytes(bytes: number, decimals = 2) {
  if (bytes === 0) return "0 Bytes"
  const k = 1024
  const dm = decimals < 0 ? 0 : decimals
  const sizes = ["Bytes", "KB", "MB", "GB", "TB"]
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return parseFloat((bytes / Math.pow(k, i)).toFixed(dm)) + " " + sizes[i]
}

interface UseFileUploadProps {
  maxFiles?: number
  maxSize?: number
  accept?: string
  multiple?: boolean
  initialFiles?: FileMetadata[]
  onFilesChange?: (files: FileWithPreview[]) => void
}

export function useFileUpload({
  maxFiles = 5,
  maxSize = 10 * 1024 * 1024,
  accept = "*",
  multiple = true,
  initialFiles = [],
  onFilesChange,
}: UseFileUploadProps) {
  const [isDragging, setIsDragging] = useState(false)
  const [errors, setErrors] = useState<string[]>([])
  const [files, setFiles] = useState<FileWithPreview[]>([])
  const inputRef = useRef<HTMLInputElement>(null)

  const handleFiles = useCallback((incomingFiles: File[]) => {
    const newErrors: string[] = []
    const validFiles: FileWithPreview[] = []

    if (!multiple && incomingFiles.length > 1) {
      newErrors.push("Only one file is allowed")
      incomingFiles = [incomingFiles[0]]
    }

    if (files.length + incomingFiles.length > maxFiles) {
      newErrors.push(`Too many files. Max is ${maxFiles}`)
      incomingFiles = incomingFiles.slice(0, maxFiles - files.length)
    }

    incomingFiles.forEach(file => {
      if (file.size > maxSize) {
        newErrors.push(`${file.name} is too large. Max is ${formatBytes(maxSize)}`)
        return
      }
      
      validFiles.push({
        id: Math.random().toString(36).substring(7),
        file,
        preview: file.type.startsWith("image/") ? URL.createObjectURL(file) : "",
      })
    })

    if (newErrors.length > 0) {
      setErrors(newErrors)
    } else {
      const updatedFiles = [...files, ...validFiles]
      setFiles(updatedFiles)
      onFilesChange?.(updatedFiles)
    }
  }, [files, maxFiles, maxSize, multiple, onFilesChange])

  const removeFile = useCallback((id: string) => {
    setFiles(prev => {
      const updated = prev.filter(f => f.id !== id)
      onFilesChange?.(updated)
      return updated
    })
  }, [onFilesChange])

  const clearFiles = useCallback(() => {
    setFiles([])
    onFilesChange?.([])
  }, [onFilesChange])

  const handleDragEnter = (e: React.DragEvent) => {
    e.preventDefault()
    e.stopPropagation()
    setIsDragging(true)
  }

  const handleDragLeave = (e: React.DragEvent) => {
    e.preventDefault()
    e.stopPropagation()
    setIsDragging(false)
  }

  const handleDragOver = (e: React.DragEvent) => {
    e.preventDefault()
    e.stopPropagation()
  }

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault()
    e.stopPropagation()
    setIsDragging(false)
    const droppedFiles = Array.from(e.dataTransfer.files)
    handleFiles(droppedFiles)
  }

  const openFileDialog = () => {
    inputRef.current?.click()
  }

  const getInputProps = () => ({
    type: "file",
    ref: inputRef,
    multiple,
    accept,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => {
      const selectedFiles = Array.from(e.target.files || [])
      handleFiles(selectedFiles)
    },
  })

  return [
    { isDragging, errors, files },
    {
      removeFile,
      clearFiles,
      handleDragEnter,
      handleDragLeave,
      handleDragOver,
      handleDrop,
      openFileDialog,
      getInputProps,
    },
  ] as const
}
