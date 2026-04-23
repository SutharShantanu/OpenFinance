import { describe, test, expect } from 'vitest'
import { parseOCRText } from '../storage'

describe('parseOCRText', () => {
  describe('field extraction', () => {
    test('extracts basic pay', () => {
      const text = 'Basic Pay: ₹40,000'
      const result = parseOCRText(text)
      expect(result.basicPay).toBe(40000)
    })

    test('extracts HRA', () => {
      const text = 'HRA: 16,000'
      const result = parseOCRText(text)
      expect(result.hra).toBe(16000)
    })

    test('extracts conveyance allowance', () => {
      const text = 'Conveyance Allowance: 1,600'
      const result = parseOCRText(text)
      expect(result.conveyanceAllowance).toBe(1600)
    })

    test('extracts telephone allowance', () => {
      const text = 'Telephone Allowance: ₹500'
      const result = parseOCRText(text)
      expect(result.telephoneAllowance).toBe(500)
    })

    test('extracts medical allowance', () => {
      const text = 'Medical Allowance: 1,250'
      const result = parseOCRText(text)
      expect(result.medicalAllowance).toBe(1250)
    })

    test('extracts special allowance', () => {
      const text = 'Special Allowance: ₹20,650'
      const result = parseOCRText(text)
      expect(result.specialAllowance).toBe(20650)
    })

    test('extracts TDS / income tax', () => {
      const text = 'TDS: ₹5,000'
      const result = parseOCRText(text)
      expect(result.tds).toBe(5000)
    })

    test('extracts income tax (alternative label)', () => {
      const text = 'Income Tax: 5,000'
      const result = parseOCRText(text)
      expect(result.tds).toBe(5000)
    })

    test('extracts provident fund (PF)', () => {
      const text = 'Provident Fund: ₹4,800'
      const result = parseOCRText(text)
      expect(result.providentFund).toBe(4800)
    })

    test('extracts EPF (alternative label)', () => {
      const text = 'EPF: 4,800'
      const result = parseOCRText(text)
      expect(result.providentFund).toBe(4800)
    })

    test('extracts professional tax', () => {
      const text = 'Professional Tax: 200'
      const result = parseOCRText(text)
      expect(result.professionalTax).toBe(200)
    })

    test('extracts net payable', () => {
      const text = 'Net Payable: ₹65,800'
      const result = parseOCRText(text)
      expect(result.netPayable).toBe(65800)
    })

    test('extracts total earnings', () => {
      const text = 'Total Earnings: ₹80,000'
      const result = parseOCRText(text)
      expect(result.totalEarnings).toBe(80000)
    })

    test('returns 0 for missing fields', () => {
      const text = 'Some random text without salary fields'
      const result = parseOCRText(text)
      expect(result.basicPay).toBe(0)
      expect(result.hra).toBe(0)
      expect(result.tds).toBe(0)
    })
  })

  describe('month extraction', () => {
    test('extracts "Oct 2024" format', () => {
      const text = 'Salary Slip for Oct 2024\nBasic Pay: 40,000'
      const result = parseOCRText(text)
      expect(result.month).toBe('2024-10')
    })

    test('extracts "October 2024" full name format', () => {
      const text = 'Salary Slip for October 2024'
      const result = parseOCRText(text)
      expect(result.month).toBe('2024-10')
    })

    test('extracts "OCT-24" short year format', () => {
      const text = 'Period: OCT-24'
      const result = parseOCRText(text)
      expect(result.month).toBe('2024-10')
    })

    test('extracts "Jan 2025" format', () => {
      const text = 'For Jan 2025'
      const result = parseOCRText(text)
      expect(result.month).toBe('2025-01')
    })

    test('extracts "Mar/2025" format', () => {
      const text = 'Pay Period: Mar/2025'
      const result = parseOCRText(text)
      expect(result.month).toBe('2025-03')
    })

    test('handles "April 2025" correctly', () => {
      const text = 'Payslip April 2025'
      const result = parseOCRText(text)
      expect(result.month).toBe('2025-04')
    })

    test('does not set month for unrecognized text', () => {
      const text = 'No month info here, just numbers: 12345'
      const result = parseOCRText(text)
      expect(result.month).toBeUndefined()
    })
  })

  describe('full slip extraction', () => {
    test('parses a complete salary slip text', () => {
      const text = `
        Payslip for October 2024
        
        Earnings:
        Basic Pay: ₹40,000
        HRA: ₹16,000
        Conveyance Allowance: ₹1,600
        Telephone Allowance: ₹500
        Medical Allowance: ₹1,250
        Special Allowance: ₹20,650
        Total Earnings: ₹80,000
        
        Deductions:
        TDS: ₹5,000
        Provident Fund: ₹4,800
        Professional Tax: ₹200
        
        Net Payable: ₹70,000
      `
      
      const result = parseOCRText(text)
      expect(result.month).toBe('2024-10')
      expect(result.basicPay).toBe(40000)
      expect(result.hra).toBe(16000)
      expect(result.conveyanceAllowance).toBe(1600)
      expect(result.telephoneAllowance).toBe(500)
      expect(result.medicalAllowance).toBe(1250)
      expect(result.specialAllowance).toBe(20650)
      expect(result.totalEarnings).toBe(80000)
      expect(result.tds).toBe(5000)
      expect(result.providentFund).toBe(4800)
      expect(result.professionalTax).toBe(200)
      expect(result.netPayable).toBe(70000)
    })
  })
})
