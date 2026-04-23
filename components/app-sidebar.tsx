"use client";

import * as React from "react";
import {
  BookOpen,
  Bot,
  Command,
  Frame,
  LifeBuoy,
  Map,
  PieChart,
  Send,
  Settings2,
  SquareTerminal,
  LayoutDashboard,
  FileText,
  Calculator,
  User,
  ShieldCheck,
  CreditCard,
  Shield,
  Zap,
} from "lucide-react";

import { NavMain } from "@/components/nav-main";
import { NavSecondary } from "@/components/nav-secondary";
import { NavUser } from "@/components/nav-user";
import {
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarHeader,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  useSidebar,
} from "@/components/ui/sidebar";
import { cn } from "@/lib/utils";
import { ThemeSwitcher } from "@/components/theme-switcher";
import { authClient } from "@/lib/auth-client";
import Link from "next/link";

const data = {
  navMain: [
    {
      title: "Dashboard",
      url: "/",
      icon: LayoutDashboard,
    },
    {
      title: "Yearly Comparison",
      url: "/year-comparison",
      icon: PieChart,
    },
    {
      title: "Salary Management",
      url: "#",
      icon: SquareTerminal,
      isActive: true,
      items: [
        {
          title: "Upload Slips",
          url: "/upload",
        },
        {
          title: "Manual Entry",
          url: "/manual-entry",
        },
        {
          title: "Variable Pay",
          url: "/variable",
        },
      ],
    },
    {
      title: "Settings & Config",
      url: "/settings",
      icon: Settings2,
      items: [
        {
          title: "User Profile",
          url: "/settings?tab=profile",
        },
        {
          title: "Tax Regime",
          url: "/settings?tab=regime",
        },
        {
          title: "Deductions",
          url: "/settings?tab=deductions",
        },
        {
          title: "Security",
          url: "/settings?tab=security",
        },
        {
          title: "Comparison",
          url: "/settings?tab=compare",
        },
      ],
    },
  ],
  navSecondary: [
    {
      title: "Support",
      url: "#",
      icon: LifeBuoy,
    },
    {
      title: "Feedback",
      url: "#",
      icon: Send,
    },
  ],
};

export function AppSidebar({ ...props }: React.ComponentProps<typeof Sidebar>) {
  const { data: session } = authClient.useSession();

  const user = {
    name: session?.user?.name || "User",
    email: session?.user?.email || "",
    avatar: session?.user?.image || "",
  };

  return (
    <Sidebar collapsible="icon" variant="inset" {...props}>
      <SidebarHeader className="border-b">
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton size="lg" asChild>
              <Link href="/">
                <div className="flex items-center gap-2">
                  <div className="flex aspect-square size-8 items-center justify-center rounded-lg bg-primary text-primary-foreground shadow-lg shadow-primary/20">
                    <Calculator className="size-5" />
                  </div>
                  <div className="grid flex-1 text-left text-sm leading-tight">
                    <span className="truncate font-black tracking-tighter text-lg uppercase">
                      Salary<span className="text-primary">Tracker</span>
                    </span>
                    <span className="truncate text-[9px] font-bold uppercase tracking-[0.2em] text-muted-foreground/60">
                      India Budget FY
                    </span>
                  </div>
                </div>
              </Link>
            </SidebarMenuButton>
          </SidebarMenuItem>
        </SidebarMenu>
      </SidebarHeader>
      <SidebarContent>
        <NavMain items={data.navMain} />
        <NavSecondary items={data.navSecondary} className="mt-auto" />
      </SidebarContent>
      <SidebarFooter>
        <div className="flex flex-col gap-2">
          <div className="flex items-center px-1 transition-all duration-300 justify-center group-data-[state=expanded]:justify-between">
            <ThemeSwitcher variant="sidebar" />
          </div>
          <NavUser user={user} />
        </div>
      </SidebarFooter>
    </Sidebar>
  );
}
