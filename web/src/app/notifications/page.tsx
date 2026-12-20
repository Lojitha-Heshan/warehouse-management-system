import { ModulePlaceholder } from "@/components/ModulePlaceholder";
export default function NotificationsPage() {
  return <ModulePlaceholder title="Notifications" description="Notification feed, summary counts, and read-status updates." endpoints={["/api/notifications", "/api/notifications/summary"]} stepNote="Planned Module" />;
}
