"use client";

import { YoYSummary } from "@/lib/analytics";
import { formatCurrency } from "@/lib/utils";
import {
  Bar,
  BarChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
  CartesianGrid,
  Legend
} from "recharts";

interface YoYChartProps {
  data: YoYSummary[];
}

export default function YoYChart({ data }: YoYChartProps) {
  // Use data directly, mapping slightly for cleaner tooltips if needed
  const chartData = data.map((d) => ({
    name: d.financialYear,
    "Average Net Pay": d.avgNetPay,
    "Variable Pay": d.totalVariablePay / (d.slipCount || 1), // Average variable pay per month for visual scale matching
  }));

  return (
    <div className="h-[400px] w-full">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={chartData} margin={{ top: 20, right: 30, left: 20, bottom: 5 }}>
          <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="hsl(var(--muted-foreground) / 0.2)" />
          <XAxis 
            dataKey="name" 
            axisLine={false}
            tickLine={false}
            tick={{ fill: "hsl(var(--muted-foreground))" }}
            dy={10}
          />
          <YAxis 
            axisLine={false}
            tickLine={false}
            tick={{ fill: "hsl(var(--muted-foreground))" }}
            tickFormatter={(value) => `₹${(value / 1000).toFixed(0)}k`}
            dx={-10}
          />
          <Tooltip
            cursor={{ fill: "hsl(var(--muted) / 0.5)" }}
            contentStyle={{
              backgroundColor: "hsl(var(--background))",
              border: "1px solid hsl(var(--border))",
              borderRadius: "0.5rem",
              boxShadow: "0 10px 15px -3px rgb(0 0 0 / 0.1), 0 4px 6px -4px rgb(0 0 0 / 0.1)",
            }}
            formatter={(value: any) => formatCurrency(Number(value) || 0)}
          />
          <Legend wrapperStyle={{ paddingTop: "20px" }} />
          <Bar 
            dataKey="Average Net Pay" 
            fill="hsl(var(--primary))" 
            radius={[4, 4, 0, 0]} 
            maxBarSize={60}
          />
          <Bar 
            dataKey="Variable Pay" 
            fill="hsl(var(--chart-2, 160 60% 45%))" 
            radius={[4, 4, 0, 0]} 
            maxBarSize={60}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
