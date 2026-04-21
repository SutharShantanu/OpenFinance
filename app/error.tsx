"use client"

import { useEffect } from "react"
import Link from "next/link"
import { Button } from "@/components/ui/button"
import { AlertTriangle, RefreshCcw, Home } from "lucide-react"

export default function Error({
  error,
  reset,
}: {
  error: Error & { digest?: string }
  reset: () => void
}) {
  useEffect(() => {
    console.error(error)
  }, [error])

  return (
    <div className="flex flex-col items-center justify-center min-h-[70vh] px-4 text-center">
      <div className="relative mb-8">
        <div className="absolute inset-0 blur-3xl bg-destructive/20 rounded-full animate-pulse" />
        <div className="relative flex items-center justify-center size-24 rounded-2xl bg-card border border-destructive/30 shadow-2xl">
          <AlertTriangle className="size-12 text-destructive" />
        </div>
      </div>
      
      <div className="space-y-4 max-w-md">
        <h1 className="text-4xl font-black tracking-tighter sm:text-5xl">Something went wrong</h1>
        <p className="text-muted-foreground text-lg">
          An unexpected error occurred while processing your request. Our team has been notified.
        </p>
        <div className="p-3 bg-muted/30 rounded-lg text-xs font-mono text-muted-foreground border border-dashed truncate max-w-xs mx-auto">
          {error.digest || error.message || "Unknown error"}
        </div>
      </div>

      <div className="flex flex-col sm:flex-row gap-4 mt-12 w-full max-w-sm">
        <Button onClick={reset} className="flex-1 rounded-xl h-12 shadow-lg shadow-primary/25">
          <RefreshCcw className="mr-2 size-4" /> Try Again
        </Button>
        <Button asChild variant="outline" className="flex-1 rounded-xl h-12">
          <Link href="/">
            <Home className="mr-2 size-4" /> Home
          </Link>
        </Button>
      </div>

      <div className="mt-20 pt-10 border-t w-full max-w-2xl opacity-50">
        <p className="text-[10px] uppercase tracking-[0.3em] font-bold text-muted-foreground whitespace-nowrap">
          Salary Tracker Architecture • Debug Console active
        </p>
      </div>
    </div>
  )
}
