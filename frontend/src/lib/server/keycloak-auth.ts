import { encode, getToken } from "next-auth/jwt";
import type { JWT } from "next-auth/jwt";
import { NextRequest, NextResponse } from "next/server";

const SESSION_MAX_AGE_SECONDS = 8 * 60 * 60;
const REFRESH_EARLY_WINDOW_MS = 60_000;
const COOKIE_CHUNK_SIZE = 3_800;
const API_NO_STORE_HEADERS = {
  "Cache-Control": "no-store, max-age=0",
};

type RefreshableToken = JWT & {
  accessToken?: string;
  refreshToken?: string;
  idToken?: string;
  accessTokenExpires?: number;
  error?: string;
};

type RefreshResult = {
  token: RefreshableToken;
  refreshed: boolean;
};

type RouteHandler<TContext> = (
  request: NextRequest,
  context: TContext,
) => Response | Promise<Response>;

/*
 * This map prevents duplicate refreshes inside one Node.js process. It is not
 * a distributed lock; see the Keycloak refresh-token rotation note below.
 */
const refreshRequests = new Map<string, Promise<RefreshableToken>>();
const requestAccessTokens = new WeakMap<NextRequest, string>();

function getCookieConfiguration(request: NextRequest) {
  const secure =
    process.env.AUTH_URL?.startsWith("https://") === true ||
    request.nextUrl.protocol === "https:";

  return {
    secure,
    name: secure
      ? "__Secure-authjs.session-token"
      : "authjs.session-token",
  };
}

async function performTokenRefresh(
  token: RefreshableToken,
): Promise<RefreshableToken> {
  const issuer = process.env.KEYCLOAK_ISSUER?.replace(/\/+$/, "");
  const clientId = process.env.KEYCLOAK_CLIENT_ID;
  const clientSecret = process.env.KEYCLOAK_CLIENT_SECRET;

  if (!issuer || !clientId || !clientSecret || !token.refreshToken) {
    console.error("Keycloak refresh is missing required server configuration or refresh credentials.");
    return { ...token, error: "RefreshTokenError" };
  }

  try {
    const response = await fetch(
      `${issuer}/protocol/openid-connect/token`,
      {
        method: "POST",
        headers: {
          "Content-Type": "application/x-www-form-urlencoded",
        },
        body: new URLSearchParams({
          grant_type: "refresh_token",
          client_id: clientId,
          client_secret: clientSecret,
          refresh_token: token.refreshToken,
        }),
        cache: "no-store",
      },
    );

    const payload: unknown = await response.json().catch(() => null);
    const refreshed =
      payload && typeof payload === "object"
        ? (payload as Record<string, unknown>)
        : {};

    if (
      !response.ok ||
      typeof refreshed.access_token !== "string" ||
      typeof refreshed.expires_in !== "number"
    ) {
      const message =
        typeof refreshed.error_description === "string"
          ? refreshed.error_description
          : typeof refreshed.error === "string"
            ? refreshed.error
            : `Keycloak token refresh failed (${response.status}).`;
      throw new Error(message);
    }

    return {
      ...token,
      accessToken: refreshed.access_token,
      accessTokenExpires: Date.now() + refreshed.expires_in * 1_000,
      // Keycloak may rotate refresh tokens. Always persist the replacement
      // when it is returned; retain the existing token only when omitted.
      refreshToken:
        typeof refreshed.refresh_token === "string"
          ? refreshed.refresh_token
          : token.refreshToken,
      error: undefined,
    };
  } catch (error) {
    console.error("Keycloak access-token refresh failed:", error);
    return { ...token, error: "RefreshTokenError" };
  }
}

export async function refreshKeycloakJwt(
  token: RefreshableToken,
): Promise<RefreshableToken> {
  const refreshToken = token.refreshToken;

  if (!refreshToken) {
    return { ...token, error: "RefreshTokenError" };
  }

  const existing = refreshRequests.get(refreshToken);
  if (existing) return existing;

  const pending = performTokenRefresh(token);
  refreshRequests.set(refreshToken, pending);

  try {
    return await pending;
  } finally {
    if (refreshRequests.get(refreshToken) === pending) {
      refreshRequests.delete(refreshToken);
    }
  }
}

async function resolveToken(
  request: NextRequest,
): Promise<RefreshResult | null> {
  const secret = process.env.AUTH_SECRET;
  if (!secret) {
    console.error("AUTH_SECRET is not configured.");
    return null;
  }

  const cookie = getCookieConfiguration(request);
  const token = (await getToken({
    req: request,
    secret,
    cookieName: cookie.name,
    secureCookie: cookie.secure,
  })) as RefreshableToken | null;

  if (!token || token.error === "RefreshTokenError") return null;

  const accessTokenIsUsable =
    typeof token.accessToken === "string" &&
    token.accessToken.length > 0 &&
    typeof token.accessTokenExpires === "number" &&
    Date.now() < token.accessTokenExpires - REFRESH_EARLY_WINDOW_MS;

  if (accessTokenIsUsable) {
    return { token, refreshed: false };
  }

  const refreshedToken = await refreshKeycloakJwt(token);

  if (
    refreshedToken.error === "RefreshTokenError" ||
    typeof refreshedToken.accessToken !== "string" ||
    !refreshedToken.accessToken
  ) {
    return null;
  }

  return { token: refreshedToken, refreshed: true };
}

async function persistRefreshedSession(
  request: NextRequest,
  response: Response,
  token: RefreshableToken,
): Promise<NextResponse> {
  const secret = process.env.AUTH_SECRET;
  if (!secret) return NextResponse.json({ message: "Authentication configuration error." }, { status: 500 });

  const cookie = getCookieConfiguration(request);
  const encoded = await encode({
    token,
    secret,
    salt: cookie.name,
    maxAge: SESSION_MAX_AGE_SECONDS,
  });

  const nextResponse =
    response instanceof NextResponse
      ? response
      : new NextResponse(response.body, {
          status: response.status,
          statusText: response.statusText,
          headers: response.headers,
        });

  // Remove stale chunks from the incoming cookie before writing the newly
  // encoded session. Auth.js uses numbered chunks for large session cookies.
  for (const existingCookie of request.cookies.getAll()) {
    if (
      existingCookie.name === cookie.name ||
      existingCookie.name.startsWith(`${cookie.name}.`)
    ) {
      nextResponse.cookies.delete(existingCookie.name);
    }
  }

  const options = {
    httpOnly: true,
    secure: cookie.secure,
    sameSite: "lax" as const,
    path: "/",
    maxAge: SESSION_MAX_AGE_SECONDS,
  };

  if (encoded.length <= COOKIE_CHUNK_SIZE) {
    nextResponse.cookies.set(cookie.name, encoded, options);
  } else {
    let chunkIndex = 0;
    for (let offset = 0; offset < encoded.length; offset += COOKIE_CHUNK_SIZE) {
      nextResponse.cookies.set(
        `${cookie.name}.${chunkIndex}`,
        encoded.slice(offset, offset + COOKIE_CHUNK_SIZE),
        options,
      );
      chunkIndex += 1;
    }
  }

  nextResponse.headers.set("Cache-Control", "no-store, max-age=0");
  return nextResponse;
}

/**
 * Wrap an authenticated App Router endpoint. The wrapper refreshes Keycloak
 * credentials when needed and persists the refreshed encrypted Auth.js JWT
 * cookie on the endpoint response.
 */

type DefaultRouteContext = {
  params: Promise<unknown>;
};

export function withKeycloakAuth<
  TContext = DefaultRouteContext,
>(
  handler: RouteHandler<TContext>,
) {
  return async (
    request: NextRequest,
    context: TContext,
  ): Promise<Response> => {
    const result = await resolveToken(request);

    if (!result) {
      return NextResponse.json(
        {
          message:
            "Your session has expired. Please sign in again.",
        },
        {
          status: 401,
          headers: API_NO_STORE_HEADERS,
        },
      );
    }

    requestAccessTokens.set(
      request,
      result.token.accessToken!,
    );

    try {
      const response = await handler(request, context);

      if (!result.refreshed) {
        return response;
      }

      return await persistRefreshedSession(
        request,
        response,
        result.token,
      );
    } finally {
      requestAccessTokens.delete(request);
    }
  };
}

/** Retrieve the access token established by withKeycloakAuth for this request. */
export function getKeycloakAccessToken(
  request: NextRequest,
): string | null {
  return requestAccessTokens.get(request) ?? null;
}
