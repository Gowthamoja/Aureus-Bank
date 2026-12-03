import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

import { NextRequest, NextResponse } from "next/server";
import { connection } from "next/server";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

async function handleGET(request: NextRequest) {
  // This endpoint depends on the incoming user's session.
  // Tell Next.js to handle it at request time, not during prerendering.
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
        {
          status: 401,
          headers: {
            "Cache-Control": "no-store, max-age=0",
          },
        },
      );
    }

    const response = await fetch(
      `${API_BASE_URL}/api/v1/customers/me/pin/status`,
      {
        method: "GET",
        headers: {
          Authorization: `Bearer ${accessToken}`,
        },
        cache: "no-store",
      },
    );

    const responseText = await response.text();
    let responseData: unknown = null;

    if (responseText) {
      try {
        responseData = JSON.parse(responseText);
      } catch {
        responseData = { message: responseText };
      }
    }

    if (!response.ok) {
      return NextResponse.json(
        responseData || {
          message: "Unable to retrieve your transaction PIN status.",
        },
        {
          status: response.status,
          headers: {
            "Cache-Control": "no-store, max-age=0",
          },
        },
      );
    }

    return NextResponse.json(responseData, {
      status: 200,
      headers: {
        "Cache-Control": "no-store, max-age=0",
      },
    });
  } catch (error) {
    console.error("Transaction PIN status request failed:", error);

    return NextResponse.json(
      {
        message:
          "Unable to retrieve your transaction PIN status. Please try again.",
      },
      {
        status: 500,
        headers: {
          "Cache-Control": "no-store, max-age=0",
        },
      },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
