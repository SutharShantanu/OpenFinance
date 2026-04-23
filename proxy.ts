import { auth } from "@/lib/auth";
import { type NextRequest, NextResponse } from "next/server";

export default async function proxy(request: NextRequest) {
    // Replicate previous config matcher functionality manually
    const pathname = request.nextUrl.pathname;
    if (
      pathname.startsWith("/api") ||
      pathname.startsWith("/_next") ||
      pathname === "/favicon.ico" ||
      pathname === "/manifest.json" ||
      pathname.startsWith("/icons")
    ) {
      return NextResponse.next();
    }

    const session = await auth.api.getSession({
        headers: request.headers
    });
    
    const isLoginPage = pathname === "/login";

    if (!session && !isLoginPage) {
        return NextResponse.redirect(new URL("/login", request.url));
    }
    
    if (session && isLoginPage) {
        return NextResponse.redirect(new URL("/", request.url));
    }

    return NextResponse.next();
}
