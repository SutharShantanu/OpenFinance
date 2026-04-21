"use client";

import { useState, useEffect } from "react";
import Link from "next/link";
import { 
  TrendingUp, 
  Wallet, 
  Calculator, 
  PiggyBank, 
  ArrowUpRight, 
  History,
  Plus,
  Info,
  BadgeCheck,
  ChevronRight
} from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Progress } from "@/components/ui/progress";
import { Badge } from "@/components/ui/badge";
import { DataTable } from "@/components/ui/data-table";
import { columns } from "./columns";
import { Separator } from "@/components/ui/separator";
import { SalarySlip, UserConfig, TaxResult } from "@/types";
import { getSlipsAction, getConfigAction } from "./actions";
import { calcTax, calculateTenureEarnings } from "@/lib/tax";
import { cn, formatCurrency, formatMonth } from "@/lib/utils";
import dynamic from "next/dynamic";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";

const TakeHomeChart = dynamic(() => import("@/components/charts/TakeHomeChart"), { ssr: false });
const BreakdownChart = dynamic(() => import("@/components/charts/BreakdownChart"), { ssr: false });

export default function Dashboard() {
  const [slips, setSlips] = useState<SalarySlip[]>([]);
  const [config, setConfig] = useState<UserConfig | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    async function load() {
      try {
        const [dbSlips, dbConfig] = await Promise.all([
          getSlipsAction(),
          getConfigAction()
        ]);
        setSlips(dbSlips);
        setConfig(dbConfig);
      } finally {
        setLoading(false);
      }
    }
    load();
  }, []);

  if (loading) return (
    <div className="space-y-8 animate-pulse">
      <div className="flex justify-between items-end">
        <div className="space-y-2">
          <Skeleton className="h-10 w-64" />
          <Skeleton className="h-4 w-48" />
        </div>
        <Skeleton className="h-12 w-32 rounded-full" />
      </div>
      
      <div className="grid grid-cols-1 md:grid-cols-4 gap-6">
        {[1, 2, 3, 4].map(i => (
          <Skeleton key={i} className="h-32 w-full rounded-3xl" />
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
        <Skeleton className="lg:col-span-2 h-[400px] rounded-3xl" />
        <Skeleton className="h-[400px] rounded-3xl" />
      </div>
    </div>
  );

  if (!config) return (
     <div className="h-[80vh] flex flex-col items-center justify-center gap-4">
        <div className="text-muted-foreground font-black text-2xl tracking-tighter">CONFIG NOT FOUND</div>
        <Link href="/settings">
          <Button>Go to Settings</Button>
        </Link>
     </div>
  );

  const tenureEarnings = calculateTenureEarnings(slips, config.joiningDate);

  // Filter slips for the current financial year for accurate tax calculation and analysis
  const currentFYSlips = slips.filter(s => s.financialYear === config.financialYear);

  const displayedSlips = currentFYSlips.length > 0 ? currentFYSlips : [];
  
  const latestSlip = displayedSlips.length > 0 
    ? [...displayedSlips].sort((a,b) => b.month.localeCompare(a.month))[0] 
    : null;

  const avgNet = displayedSlips.length > 0 
    ? displayedSlips.reduce((acc, s) => acc + s.netPayable + s.variablePay, 0) / displayedSlips.length 
    : 0;

  const totalPF = displayedSlips.reduce((acc, s) => acc + (s.providentFund || 0), 0) * 2; // Assuming employer match

  // Tax calculation for the year
  // If we have slips, use average gross for projection, else use CTC
  const projectedAnnualGross = config.annualCTC || (avgNet * 12);
  const taxResult = calcTax(projectedAnnualGross, config, projectedAnnualGross * 0.4);

  return (
    <div className="space-y-8 animate-in fade-in duration-700">
      <div className="flex justify-between items-end">
        <div className="space-y-1">
          <h1 className="text-4xl font-extrabold tracking-tight">
            Hi {config.name ? config.name : 'there'} 👋
          </h1>
          <p className="text-muted-foreground">Here&apos;s your salary overview for India FY {config.financialYear}.</p>
        </div>
        <div className="flex gap-3">
          <Link href="/upload">
            <Button className="rounded-full px-6 shadow-lg shadow-primary/20">
              <Plus className="w-4 h-4 mr-2" /> Upload Slip
            </Button>
          </Link>
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
        <Card className="bg-linear-to-br from-primary to-primary/80 text-primary-foreground border-none shadow-xl shadow-primary/10">
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium opacity-80 uppercase tracking-wider">Latest Take-Home</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{latestSlip ? formatCurrency(latestSlip.netPayable + latestSlip.variablePay) : '₹0'}</div>
            <p className="text-xs mt-1 opacity-70">
              {latestSlip ? formatMonth(latestSlip.month) : 'No slips uploaded'}
            </p>
          </CardContent>
        </Card>

        <Card className="hover:border-primary/50 transition-colors">
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">Avg. Monthly In</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{formatCurrency(avgNet)}</div>
            <div className="flex items-center gap-1 mt-1 text-xs text-green-500 font-bold">
              <TrendingUp className="w-3 h-3" /> Includes Variable
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">Est. Monthly Tax</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{formatCurrency(taxResult.monthlyTax)}</div>
            <p className="text-xs mt-1 text-muted-foreground">
              {config.taxRegime.toUpperCase()} Regime
            </p>
          </CardContent>
        </Card>

        <Card className="hover:border-primary/50 transition-colors">
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">PF Accumulation</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{formatCurrency(totalPF)}</div>
            <p className="text-xs mt-1 text-muted-foreground">Incl. Employer Match</p>
          </CardContent>
        </Card>

        <Card className="hover:border-primary/50 transition-colors bg-linear-to-br from-green-500/5 to-emerald-500/10">
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium text-green-600 dark:text-green-400 uppercase tracking-wider">Tenure Earnings</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{formatCurrency(tenureEarnings)}</div>
            <p className="text-xs mt-1 text-muted-foreground">
              Since {config.joiningDate ? new Date(config.joiningDate).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' }) : 'Joining'}
            </p>
          </CardContent>
        </Card>
      </div>

      {config.annualCTC > 0 && (
        <div className="space-y-6">
          <Card className="bg-muted/30 border-dashed border-2 overflow-hidden">
            <CardContent className="p-0">
              <div className="p-6 flex flex-col md:flex-row justify-between items-center gap-6">
                <div className="space-y-4 flex-1 w-full">
                  <div className="flex justify-between items-end">
                    <div>
                      <h3 className="text-lg font-bold">CTC vs Actual Take-Home</h3>
                      <p className="text-sm text-muted-foreground">You actually receive {((avgNet * 12 / config.annualCTC) * 100).toFixed(1)}% of your CTC.</p>
                    </div>
                    <div className="text-right">
                      <span className="text-2xl font-black text-primary">{formatCurrency(avgNet * 12)}</span>
                      <span className="text-sm text-muted-foreground block">of {formatCurrency(config.annualCTC)} annual</span>
                    </div>
                  </div>
                  <Progress value={(avgNet * 12 / config.annualCTC) * 100} className="h-3" />
                  <div className="grid grid-cols-3 gap-4 pt-2">
                     <div>
                       <p className="text-[10px] uppercase font-bold text-muted-foreground">Avg. Deductions</p>
                       <p className="text-sm font-bold text-rose-500">~{formatCurrency((config.annualCTC/12) - avgNet)}</p>
                     </div>
                     <div>
                       <p className="text-[10px] uppercase font-bold text-muted-foreground">Tax Reality</p>
                       <p className="text-sm font-bold">{taxResult.effectiveRate.toFixed(1)}% Effective</p>
                     </div>
                     <div>
                       <p className="text-[10px] uppercase font-bold text-muted-foreground">Tax Status</p>
                       <Badge variant={taxResult.totalTax === 0 ? "default" : "outline"} className={taxResult.totalTax === 0 ? "bg-green-500" : ""}>
                         {taxResult.totalTax === 0 ? "Zero Tax! 🎉" : "Taxable"}
                       </Badge>
                     </div>
                  </div>
                </div>
              </div>
            </CardContent>
          </Card>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            <Card className="bg-linear-to-br from-indigo-500/10 to-purple-500/10 border-indigo-500/20">
              <CardHeader className="pb-2">
                <CardTitle className="text-sm font-bold text-indigo-600 dark:text-indigo-400 uppercase">Hourly Take-Home</CardTitle>
              </CardHeader>
              <CardContent>
                <div className="text-4xl font-black tracking-tighter">
                  {formatCurrency(avgNet / (22 * 8))} 
                </div>
                <p className="text-[10px] text-muted-foreground mt-1 uppercase font-bold">Based on 176 work hours/mo</p>
              </CardContent>
            </Card>

            <Card className="md:col-span-2 bg-linear-to-r from-primary/5 to-transparent">
              <CardHeader className="pb-2">
                <CardTitle className="text-sm font-bold uppercase">The &quot;Price in Effort&quot; Reality</CardTitle>
              </CardHeader>
              <CardContent className="flex flex-col md:flex-row gap-4 items-center">
                <div className="relative w-full md:w-48">
                  <Input 
                    type="number" 
                    placeholder="Enter Price..." 
                    className="pl-8"
                    onChange={(e) => {
                      const price = Number(e.target.value);
                      const hours = price / (avgNet / 176);
                      const element = document.getElementById('effort-result');
                      if (element) {
                        element.innerText = price > 0 ? `${hours.toFixed(1)} Work Hours` : "--";
                      }
                    }}
                  />
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground font-serif">₹</span>
                </div>
                <div className="flex-1 text-center md:text-left">
                  <p className="text-sm text-muted-foreground">Buying this costs you roughly</p>
                  <p id="effort-result" className="text-xl font-black text-primary">--</p>
                </div>
                <div className="bg-primary/10 p-3 rounded-2xl hidden md:block">
                  <Wallet className="w-8 h-8 text-primary" />
                </div>
              </CardContent>
            </Card>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
        <Card className="lg:col-span-2">
          <CardHeader>
            <CardTitle>Income Trend</CardTitle>
            <CardDescription>Monthly take-home and variable pay distribution.</CardDescription>
          </CardHeader>
          <CardContent className="pt-2">
            {displayedSlips.length > 0 ? (
              <TakeHomeChart data={displayedSlips} />
            ) : (
              <div className="h-[300px] flex items-center justify-center border rounded-xl border-dashed bg-muted/20">
                <p className="text-muted-foreground italic">Upload 2+ slips to see trend analysis.</p>
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Latest Breakdown</CardTitle>
            <CardDescription>Where your latest gross pay goes.</CardDescription>
          </CardHeader>
          <CardContent>
            {latestSlip ? (
              <BreakdownChart slip={latestSlip} />
            ) : (
              <div className="h-[300px] flex items-center justify-center border rounded-xl border-dashed bg-muted/20">
                <p className="text-muted-foreground italic">Upload a slip to see breakdown.</p>
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
        <Card className="lg:col-span-2">
          <CardHeader>
            <div className="flex justify-between items-center">
              <div>
                <CardTitle>Income History</CardTitle>
                <CardDescription>All recorded salary records.</CardDescription>
              </div>
              <History className="w-5 h-5 text-muted-foreground" />
            </div>
          </CardHeader>
          <CardContent>
            <DataTable 
              columns={columns} 
              data={[...displayedSlips].sort((a,b) => b.month.localeCompare(a.month))} 
              searchKey="month"
            />
          </CardContent>
        </Card>

        <Card className="bg-primary/5 border-primary/20">
          <CardHeader>
            <div className="flex items-center gap-2">
              <Calculator className="w-5 h-5 text-primary" />
              <CardTitle className="text-lg">Tax Projection</CardTitle>
            </div>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="space-y-3">
               <div className="flex justify-between text-sm items-center">
                  <span className="text-muted-foreground">Annual Taxable Income</span>
                  <span className="font-bold">{formatCurrency(taxResult.taxableIncome)}</span>
               </div>
               <div className="flex justify-between text-sm items-center">
                  <span className="text-muted-foreground">Basic Tax</span>
                  <span className="font-bold">{formatCurrency(taxResult.taxBeforeCess)}</span>
               </div>
               {taxResult.rebate87A > 0 && (
                 <div className="flex justify-between text-sm items-center text-green-500">
                    <span>Rebate (87A)</span>
                    <span className="font-bold">-{formatCurrency(taxResult.rebate87A)}</span>
                 </div>
               )}
               <div className="flex justify-between text-sm items-center opacity-60">
                  <span>Health & Edu Cess (4%)</span>
                  <span>{formatCurrency(taxResult.cess)}</span>
               </div>
               <Separator />
               <div className="flex justify-between items-center">
                  <span className="font-bold">Total Annual Tax</span>
                  <span className="text-xl font-black text-primary">{formatCurrency(taxResult.totalTax)}</span>
               </div>
            </div>
            {taxResult.taxableIncome <= 1200000 && config.taxRegime === 'new' && (
              <div className="bg-green-500/10 border border-green-500/20 p-4 rounded-xl flex gap-3">
                 <BadgeCheck className="w-5 h-5 text-green-500 shrink-0" />
                 <p className="text-xs text-green-700 dark:text-green-400 leading-tight">
                   Awesome! Your taxable income is within the <b>Zero Tax</b> limit under the new regime.
                 </p>
              </div>
            )}
             <Link href="/settings">
              <Button variant="outline" className="w-full text-xs h-8 mt-2">
                 Configure Deductions <ChevronRight className="w-3 h-3 ml-1" />
              </Button>
            </Link>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
