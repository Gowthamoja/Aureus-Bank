import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

const NO_STORE_HEADERS = {
  "Cache-Control": "no-store, max-age=0",
};

const ALLOWED_LOAN_TYPES = [
  "PERSONAL",
  "HOME",
  "VEHICLE",
  "BUSINESS",
] as const;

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

function unauthorizedResponse() {
  return NextResponse.json(
    { message: "Your session has expired. Please sign in again." },
    {
      status: 401,
      headers: NO_STORE_HEADERS,
    },
  );
}

async function handleGET(request: NextRequest) {
  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return unauthorizedResponse();
    }

    const response = await fetch(`${API_BASE_URL}/api/v1/loans/me`, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
      cache: "no-store",
    });

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer loans GET proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to retrieve your loans. Please try again." },
      {
        status: 500,
        headers: NO_STORE_HEADERS,
      },
    );
  }
}

async function handlePOST(request: NextRequest) {
  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return unauthorizedResponse();
    }

    let body: unknown;

    try {
      body = await request.json();
    } catch {
      return NextResponse.json(
        { message: "Invalid request body." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (
      body === null ||
      typeof body !== "object" ||
      Array.isArray(body)
    ) {
      return NextResponse.json(
        { message: "A valid loan application is required." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const input = body as Record<string, unknown>;

    const loanType = input.loanType;
    const accountId = input.accountId;
    const requestedAmount = input.requestedAmount;
    const tenureMonths = input.tenureMonths;
    const purpose = input.purpose;

    if (
      typeof loanType !== "string" ||
      !ALLOWED_LOAN_TYPES.includes(
        loanType as (typeof ALLOWED_LOAN_TYPES)[number],
      )
    ) {
      return NextResponse.json(
        { message: "Select a valid loan type." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (
      typeof accountId !== "string" ||
      !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
        accountId,
      )
    ) {
      return NextResponse.json(
        { message: "Select a valid disbursement account." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const amountText =
      typeof requestedAmount === "number" &&
      Number.isFinite(requestedAmount)
        ? String(requestedAmount)
        : typeof requestedAmount === "string"
          ? requestedAmount.trim()
          : "";

    if (!/^\d{1,17}(?:\.\d{1,2})?$/.test(amountText)) {
      return NextResponse.json(
        {
          message:
            "Enter a valid loan amount with no more than two decimal places.",
        },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (Number(amountText) < 1) {
      return NextResponse.json(
        { message: "The requested loan amount must be at least ₹1." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (
      typeof tenureMonths !== "number" ||
      !Number.isInteger(tenureMonths) ||
      tenureMonths < 1
    ) {
      return NextResponse.json(
        { message: "Enter a valid loan tenure." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (
      purpose !== undefined &&
      purpose !== null &&
      (typeof purpose !== "string" || purpose.length > 500)
    ) {
      return NextResponse.json(
        { message: "Loan purpose cannot exceed 500 characters." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const payload = {
      loanType,
      accountId,
      requestedAmount: amountText,
      tenureMonths,
      ...(typeof purpose === "string" && purpose.trim()
        ? { purpose: purpose.trim() }
        : {}),
    };

    const response = await fetch(`${API_BASE_URL}/api/v1/loans`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(payload),
      cache: "no-store",
    });

    const data = await parseResponse(response);

    return NextResponse.json(data, {
      status: response.status,
      headers: NO_STORE_HEADERS,
    });
  } catch (error) {
    console.error("Customer loan application proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to submit your loan application. Please try again." },
      {
        status: 500,
        headers: NO_STORE_HEADERS,
      },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
export const POST = withKeycloakAuth(handlePOST);
