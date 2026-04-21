"use client";

import * as React from "react";
import { Moon, Sun, Monitor } from "lucide-react";
import { useTheme } from "next-themes";

import { Button } from "@/components/ui/button";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { cn } from "@/lib/utils";

export function ThemeSwitcher({
  variant = "default",
}: {
  variant?: "default" | "compact" | "sidebar";
}) {
  const { theme, setTheme } = useTheme();

  const mounted = React.useSyncExternalStore(
    () => () => {},
    () => true,
    () => false,
  );

  if (!mounted) {
    return (
      <div
        className={
          variant === "default" ? "h-9 w-30 opacity-0" : "h-9 w-9 opacity-0"
        }
      />
    );
  }

  const activeTheme =
    theme === "system" ? "system" : theme === "dark" ? "dark" : "light";

  const compactButton = (
    <Button
      variant="outline"
      size="icon"
      onClick={() => {
        const next =
          activeTheme === "light"
            ? "dark"
            : activeTheme === "dark"
              ? "system"
              : "light";
        setTheme(next);
      }}
      className={cn(
        "rounded-lg",
        variant === "sidebar" && "flex group-data-[state=expanded]:hidden",
      )}
      title={`Current: ${activeTheme}. Click to cycle.`}
    >
      {activeTheme === "light" && <Sun className="h-4 w-4 text-orange-500" />}
      {activeTheme === "dark" && <Moon className="h-4 w-4 text-blue-400" />}
      {activeTheme === "system" && (
        <Monitor className="h-4 w-4 text-muted-foreground" />
      )}
    </Button>
  );

  const fullToggle = (
    <ToggleGroup
      type="single"
      variant="outline"
      size="sm"
      value={activeTheme}
      onValueChange={(val) => {
        if (val) setTheme(val);
      }}
      className={cn(
        variant === "sidebar" && "hidden group-data-[state=expanded]:flex",
      )}
    >
      <ToggleGroupItem
        value="light"
        aria-label="Light mode"
        className="rounded-lg data-[state=on]:bg-orange-500/10 data-[state=on]:text-orange-500"
      >
        <Sun className="h-4 w-4" />
      </ToggleGroupItem>

      <ToggleGroupItem
        value="system"
        aria-label="System mode"
        className="rounded-lg"
      >
        <Monitor className="h-4 w-4" />
      </ToggleGroupItem>

      <ToggleGroupItem
        value="dark"
        aria-label="Dark mode"
        className="rounded-lg data-[state=on]:bg-blue-500/10 data-[state=on]:text-blue-400"
      >
        <Moon className="h-4 w-4" />
      </ToggleGroupItem>
    </ToggleGroup>
  );

  if (variant === "compact") return compactButton;
  if (variant === "default") return fullToggle;

  return (
    <div className="flex w-full items-center justify-center">
      {compactButton}
      {fullToggle}
    </div>
  );
}
