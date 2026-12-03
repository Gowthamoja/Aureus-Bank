import { connection } from "next/server";
import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

function getAccessToken(request: NextRequest) {
  return getKeycloakAccessToken(request);
}

async function readResponse(response: Response) {
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text) as unknown;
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
        { status: 401, headers: { "Cache-Control": "no-store" } },
      );
    }

    const incoming = request.nextUrl.searchParams;
    const query = new URLSearchParams({
      page: incoming.get("page") || "0",
      size: incoming.get("size") || "10",
    });
    const search = incoming.get("search");
    if (search?.trim()) query.set("search", search.trim());

    const response = await fetch(
      `${API_BASE_URL}/api/v1/employees?${query.toString()}`,
      {
        method: "GET",
        headers: { Authorization: `Bearer ${accessToken}` },
        cache: "no-store",
      },
    );

    return NextResponse.json(await readResponse(response) ?? {}, {
      status: response.status,
      headers: { "Cache-Control": "no-store, max-age=0" },
    });
  } catch (error) {
    console.error("Employee listing proxy failed:", error);
    return NextResponse.json(
      { message: "Unable to retrieve employees. Please try again." },
      { status: 500, headers: { "Cache-Control": "no-store" } },
    );
  }
}

async function handlePOST(request: NextRequest) {
  await connection();

  try {
    const accessToken = await getAccessToken(request);
    if (!accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: { "Cache-Control": "no-store" } },
      );
    }

    let payload: unknown;
    try {
      payload = await request.json();
    } catch {
      return NextResponse.json({ message: "Invalid request body." }, { status: 400 });
    }

    const response = await fetch(`${API_BASE_URL}/api/v1/employees`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${accessToken}`,
      },
      body: JSON.stringify(payload),
      cache: "no-store",
    });

    return NextResponse.json(await readResponse(response) ?? {}, {
      status: response.status,
      headers: { "Cache-Control": "no-store, max-age=0" },
    });
  } catch (error) {
    console.error("Employee creation proxy failed:", error);
    return NextResponse.json(
      { message: "Unable to create employee. Please try again." },
      { status: 500, headers: { "Cache-Control": "no-store" } },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
export const POST = withKeycloakAuth(handlePOST);
