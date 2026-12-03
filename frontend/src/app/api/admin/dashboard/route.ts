import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

import { connection } from "next/server";
import { NextRequest, NextResponse } from "next/server";

const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";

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
        { status: 401 },
      );
    }

    const response = await fetch(
      `${API_BASE_URL.replace(/\/+$/, "")}/api/v1/analytics/dashboard`,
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
          message: "Unable to retrieve dashboard analytics.",
        },
        { status: response.status },
      );
    }

    return NextResponse.json(responseData, {
      status: 200,
      headers: {
        "Cache-Control": "no-store, max-age=0",
      },
    });
  } catch (error) {
    console.error("Admin dashboard request failed:", error);

    return NextResponse.json(
      { message: "Unable to load dashboard analytics. Please try again." },
      { status: 500 },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
