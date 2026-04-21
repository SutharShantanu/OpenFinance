import { SalarySlip } from "@/types";
import { formatCurrency, formatMonth, generateId } from "./utils";

export { formatCurrency, formatMonth, generateId };

const monthMap: Record<string, string> = {
  jan: '01', feb: '02', mar: '03', apr: '04', may: '05', jun: '06',
  jul: '07', aug: '08', sep: '09', oct: '10', nov: '11', dec: '12'
};

export const parseOCRText = (text: string): Partial<SalarySlip> => {
  const clean = (val: string) => parseFloat(val.replace(/,/g, '')) || 0;
  
  const extract = (regex: RegExp) => {
    const match = text.match(regex);
    return match ? clean(match[1]) : 0;
  };

  const slip: Partial<SalarySlip> = {
    basicPay: extract(/basic\s*pay[\s:₹]+([0-9,]+)/i),
    hra: extract(/hra[\s:₹]+([0-9,]+)/i),
    conveyanceAllowance: extract(/conveyance\s*(?:allowance|allow)?[\s:₹]+([0-9,]+)/i),
    telephoneAllowance: extract(/telephone\s*(?:allowance|allow)?[\s:₹]+([0-9,]+)/i),
    medicalAllowance: extract(/medical(?:\s*allowance|allow)?[\s:₹]+([0-9,]+)/i),
    specialAllowance: extract(/special\s*(?:allowance|allow)?[\s:₹]+([0-9,]+)/i),
    otherEarnings: extract(/others?[\s:₹]+([0-9,]+)/i),
    tds: extract(/(?:tds|income\s*tax)[\s:₹]+([0-9,]+)/i),
    providentFund: extract(/(?:provident\s*fund|epf|p\.?f)[\s:₹]+([0-9,]+)/i),
    professionalTax: extract(/professional\s*tax[\s:₹]+([0-9,]+)/i),
    otherDeductions: extract(/(?:others?|other\s*deductions?)[\s:₹]+([0-9,]+)/i),
    netPayable: extract(/net\s*pay(?:able)?[\s:₹]+([0-9,]+)/i),
    totalEarnings: extract(/total\s*earn(?:ings?)?[\s:₹]+([0-9,]+)/i)
  };

  // Month extraction improvements
  // Matches "Oct 2024", "October 2024", "OCT-24", "For Oct-2024", etc.
  const monthNames = "(?:january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)";
  const monthRegex = new RegExp(`(${monthNames})[\\s,/-]+(\\d{2,4})`, "i");
  const monthMatch = text.match(monthRegex);
  
  if (monthMatch) {
    const m = monthMatch[1].toLowerCase().substring(0, 3);
    const y = monthMatch[2];
    const year = y.length === 2 ? `20${y}` : y;
    if (monthMap[m]) {
      slip.month = `${year}-${monthMap[m]}`;
    }
  }

  return slip;
};
