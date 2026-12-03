import { NextRequest, NextResponse } from "next/server";
import { getKeycloakAccessToken, withKeycloakAuth } from "@/lib/server/keycloak-auth";

const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";

async function handlePOST(request: NextRequest) {
  try {
    const token = { accessToken: getKeycloakAccessToken(request) };

    const accessToken = token?.accessToken;

    if (typeof accessToken !== "string" || !accessToken) {
      return NextResponse.json(
        { message: "Your session has expired. Please sign in again." },
        { status: 401 }
      );
    }

    const payload = await request.json();

    const response = await fetch(
      `${API_BASE_URL}/api/v1/customers/me`,
      {
        method: "PUT",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${accessToken}`,
        },
        body: JSON.stringify(payload),
        cache: "no-store",
      }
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
          message: "The banking service could not update your profile.",
        },
        { status: response.status }
      );
    }

    return NextResponse.json(
      responseData || { message: "Profile updated successfully." },
      { status: 200 }
    );
  } catch (error) {
    console.error("Profile completion failed:", error);

    return NextResponse.json(
      { message: "Unable to update your profile. Please try again." },
      { status: 500 }
    );
  }
}

export const POST = withKeycloakAuth(handlePOST);
