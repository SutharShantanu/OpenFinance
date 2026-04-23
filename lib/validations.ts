import { z } from "zod";

export const settingsSchema = z.object({
  name: z.string().min(2, "Name must be at least 2 characters."),
  annualCTC: z.number().min(0, "CTC must be a positive number."),
  taxRegime: z.enum(["new", "old"]),
  section80C: z.number().min(0).max(150000, "Section 80C is capped at ₹1,50,000."),
  section80D: z.number().min(0),
  section80CCD2: z.number().min(0),
  homeLoanInterest: z.number().min(0).max(200000, "Home loan interest (Sec 24b) is capped at ₹2,00,000."),
  hraReceived: z.number().min(0),
  rentPaid: z.number().min(0),
  metroCity: z.boolean(),
  pfContributionPercent: z.number().min(0).max(100),
  currency: z.string().default("INR"),
  financialYear: z.enum(["2024-25", "2025-26"]),
  joiningDate: z.string().optional(),
});

export type SettingsFormValues = z.infer<typeof settingsSchema>;

export const variablePaymentSchema = z.object({
  quarter: z.enum(["Q1", "Q2", "Q3", "Q4"]),
  financialYear: z.string(),
  amount: z.number().min(1, "Amount must be greater than 0."),
  expectedDate: z.date({
    error: "Expected payout date is required.",
  }),
  actualDate: z.date().optional(),
  note: z.string().optional(),
});

export type VariablePaymentFormValues = z.infer<typeof variablePaymentSchema>;

export const manualEntrySchema = z.object({
  selectedMonth: z.string().min(1, "Month is required."),
  financialYear: z.string().min(1, "Financial Year is required."),
  variablePay: z.number().min(0),
  variablePayNote: z.string().optional(),
  manualGross: z.number().min(0).optional(),
});

export type ManualEntryFormValues = z.infer<typeof manualEntrySchema>;

export const slipSchema = z.object({
  month: z.string().min(1, "Month is required."),
  financialYear: z.string().min(1, "Financial Year is required."),
  basicPay: z.number().min(0),
  hra: z.number().min(0),
  conveyanceAllowance: z.number().min(0),
  telephoneAllowance: z.number().min(0),
  medicalAllowance: z.number().min(0),
  specialAllowance: z.number().min(0),
  otherEarnings: z.number().min(0),
  tds: z.number().min(0),
  providentFund: z.number().min(0),
  professionalTax: z.number().min(0),
  otherDeductions: z.number().min(0),
});

export type SlipFormValues = z.infer<typeof slipSchema>;
