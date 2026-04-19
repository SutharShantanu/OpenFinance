"use client"

import { ColumnDef } from "@tanstack/react-table"
import { SalarySlip } from "@/types"
import { formatCurrency, formatMonth } from "@/lib/utils"
import { Badge } from "@/components/ui/badge"
import { ArrowUpDown } from "lucide-react"
import { Button } from "@/components/ui/button"

export const columns: ColumnDef<SalarySlip>[] = [
  {
    accessorKey: "month",
    header: ({ column }) => {
      return (
        <Button
          variant="ghost"
          onClick={() => column.toggleSorting(column.getIsSorted() === "asc")}
        >
          Month
          <ArrowUpDown className="ml-2 h-4 w-4" />
        </Button>
      )
    },
    cell: ({ row }) => {
      return <div className="font-semibold px-4">{formatMonth(row.getValue("month"))}</div>
    },
  },
  {
    accessorKey: "source",
    header: "Source",
    cell: ({ row }) => {
      const source = row.getValue("source") as string
      const variablePay = row.original.variablePay
      return (
        <div className="flex items-center gap-2">
          <Badge variant="secondary" className="capitalize text-[10px]">
            {source}
          </Badge>
          {variablePay > 0 && (
            <Badge variant="outline" className="text-[10px] border-primary text-primary">
              +Bonus
            </Badge>
          )}
        </div>
      )
    },
  },
  {
    accessorKey: "totalEarnings",
    header: () => <div className="text-right">Gross</div>,
    cell: ({ row }) => {
      const amount = parseFloat(row.getValue("totalEarnings"))
      return <div className="text-right opacity-60 font-mono text-xs">{formatCurrency(amount)}</div>
    },
  },
  {
    accessorKey: "netPayable",
    header: ({ column }) => {
      return (
        <div className="text-right px-4">
          <Button
            variant="ghost"
            onClick={() => column.toggleSorting(column.getIsSorted() === "asc")}
          >
            Net Take-Home
            <ArrowUpDown className="ml-2 h-4 w-4" />
          </Button>
        </div>
      )
    },
    cell: ({ row }) => {
      const net = row.original.netPayable
      const variable = row.original.variablePay
      return (
        <div className="text-right font-bold text-primary px-4">
          {formatCurrency(net + variable)}
        </div>
      )
    },
  },
]
