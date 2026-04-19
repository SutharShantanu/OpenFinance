import * as React from "react"
import { cn } from "@/lib/utils"

const spinnerVariants = {
  default: "h-4 w-4",
  sm: "h-2 w-2",
  lg: "h-8 w-8",
  xl: "h-12 w-12",
}

const speedVariants = {
  slow: "animate-[spin_2s_linear_infinite]",
  normal: "animate-spin",
  fast: "animate-[spin_0.5s_linear_infinite]",
}

export interface SpinnerProps extends React.HTMLAttributes<HTMLDivElement> {
  size?: keyof typeof spinnerVariants
  speed?: keyof typeof speedVariants
  label?: string
}

const Spinner = React.forwardRef<HTMLDivElement, SpinnerProps>(
  ({ className, size = "default", speed = "normal", label, ...props }, ref) => {
    return (
      <div
        ref={ref}
        role="status"
        aria-label={label || "Loading"}
        className={cn("flex items-center justify-center", className)}
        {...props}
      >
        <svg
          className={cn(
            "text-current",
            speedVariants[speed],
            spinnerVariants[size]
          )}
          xmlns="http://www.w3.org/2000/svg"
          fill="none"
          viewBox="0 0 24 24"
        >
          <circle
            className="opacity-25"
            cx="12"
            cy="12"
            r="10"
            stroke="currentColor"
            strokeWidth="4"
          />
          <path
            className="opacity-75"
            fill="currentColor"
            d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"
          />
        </svg>
        {label && <span className="ml-2 text-sm font-medium">{label}</span>}
      </div>
    )
  }
)
Spinner.displayName = "Spinner"

export { Spinner }
