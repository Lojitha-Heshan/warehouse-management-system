import { ModulePlaceholder } from "@/components/ModulePlaceholder";
export default function FulfilmentPage() {
  return <ModulePlaceholder title="Fulfilment & Shipments" description="Order creation, stock reservation, dispatch, cancellation, and shipment tracking." endpoints={["/api/orders", "/api/shipments"]} stepNote="Planned Module" />;
}
