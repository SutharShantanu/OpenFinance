import { UserConfig, TaxResult, SalarySlip } from "@/types";

interface Slab {
  limit: number;
  rate: number;
}

const NEW_REGIME_SLABS: Record<string, Slab[]> = {
  "2024-25": [
    { limit: 300000, rate: 0 },
    { limit: 700000, rate: 0.05 },
    { limit: 1000000, rate: 0.10 },
    { limit: 1200000, rate: 0.15 },
    { limit: 1500000, rate: 0.20 },
    { limit: Infinity, rate: 0.30 },
  ],
  "2025-26": [
    { limit: 400000, rate: 0 },
    { limit: 800000, rate: 0.05 },
    { limit: 1200000, rate: 0.10 },
    { limit: 1600000, rate: 0.15 },
    { limit: 2000000, rate: 0.20 },
    { limit: 2400000, rate: 0.25 },
    { limit: Infinity, rate: 0.30 },
  ],
};

const STANDARD_DEDUCTION = 75000;
const REBATE_THRESHOLD: Record<string, number> = {
  "2024-25": 700000,
  "2025-26": 1200000,
};

export function calcNewRegime(gross: number, npsEmployerContrib: number = 0, year: string = "2025-26"): TaxResult {
  const taxableIncome = Math.max(0, gross - STANDARD_DEDUCTION - npsEmployerContrib);
  
  let tax = 0;
  const slabs = NEW_REGIME_SLABS[year] || NEW_REGIME_SLABS["2025-26"];

  let previousLimit = 0;
  for (const slab of slabs) {
    if (taxableIncome > previousLimit) {
      const taxableInSlab = Math.min(taxableIncome, slab.limit) - previousLimit;
      tax += taxableInSlab * slab.rate;
      previousLimit = slab.limit;
    } else {
      break;
    }
  }

  let rebate87A = 0;
  const threshold = REBATE_THRESHOLD[year] || REBATE_THRESHOLD["2025-26"];
  if (taxableIncome <= threshold) {
    rebate87A = tax; // Full rebate in New Regime up to threshold
  }

  const taxAfterRebate = Math.max(0, tax - rebate87A);
  const cess = taxAfterRebate * 0.04;
  const totalTax = taxAfterRebate + cess;

  return {
    regime: 'new',
    grossAnnual: gross,
    standardDeduction: STANDARD_DEDUCTION,
    totalDeductions: npsEmployerContrib,
    hraExemption: 0,
    taxableIncome,
    taxBeforeCess: tax,
    rebate87A,
    cess,
    totalTax,
    monthlyTax: totalTax / 12,
    effectiveRate: gross > 0 ? (totalTax / gross) * 100 : 0
  };
}

export function calcOldRegime(gross: number, config: UserConfig, basicAnnual: number): TaxResult {
  const standardDeduction = 50000;
  
  // HRA Exemption
  const rentAnnual = (config.rentPaid || 0) * 12;
  const hraReceivedAnnual = (config.hraReceived || 0) * 12;
  const basic10Percent = basicAnnual * 0.10;
  const basicLimit = config.metroCity ? basicAnnual * 0.50 : basicAnnual * 0.40;
  
  const hraExemption = Math.max(0, Math.min(
    hraReceivedAnnual,
    rentAnnual - basic10Percent,
    basicLimit
  ));

  const deductions = 
    Math.min(config.section80C || 0, 150000) +
    (config.section80D || 0) +
    (config.section80CCD2 || 0) +
    Math.min(config.homeLoanInterest || 0, 200000);

  const taxableIncome = Math.max(0, gross - standardDeduction - hraExemption - deductions);

  let tax = 0;
  if (taxableIncome <= 250000) {
    tax = 0;
  } else if (taxableIncome <= 500000) {
    tax = (taxableIncome - 250000) * 0.05;
  } else if (taxableIncome <= 1000000) {
    tax = 12500 + (taxableIncome - 500000) * 0.20;
  } else {
    tax = 12500 + 100000 + (taxableIncome - 1000000) * 0.30;
  }

  let rebate87A = 0;
  if (taxableIncome <= 500000) {
    rebate87A = Math.min(tax, 12500);
  }

  const taxAfterRebate = Math.max(0, tax - rebate87A);
  const cess = taxAfterRebate * 0.04;
  const totalTax = taxAfterRebate + cess;

  return {
    regime: 'old',
    grossAnnual: gross,
    standardDeduction,
    totalDeductions: deductions,
    hraExemption,
    taxableIncome,
    taxBeforeCess: tax,
    rebate87A,
    cess,
    totalTax,
    monthlyTax: totalTax / 12,
    effectiveRate: gross > 0 ? (totalTax / gross) * 100 : 0
  };
}

export function calcTax(gross: number, config: UserConfig, basicAnnual: number): TaxResult {
  return config.taxRegime === 'new' 
    ? calcNewRegime(gross, config.section80CCD2, config.financialYear) 
    : calcOldRegime(gross, config, basicAnnual);
}

export function calcBothRegimes(gross: number, config: UserConfig, basicAnnual: number) {
  return {
    new: calcNewRegime(gross, config.section80CCD2, config.financialYear),
    old: calcOldRegime(gross, config, basicAnnual)
  };
}

/**
 * Calculates earnings since the joining date for a given set of salary slips.
 */
export function calculateTenureEarnings(slips: SalarySlip[], joiningDateStr?: string) {
  if (!joiningDateStr) return 0;
  
  const joiningDate = new Date(joiningDateStr);
  return slips.reduce((total, slip) => {
    // Assuming slip.month is "YYYY-MM"
    const [year, month] = slip.month.split('-').map(Number);
    const slipDate = new Date(year, month - 1, 1);
    
    // If the slip is from a month after or equal to the joining month
    if (slipDate >= new Date(joiningDate.getFullYear(), joiningDate.getMonth(), 1)) {
      // If it's the exact same month, we might need to be more precise, 
      // but usually salary is credited at the end of the month.
      return total + (slip.totalEarnings || 0) + (slip.variablePay || 0);
    }
    return total;
  }, 0);
}
export function getTaxSavingsSuggestions(config: UserConfig, taxAnalysis: { new: TaxResult, old: TaxResult }) {
  const suggestions: { title: string, description: string, potentialSaving: number }[] = [];
  
  // 1. Suggest regime switch if beneficial
  const newTax = taxAnalysis.new.totalTax;
  const oldTax = taxAnalysis.old.totalTax;
  
  if (config.taxRegime === 'old' && newTax < oldTax) {
    suggestions.push({
      title: "Switch to New Regime",
      description: `Based on your declarations, the New Regime could save you more money without any investments.`,
      potentialSaving: oldTax - newTax
    });
  } else if (config.taxRegime === 'new' && oldTax < newTax) {
    suggestions.push({
      title: "Switch to Old Regime",
      description: `If you maximize your 80C and HRA deductions, the Old Regime might be better for you.`,
      potentialSaving: newTax - oldTax
    });
  }

  // 2. 80C Investment
  if (config.taxRegime === 'old' && (config.section80C || 0) < 150000) {
    const remaining80C = 150000 - (config.section80C || 0);
    const potentialSaving = Math.min(remaining80C, 150000) * 0.20; // 20% slab assumption
    if (potentialSaving > 0) {
      suggestions.push({
        title: "Maximize Section 80C",
        description: `You have ₹${remaining80C.toLocaleString()} left in your 80C limit. Consider ELSS or PPF.`,
        potentialSaving
      });
    }
  }

  // 3. 80D Health Insurance
  if (config.taxRegime === 'old' && (config.section80D || 0) < 25000) {
    suggestions.push({
      title: "Health Insurance (80D)",
      description: "Premiums for health insurance for self/family are deductible up to ₹25,000.",
      potentialSaving: (25000 - (config.section80D || 0)) * 0.20
    });
  }

  // 4. NPS (80CCD(1B))
  if (config.taxRegime === 'old' && (config.section80CCD2 || 0) === 0) {
    suggestions.push({
      title: "Invest in NPS",
      description: "Additional ₹50,000 deduction available for NPS contributions under 80CCD(1B).",
      potentialSaving: 50000 * 0.20
    });
  }

  return suggestions;
}

export function calculateTaxHealthScore(config: UserConfig, taxAnalysis: { new: TaxResult, old: TaxResult }) {
  let score = 0;
  
  // 1. Deduction Utilization (Max 50)
  // Max 80C is 1.5L
  const c80Utilization = Math.min((config.section80C || 0) / 150000, 1) * 25;
  // Max 80D is usually around 25000
  const d80Utilization = Math.min((config.section80D || 0) / 25000, 1) * 15;
  // NPS is a good addition
  const npsUtilization = (config.section80CCD2 || 0) > 0 ? 10 : 0;
  score += c80Utilization + d80Utilization + npsUtilization;
  
  // 2. Regime Efficiency (Max 30)
  const chosenRegime = config.taxRegime === 'new' ? taxAnalysis.new : taxAnalysis.old;
  const effectiveRate = chosenRegime.effectiveRate;
  if (effectiveRate < 5) score += 30;
  else if (effectiveRate < 10) score += 25;
  else if (effectiveRate < 15) score += 20;
  else if (effectiveRate < 20) score += 15;
  else if (effectiveRate < 25) score += 10;
  else if (effectiveRate < 30) score += 5;
  
  // 3. Regime Optimization (Max 20)
  const bestTax = Math.min(taxAnalysis.new.totalTax, taxAnalysis.old.totalTax);
  const currentTax = chosenRegime.totalTax;
  const diff = currentTax - bestTax;
  if (diff === 0) score += 20;
  else if (diff < 10000) score += 15;
  else if (diff < 50000) score += 10;
  
  return Math.round(score);
}
