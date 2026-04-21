import { UserConfig, TaxResult } from "@/types";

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
export function calculateTenureEarnings(slips: any[], joiningDateStr?: string) {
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
  
  if (taxAnalysis.new.totalTax < taxAnalysis.old.totalTax) {
    const diff = taxAnalysis.old.totalTax - taxAnalysis.new.totalTax;
    
    // Suggest 80C
    if ((config.section80C || 0) < 150000) {
      const room = 150000 - (config.section80C || 0);
      suggestions.push({
        title: "Maximize Section 80C",
        description: `You have ₹${room.toLocaleString('en-IN')} room in 80C. Investing here could lower your Old Regime tax.`,
        potentialSaving: room * 0.312 // Approx 30% + cess
      });
    }
    
    // Suggest 80D
    if ((config.section80D || 0) < 25000) {
      const room = 25000 - (config.section80D || 0);
      suggestions.push({
        title: "Health Insurance (80D)",
        description: `Buying health insurance can save you tax and provide security.`,
        potentialSaving: room * 0.312
      });
    }

    // Suggest NPS 80CCD(1B)
    suggestions.push({
      title: "Add NPS Contribution",
      description: "Additional ₹50,000 in NPS (Section 80CCD(1B)) is exclusively for Old Regime.",
      potentialSaving: 50000 * 0.312
    });
  } else if (taxAnalysis.old.totalTax < taxAnalysis.new.totalTax) {
    // If old is already better, suggest optimizations for New or further Old
    suggestions.push({
      title: "Old Regime is Winning!",
      description: "Your current deductions make the Old Regime more efficient for you.",
      potentialSaving: 0
    });
  }

  return suggestions;
}
