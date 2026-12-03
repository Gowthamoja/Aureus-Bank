import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

import { NextRequest, NextResponse } from "next/server";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

async function handlePOST(request: NextRequest) {
  try {
    const token = { accessToken: getKeycloakAccessToken(request) };

    const accessToken = token?.accessToken;

    if (typeof accessToken !== "string" || !accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401 },
      );
    }

    let payload: unknown;

    try {
      payload = await request.json();
    } catch {
      return NextResponse.json(
        { message: "Invalid request body." },
        { status: 400 },
      );
    }

    if (
      typeof payload !== "object" ||
      payload === null ||
      !("pin" in payload) ||
      typeof payload.pin !== "string" ||
      !/^\d{6}$/.test(payload.pin)
    ) {
      return NextResponse.json(
        { message: "Transaction PIN must contain exactly 6 digits." },
        { status: 400 },
      );
    }

    const response = await fetch(
      `${API_BASE_URL}/api/v1/customers/me/pin`,
      {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${accessToken}`,
        },
        body: JSON.stringify({ pin: payload.pin }),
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
          message: "Unable to configure your transaction PIN.",
        },
        { status: response.status },
      );
    }

    return NextResponse.json(
      responseData || {
        message: "Transaction PIN configured successfully.",
      },
      {
        status: 200,
        headers: {
          "Cache-Control": "no-store, max-age=0",
        },
      },
    );
  } catch (error) {
    console.error("Transaction PIN setup request failed:", error);

    return NextResponse.json(
      {
        message:
          "Unable to configure your transaction PIN. Please try again.",
      },
      { status: 500 },
    );
  }
}

export const POST = withKeycloakAuth(handlePOST);
