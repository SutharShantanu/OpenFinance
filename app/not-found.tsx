"use client"

import Link from "next/link"
import { Button } from "@/components/ui/button"
import { MapPinOff, ArrowLeft, Home } from "lucide-react"

export default function NotFound() {
  return (
    <div className="flex flex-col items-center justify-center min-h-[70vh] px-4 text-center">
      <div className="relative mb-8">
        <div className="absolute inset-0 blur-3xl bg-primary/20 rounded-full" />
        <div className="relative flex items-center justify-center size-24 rounded-2xl bg-card border shadow-2xl">
          <MapPinOff className="size-12 text-primary" />
        </div>
      </div>
      
      <div className="space-y-4 max-w-md">
        <h1 className="text-4xl font-black tracking-tighter sm:text-5xl">404</h1>
        <p className="text-muted-foreground text-lg">Page not found.</p>
      </div>

      <div className="mt-12">
        <Button asChild variant="outline" className="rounded-xl h-12">
          <Link href="/">
            Return Home
          </Link>
        </Button>
      </div>
    </div>
  )
}
