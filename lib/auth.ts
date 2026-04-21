import { betterAuth } from "better-auth";
import { mongodbAdapter } from "better-auth/adapters/mongodb";
import { dash } from "@better-auth/infra";
import { twoFactor, emailOTP } from "better-auth/plugins";
import { MongoClient } from "mongodb";
import { sendEmail } from "./email";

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
        async sendResetPassword({ email, url }: { email: string, url: string }) {
            await sendEmail({
                to: email,
                subject: "Reset Your Password",
                text: `Click the link to reset your password: ${url}`,
                html: `
                    <div style="font-family: sans-serif; padding: 20px; border: 1px solid #eee; border-radius: 10px; max-width: 500px; margin: auto;">
                        <h2 style="color: #ef4444; text-align: center;">Reset Your Password</h2>
                        <p style="font-size: 16px; line-height: 1.5;">Hello,</p>
                        <p style="font-size: 16px; line-height: 1.5;">We received a request to reset your password. Click the button below to proceed:</p>
                        <div style="text-align: center; margin: 30px 0;">
                            <a href="${url}" style="background: #111827; color: white; padding: 12px 24px; text-decoration: none; border-radius: 8px; font-weight: bold; display: inline-block;">Reset Password</a>
                        </div>
                        <p style="font-size: 14px; color: #6b7280; text-align: center;">If you did not request this, please ignore this email. This link will expire shortly.</p>
                        <hr style="border: 0; border-top: 1px solid #eee; margin: 20px 0;" />
                        <p style="font-size: 12px; color: #9ca3af; text-align: center;">Salary Tracker &bull; Secure Access</p>
                    </div>
                `
            });
        }
    },
    plugins: [
        dash(),
        twoFactor({
            otpLength: 6,
            issuer: "Salary Tracker",
            allowPasswordless: true
        }),
        emailOTP({
            otpLength: 6,
            async sendVerificationOTP({ email, otp, type }: { email: string, otp: string, type: string }) {
                const subject = type === "sign-in" ? "Your Sign-In OTP" : "Verify Your Email";
                const text = `Your OTP code is: ${otp}. It will expire in 5 minutes.`;
                const html = `
                    <div style="font-family: sans-serif; padding: 20px; border: 1px solid #eee; border-radius: 10px; max-width: 500px; margin: auto;">
                        <h2 style="color: #3b82f6; text-align: center;">${subject}</h2>
                        <p style="font-size: 16px; line-height: 1.5;">Hello,</p>
                        <p style="font-size: 16px; line-height: 1.5;">Use the following security code to complete your ${type === "sign-in" ? "sign-in" : "verification"}:</p>
                        <div style="background: #f3f4f6; padding: 20px; text-align: center; border-radius: 8px; font-size: 32px; font-weight: bold; letter-spacing: 5px; color: #111827; margin: 20px 0;">
                            ${otp}
                        </div>
                        <p style="font-size: 14px; color: #6b7280; text-align: center;">This code will expire in 5 minutes. If you did not request this, please ignore this email.</p>
                        <hr style="border: 0; border-top: 1px solid #eee; margin: 20px 0;" />
                        <p style="font-size: 12px; color: #9ca3af; text-align: center;">Salary Tracker &bull; FY 2025-26</p>
                    </div>
                `;
                
                await sendEmail({
                    to: email,
                    subject,
                    text,
                    html
                });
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
