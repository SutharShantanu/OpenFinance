import { betterAuth } from "better-auth";
import { mongodbAdapter } from "better-auth/adapters/mongodb";
import { dash } from "@better-auth/infra";
import { twoFactor, emailOTP } from "better-auth/plugins";
import { MongoClient } from "mongodb";

// Ensure a consistent MongoClient instance across HMR reloads
let client: MongoClient;
if (process.env.NODE_ENV === "development") {
    const globalWithMongo = global as typeof globalThis & {
        _mongoClient?: MongoClient;
    };
    if (!globalWithMongo._mongoClient) {
        globalWithMongo._mongoClient = new MongoClient(process.env.MONGODB_URI as string);
    }
    client = globalWithMongo._mongoClient;
} else {
    client = new MongoClient(process.env.MONGODB_URI as string);
}

const db = client.db();

export const auth = betterAuth({
    appName: "Salary Tracker",
    database: mongodbAdapter(db),
    socialProviders: {
        google: {
            clientId: process.env.AUTH_GOOGLE_ID as string,
            clientSecret: process.env.AUTH_GOOGLE_SECRET as string,
        },
    },
    trustedOrigins: [
        "http://localhost:3000",
        "http://localhost:3001",
        process.env.BETTER_AUTH_URL as string
    ].filter(Boolean),
    databaseHooks: {
        user: {
            create: {
                before: async (user) => {
                    const allowedEmail = process.env.ALLOWED_EMAIL?.trim();
                    console.log(`[AUTH] User Creation Attempt: ${user.email} (Allowed: ${allowedEmail})`);
                    
                    if (allowedEmail && user.email.toLowerCase() !== allowedEmail.toLowerCase()) {
                        console.error(`[AUTH] Blocked unauthorized register attempt for: ${user.email}`);
                        throw new Error("Unauthorized: Access restricted to a specific email.");
                    }
                    console.log(`[AUTH] User creation authorized for: ${user.email}`);
                    return { data: user };
                }
            }
        }
    },
    emailPassword: {
        enabled: true,
    },
    plugins: [
        dash(),
        twoFactor({
            otpLength: 6,
            issuer: "Salary Tracker"
        }),
        emailOTP({
            otpLength: 6,
            async sendVerificationOTP({ email, otp, type }) {
                console.log(`
================================================
[AUTH] OTP DISPATCH
Target: ${email}
Type:   ${type}
Code:   ${otp}
================================================
                `);
            }
        })
    ],
    experimental: {
        joins: false,
    },
    advanced: {
        useSecureCookies: false, // Must be false for local HTTP
        ipAddress: {
            ipAddressHeaders: ["x-vercel-forwarded-for", "x-forwarded-for", "x-real-ip"],
        },
    },
});
