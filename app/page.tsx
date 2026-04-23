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
import { calcTax, calculateTenureEarnings, calcBothRegimes, getTaxSavingsSuggestions, calculateTaxHealthScore } from "@/lib/tax";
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
    <div className="space-y-8 animate-in fade-in duration-500">
      <div className="flex flex-col md:flex-row md:justify-between md:items-end gap-4">
        <div className="space-y-2">
          <Skeleton className="h-10 w-64 rounded-xl" />
          <Skeleton className="h-4 w-48 rounded-lg" />
        </div>
        <Skeleton className="h-10 w-32 rounded-full" />
      </div>
      
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {[1, 2, 3, 4].map(i => (
          <Skeleton key={i} className="h-28 w-full rounded-2xl" />
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <Skeleton className="lg:col-span-2 h-[450px] rounded-3xl" />
        <Skeleton className="h-[450px] rounded-3xl" />
      </div>

      <div className="space-y-4">
        <Skeleton className="h-8 w-48 rounded-lg" />
        <Skeleton className="h-[300px] w-full rounded-3xl" />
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

      {config.annualCTC > 0 ? (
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
      ) : (
        <Card className="bg-muted/20 border-dashed border-2 p-8 text-center flex flex-col items-center gap-4">
          <div className="bg-primary/10 p-4 rounded-full">
            <Calculator className="w-8 h-8 text-primary" />
          </div>
          <div>
            <h3 className="text-xl font-bold">Financial Framework Missing</h3>
            <p className="text-muted-foreground max-w-sm mx-auto">Set your Annual CTC and joining date in settings to see your full financial reality and tax projections.</p>
          </div>
          <Link href="/settings">
            <Button>Setup Profile</Button>
          </Link>
        </Card>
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
          <CardHeader className="flex flex-row items-center justify-between space-y-0 pb-2">
            <div className="space-y-1">
              <CardTitle className="text-lg">Tax Projection</CardTitle>
              <CardDescription>Based on {config.taxRegime === 'new' ? 'New' : 'Old'} Regime</CardDescription>
            </div>
            {(() => {
              const score = calculateTaxHealthScore(config, calcBothRegimes(projectedAnnualGross, config, projectedAnnualGross * 0.4));
              const radius = 20;
              const circumference = 2 * Math.PI * radius;
              const offset = circumference - (score / 100) * circumference;
              
              return (
                <div className="flex flex-col items-center">
                  <div className="relative w-12 h-12 flex items-center justify-center">
                    <svg className="w-12 h-12 -rotate-90">
                      <circle
                        cx="24"
                        cy="24"
                        r={radius}
                        stroke="currentColor"
                        strokeWidth="4"
                        fill="transparent"
                        className="text-muted/20"
                      />
                      <circle
                        cx="24"
                        cy="24"
                        r={radius}
                        stroke="currentColor"
                        strokeWidth="4"
                        fill="transparent"
                        strokeDasharray={circumference}
                        strokeDashoffset={offset}
                        strokeLinecap="round"
                        className={cn(
                          "transition-all duration-1000",
                          score > 80 ? "text-green-500" :
                          score > 50 ? "text-amber-500" :
                          "text-rose-500"
                        )}
                      />
                    </svg>
                    <span className="absolute text-[10px] font-black">{score}%</span>
                  </div>
                  <span className="text-[7px] font-black uppercase tracking-widest text-muted-foreground mt-1">Health</span>
                </div>
              );
            })()}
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

            {(() => {
              if (config.annualCTC === 0) {
                return (
                  <div className="space-y-3 pt-4 border-t text-center">
                    <p className="text-[10px] text-muted-foreground uppercase font-black tracking-widest">Setup Required</p>
                    <p className="text-xs italic">Set your annual CTC to unlock savings suggestions.</p>
                  </div>
                );
              }

              const both = calcBothRegimes(projectedAnnualGross, config, projectedAnnualGross * 0.4);
              const suggestions = getTaxSavingsSuggestions(config, both);
              
              if (suggestions.length === 0) {
                return (
                  <div className="space-y-3 pt-4 border-t text-center">
                    <Badge variant="success-light" size="sm" className="font-black text-[9px]">Fully Optimized</Badge>
                    <p className="text-xs text-muted-foreground mt-1">Your current tax strategy is highly efficient! No further actions needed.</p>
                  </div>
                );
              }

              return (
                <div className="space-y-3 pt-4 border-t">
                  <h4 className="text-xs font-black uppercase tracking-widest text-muted-foreground">Optimize Your Savings</h4>
                  <div className="space-y-2">
                    {suggestions.slice(0, 2).map((s, i) => (
                      <div key={i} className="bg-primary/10 p-3 rounded-xl border border-primary/20">
                        <div className="flex justify-between items-start">
                          <p className="text-[11px] font-bold leading-tight">{s.title}</p>
                          {s.potentialSaving > 0 && (
                            <Badge variant="success" size="sm" className="h-4 text-[9px] px-1 font-black">
                              SAVE {formatCurrency(s.potentialSaving)}
                            </Badge>
                          )}
                        </div>
                        <p className="text-[10px] text-muted-foreground mt-1 line-clamp-2">{s.description}</p>
                      </div>
                    ))}
                  </div>
                </div>
              );
            })()}

            {taxResult.taxableIncome <= 1200000 && config.taxRegime === 'new' && (
              <div className="bg-green-500/10 border border-green-500/20 p-4 rounded-xl flex gap-3">
                 <BadgeCheck className="w-5 h-5 text-green-500 shrink-0" />
                 <p className="text-xs text-green-700 dark:text-green-400 leading-tight">
                   Awesome! Your taxable income is within the <b>Zero Tax</b> limit under the new regime.
                 </p>
              </div>
            )}
             <Link href="/settings?tab=compare">
              <Button variant="outline" className="w-full text-xs h-8 mt-2">
                 Deep Dive & Comparisons <ChevronRight className="w-3 h-3 ml-1" />
              </Button>
            </Link>
          </CardContent>
        </Card>
      </div>
      <Card className="lg:col-span-3 bg-linear-to-r from-primary/10 to-transparent border-primary/20 mt-8">
        <CardHeader className="pb-4">
          <CardTitle>Year-over-Year Analysis</CardTitle>
          <CardDescription>Compare your salary growth, variable payouts, and tax efficiency across different financial years.</CardDescription>
        </CardHeader>
        <CardContent>
          <Link href="/year-comparison">
            <Button className="w-full sm:w-auto">
              <TrendingUp className="mr-2 h-4 w-4" /> View YoY Dashboard
            </Button>
          </Link>
        </CardContent>
      </Card>
    </div>
  );
}
