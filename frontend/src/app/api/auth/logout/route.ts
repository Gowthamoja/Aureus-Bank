
import { getToken } from "next-auth/jwt";
import { NextRequest, NextResponse } from "next/server";

/**
 * Ends both the local Auth.js session and the Keycloak browser SSO session.
 */
export async function POST(request: NextRequest) {
  const secret = process.env.AUTH_SECRET;

  if (!secret) {
    return NextResponse.json(
      { message: "Authentication configuration error." },
      { status: 500 },
    );
  }

  // Use exactly the same cookie detection logic as keycloak-auth.ts.
  const secure =
    process.env.AUTH_URL?.startsWith("https://") === true ||
    request.nextUrl.protocol === "https:";

  const cookieName = secure
    ? "__Secure-authjs.session-token"
    : "authjs.session-token";

  // Explicitly retrieve the production session cookie.
  const token = await getToken({
    req: request,
    secret,
    cookieName,
    secureCookie: secure,
  });

  const issuer = process.env.KEYCLOAK_ISSUER?.replace(/\/+$/, "");
  const clientId = process.env.KEYCLOAK_CLIENT_ID;

  const applicationBase = new URL(
    process.env.AUTH_URL || request.url,
  );

  const returnUrl = new URL("/", applicationBase).toString();

  let destination = returnUrl;

  if (issuer) {
    const logoutUrl = new URL(
      `${issuer}/protocol/openid-connect/logout`,
    );

    if (typeof token?.idToken === "string" && token.idToken) {
      logoutUrl.searchParams.set("id_token_hint", token.idToken);
    } else {
      console.warn(
        "Keycloak logout: ID token was not found in the Auth.js session.",
      );
    }

    if (clientId) {
      logoutUrl.searchParams.set("client_id", clientId);
    }

    logoutUrl.searchParams.set(
      "post_logout_redirect_uri",
      returnUrl,
    );

    destination = logoutUrl.toString();
  }

  const response = NextResponse.redirect(destination, 303);

  // Clear every Auth.js session cookie and its numbered chunks.
  for (const cookie of request.cookies.getAll()) {
    const isSessionCookie =
      cookie.name.startsWith("authjs.session-token") ||
      cookie.name.startsWith("__Secure-authjs.session-token") ||
      cookie.name.startsWith("next-auth.session-token") ||
      cookie.name.startsWith("__Secure-next-auth.session-token");

    if (isSessionCookie) {
      response.cookies.set(cookie.name, "", {
        httpOnly: true,
        secure: cookie.name.startsWith("__Secure-"),
        sameSite: "lax",
        path: "/",
        maxAge: 0,
        expires: new Date(0),
      });
    }
  }

  response.headers.set("Cache-Control", "no-store, max-age=0");

  return response;
}
