import { getToken } from "next-auth/jwt";
import { NextRequest, NextResponse } from "next/server";

/**
 * End both the local Auth.js session and the Keycloak browser SSO session.
 * The browser submits a POST form so this state-changing operation is not
 * exposed as a cross-site GET request.
 */
export async function POST(request: NextRequest) {
  const token = await getToken({
    req: request,
    secret: process.env.AUTH_SECRET,
  });

  const issuer = process.env.KEYCLOAK_ISSUER?.replace(/\/+$/, "");
  const clientId = process.env.KEYCLOAK_CLIENT_ID;
  const applicationBase = new URL(process.env.AUTH_URL || request.url);
  const returnUrl = new URL("/", applicationBase).toString();

  let destination = returnUrl;

  if (issuer) {
    const logoutUrl = new URL(
      `${issuer}/protocol/openid-connect/logout`,
    );

    if (typeof token?.idToken === "string" && token.idToken) {
      logoutUrl.searchParams.set("id_token_hint", token.idToken);
    }

    if (clientId) {
      logoutUrl.searchParams.set("client_id", clientId);
    }

    logoutUrl.searchParams.set("post_logout_redirect_uri", returnUrl);
    destination = logoutUrl.toString();
  }

  const response = NextResponse.redirect(destination, 303);

  // Auth.js uses different cookie names for HTTP and HTTPS deployments and
  // may split large JWT cookies into numbered chunks.
  for (const cookie of request.cookies.getAll()) {
    if (
      cookie.name.startsWith("authjs.session-token") ||
      cookie.name.startsWith("__Secure-authjs.session-token") ||
      cookie.name.startsWith("next-auth.session-token") ||
      cookie.name.startsWith("__Secure-next-auth.session-token")
    ) {
      response.cookies.delete(cookie.name);
    }
  }

  response.headers.set("Cache-Control", "no-store, max-age=0");
  return response;
}
