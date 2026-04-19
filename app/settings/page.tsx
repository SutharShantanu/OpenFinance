"use client";

import { useState, useEffect } from "react";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { toast } from "sonner";
import { UserConfig, TaxResult } from "@/types";
import { getConfigAction, saveConfigAction } from "@/app/actions";
import { calcBothRegimes } from "@/lib/tax";
import { Info, Calculator, User as UserIcon, ShieldCheck, Zap } from "lucide-react";
import { cn, formatCurrency } from "@/lib/utils";

import { Skeleton } from "@/components/ui/skeleton";

export default function SettingsPage() {
  const [config, setConfig] = useState<UserConfig | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    async function load() {
      try {
        const dbConfig = await getConfigAction();
        if (dbConfig) {
          setConfig(dbConfig);
        } else {
          setConfig({
            name: '',
            annualCTC: 0,
            taxRegime: 'new',
            section80C: 0,
            section80D: 0,
            section80CCD2: 0,
            homeLoanInterest: 0,
            hraReceived: 0,
            rentPaid: 0,
            metroCity: false,
            pfContributionPercent: 12,
            currency: 'INR'
          });
        }
      } finally {
        setLoading(false);
      }
    }
    load();
  }, []);

  const handleSave = async () => {
    if (config) {
      setSaving(true);
      toast.promise(
        saveConfigAction(config),
        {
          loading: 'Saving your preferences...',
          success: () => {
            setSaving(false);
            return 'Settings saved successfully!';
          },
          error: (err) => {
            setSaving(false);
            return err.message || 'Failed to save settings.';
          },
        }
      );
    }
  };

  if (loading) return (
    <div className="max-w-4xl mx-auto space-y-8 animate-pulse">
      <div className="space-y-2">
        <Skeleton className="h-10 w-64" />
        <Skeleton className="h-4 w-96" />
      </div>
      <Skeleton className="h-12 w-full rounded-lg" />
      <Card>
        <CardHeader>
          <Skeleton className="h-6 w-32" />
          <Skeleton className="h-4 w-48" />
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="grid grid-cols-2 gap-4">
            {[1, 2, 3, 4].map(i => <Skeleton key={i} className="h-10 w-full" />)}
          </div>
        </CardContent>
      </Card>
    </div>
  );

  if (!config) return (
     <div className="h-[80vh] flex items-center justify-center">
        <div className="text-muted-foreground font-black text-2xl tracking-tighter">ERROR LOADING CONFIG</div>
     </div>
  );

  const taxAnalysis = calcBothRegimes(config.annualCTC, config, config.annualCTC * 0.40);

  return (
    <div className="max-w-4xl mx-auto space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl font-bold tracking-tight">System Configuration</h1>
        <p className="text-muted-foreground">Manage your profile, tax preferences, and investment declarations.</p>
      </div>

      <Tabs defaultValue="profile" className="w-full">
        <TabsList className="grid w-full grid-cols-4 h-12">
          <TabsTrigger value="profile" className="gap-2">
            <UserIcon className="w-4 h-4" /> Profile
          </TabsTrigger>
          <TabsTrigger value="regime" className="gap-2">
            <ShieldCheck className="w-4 h-4" /> Tax Regime
          </TabsTrigger>
          <TabsTrigger value="deductions" className="gap-2">
            <Calculator className="w-4 h-4" /> Deductions
          </TabsTrigger>
          <TabsTrigger value="compare" className="gap-2">
            <Zap className="w-4 h-4" /> Compare
          </TabsTrigger>
        </TabsList>

        <TabsContent value="profile" className="mt-6">
          <Card>
            <CardHeader>
              <CardTitle>Personal Profile</CardTitle>
              <CardDescription>Basic information for tracking and reports.</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="grid grid-cols-2 gap-4">
                <div className="space-y-2">
                  <Label htmlFor="name">Full Name</Label>
                  <Input 
                    id="name" 
                    value={config.name} 
                    onChange={e => setConfig({...config, name: e.target.value})} 
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="ctc">Annual CTC (Gross)</Label>
                  <Input 
                    id="ctc" 
                    type="number" 
                    value={config.annualCTC} 
                    onChange={e => setConfig({...config, annualCTC: Number(e.target.value)})} 
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="pf">PF Contribution % (Employee)</Label>
                  <Input 
                    id="pf" 
                    type="number" 
                    value={config.pfContributionPercent} 
                    onChange={e => setConfig({...config, pfContributionPercent: Number(e.target.value)})} 
                  />
                </div>
              </div>
            </CardContent>
            <CardFooter>
              <Button onClick={handleSave}>Save Profile</Button>
            </CardFooter>
          </Card>
        </TabsContent>

        <TabsContent value="regime" className="mt-6">
          <Card>
            <CardHeader>
              <div className="flex justify-between items-center">
                <div>
                  <CardTitle>Tax Regime Selection</CardTitle>
                  <CardDescription>Choose between New and Old tax regimes for calculations.</CardDescription>
                </div>
                <div className="flex items-center gap-3 bg-muted p-2 rounded-lg">
                  <span className={cn("text-sm font-medium", config.taxRegime === 'old' && "text-primary")}>Old</span>
                  <Switch 
                    checked={config.taxRegime === 'new'} 
                    onCheckedChange={checked => setConfig({...config, taxRegime: checked ? 'new' : 'old'})} 
                  />
                  <span className={cn("text-sm font-medium", config.taxRegime === 'new' && "text-primary")}>New</span>
                </div>
              </div>
            </CardHeader>
            <CardContent className="space-y-6">
              {config.taxRegime === 'new' ? (
                <div className="space-y-4">
                  <div className="bg-primary/5 border border-primary/20 p-4 rounded-xl flex gap-3 text-sm">
                    <Info className="w-5 h-5 text-primary shrink-0" />
                    <div>
                      <p className="font-semibold">New Regime (FY 2025-26) Updates:</p>
                      <ul className="list-disc ml-4 mt-1 opacity-80">
                        <li>Standard deduction increased to ₹75,000.</li>
                        <li>Zero tax for income up to ₹12,00,000 (after rebate & deduction).</li>
                        <li>Simplified slabs with fewer exemptions.</li>
                      </ul>
                    </div>
                  </div>
                  <div className="border rounded-lg overflow-hidden">
                    <table className="w-full text-sm">
                      <thead className="bg-muted text-muted-foreground uppercase text-xs">
                        <tr>
                          <th className="px-4 py-3 text-left">Income Slab</th>
                          <th className="px-4 py-3 text-right">Rate</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y">
                        <tr><td className="px-4 py-3">0 – 4,00,000</td><td className="px-4 py-3 text-right">0%</td></tr>
                        <tr><td className="px-4 py-3">4,00,001 – 8,00,000</td><td className="px-4 py-3 text-right">5%</td></tr>
                        <tr><td className="px-4 py-3">8,00,001 – 12,00,000</td><td className="px-4 py-3 text-right">10%</td></tr>
                        <tr><td className="px-4 py-3">12,00,001 – 16,00,000</td><td className="px-4 py-3 text-right">15%</td></tr>
                        <tr><td className="px-4 py-3">16,00,001 – 20,00,000</td><td className="px-4 py-3 text-right">20%</td></tr>
                        <tr><td className="px-4 py-3">20,00,001 – 24,00,000</td><td className="px-4 py-3 text-right">25%</td></tr>
                        <tr><td className="px-4 py-3">24,00,001+</td><td className="px-4 py-3 text-right">30%</td></tr>
                      </tbody>
                    </table>
                  </div>
                </div>
              ) : (
                <div className="space-y-4">
                  <div className="bg-amber-500/5 border border-amber-500/20 p-4 rounded-xl flex gap-3 text-sm">
                    <Info className="w-5 h-5 text-amber-500 shrink-0" />
                    <div>
                      <p className="font-semibold text-amber-500">Old Regime Requirements:</p>
                      <p className="opacity-80">You can claim exemptions like 80C, 80D, HRA, etc. Standard deduction is ₹50,000.</p>
                    </div>
                  </div>
                  <div className="border rounded-lg overflow-hidden">
                    <table className="w-full text-sm">
                      <thead className="bg-muted text-muted-foreground uppercase text-xs">
                        <tr>
                          <th className="px-4 py-3 text-left">Income Slab</th>
                          <th className="px-4 py-3 text-right">Rate</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y">
                        <tr><td className="px-4 py-3">0 – 2,50,000</td><td className="px-4 py-3 text-right">0%</td></tr>
                        <tr><td className="px-4 py-3">2,50,001 – 5,00,000</td><td className="px-4 py-3 text-right">5%</td></tr>
                        <tr><td className="px-4 py-3">5,00,001 – 10,00,000</td><td className="px-4 py-3 text-right">20%</td></tr>
                        <tr><td className="px-4 py-3">10,00,001+</td><td className="px-4 py-3 text-right">30%</td></tr>
                      </tbody>
                    </table>
                  </div>
                </div>
              )}
            </CardContent>
            <CardFooter>
              <Button onClick={handleSave}>Apply Regime</Button>
            </CardFooter>
          </Card>
        </TabsContent>

        <TabsContent value="deductions" className="mt-6">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <Card>
              <CardHeader>
                <CardTitle>Investment Deductions</CardTitle>
                <CardDescription>Common tax saving instruments (Old Regime).</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="space-y-2">
                  <Label htmlFor="80c">Section 80C (PPF, ELSS, Insurance)</Label>
                  <Input id="80c" type="number" value={config.section80C} onChange={e => setConfig({...config, section80C: Number(e.target.value)})} />
                  <p className="text-[10px] text-muted-foreground italic">Capped at ₹1.5 Lakhs</p>
                </div>
                <div className="space-y-2">
                  <Label htmlFor="80d">Section 80D (Health Insurance)</Label>
                  <Input id="80d" type="number" value={config.section80D} onChange={e => setConfig({...config, section80D: Number(e.target.value)})} />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="nps">Section 80CCD(2) (Employer NPS)</Label>
                  <Input id="nps" type="number" value={config.section80CCD2} onChange={e => setConfig({...config, section80CCD2: Number(e.target.value)})} />
                  <p className="text-[10px] text-muted-foreground italic">Works in both regimes</p>
                </div>
                <div className="space-y-2">
                  <Label htmlFor="homeloan">Home Loan Interest (Sec 24b)</Label>
                  <Input id="homeloan" type="number" value={config.homeLoanInterest} onChange={e => setConfig({...config, homeLoanInterest: Number(e.target.value)})} />
                  <p className="text-[10px] text-muted-foreground italic">Capped at ₹2 Lakhs</p>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle>HRA Exemption</CardTitle>
                <CardDescription>Based on rent paid and HRA component.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="space-y-2">
                  <Label htmlFor="hraReceived">Monthly HRA Received</Label>
                  <Input id="hraReceived" type="number" value={config.hraReceived} onChange={e => setConfig({...config, hraReceived: Number(e.target.value)})} />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="rentPaid">Monthly Rent Paid</Label>
                  <Input id="rentPaid" type="number" value={config.rentPaid} onChange={e => setConfig({...config, rentPaid: Number(e.target.value)})} />
                </div>
                <div className="flex items-center justify-between border-t pt-4">
                  <div className="space-y-0.5">
                    <Label>Reside in Metro City?</Label>
                    <p className="text-[10px] text-muted-foreground italic">Mumbai, Delhi, Kolkata, Chennai</p>
                  </div>
                  <Switch 
                    checked={config.metroCity} 
                    onCheckedChange={checked => setConfig({...config, metroCity: checked})} 
                  />
                </div>
              </CardContent>
              <CardFooter>
                 <Button className="w-full" onClick={handleSave}>Save Deductions</Button>
              </CardFooter>
            </Card>
          </div>
        </TabsContent>

        <TabsContent value="compare" className="mt-6">
          <div className="space-y-6">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              {[taxAnalysis.new, taxAnalysis.old].map((res, idx) => (
                <Card key={res.regime} className={cn(
                  "relative border-2",
                  (taxAnalysis.new.totalTax < taxAnalysis.old.totalTax && res.regime === 'new') || 
                  (taxAnalysis.old.totalTax < taxAnalysis.new.totalTax && res.regime === 'old')
                    ? "border-primary shadow-lg shadow-primary/10"
                    : "border-transparent"
                )}>
                  {((taxAnalysis.new.totalTax < taxAnalysis.old.totalTax && res.regime === 'new') || 
                    (taxAnalysis.old.totalTax < taxAnalysis.new.totalTax && res.regime === 'old')) && (
                    <Badge className="absolute -top-3 left-1/2 -translate-x-1/2 px-4 py-1.5 shadow-xl">
                      Recommended &nbsp; ✓
                    </Badge>
                  )}
                  <CardHeader className="text-center">
                    <CardTitle className="capitalize">{res.regime} Regime</CardTitle>
                    <CardDescription>FY 2025-26 Estimate</CardDescription>
                  </CardHeader>
                  <CardContent className="space-y-3">
                    <div className="flex justify-between text-sm">
                      <span className="text-muted-foreground">Gross Income</span>
                      <span>{formatCurrency(res.grossAnnual)}</span>
                    </div>
                    <div className="flex justify-between text-sm">
                      <span className="text-muted-foreground">Standard Deduction</span>
                      <span className="text-destructive">-{formatCurrency(res.standardDeduction)}</span>
                    </div>
                    {res.hraExemption > 0 && (
                      <div className="flex justify-between text-sm">
                        <span className="text-muted-foreground">HRA Exemption</span>
                        <span className="text-destructive">-{formatCurrency(res.hraExemption)}</span>
                      </div>
                    )}
                    <div className="flex justify-between text-sm">
                      <span className="text-muted-foreground">Other Deductions</span>
                      <span className="text-destructive">-{formatCurrency(res.totalDeductions)}</span>
                    </div>
                    <div className="border-t pt-2 flex justify-between font-semibold">
                      <span>Taxable Income</span>
                      <span className="text-primary">{formatCurrency(res.taxableIncome)}</span>
                    </div>
                    <div className="flex justify-between pt-2">
                      <span className="text-muted-foreground">Annual Tax</span>
                      <span className="text-lg font-bold">{formatCurrency(res.totalTax)}</span>
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>

            <div className="bg-primary p-6 rounded-2xl text-primary-foreground flex flex-col items-center justify-center text-center gap-4">
              <div className="bg-white/20 p-3 rounded-full">
                <Zap className="w-8 h-8 fill-current" />
              </div>
              <div>
                <h3 className="text-xl font-bold">
                  {taxAnalysis.new.totalTax < taxAnalysis.old.totalTax 
                    ? `Switch to New Regime to save ${formatCurrency(taxAnalysis.old.totalTax - taxAnalysis.new.totalTax)}!`
                    : taxAnalysis.old.totalTax < taxAnalysis.new.totalTax
                    ? `Stay with Old Regime to save ${formatCurrency(taxAnalysis.new.totalTax - taxAnalysis.old.totalTax)}!`
                    : "Both regimes result in the same tax liability."}
                </h3>
                <p className="opacity-80 mt-1 max-w-sm">Calculated based on your annual CTC and current deductions.</p>
              </div>
            </div>
          </div>
        </TabsContent>
      </Tabs>
    </div>
  );
}
