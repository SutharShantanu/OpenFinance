import { describe, test, expect } from 'vitest'
import { settingsSchema, variablePaymentSchema, manualEntrySchema, slipSchema } from '../validations'

describe('settingsSchema', () => {
  const validSettings = {
    name: 'Test User',
    annualCTC: 1200000,
    taxRegime: 'new' as const,
    section80C: 100000,
    section80D: 25000,
    section80CCD2: 50000,
    homeLoanInterest: 150000,
    hraReceived: 20000,
    rentPaid: 15000,
    metroCity: true,
    pfContributionPercent: 12,
    currency: 'INR',
    financialYear: '2025-26' as const,
    joiningDate: '2024-04-01',
  }

  test('accepts valid settings', () => {
    const result = settingsSchema.safeParse(validSettings)
    expect(result.success).toBe(true)
  })

  test('rejects name shorter than 2 chars', () => {
    const result = settingsSchema.safeParse({ ...validSettings, name: 'A' })
    expect(result.success).toBe(false)
  })

  test('rejects negative annualCTC', () => {
    const result = settingsSchema.safeParse({ ...validSettings, annualCTC: -1 })
    expect(result.success).toBe(false)
  })

  test('rejects invalid tax regime', () => {
    const result = settingsSchema.safeParse({ ...validSettings, taxRegime: 'hybrid' })
    expect(result.success).toBe(false)
  })

  test('rejects section80C above ₹1.5L cap', () => {
    const result = settingsSchema.safeParse({ ...validSettings, section80C: 200000 })
    expect(result.success).toBe(false)
  })

  test('rejects home loan interest above ₹2L cap', () => {
    const result = settingsSchema.safeParse({ ...validSettings, homeLoanInterest: 250000 })
    expect(result.success).toBe(false)
  })

  test('rejects invalid financial year', () => {
    const result = settingsSchema.safeParse({ ...validSettings, financialYear: '2023-24' })
    expect(result.success).toBe(false)
  })

  test('accepts settings without optional joiningDate', () => {
    const { joiningDate, ...noJoiningDate } = validSettings
    const result = settingsSchema.safeParse(noJoiningDate)
    expect(result.success).toBe(true)
  })

  test('defaults currency to INR', () => {
    const { currency, ...noCurrency } = validSettings
    const result = settingsSchema.safeParse(noCurrency)
    expect(result.success).toBe(true)
    if (result.success) {
      expect(result.data.currency).toBe('INR')
    }
  })

  test('rejects PF contribution above 100%', () => {
    const result = settingsSchema.safeParse({ ...validSettings, pfContributionPercent: 101 })
    expect(result.success).toBe(false)
  })
})

describe('slipSchema', () => {
  const validSlip = {
    month: '2025-04',
    financialYear: '2025-26',
    basicPay: 40000,
    hra: 16000,
    conveyanceAllowance: 1600,
    telephoneAllowance: 500,
    medicalAllowance: 1250,
    specialAllowance: 20650,
    otherEarnings: 0,
    tds: 5000,
    providentFund: 4800,
    professionalTax: 200,
    otherDeductions: 0,
  }

  test('accepts valid slip', () => {
    const result = slipSchema.safeParse(validSlip)
    expect(result.success).toBe(true)
  })

  test('rejects missing month', () => {
    const result = slipSchema.safeParse({ ...validSlip, month: '' })
    expect(result.success).toBe(false)
  })

  test('rejects negative basicPay', () => {
    const result = slipSchema.safeParse({ ...validSlip, basicPay: -1 })
    expect(result.success).toBe(false)
  })

  test('rejects missing financial year', () => {
    const result = slipSchema.safeParse({ ...validSlip, financialYear: '' })
    expect(result.success).toBe(false)
  })

  test('accepts zero value for optional deductions', () => {
    const result = slipSchema.safeParse({ ...validSlip, otherDeductions: 0 })
    expect(result.success).toBe(true)
  })
})

describe('variablePaymentSchema', () => {
  const validPayment = {
    quarter: 'Q1' as const,
    financialYear: '2025-26',
    amount: 50000,
    expectedDate: new Date('2025-07-15'),
    note: 'Q1 bonus',
  }

  test('accepts valid variable payment', () => {
    const result = variablePaymentSchema.safeParse(validPayment)
    expect(result.success).toBe(true)
  })

  test('rejects invalid quarter', () => {
    const result = variablePaymentSchema.safeParse({ ...validPayment, quarter: 'Q5' })
    expect(result.success).toBe(false)
  })

  test('rejects zero amount', () => {
    const result = variablePaymentSchema.safeParse({ ...validPayment, amount: 0 })
    expect(result.success).toBe(false)
  })

  test('accepts payment without optional note', () => {
    const { note, ...noNote } = validPayment
    const result = variablePaymentSchema.safeParse(noNote)
    expect(result.success).toBe(true)
  })

  test('accepts payment with optional actualDate', () => {
    const result = variablePaymentSchema.safeParse({
      ...validPayment,
      actualDate: new Date('2025-07-20'),
    })
    expect(result.success).toBe(true)
  })
})

describe('manualEntrySchema', () => {
  const validEntry = {
    selectedMonth: '2025-04',
    financialYear: '2025-26',
    variablePay: 10000,
    variablePayNote: 'Spot bonus',
  }

  test('accepts valid manual entry', () => {
    const result = manualEntrySchema.safeParse(validEntry)
    expect(result.success).toBe(true)
  })

  test('rejects empty selectedMonth', () => {
    const result = manualEntrySchema.safeParse({ ...validEntry, selectedMonth: '' })
    expect(result.success).toBe(false)
  })

  test('rejects negative variablePay', () => {
    const result = manualEntrySchema.safeParse({ ...validEntry, variablePay: -1 })
    expect(result.success).toBe(false)
  })

  test('accepts entry without optional manualGross', () => {
    const result = manualEntrySchema.safeParse(validEntry)
    expect(result.success).toBe(true)
  })
})
