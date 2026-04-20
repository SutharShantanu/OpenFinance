"use client";

import { PieChart, Pie, Cell, ResponsiveContainer, Tooltip, Legend } from 'recharts';
import { SalarySlip } from '@/types';
import { formatCurrency } from '@/lib/storage';

interface BreakdownChartProps {
  slip: SalarySlip;
}

export default function BreakdownChart({ slip }: BreakdownChartProps) {
  const data = [
    { name: 'Net Take Home', value: slip.netPayable + slip.variablePay, color: 'hsl(var(--primary))' },
    { name: 'Provident Fund', value: slip.providentFund, color: '#3b82f6' },
    { name: 'Income Tax (TDS)', value: slip.tds, color: '#f43f5e' },
    { name: 'Professional Tax', value: slip.professionalTax, color: '#8b5cf6' },
    { name: 'Other Deductions', value: slip.otherDeductions, color: '#94a3b8' },
  ].filter(item => item.value > 0);

  return (
    <div className="h-[300px] w-full">
      <ResponsiveContainer width="100%" height="100%">
        <PieChart>
          <Pie
            data={data}
            cx="50%"
            cy="50%"
            innerRadius={60}
            outerRadius={80}
            paddingAngle={5}
            dataKey="value"
          >
            {data.map((entry, index) => (
              <Cell key={`cell-${index}`} fill={entry.color} stroke="none" />
            ))}
          </Pie>
          <Tooltip 
            contentStyle={{ 
              backgroundColor: 'hsl(var(--background))', 
              border: '1px solid hsl(var(--border))',
              borderRadius: '12px'
            }}
            formatter={(value: any) => formatCurrency(Number(value))}
          />
          <Legend align="center" verticalAlign="bottom" />
        </PieChart>
      </ResponsiveContainer>
    </div>
  );
}
