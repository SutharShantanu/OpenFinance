"use client"

import { useState } from "react"
import { useForm } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import * as z from "zod"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card"
import { authClient } from "@/lib/auth-client"
import { ShieldCheck, Fingerprint, AlertCircle, Loader2 } from "lucide-react"
import { toast } from "sonner"
import { Input } from "@/components/ui/input"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import { useRouter } from "next/navigation"
import { Field, FieldLabel, FieldError } from "@/components/ui/field"

const mfaSchema = z.object({
  code: z.string().length(6, "Code must be exactly 6 digits").regex(/^\d+$/, "Code must contain only numbers"),
})

type MFAFormValues = z.infer<typeof mfaSchema>

export default function MFAPage() {
  const router = useRouter()
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const form = useForm<MFAFormValues>({
    resolver: zodResolver(mfaSchema),
    defaultValues: {
      code: "",
    },
  })

  const onSubmit = async (values: MFAFormValues) => {
    setIsLoading(true)
    setError(null)
    
    const { data, error } = await authClient.twoFactor.verifyOtp({
      code: values.code,
    })

    setIsLoading(false)

    if (error) {
      setError(error.message || "Invalid verification code")
      return
    }

    toast.success("Identity verified!")
    router.push("/")
  }

  return (
    <div className="relative w-full max-w-md">
      <div className="absolute -top-12 -left-12 w-48 h-48 bg-primary/20 rounded-full blur-3xl animate-pulse" />
      
      <Card className="relative w-full border-primary/20 bg-background/60 backdrop-blur-xl shadow-2xl shadow-primary/10 overflow-hidden">
        <CardHeader className="text-center space-y-2 pb-2">
          <div className="mx-auto bg-primary/10 w-16 h-16 rounded-full flex items-center justify-center text-primary mb-2">
             <ShieldCheck className="w-8 h-8" />
          </div>
          <CardTitle className="text-3xl font-black tracking-tight bg-linear-to-br from-foreground to-foreground/60 bg-clip-text text-transparent">
            Verify Identity
          </CardTitle>
          <CardDescription>
            Enter the 6-digit code from your authenticator app
          </CardDescription>
        </CardHeader>
        
        <CardContent className="space-y-6 pt-4 text-center">
          {error && (
            <Alert variant="destructive" className="text-left">
              <AlertCircle className="h-4 w-4" />
              <AlertTitle>Verification Denied</AlertTitle>
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}

          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-6">
            <Field>
              <div className="flex flex-col items-center gap-2">
                <FieldLabel htmlFor="code" className="sr-only">Verification Code</FieldLabel>
                <div className="relative flex justify-center">
                  <Fingerprint className="absolute left-1/2 -translate-x-24 top-3 h-5 w-5 text-muted-foreground opacity-50" />
                  <Input 
                    {...form.register("code")} 
                    id="code" 
                    className="h-14 text-3xl font-black tracking-[1em] text-center pl-[1em] border-2 focus-visible:ring-primary/20 focus-visible:border-primary/50" 
                    maxLength={6}
                    autoFocus
                    placeholder="000000"
                  />
                </div>
                {form.formState.errors.code && <FieldError>{form.formState.errors.code.message}</FieldError>}
              </div>
            </Field>

            <Button type="submit" className="w-full h-12 rounded-xl font-bold shadow-lg shadow-primary/20" disabled={isLoading}>
              {isLoading ? (
                <><Loader2 className="mr-2 h-4 w-4 animate-spin" /> Verifying...</>
              ) : (
                "Confirm Access"
              )}
            </Button>
          </form>
        </CardContent>
        
        <CardFooter className="bg-primary/5 py-6 text-center justify-center">
           <p className="text-xs text-muted-foreground max-w-[200px]">
              If you lost access to your device, please contact support or use a backup code.
           </p>
        </CardFooter>
      </Card>
    </div>
  )
}
