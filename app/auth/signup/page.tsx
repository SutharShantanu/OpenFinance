"use client"

import { useState } from "react"
import { useForm } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import * as z from "zod"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card"
import { authClient } from "@/lib/auth-client"
import { UserPlus, Mail, Lock, User, AlertCircle, Eye, EyeOff } from "lucide-react"
import { Spinner } from "@/components/ui/spinner"
import { toast } from "sonner"
import { Input } from "@/components/ui/input"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import Link from "next/link"
import { useRouter } from "next/navigation"
import { Field, FieldLabel, FieldError } from "@/components/ui/field"
import { InputGroup, InputGroupText, InputGroupAction } from "@/components/ui/input-group"

const signupSchema = z.object({
  name: z.string().min(2, "Name must be at least 2 characters"),
  email: z.string().email("Invalid email address"),
  password: z.string().min(8, "Password must be at least 8 characters"),
  confirmPassword: z.string()
}).refine((data) => data.password === data.confirmPassword, {
  message: "Passwords don't match",
  path: ["confirmPassword"],
})

type SignupFormValues = z.infer<typeof signupSchema>

export default function SignupPage() {
  const router = useRouter()
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [showPassword, setShowPassword] = useState(false)

  const form = useForm<SignupFormValues>({
    resolver: zodResolver(signupSchema),
    defaultValues: {
      name: "",
      email: "",
      password: "",
      confirmPassword: "",
    },
  })

  const onSubmit = async (values: SignupFormValues) => {
    setIsLoading(true);
    setError(null);
    
    toast.promise(
      authClient.signUp.email({
        email: values.email,
        password: values.password,
        name: values.name,
      }),
      {
        loading: 'Creating your account...',
        success: (result) => {
          setIsLoading(false);
          if (result.error) {
            setError(result.error.message || "Failed to create account");
            throw new Error(result.error.message);
          }
          router.push("/");
          return "Account created! Welcome to Salary Tracker.";
        },
        error: (err) => {
          setIsLoading(false);
          const message = err.message || "Failed to create account";
          setError(message);
          return message;
        },
      }
    );
  };

  return (
    <div className="relative w-full max-w-lg">
      <div className="absolute -top-24 -right-24 w-64 h-64 bg-primary/20 rounded-full blur-3xl animate-pulse" />
      <div className="absolute -bottom-24 -left-24 w-64 h-64 bg-primary/10 rounded-full blur-3xl animate-pulse delay-700" />
      
      <Card className="relative w-full border-primary/20 bg-background/60 backdrop-blur-xl shadow-2xl shadow-primary/10 overflow-hidden">
        <CardHeader className="text-center space-y-2 pb-2">
          <div className="mx-auto bg-primary/10 w-16 h-16 rounded-full flex items-center justify-center text-primary mb-2">
             <UserPlus className="w-8 h-8" />
          </div>
          <CardTitle className="text-3xl font-black tracking-tight bg-linear-to-br from-foreground to-foreground/60 bg-clip-text text-transparent">
            Create Account
          </CardTitle>
          <CardDescription>
            Join Salary Tracker to manage your finances
          </CardDescription>
        </CardHeader>
        
        <CardContent className="space-y-6 pt-4">
          {error && (
            <Alert variant="destructive">
              <AlertCircle className="h-4 w-4" />
              <AlertTitle>Signup Failed</AlertTitle>
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}

          <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-4">
            <Field>
              <FieldLabel htmlFor="name">Full Name</FieldLabel>
              <InputGroup>
                <InputGroupText>
                  <User className="h-4 w-4" />
                </InputGroupText>
                <Input {...form.register("name")} id="name" placeholder="John Doe" className="pl-10 h-11" />
              </InputGroup>
              {form.formState.errors.name && <FieldError>{form.formState.errors.name.message}</FieldError>}
            </Field>

            <Field>
              <FieldLabel htmlFor="email">Email Address</FieldLabel>
              <InputGroup>
                <InputGroupText>
                  <Mail className="h-4 w-4" />
                </InputGroupText>
                <Input {...form.register("email")} id="email" placeholder="name@example.com" className="pl-10 h-11" />
              </InputGroup>
              {form.formState.errors.email && <FieldError>{form.formState.errors.email.message}</FieldError>}
            </Field>
            
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <Field>
                <FieldLabel htmlFor="password">Password</FieldLabel>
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

              <Field>
                <FieldLabel htmlFor="confirmPassword">Confirm</FieldLabel>
                <InputGroup>
                  <InputGroupText>
                    <Lock className="h-4 w-4" />
                  </InputGroupText>
                  <Input 
                    {...form.register("confirmPassword")} 
                    id="confirmPassword" 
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
                {form.formState.errors.confirmPassword && <FieldError>{form.formState.errors.confirmPassword.message}</FieldError>}
              </Field>
            </div>

            <Button type="submit" className="w-full h-12 rounded-xl font-bold shadow-lg shadow-primary/20" disabled={isLoading}>
              {isLoading ? (
                <><Spinner className="mr-2" /> Creating account...</>
              ) : (
                "Create Account"
              )}
            </Button>
          </form>
        </CardContent>
        
        <CardFooter className="bg-primary/5 py-4 flex flex-col gap-2">
          <p className="text-sm text-muted-foreground">
            Already have an account?{" "}
            <Link href="/login" className="text-primary font-bold hover:underline">
              Sign in
            </Link>
          </p>
        </CardFooter>
      </Card>
    </div>
  )
}
