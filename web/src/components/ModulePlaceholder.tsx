import Link from "next/link";

interface ModulePlaceholderProps {
  title: string;
  description: string;
  endpoints: string[];
  stepNote: string;
}

export function ModulePlaceholder({ title, description, endpoints, stepNote }: ModulePlaceholderProps) {
  return (
    <section className="card">
      <div className="page-header" style={{ marginBottom: "0.75rem" }}>
        <div>
          <h2>{title}</h2>
          <p className="page-subtitle">{description}</p>
        </div>
        <span className="pill">{stepNote}</span>
      </div>
      <p style={{ marginBottom: "0.65rem" }}>Planned gateway endpoints:</p>
      <div style={{ display: "flex", flexWrap: "wrap", gap: "0.45rem", marginBottom: "1.1rem" }}>
        {endpoints.map((ep) => (
          <span key={ep} className="pill pill-neutral">{ep}</span>
        ))}
      </div>
      <Link href="/" className="btn btn-secondary">Back to Overview Dashboard</Link>
    </section>
  );
}
