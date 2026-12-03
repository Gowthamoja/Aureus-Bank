import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

type RouteContext = { params: Promise<{ path: string[] }> };
const UUID = "[0-9a-fA-F-]{36}";

function isAllowedRequest(path: string[], method: string) {
  const joined = path.join("/");

  if (method === "GET") {
    return [
      "kyc/submissions",
      "fraud/review-queue",
      "fraud/register",
      "loans/staff/delinquency",
      "loans/staff/applications",
      "accounts/staff/applications",
      "accounts/staff/accounts",
      "customers/staff/lookup",
      "notifications/me",
      "notifications/me/unread",
      "compliance/alerts",
      "compliance/alerts/dashboard",
      "compliance/cases",
      "compliance/cases/submitted-by-me",
      "compliance/principal-officer/cases/escalated",
      "compliance/principal-officer/cases/decided",
      "compliance/principal-officer/escalated",
      "compliance/principal-officer/str-reports",
    ].includes(joined) ||
      new RegExp(`^kyc/submissions/${UUID}$`).test(joined) ||
      new RegExp(`^kyc/submissions/${UUID}/document$`).test(joined) ||
      new RegExp(`^fraud/review-queue$`).test(joined) ||
      new RegExp(`^fraud/register$`).test(joined) ||
      new RegExp(`^fraud/review-queue/${UUID}/investigation$`).test(joined) ||
      new RegExp(`^loans/staff/applications/${UUID}$`).test(joined) ||
      new RegExp(`^accounts/staff/accounts/${UUID}$`).test(joined) ||
      new RegExp(`^customers/staff/${UUID}$`).test(joined) ||
      new RegExp(`^loans/staff/${UUID}/recovery-actions$`).test(joined) ||
      new RegExp(`^compliance/alerts/${UUID}$`).test(joined) ||
      new RegExp(`^compliance/cases/${UUID}$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/cases/${UUID}$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/${UUID}$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/str-reports/${UUID}$`).test(joined) ||
      new RegExp(`^transactions/account/[0-9]{8,24}$`).test(joined);
  }

  if (method === "POST") {
    return (
      new RegExp(`^kyc/submissions/${UUID}/review$`).test(joined) ||
      new RegExp(`^fraud/review-queue/${UUID}/(approve|reject)$`).test(joined) ||
      new RegExp(`^loans/${UUID}/(start-review|review|disburse)$`).test(joined) ||
      new RegExp(`^accounts/${UUID}/(review|status)$`).test(joined) ||
      new RegExp(`^transactions/(deposit|withdraw)$`).test(joined) ||
      new RegExp(`^customers/${UUID}/pin/(reset|unlock)$`).test(joined) ||
      new RegExp(`^loans/staff/${UUID}/(recovery-actions|default)$`).test(joined) ||
      new RegExp(`^compliance/alerts/${UUID}/(investigate|escalate|close|dismiss)$`).test(joined) ||
      new RegExp(`^compliance/cases/${UUID}/(assignment|notes|escalate)$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/cases/${UUID}/(decision|str-reports)$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/${UUID}/(decision|str-reports)$`).test(joined)
    );
  }

  if (method === "PATCH") {
    return new RegExp(`^notifications/${UUID}/read$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/str-reports/${UUID}/(prepare|submit)$`).test(joined) ||
      new RegExp(`^compliance/principal-officer/cases/str-reports/${UUID}/(prepare|submit)$`).test(joined);
  }

  return false;
}

async function proxy(
  request: NextRequest,
  context: RouteContext,
  method: "GET" | "POST" | "PATCH",
) {
  try {
    const { path } = await context.params;
    if (!Array.isArray(path) || !isAllowedRequest(path, method)) {
      return NextResponse.json(
        { message: "This employee API operation is not available." },
        { status: 404, headers: { "Cache-Control": "no-store" } },
      );
    }

    const accessToken = getKeycloakAccessToken(request);
    if (!accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: { "Cache-Control": "no-store" } },
      );
    }

    const query = request.nextUrl.searchParams.toString();
    const targetUrl = `${API_BASE_URL}/api/v1/${path.join("/")}${query ? `?${query}` : ""}`;
    const headers = new Headers({ Authorization: `Bearer ${accessToken}` });

    const incomingContentType = request.headers.get("content-type");
    if (incomingContentType) headers.set("Content-Type", incomingContentType);
    // Teller requests require the idempotency key to reach the transaction service.
    const idempotencyKey = request.headers.get("Idempotency-Key");
    if (idempotencyKey) headers.set("Idempotency-Key", idempotencyKey);

    const body = method === "GET" ? undefined : await request.arrayBuffer();
    const upstream = await fetch(targetUrl, {
      method,
      headers,
      ...(body && body.byteLength > 0 ? { body } : {}),
      cache: "no-store",
    });

    const contentType = upstream.headers.get("content-type") || "";
    const responseHeaders = new Headers({
      "Cache-Control": "no-store, max-age=0",
    });

    if (contentType) responseHeaders.set("Content-Type", contentType);
    const disposition = upstream.headers.get("content-disposition");
    if (disposition) responseHeaders.set("Content-Disposition", disposition);

    // KYC documents are binary resources. Preserve the upstream stream and
    // content type instead of attempting to JSON-encode the document.
    if (contentType.includes("application/json") || contentType.includes("+json") || !contentType) {
      const raw = await upstream.text();
      if (!raw) {
        return new NextResponse(null, {
          status: upstream.status,
          headers: responseHeaders,
        });
      }

      try {
        return NextResponse.json(JSON.parse(raw) as unknown, {
          status: upstream.status,
          headers: responseHeaders,
        });
      } catch {
        return NextResponse.json({ message: raw }, {
          status: upstream.status,
          headers: responseHeaders,
        });
      }
    }

    return new NextResponse(upstream.body, {
      status: upstream.status,
      headers: responseHeaders,
    });
  } catch (error) {
    console.error("Employee API proxy failed:", error);
    return NextResponse.json(
      { message: "Unable to complete the employee request. Please try again." },
      { status: 500, headers: { "Cache-Control": "no-store" } },
    );
  }
}

export const GET = withKeycloakAuth((request, context: RouteContext) =>
  proxy(request, context, "GET"),
);
export const POST = withKeycloakAuth((request, context: RouteContext) =>
  proxy(request, context, "POST"),
);
export const PATCH = withKeycloakAuth((request, context: RouteContext) =>
  proxy(request, context, "PATCH"),
);