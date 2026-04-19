import * as LucideIcons from "lucide-react"
import { LucideIcon } from "lucide-react"

interface IconPlaceholderProps {
  lucide: string
  tabler?: string
  hugeicons?: string
  phosphor?: string
  remixicon?: string
  className?: string
}

export function IconPlaceholder({ lucide, className }: IconPlaceholderProps) {
  const Icon = (LucideIcons as any)[lucide] as LucideIcon
  
  if (!Icon) {
    return <LucideIcons.File className={className} />
  }

  return <Icon className={className} />
}
