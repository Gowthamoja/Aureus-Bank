import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

import { connection, NextRequest, NextResponse } from "next/server";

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

async function handleGET(request: NextRequest) {
  await connection();

  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: NO_STORE_HEADERS },
      );
    }

    const rawPage = request.nextUrl.searchParams.get("page") ?? "0";
    const rawSize = request.nextUrl.searchParams.get("size") ?? "10";

    if (!/^\d+$/.test(rawPage) || !/^\d+$/.test(rawSize)) {
      return NextResponse.json(
        { message: "Invalid transaction pagination parameters." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    const page = Number(rawPage);
    const size = Number(rawSize);

    if (
      !Number.isSafeInteger(page) ||
      page < 0 ||
      !Number.isSafeInteger(size) ||
      size < 1 ||
      size > 100
    ) {
      return NextResponse.json(
        {
          message:
            "Page must be non-negative and size must be between 1 and 100.",
        },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    const query = new URLSearchParams({
      page: String(page),
      size: String(size),
    });

    const response = await fetch(
      `${API_BASE_URL}/api/v1/transactions/me?${query.toString()}`,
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
    console.error("Customer transaction history proxy failed:", error);

    return NextResponse.json(
      {
        message:
          "Unable to retrieve your transaction history. Please try again.",
      },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
