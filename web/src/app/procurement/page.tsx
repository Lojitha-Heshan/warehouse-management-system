import { ModulePlaceholder } from "@/components/ModulePlaceholder";
export default function ProcurementPage() {
  return <ModulePlaceholder title="Procurement" description="Suppliers, purchase order lifecycle, approvals, and receiving." endpoints={["/api/suppliers", "/api/purchase-orders"]} stepNote="Planned Module" />;
}
