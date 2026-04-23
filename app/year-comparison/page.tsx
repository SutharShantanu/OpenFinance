"use client";

import { useState, useEffect } from "react";
import { getSlipsAction } from "@/app/actions";
import { SalarySlip } from "@/types";
import { computeYoYSummary, YoYSummary, groupSlipsByFY } from "@/lib/analytics";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { formatCurrency } from "@/lib/utils";
import { TrendingUp, TrendingDown, ArrowRight } from "lucide-react";
import dynamic from "next/dynamic";
import { Skeleton } from "@/components/ui/skeleton";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { DataTable } from "@/components/ui/data-table";
import { columns } from "@/app/columns";

const YoYChart = dynamic(() => import("@/components/charts/YoYChart"), { ssr: false });

export default function YearComparisonPage() {
  const [loading, setLoading] = useState(true);
  const [slips, setSlips] = useState<SalarySlip[]>([]);
  const [summaries, setSummaries] = useState<YoYSummary[]>([]);
  const [groupedSlips, setGroupedSlips] = useState<Record<string, SalarySlip[]>>({});

  useEffect(() => {
    async function load() {
      try {
        const data = await getSlipsAction();
        setSlips(data);
        setSummaries(computeYoYSummary(data));
        setGroupedSlips(groupSlipsByFY(data));
      } finally {
        setLoading(false);
      }
    }
    load();
  }, []);

  if (loading) {
    return (
      <div className="space-y-8 animate-in fade-in duration-500">
        <Skeleton className="h-10 w-64 rounded-xl" />
        <Skeleton className="h-[400px] w-full rounded-2xl" />
        <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
          {[1,2,3,4].map(i => <Skeleton key={i} className="h-32 w-full rounded-2xl" />)}
        </div>
      </div>
    );
  }

  if (summaries.length === 0) {
    return (
      <div className="h-[60vh] flex flex-col items-center justify-center text-center space-y-4">
        <h2 className="text-2xl font-bold">No Data Available</h2>
        <p className="text-muted-foreground max-w-md">Upload salary slips from different financial years to see your year-over-year growth and comparison.</p>
      </div>
    );
  }

  const defaultTab = summaries[summaries.length - 1].financialYear;

  return (
    <div className="space-y-8 animate-in fade-in duration-700">
      <div className="space-y-1">
        <h1 className="text-4xl font-extrabold tracking-tight">Year over Year Comparison</h1>
        <p className="text-muted-foreground">Track your salary growth and tax efficiency across financial years.</p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Income Growth Trend</CardTitle>
          <CardDescription>Average monthly net pay and variable pay across financial years.</CardDescription>
        </CardHeader>
        <CardContent>
          <YoYChart data={summaries} />
        </CardContent>
      </Card>

      <Tabs defaultValue={defaultTab} className="w-full">
        <div className="flex justify-between items-center mb-4">
          <TabsList className="bg-muted overflow-x-auto justify-start border no-scrollbar">
            {summaries.map(s => (
              <TabsTrigger key={s.financialYear} value={s.financialYear} className="px-6 py-2">
                FY {s.financialYear}
              </TabsTrigger>
            ))}
          </TabsList>
        </div>

        {summaries.map((s, index) => {
          const isGrowth = (s.growthPercent ?? 0) > 0;
          return (
            <TabsContent key={s.financialYear} value={s.financialYear} className="space-y-6">
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <Card>
                  <CardHeader className="pb-2">
                    <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">Avg Net Pay</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <div className="text-3xl font-black">{formatCurrency(s.avgNetPay)}</div>
                    {s.growthPercent !== undefined && (
                      <div className={`mt-2 flex items-center text-xs font-bold ${isGrowth ? 'text-green-500' : 'text-rose-500'}`}>
                        {isGrowth ? <TrendingUp className="mr-1 h-3 w-3" /> : <TrendingDown className="mr-1 h-3 w-3" />}
                        {Math.abs(s.growthPercent).toFixed(1)}% vs prev year
                      </div>
                    )}
                  </CardContent>
                </Card>

                <Card>
                  <CardHeader className="pb-2">
                    <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">Total Earned</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <div className="text-3xl font-black">{formatCurrency(s.totalGross)}</div>
                    <p className="text-xs text-muted-foreground mt-1 uppercase font-bold">Gross Income</p>
                  </CardContent>
                </Card>

                <Card>
                  <CardHeader className="pb-2">
                    <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">Total Variable</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <div className="text-3xl font-black">{formatCurrency(s.totalVariablePay)}</div>
                    <p className="text-xs text-muted-foreground mt-1 uppercase font-bold">Performance Bonus</p>
                  </CardContent>
                </Card>

                <Card>
                  <CardHeader className="pb-2">
                    <CardTitle className="text-sm font-medium text-muted-foreground uppercase tracking-wider">Total TDS</CardTitle>
                  </CardHeader>
                  <CardContent>
                    <div className="text-3xl font-black">{formatCurrency(s.totalTDS)}</div>
                    <p className="text-xs text-muted-foreground mt-1 uppercase font-bold">Tax Deducted</p>
                  </CardContent>
                </Card>
              </div>

              <Card>
                <CardHeader>
                  <CardTitle>Detailed Breakdown (FY {s.financialYear})</CardTitle>
                  <CardDescription>Salary slips recorded in this financial year ({s.slipCount} records)</CardDescription>
                </CardHeader>
                <CardContent>
                  <DataTable 
                    columns={columns} 
                    data={[...(groupedSlips[s.financialYear] || [])].sort((a,b) => b.month.localeCompare(a.month))} 
                    searchKey="month"
                  />
                </CardContent>
              </Card>
            </TabsContent>
          );
        })}
      </Tabs>
    </div>
  );
}
