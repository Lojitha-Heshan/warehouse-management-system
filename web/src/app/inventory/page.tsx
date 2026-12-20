import { ModulePlaceholder } from "@/components/ModulePlaceholder";
export default function InventoryPage() {
  return <ModulePlaceholder title="Warehouses & Inventory" description="Warehouses, catalog items, stock levels, low-stock checks, and ledger movements." endpoints={["/api/warehouses", "/api/items", "/api/inventory", "/api/stock-movements"]} stepNote="Planned Module" />;
}
