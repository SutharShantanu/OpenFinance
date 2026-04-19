"use client"

import { useState } from "react"
import { useForm } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import * as z from "zod"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card"
import { authClient } from "@/lib/auth-client"
import { LogIn, Mail, Lock, AlertCircle, Eye, EyeOff } from "lucide-react"
import { Spinner } from "@/components/ui/spinner"
import { toast } from "sonner"
import { Field, FieldLabel, FieldError } from "@/components/ui/field"
import { Input } from "@/components/ui/input"
import { InputGroup, InputGroupText, InputGroupAction } from "@/components/ui/input-group"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import Link from "next/link"
import { useRouter } from "next/navigation"

const loginSchema = z.object({
  email: z.string().email("Invalid email address"),
  password: z.string().min(8, "Password must be at least 8 characters"),
})

type LoginFormValues = z.infer<typeof loginSchema>

export default function LoginPage() {
  const router = useRouter()
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [showPassword, setShowPassword] = useState(false)

  const form = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: "",
      password: "",
    },
  })

  const onSubmit = async (values: LoginFormValues) => {
    setIsLoading(true);
    setError(null);
    
    toast.promise(
      authClient.signIn.email({
        email: values.email,
        password: values.password,
      }),
      {
        loading: 'Signing you in...',
        success: (result) => {
          setIsLoading(false);
          if (result.error) {
            const msg = result.error.message || "Invalid email or password";
            setError(msg);
            throw new Error(msg);
          }
          router.push("/");
          return 'Signed in successfully!';
        },
        error: (err) => {
          setIsLoading(false);
          const message = err.message || "Invalid email or password";
          setError(message);
          return message;
        },
      }
    );
  };

  const handleGoogleSignIn = async () => {
    toast.promise(
      authClient.signIn.social({
        provider: "google",
        callbackURL: "/",
      }),
      {
        loading: 'Connecting to Google...',
        success: (result) => {
          if (result?.error) {
            throw new Error(result.error.message || "Google authentication failed");
          }
          return 'Redirecting to Google...';
        },
        error: (err) => {
          return err.message || "Failed to sign in with Google.";
        },
      }
    );
  };

  return (
    <div className="relative w-full max-w-md animate-in fade-in slide-in-from-bottom-8 duration-700">
      <div className="absolute -top-24 -left-24 w-64 h-64 bg-primary/20 rounded-full blur-3xl animate-pulse" />
      <div className="absolute -bottom-24 -right-24 w-64 h-64 bg-primary/10 rounded-full blur-3xl animate-pulse delay-700" />
      
      <Card className="relative w-full border-primary/20 bg-background/60 backdrop-blur-xl shadow-2xl shadow-primary/10 overflow-hidden">
        <CardHeader className="text-center space-y-2 pb-6">
          <div className="mx-auto bg-primary/10 w-16 h-16 rounded-full flex items-center justify-center text-primary mb-2">
             <LogIn className="w-8 h-8" />
          </div>
          <CardTitle className="text-3xl font-black tracking-tight bg-linear-to-br from-foreground to-foreground/60 bg-clip-text text-transparent">
            Welcome Back
          </CardTitle>
          <CardDescription>
            Securely access your Salary Tracker dashboard
          </CardDescription>
        </CardHeader>
        
        <CardContent className="space-y-6">
          {error && (
            <Alert variant="destructive" className="animate-in fade-in zoom-in duration-300 mb-4">
              <AlertCircle className="h-4 w-4" />
              <AlertTitle>Authentication Failed</AlertTitle>
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}

          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-4">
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
                   autoComplete="email"
                />
              </InputGroup>
              {form.formState.errors.email && (
                <FieldError>{form.formState.errors.email.message}</FieldError>
              )}
            </Field>
            
            <Field>
              <div className="flex items-center justify-between">
                <FieldLabel htmlFor="password">Password</FieldLabel>
                <Link
                  href="/auth/forgot-password"
                  className="text-xs font-semibold text-primary hover:underline hover:opacity-80 transition-all"
                >
                  Forgot Password?
                </Link>
              </div>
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
                  autoComplete="current-password"
                />
                <InputGroupAction
                  onClick={() => setShowPassword(!showPassword)}
                  tabIndex={-1}
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </InputGroupAction>
              </InputGroup>
              {form.formState.errors.password && (
                <FieldError>{form.formState.errors.password.message}</FieldError>
              )}
            </Field>

            <Button type="submit" className="w-full h-12 rounded-xl font-bold shadow-lg shadow-primary/20" disabled={isLoading}>
              {isLoading ? (
                <><Spinner className="mr-2" /> Signing in...</>
              ) : (
                "Secure Login"
              )}
            </Button>
          </form>

          <div className="relative">
            <div className="absolute inset-0 flex items-center">
              <span className="w-full border-t border-muted-foreground/20" />
            </div>
            <div className="relative flex justify-center text-xs uppercase">
              <span className="bg-background/0 px-2 text-muted-foreground backdrop-blur-sm">
                Social Connect
              </span>
            </div>
          </div>

          <Button 
            variant="outline" 
            onClick={handleGoogleSignIn}
            className="w-full h-11 rounded-xl font-semibold gap-3 border-primary/20 hover:bg-primary/5 transition-all"
          >
            <svg className="w-5 h-5" viewBox="0 0 24 24">
              <path fill="#4285F4" d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" />
              <path fill="#34A853" d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" />
              <path fill="#FBBC05" d="M5.84 14.1c-.22-.66-.35-1.36-.35-2.1s.13-1.44.35-2.1V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l3.66-2.84z" />
              <path fill="#EA4335" d="M12 5.38c1.62 0 3.06.56 4.21 1.66l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z" />
            </svg>
            Continue with Google
          </Button>
        </CardContent>
      </Card>
    </div>
  )
}
