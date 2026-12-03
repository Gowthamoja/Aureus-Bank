import { connection } from "next/server";
import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

type RouteContext = {
  params: Promise<{ employeeId: string }>;
};

async function handlePATCH(request: NextRequest, context: RouteContext) {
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
        { status: 401, headers: { "Cache-Control": "no-store" } },
      );
    }

    const { employeeId } = await context.params;
    if (!/^[0-9a-fA-F-]{36}$/.test(employeeId)) {
      return NextResponse.json({ message: "Invalid employee ID." }, { status: 400 });
    }

    let payload: unknown;
    try {
      payload = await request.json();
    } catch {
      return NextResponse.json({ message: "Invalid request body." }, { status: 400 });
    }

    const status =
      typeof payload === "object" && payload !== null && "status" in payload
        ? payload.status
        : null;

    if (status !== "ACTIVE" && status !== "INACTIVE") {
      return NextResponse.json(
        { message: "Status must be ACTIVE or INACTIVE." },
        { status: 400 },
      );
    }

    const response = await fetch(
      `${API_BASE_URL}/api/v1/employees/${encodeURIComponent(employeeId)}/status`,
      {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${accessToken}`,
        },
        body: JSON.stringify({ status }),
        cache: "no-store",
      },
    );

    const text = await response.text();
    let data: unknown = null;
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = { message: text };
      }
    }

    return NextResponse.json(data ?? {}, {
      status: response.status,
      headers: { "Cache-Control": "no-store, max-age=0" },
    });
  } catch (error) {
    console.error("Employee status proxy failed:", error);
    return NextResponse.json(
      { message: "Unable to update employee status. Please try again." },
      { status: 500, headers: { "Cache-Control": "no-store" } },
    );
  }
}

export const PATCH = withKeycloakAuth(handlePATCH);
