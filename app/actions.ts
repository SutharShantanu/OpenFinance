"use server"

import { auth } from "@/auth"
import { headers } from "next/headers"
import clientPromise from "@/lib/mongodb"
import { SalarySlip, UserConfig, VariablePayment } from "@/types"
import { ObjectId } from "mongodb"
import { settingsSchema, slipSchema } from "@/lib/validations"
import { z } from "zod"

// --- Server-side validation schemas ---

/** Schema for salary slip data coming from the client (includes computed fields) */
const saveSlipServerSchema = slipSchema.extend({
  id: z.string().optional(),
  source: z.enum(["ocr", "manual"]).default("manual"),
  totalEarnings: z.number().min(0),
  totalDeductions: z.number().min(0),
  netPayable: z.number().min(0),
  variablePay: z.number().min(0).default(0),
  variablePayNote: z.string().optional(),
  createdAt: z.number().optional(),
})

/** Schema for variable payment data */
const saveVariablePaymentServerSchema = z.object({
  id: z.string().optional(),
  quarter: z.enum(["Q1", "Q2", "Q3", "Q4"]),
  financialYear: z.string().min(1),
  amount: z.number().min(0),
  expectedDate: z.string().min(1),
  actualDate: z.string().optional(),
  status: z.enum(["pending", "received", "delayed"]),
  note: z.string().optional(),
  createdAt: z.number().optional(),
})

/** Validates a string is a valid MongoDB ObjectId */
function isValidObjectId(id: string): boolean {
  return ObjectId.isValid(id) && new ObjectId(id).toString() === id
}

// --- Database helper ---

async function getDb() {
  const client = await clientPromise
  return client.db("salary-tracker")
}

// --- Session helper ---

async function getAuthenticatedEmail(): Promise<string> {
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) throw new Error("Unauthorized")
  return session.user.email
}

// --- Salary Slip Actions ---

export async function getSlipsAction(): Promise<SalarySlip[]> {
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) return []

  const db = await getDb()
  const slips = await db.collection("slips").find({ userEmail: session.user.email }).toArray()

  return slips.map(s => ({
    ...s,
    id: s._id.toString(),
    _id: undefined
  })) as unknown as SalarySlip[]
}

export async function saveSlipAction(slip: SalarySlip) {
  const email = await getAuthenticatedEmail()

  // Server-side Zod validation — defense in depth
  const parsed = saveSlipServerSchema.parse(slip)

  const db = await getDb()
  const { id, ...data } = parsed

  if (id && isValidObjectId(id)) {
    await db.collection("slips").updateOne(
      { _id: new ObjectId(id), userEmail: email },
      { $set: data }
    )
  } else {
    await db.collection("slips").insertOne({
      ...data,
      userEmail: email,
      createdAt: Date.now()
    })
  }
}

// --- Config Actions ---

export async function getConfigAction(): Promise<UserConfig | null> {
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) return null

  const db = await getDb()
  const config = await db.collection("config").findOne({ userEmail: session.user.email })

  if (!config) return null

  const { _id, userEmail, ...rest } = config
  return rest as UserConfig
}

export async function saveConfigAction(config: UserConfig) {
  const email = await getAuthenticatedEmail()

  // Server-side Zod validation — defense in depth
  const parsed = settingsSchema.parse(config)

  const db = await getDb()
  await db.collection("config").updateOne(
    { userEmail: email },
    { $set: { ...parsed, userEmail: email } },
    { upsert: true }  // upsert is intentional for config — one doc per user
  )
}

// --- Variable Payment Actions ---

export async function getVariablePaymentsAction(): Promise<VariablePayment[]> {
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) return []

  const db = await getDb()
  const payments = await db.collection("variable_payments")
    .find({ userEmail: session.user.email })
    .sort({ expectedDate: 1 })
    .toArray()

  return payments.map(p => ({
    ...p,
    id: p._id.toString(),
    _id: undefined
  })) as unknown as VariablePayment[]
}

export async function saveVariablePaymentAction(payment: Omit<VariablePayment, "id"> & { id?: string }) {
  const email = await getAuthenticatedEmail()

  // Server-side Zod validation — defense in depth
  const parsed = saveVariablePaymentServerSchema.parse(payment)

  const db = await getDb()
  const { id, ...data } = parsed

  if (id && isValidObjectId(id)) {
    await db.collection("variable_payments").updateOne(
      { _id: new ObjectId(id), userEmail: email },
      { $set: data }
    )
  } else {
    await db.collection("variable_payments").insertOne({
      ...data,
      userEmail: email,
      createdAt: Date.now()
    })
  }
}

export async function deleteVariablePaymentAction(id: string) {
  const email = await getAuthenticatedEmail()

  // Validate ObjectId before constructing
  if (!isValidObjectId(id)) {
    throw new Error("Invalid payment ID")
  }

  const db = await getDb()
  await db.collection("variable_payments").deleteOne({
    _id: new ObjectId(id),
    userEmail: email
  })
}
