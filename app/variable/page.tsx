"use client";

import { useState, useEffect } from "react";
import { useForm, Controller } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { NumberField } from "@/components/ui/number-field";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { DatePicker } from "@/components/DatePicker";
import { 
  Field, 
  FieldLabel, 
  FieldDescription, 
  FieldError, 
  FieldGroup,
  FieldTitle
} from "@/components/ui/field";
import { formatCurrency, cn } from "@/lib/utils";
import { 
  getVariablePaymentsAction, 
  saveVariablePaymentAction, 
  deleteVariablePaymentAction,
  getConfigAction
} from "@/app/actions";
import { VariablePayment, UserConfig } from "@/types";
import { toast } from "sonner";
import { 
  Plus, 
  Calendar, 
  Clock, 
  CheckCircle2, 
  AlertCircle, 
  Trash2,
  TrendingUp,
  History,
  Info,
  AlertTriangle
} from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { variablePaymentSchema, VariablePaymentFormValues } from "@/lib/validations";

const QUARTERS = [
  { id: 'Q1', label: 'Q1 (Apr - Jun)', months: 'Apr, May, Jun', payout: 'July' },
  { id: 'Q2', label: 'Q2 (Jul - Sep)', months: 'Jul, Aug, Sep', payout: 'October' },
  { id: 'Q3', label: 'Q3 (Oct - Dec)', months: 'Oct, Nov, Dec', payout: 'January' },
  { id: 'Q4', label: 'Q4 (Jan - Mar)', months: 'Jan, Feb, Mar', payout: 'April' },
];

export default function VariablePage() {
  const [payments, setPayments] = useState<VariablePayment[]>([]);
  const [config, setConfig] = useState<UserConfig | null>(null);
  const [loading, setLoading] = useState(true);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  const form = useForm<VariablePaymentFormValues>({
    resolver: zodResolver(variablePaymentSchema),
    defaultValues: {
      quarter: 'Q1',
      financialYear: '2025-26',
      amount: 0,
      note: '',
    }
  });

  const { control, handleSubmit, reset, watch, setValue, formState: { errors, isSubmitting } } = form;
  const currentQuarter = watch('quarter');

  useEffect(() => {
    async function load() {
      const [dbPayments, dbConfig] = await Promise.all([
        getVariablePaymentsAction(),
        getConfigAction()
      ]);
      setPayments(dbPayments);
      setConfig(dbConfig);
      
      const startYear = dbConfig?.financialYear ? parseInt(dbConfig.financialYear.split('-')[0]) : 2025;
      
      reset({
        quarter: 'Q1',
        financialYear: dbConfig?.financialYear || '2025-26',
        amount: dbConfig?.annualCTC ? (dbConfig.annualCTC * 0.1 / 4) : 0,
        expectedDate: new Date(startYear, 6, 25), // Default Q1 expected date
        note: '',
      });
      
      setLoading(false);
    }
    load();
  }, [reset]);

  const handleQuarterChange = (q: string) => {
    setValue('quarter', q as any);
    const startYear = config?.financialYear ? parseInt(config.financialYear.split('-')[0]) : 2025;
    const dates: Record<string, Date> = {
      'Q1': new Date(startYear, 6, 25), // July 25
      'Q2': new Date(startYear, 9, 25), // Oct 25
      'Q3': new Date(startYear + 1, 0, 25), // Jan 25
      'Q4': new Date(startYear + 1, 3, 25), // Apr 25
    };
    if (dates[q]) {
      setValue('expectedDate', dates[q]);
    }
  };

  const onSave = async (data: VariablePaymentFormValues) => {
    const payload: Omit<VariablePayment, "id"> = {
      quarter: data.quarter,
      financialYear: data.financialYear,
      amount: data.amount,
      expectedDate: data.expectedDate.toISOString().split('T')[0],
      actualDate: data.actualDate?.toISOString().split('T')[0],
      status: data.actualDate 
        ? (data.actualDate > data.expectedDate ? 'delayed' : 'received') 
        : 'pending',
      note: data.note || '',
      createdAt: Date.now()
    };

    toast.promise(
      saveVariablePaymentAction(payload),
      {
        loading: 'Recording variable payment...',
        success: (result) => {
          getVariablePaymentsAction().then(setPayments);
          // Don't reset everything, maybe just the note and actual date
          setValue('note', '');
          setValue('actualDate', undefined);
          return "Variable payment recorded!";
        },
        error: "Failed to save payment."
      }
    );
  };

  const handleDelete = async (id: string) => {
    setDeletingId(id);
    try {
      await deleteVariablePaymentAction(id);
      setPayments(payments.filter(p => p.id !== id));
      toast.info("Record deleted");
    } catch (err) {
      toast.error("Failed to delete.");
    } finally {
      setDeletingId(null);
    }
  };

  if (loading) return (
    <div className="w-full space-y-8 animate-in fade-in duration-500">
      <div className="space-y-2">
        <Skeleton className="h-10 w-64 rounded-xl" />
        <Skeleton className="h-4 w-96 rounded-lg opacity-70" />
      </div>
      
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
        <div className="lg:col-span-1 space-y-6">
          <Skeleton className="h-[450px] w-full rounded-3xl" />
        </div>
        <div className="lg:col-span-2 space-y-6">
          <Skeleton className="h-[120px] w-full rounded-2xl" />
          <Skeleton className="h-[500px] w-full rounded-3xl" />
        </div>
      </div>
    </div>
  );

  const totalReceived = payments
    .filter(p => p.status !== 'pending')
    .reduce((acc, p) => acc + p.amount, 0);

  const pendingAmount = payments
    .filter(p => p.status === 'pending')
    .reduce((acc, p) => acc + p.amount, 0);

  return (
    <div className="w-full space-y-8 animate-in fade-in duration-700">
      <div className="flex flex-col gap-2">
        <h1 className="text-4xl font-extrabold tracking-tight">Variable Pay Intelligence</h1>
        <p className="text-muted-foreground italic">Track quarterly bonuses, performance pay, and receipt latency.</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
        <Card className="bg-primary text-primary-foreground shadow-xl shadow-primary/10">
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium opacity-80 uppercase tracking-widest">Total Variable Received</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{formatCurrency(totalReceived)}</div>
            <p className="text-xs mt-1 opacity-70">FY {config?.financialYear || "2025-26"} Accumulation</p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-widest">Pending Payouts</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">{formatCurrency(pendingAmount)}</div>
            <p className="text-xs mt-1 text-amber-500 font-bold flex items-center gap-1">
               <Clock className="w-3 h-3" /> Awaiting Credit
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-widest">Avg. Receipt Latency</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="text-3xl font-black">
              {payments.filter(p => p.actualDate).length > 0 
                ? (payments
                    .filter(p => p.actualDate)
                    .reduce((acc, p) => {
                      const lat = (new Date(p.actualDate!).getTime() - new Date(p.expectedDate).getTime()) / (1000 * 60 * 60 * 24);
                      return acc + Math.max(0, lat);
                    }, 0) / payments.filter(p => p.actualDate).length).toFixed(1)
                : '0'} 
              <span className="text-lg font-normal ml-1">Days</span>
            </div>
            <p className="text-xs mt-1 text-muted-foreground italic">Beyond expected date</p>
          </CardContent>
        </Card>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
        <Card className="lg:col-span-1 border-primary/20 bg-primary/5 shadow-inner">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
               <Plus className="w-5 h-5 text-primary" /> Record Payment
            </CardTitle>
            <CardDescription>Log a new quarterly variable component.</CardDescription>
          </CardHeader>
          <form onSubmit={handleSubmit(onSave)}>
            <CardContent className="space-y-4">
              <Field>
                <FieldLabel htmlFor="quarter">Financial Quarter</FieldLabel>
                <Controller
                  name="quarter"
                  control={control}
                  render={({ field }) => (
                    <Select onValueChange={handleQuarterChange} value={field.value}>
                      <SelectTrigger id="quarter" className="h-12 rounded-xl">
                        <SelectValue placeholder="Select Quarter" />
                      </SelectTrigger>
                      <SelectContent>
                        {QUARTERS.map(q => (
                          <SelectItem key={q.id} value={q.id}>
                            <div className="flex flex-col text-left">
                              <span className="font-bold">{q.label}</span>
                              <div className="flex gap-2 items-center">
                                <span className="text-[10px] text-muted-foreground uppercase">{q.months}</span>
                                <span className="text-[10px] bg-primary/10 text-primary px-1 rounded font-black">PAYOUT: {q.payout}</span>
                              </div>
                            </div>
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  )}
                />
                <FieldError>{errors.quarter?.message}</FieldError>
              </Field>

              <Field>
                <FieldLabel htmlFor="amount">Amount (Gross)</FieldLabel>
                <Controller
                  name="amount"
                  control={control}
                  render={({ field }) => (
                    <NumberField 
                      {...field}
                      id="amount" 
                      placeholder="0.00"
                      className="h-12 rounded-xl text-lg font-bold"
                    />
                  )}
                />
                <FieldDescription className="flex gap-1 items-center">
                   <Info className="w-3 h-3" /> Default: 2.5% of Annual CTC
                </FieldDescription>
                <FieldError>{errors.amount?.message}</FieldError>
              </Field>

              <FieldGroup className="grid grid-cols-1 gap-4">
                <Field>
                  <FieldLabel htmlFor="expectedDate">Expected Payout Date</FieldLabel>
                  <Controller
                    name="expectedDate"
                    control={control}
                    render={({ field }) => (
                      <DatePicker 
                        date={field.value} 
                        setDate={field.onChange} 
                        className="w-full"
                      />
                    )}
                  />
                  <FieldError>{errors.expectedDate?.message}</FieldError>
                </Field>
                
                <Field>
                  <FieldLabel className="flex justify-between items-center" htmlFor="actualDate">
                     Actual Received Date 
                     <Badge variant="info-light" size="sm" className="uppercase font-black py-0">Track Delay</Badge>
                  </FieldLabel>
                  <Controller
                    name="actualDate"
                    control={control}
                    render={({ field }) => (
                      <DatePicker 
                        date={field.value} 
                        setDate={field.onChange} 
                        className="w-full"
                      />
                    )}
                  />
                  <FieldError>{errors.actualDate?.message}</FieldError>
                </Field>
              </FieldGroup>

              <Field>
                <FieldLabel htmlFor="note">Note / Remarks</FieldLabel>
                <Controller
                  name="note"
                  control={control}
                  render={({ field }) => (
                    <Input 
                      {...field}
                      id="note"
                      placeholder="e.g. Performance Multiplier 1.2x"
                      className="h-10 rounded-xl"
                    />
                  )}
                />
                <FieldError>{errors.note?.message}</FieldError>
              </Field>
            </CardContent>
            <CardFooter>
              <Button type="submit" className="w-full h-12 rounded-xl text-lg font-bold" loading={isSubmitting}>
                Secure Record
              </Button>
            </CardFooter>
          </form>
        </Card>

        <Card className="lg:col-span-2">
          <CardHeader className="flex flex-row items-center justify-between">
            <div>
              <CardTitle className="flex items-center gap-2">
                 <History className="w-5 h-5 text-muted-foreground" /> Payment History
              </CardTitle>
              <CardDescription>Visualizing your quarterly variable distribution.</CardDescription>
            </div>
            <TrendingUp className="w-8 h-8 text-primary/20" />
          </CardHeader>
          <CardContent>
            {payments.length === 0 ? (
              <div className="h-[400px] flex flex-col items-center justify-center border-2 border-dashed rounded-3xl bg-muted/20 gap-4 text-center p-8">
                 <div className="bg-primary/10 p-4 rounded-full">
                    <Calendar className="w-10 h-10 text-primary" />
                 </div>
                 <div>
                   <p className="font-bold text-lg">No Variable Data Yet</p>
                   <p className="text-sm text-muted-foreground">Start by recording your first quarterly payout from the left panel.</p>
                 </div>
              </div>
            ) : (
              <div className="space-y-4">
                 {payments.map((p) => (
                    <div 
                      key={p.id} 
                      className="group relative flex flex-col md:flex-row items-center justify-between p-5 rounded-2xl border bg-card hover:border-primary/50 transition-all hover:shadow-md"
                    >
                       <div className="flex items-center gap-4 w-full md:w-auto">
                          <div className={cn(
                            "h-12 w-12 rounded-xl flex items-center justify-center shrink-0",
                            p.status === 'received' ? "bg-success/10 text-success" : 
                            p.status === 'delayed' ? "bg-destructive/10 text-destructive" : "bg-warning/10 text-warning"
                          )}>
                             {p.status === 'received' ? <CheckCircle2 className="w-6 h-6" /> : 
                             (p.status === 'delayed' || (!p.actualDate && new Date(p.expectedDate) < new Date())) 
                               ? <AlertCircle className="w-6 h-6" /> 
                               : <Clock className="w-6 h-6" />}
                          </div>
                          <div>
                             <div className="flex items-center gap-2">
                                <span className="font-black text-lg">{p.quarter}</span>
                                 <Badge variant="secondary" radius="full" size="sm" className="uppercase font-bold px-2 py-0">
                                    {p.financialYear}
                                 </Badge>
                             </div>
                             <p className="text-xs text-muted-foreground font-medium">
                                Expected: {p.expectedDate}
                             </p>
                          </div>
                       </div>

                       <div className="flex flex-col md:items-end mt-4 md:mt-0 w-full md:w-auto">
                          <div className="text-xl font-black">{formatCurrency(p.amount)}</div>
                          <div className="flex items-center gap-2 mt-1">
                             {p.actualDate ? (
                               <p className="text-[10px] uppercase font-bold text-muted-foreground">
                                 Received: {p.actualDate}
                               </p>
                             ) : (
                                (() => {
                                  const isOverdue = !p.actualDate && new Date(p.expectedDate) < new Date();
                                  return p.status === "received" ? (
                                    <Badge variant="success-light" size="sm" radius="full">
                                      <CheckCircle2 className="mr-1 h-3 w-3" />
                                      Received
                                    </Badge>
                                  ) : isOverdue ? (
                                    <div className="flex flex-col items-end gap-1">
                                      <Badge variant="destructive-light" size="sm" radius="full">
                                        <AlertTriangle className="mr-1 h-3 w-3" />
                                        Overdue
                                      </Badge>
                                      <span className="text-[10px] font-medium text-destructive">
                                        {Math.ceil((new Date().getTime() - new Date(p.expectedDate).getTime()) / (1000 * 3600 * 24))} days overdue
                                      </span>
                                    </div>
                                  ) : (
                                    <Badge variant="info-light" size="sm" radius="full">
                                      <Clock className="mr-1 h-3 w-3" />
                                      Pending
                                    </Badge>
                                  );
                                })()
                             )}
                          </div>
                       </div>

                       <Button 
                         variant="ghost" 
                         size="icon" 
                         className="absolute -top-2 -right-2 md:top-auto md:right-4 h-8 w-8 rounded-full bg-background border opacity-0 group-hover:opacity-100 transition-opacity text-rose-500"
                         onClick={() => handleDelete(p.id)}
                         loading={deletingId === p.id}
                       >
                         <Trash2 className="w-4 h-4" />
                       </Button>
                    </div>
                 ))}
                 
                 <div className="pt-4">
                    <div className="bg-muted/30 rounded-2xl p-6 border border-dashed text-center">
                       <p className="text-sm font-bold opacity-70">
                          Estimated Variable Portion of CTC: <span className="text-primary font-black ml-1">{config?.annualCTC ? formatCurrency(config.annualCTC * 0.1) : '₹0'}</span>
                       </p>
                       <Progress 
                         value={config?.annualCTC ? (totalReceived / (config.annualCTC * 0.1)) * 100 : 0} 
                         className="h-2 mt-3" 
                       />
                       <p className="text-[10px] mt-2 uppercase tracking-widest text-muted-foreground font-black">
                         {((totalReceived / (config?.annualCTC ? config.annualCTC * 0.1 : 1)) * 100).toFixed(1)}% Realized
                       </p>
                    </div>
                 </div>
              </div>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}

function Progress({ value, className }: { value: number; className?: string }) {
  return (
    <div className={cn("w-full bg-muted rounded-full overflow-hidden", className)}>
      <div 
        className="h-full bg-primary transition-all duration-500 ease-out" 
        style={{ width: `${Math.min(100, Math.max(0, value))}%` }} 
      />
    </div>
  );
}
