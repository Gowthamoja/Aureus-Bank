import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

const NO_STORE_HEADERS = { "Cache-Control": "no-store, max-age=0" };

async function parseResponse(response: Response): Promise<unknown> {
  const text = await response.text();
  if (!text) return {};
  try { return JSON.parse(text); } catch { return { message: text }; }
}

async function handlePOST(request: NextRequest) {
  try {
    const accessToken = getKeycloakAccessToken(request);
    if (!accessToken) {
      return NextResponse.json({ message: "Your session has expired. Please sign in again." }, { status: 401, headers: NO_STORE_HEADERS });
    }

    const idempotencyKey = request.headers.get("Idempotency-Key");
    if (!idempotencyKey?.trim() || idempotencyKey.length > 100) {
      return NextResponse.json({ message: "A valid Idempotency-Key header is required." }, { status: 400, headers: NO_STORE_HEADERS });
    }

    let body: unknown;
    try { body = await request.json(); } catch {
      return NextResponse.json({ message: "Invalid withdrawal request body." }, { status: 400, headers: NO_STORE_HEADERS });
    }

    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return NextResponse.json({ message: "A valid withdrawal request is required." }, { status: 400, headers: NO_STORE_HEADERS });
    }

    const input = body as Record<string, unknown>;
    const accountNumber = input.accountNumber;
    const transactionPin = input.transactionPin;
    const amount = typeof input.amount === "number" && Number.isFinite(input.amount)
      ? String(input.amount)
      : typeof input.amount === "string" ? input.amount.trim() : "";

    if (typeof accountNumber !== "string" || !accountNumber.trim()) {
      return NextResponse.json({ message: "Select a valid account." }, { status: 400, headers: NO_STORE_HEADERS });
    }
    if (!/^\d{1,17}(?:\.\d{1,2})?$/.test(amount) || Number(amount) < 0.01) {
      return NextResponse.json({ message: "Enter a valid withdrawal amount with up to two decimal places." }, { status: 400, headers: NO_STORE_HEADERS });
    }
    if (typeof transactionPin !== "string" || !/^\d{6}$/.test(transactionPin)) {
      return NextResponse.json({ message: "Transaction PIN must contain exactly six digits." }, { status: 400, headers: NO_STORE_HEADERS });
    }

    // Only customer fields are forwarded. Teller identity-verification fields
    // are intentionally never accepted by this customer-facing proxy.
    const response = await fetch(`${API_BASE_URL}/api/v1/transactions/withdraw`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
        "Idempotency-Key": idempotencyKey,
      },
      body: JSON.stringify({
        accountNumber: accountNumber.trim(),
        amount,
        transactionPin,
      }),
      cache: "no-store",
    });

    return NextResponse.json(await parseResponse(response), { status: response.status, headers: NO_STORE_HEADERS });
  } catch (error) {
    console.error("Customer withdrawal proxy failed:", error);
    return NextResponse.json({ message: "Unable to process your withdrawal. Please try again." }, { status: 500, headers: NO_STORE_HEADERS });
  }
}

export const POST = withKeycloakAuth(handlePOST);
