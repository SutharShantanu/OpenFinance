"use client";

import { useState, useEffect } from "react";
import { useRouter } from "next/navigation";
import { useForm, Controller } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { 
  PenLine, 
  CheckCircle, 
  History, 
  HelpCircle,
  Plus,
  Save,
  Trash2,
  Info
} from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { NumberField } from "@/components/ui/number-field";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { 
  Select, 
  SelectContent, 
  SelectItem, 
  SelectTrigger, 
  SelectValue 
} from "@/components/ui/select";
import { 
  Field, 
  FieldLabel, 
  FieldDescription, 
  FieldError, 
  FieldGroup,
  FieldTitle
} from "@/components/ui/field";
import { toast } from "sonner";
import { SalarySlip } from "@/types";
import { getSlipsAction, saveSlipAction, getConfigAction } from "@/app/actions";
import { formatCurrency, formatMonth, generateId } from "@/lib/utils";
import { Skeleton } from "@/components/ui/skeleton";
import { manualEntrySchema, ManualEntryFormValues } from "@/lib/validations";

export default function ManualEntryPage() {
  const router = useRouter();
  const [slips, setSlips] = useState<SalarySlip[]>([]);
  const [loading, setLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);

  // Helper to derive FY from month (Apr-Mar)
  const deriveFY = (monthStr: string) => {
    if (!monthStr) return "2025-26";
    const [year, month] = monthStr.split("-").map(Number);
    if (month >= 4) return `${year}-${String(year + 1).slice(-2)}`;
    return `${year - 1}-${String(year).slice(-2)}`;
  };

  const form = useForm<ManualEntryFormValues>({
    resolver: zodResolver(manualEntrySchema),
    defaultValues: {
      selectedMonth: "",
      financialYear: "2025-26",
      variablePay: 0,
      variablePayNote: "",
      manualGross: 0,
    }
  });

  const { control, handleSubmit, watch, setValue, formState: { errors } } = form;
  const currentMonth = watch('selectedMonth');
  const manualGross = watch('manualGross') || 0;
  const variablePay = watch('variablePay') || 0;

  useEffect(() => {
    async function load() {
      const loadedSlips = await getSlipsAction();
      setSlips(loadedSlips);
      
      const config = await getConfigAction();
      
      // Default to current month
      const now = new Date();
      const defaultMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
      
      setValue('selectedMonth', defaultMonth);
      setValue('financialYear', config?.financialYear || deriveFY(defaultMonth));
      setLoading(false);
    }
    load();
  }, [setValue]);

  const existingSlip = slips.find(s => s.month === currentMonth);

  useEffect(() => {
    if (existingSlip) {
      setValue('variablePay', existingSlip.variablePay || 0);
      setValue('variablePayNote', existingSlip.variablePayNote || "");
      setValue('financialYear', existingSlip.financialYear || deriveFY(currentMonth));
    } else {
      setValue('variablePay', 0);
      setValue('variablePayNote', "");
      setValue('financialYear', deriveFY(currentMonth));
    }
  }, [currentMonth, existingSlip, setValue]);

  const onSave = async (data: ManualEntryFormValues) => {
    setIsSaving(true);
    
    const savePromise = async () => {
      if (existingSlip) {
        const updated = {
          ...existingSlip,
          variablePay: data.variablePay,
          variablePayNote: data.variablePayNote || "",
          financialYear: data.financialYear
        };
        await saveSlipAction(updated);
        return `Updated variable pay for ${formatMonth(data.selectedMonth)}`;
      } else {
        const gross = data.manualGross || 0;
        const newSlip: SalarySlip = {
          id: generateId(),
          month: data.selectedMonth,
          source: 'manual',
          basicPay: gross * 0.4,
          hra: gross * 0.2,
          conveyanceAllowance: 0,
          telephoneAllowance: 0,
          medicalAllowance: 0,
          specialAllowance: gross * 0.4,
          otherEarnings: 0,
          totalEarnings: gross,
          tds: 0,
          providentFund: 0,
          professionalTax: 0,
          otherDeductions: 0,
          totalDeductions: 0,
          netPayable: gross,
          variablePay: data.variablePay,
          variablePayNote: data.variablePayNote || "",
          financialYear: data.financialYear,
          createdAt: Date.now()
        };
        await saveSlipAction(newSlip);
        return `Created manual entry for ${formatMonth(data.selectedMonth)}`;
      }
    };

    toast.promise(
      savePromise().then(async (msg) => {
        const refreshed = await getSlipsAction();
        setSlips(refreshed);
        setIsSaving(false);
        return msg;
      }),
      {
        loading: 'Saving record...',
        success: (msg) => msg,
        error: (err) => {
          setIsSaving(false);
          return "Failed to save record";
        }
      }
    );
  };

  const months = Array.from({ length: 12 }, (_, i) => {
    const d = new Date();
    d.setMonth(d.getMonth() - i);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  });

  if (loading) return (
    <div className="w-full space-y-8 animate-in fade-in duration-500">
      <div className="space-y-2">
        <Skeleton className="h-10 w-64 rounded-xl" />
        <Skeleton className="h-4 w-96 rounded-lg opacity-70" />
      </div>
      
      <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
        <div className="md:col-span-2 space-y-6">
          <Skeleton className="h-[600px] w-full rounded-3xl" />
        </div>
        <div className="space-y-6">
          <Skeleton className="h-[350px] w-full rounded-3xl" />
          <Skeleton className="h-[200px] w-full rounded-2xl" />
        </div>
      </div>
    </div>
  );

  return (
    <div className="w-full space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl font-bold tracking-tight">Adjustment & Manual Entry</h1>
        <p className="text-muted-foreground">Adjust your monthly income or add slips manually for months without files.</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
        <Card className="md:col-span-2">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <PenLine className="w-5 h-5 text-primary" />
              {existingSlip ? 'Edit Monthly Adjustment' : 'Create New Manual Record'}
            </CardTitle>
            <CardDescription>
              {existingSlip 
                ? `Recording extra pay for ${formatMonth(currentMonth)}` 
                : `No file found for ${formatMonth(currentMonth)}. You can enter basic details here.`}
            </CardDescription>
          </CardHeader>
          <form onSubmit={handleSubmit(onSave)}>
            <CardContent className="space-y-6">
              <FieldGroup className="grid grid-cols-1 md:grid-cols-2 gap-6">
                <Field>
                  <FieldLabel htmlFor="selectedMonth">Selected Month</FieldLabel>
                  <Controller
                    name="selectedMonth"
                    control={control}
                    render={({ field }) => (
                      <Select value={field.value} onValueChange={field.onChange}>
                        <SelectTrigger id="selectedMonth" className="w-full">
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
                    )}
                  />
                  <FieldError>{errors.selectedMonth?.message}</FieldError>
                </Field>

                <Field>
                  <FieldLabel htmlFor="financialYear">Financial Year</FieldLabel>
                  <Controller
                    name="financialYear"
                    control={control}
                    render={({ field }) => (
                      <Select value={field.value} onValueChange={field.onChange}>
                        <SelectTrigger id="financialYear" className="w-full">
                          <SelectValue placeholder="Select FY" />
                        </SelectTrigger>
                        <SelectContent>
                          <SelectItem value="2024-25">2024-25</SelectItem>
                          <SelectItem value="2025-26">2025-26</SelectItem>
                        </SelectContent>
                      </Select>
                    )}
                  />
                  <FieldError>{errors.financialYear?.message}</FieldError>
                </Field>
              </FieldGroup>

              {!existingSlip && (
                <Field className="animate-in zoom-in-95 duration-300">
                  <FieldGroup className="p-4 bg-muted/50 rounded-xl border border-dashed">
                    <FieldLabel htmlFor="manualGross">Total Monthly Gross (Excl. Variable)</FieldLabel>
                    <Controller
                      name="manualGross"
                      control={control}
                      render={({ field }) => (
                        <NumberField 
                          {...field}
                          value={field.value ?? 0}
                          id="manualGross" 
                          placeholder="e.g. 150000" 
                        />
                      )}
                    />
                    <FieldDescription>This is used for annual tax projections.</FieldDescription>
                    <FieldError>{errors.manualGross?.message}</FieldError>
                  </FieldGroup>
                </Field>
              )}

              <FieldGroup className="grid grid-cols-1 gap-6">
                <Field>
                  <FieldLabel htmlFor="variablePay">Variable Pay Amount (Bonus, Incentives, etc.)</FieldLabel>
                  <Controller
                    name="variablePay"
                    control={control}
                    render={({ field }) => (
                      <NumberField 
                        {...field}
                        id="variablePay"
                        className="text-lg font-semibold"
                      />
                    )}
                  />
                  <FieldError>{errors.variablePay?.message}</FieldError>
                </Field>

                <Field>
                  <FieldLabel htmlFor="variablePayNote">Note (Optional)</FieldLabel>
                  <Controller
                    name="variablePayNote"
                    control={control}
                    render={({ field }) => (
                      <Input 
                        {...field}
                        id="variablePayNote"
                        placeholder="e.g. Performance Bonus Q1" 
                      />
                    )}
                  />
                  <FieldError>{errors.variablePayNote?.message}</FieldError>
                </Field>
              </FieldGroup>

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
                  <Button type="submit" className="rounded-full px-8 py-6 h-auto text-lg shadow-lg" loading={isSaving}>
                    <Save className="w-5 h-5 mr-2" /> Save Changes
                  </Button>
              </div>
            </CardContent>
          </form>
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
              <h3 className="font-bold">What is Adjustment?</h3>
              <p className="text-xs text-muted-foreground leading-relaxed">
                Use this to record components not parsed from slips, or to manually add income data if you don't have a PDF. This ensures your tax projections remain accurate.
              </p>
           </div>
        </div>
      </div>
    </div>
  );
}
