import { connection } from "next/server";
import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

type RouteContext = {
  params: Promise<{ path: string[] }>;
};

function getAccessToken(request: NextRequest) {
  return getKeycloakAccessToken(request);
}

async function readResponse(response: Response) {
  const text = await response.text();

  if (!text) return null;

  try {
    return JSON.parse(text) as unknown;
  } catch {
    return { message: text };
  }
}

function isAllowedRequest(path: string[], method: string): boolean {
  const joined = path.join("/");

  if (method === "GET") {
    return (
      [
        "fraud/review-queue",
        "compliance/alerts/dashboard",
        "compliance/alerts",
        "compliance/cases",
        "compliance/principal-officer/escalated",
        "compliance/principal-officer/str-reports",
        "compliance/aml-outbox/summary",
        "compliance/aml-outbox/failed",
        "audit-logs",
      ].includes(joined) ||
      /^employees\/[0-9a-fA-F-]{36}$/.test(joined) ||
      /^compliance\/alerts\/[0-9a-fA-F-]{36}$/.test(joined) ||
      /^compliance\/cases\/[0-9a-fA-F-]{36}$/.test(joined) ||
      /^compliance\/principal-officer\/[0-9a-fA-F-]{36}$/.test(joined) ||
      /^compliance\/principal-officer\/str-reports\/[0-9a-fA-F-]{36}$/.test(joined)
    );
  }

  if (method === "POST") {
    return /^compliance\/aml-outbox\/[0-9a-fA-F-]{36}\/retry$/.test(joined);
  }

  return false;
}

async function proxyRequest(
  request: NextRequest,
  context: RouteContext,
  method: "GET" | "POST",
) {
  await connection();

  try {
    const { path } = await context.params;

    if (!Array.isArray(path) || !isAllowedRequest(path, method)) {
      return NextResponse.json(
        { message: "This administrator API operation is not available." },
        { status: 404, headers: { "Cache-Control": "no-store" } },
      );
    }

    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: { "Cache-Control": "no-store" } },
      );
    }

    const query = request.nextUrl.searchParams.toString();
    const targetUrl = `${API_BASE_URL}/api/v1/${path.join("/")}${query ? `?${query}` : ""}`;

    const headers: Record<string, string> = {
      Authorization: `Bearer ${accessToken}`,
    };

    let body: string | undefined;

    if (method === "POST") {
      headers["Content-Type"] = "application/json";

      if (path[path.length - 1] === "reject") {
        const payload = await request.json().catch(() => ({}));
        const reason =
          typeof payload?.reason === "string" ? payload.reason.trim() : "";

        if (!reason) {
          return NextResponse.json(
            { message: "A rejection reason is required." },
            { status: 400 },
          );
        }

        body = JSON.stringify({ reason });
      }
    }

    const response = await fetch(targetUrl, {
      method,
      headers,
      ...(body ? { body } : {}),
      cache: "no-store",
    });

    return NextResponse.json(await readResponse(response) ?? {}, {
      status: response.status,
      headers: { "Cache-Control": "no-store, max-age=0" },
    });
  } catch (error) {
    console.error("Administrator API proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to complete the administrator request. Please try again." },
      { status: 500, headers: { "Cache-Control": "no-store" } },
    );
  }
}

async function handleGET(request: NextRequest, context: RouteContext) {
  return proxyRequest(request, context, "GET");
}

async function handlePOST(request: NextRequest, context: RouteContext) {
  return proxyRequest(request, context, "POST");
}

export const GET = withKeycloakAuth(handleGET);
export const POST = withKeycloakAuth(handlePOST);
