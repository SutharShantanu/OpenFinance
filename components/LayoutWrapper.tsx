"use client";

import React, { useState, useEffect } from "react";
import { usePathname } from "next/navigation";
import Navbar from "@/components/Navbar";
import Footer from "@/components/Footer";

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
      <main className="relative flex-1 flex items-center justify-center min-h-screen overflow-hidden">
        {/* Randomized Background from Unsplash */}
        <div 
          className="absolute inset-0 z-0 bg-cover bg-center transition-opacity duration-1000 animate-in fade-in"
          style={{ 
            backgroundImage: `url('${bgImage}')`,
            opacity: 0.25
          }}
        />
        <div className="absolute inset-0 z-1 bg-linear-to-b from-background/40 via-background/60 to-background/90" />
        
        {/* Animated pattern overlay */}
        <div className="absolute inset-0 z-2 opacity-[0.03] pointer-events-none bg-[radial-gradient(#fff_1px,transparent_1px)] bg-size-[20px_20px]" />
        
        <div className="relative z-10 w-full flex justify-center px-4">
          {children}
        </div>
      </main>
    );
  }

  return (
    <div className="relative flex min-h-screen flex-col">
      <Navbar />
      <main className="flex-1">
        <div className="container mx-auto pt-24 pb-8 px-4 sm:px-8">
          {children}
        </div>
      </main>
      <Footer />
    </div>
  );
}
