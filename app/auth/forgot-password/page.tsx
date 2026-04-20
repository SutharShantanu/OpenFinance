"use client"

import { useState } from "react"
import { useForm } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import * as z from "zod"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card"
import { authClient } from "@/lib/auth-client"
import { KeyRound, Mail, AlertCircle, ArrowLeft, CheckCircle2, Hash, Lock, Eye, EyeOff, Send } from "lucide-react"
import { Spinner } from "@/components/ui/spinner"
import { toast } from "sonner"
import { Input } from "@/components/ui/input"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import { Field, FieldLabel, FieldError } from "@/components/ui/field"
import { InputGroup, InputGroupText, InputGroupAction } from "@/components/ui/input-group"
import Link from "next/link"
import { useRouter } from "next/navigation"

const forgotPasswordSchema = z.object({
  email: z.string().email("Invalid email address"),
  otp: z.string().length(6, "OTP must be exactly 6 digits").optional(),
  password: z.string().min(8, "New password must be at least 8 characters").optional(),
})

type ForgotPasswordFormValues = z.infer<typeof forgotPasswordSchema>

export default function ForgotPasswordPage() {
  const router = useRouter()
  const [isLoading, setIsLoading] = useState(false)
  const [otpSent, setOtpSent] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [showPassword, setShowPassword] = useState(false)

  const form = useForm<ForgotPasswordFormValues>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: {
      email: "",
      otp: "",
      password: "",
    },
  })

  const onSendOtp = async (values: ForgotPasswordFormValues) => {
    setIsLoading(true);
    setError(null);
    
    toast.promise(
      authClient.emailOtp.sendVerificationOtp({
        email: values.email,
        type: "forget-password",
      }),
      {
        loading: 'Sending verification code...',
        success: (result) => {
          setIsLoading(false);
          if (result.error) {
            const msg = result.error.message || "Failed to send code";
            setError(msg);
            throw new Error(msg);
          }
          setOtpSent(true);
          return "Verification code sent! Check your inbox.";
        },
        error: (err) => {
          setIsLoading(false);
          const message = err.message || "Failed to send code";
          setError(message);
          return message;
        },
      }
    );
  };

  const onResetPassword = async (values: ForgotPasswordFormValues) => {
    if (!values.otp || !values.password) {
      setError("Code and new password are required");
      return;
    }
    
    setIsLoading(true);
    setError(null);

    toast.promise(
      authClient.emailOtp.resetPassword({
        email: values.email,
        otp: values.otp,
        password: values.password as string,
      }),
      {
        loading: 'Updating password...',
        success: (result) => {
          setIsLoading(false);
          if (result.error) {
            const msg = result.error.message || "Failed to reset password";
            setError(msg);
            throw new Error(msg);
          }
          setTimeout(() => router.push("/login"), 2000);
          return "Password reset successful! Redirecting...";
        },
        error: (err) => {
          setIsLoading(false);
          const message = err.message || "Failed to reset password";
          setError(message);
          return message;
        },
      }
    );
  };

  return (
    <div className="relative w-full max-w-md animate-in fade-in slide-in-from-bottom-8 duration-700">
      <div className="absolute -top-12 -left-12 w-48 h-48 bg-primary/20 rounded-full blur-3xl" />
      
      <Card className="relative w-full border-primary/20 bg-background/60 backdrop-blur-xl shadow-2xl shadow-primary/10 overflow-hidden">
        <CardHeader className="text-center space-y-2 pb-2">
          <div className="mx-auto bg-primary/10 w-16 h-16 rounded-full flex items-center justify-center text-primary mb-2">
             <KeyRound className="w-8 h-8" />
          </div>
          <CardTitle className="text-3xl font-black tracking-tight bg-linear-to-br from-foreground to-foreground/60 bg-clip-text text-transparent">
            {otpSent ? "Set New Password" : "Forgot Password?"}
          </CardTitle>
          <CardDescription>
            {otpSent 
              ? "Enter the code sent to your email and your new password."
              : "No worries, we&apos;ll send you a verification code."}
          </CardDescription>
        </CardHeader>
        
        <CardContent className="space-y-6 pt-4">
          {error && (
            <Alert variant="destructive" className="animate-in fade-in zoom-in duration-300">
              <AlertCircle className="h-4 w-4" />
              <AlertTitle>Reset Failed</AlertTitle>
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}

          <form 
            onSubmit={form.handleSubmit(otpSent ? onResetPassword : onSendOtp)} 
            className="space-y-4"
          >
            <Field>
              <FieldLabel htmlFor="email">Email Address</FieldLabel>
              <InputGroup>
                <InputGroupText>
                  <Mail className="h-4 w-4" />
                </InputGroupText>
                <Input 
                  {...form.register("email")} 
                  id="email" 
                  placeholder="name@example.com" 
                  className="pl-10 h-11"
                  disabled={otpSent}
                />
              </InputGroup>
              {form.formState.errors.email && <FieldError>{form.formState.errors.email.message}</FieldError>}
            </Field>

            {otpSent && (
              <div className="space-y-4 animate-in slide-in-from-top-4 duration-500">
                <Field>
                  <FieldLabel htmlFor="otp">Verification Code</FieldLabel>
                  <InputGroup>
                    <InputGroupText>
                      <Hash className="h-4 w-4" />
                    </InputGroupText>
                    <Input 
                      {...form.register("otp")} 
                      id="otp" 
                      placeholder="123456" 
                      className="pl-10 h-11 tracking-[0.5em] font-mono text-center" 
                      maxLength={6}
                    />
                  </InputGroup>
                  {form.formState.errors.otp && <FieldError>{form.formState.errors.otp.message}</FieldError>}
                </Field>

                <Field>
                  <FieldLabel htmlFor="password">New Password</FieldLabel>
                  <InputGroup>
                    <InputGroupText>
                      <Lock className="h-4 w-4" />
                    </InputGroupText>
                    <Input 
                      {...form.register("password")} 
                      id="password" 
                      type={showPassword ? "text" : "password"} 
                      placeholder="••••••••" 
                      className="pl-10 pr-10 h-11" 
                    />
                    <InputGroupAction
                      onClick={() => setShowPassword(!showPassword)}
                      tabIndex={-1}
                    >
                      {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </InputGroupAction>
                  </InputGroup>
                  {form.formState.errors.password && <FieldError>{form.formState.errors.password.message}</FieldError>}
                </Field>
              </div>
            )}

            <Button type="submit" className="w-full h-12 rounded-xl font-bold shadow-lg shadow-primary/20" disabled={isLoading}>
              {isLoading ? (
                <><Spinner className="mr-2" /> {otpSent ? "Resetting..." : "Sending..."}</>
              ) : (
                <>
                  {otpSent ? "Reset Password" : (
                    <span className="flex items-center gap-2">
                      <Send className="w-4 h-4" /> Send Code
                    </span>
                  )}
                </>
              )}
            </Button>

            {otpSent && (
              <button 
                type="button"
                onClick={() => setOtpSent(false)}
                className="w-full text-xs text-muted-foreground hover:text-primary transition-colors text-center"
              >
                Use a different email address
              </button>
            )}
          </form>
        </CardContent>
        
        <CardFooter className="justify-center border-t border-muted-foreground/10 py-6">
          <Link href="/login" className="flex items-center gap-2 text-sm font-medium text-muted-foreground hover:text-primary transition-colors">
            <ArrowLeft className="w-4 h-4" />
            Back to login
          </Link>
        </CardFooter>
      </Card>
    </div>
  )
}
