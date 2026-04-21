export interface SalarySlip {
  id: string;
  month: string; // YYYY-MM
  source: 'ocr' | 'manual';
  
  // Earnings
  basicPay: number;
  hra: number;
  conveyanceAllowance: number;
  telephoneAllowance: number;
  medicalAllowance: number;
  specialAllowance: number;
  otherEarnings: number;
  totalEarnings: number;
  
  // Deductions
  tds: number;
  providentFund: number;
  professionalTax: number;
  otherDeductions: number;
  totalDeductions: number;
  
  // Totals
  netPayable: number;
  variablePay: number;
  variablePayNote?: string;
  financialYear: string; // e.g., "2024-25"
  createdAt: number;
}

export interface UserConfig {
  name: string;
  annualCTC: number;
  taxRegime: 'new' | 'old';
  
  // Old Regime Deductions
  section80C: number;      // Max 1.5L
  section80D: number;      // Medical Insurance
  section80CCD2: number;   // NPS Employer contribution
  homeLoanInterest: number; // Sec 24(b), Max 2L
  
  // HRA Exemption Info
  hraReceived: number;     // Monthly
  rentPaid: number;        // Monthly
  metroCity: boolean;      // 50% vs 40%
  
  pfContributionPercent: number; // e.g., 12
  currency: string;        // Default 'INR'
  financialYear: string;   // e.g., "2024-25" or "2025-26"
  joiningDate?: string;     // YYYY-MM-DD
}

export interface TaxResult {
  regime: 'new' | 'old';
  grossAnnual: number;
  standardDeduction: number;
  totalDeductions: number;
  hraExemption: number;
  taxableIncome: number;
  taxBeforeCess: number;
  rebate87A: number;
  cess: number;
  totalTax: number;
  monthlyTax: number;
  effectiveRate: number;
}

export interface VariablePayment {
  id: string;
  quarter: 'Q1' | 'Q2' | 'Q3' | 'Q4'; // FY Quarters: Q1 (Apr-Jun), etc.
  financialYear: string;           // e.g. "2025-26"
  amount: number;
  expectedDate: string;            // YYYY-MM-DD
  actualDate?: string;             // YYYY-MM-DD
  status: 'pending' | 'received' | 'delayed';
  note?: string;
  createdAt: number;
}

