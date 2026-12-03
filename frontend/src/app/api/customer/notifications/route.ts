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

    const response = await fetch(
      `${API_BASE_URL}/api/v1/notifications/me`,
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
    console.error("Customer notifications proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to retrieve your notifications. Please try again." },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
