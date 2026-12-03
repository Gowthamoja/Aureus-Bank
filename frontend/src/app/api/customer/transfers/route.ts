import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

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

async function handlePOST(request: NextRequest) {
  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401, headers: NO_STORE_HEADERS },
      );
    }

    const idempotencyKey = request.headers.get("Idempotency-Key");

    if (
      !idempotencyKey ||
      !idempotencyKey.trim() ||
      idempotencyKey.length > 128
    ) {
      return NextResponse.json(
        { message: "A valid Idempotency-Key header is required." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    let body: unknown;

    try {
      body = await request.json();
    } catch {
      return NextResponse.json(
        { message: "Invalid transfer request body." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    if (
      body === null ||
      typeof body !== "object" ||
      Array.isArray(body)
    ) {
      return NextResponse.json(
        { message: "A valid transfer request is required." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    const input = body as Record<string, unknown>;

    const fromAccountNumber = input.fromAccountNumber;
    const toAccountNumber = input.toAccountNumber;
    const amount = input.amount;
    const transactionPin = input.transactionPin;

    if (
      typeof fromAccountNumber !== "string" ||
      !fromAccountNumber.trim() ||
      typeof toAccountNumber !== "string" ||
      !toAccountNumber.trim()
    ) {
      return NextResponse.json(
        { message: "Provide valid source and destination account numbers." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    if (fromAccountNumber.trim() === toAccountNumber.trim()) {
      return NextResponse.json(
        { message: "Source and destination accounts must be different." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    const amountText =
      typeof amount === "number" && Number.isFinite(amount)
        ? String(amount)
        : typeof amount === "string"
          ? amount.trim()
          : "";

    if (
      !/^\d{1,17}(?:\.\d{1,2})?$/.test(amountText) ||
      Number(amountText) < 0.01
    ) {
      return NextResponse.json(
        { message: "Enter a valid transfer amount with up to two decimal places." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    if (
      typeof transactionPin !== "string" ||
      !/^\d{6}$/.test(transactionPin)
    ) {
      return NextResponse.json(
        { message: "Transaction PIN must contain exactly six digits." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    const payload = {
      fromAccountNumber: fromAccountNumber.trim(),
      toAccountNumber: toAccountNumber.trim(),
      amount: amountText,
      transactionPin,
    };

    const response = await fetch(
      `${API_BASE_URL}/api/v1/transactions/transfer`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json",
          "Idempotency-Key": idempotencyKey,
        },
        body: JSON.stringify(payload),
        cache: "no-store",
      },
    );

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer transfer proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to process your transfer. Please try again." },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const POST = withKeycloakAuth(handlePOST);
