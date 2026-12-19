"use client";

import { useAuth } from "./AuthProvider";

export function AuthStatusCard() {
  const { status, user, error, login, logout } = useAuth();

  return (
    <section className="card auth-card" aria-label="Authentication status">
      <div className="auth-row">
        <div>
          <h2>Keycloak Session</h2>
          {status === "loading" && <p>Checking SSO session...</p>}
          {status === "unauthenticated" && (
            <p>Not signed in. Sign in with PKCE S256 via scwms-web.</p>
          )}
          {status === "error" && (
            <p>Could not verify SSO session. Confirm Keycloak is running.</p>
          )}
          {status === "authenticated" && user && (
            <p>
              Signed in as <strong>{user.fullName}</strong>{" "}
              <span className="mono">(@{user.username})</span>
              {user.email ? ` · ${user.email}` : ""}
            </p>
          )}
        </div>

        <div className="auth-actions">
          {status === "authenticated" ? (
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => void logout()}
            >
              Sign out
            </button>
          ) : (
            <button
              type="button"
              className="btn btn-primary"
              disabled={status === "loading"}
              onClick={() => void login()}
            >
              Sign in with Keycloak
            </button>
          )}
        </div>
      </div>

      {status === "authenticated" && user && (
        <div className="role-list" aria-label="Assigned roles and token checks">
          {user.roles.length > 0 ? (
            user.roles.map((role) => (
              <span key={role} className="pill">
                {role}
              </span>
            ))
          ) : (
            <span className="pill pill-warn">No staff realm roles</span>
          )}
          <span
            className={`pill ${user.hasApiAudience ? "pill-ok" : "pill-warn"}`}
          >
            {user.hasApiAudience ? "aud: scwms-api" : "Missing aud: scwms-api"}
          </span>
        </div>
      )}

      {error && <p className="auth-error">{error}</p>}
    </section>
  );
}
