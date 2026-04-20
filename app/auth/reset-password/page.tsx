"use client"

import { useState, Suspense } from "react"
import { useForm } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import * as z from "zod"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { authClient } from "@/lib/auth-client"
import { Lock, AlertCircle, Loader2, CheckCircle2 } from "lucide-react"
import { toast } from "sonner"
import { Input } from "@/components/ui/input"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import Link from "next/link"
import { useRouter, useSearchParams } from "next/navigation"
import { Field, FieldLabel, FieldError } from "@/components/ui/field"

const resetPasswordSchema = z.object({
  password: z.string().min(8, "Password must be at least 8 characters"),
  confirmPassword: z.string(),
}).refine((data) => data.password === data.confirmPassword, {
  message: "Passwords don't match",
  path: ["confirmPassword"],
})

type ResetPasswordFormValues = z.infer<typeof resetPasswordSchema>

function ResetPasswordContent() {
  const router = useRouter()
  const searchParams = useSearchParams()
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [isSuccess, setIsSuccess] = useState(false)

  const token = searchParams.get("token")

  const form = useForm<ResetPasswordFormValues>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: {
      password: "",
      confirmPassword: "",
    },
  })

  const onSubmit = async (values: ResetPasswordFormValues) => {
    if (!token) {
      setError("Invalid or expired reset token.")
      return
    }

    setIsLoading(true)
    setError(null)
    
    const { error } = await authClient.resetPassword({
      newPassword: values.password,
      token: token,
    })

    setIsLoading(false)

    if (error) {
      setError(error.message || "Failed to reset password")
      return
    }

    setIsSuccess(true)
    toast.success("Password reset successfully!")
    setTimeout(() => router.push("/login"), 3000)
  }

  if (isSuccess) {
    return (
      <div className="relative w-full max-w-md animate-in fade-in zoom-in duration-500">
        <Card className="border-primary/20 bg-background/60 backdrop-blur-xl shadow-2xl text-center p-8">
          <div className="mx-auto bg-green-500/10 w-20 h-20 rounded-full flex items-center justify-center text-green-500 mb-6">
             <CheckCircle2 className="w-12 h-12" />
          </div>
          <CardTitle className="text-3xl font-black mb-4">Success!</CardTitle>
          <CardDescription className="text-base mb-8">
            Your password has been reset. You will be redirected to the login page in a few seconds.
          </CardDescription>
          <Button asChild className="w-full h-11 rounded-xl">
            <Link href="/login">Login Now</Link>
          </Button>
        </Card>
      </div>
    )
  }

  if (!token) {
     return (
        <div className="relative w-full max-w-md">
            <Alert variant="destructive">
                <AlertCircle className="h-4 w-4" />
                <AlertTitle>Invalid Link</AlertTitle>
                <AlertDescription>
                    The reset link is missing or invalid. Please request a new one.
                    <Link href="/auth/forgot-password" title="Request new link" className="block mt-2 font-bold underline">
                        Forgot Password Page
                    </Link>
                </AlertDescription>
            </Alert>
        </div>
     )
  }

  return (
    <div className="relative w-full max-w-md">
      <Card className="relative w-full border-primary/20 bg-background/60 backdrop-blur-xl shadow-2xl shadow-primary/10 overflow-hidden">
        <CardHeader className="text-center space-y-2 pb-2">
          <div className="mx-auto bg-primary/10 w-16 h-16 rounded-full flex items-center justify-center text-primary mb-2">
             <Lock className="w-8 h-8" />
          </div>
          <CardTitle className="text-3xl font-black tracking-tight bg-linear-to-br from-foreground to-foreground/60 bg-clip-text text-transparent">
            New Password
          </CardTitle>
          <CardDescription>
            Set a strong password to secure your account.
          </CardDescription>
        </CardHeader>
        
        <CardContent className="space-y-6 pt-4">
          {error && (
            <Alert variant="destructive">
              <AlertCircle className="h-4 w-4" />
              <AlertTitle>Reset Failed</AlertTitle>
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}

          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-4">
            <Field>
              <FieldLabel htmlFor="password">New Password</FieldLabel>
              <div className="relative">
                <Lock className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                <Input {...form.register("password")} id="password" type="password" placeholder="••••••••" className="pl-10 h-11" />
              </div>
              {form.formState.errors.password && <FieldError>{form.formState.errors.password.message}</FieldError>}
            </Field>

            <Field>
              <FieldLabel htmlFor="confirmPassword">Confirm Password</FieldLabel>
              <div className="relative">
                <Lock className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                <Input {...form.register("confirmPassword")} id="confirmPassword" type="password" placeholder="••••••••" className="pl-10 h-11" />
              </div>
              {form.formState.errors.confirmPassword && <FieldError>{form.formState.errors.confirmPassword.message}</FieldError>}
            </Field>

            <Button type="submit" className="w-full h-12 rounded-xl font-bold shadow-lg shadow-primary/20" disabled={isLoading}>
              {isLoading ? (
                <><Loader2 className="mr-2 h-4 w-4 animate-spin" /> Resetting...</>
              ) : (
                "Update Password"
              )}
            </Button>
          </form>
        </CardContent>
      </Card>
    </div>
  )
}

export default function ResetPasswordPage() {
  return (
    <Suspense fallback={
      <div className="flex items-center justify-center min-h-[400px]">
        <Loader2 className="h-8 w-8 animate-spin text-primary" />
      </div>
    }>
      <ResetPasswordContent />
    </Suspense>
  )
}
