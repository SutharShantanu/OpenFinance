"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { 
  LayoutDashboard, 
  Upload, 
  PenLine, 
  Settings,
  IndianRupee
} from "lucide-react";
import { cn } from "@/lib/utils";

const menuItems = [
  { name: "Dashboard", icon: LayoutDashboard, href: "/" },
  { name: "Upload Slip", icon: Upload, href: "/upload" },
  { name: "Variable Pay", icon: PenLine, href: "/manual-entry" },
  { name: "Config & Tax", icon: Settings, href: "/settings" },
];

export default function Sidebar() {
  const pathname = usePathname();

  return (
    <aside className="w-64 border-r bg-card flex flex-col h-screen sticky top-0">
      <div className="p-6 flex flex-col gap-4">
        <div className="relative w-12 h-12 rounded-2xl overflow-hidden shadow-lg shadow-primary/20">
          <img 
            src="/salary_tracker_logo.png" 
            alt="Logo" 
            className="object-cover w-full h-full"
          />
        </div>
        <div>
          <h1 className="font-bold text-lg leading-none tracking-tight">Salary Tracker</h1>
          <p className="text-[10px] text-muted-foreground uppercase font-black mt-1 opacity-50">Intelligence FY 25-26</p>
        </div>
      </div>

      <nav className="flex-1 px-4 py-4 space-y-1">
        {menuItems.map((item) => {
          const isActive = pathname === item.href;
          return (
            <Link
              key={item.href}
              href={item.href}
              className={cn(
                "flex items-center gap-3 px-4 py-3 rounded-lg text-sm font-medium transition-colors",
                isActive 
                  ? "bg-primary/10 text-primary" 
                  : "text-muted-foreground hover:bg-accent hover:text-accent-foreground"
              )}
            >
              <item.icon className="w-5 h-5" />
              {item.name}
            </Link>
          );
        })}
      </nav>

      <div className="p-6 border-t bg-muted/30">
        <p className="text-xs text-muted-foreground leading-relaxed">
          All data stored locally in your browser. Nothing leaves your device.
        </p>
      </div>
    </aside>
  );
}
