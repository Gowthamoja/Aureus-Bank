import { connection } from "next/server";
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

type RouteContext = {
  params: Promise<{
    notificationId: string;
  }>;
};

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

async function handlePATCH(
  request: NextRequest,
  context: RouteContext,
) {
  try {
    const { notificationId } = await context.params;

    if (!UUID_PATTERN.test(notificationId)) {
      return NextResponse.json(
        { message: "Invalid notification identifier." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    await connection();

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
      `${API_BASE_URL}/api/v1/notifications/${encodeURIComponent(notificationId)}/read`,
      {
        method: "PATCH",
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
    console.error("Mark notification as read proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to update the notification. Please try again." },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const PATCH = withKeycloakAuth(handlePATCH);
