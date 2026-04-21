"use client";

import { useState, useEffect } from "react";
import { useRouter } from "next/navigation";
import { 
  PenLine, 
  CheckCircle, 
  History, 
  HelpCircle,
  Plus,
  Save,
  Trash2
} from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { NumberField } from "@/components/ui/number-field";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { 
  Select, 
  SelectContent, 
  SelectItem, 
  SelectTrigger, 
  SelectValue 
} from "@/components/ui/select";
import { toast } from "sonner";
import { SalarySlip } from "@/types";
import { getSlipsAction, saveSlipAction, getConfigAction } from "@/app/actions";
import { formatCurrency, formatMonth, generateId } from "@/lib/utils";

export default function ManualEntryPage() {
  const router = useRouter();
  const [slips, setSlips] = useState<SalarySlip[]>([]);
  const [selectedMonth, setSelectedMonth] = useState<string>("");
  const [variablePay, setVariablePay] = useState<number>(0);
  const [note, setNote] = useState<string>("");
  const [loading, setLoading] = useState(true);

  const [isMinimalMode, setIsMinimalMode] = useState(false);
  const [manualGross, setManualGross] = useState(0);
  const [isSaving, setIsSaving] = useState(false);
  const [targetFY, setTargetFY] = useState("2025-26");

  // Helper to derive FY from month (Apr-Mar)
  const deriveFY = (monthStr: string) => {
    if (!monthStr) return "2025-26";
    const [year, month] = monthStr.split("-").map(Number);
    if (month >= 4) return `${year}-${String(year + 1).slice(-2)}`;
    return `${year - 1}-${String(year).slice(-2)}`;
  };

  useEffect(() => {
    async function load() {
      const loadedSlips = await getSlipsAction();
      setSlips(loadedSlips);
      
      const config = await getConfigAction();
      
      // Default to current month
      const now = new Date();
      const currentMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
      setSelectedMonth(currentMonth);
      setTargetFY(config?.financialYear || deriveFY(currentMonth));
      setLoading(false);
    }
    load();
  }, []);

  const existingSlip = slips.find(s => s.month === selectedMonth);

  useEffect(() => {
    if (existingSlip) {
      setVariablePay(existingSlip.variablePay || 0);
      setNote(existingSlip.variablePayNote || "");
      setIsMinimalMode(false);
      setTargetFY(existingSlip.financialYear || deriveFY(selectedMonth));
    } else {
      setVariablePay(0);
      setNote("");
      setIsMinimalMode(true);
      setTargetFY(deriveFY(selectedMonth));
    }
  }, [selectedMonth, existingSlip]);

  const handleSave = async () => {
    if (!selectedMonth) {
      toast.error("Please select a month");
      return;
    }

    setIsSaving(true);
    try {
      if (existingSlip) {
        const updated = {
          ...existingSlip,
          variablePay,
          variablePayNote: note
        };
        await saveSlipAction(updated);
        toast.success(`Updated variable pay for ${formatMonth(selectedMonth)}`);
      } else {
        // Create a minimal slip
        const newSlip: SalarySlip = {
          id: generateId(),
          month: selectedMonth,
          source: 'manual',
          basicPay: manualGross * 0.4,
          hra: manualGross * 0.2,
          conveyanceAllowance: 0,
          telephoneAllowance: 0,
          medicalAllowance: 0,
          specialAllowance: manualGross * 0.4,
          otherEarnings: 0,
          totalEarnings: manualGross,
          tds: 0,
          providentFund: 0,
          professionalTax: 0,
          otherDeductions: 0,
          totalDeductions: 0,
          netPayable: manualGross,
          variablePay,
          variablePayNote: note,
          financialYear: targetFY,
          createdAt: Date.now()
        };
        await saveSlipAction(newSlip);
        toast.success(`Created manual entry for ${formatMonth(selectedMonth)}`);
      }

      const refreshed = await getSlipsAction();
      setSlips(refreshed);
    } catch (err) {
      toast.error("Failed to save record");
    } finally {
      setIsSaving(false);
    }
  };

  const months = Array.from({ length: 12 }, (_, i) => {
    const d = new Date();
    d.setMonth(d.getMonth() - i);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  });

  if (loading) return (
    <div className="h-[80vh] flex items-center justify-center">
       <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-primary"></div>
    </div>
  );

  return (
    <div className="w-full space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl font-bold tracking-tight">Variable Pay & Manual Entry</h1>
        <p className="text-muted-foreground">Adjust your monthly income or add slips manually for months without files.</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
        <Card className="md:col-span-2">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <PenLine className="w-5 h-5 text-primary" />
              {existingSlip ? 'Edit Existing Record' : 'Create New Record'}
            </CardTitle>
            <CardDescription>
              {existingSlip 
                ? `Recording extra pay for ${formatMonth(selectedMonth)}` 
                : `No file found for ${formatMonth(selectedMonth)}. You can enter basic details here.`}
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-6">
            <div className="space-y-2">
              <Label>Selected Month</Label>
              <Select value={selectedMonth} onValueChange={setSelectedMonth}>
                <SelectTrigger className="w-full">
                  <SelectValue placeholder="Select month" />
                </SelectTrigger>
                <SelectContent>
                  {months.map(m => (
                    <SelectItem key={m} value={m}>
                      <div className="flex items-center gap-2">
                        {m} {slips.some(s => s.month === m) && <CheckCircle className="w-3 h-3 text-green-500" />}
                      </div>
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            <div className="space-y-2">
              <Label>Financial Year</Label>
              <Select value={targetFY} onValueChange={setTargetFY}>
                <SelectTrigger className="w-full">
                  <SelectValue placeholder="Select FY" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="2024-25">2024-25</SelectItem>
                  <SelectItem value="2025-26">2025-26</SelectItem>
                </SelectContent>
              </Select>
            </div>

            {isMinimalMode && (
              <div className="space-y-2 p-4 bg-muted/50 rounded-xl border border-dashed animate-in zoom-in-95 duration-300">
                 <Label>Total Monthly Gross (Excl. Variable)</Label>
                 <NumberField 
                   value={manualGross} 
                   onChange={setManualGross} 
                   placeholder="e.g. 150000" 
                 />
                 <p className="text-xs text-muted-foreground">This is used for annual tax projections.</p>
              </div>
            )}

            <div className="grid grid-cols-1 gap-6">
              <div className="space-y-2">
                <Label>Variable Pay Amount (Bonus, Incentives, etc.)</Label>
                <div className="relative">
                  <Input 
                    type="number" 
                    className="pl-9 text-lg font-semibold" 
                    value={variablePay} 
                    onChange={e => setVariablePay(Number(e.target.value))} 
                  />
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground font-bold font-serif">₹</span>
                </div>
              </div>
              <div className="space-y-2">
                <Label>Note (Optional)</Label>
                <Input 
                  placeholder="e.g. Performance Bonus Q1" 
                  value={note} 
                  onChange={e => setNote(e.target.value)} 
                />
              </div>
            </div>

            {existingSlip && (
              <div className="p-4 bg-primary/5 rounded-xl flex justify-between items-center text-sm font-medium">
                <span className="text-muted-foreground">Existing Net Salary:</span>
                <span className="text-primary font-bold">{formatCurrency(existingSlip.netPayable)}</span>
              </div>
            )}

             <div className="bg-primary/10 p-6 rounded-2xl flex justify-between items-center text-primary border border-primary/20">
                <div>
                  <p className="text-xs uppercase font-bold tracking-widest opacity-70">Estimated Total Take-Home</p>
                  <p className="text-3xl font-black">
                    {formatCurrency(variablePay + (existingSlip ? existingSlip.netPayable : manualGross))}
                  </p>
                </div>
                <Button className="rounded-full px-8 py-6 h-auto text-lg shadow-lg" onClick={handleSave} loading={isSaving}>
                  <Save className="w-5 h-5 mr-2" /> Save Changes
                </Button>
            </div>
          </CardContent>
        </Card>

        <div className="space-y-6">
           <Card>
             <CardHeader className="pb-3">
               <CardTitle className="text-lg flex items-center gap-2">
                 <History className="w-5 h-5" /> Recent Variable Pay
               </CardTitle>
             </CardHeader>
             <CardContent className="space-y-4">
                {slips.filter(s => s.variablePay > 0).length === 0 ? (
                  <p className="text-sm text-muted-foreground italic text-center py-8">No variable pay recorded yet.</p>
                ) : (
                  slips.filter(s => s.variablePay > 0).sort((a,b) => b.month.localeCompare(a.month)).slice(0, 5).map(s => (
                    <div key={s.id} className="flex justify-between items-center p-3 hover:bg-muted/50 rounded-lg transition-colors group">
                      <div>
                        <p className="text-sm font-semibold">{formatMonth(s.month)}</p>
                        <p className="text-xs text-muted-foreground truncate max-w-[120px]">{s.variablePayNote || 'Bonus'}</p>
                      </div>
                      <div className="text-right flex items-center gap-3">
                        <span className="text-sm font-bold text-primary">+{formatCurrency(s.variablePay)}</span>
                      </div>
                    </div>
                  ))
                )}
             </CardContent>
           </Card>

           <div className="bg-amber-500/10 border border-amber-500/20 p-6 rounded-2xl space-y-3">
              <div className="bg-amber-500 p-2 rounded-lg w-fit">
                <HelpCircle className="w-5 h-5 text-white" />
              </div>
              <h3 className="font-bold">What is Variable Pay?</h3>
              <p className="text-xs text-muted-foreground leading-relaxed">
                Incentives, performance bonuses, or commissions that vary month-to-month. This app tracks them separately to show you your "actual" take-home trend.
              </p>
           </div>
        </div>
      </div>
    </div>
  );
}
