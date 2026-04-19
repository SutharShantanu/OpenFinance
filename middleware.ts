import { auth } from "@/lib/auth";
import { type NextRequest, NextResponse } from "next/server";

export default async function middleware(request: NextRequest) {
    const session = await auth.api.getSession({
        headers: request.headers
    });
    
    const isLoginPage = request.nextUrl.pathname === "/login";

    if (!session && !isLoginPage) {
        return NextResponse.redirect(new URL("/login", request.url));
    }
    
    if (session && isLoginPage) {
        return NextResponse.redirect(new URL("/", request.url));
    }

    return NextResponse.next();
}

export const config = {
    matcher: ["/((?!api|_next/static|_next/image|favicon.ico).*)"],
    runtime: "nodejs",
};
