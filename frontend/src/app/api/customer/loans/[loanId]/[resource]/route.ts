import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

const NO_STORE_HEADERS = {
  "Cache-Control": "no-store, max-age=0",
};

const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

const ALLOWED_RESOURCES = new Set([
  "schedule",
  "repayments",
  "late-payment-charges",
]);

type RouteContext = {
  params: Promise<{
    loanId: string;
    resource: string;
  }>;
};

function getAccessToken(request: NextRequest): string | null {
  return getKeycloakAccessToken(request);
}

async function parseResponse(response: Response): Promise<unknown> {
  const text = await response.text();

  if (!text) {
    return {};
  }

  try {
    return JSON.parse(text);
  } catch {
    return { message: text };
  }
}

async function handleGET(
  request: NextRequest,
  context: RouteContext,
) {
  try {
    const { loanId, resource } = await context.params;

    if (
      !UUID_PATTERN.test(loanId) ||
      !ALLOWED_RESOURCES.has(resource)
    ) {
      return NextResponse.json(
        { message: "Requested loan resource was not found." },
        { status: 404, headers: NO_STORE_HEADERS },
      );
    }

    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: NO_STORE_HEADERS },
      );
    }

    const response = await fetch(
      `${API_BASE_URL}/api/v1/loans/${encodeURIComponent(loanId)}/${resource}`,
      {
        method: "GET",
        headers: {
          Authorization: `Bearer ${accessToken}`,
        },
        cache: "no-store",
      },
    );

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer loan details proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to retrieve the requested loan information. Please try again." },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
