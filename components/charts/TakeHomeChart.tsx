"use client";

import { 
  AreaChart, 
  Area, 
  XAxis, 
  YAxis, 
  CartesianGrid, 
  Tooltip, 
  ResponsiveContainer, 
  Legend 
} from 'recharts';
import { SalarySlip } from '@/types';
import { formatCurrency, formatMonth } from '@/lib/storage';

interface TakeHomeChartProps {
  data: SalarySlip[];
}

export default function TakeHomeChart({ data }: TakeHomeChartProps) {
  const chartData = [...data]
    .sort((a, b) => a.month.localeCompare(b.month))
    .map(slip => ({
      month: formatMonth(slip.month),
      NetPay: slip.netPayable,
      Variable: slip.variablePay,
      Total: slip.netPayable + slip.variablePay,
    }));

  return (
    <div className="h-[350px] w-full">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart
          data={chartData}
          margin={{ top: 10, right: 30, left: 0, bottom: 0 }}
        >
          <defs>
            <linearGradient id="colorNet" x1="0" y1="0" x2="0" y2="1">
              <stop offset="5%" stopColor="hsl(var(--primary))" stopOpacity={0.3}/>
              <stop offset="95%" stopColor="hsl(var(--primary))" stopOpacity={0}/>
            </linearGradient>
            <linearGradient id="colorVar" x1="0" y1="0" x2="0" y2="1">
              <stop offset="5%" stopColor="hsl(var(--accent-foreground))" stopOpacity={0.3}/>
              <stop offset="95%" stopColor="hsl(var(--accent-foreground))" stopOpacity={0}/>
            </linearGradient>
          </defs>
          <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="hsl(var(--border))" />
          <XAxis 
            dataKey="month" 
            axisLine={false} 
            tickLine={false} 
            tick={{ fill: 'hsl(var(--muted-foreground))', fontSize: 12 }}
            dy={10}
          />
          <YAxis 
            axisLine={false} 
            tickLine={false} 
            tick={{ fill: 'hsl(var(--muted-foreground))', fontSize: 12 }}
            tickFormatter={(value) => `₹${value/1000}k`}
          />
          <Tooltip 
            contentStyle={{ 
              backgroundColor: 'hsl(var(--background))', 
              border: '1px solid hsl(var(--border))',
              borderRadius: '12px',
              boxShadow: '0 10px 15px -3px rgb(0 0 0 / 0.1)'
            }}
            formatter={(value: any) => [formatCurrency(Number(value)), '']}
          />
          <Legend verticalAlign="top" height={36}/>
          <Area 
            type="monotone" 
            dataKey="NetPay" 
            name="Regular Net"
            stroke="hsl(var(--primary))" 
            strokeWidth={3}
            fillOpacity={1} 
            fill="url(#colorNet)" 
          />
          <Area 
            type="monotone" 
            dataKey="Variable" 
            name="Variable Pay"
            stroke="hsl(var(--accent-foreground))" 
            strokeWidth={3}
            fillOpacity={1} 
            fill="url(#colorVar)" 
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  );
}
