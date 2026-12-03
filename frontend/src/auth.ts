import NextAuth from "next-auth";
import Keycloak from "next-auth/providers/keycloak";
import type { JWT } from "next-auth/jwt";
import { refreshKeycloakJwt } from "@/lib/server/keycloak-auth";

const keycloakIssuer = process.env.KEYCLOAK_ISSUER!;

const backendApiUrl =
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";

type KeycloakJWT = JWT & {
  accessToken?: string;
  refreshToken?: string;
  idToken?: string;
  accessTokenExpires?: number;
  error?: string;
};

export const { handlers, auth, signIn, signOut } = NextAuth({
  providers: [
    Keycloak({
      issuer: keycloakIssuer,
      clientId: process.env.KEYCLOAK_CLIENT_ID!,
      clientSecret: process.env.KEYCLOAK_CLIENT_SECRET!,
    }),
  ],

  secret: process.env.AUTH_SECRET,
  trustHost: true,

  session: {
    strategy: "jwt",
    maxAge: 8 * 60 * 60,
  },

  pages: {
    signIn: "/login",
  },

  callbacks: {
    async jwt({ token, account }) {
      const currentToken = token as KeycloakJWT;

      // Initial Keycloak login.
      if (account?.provider === "keycloak") {
        if (
          typeof account.access_token !== "string" ||
          typeof account.expires_at !== "number"
        ) {
          return {
            ...currentToken,
            error: "RefreshTokenError",
          };
        }

        return {
          ...currentToken,
          accessToken: account.access_token,
          refreshToken: account.refresh_token,
          idToken: account.id_token,
          accessTokenExpires: account.expires_at * 1_000,
          error: undefined,
        };
      }

      // A refresh token rejected by Keycloak cannot be reused. Require a new
      // sign-in rather than repeatedly sending a known-invalid credential.
      if (currentToken.error === "RefreshTokenError") {
        return currentToken;
      }

      // Refresh one minute before expiration. The shared refresh function is
      // also used by API routes so both paths share in-process deduplication.
      if (
        typeof currentToken.accessTokenExpires !== "number" ||
        Date.now() >= currentToken.accessTokenExpires - 60_000
      ) {
        return refreshKeycloakJwt(currentToken);
      }

      return currentToken;
    },

    async session({ session, token }) {
      const currentToken = token as KeycloakJWT;

      // OAuth credentials intentionally remain inside the encrypted,
      // HttpOnly Auth.js session cookie and are never exposed to the browser.
      if (
        typeof currentToken.accessToken !== "string" ||
        !currentToken.accessToken ||
        currentToken.error === "RefreshTokenError"
      ) {
        session.reauthenticationRequired = true;
        session.profileCheckError = false;
        return session;
      }

      session.reauthenticationRequired = false;

      try {
        const response = await fetch(
          `${backendApiUrl.replace(/\/$/, "")}/api/v1/users/me`,
          {
            method: "GET",
            headers: {
              Authorization: `Bearer ${currentToken.accessToken}`,
            },
            cache: "no-store",
          },
        );

        if (!response.ok) {
          session.profileCheckError = true;
          return session;
        }

        const profile = await response.json();

        if (session.user) {
          session.user.email = profile.email ?? session.user.email;
          session.user.firstName = profile.firstName ?? "";
          session.user.lastName = profile.lastName ?? "";
          session.user.role = profile.role ?? "";
          session.user.profileCompleted = profile.profileCompleted === true;
        }

        session.profileCheckError = false;
      } catch (error) {
        console.error(
          "Unable to retrieve the authenticated user profile:",
          error,
        );
        session.profileCheckError = true;
      }

      return session;
    },
  },
});
