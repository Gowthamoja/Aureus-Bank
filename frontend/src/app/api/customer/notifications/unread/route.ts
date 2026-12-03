import { connection } from "next/server";
import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

const NO_STORE_HEADERS = {
  "Cache-Control": "no-store, max-age=0",
};

async function handleGET(request: NextRequest) {
  await connection();

  try {
    const token = { accessToken: getKeycloakAccessToken(request) };

    const accessToken = token?.accessToken;

    if (
      typeof accessToken !== "string" ||
      !accessToken
    ) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: NO_STORE_HEADERS },
      );
    }

    const response = await fetch(
      `${API_BASE_URL}/api/v1/notifications/me/unread`,
      {
        method: "GET",
        headers: {
          Authorization: `Bearer ${accessToken}`,
        },
        cache: "no-store",
      },
    );

    const text = await response.text();

    let data: unknown = {};

    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = { message: text };
      }
    }

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer unread notifications proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to retrieve unread notifications. Please try again." },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
