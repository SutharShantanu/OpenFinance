import { SalarySlip, UserConfig } from "@/types";

const SLIPS_KEY = 'st_slips';
const CONFIG_KEY = 'st_config';

const defaultConfig: UserConfig = {
  name: '',
  annualCTC: 0,
  taxRegime: 'new',
  section80C: 0,
  section80D: 0,
  section80CCD2: 0,
  homeLoanInterest: 0,
  hraReceived: 0,
  rentPaid: 0,
  metroCity: false,
  pfContributionPercent: 12,
  currency: 'INR'
};

export const getSlips = (): SalarySlip[] => {
  if (typeof window === 'undefined') return [];
  const data = localStorage.getItem(SLIPS_KEY);
  return data ? JSON.parse(data) : [];
};

export const saveSlip = (slip: SalarySlip) => {
  if (typeof window === 'undefined') return;
  const slips = getSlips();
  const index = slips.findIndex(s => s.id === slip.id);
  if (index > -1) {
    slips[index] = slip;
  } else {
    slips.push(slip);
  }
  localStorage.setItem(SLIPS_KEY, JSON.stringify(slips));
};

export const deleteSlip = (id: string) => {
  if (typeof window === 'undefined') return;
  const slips = getSlips().filter(s => s.id !== id);
  localStorage.setItem(SLIPS_KEY, JSON.stringify(slips));
};

export const getConfig = (): UserConfig => {
  if (typeof window === 'undefined') return defaultConfig;
  const data = localStorage.getItem(CONFIG_KEY);
  return data ? { ...defaultConfig, ...JSON.parse(data) } : defaultConfig;
};

export const saveConfig = (config: UserConfig) => {
  if (typeof window === 'undefined') return;
  localStorage.setItem(CONFIG_KEY, JSON.stringify(config));
};

export const generateId = () => Math.random().toString(36).substring(2, 9);

export const formatCurrency = (amt: number) => {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0
  }).format(amt);
};

export const formatMonth = (monthStr: string) => {
  if (!monthStr) return '';
  const [year, month] = monthStr.split('-');
  const date = new Date(parseInt(year), parseInt(month) - 1);
  return date.toLocaleString('default', { month: 'long', year: 'numeric' });
};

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
    conveyanceAllowance: extract(/conveyance\s*allow[\w\s:₹]*([0-9,]+)/i),
    telephoneAllowance: extract(/telephone\s*allow[\w\s:₹]*([0-9,]+)/i),
    tds: extract(/tds[\s:₹]+([0-9,]+)/i),
    providentFund: extract(/(?:provident\s*fund|epf|p\.?f)[\s:₹]+([0-9,]+)/i),
    professionalTax: extract(/professional\s*tax[\s:₹]+([0-9,]+)/i),
    netPayable: extract(/net\s*pay(?:able)?[\s:₹]+([0-9,]+)/i),
    totalEarnings: extract(/total\s*earn(?:ings?)?[\s:₹]+([0-9,]+)/i)
  };

  // Month extraction
  const monthMatch = text.match(/([A-Za-z]{3,10})['\s,]+(\d{2,4})/i);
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
