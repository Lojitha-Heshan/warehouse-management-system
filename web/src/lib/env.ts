export const env = {
  apiBaseUrl: process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080",
  keycloakUrl: process.env.NEXT_PUBLIC_KEYCLOAK_URL ?? "http://localhost:8180",
  keycloakRealm: process.env.NEXT_PUBLIC_KEYCLOAK_REALM ?? "scwms",
  keycloakClientId: process.env.NEXT_PUBLIC_KEYCLOAK_CLIENT_ID ?? "scwms-web",
} as const;

export const keycloakIssuerUri = `${env.keycloakUrl}/realms/${env.keycloakRealm}`;

export type UserRole =
  | "ADMIN"
  | "WAREHOUSE_MANAGER"
  | "PROCUREMENT_OFFICER"
  | "WAREHOUSE_OPERATOR"
  | "FULFILMENT_OPERATOR"
  | "ANALYST";
