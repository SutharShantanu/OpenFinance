"use client";

import { useState, useCallback, useEffect } from "react";
import { useRouter } from "next/navigation";
import { 
  Upload, 
  FileText, 
  Loader2, 
  CheckCircle2, 
  AlertCircle,
  Save,
  ChevronRight,
  TrendingUp,
  ReceiptIndianRupee
} from "lucide-react";
import { Card, CardContent, CardDescription, CardHeader, CardTitle, CardFooter } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Progress } from "@/components/ui/progress";
import { Separator } from "@/components/ui/separator";
import { toast } from "sonner";
import { SalarySlip } from "@/types";
import { parseOCRText, saveSlip, generateId, formatCurrency } from "@/lib/storage";

type Step = 'idle' | 'reading' | 'ocr' | 'parsed' | 'error';

export default function UploadPage() {
  const router = useRouter();
  const [step, setStep] = useState<Step>('idle');
  const [progress, setProgress] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [slip, setSlip] = useState<Partial<SalarySlip> | null>(null);

  const processFile = async (file: File) => {
    setStep('reading');
    setProgress(10);
    setError(null);

    try {
      let fullText = "";

      if (file.type === 'application/pdf') {
        const pdfjs = await import('pdfjs-dist/legacy/build/pdf.mjs');
        const { getDocument, GlobalWorkerOptions, version } = pdfjs;
        GlobalWorkerOptions.workerSrc = `https://cdnjs.cloudflare.com/ajax/libs/pdf.js/${version}/pdf.worker.min.mjs`;
        
        const arrayBuffer = await file.arrayBuffer();
        const pdf = await getDocument({ data: arrayBuffer }).promise;
        
        let extractedText = "";
        for (let i = 1; i <= pdf.numPages; i++) {
          const page = await pdf.getPage(i);
          const content = await page.getTextContent();
          extractedText += content.items.map((item: any) => item.str).join(" ");
        }

        if (extractedText.trim().length > 100) {
          fullText = extractedText;
        } else {
          // Fallback to OCR for scanned PDFs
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
            
            await page.render({ canvasContext: context!, viewport }).promise;
            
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
      setSlip({
        ...parsed,
        source: 'ocr',
        createdAt: Date.now(),
        id: generateId(),
        variablePay: 0,
        otherEarnings: parsed.otherEarnings || 0,
        otherDeductions: parsed.otherDeductions || 0,
        totalEarnings: parsed.totalEarnings || 0,
        totalDeductions: parsed.totalDeductions || 0,
        netPayable: parsed.netPayable || 0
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

  const handleManualSave = () => {
    if (slip && slip.month) {
      const fullSlip = {
        ...slip,
        // Recompute totals in case user edited fields
        totalEarnings: (slip.basicPay || 0) + (slip.hra || 0) + (slip.conveyanceAllowance || 0) + 
                       (slip.telephoneAllowance || 0) + (slip.medicalAllowance || 0) + 
                       (slip.specialAllowance || 0) + (slip.otherEarnings || 0),
        totalDeductions: (slip.tds || 0) + (slip.providentFund || 0) + (slip.professionalTax || 0) + (slip.otherDeductions || 0),
      } as SalarySlip;

      fullSlip.netPayable = fullSlip.totalEarnings - fullSlip.totalDeductions;
      
      saveSlip(fullSlip);
      toast.success("Slip saved successfully!");
      router.push("/");
    } else {
      toast.error("Please ensure the month is selected.");
    }
  };

  const onDrop = (e: React.DragEvent) => {
    e.preventDefault();
    const file = e.dataTransfer.files[0];
    if (file) processFile(file);
  };

  return (
    <div className="max-w-4xl mx-auto space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
      <div className="flex flex-col gap-2">
        <h1 className="text-3xl font-bold tracking-tight">Upload Salary Slip</h1>
        <p className="text-muted-foreground">Extract data automatically from your PDF or scanned slip images.</p>
      </div>

      {step === 'idle' && (
        <label 
          onDragOver={e => e.preventDefault()} 
          onDrop={onDrop}
          className="group relative border-2 border-dashed border-muted-foreground/20 rounded-3xl p-12 flex flex-col items-center justify-center gap-6 cursor-pointer hover:border-primary/50 hover:bg-primary/5 transition-all duration-300"
        >
          <input type="file" className="hidden" onChange={e => e.target.files?.[0] && processFile(e.target.files[0])} accept=".pdf,image/*" />
          <div className="bg-primary/10 p-6 rounded-full group-hover:scale-110 transition-transform duration-300">
            <Upload className="w-10 h-10 text-primary" />
          </div>
          <div className="text-center space-y-2">
            <h3 className="text-xl font-semibold">Drop your payslip here</h3>
            <p className="text-muted-foreground">PDF, PNG, or JPG accepted. We'll use AI to read the numbers.</p>
          </div>
          <Button variant="outline" className="rounded-full px-8">Select File</Button>
        </label>
      )}

      {(step === 'reading' || step === 'ocr') && (
        <Card className="border-primary/20 bg-primary/5 overflow-hidden">
          <CardContent className="pt-12 pb-12 flex flex-col items-center gap-6">
            <div className="relative">
              <Loader2 className="w-12 h-12 text-primary animate-spin" />
              <div className="absolute inset-0 flex items-center justify-center">
                <FileText className="w-5 h-5 text-primary" />
              </div>
            </div>
            <div className="text-center space-y-4 w-full max-w-sm">
              <h3 className="text-lg font-medium">{step === 'reading' ? 'Reading document structure...' : 'Extracting data using OCR...'}</h3>
              <Progress value={progress} className="h-2" />
              <p className="text-sm text-muted-foreground">Hold tight, this usually takes a few seconds.</p>
            </div>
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

      {step === 'parsed' && slip && (
        <div className="space-y-6 animate-in slide-in-from-right-4 duration-500">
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
                <div className="grid grid-cols-2 gap-4">
                   <div className="space-y-2">
                     <Label>Basic Pay</Label>
                     <Input type="number" value={slip.basicPay} onChange={e => setSlip({...slip, basicPay: Number(e.target.value)})} />
                   </div>
                   <div className="space-y-2">
                     <Label>HRA</Label>
                     <Input type="number" value={slip.hra} onChange={e => setSlip({...slip, hra: Number(e.target.value)})} />
                   </div>
                   <div className="space-y-2">
                     <Label>Special Allowance</Label>
                     <Input type="number" value={slip.specialAllowance} onChange={e => setSlip({...slip, specialAllowance: Number(e.target.value)})} />
                   </div>
                   <div className="space-y-2">
                     <Label>Other Earnings</Label>
                     <Input type="number" value={slip.otherEarnings} onChange={e => setSlip({...slip, otherEarnings: Number(e.target.value)})} />
                   </div>
                </div>
                <div className="pt-4 border-t flex justify-between items-center">
                  <span className="font-semibold">Total Earnings</span>
                  <span className="text-xl font-bold text-primary">
                    {formatCurrency((slip.basicPay || 0) + (slip.hra || 0) + (slip.specialAllowance || 0) + (slip.otherEarnings || 0) + (slip.conveyanceAllowance || 0) + (slip.telephoneAllowance || 0) + (slip.medicalAllowance || 0))}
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
                 <div className="grid grid-cols-2 gap-4">
                   <div className="space-y-2">
                     <Label>TDS / Income Tax</Label>
                     <Input type="number" value={slip.tds} onChange={e => setSlip({...slip, tds: Number(e.target.value)})} />
                   </div>
                   <div className="space-y-2">
                     <Label>Provident Fund (PF)</Label>
                     <Input type="number" value={slip.providentFund} onChange={e => setSlip({...slip, providentFund: Number(e.target.value)})} />
                   </div>
                   <div className="space-y-2">
                     <Label>Professional Tax</Label>
                     <Input type="number" value={slip.professionalTax} onChange={e => setSlip({...slip, professionalTax: Number(e.target.value)})} />
                   </div>
                   <div className="space-y-2">
                     <Label>Other Deductions</Label>
                     <Input type="number" value={slip.otherDeductions} onChange={e => setSlip({...slip, otherDeductions: Number(e.target.value)})} />
                   </div>
                </div>
                <div className="pt-4 border-t flex justify-between items-center">
                  <span className="font-semibold">Total Deductions</span>
                  <span className="text-xl font-bold text-rose-500">
                    {formatCurrency((slip.tds || 0) + (slip.providentFund || 0) + (slip.professionalTax || 0) + (slip.otherDeductions || 0))}
                  </span>
                </div>
              </CardContent>
            </Card>
          </div>

          <Card className="bg-muted/30">
            <CardContent className="p-6 grid grid-cols-1 md:grid-cols-2 gap-8 items-center">
              <div className="space-y-4">
                 <div className="space-y-2">
                    <Label className="text-lg font-bold">Month for this slip</Label>
                    <Input type="month" value={slip.month} onChange={e => setSlip({...slip, month: e.target.value})} />
                 </div>
                 <div className="bg-white/40 dark:bg-black/20 p-4 rounded-xl space-y-1">
                    <p className="text-xs text-muted-foreground uppercase font-bold tracking-widest text-center">Net Take Home</p>
                    <p className="text-4xl font-black text-center text-primary">
                      {formatCurrency(
                        ((slip.basicPay || 0) + (slip.hra || 0) + (slip.specialAllowance || 0) + (slip.otherEarnings || 0) + (slip.conveyanceAllowance || 0) + (slip.telephoneAllowance || 0) + (slip.medicalAllowance || 0)) - 
                        ((slip.tds || 0) + (slip.providentFund || 0) + (slip.professionalTax || 0) + (slip.otherDeductions || 0))
                      )}
                    </p>
                 </div>
              </div>

              <div className="bg-primary p-6 rounded-2xl text-primary-foreground flex flex-col gap-4 shadow-xl shadow-primary/20">
                 <div className="space-y-1">
                    <h3 className="font-bold">Ready to save?</h3>
                    <p className="text-sm opacity-80">Saving this slip will update your dashboard and tax projections.</p>
                 </div>
                 <Button className="w-full bg-white text-primary hover:bg-white/90 font-bold" onClick={handleManualSave}>
                    <Save className="w-4 h-4 mr-2" /> Save this Slip
                 </Button>
                 <Button variant="ghost" className="w-full text-white hover:bg-white/10" onClick={() => setStep('idle')}>
                    Discard & Re-upload
                 </Button>
              </div>
            </CardContent>
          </Card>
        </div>
      )}
    </div>
  );
}
