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

export default function Navbar() {
  const pathname = usePathname();

  return (
    <header className="sticky top-0 z-50 w-full border-b bg-background/80 backdrop-blur-xl supports-[backdrop-filter]:bg-background/60">
      <div className="container mx-auto flex h-16 items-center justify-between px-4 sm:px-8">
        <div className="flex items-center gap-6">
          <Link href="/" className="flex items-center gap-3 group">
            <div className="relative w-8 h-8 rounded-xl overflow-hidden shadow-lg shadow-primary/20 transition-transform group-hover:scale-110">
              <img 
                src="/salary_tracker_logo.png" 
                alt="Logo" 
                className="object-cover w-full h-full"
              />
            </div>
            <div className="hidden sm:block leading-none">
              <h1 className="font-bold text-sm tracking-tight capitalize">Salary Tracker</h1>
              <p className="text-[8px] text-muted-foreground uppercase font-black opacity-50">Intelligence FY 25-26</p>
            </div>
          </Link>

          <nav className="hidden md:flex items-center gap-1 group/nav">
            {menuItems.map((item) => {
              const isActive = pathname === item.href;
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={cn(
                    "flex items-center gap-2 px-4 py-2 rounded-full text-sm font-medium transition-all duration-300",
                    isActive 
                      ? "bg-primary text-primary-foreground shadow-lg shadow-primary/20" 
                      : "text-muted-foreground hover:bg-accent hover:text-accent-foreground"
                  )}
                >
                  <item.icon className={cn("w-4 h-4", isActive ? "animate-pulse" : "")} />
                  {item.name}
                </Link>
              );
            })}
          </nav>
        </div>

        <div className="flex items-center gap-4">
           {/* Placeholder for future actions like currency toggle or user profile if any */}
           <div className="flex items-center gap-2 px-3 py-1.5 rounded-full bg-primary/5 border border-primary/10">
              <IndianRupee className="w-3.5 h-3.5 text-primary" />
              <span className="text-[10px] font-bold text-primary uppercase">FY 25-26</span>
           </div>
        </div>
      </div>
      
      {/* Mobile Nav (Bottom/Floating or simple toggle? User asked for layout similar to OpenCalculator. OpenCalculator uses a burger or bottom nav often) */}
      <div className="md:hidden border-t bg-muted/20">
         <div className="flex justify-around py-2">
            {menuItems.map((item) => {
              const isActive = pathname === item.href;
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={cn(
                    "flex flex-col items-center gap-1 px-3 py-1 rounded-lg transition-colors",
                    isActive ? "text-primary" : "text-muted-foreground"
                  )}
                >
                  <item.icon className="w-5 h-5" />
                  <span className="text-[10px] font-medium">{item.name}</span>
                </Link>
              );
            })}
         </div>
      </div>
    </header>
  );
}
