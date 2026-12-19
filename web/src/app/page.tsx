import { AuthStatusCard } from "@/components/AuthStatusCard";
import { env, keycloakIssuerUri } from "@/lib/env";

const MODULES = [
  {
    name: "Procurement",
    endpoints: "/api/suppliers · /api/purchase-orders",
    description: "Suppliers, purchase order lifecycle, approvals, and receiving.",
  },
  {
    name: "Warehouse & Inventory",
    endpoints: "/api/warehouses · /api/items · /api/inventory · /api/stock-movements",
    description: "Warehouses, catalog items, stock levels, low-stock checks, and ledger movements.",
  },
  {
    name: "Fulfilment",
    endpoints: "/api/orders · /api/shipments",
    description: "Order creation, stock reservation, dispatch, cancellation, and shipment tracking.",
  },
  {
    name: "Analytics",
    endpoints: "/api/analytics/overview · /snapshots · /alerts",
    description: "Cached overview KPIs, historical snapshots, and alert acknowledgements.",
  },
  {
    name: "Notifications",
    endpoints: "/api/notifications · /summary",
    description: "Notification feed, summary counts, and read-status updates.",
  },
] as const;

export default function HomePage() {
  return (
    <main className="container">
      <header className="header">
        <div>
          <h1>SCWMS Staff Web Portal</h1>
          <p className="subtitle">
            Next.js frontend workspace routed through API Gateway and Keycloak.
          </p>
        </div>
        <span className="badge">Auth Ready</span>
      </header>

      <AuthStatusCard />

      <section className="meta-grid" aria-label="Environment configuration">
        <article className="card">
          <h2>API Gateway</h2>
          <p className="mono">{env.apiBaseUrl}</p>
        </article>
        <article className="card">
          <h2>Keycloak Issuer</h2>
          <p className="mono">{keycloakIssuerUri}</p>
        </article>
        <article className="card">
          <h2>OIDC Client</h2>
          <p className="mono">{env.keycloakClientId} (PKCE S256)</p>
        </article>
      </section>

      <h2 className="section-title">Gateway Modules</h2>
      <section className="module-grid" aria-label="Backend service modules">
        {MODULES.map((mod) => (
          <article key={mod.name} className="card">
            <h3>{mod.name}</h3>
            <p className="mono">{mod.endpoints}</p>
            <p className="module-desc">{mod.description}</p>
          </article>
        ))}
      </section>
    </main>
  );
}
