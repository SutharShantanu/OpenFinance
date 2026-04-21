"use client";

import { useState, useEffect, Suspense } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { NumberField } from "@/components/ui/number-field";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { toast } from "sonner";
import { UserConfig, TaxResult } from "@/types";
import { getConfigAction, saveConfigAction } from "@/app/actions";
import { calcBothRegimes, getTaxSavingsSuggestions } from "@/lib/tax";
import { Info, Calculator, User as UserIcon, ShieldCheck, Zap, Shield, KeyRound, Copy, Check, QrCode } from "lucide-react";
import { cn, formatCurrency } from "@/lib/utils";
import { authClient } from "@/lib/auth-client";
import QRCode from "qrcode";

import { Skeleton } from "@/components/ui/skeleton";

export default function SettingsPage() {
  return (
    <Suspense fallback={<div>Loading...</div>}>
      <SettingsContent />
    </Suspense>
  );
}

function SettingsContent() {
  const router = useRouter();
  const session = authClient.useSession();
  const [config, setConfig] = useState<UserConfig | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [mfaLoading, setMfaLoading] = useState(false);
  const [qrCodeUrl, setQrCodeUrl] = useState<string | null>(null);
  const [totpUri, setTotpUri] = useState<string | null>(null);
  const [otpValue, setOtpValue] = useState("");
  const [backupCodes, setBackupCodes] = useState<string[] | null>(null);
  const [showMfaSetup, setShowMfaSetup] = useState(false);
  const searchParams = useSearchParams();
  const [selectedTab, setSelectedTab] = useState("profile");

  useEffect(() => {
    const tab = searchParams.get("tab");
    if (tab) setSelectedTab(tab);
  }, [searchParams]);

  const onTabChange = (value: string) => {
    setSelectedTab(value);
    router.push(`/settings?tab=${value}`, { scroll: false });
  };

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
            currency: 'INR',
            financialYear: '2025-26',
            joiningDate: '2025-08-18'
          });
        }
      } finally {
        setLoading(false);
      }
    }
    load();
  }, []);

  const twoFactorEnabled = !!session.data?.user?.twoFactorEnabled;

  const handleEnableMfa = async () => {
    setMfaLoading(true);
    try {
      const { data, error } = await authClient.twoFactor.enable({});
      if (error) throw error;
      if (data) {
        setTotpUri(data.totpURI);
        setBackupCodes(data.backupCodes || []);
        const url = await QRCode.toDataURL(data.totpURI);
        setQrCodeUrl(url);
        setShowMfaSetup(true);
      }
    } catch (err: any) {
      toast.error(err.message || "Failed to initialize MFA");
    } finally {
      setMfaLoading(false);
    }
  };

  const verifyMfa = async () => {
    if (!otpValue) return;
    setMfaLoading(true);
    try {
      const { data, error } = await authClient.twoFactor.verifyTotp({
          code: otpValue
      });
      if (error) throw error;
      
      toast.success("MFA enabled successfully!");
      setShowMfaSetup(false);
      // backupCodes already set during enable
    } catch (err: any) {
      toast.error(err.message || "Invalid OTP code");
    } finally {
      setMfaLoading(false);
    }
  };

  const disableMfa = async () => {
    setMfaLoading(true);
    try {
        const { error } = await authClient.twoFactor.disable({});
        if (error) throw error;
        toast.success("MFA disabled");
    } catch (err: any) {
        toast.error(err.message || "Failed to disable MFA");
    } finally {
        setMfaLoading(false);
    }
  };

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
    <div className="w-full space-y-8 animate-pulse">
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
  const suggestions = getTaxSavingsSuggestions(config, taxAnalysis);

  return (
    <div className="w-full space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl font-bold tracking-tight">System Configuration</h1>
        <p className="text-muted-foreground">Manage your profile, tax preferences, and investment declarations.</p>
      </div>

      <Tabs value={selectedTab} onValueChange={onTabChange} className="w-full">
        <TabsList className="grid w-full grid-cols-5 h-12">
          <TabsTrigger value="profile" className="gap-2">
            <UserIcon className="w-4 h-4" /> Profile
          </TabsTrigger>
          <TabsTrigger value="regime" className="gap-2">
            <ShieldCheck className="w-4 h-4" /> Tax Regime
          </TabsTrigger>
          <TabsTrigger value="deductions" className="gap-2">
            <Calculator className="w-4 h-4" /> Deductions
          </TabsTrigger>
          <TabsTrigger value="security" className="gap-2">
            <Shield className="w-4 h-4" /> Security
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
                  <NumberField 
                    id="ctc" 
                    value={config.annualCTC} 
                    onChange={val => setConfig({...config, annualCTC: val})} 
                    step={10000}
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="joiningDate">Joining Date</Label>
                  <Input 
                    id="joiningDate" 
                    type="date"
                    value={config.joiningDate || ''} 
                    onChange={e => setConfig({...config, joiningDate: e.target.value})} 
                  />
                </div>
              </div>
            </CardContent>
          </Card>

          <Card className="mt-8 border-primary/20 bg-primary/5">
            <CardHeader>
              <CardTitle className="text-xl">Dashboard Personalization</CardTitle>
              <CardDescription>Customize the visual identity of your financial workspace.</CardDescription>
            </CardHeader>
            <CardContent>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
                {[
                  { name: 'Indigo Premium', class: 'bg-indigo-600', val: 'indigo' },
                  { name: 'Emerald Growth', class: 'bg-emerald-600', val: 'emerald' },
                  { name: 'Slate Professional', class: 'bg-slate-900 dark:bg-slate-100', val: 'slate' }
                ].map(t => (
                  <button 
                    key={t.val}
                    onClick={() => toast.success(`${t.name} selected (Visual update in next release)`)}
                    className="flex flex-col items-center gap-2 p-4 rounded-xl border-2 border-transparent hover:border-primary/50 transition-all bg-background"
                  >
                    <div className={cn("w-12 h-12 rounded-full shadow-lg", t.class)} />
                    <span className="text-xs font-bold">{t.name}</span>
                  </button>
                ))}
              </div>
            </CardContent>
            <CardFooter>
              <Button onClick={handleSave} loading={saving}>Save Profile</Button>
            </CardFooter>
          </Card>
        </TabsContent>

        <TabsContent value="regime" className="mt-6">
          <Card>
            <CardHeader>
              <div className="flex flex-col md:flex-row justify-between items-start md:items-center gap-4">
                <div>
                  <CardTitle>Tax Regime Selection</CardTitle>
                  <CardDescription>Choose between New and Old tax regimes for calculations.</CardDescription>
                </div>
                <div className="flex flex-wrap items-center gap-4">
                  <div className="flex items-center gap-2 bg-muted p-1 px-2 rounded-lg border">
                    <span className="text-[10px] font-bold uppercase text-muted-foreground mr-1">FY</span>
                    <select 
                      className="bg-transparent text-sm font-bold focus:outline-hidden"
                      value={config.financialYear || '2025-26'}
                      onChange={e => setConfig({...config, financialYear: e.target.value as any})}
                    >
                      <option value="2024-25">2024-25</option>
                      <option value="2025-26">2025-26</option>
                    </select>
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
              </div>
            </CardHeader>
            <CardContent className="space-y-6">
              {config.taxRegime === 'new' ? (
                <div className="space-y-4">
                  <div className="bg-primary/5 border border-primary/20 p-4 rounded-xl flex gap-3 text-sm">
                    <Info className="w-5 h-5 text-primary shrink-0" />
                    <div>
                      <p className="font-semibold">New Regime ({config.financialYear}) Updates:</p>
                      <ul className="list-disc ml-4 mt-1 opacity-80">
                        {config.financialYear === '2025-26' ? (
                          <>
                            <li>Standard deduction increased to ₹75,000.</li>
                            <li>Zero tax for income up to ₹12,00,000 (after rebate & deduction).</li>
                            <li>Simplified slabs with 25% bracket for 20L-24L.</li>
                          </>
                        ) : (
                          <>
                            <li>Standard deduction of ₹50,000.</li>
                            <li>Zero tax for income up to ₹7,00,000.</li>
                            <li>Standard slabs from FY 24-25.</li>
                          </>
                        )}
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
                      {config.financialYear === '2025-26' ? (
                        <tbody className="divide-y">
                          <tr><td className="px-4 py-3">0 – 4,00,000</td><td className="px-4 py-3 text-right">0%</td></tr>
                          <tr><td className="px-4 py-3">4,00,001 – 8,00,000</td><td className="px-4 py-3 text-right">5%</td></tr>
                          <tr><td className="px-4 py-3">8,00,001 – 12,00,000</td><td className="px-4 py-3 text-right">10%</td></tr>
                          <tr><td className="px-4 py-3">12,00,001 – 16,00,000</td><td className="px-4 py-3 text-right">15%</td></tr>
                          <tr><td className="px-4 py-3">16,00,001 – 20,00,000</td><td className="px-4 py-3 text-right">20%</td></tr>
                          <tr><td className="px-4 py-3">20,00,001 – 24,00,000</td><td className="px-4 py-3 text-right">25%</td></tr>
                          <tr><td className="px-4 py-3">24,00,001+</td><td className="px-4 py-3 text-right">30%</td></tr>
                        </tbody>
                      ) : (
                        <tbody className="divide-y">
                          <tr><td className="px-4 py-3">0 – 3,00,000</td><td className="px-4 py-3 text-right">0%</td></tr>
                          <tr><td className="px-4 py-3">3,00,001 – 6,00,000</td><td className="px-4 py-3 text-right">5%</td></tr>
                          <tr><td className="px-4 py-3">6,00,001 – 9,00,000</td><td className="px-4 py-3 text-right">10%</td></tr>
                          <tr><td className="px-4 py-3">9,00,001 – 12,00,000</td><td className="px-4 py-3 text-right">15%</td></tr>
                          <tr><td className="px-4 py-3">12,00,001 – 15,00,000</td><td className="px-4 py-3 text-right">20%</td></tr>
                          <tr><td className="px-4 py-3">15,00,001+</td><td className="px-4 py-3 text-right">30%</td></tr>
                        </tbody>
                      )}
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
              <Button onClick={handleSave} loading={saving}>Apply Regime</Button>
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
                  <NumberField id="80c" value={config.section80C} onChange={val => setConfig({...config, section80C: val})} step={1000} />
                  <p className="text-[10px] text-muted-foreground italic">Capped at ₹1.5 Lakhs</p>
                </div>
                <div className="space-y-2">
                  <Label htmlFor="80d">Section 80D (Health Insurance)</Label>
                  <NumberField id="80d" value={config.section80D} onChange={val => setConfig({...config, section80D: val})} step={500} />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="nps">Section 80CCD(2) (Employer NPS)</Label>
                  <NumberField id="nps" value={config.section80CCD2} onChange={val => setConfig({...config, section80CCD2: val})} step={1000} />
                  <p className="text-[10px] text-muted-foreground italic">Works in both regimes</p>
                </div>
                <div className="space-y-2">
                  <Label htmlFor="homeloan">Home Loan Interest (Sec 24b)</Label>
                  <NumberField id="homeloan" value={config.homeLoanInterest} onChange={val => setConfig({...config, homeLoanInterest: val})} step={1000} />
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
                  <NumberField id="hraReceived" value={config.hraReceived} onChange={val => setConfig({...config, hraReceived: val})} step={1000} />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="rentPaid">Monthly Rent Paid</Label>
                  <NumberField id="rentPaid" value={config.rentPaid} onChange={val => setConfig({...config, rentPaid: val})} step={1000} />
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
                 <Button className="w-full" onClick={handleSave} loading={saving}>Save Deductions</Button>
              </CardFooter>
            </Card>
          </div>
        </TabsContent>

        <TabsContent value="security" className="mt-6">
          <Card>
            <CardHeader>
              <div className="flex justify-between items-center">
                <div>
                  <CardTitle>Multifactor Authentication</CardTitle>
                  <CardDescription>Secure your account with Google Authenticator (TOTP).</CardDescription>
                </div>
                <Badge variant={twoFactorEnabled ? "success" : "outline"} className="h-6">
                  {twoFactorEnabled ? "Active" : "Inactive"}
                </Badge>
              </div>
            </CardHeader>
            <CardContent className="space-y-6">
              {!twoFactorEnabled && !showMfaSetup && (
                <div className="flex flex-col items-center justify-center py-8 text-center space-y-4">
                  <div className="bg-primary/10 p-4 rounded-full">
                    <Shield className="w-10 h-10 text-primary" />
                  </div>
                  <div className="max-w-xs">
                    <h3 className="font-bold text-lg">Enhance your security</h3>
                    <p className="text-muted-foreground text-sm">Protect your salary data by adding an extra layer of security using Google Authenticator or Authy.</p>
                  </div>
                  <Button onClick={handleEnableMfa} loading={mfaLoading}>Enable MFA</Button>
                </div>
              )}

              {showMfaSetup && (
                <div className="space-y-6">
                   <div className="flex flex-col md:flex-row gap-8 items-start">
                     <div className="bg-white p-4 rounded-2xl border aspect-square flex items-center justify-center">
                        {qrCodeUrl ? (
                          <img src={qrCodeUrl} className="w-48 h-48" alt="QR Code" />
                        ) : (
                          <div className="w-48 h-48 animate-pulse bg-muted rounded-xl" />
                        )}
                     </div>
                     <div className="flex-1 space-y-4">
                        <div className="space-y-1">
                           <h4 className="font-bold">Scan this QR Code</h4>
                           <p className="text-sm text-muted-foreground">Open Google Authenticator and scan the code above.</p>
                        </div>
                        <div className="bg-muted/50 p-3 rounded-lg border border-dashed flex items-center justify-between gap-3">
                           <div className="truncate font-mono text-xs opacity-60">{totpUri}</div>
                           <Button variant="ghost" size="icon-sm" onClick={() => {
                             navigator.clipboard.writeText(totpUri || "");
                             toast.success("URI copied to clipboard");
                           }}>
                             <Copy className="size-3" />
                           </Button>
                        </div>
                        <div className="space-y-2">
                           <Label htmlFor="otp">Enter Verification Code</Label>
                           <div className="flex gap-2">
                              <Input 
                                id="otp" 
                                placeholder="000000" 
                                value={otpValue} 
                                onChange={e => setOtpValue(e.target.value)}
                                className="font-bold tracking-widest text-center h-11 text-xl"
                              />
                              <Button className="h-11 px-8" onClick={verifyMfa} loading={mfaLoading}>Verify</Button>
                           </div>
                        </div>
                     </div>
                   </div>
                </div>
              )}

              {twoFactorEnabled && (
                <div className="space-y-6">
                  <div className="bg-success/5 border border-success/20 p-4 rounded-xl flex gap-3 text-sm">
                    <ShieldCheck className="w-5 h-5 text-success shrink-0" />
                    <div>
                      <p className="font-semibold text-success">Two-factor authentication is enabled.</p>
                      <p className="opacity-80">You will be asked for a code from your authenticator app during sign-in.</p>
                    </div>
                  </div>
                  
                  {backupCodes && backupCodes.length > 0 && (
                    <div className="space-y-3">
                       <h4 className="text-sm font-bold flex items-center gap-2 text-destructive">
                          <KeyRound className="size-4" /> Save your backup codes!
                       </h4>
                       <div className="grid grid-cols-2 gap-2 bg-muted p-4 rounded-lg font-mono text-xs">
                          {backupCodes.map(code => <div key={code} className="p-1 border bg-background rounded text-center">{code}</div>)}
                       </div>
                    </div>
                  )}

                  <div className="pt-4 border-t">
                     <Button variant="destructive" onClick={disableMfa} loading={mfaLoading}>Disable MFA</Button>
                  </div>
                </div>
              )}
            </CardContent>
          </Card>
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

            {suggestions.length > 0 && (
              <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
                {suggestions.map((s, i) => (
                  <Card key={i} className="border-dashed border-primary/30 bg-primary/5">
                    <CardHeader className="pb-2">
                      <div className="flex justify-between items-start">
                        <CardTitle className="text-sm font-bold">{s.title}</CardTitle>
                        {s.potentialSaving > 0 && <Badge variant="success" size="sm">Save ~{formatCurrency(s.potentialSaving)}</Badge>}
                      </div>
                    </CardHeader>
                    <CardContent>
                      <p className="text-xs text-muted-foreground">{s.description}</p>
                    </CardContent>
                  </Card>
                ))}
              </div>
            )}
          </div>
        </TabsContent>
      </Tabs>
    </div>
  );
}
