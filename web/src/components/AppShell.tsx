"use client";
import { FeedbackBanner } from './FeedbackBanner';

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState, type ReactNode , useEffect } from "react";
import { env } from "@/lib/env";
import { useAuth } from "./AuthProvider";

interface NavItem {
  href: string;
  label: string;
  tag?: string;
  isLive?: boolean;
  icon: ReactNode;
}

const NAV_ITEMS: NavItem[] = [
  {
    href: "/",
    label: "Overview",
    icon: (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <rect x="3" y="3" width="7" height="7" rx="1" />
        <rect x="14" y="3" width="7" height="7" rx="1" />
        <rect x="14" y="14" width="7" height="7" rx="1" />
        <rect x="3" y="14" width="7" height="7" rx="1" />
      </svg>
    ),
  },
  {
    href: "/analytics",
    label: "Analytics & Alerts",
    icon: (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M3 3v18h18" />
        <path d="m7 14 4-4 3 3 5-6" />
      </svg>
    ),
  },
  {
    href: "/procurement",
    label: "Procurement",
    icon: (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z" />
        <path d="M3 6h18" />
        <path d="M16 10a4 4 0 0 1-8 0" />
      </svg>
    ),
  },
  {
    href: "/inventory",
    label: "Warehouses & Stock",
    icon: (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z" />
        <path d="m3.3 7 8.7 5 8.7-5" />
        <path d="M12 22V12" />
      </svg>
    ),
  },
  {
    href: "/fulfilment",
    label: "Fulfilment",
    icon: (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2" />
        <path d="M15 18H9" />
        <path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.624l-3.48-4.35A1 1 0 0 0 17.52 8H14" />
        <circle cx="17" cy="18" r="2" />
        <circle cx="7" cy="18" r="2" />
      </svg>
    ),
  },
  {
    href: "/notifications",
    label: "Notifications",
    icon: (
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
        <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
      </svg>
    ),
  },
];

const PAGE_TITLES: Record<string, string> = {
  "/": "Supply Chain Overview",
  "/analytics": "Analytics, Snapshots & Alerts",
  "/procurement": "Procurement",
  "/inventory": "Warehouses & Inventory",
  "/fulfilment": "Fulfilment & Shipments",
  "/notifications": "Notifications",
};

export function AppShell({ children }: { children: ReactNode }) {
  const [sessionExpired, setSessionExpired] = useState(false);
  useEffect(() => {
    const onExp = () => setSessionExpired(true);
    window.addEventListener('scwms:session-expired', onExp);
    return () => window.removeEventListener('scwms:session-expired', onExp);
  }, []);
      const pathname = usePathname();
  const { status, user, error, login, logout } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);

  const pageTitle = PAGE_TITLES[pathname] ?? "SCWMS Staff Portal";

  return (
    <div className="shell">
      {mobileOpen && (
        <div
          className="sidebar-backdrop"
          onClick={() => setMobileOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside
        className={`sidebar ${mobileOpen ? "sidebar-open" : ""}`}
        aria-label="Primary navigation"
      >
        <div className="sidebar-brand">
          <div className="brand-mark">SW</div>
          <div>
            <div className="brand-title">SCWMS Portal</div>
            <div className="brand-subtitle">Staff Operations Console</div>
          </div>
        </div>

        <nav className="sidebar-nav">
          <div className="nav-section-label">Modules</div>
          {NAV_ITEMS.map((item) => {
            const isActive =
              item.href === "/"
                ? pathname === "/"
                : pathname.startsWith(item.href);

            return (
              <Link
                key={item.href}
                href={item.href}
                className={`nav-link ${isActive ? "nav-link-active" : ""}`}
                onClick={() => setMobileOpen(false)}
              >
                <span className="nav-link-left">
                  {item.icon}
                  <span>{item.label}</span>
                </span>
                {item.tag && (
                  <span
                    className={`nav-link-tag ${
                      item.isLive ? "nav-link-tag-live" : ""
                    }`}
                  >
                    {item.tag}
                  </span>
                )}
              </Link>
            );
          })}
        </nav>

        <div className="sidebar-footer">
          <div className="sidebar-footer-row">
            <span>Gateway</span>
            <code>{env.apiBaseUrl.replace(/^https?:\/\//, "")}</code>
          </div>
          <div className="sidebar-footer-row">
            <span>OIDC Client</span>
            <code>{env.keycloakClientId}</code>
          </div>
        </div>
      </aside>

      <div className="shell-main">
        <header className="topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="menu-toggle"
              aria-label="Toggle navigation menu"
              onClick={() => setMobileOpen((prev) => !prev)}
            >
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
                <line x1="3" y1="6" x2="21" y2="6" />
                <line x1="3" y1="12" x2="21" y2="12" />
                <line x1="3" y1="18" x2="21" y2="18" />
              </svg>
            </button>
            <h1 className="topbar-title">{pageTitle}</h1>
          </div>

          <div className="topbar-right">
            {status === "authenticated" && user ? (
              <>
                <div className="user-chip">
                  <div className="user-meta">
                    <div className="user-name">{user.fullName}</div>
                    <div className="user-handle">@{user.username}</div>
                  </div>
                  {user.roles[0] && (
                    <span className="pill">{user.roles[0]}</span>
                  )}
                </div>
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => void logout()}
                >
                  Sign out
                </button>
              </>
            ) : (
              <button
                type="button"
                className="btn btn-primary"
                disabled={status === "loading"}
                onClick={() => void login()}
              >
                {status === "loading" ? "Checking SSO..." : "Sign in"}
              </button>
            )}
          </div>
        </header>

        <main className="shell-content">
        {sessionExpired && (
          <div style={{ marginBottom: '12px' }}>
            <FeedbackBanner
              variant="warning"
              title="Session Expired"
              message="Your Keycloak session has expired. Sign in again to continue."
              retryLabel="Sign in again"
              onRetry={() => window.location.reload()}
            />
          </div>
        )}
          {status === "loading" && (
            <section className="card gate-card" aria-busy="true">
              <h2>Checking Keycloak Session</h2>
              <p>Verifying SSO session via PKCE S256 ({env.keycloakClientId}).</p>
            </section>
          )}

          {status === "unauthenticated" && (
            <section className="card gate-card">
              <h2>Sign in to SCWMS Staff Portal</h2>
              <p>
                Authenticate with Keycloak to view live supply chain KPIs,
                operational alerts, inventory levels, and warehouse workflows.
              </p>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => void login()}
              >
                Sign in with Keycloak
              </button>
              <div className="gate-meta">
                <span className="pill pill-neutral">PKCE S256</span>
                <span className="pill pill-neutral">
                  Client: {env.keycloakClientId}
                </span>
                <span className="pill pill-neutral">
                  Gateway: {env.apiBaseUrl}
                </span>
              </div>
              {error && <p className="gate-error">{error}</p>}
            </section>
          )}

          {status === "error" && (
            <section className="card gate-card">
              <h2>SSO Connection Error</h2>
              <p>
                Unable to reach Keycloak to verify your session. Make sure
                Keycloak is running and try again.
              </p>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => void login()}
              >
                Retry Sign in
              </button>
              {error && <p className="gate-error">{error}</p>}
            </section>
          )}

          {status === "authenticated" && children}
        </main>
      </div>
    </div>
  );
}
