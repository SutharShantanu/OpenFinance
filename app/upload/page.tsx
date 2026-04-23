"use client";

import { useState, useCallback, useEffect } from "react";
import { useRouter } from "next/navigation";
import { useForm, Controller } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { ProgressUpload } from "@/components/ui/progress-upload";
import { 
  Upload, 
  FileText, 
  CheckCircle2, 
  AlertCircle,
  Save,
  ChevronRight,
  TrendingUp,
  ReceiptIndianRupee
} from "lucide-react";
import { Spinner } from "@/components/ui/spinner";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { NumberField } from "@/components/ui/number-field";
import { Button } from "@/components/ui/button";
import { Progress } from "@/components/ui/progress";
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
import { parseOCRText, generateId } from "@/lib/storage";
import { saveSlipAction, getConfigAction } from "@/app/actions";
import { formatCurrency } from "@/lib/utils";
import { MonthPicker } from "@/components/MonthPicker";
import Dropzone from "@/components/ui/dropzone";
import { slipSchema, SlipFormValues } from "@/lib/validations";

type Step = 'idle' | 'reading' | 'ocr' | 'parsed' | 'error';

export default function UploadPage() {
  const router = useRouter();
  const [step, setStep] = useState<Step>('idle');
  const [progress, setProgress] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [targetFY, setTargetFY] = useState("2025-26");
  const [isSaving, setIsSaving] = useState(false);

  const form = useForm<SlipFormValues>({
    resolver: zodResolver(slipSchema),
    defaultValues: {
      month: "",
      financialYear: "2025-26",
      basicPay: 0,
      hra: 0,
      conveyanceAllowance: 0,
      telephoneAllowance: 0,
      medicalAllowance: 0,
      specialAllowance: 0,
      otherEarnings: 0,
      tds: 0,
      providentFund: 0,
      professionalTax: 0,
      otherDeductions: 0,
    }
  });

  const { control, handleSubmit, reset, watch, setValue, formState: { errors } } = form;

  const watchedValues = watch();
  
  const totalEarnings = (watchedValues.basicPay || 0) + 
                       (watchedValues.hra || 0) + 
                       (watchedValues.conveyanceAllowance || 0) + 
                       (watchedValues.telephoneAllowance || 0) + 
                       (watchedValues.medicalAllowance || 0) + 
                       (watchedValues.specialAllowance || 0) + 
                       (watchedValues.otherEarnings || 0);

  const totalDeductions = (watchedValues.tds || 0) + 
                         (watchedValues.providentFund || 0) + 
                         (watchedValues.professionalTax || 0) + 
                         (watchedValues.otherDeductions || 0);

  const netPayable = totalEarnings - totalDeductions;

  useEffect(() => {
    async function loadConfig() {
      const config = await getConfigAction();
      if (config?.financialYear) {
        setTargetFY(config.financialYear);
        setValue('financialYear', config.financialYear);
      }
    }
    loadConfig();
  }, [setValue]);

  const processFile = async (file: File) => {
    setStep('reading');
    setProgress(10);
    setError(null);

    try {
      let fullText = "";

      if (file.type === 'application/pdf') {
        const pdfjs = await import('pdfjs-dist/build/pdf.min.mjs');
        const { getDocument, GlobalWorkerOptions, version } = pdfjs;
        
        const workerResponse = await fetch(`https://unpkg.com/pdfjs-dist@${version}/build/pdf.worker.min.mjs`);
        const workerBlob = await workerResponse.blob();
        GlobalWorkerOptions.workerSrc = URL.createObjectURL(workerBlob);
        
        const arrayBuffer = await file.arrayBuffer();
        const loadingTask = getDocument({
          data: arrayBuffer,
          useWorkerFetch: false,
          isEvalSupported: false,
        });
        const pdf = await loadingTask.promise;
        
        let extractedText = "";
        for (let i = 1; i <= pdf.numPages; i++) {
          const page = await pdf.getPage(i);
          const content = await page.getTextContent();
          extractedText += content.items.map((item: any) => item.str).join(" ");
        }

        if (extractedText.trim().length > 100) {
          fullText = extractedText;
        } else {
          setStep('ocr');
          const { createWorker } = await import('tesseract.js');
          const worker = await createWorker('eng');
          
          for (let i = 1; i <= pdf.numPages; i++) {
            const page = await pdf.getPage(i);
            const viewport = page.getViewport({ scale: 2 });
            const canvas = document.createElement('canvas');
            const context = canvas.getContext('2d');
            canvas.height = viewport.height;
            canvas.width = viewport.width;
            
            await page.render({ canvasContext: context!, viewport, canvas }).promise;
            
            const { data: { text } } = await worker.recognize(canvas);
            fullText += text + "\n";
            setProgress(30 + (i / pdf.numPages) * 60);
          }
          await worker.terminate();
        }
      } else if (file.type.startsWith('image/')) {
        setStep('ocr');
        const { createWorker } = await import('tesseract.js');
        const worker = await createWorker('eng');
        const { data: { text } } = await worker.recognize(file);
        fullText = text;
        await worker.terminate();
      } else {
        throw new Error("Unsupported file type. Please upload a PDF or an image.");
      }

      const parsed = parseOCRText(fullText);
      reset({
        ...parsed,
        financialYear: targetFY,
        month: parsed.month || "",
        basicPay: parsed.basicPay || 0,
        hra: parsed.hra || 0,
        conveyanceAllowance: parsed.conveyanceAllowance || 0,
        telephoneAllowance: parsed.telephoneAllowance || 0,
        medicalAllowance: parsed.medicalAllowance || 0,
        specialAllowance: parsed.specialAllowance || 0,
        otherEarnings: parsed.otherEarnings || 0,
        tds: parsed.tds || 0,
        providentFund: parsed.providentFund || 0,
        professionalTax: parsed.professionalTax || 0,
        otherDeductions: parsed.otherDeductions || 0,
      });

      setStep('parsed');
      setProgress(100);
      toast.success("Analysis complete! Please review the details.");
    } catch (err: any) {
      console.error(err);
      setError(err.message || "Failed to process the slip. Please try again or enter manually.");
      setStep('error');
    }
  };

  const onSave = async (data: SlipFormValues) => {
    setIsSaving(true);
    
    const fullSlip: SalarySlip = {
      ...data,
      id: generateId(),
      source: 'ocr',
      createdAt: Date.now(),
      variablePay: 0,
      variablePayNote: "",
      totalEarnings,
      totalDeductions,
      netPayable
    };

    toast.promise(
      saveSlipAction(fullSlip),
      {
        loading: 'Saving slip...',
        success: () => {
          setIsSaving(false);
          router.push("/");
          return "Slip saved successfully!";
        },
        error: (err) => {
          setIsSaving(false);
          return err.message || "Failed to save slip.";
        }
      }
    );
  };

  return (
    <div className="space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl font-bold tracking-tight">Upload Salary Slip</h1>
        <p className="text-muted-foreground">Extract data automatically from your PDF or scanned slip images.</p>
      </div>

      {step === 'idle' && (
        <div className="flex flex-col gap-6 max-w-2xl mx-auto w-full">
          <Card className="border-primary/20 bg-primary/5">
             <CardContent className="pt-6">
                <div className="flex flex-col md:flex-row items-center justify-between gap-4">
                   <div className="space-y-1">
                      <FieldLabel className="text-sm font-bold flex items-center gap-2">
                         <ReceiptIndianRupee className="w-4 h-4 text-primary" />
                         Target Financial Year
                      </FieldLabel>
                      <p className="text-xs text-muted-foreground">The year for which you are uploading the salary slip.</p>
                   </div>
                   <Select 
                      value={targetFY} 
                      onValueChange={value => {
                        setTargetFY(value);
                        setValue('financialYear', value);
                      }}
                   >
                      <SelectTrigger className="w-full md:w-48 h-11 px-4 rounded-xl border-2 border-primary/20 bg-background text-sm font-bold focus:outline-none focus:ring-2 focus:ring-primary/20 transition-all hover:border-primary/40 cursor-pointer">
                        <SelectValue placeholder="Select FY" />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value="2024-25">FY 2024-25</SelectItem>
                        <SelectItem value="2025-26">FY 2025-26</SelectItem>
                      </SelectContent>
                   </Select>
                </div>
             </CardContent>
          </Card>

          <Dropzone 
            onFilesChange={(files) => {
              if (files.length > 0) {
                processFile(files[0].file);
              }
            }}
            accept=".pdf,image/*"
            maxFiles={1}
          />
        </div>
      )}

      {(step === 'reading' || step === 'ocr') && (
        <Card className="border-primary/20 bg-primary/5 overflow-hidden">
          <CardContent className="pt-12 pb-12 flex flex-col items-center gap-10">
            <div className="relative">
              <div className="absolute -inset-4 bg-primary/20 rounded-full animate-ping opacity-20" />
              <div className="relative bg-background p-4 rounded-full border-2 border-primary shadow-xl">
                 <FileText className="w-8 h-8 text-primary" />
              </div>
            </div>
            
            <div className="w-full max-w-md mx-auto">
              <ProgressUpload 
                steps={[
                  { id: 'reading', label: 'Reading' },
                  { id: 'ocr', label: 'OCR' },
                  { id: 'parsed', label: 'Verification' }
                ]}
                currentStepId={step}
                progress={progress}
              />
            </div>

            <p className="text-sm text-muted-foreground animate-pulse font-medium">
              {step === 'reading' ? 'Analyzing document structure...' : 'Intelligent OCR in progress...'}
            </p>
          </CardContent>
        </Card>
      )}

      {step === 'error' && (
        <Card className="border-destructive/20 bg-destructive/5 text-center p-8 space-y-4">
          <AlertCircle className="w-12 h-12 text-destructive mx-auto" />
          <h3 className="text-lg font-semibold text-destructive">Extraction Failed</h3>
          <p className="text-muted-foreground max-w-md mx-auto">{error}</p>
          <div className="flex justify-center gap-4">
             <Button variant="outline" onClick={() => setStep('idle')}>Try Again</Button>
             <Button onClick={() => router.push('/manual-entry')}>Enter Manually</Button>
          </div>
        </Card>
      )}

      {step === 'parsed' && (
        <form onSubmit={handleSubmit(onSave)} className="space-y-6 animate-in slide-in-from-right-4 duration-500">
          <div className="flex items-center gap-4 bg-green-500/10 border border-green-500/20 p-4 rounded-2xl">
            <div className="bg-green-500 p-2 rounded-full">
              <CheckCircle2 className="w-5 h-5 text-white" />
            </div>
            <p className="font-medium text-green-700 dark:text-green-400">Successfully scanned! Please verify the amounts below.</p>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <Card>
              <CardHeader>
                <div className="flex items-center gap-3">
                  <div className="p-2 bg-blue-500/10 rounded-lg">
                    <TrendingUp className="w-5 h-5 text-blue-500" />
                  </div>
                  <CardTitle>Earnings</CardTitle>
                </div>
              </CardHeader>
              <CardContent className="space-y-4">
                <FieldGroup className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                   <Field>
                     <FieldLabel htmlFor="basicPay">Basic Pay</FieldLabel>
                     <Controller
                       name="basicPay"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="basicPay" />
                       )}
                     />
                     <FieldError>{errors.basicPay?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="hra">HRA</FieldLabel>
                     <Controller
                       name="hra"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="hra" />
                       )}
                     />
                     <FieldError>{errors.hra?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="conveyanceAllowance">Conveyance</FieldLabel>
                     <Controller
                       name="conveyanceAllowance"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="conveyanceAllowance" />
                       )}
                     />
                     <FieldError>{errors.conveyanceAllowance?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="telephoneAllowance">Telephone</FieldLabel>
                     <Controller
                       name="telephoneAllowance"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="telephoneAllowance" />
                       )}
                     />
                     <FieldError>{errors.telephoneAllowance?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="medicalAllowance">Medical</FieldLabel>
                     <Controller
                       name="medicalAllowance"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="medicalAllowance" />
                       )}
                     />
                     <FieldError>{errors.medicalAllowance?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="specialAllowance">Special Allowance</FieldLabel>
                     <Controller
                       name="specialAllowance"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="specialAllowance" />
                       )}
                     />
                     <FieldError>{errors.specialAllowance?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="otherEarnings">Other Earnings</FieldLabel>
                     <Controller
                       name="otherEarnings"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="otherEarnings" />
                       )}
                     />
                     <FieldError>{errors.otherEarnings?.message}</FieldError>
                   </Field>
                </FieldGroup>
                <div className="pt-4 border-t flex justify-between items-center">
                  <span className="font-semibold">Total Earnings</span>
                  <span className="text-xl font-bold text-primary">
                    {formatCurrency(totalEarnings)}
                  </span>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <div className="flex items-center gap-3">
                  <div className="p-2 bg-rose-500/10 rounded-lg">
                    <ReceiptIndianRupee className="w-5 h-5 text-rose-500" />
                  </div>
                  <CardTitle>Deductions</CardTitle>
                </div>
              </CardHeader>
              <CardContent className="space-y-4">
                 <FieldGroup className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                   <Field>
                     <FieldLabel htmlFor="tds">TDS / Income Tax</FieldLabel>
                     <Controller
                       name="tds"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="tds" />
                       )}
                     />
                     <FieldError>{errors.tds?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="providentFund">Provident Fund (PF)</FieldLabel>
                     <Controller
                       name="providentFund"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="providentFund" />
                       )}
                     />
                     <FieldError>{errors.providentFund?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="professionalTax">Professional Tax</FieldLabel>
                     <Controller
                       name="professionalTax"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="professionalTax" />
                       )}
                     />
                     <FieldError>{errors.professionalTax?.message}</FieldError>
                   </Field>
                   <Field>
                     <FieldLabel htmlFor="otherDeductions">Other Deductions</FieldLabel>
                     <Controller
                       name="otherDeductions"
                       control={control}
                       render={({ field }) => (
                         <NumberField {...field} id="otherDeductions" />
                       )}
                     />
                     <FieldError>{errors.otherDeductions?.message}</FieldError>
                   </Field>
                </FieldGroup>
                <div className="pt-4 border-t flex justify-between items-center">
                  <span className="font-semibold">Total Deductions</span>
                  <span className="text-xl font-bold text-rose-500">
                    {formatCurrency(totalDeductions)}
                  </span>
                </div>
              </CardContent>
            </Card>
          </div>

          <Card className="bg-muted/30">
            <CardContent className="p-6 grid grid-cols-1 md:grid-cols-2 gap-8 items-center">
                  <div className="space-y-4">
                     <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                        <Field>
                           <FieldLabel htmlFor="month">Month for this slip</FieldLabel>
                           <Controller
                             name="month"
                             control={control}
                             render={({ field }) => (
                               <MonthPicker value={field.value} onChange={field.onChange} />
                             )}
                           />
                           <FieldError>{errors.month?.message}</FieldError>
                        </Field>
                        <Field>
                           <FieldLabel htmlFor="fy">Financial Year</FieldLabel>
                           <div className="px-3 py-2 rounded-md border bg-muted/50 text-sm font-semibold opacity-70 cursor-not-allowed">
                              FY {watchedValues.financialYear}
                           </div>
                           <p className="text-[10px] text-muted-foreground italic">Reset upload to change FY</p>
                        </Field>
                     </div>
                 <div className="bg-white/40 dark:bg-black/20 p-4 rounded-xl space-y-1">
                    <p className="text-xs text-muted-foreground uppercase font-bold tracking-widest text-center">Net Take Home</p>
                    <p className="text-4xl font-black text-center text-primary">
                      {formatCurrency(netPayable)}
                    </p>
                 </div>
              </div>

              <div className="bg-primary p-6 rounded-2xl text-primary-foreground flex flex-col gap-4 shadow-xl shadow-primary/20">
                 <div className="space-y-1">
                    <h3 className="font-bold">Ready to save?</h3>
                    <p className="text-sm opacity-80">Saving this slip will update your dashboard and tax projections.</p>
                 </div>
                 <Button type="submit" className="w-full bg-white text-primary hover:bg-white/90 font-bold" loading={isSaving}>
                    <Save className="w-4 h-4 mr-2" /> Save this Slip
                 </Button>
                 <Button variant="ghost" className="w-full text-white hover:bg-white/10" onClick={() => setStep('idle')}>
                    Discard & Re-upload
                 </Button>
              </div>
            </CardContent>
          </Card>
        </form>
      )}
    </div>
  );
}
