import { UserConfig, TaxResult } from "@/types";

export function calcNewRegime(gross: number, npsEmployerContrib: number = 0): TaxResult {
  const standardDeduction = 75000;
  const taxableIncome = Math.max(0, gross - standardDeduction - npsEmployerContrib);

  let tax = 0;
  const slabs = [
    { limit: 400000, rate: 0 },
    { limit: 800000, rate: 0.05 },
    { limit: 1200000, rate: 0.10 },
    { limit: 1600000, rate: 0.15 },
    { limit: 2000000, rate: 0.20 },
    { limit: 2400000, rate: 0.25 },
    { limit: Infinity, rate: 0.30 },
  ];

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
  if (taxableIncome <= 1200000) {
    rebate87A = Math.min(tax, 60000);
  }

  const taxAfterRebate = Math.max(0, tax - rebate87A);
  const cess = taxAfterRebate * 0.04;
  const totalTax = taxAfterRebate + cess;

  return {
    regime: 'new',
    grossAnnual: gross,
    standardDeduction,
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
  const rentAnnual = config.rentPaid * 12;
  const hraReceivedAnnual = config.hraReceived * 12;
  const basic10Percent = basicAnnual * 0.10;
  const basicLimit = config.metroCity ? basicAnnual * 0.50 : basicAnnual * 0.40;
  
  const hraExemption = Math.max(0, Math.min(
    hraReceivedAnnual,
    rentAnnual - basic10Percent,
    basicLimit
  ));

  const deductions = 
    Math.min(config.section80C, 150000) +
    config.section80D +
    config.section80CCD2 +
    Math.min(config.homeLoanInterest, 200000);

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
    ? calcNewRegime(gross, config.section80CCD2) 
    : calcOldRegime(gross, config, basicAnnual);
}

export function calcBothRegimes(gross: number, config: UserConfig, basicAnnual: number) {
  return {
    new: calcNewRegime(gross, config.section80CCD2),
    old: calcOldRegime(gross, config, basicAnnual)
  };
}
