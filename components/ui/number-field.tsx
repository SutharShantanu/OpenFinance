"use client"

import * as React from "react"
import { Minus, Plus } from "lucide-react"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { cn } from "@/lib/utils"

interface NumberFieldProps extends Omit<React.InputHTMLAttributes<HTMLInputElement>, "onChange" | "value"> {
  value: number
  onChange: (value: number) => void
  step?: number
  min?: number
  max?: number
  className?: string
}

export function NumberField({
  value,
  onChange,
  step = 1,
  min = 0,
  max = Infinity,
  className,
  disabled,
  ...props
}: NumberFieldProps) {
  const handleDecrement = () => {
    if (value > min) {
      onChange(Math.max(min, value - step))
    }
  }

  const handleIncrement = () => {
    if (value < max) {
      onChange(Math.min(max, value + step))
    }
  }

  const handleInputChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const val = parseFloat(e.target.value)
    if (!isNaN(val)) {
      onChange(Math.max(min, Math.min(max, val)))
    } else if (e.target.value === "") {
        onChange(0)
    }
  }

  return (
    <div className={cn("flex items-center", className)}>
      <Button
        type="button"
        variant="outline"
        size="icon"
        className="h-9 w-9 rounded-r-none border-r-0 shrink-0"
        onClick={handleDecrement}
        disabled={disabled || value <= min}
      >
        <Minus className="h-4 w-4" />
      </Button>
      <Input
        type="number"
        value={value}
        onChange={handleInputChange}
        className="h-9 rounded-none text-center [appearance:textfield] [&::-webkit-outer-spin-button]:appearance-none [&::-webkit-inner-spin-button]:appearance-none focus-visible:ring-0 focus-visible:ring-offset-0 border-x-0"
        disabled={disabled}
        {...props}
      />
      <Button
        type="button"
        variant="outline"
        size="icon"
        className="h-9 w-9 rounded-l-none border-l-0 shrink-0"
        onClick={handleIncrement}
        disabled={disabled || value >= max}
      >
        <Plus className="h-4 w-4" />
      </Button>
    </div>
  )
}
