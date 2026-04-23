import { SalarySlip } from "@/types";

export interface YoYSummary {
  financialYear: string;
  avgNetPay: number;
  totalGross: number;
  totalVariablePay: number;
  totalTDS: number;
  slipCount: number;
  growthPercent?: number; // vs previous FY
}

/**
 * Groups raw slips by financialYear
 */
export function groupSlipsByFY(slips: SalarySlip[]): Record<string, SalarySlip[]> {
  return slips.reduce((acc, slip) => {
    if (!acc[slip.financialYear]) {
      acc[slip.financialYear] = [];
    }
    acc[slip.financialYear].push(slip);
    return acc;
  }, {} as Record<string, SalarySlip[]>);
}

/**
 * Computes YoY summary array sorted from oldest to newest financial year
 */
export function computeYoYSummary(slips: SalarySlip[]): YoYSummary[] {
  const grouped = groupSlipsByFY(slips);
  
  // Sort FYs chronologically (e.g., "2023-24", "2024-25", "2025-26")
  const sortedFYs = Object.keys(grouped).sort((a, b) => {
    const yearA = parseInt(a.split('-')[0], 10);
    const yearB = parseInt(b.split('-')[0], 10);
    return yearA - yearB;
  });

  const summaries: YoYSummary[] = sortedFYs.map((fy, index) => {
    const fySlips = grouped[fy];
    const slipCount = fySlips.length;

    const totalGross = fySlips.reduce((sum, s) => sum + (s.totalEarnings || 0), 0);
    const totalVariablePay = fySlips.reduce((sum, s) => sum + (s.variablePay || 0), 0);
    const totalTDS = fySlips.reduce((sum, s) => sum + (s.tds || 0), 0);
    const totalNetPay = fySlips.reduce((sum, s) => sum + (s.netPayable || 0), 0);

    const avgNetPay = slipCount > 0 ? (totalNetPay + totalVariablePay) / slipCount : 0;

    let growthPercent: number | undefined = undefined;
    
    if (index > 0) {
      const prevFY = sortedFYs[index - 1];
      const prevFYSlips = grouped[prevFY];
      const prevSlipCount = prevFYSlips.length;
      
      const prevTotalNetPay = prevFYSlips.reduce((sum, s) => sum + (s.netPayable || 0), 0);
      const prevTotalVariablePay = prevFYSlips.reduce((sum, s) => sum + (s.variablePay || 0), 0);
      const prevAvgNetPay = prevSlipCount > 0 ? (prevTotalNetPay + prevTotalVariablePay) / prevSlipCount : 0;

      if (prevAvgNetPay > 0) {
        growthPercent = ((avgNetPay - prevAvgNetPay) / prevAvgNetPay) * 100;
      }
    }

    return {
      financialYear: fy,
      avgNetPay,
      totalGross,
      totalVariablePay,
      totalTDS,
      slipCount,
      growthPercent,
    };
  });

  return summaries;
}
