import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080"
).replace(/\/+$/, "");

const NO_STORE_HEADERS = {
  "Cache-Control": "no-store, max-age=0",
};

const ALLOWED_DOCUMENT_TYPES = [
  "PASSPORT",
  "DRIVING_LICENSE",
  "VOTER_ID",
] as const;

const ALLOWED_FILE_TYPES = [
  "application/pdf",
  "image/jpeg",
  "image/png",
];

const ALLOWED_FILE_EXTENSIONS = [".pdf", ".jpg", ".jpeg", ".png"];

function extensionMatchesMimeType(extension: string, mimeType: string) {
  if (mimeType === "application/pdf") return extension === ".pdf";
  if (mimeType === "image/jpeg") return extension === ".jpg" || extension === ".jpeg";
  if (mimeType === "image/png") return extension === ".png";
  return false;
}
const MAX_FILE_SIZE = 5 * 1024 * 1024;

function hasMatchingFileSignature(bytes: Uint8Array, mimeType: string): boolean {
  if (mimeType === "application/pdf") {
    return (
      bytes.length >= 5 &&
      bytes[0] === 0x25 &&
      bytes[1] === 0x50 &&
      bytes[2] === 0x44 &&
      bytes[3] === 0x46 &&
      bytes[4] === 0x2d
    );
  }

  if (mimeType === "image/jpeg") {
    return (
      bytes.length >= 3 &&
      bytes[0] === 0xff &&
      bytes[1] === 0xd8 &&
      bytes[2] === 0xff
    );
  }

  if (mimeType === "image/png") {
    return (
      bytes.length >= 8 &&
      bytes[0] === 0x89 &&
      bytes[1] === 0x50 &&
      bytes[2] === 0x4e &&
      bytes[3] === 0x47 &&
      bytes[4] === 0x0d &&
      bytes[5] === 0x0a &&
      bytes[6] === 0x1a &&
      bytes[7] === 0x0a
    );
  }

  return false;
}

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


function hideDocumentNumbers(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(hideDocumentNumbers);
  }

  if (value && typeof value === "object") {
    return Object.fromEntries(
      Object.entries(value as Record<string, unknown>)
        .filter(([key]) => key.toLowerCase().replace(/[_-]/g, "") !== "documentnumber")
        .map(([key, nestedValue]) => [key, hideDocumentNumbers(nestedValue)]),
    );
  }

  return value;
}

async function forwardKycRequest(
  accessToken: string,
  path: string,
  init: RequestInit = {},
) {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...init,
    headers: {
      ...init.headers,
      Authorization: `Bearer ${accessToken}`,
    },
    cache: "no-store",
  });

  const data = await parseResponse(response);

  return NextResponse.json(hideDocumentNumbers(data), {
    status: response.status,
    headers: NO_STORE_HEADERS,
  });
}

async function handleGET(request: NextRequest) {
  try {
    const accessToken = await getAccessToken(request);

    if (!accessToken) {
      return unauthorizedResponse();
    }

    const status = request.nextUrl.searchParams.get("status");

    const query = status
      ? `?status=${encodeURIComponent(status)}`
      : "";

    return await forwardKycRequest(
      accessToken,
      `/api/v1/kyc/submissions${query}`,
      {
        method: "GET",
      },
    );
  } catch (error) {
    console.error("Customer KYC GET proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to retrieve your KYC submissions. Please try again." },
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

    let form: FormData;

    try {
      form = await request.formData();
    } catch {
      return NextResponse.json(
        { message: "Invalid KYC submission form." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const documentType = form.get("documentType");
    const documentNumber = form.get("documentNumber");
    const file = form.get("file");

    if (
      typeof documentType !== "string" ||
      !ALLOWED_DOCUMENT_TYPES.includes(
        documentType as (typeof ALLOWED_DOCUMENT_TYPES)[number],
      )
    ) {
      return NextResponse.json(
        { message: "Select a supported identity document type." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (
      typeof documentNumber !== "string" ||
      !documentNumber.trim() ||
      documentNumber.length > 100
    ) {
      return NextResponse.json(
        {
          message:
            "Enter a valid document number. It must not exceed 100 characters.",
        },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (!(file instanceof File) || file.size === 0) {
      return NextResponse.json(
        { message: "Choose a document to upload." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    if (file.size > MAX_FILE_SIZE) {
      return NextResponse.json(
        { message: "The document must not exceed 5 MB." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const fileName = file.name.trim();
    const extension = fileName.includes(".")
      ? fileName.slice(fileName.lastIndexOf(".")).toLowerCase()
      : "";

    if (
      !ALLOWED_FILE_EXTENSIONS.includes(extension) ||
      !ALLOWED_FILE_TYPES.includes(file.type) ||
      !extensionMatchesMimeType(extension, file.type)
    ) {
      return NextResponse.json(
        { message: "Only matching PDF, JPEG, and PNG documents are accepted." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const fileHeader = new Uint8Array(
      await file.slice(0, 8).arrayBuffer(),
    );

    if (!hasMatchingFileSignature(fileHeader, file.type)) {
      return NextResponse.json(
        { message: "The uploaded file content does not match its declared format." },
        {
          status: 400,
          headers: NO_STORE_HEADERS,
        },
      );
    }

    const outgoingForm = new FormData();

    outgoingForm.set("documentType", documentType);
    outgoingForm.set("documentNumber", documentNumber.trim());
    outgoingForm.set("file", file, file.name);

    return await forwardKycRequest(
      accessToken,
      "/api/v1/kyc/submissions",
      {
        method: "POST",
        body: outgoingForm,
      },
    );
  } catch (error) {
    console.error("Customer KYC submission proxy failed:", error);

    return NextResponse.json(
      { message: "Unable to submit your KYC documents. Please try again." },
      {
        status: 500,
        headers: NO_STORE_HEADERS,
      },
    );
  }
}

export const GET = withKeycloakAuth(handleGET);
export const POST = withKeycloakAuth(handlePOST);
