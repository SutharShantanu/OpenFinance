import Link from "next/link";
import { Heart } from "lucide-react";

export default function Footer() {
  const currentYear = new Date().getFullYear();

  return (
    <footer className="w-full border-t bg-background/50 backdrop-blur-sm py-12 px-4 sm:px-8">
      <div className="container mx-auto grid grid-cols-1 md:grid-cols-3 gap-12">
        <div className="space-y-4">
          <div className="flex items-center gap-3">
            <div className="w-8 h-8 rounded-lg overflow-hidden flex items-center justify-center bg-primary/10">
              <img 
                src="/salary_tracker_logo.png" 
                alt="Logo" 
                className="w-full h-full object-cover"
              />
            </div>
            <h2 className="font-bold text-lg tracking-tight">Salary Tracker</h2>
          </div>
          <p className="text-sm text-muted-foreground leading-relaxed max-w-xs">
            A privacy-first intelligence platform to track income, taxation, and financial growth for the Indian FY 2025-26.
          </p>
        </div>

        <div className="space-y-4">
          <h3 className="font-semibold text-sm uppercase tracking-wider text-primary">Platform</h3>
          <ul className="space-y-2 text-sm text-muted-foreground font-medium">
            <li><Link href="/" className="hover:text-primary transition-colors">Dashboard</Link></li>
            <li><Link href="/upload" className="hover:text-primary transition-colors">Tax Engine (OCR)</Link></li>
            <li><Link href="/manual-entry" className="hover:text-primary transition-colors">Income Entry</Link></li>
            <li><Link href="/settings" className="hover:text-primary transition-colors">Global Config</Link></li>
          </ul>
        </div>

        <div className="space-y-6">
          <div className="p-4 rounded-2xl bg-primary/5 border border-primary/10 space-y-2">
            <h3 className="text-xs font-black uppercase text-primary/60 tracking-widest">Privacy Guarantee</h3>
            <p className="text-xs text-muted-foreground leading-relaxed italic">
              "Your financial data stays within your browser's local storage. We do not transmit or store any personal data on our servers."
            </p>
          </div>
          <div className="flex items-center gap-4">
             <div className="h-px flex-1 bg-border" />
             <div className="flex items-center gap-1.5 text-xs text-muted-foreground whitespace-nowrap">
                Made with <Heart className="w-3 h-3 text-red-500 fill-red-500" /> by <span className="font-bold text-primary">Suthar Shantanu</span>
             </div>
          </div>
        </div>
      </div>
      
      <div className="container mx-auto mt-12 pt-8 border-t flex flex-col sm:row items-center justify-between gap-4 text-[10px] text-muted-foreground font-medium uppercase tracking-widest">
        <p>© {currentYear} Salary Tracker Intelligence. No Rights Reserved (Local-First).</p>
        <div className="flex items-center gap-6">
           <a href="#" className="hover:text-primary transition-colors">Terms</a>
           <a href="#" className="hover:text-primary transition-colors">Privacy</a>
           <a href="#" className="hover:text-primary transition-colors">Github</a>
        </div>
      </div>
    </footer>
  );
}
