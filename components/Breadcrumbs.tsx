"use client"

import * as React from "react"
import Link from "next/link"
import { usePathname } from "next/navigation"
import { ChevronRight, Home, LayoutDashboard, Upload, PenLine, Settings, ReceiptIndianRupee, Briefcase, User } from "lucide-react"
import { cn } from "@/lib/utils"

const routeMap: Record<string, { label: string; icon: React.ReactNode }> = {
  "/": { label: "Dashboard", icon: <LayoutDashboard className="size-3.5" /> },
  "/upload": { label: "Salary Slips", icon: <Upload className="size-3.5" /> },
  "/variable": { label: "Variable Pay", icon: <ReceiptIndianRupee className="size-3.5" /> },
  "/manual-entry": { label: "Manual Entry", icon: <PenLine className="size-3.5" /> },
  "/settings": { label: "System Config", icon: <Settings className="size-3.5" /> },
}

const parentMap: Record<string, { label: string; icon: React.ReactNode }> = {
  "/upload": { label: "Income Management", icon: <Briefcase className="size-3.5" /> },
  "/variable": { label: "Income Management", icon: <Briefcase className="size-3.5" /> },
  "/manual-entry": { label: "Income Management", icon: <Briefcase className="size-3.5" /> },
  "/settings": { label: "Personalization", icon: <User className="size-3.5" /> },
}

export function Breadcrumbs() {
  const pathname = usePathname()
  
  const getBreadcrumbs = () => {
    const items = []
    
    // Always show Home
    items.push({
      label: "Home",
      icon: <Home className="size-3.5" />,
      href: "/",
      isCurrent: pathname === "/"
    })

    if (pathname === "/") return items

    // Add Parent if exists
    // Handle query params or sub-paths for Settings
    const basePaths = ["/settings", "/upload", "/variable", "/manual-entry"];
    const currentBase = basePaths.find(p => pathname.startsWith(p));

    if (currentBase && parentMap[currentBase]) {
      items.push({
        ...parentMap[currentBase],
        isCurrent: false
      })
    }

    // Add Current Page
    if (routeMap[pathname]) {
      items.push({
        ...routeMap[pathname],
        href: pathname,
        isCurrent: true
      })
    } else if (currentBase) {
       items.push({
        ...routeMap[currentBase],
        href: currentBase,
        isCurrent: true
      })
    }

    return items
  }

  const breadcrumbs = getBreadcrumbs()

  return (
    <nav aria-label="Breadcrumb" className="flex items-center">
      <ol className="flex items-center gap-1.5 sm:gap-2.5">
        {breadcrumbs.map((item, index) => (
          <React.Fragment key={index}>
            {index > 0 && (
              <li className="flex items-center text-muted-foreground/40">
                <ChevronRight className="size-3.5" strokeWidth={3} />
              </li>
            )}
            <li className="flex items-center">
              {item.href && !item.isCurrent ? (
                <Link
                  href={item.href}
                  className={cn(
                    "flex items-center gap-1.5 text-xs font-medium text-muted-foreground transition-colors hover:text-foreground",
                    "bg-muted/50 px-2 py-1 rounded-md hover:bg-muted"
                  )}
                >
                  <div className="flex items-center gap-1.5">
                    {item.icon}
                    <span className="hidden sm:inline">{item.label}</span>
                  </div>
                </Link>
              ) : (
                <div
                  className={cn(
                    "flex items-center gap-1.5 text-xs font-bold transition-all",
                    item.isCurrent ? "text-foreground bg-primary/10 px-2 py-1 rounded-md text-primary" : "text-muted-foreground bg-muted/30 px-2 py-1 rounded-md"
                  )}
                >
                  {item.icon}
                  <span>{item.label}</span>
                </div>
              )}
            </li>
          </React.Fragment>
        ))}
      </ol>
    </nav>
  )
}
