"use client"

import * as React from "react"
import { Moon, Sun, Monitor } from "lucide-react"
import { useTheme } from "next-themes"

import {
  ToggleGroup,
  ToggleGroupItem,
} from "@/components/ui/toggle-group"

export function ThemeSwitcher() {
  const { theme, setTheme } = useTheme()
  const mounted = React.useSyncExternalStore(
    () => () => {},
    () => true,
    () => false
  )

  if (!mounted) {
    return <div className="h-9 w-30 opacity-0" />
  }

  const activeTheme = theme === "system" ? "system" : theme === "dark" ? "dark" : "light"

  return (
    <ToggleGroup
      type="single"
      variant="outline"
      size="sm"
      value={activeTheme}
      onValueChange={(val) => {
        if (val) setTheme(val)
      }}
    >
      <ToggleGroupItem
        value="light"
        aria-label="Light mode" 
      >
        <Sun className="h-4 w-4" />
      </ToggleGroupItem>
      <ToggleGroupItem
        value="system"
        aria-label="System mode"
      >
        <Monitor className="h-4 w-4" />
      </ToggleGroupItem>
      <ToggleGroupItem
        value="dark"
        aria-label="Dark mode"
      >
        <Moon className="h-4 w-4" />
      </ToggleGroupItem>
    </ToggleGroup>
  )
}
