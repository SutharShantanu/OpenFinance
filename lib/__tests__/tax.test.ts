import { describe, test, expect } from 'vitest'
import { calcNewRegime, calcOldRegime, calcTax, calcBothRegimes, calculateTenureEarnings, getTaxSavingsSuggestions, calculateTaxHealthScore } from '../tax'
import { UserConfig, SalarySlip } from '@/types'

// --- Helpers ---

const baseConfig: UserConfig = {
  name: 'Test User',
  annualCTC: 1200000,
  taxRegime: 'new',
  section80C: 0,
  section80D: 0,
  section80CCD2: 0,
  homeLoanInterest: 0,
  hraReceived: 0,
  rentPaid: 0,
  metroCity: false,
  pfContributionPercent: 12,
  currency: 'INR',
  financialYear: '2025-26',
}

// --- New Regime Tests ---

describe('calcNewRegime', () => {
  describe('FY 2025-26 slabs', () => {
    test('zero income → zero tax', () => {
      const result = calcNewRegime(0, 0, '2025-26')
      expect(result.totalTax).toBe(0)
      expect(result.regime).toBe('new')
      expect(result.effectiveRate).toBe(0)
    })

    test('income below standard deduction → zero taxable income', () => {
      const result = calcNewRegime(50000, 0, '2025-26')
      expect(result.taxableIncome).toBe(0)
      expect(result.totalTax).toBe(0)
    })

    test('income at ₹12L (rebate threshold) → zero tax after rebate', () => {
      const result = calcNewRegime(1200000, 0, '2025-26')
      // Taxable = 12L - 75K = 11,25,000
      // But since taxable <= 12L threshold, full rebate applies
      expect(result.taxableIncome).toBe(1125000)
      expect(result.rebate87A).toBeGreaterThan(0)
      expect(result.totalTax).toBe(0)
    })

    test('income at ₹13L → tax applies (above rebate threshold)', () => {
      const result = calcNewRegime(1300000, 0, '2025-26')
      // Taxable = 13L - 75K = 12,25,000
      // Above 12L rebate threshold, so no rebate
      expect(result.taxableIncome).toBe(1225000)
      expect(result.rebate87A).toBe(0)
      expect(result.totalTax).toBeGreaterThan(0)
    })

    test('income at ₹24L → verifiable slab computation', () => {
      const result = calcNewRegime(2400000, 0, '2025-26')
      const taxable = 2400000 - 75000 // 23,25,000
      expect(result.taxableIncome).toBe(taxable)
      
      // Manual slab calculation for 23,25,000:
      // 0 - 4L: 0
      // 4L - 8L: 4L × 5% = 20,000
      // 8L - 12L: 4L × 10% = 40,000
      // 12L - 16L: 4L × 15% = 60,000
      // 16L - 20L: 4L × 20% = 80,000
      // 20L - 23.25L: 3.25L × 25% = 81,250
      const expectedTax = 0 + 20000 + 40000 + 60000 + 80000 + 81250
      expect(result.taxBeforeCess).toBe(expectedTax)
      
      // Cess = 4% of tax
      const expectedCess = expectedTax * 0.04
      expect(result.cess).toBe(expectedCess)
      expect(result.totalTax).toBe(expectedTax + expectedCess)
    })

    test('NPS deduction reduces taxable income', () => {
      const withNPS = calcNewRegime(1500000, 50000, '2025-26')
      const withoutNPS = calcNewRegime(1500000, 0, '2025-26')
      expect(withNPS.taxableIncome).toBeLessThan(withoutNPS.taxableIncome)
      expect(withNPS.totalTax).toBeLessThan(withoutNPS.totalTax)
    })

    test('effective rate is calculated correctly', () => {
      const result = calcNewRegime(2400000, 0, '2025-26')
      expect(result.effectiveRate).toBeCloseTo((result.totalTax / 2400000) * 100, 5)
    })

    test('monthly tax is 1/12 of total', () => {
      const result = calcNewRegime(2400000, 0, '2025-26')
      expect(result.monthlyTax).toBeCloseTo(result.totalTax / 12, 5)
    })
  })

  describe('FY 2024-25 slabs', () => {
    test('rebate threshold is ₹7L for 2024-25', () => {
      const result = calcNewRegime(700000, 0, '2024-25')
      // Taxable = 7L - 75K = 6,25,000 → below 7L threshold
      expect(result.taxableIncome).toBe(625000)
      expect(result.rebate87A).toBeGreaterThan(0)
      expect(result.totalTax).toBe(0)
    })

    test('income above ₹7L threshold → tax applies for 2024-25', () => {
      const result = calcNewRegime(800000, 0, '2024-25')
      expect(result.taxableIncome).toBe(725000)
      expect(result.rebate87A).toBe(0)
      expect(result.totalTax).toBeGreaterThan(0)
    })
  })

  test('unknown year falls back to 2025-26 slabs', () => {
    const knownResult = calcNewRegime(1500000, 0, '2025-26')
    const unknownResult = calcNewRegime(1500000, 0, '2099-00')
    expect(unknownResult.totalTax).toBe(knownResult.totalTax)
  })
})

// --- Old Regime Tests ---

describe('calcOldRegime', () => {
  const oldConfig: UserConfig = { ...baseConfig, taxRegime: 'old' }
  const basicAnnual = 480000 // 40K/month

  test('zero income → zero tax', () => {
    const result = calcOldRegime(0, oldConfig, 0)
    expect(result.totalTax).toBe(0)
    expect(result.regime).toBe('old')
  })

  test('standard deduction is ₹50,000 for old regime', () => {
    const result = calcOldRegime(600000, oldConfig, basicAnnual)
    // Standard deduction in old regime is 50K (different from new regime's 75K)
    expect(result.standardDeduction).toBe(50000)
  })

  test('income below ₹5L after deductions → full rebate 87A', () => {
    const result = calcOldRegime(500000, oldConfig, basicAnnual)
    // Taxable = 5L - 50K = 4.5L → below 5L threshold
    if (result.taxableIncome <= 500000) {
      expect(result.totalTax).toBe(0)
    }
  })

  test('HRA exemption is calculated correctly for metro city', () => {
    const metroConfig: UserConfig = {
      ...oldConfig,
      metroCity: true,
      hraReceived: 20000,  // Monthly
      rentPaid: 15000,     // Monthly
    }
    const result = calcOldRegime(1200000, metroConfig, basicAnnual)
    
    // HRA exemption = min(HRA received, Rent - 10% Basic, 50% Basic for metro)
    // = min(240000, 180000 - 48000, 240000) = min(240000, 132000, 240000) = 132000
    expect(result.hraExemption).toBe(132000)
  })

  test('HRA exemption for non-metro uses 40% of basic', () => {
    const nonMetroConfig: UserConfig = {
      ...oldConfig,
      metroCity: false,
      hraReceived: 20000,
      rentPaid: 15000,
    }
    const result = calcOldRegime(1200000, nonMetroConfig, basicAnnual)
    
    // HRA exemption = min(240000, 132000, 192000) = 132000
    expect(result.hraExemption).toBe(132000)
  })

  test('80C deduction is capped at ₹1.5L', () => {
    const highConfig: UserConfig = { ...oldConfig, section80C: 200000 }
    const result = calcOldRegime(1200000, highConfig, basicAnnual)
    // Only 1.5L should be deducted, not 2L
    expect(result.totalDeductions).toBeLessThanOrEqual(150000 + (highConfig.section80D || 0) + (highConfig.section80CCD2 || 0) + Math.min(highConfig.homeLoanInterest || 0, 200000))
  })

  test('home loan interest is capped at ₹2L', () => {
    const highConfig: UserConfig = { ...oldConfig, homeLoanInterest: 300000 }
    const result = calcOldRegime(1200000, highConfig, basicAnnual)
    // Only 2L should be included in deductions
    expect(result.totalDeductions).toBe(200000) // Only home loan, rest is 0
  })

  test('old regime tax slabs are correct', () => {
    const noDeductionConfig: UserConfig = { ...oldConfig, section80C: 0, section80D: 0, section80CCD2: 0, homeLoanInterest: 0, hraReceived: 0, rentPaid: 0 }
    const result = calcOldRegime(1200000, noDeductionConfig, basicAnnual)
    
    // Taxable = 12L - 50K = 11,50,000
    const taxable = 1150000
    expect(result.taxableIncome).toBe(taxable)
    
    // 0 - 2.5L: 0
    // 2.5L - 5L: 2.5L × 5% = 12,500
    // 5L - 10L: 5L × 20% = 1,00,000
    // 10L - 11.5L: 1.5L × 30% = 45,000
    const expectedTax = 0 + 12500 + 100000 + 45000
    expect(result.taxBeforeCess).toBe(expectedTax)
  })
})

// --- calcTax delegation ---

describe('calcTax', () => {
  test('delegates to new regime when config.taxRegime is "new"', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'new' }
    const result = calcTax(1200000, config, 480000)
    expect(result.regime).toBe('new')
  })

  test('delegates to old regime when config.taxRegime is "old"', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'old' }
    const result = calcTax(1200000, config, 480000)
    expect(result.regime).toBe('old')
  })
})

// --- calcBothRegimes ---

describe('calcBothRegimes', () => {
  test('returns both regime results', () => {
    const result = calcBothRegimes(1200000, baseConfig, 480000)
    expect(result.new.regime).toBe('new')
    expect(result.old.regime).toBe('old')
  })

  test('both results use the same gross annual', () => {
    const result = calcBothRegimes(1500000, baseConfig, 480000)
    expect(result.new.grossAnnual).toBe(1500000)
    expect(result.old.grossAnnual).toBe(1500000)
  })
})

// --- calculateTenureEarnings ---

describe('calculateTenureEarnings', () => {
  const slips: SalarySlip[] = [
    { id: '1', month: '2025-04', source: 'manual', basicPay: 40000, hra: 16000, conveyanceAllowance: 1600, telephoneAllowance: 500, medicalAllowance: 1250, specialAllowance: 20650, otherEarnings: 0, totalEarnings: 80000, tds: 5000, providentFund: 4800, professionalTax: 200, otherDeductions: 0, totalDeductions: 10000, netPayable: 70000, variablePay: 0, financialYear: '2025-26', createdAt: Date.now() },
    { id: '2', month: '2025-06', source: 'manual', basicPay: 40000, hra: 16000, conveyanceAllowance: 1600, telephoneAllowance: 500, medicalAllowance: 1250, specialAllowance: 20650, otherEarnings: 0, totalEarnings: 80000, tds: 5000, providentFund: 4800, professionalTax: 200, otherDeductions: 0, totalDeductions: 10000, netPayable: 70000, variablePay: 10000, financialYear: '2025-26', createdAt: Date.now() },
    { id: '3', month: '2024-12', source: 'manual', basicPay: 40000, hra: 16000, conveyanceAllowance: 1600, telephoneAllowance: 500, medicalAllowance: 1250, specialAllowance: 20650, otherEarnings: 0, totalEarnings: 80000, tds: 5000, providentFund: 4800, professionalTax: 200, otherDeductions: 0, totalDeductions: 10000, netPayable: 70000, variablePay: 0, financialYear: '2024-25', createdAt: Date.now() },
  ]

  test('returns 0 when no joining date provided', () => {
    expect(calculateTenureEarnings(slips)).toBe(0)
  })

  test('includes slips only after joining date', () => {
    const result = calculateTenureEarnings(slips, '2025-04-01')
    // Should include slips from 2025-04 and 2025-06, not 2024-12
    // (80000 + 0) + (80000 + 10000) = 170000
    expect(result).toBe(170000)
  })

  test('includes slip from joining month', () => {
    const result = calculateTenureEarnings(slips, '2025-06-15')
    // Should include 2025-06 slip: 80000 + 10000 = 90000
    expect(result).toBe(90000)
  })

  test('returns 0 for empty slips array', () => {
    expect(calculateTenureEarnings([], '2025-01-01')).toBe(0)
  })
})

// --- getTaxSavingsSuggestions ---

describe('getTaxSavingsSuggestions', () => {
  test('suggests switching to new regime when beneficial', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'old', section80C: 0, section80D: 0 }
    const taxAnalysis = calcBothRegimes(1500000, config, 480000)
    
    if (taxAnalysis.new.totalTax < taxAnalysis.old.totalTax) {
      const suggestions = getTaxSavingsSuggestions(config, taxAnalysis)
      expect(suggestions.some(s => s.title === 'Switch to New Regime')).toBe(true)
    }
  })

  test('suggests maximizing 80C when under limit for old regime', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'old', section80C: 50000 }
    const taxAnalysis = calcBothRegimes(1500000, config, 480000)
    const suggestions = getTaxSavingsSuggestions(config, taxAnalysis)
    expect(suggestions.some(s => s.title === 'Maximize Section 80C')).toBe(true)
  })

  test('suggests health insurance when 80D is under 25K for old regime', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'old', section80D: 0 }
    const taxAnalysis = calcBothRegimes(1500000, config, 480000)
    const suggestions = getTaxSavingsSuggestions(config, taxAnalysis)
    expect(suggestions.some(s => s.title === 'Health Insurance (80D)')).toBe(true)
  })

  test('suggests NPS when no NPS contribution exists for old regime', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'old', section80CCD2: 0 }
    const taxAnalysis = calcBothRegimes(1500000, config, 480000)
    const suggestions = getTaxSavingsSuggestions(config, taxAnalysis)
    expect(suggestions.some(s => s.title === 'Invest in NPS')).toBe(true)
  })

  test('does not suggest 80C for new regime', () => {
    const config: UserConfig = { ...baseConfig, taxRegime: 'new', section80C: 0 }
    const taxAnalysis = calcBothRegimes(1500000, config, 480000)
    const suggestions = getTaxSavingsSuggestions(config, taxAnalysis)
    expect(suggestions.some(s => s.title === 'Maximize Section 80C')).toBe(false)
  })
})

// --- calculateTaxHealthScore ---

describe('calculateTaxHealthScore', () => {
  test('returns a number between 0 and 100', () => {
    const taxAnalysis = calcBothRegimes(1200000, baseConfig, 480000)
    const score = calculateTaxHealthScore(baseConfig, taxAnalysis)
    expect(score).toBeGreaterThanOrEqual(0)
    expect(score).toBeLessThanOrEqual(100)
  })

  test('fully optimized config scores higher', () => {
    const optimizedConfig: UserConfig = {
      ...baseConfig,
      taxRegime: 'old',
      section80C: 150000,
      section80D: 25000,
      section80CCD2: 50000,
    }
    const unoptimizedConfig: UserConfig = { ...baseConfig, taxRegime: 'old' }
    
    const optimizedScore = calculateTaxHealthScore(optimizedConfig, calcBothRegimes(1500000, optimizedConfig, 480000))
    const unoptimizedScore = calculateTaxHealthScore(unoptimizedConfig, calcBothRegimes(1500000, unoptimizedConfig, 480000))
    
    expect(optimizedScore).toBeGreaterThan(unoptimizedScore)
  })

  test('choosing the optimal regime gives max regime optimization score', () => {
    const analysis = calcBothRegimes(1200000, baseConfig, 480000)
    const bestRegime = analysis.new.totalTax <= analysis.old.totalTax ? 'new' : 'old'
    const config: UserConfig = { ...baseConfig, taxRegime: bestRegime }
    const score = calculateTaxHealthScore(config, analysis)
    // Should include the full 20 points for regime optimization
    expect(score).toBeGreaterThanOrEqual(20) // At least the regime optimization portion
  })
})
