import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

const NO_STORE_HEADERS = {
  "Cache-Control": "no-store, max-age=0",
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

function unauthorizedResponse() {
  return NextResponse.json(
    { message: "Your session has expired. Please sign in again." },
    {
      status: 401,
      headers: NO_STORE_HEADERS,
    },
  );
}

async function handleGET(request: NextRequest) {
  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return unauthorizedResponse();
    }

    const response = await fetch(`${API_BASE_URL}/api/v1/accounts/me`, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
      cache: "no-store",
    });

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer accounts GET proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to retrieve your accounts. Please try again." },
      {
        status: 500,
        headers: NO_STORE_HEADERS,
      },
    );
  }
}

async function handlePOST(request: NextRequest) {
  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return unauthorizedResponse();
    }

    let body: unknown;

    try {
      body = await request.json();
    } catch {
      return NextResponse.json(
        { message: "Invalid request body." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (
      body === null ||
      typeof body !== "object" ||
      Array.isArray(body)
    ) {
      return NextResponse.json(
        { message: "A valid account application is required." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const accountType = (body as Record<string, unknown>).accountType;

    if (accountType !== "SAVINGS" && accountType !== "CURRENT") {
      return NextResponse.json(
        { message: "Select a valid account type." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const response = await fetch(`${API_BASE_URL}/api/v1/accounts`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ accountType }),
      cache: "no-store",
    });

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer account application proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to submit your account application. Please try again." },
      {
        status: 500,
        headers: NO_STORE_HEADERS,
      },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
export const POST = withKeycloakAuth(handlePOST);
