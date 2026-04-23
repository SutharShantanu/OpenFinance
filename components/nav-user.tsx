"use client"

import {
  Bell,
  ChevronsUpDown,
  CreditCard,
  LogOut,
  Sparkles,
  Shield,
  ShieldCheck,
  User,
  Settings2,
  Lock,
} from "lucide-react"

import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@/components/ui/avatar"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import {
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  useSidebar,
} from "@/components/ui/sidebar"
import { motion } from "framer-motion"
import { authClient } from "@/lib/auth-client"

export function NavUser({
  user,
}: {
  user: {
    name: string
    email: string
    avatar: string
  }
}) {
  const { isMobile } = useSidebar()

  return (
    <SidebarMenu>
      <SidebarMenuItem>
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <SidebarMenuButton
              size="lg"
              className="data-[state=open]:bg-sidebar-accent data-[state=open]:text-sidebar-accent-foreground group relative border"
            >
              <motion.div 
                whileHover={{ scale: 1.05 }}
                className="flex items-center gap-2 w-full"
              >
                <Avatar className="h-8 w-8 rounded-lg shadow-sm group-hover:shadow-md transition-shadow">
                    <AvatarImage src={user.avatar} alt={user.name} />
                    <AvatarFallback className="rounded-lg bg-primary/10 text-primary font-bold">
                    {user.name.substring(0, 2).toUpperCase()}
                    </AvatarFallback>
                </Avatar>
                <div className="grid flex-1 text-left text-sm leading-tight">
                    <span className="truncate font-semibold">{user.name}</span>
                    <span className="truncate text-xs text-muted-foreground opacity-70 italic">{user.email}</span>
                </div>
                <ChevronsUpDown className="ml-auto size-4 opacity-50 transition-opacity group-hover:opacity-100" />
              </motion.div>
            </SidebarMenuButton>
          </DropdownMenuTrigger>
          <DropdownMenuContent
            className="w-[--radix-dropdown-menu-trigger-width] min-w-56 rounded-xl shadow-xl"
            side={isMobile ? "bottom" : "right"}
            align="end"
            sideOffset={4}
          >
            <DropdownMenuLabel className="p-0 font-normal">
              <div className="flex items-center gap-2 px-1 py-1.5 text-left text-sm">
                <Avatar className="h-8 w-8 rounded-lg">
                  <AvatarImage src={user.avatar} alt={user.name} />
                  <AvatarFallback className="rounded-lg bg-primary/10 text-primary font-bold">
                    {user.name.substring(0, 2).toUpperCase()}
                  </AvatarFallback>
                </Avatar>
                <div className="grid flex-1 text-left text-sm leading-tight">
                  <span className="truncate font-semibold">{user.name}</span>
                  <span className="truncate text-xs text-muted-foreground">{user.email}</span>
                </div>
              </div>
            </DropdownMenuLabel>
            <DropdownMenuSeparator />
            <DropdownMenuGroup>
              <DropdownMenuLabel className="text-[10px] font-bold uppercase tracking-widest text-muted-foreground/60 px-2 py-1">Quick Actions</DropdownMenuLabel>
              <DropdownMenuItem className="gap-2 focus:bg-primary/5 cursor-pointer py-2" onClick={() => window.location.href = '/settings?tab=profile'}>
                <div className="flex size-7 items-center justify-center rounded-lg bg-blue-500/10 text-blue-500">
                  <User className="size-4" />
                </div>
                <div className="flex flex-col">
                  <span className="text-sm">Personal Profile</span>
                  <span className="text-[10px] text-muted-foreground">Manage your identity</span>
                </div>
              </DropdownMenuItem>
              <DropdownMenuItem className="gap-2 focus:bg-primary/5 cursor-pointer py-2" onClick={() => window.location.href = '/settings?tab=security'}>
                <div className="flex size-7 items-center justify-center rounded-lg bg-amber-500/10 text-amber-500">
                  <Shield className="size-4" />
                </div>
                <div className="flex flex-col">
                  <span className="text-sm">Security & MFA</span>
                  <span className="text-[10px] text-muted-foreground">Protect your account</span>
                </div>
              </DropdownMenuItem>
              <DropdownMenuItem className="gap-2 focus:bg-primary/5 cursor-pointer py-2" onClick={() => window.location.href = '/settings?tab=deductions'}>
                <div className="flex size-7 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-500">
                  <CreditCard className="size-4" />
                </div>
                <div className="flex flex-col">
                  <span className="text-sm">Tax Deductions</span>
                  <span className="text-[10px] text-muted-foreground">Optimize your savings</span>
                </div>
              </DropdownMenuItem>
            </DropdownMenuGroup>
            <DropdownMenuSeparator />
            <DropdownMenuGroup>
              <DropdownMenuItem className="gap-2 focus:bg-primary/5 cursor-pointer py-2" onClick={() => window.location.href = '/settings?'}>
                <div className="flex size-7 items-center justify-center rounded-lg bg-muted text-muted-foreground">
                  <Settings2 className="size-4" />
                </div>
                <div className="flex flex-col">
                  <span className="text-sm">System Settings</span>
                  <span className="text-[10px] text-muted-foreground">Preferences & more</span>
                </div>
              </DropdownMenuItem>
            </DropdownMenuGroup>
            <DropdownMenuSeparator />
            <DropdownMenuItem 
              className="gap-2 text-rose-500 focus:text-rose-500 focus:bg-rose-500/10 cursor-pointer p-2 mx-1 rounded-lg mb-1" 
              onClick={async () => {
                await authClient.signOut();
                window.location.href = '/login';
              }}
            >
              <LogOut className="size-4" />
              <span className="font-semibold">Log out</span>
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      </SidebarMenuItem>
    </SidebarMenu>
  )
}
