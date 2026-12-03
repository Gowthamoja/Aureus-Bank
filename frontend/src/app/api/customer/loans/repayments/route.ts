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
        { message: "Invalid repayment request body." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    if (
      body === null ||
      typeof body !== "object" ||
      Array.isArray(body)
    ) {
      return NextResponse.json(
        { message: "A valid repayment request is required." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    const input = body as Record<string, unknown>;

    const loanId = input.loanId;
    const accountId = input.accountId;
    const repaymentMode = input.repaymentMode ?? "EMI";
    const transactionPin = input.transactionPin;

    if (
      typeof loanId !== "string" ||
      !UUID_PATTERN.test(loanId) ||
      typeof accountId !== "string" ||
      !UUID_PATTERN.test(accountId)
    ) {
      return NextResponse.json(
        { message: "Provide valid loan and account identifiers." },
        { status: 400, headers: NO_STORE_HEADERS },
      );
    }

    if (
      repaymentMode !== "EMI" &&
      repaymentMode !== "FORECLOSURE"
    ) {
      return NextResponse.json(
        { message: "Select a valid repayment mode." },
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

    const response = await fetch(
      `${API_BASE_URL}/api/v1/loans/repayments`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json",
          "Idempotency-Key": idempotencyKey,
        },
        body: JSON.stringify({
          loanId,
          accountId,
          repaymentMode,
          transactionPin,
        }),
        cache: "no-store",
      },
    );

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer loan repayment proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to process your loan repayment. Please try again." },
      { status: 500, headers: NO_STORE_HEADERS },
    );
  }
}

export const POST = withKeycloakAuth(handlePOST);
