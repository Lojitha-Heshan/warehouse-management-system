import Keycloak, { type KeycloakTokenParsed } from "keycloak-js";
import { env, type UserRole } from "./env";

const STAFF_ROLES: readonly UserRole[] = [
  "ADMIN",
  "WAREHOUSE_MANAGER",
  "PROCUREMENT_OFFICER",
  "WAREHOUSE_OPERATOR",
  "FULFILMENT_OPERATOR",
  "ANALYST",
];

interface ScwmsTokenParsed extends KeycloakTokenParsed {
  preferred_username?: string;
  name?: string;
  email?: string;
}

export interface AuthUser {
  subject: string;
  username: string;
  fullName: string;
  email?: string;
  roles: UserRole[];
  rawRoles: string[];
  hasApiAudience: boolean;
}

let keycloakInstance: Keycloak | null = null;
let initPromise: Promise<boolean> | null = null;

export function getKeycloak(): Keycloak {
  if (typeof window === "undefined") {
    throw new Error("Keycloak can only be used in the browser.");
  }
  if (!keycloakInstance) {
    keycloakInstance = new Keycloak({
      url: env.keycloakUrl,
      realm: env.keycloakRealm,
      clientId: env.keycloakClientId,
    });
  }
  return keycloakInstance;
}

export function initKeycloak(): Promise<boolean> {
  if (typeof window === "undefined") {
    return Promise.resolve(false);
  }
  if (!initPromise) {
    const kc = getKeycloak();
    initPromise = kc
      .init({
        onLoad: "check-sso",
        pkceMethod: "S256",
        checkLoginIframe: false,
        silentCheckSsoFallback: false,
        silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
        messageReceiveTimeout: 3000,
      })
      .catch((err: unknown) => {
        initPromise = null;
        keycloakInstance = null;
        throw err;
      });
  }
  return initPromise;
}

export async function loginWithKeycloak(redirectUri?: string): Promise<void> {
  if (!initPromise) {
    await initKeycloak();
  }
  const kc = getKeycloak();
  await kc.login({
    redirectUri: redirectUri ?? window.location.href,
  });
}

export async function logoutFromKeycloak(): Promise<void> {
  const kc = keycloakInstance;
  if (!kc) {
    return;
  }
  await kc.logout({
    redirectUri: `${window.location.origin}/`,
  });
}

export async function getValidAccessToken(
  minValiditySeconds = 30
): Promise<string | undefined> {
  const kc = keycloakInstance;
  if (!kc || !kc.authenticated) {
    return undefined;
  }
  try {
    await kc.updateToken(minValiditySeconds);
    return kc.token;
  } catch {
    return undefined;
  }
}

export function extractAuthUser(kc: Keycloak): AuthUser | null {
  const parsed = kc.tokenParsed as ScwmsTokenParsed | undefined;
  if (!parsed?.sub) {
    return null;
  }
  const rawRoles = Array.isArray(parsed.realm_access?.roles)
    ? parsed.realm_access.roles
    : [];
  const roles = rawRoles.filter((role): role is UserRole =>
    STAFF_ROLES.includes(role as UserRole)
  );
  const aud = parsed.aud;
  const hasApiAudience = Array.isArray(aud)
    ? aud.includes("scwms-api")
    : aud === "scwms-api";
  const username = parsed.preferred_username ?? parsed.sub;
  const fullName = parsed.name ?? username;

  return {
    subject: parsed.sub,
    username,
    fullName,
    email: parsed.email,
    roles,
    rawRoles,
    hasApiAudience,
  };
}
