"use client"

import { ChevronRight, type LucideIcon } from "lucide-react"
import Link from "next/link"
import { usePathname } from "next/navigation"
import { motion, AnimatePresence } from "framer-motion"

import {
  Collapsible,
  CollapsibleContent,
  CollapsibleTrigger,
} from "@/components/ui/collapsible"
import {
  SidebarGroup,
  SidebarGroupLabel,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarMenuSub,
  SidebarMenuSubButton,
  SidebarMenuSubItem,
} from "@/components/ui/sidebar"
import { cn } from "@/lib/utils"

export function NavMain({
  items,
}: {
  items: {
    title: string
    url: string
    icon?: LucideIcon
    isActive?: boolean
    items?: {
      title: string
      url: string
    }[]
  }[]
}) {
  const pathname = usePathname();

  return (
    <SidebarGroup>
      <SidebarGroupLabel className="text-[10px] font-black tracking-[0.2em] uppercase opacity-40">Intelligence Hub</SidebarGroupLabel>
      <SidebarMenu>
        {items.map((item) => {
          const isItemActive = pathname === item.url || (item.items?.some(subItem => pathname === subItem.url));
          
          if (!item.items) {
            return (
              <SidebarMenuItem key={item.title}>
                <SidebarMenuButton 
                  asChild 
                  tooltip={item.title}
                  className={cn(
                    "relative transition-colors duration-300",
                    pathname === item.url && "text-primary font-bold overflow-hidden"
                  )}
                >
                  <Link href={item.url}>
                    <div className="flex items-center gap-2 w-full">
                      {pathname === item.url && (
                          <motion.div 
                            layoutId="active-nav-glow"
                            className="absolute inset-0 bg-primary/10 z-0"
                            initial={{ opacity: 0 }}
                            animate={{ opacity: 1 }}
                            transition={{ duration: 0.3 }}
                          />
                      )}
                      {item.icon && (
                          <motion.div 
                            whileHover={{ scale: 1.2, rotate: 5 }}
                            className="relative z-10"
                          >
                              <item.icon className="size-4" />
                          </motion.div>
                      )}
                      <span className="relative z-10">{item.title}</span>
                    </div>
                  </Link>
                </SidebarMenuButton>
              </SidebarMenuItem>
            );
          }

          return (
            <Collapsible
              key={item.title}
              asChild
              defaultOpen={isItemActive}
              className="group/collapsible"
            >
              <SidebarMenuItem>
                <CollapsibleTrigger asChild>
                  <SidebarMenuButton 
                    className={cn(
                        "relative transition-all overflow-hidden",
                        isItemActive && "text-primary font-bold bg-primary/5"
                    )}
                  >
                    {isItemActive && (
                        <motion.div 
                            layoutId="active-parent-indicator"
                            className="absolute left-0 top-1/4 bottom-1/4 w-1 rounded-r-full bg-primary"
                            initial={{ x: -4, opacity: 0 }}
                            animate={{ x: 0, opacity: 1 }}
                        />
                    )}
                    {item.url !== "#" ? (
                      <Link href={item.url} className="flex items-center gap-2 w-full">
                        {item.icon && (
                          <motion.div whileHover={{ rotate: 5 }}>
                            <item.icon className={cn("size-4", isItemActive ? "text-primary" : "text-muted-foreground/60")} />
                          </motion.div>
                        )}
                        <span>{item.title}</span>
                        <ChevronRight className="ml-auto transition-transform duration-200 group-data-[state=open]/collapsible:rotate-90" />
                      </Link>
                    ) : (
                      <>
                        {item.icon && (
                          <motion.div whileHover={{ rotate: 5 }}>
                            <item.icon className={cn("size-4", isItemActive ? "text-primary" : "text-muted-foreground/60")} />
                          </motion.div>
                        )}
                        <span>{item.title}</span>
                        <ChevronRight className="ml-auto transition-transform duration-200 group-data-[state=open]/collapsible:rotate-90" />
                      </>
                    )}
                  </SidebarMenuButton>
                </CollapsibleTrigger>
                <CollapsibleContent>
                  <SidebarMenuSub className="mr-0 pr-0 border-l border-primary/10 ml-4 space-y-0.5">
                    {item.items?.map((subItem) => (
                      <SidebarMenuSubItem key={subItem.title} className="flex">
                        <SidebarMenuSubButton 
                            asChild
                            className={cn(
                                "relative flex-1 transition-all h-9 rounded-none rounded-l-md px-4",
                                pathname === subItem.url 
                                  ? "text-primary font-bold bg-primary/5" 
                                  : "text-muted-foreground hover:text-foreground hover:bg-muted/50"
                            )}
                        >
                          <Link href={subItem.url} className="w-full flex items-center">
                            <div className="flex items-center gap-2 w-full">
                              {pathname === subItem.url && (
                                  <motion.div 
                                      layoutId="active-subnav-indicator"
                                      className="absolute left-0 top-0 bottom-0 w-1 bg-primary shadow-[0_0_8px_rgba(59,130,246,0.5)]"
                                      initial={{ opacity: 0 }}
                                      animate={{ opacity: 1 }}
                                  />
                              )}
                              <span className="truncate">{subItem.title}</span>
                            </div>
                          </Link>
                        </SidebarMenuSubButton>
                      </SidebarMenuSubItem>
                    ))}
                  </SidebarMenuSub>
                </CollapsibleContent>
              </SidebarMenuItem>
            </Collapsible>
          )
        })}
      </SidebarMenu>
    </SidebarGroup>
  )
}
