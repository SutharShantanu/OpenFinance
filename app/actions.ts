"use server"

import { auth } from "@/auth"
import { headers } from "next/headers"
import clientPromise from "@/lib/mongodb"
import { SalarySlip, UserConfig, VariablePayment } from "@/types"
import { ObjectId } from "mongodb"

async function getDb() {
  const client = await clientPromise
  return client.db("salary-tracker")
}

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
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) throw new Error("Unauthorized")

  const db = await getDb()
  const { id, ...data } = slip
  
  if (id && id.length === 24) { // MongoDB ObjectId length
    await db.collection("slips").updateOne(
      { _id: new ObjectId(id), userEmail: session.user.email },
      { $set: data },
      { upsert: true }
    )
  } else {
    await db.collection("slips").insertOne({
      ...data,
      userEmail: session.user.email,
      createdAt: Date.now()
    })
  }
}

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
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) throw new Error("Unauthorized")

  const db = await getDb()
  await db.collection("config").updateOne(
    { userEmail: session.user.email },
    { $set: { ...config, userEmail: session.user.email } },
    { upsert: true }
  )
}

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
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) throw new Error("Unauthorized")

  const db = await getDb()
  const { id, ...data } = payment
  
  if (id && id.length === 24) {
    await db.collection("variable_payments").updateOne(
      { _id: new ObjectId(id), userEmail: session.user.email },
      { $set: data },
      { upsert: true }
    )
  } else {
    await db.collection("variable_payments").insertOne({
      ...data,
      userEmail: session.user.email,
      createdAt: Date.now()
    })
  }
}

export async function deleteVariablePaymentAction(id: string) {
  const session = await auth.api.getSession({
    headers: await headers()
  })
  if (!session?.user?.email) throw new Error("Unauthorized")

  const db = await getDb()
  await db.collection("variable_payments").deleteOne({
    _id: new ObjectId(id),
    userEmail: session.user.email
  })
}

