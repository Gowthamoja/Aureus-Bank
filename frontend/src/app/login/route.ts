
import { auth, signIn } from "@/auth";
import { NextResponse } from "next/server";

function getSafeReturnPath(request: Request): string {
  const requestUrl = new URL(request.url);
  const callbackUrl = requestUrl.searchParams.get("callbackUrl");

  if (!callbackUrl) {
    return "/";
  }

  try {
    const destination = new URL(callbackUrl, requestUrl.origin);

    if (
      destination.origin !== requestUrl.origin ||
      !destination.pathname.startsWith("/") ||
      destination.pathname.startsWith("//") ||
      destination.pathname === "/login" ||
      destination.pathname.startsWith("/api/auth")
    ) {
      return "/";
    }

    return `${destination.pathname}${destination.search}${destination.hash}`;
  } catch {
    return "/";
  }
}

export async function GET(request: Request) {
  const returnPath = getSafeReturnPath(request);
  const session = await auth();

  if (session?.user && !session.reauthenticationRequired) {
    return NextResponse.redirect(new URL(returnPath, request.url));
  }

  return signIn("keycloak", {
    redirectTo: returnPath,
  });
}
