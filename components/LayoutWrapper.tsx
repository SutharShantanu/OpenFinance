"use client";

import React, { useState, useEffect, Suspense } from "react";
import { usePathname } from "next/navigation";
import { AppSidebar } from "@/components/app-sidebar";
import Footer from "@/components/Footer";
import { ScrollArea } from "@/components/ui/scroll-area";
import { TooltipProvider } from "@/components/ui/tooltip";
import { Breadcrumbs } from "@/components/Breadcrumbs";
import {
  SidebarInset,
  SidebarProvider,
  SidebarTrigger,
} from "@/components/ui/sidebar";
import { Separator } from "@/components/ui/separator";

export default function LayoutWrapper({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const isAuthPage = pathname === "/login" || pathname.startsWith("/auth/");

  const [bgImage, setBgImage] = useState("https://images.unsplash.com/photo-1554224155-6726b3ff858f?q=80&w=2000&auto=format&fit=crop");

  useEffect(() => {
    if (!isAuthPage) return;

    fetch("/api/auth/background")
      .then(res => res.json())
      .then(data => {
        if (data.url) setBgImage(data.url);
      })
      .catch(() => {
        // Fallback already set in state
      });
  }, [isAuthPage]);

  if (isAuthPage) {
    return (
      <ScrollArea className="h-screen w-full">
        <main className="relative flex min-h-screen items-center justify-center overflow-hidden">
          {/* Randomized Background from Unsplash */}
          <div 
            className="absolute inset-0 z-0 bg-cover bg-center transition-opacity duration-1000 animate-in fade-in"
            style={{ 
              backgroundImage: `url('${bgImage}')`,
              opacity: 0.25
            }}
          />
          <div className="absolute inset-0 z-1 bg-linear-to-b from-background/40 via-background/60 to-background/90" />
          
          <div className="relative z-10 w-full flex justify-center px-4 py-12">
            {children}
          </div>
        </main>
      </ScrollArea>
    );
  }


  return (
    <TooltipProvider>
      <SidebarProvider>
        <AppSidebar />
        <SidebarInset className="flex h-screen flex-col overflow-hidden">
          <header className="flex shrink-0 items-center justify-between gap-2 transition-all py-3 ease-in-out border-b bg-background/50 backdrop-blur-md z-10">
            <div className="flex items-center gap-2 px-4">
              <SidebarTrigger className="-ml-1" />
              <Separator orientation="vertical" className="h-4 mx-1" />
              <Suspense fallback={<div className="h-4 w-32 bg-muted animate-pulse rounded-md" />}>
                <Breadcrumbs />
              </Suspense>
            </div>
          </header>
          <div className="flex flex-col overflow-hidden min-h-svh-16 max-h-svh bg-background relative">
            <ScrollArea className="flex-1 w-full">
              <div className="w-full h-full p-4 md:p-8 max-w-7xl mx-auto">
                <Suspense fallback={<div className="h-full w-full bg-muted/20 animate-pulse rounded-3xl" />}>
                  {children}
                </Suspense>
              </div>
            </ScrollArea>
            <Footer />
          </div>
        </SidebarInset>
      </SidebarProvider>
    </TooltipProvider>
  );
}
