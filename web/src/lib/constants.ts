export const ITEM_CATEGORIES = [
    "Construction",
    "Steel & Reinforcement",
    "Plumbing & Water",
    "Electrical",
    "Electronics",
    "Tools & Hardware",
    "Paints & Chemicals",
    "Safety Equipment",
    "Fasteners & Fittings",
    "Other",
] as const;

export const UNIT_OF_MEASURES = [
    { value: "UNIT", label: "UNIT (Single Item)" },
    { value: "BAG", label: "BAG (Cement, Putty, etc.)" },
    { value: "ROLL", label: "ROLL (Cable, Wire, Mesh)" },
    { value: "LENGTH", label: "LENGTH (PVC Pipes, Bars)" },
    { value: "BAR", label: "BAR (Steel / Tor Bars)" },
    { value: "BOX", label: "BOX (Nails, Screws, Tiles)" },
    { value: "PCS", label: "PCS (Pieces)" },
    { value: "SET", label: "SET (Tool Kits, Fittings)" },
    { value: "KG", label: "KG (Weight)" },
    { value: "TIN", label: "TIN (Paint, Adhesives)" },
    { value: "CAN", label: "CAN (Chemicals, Solvents)" },
    { value: "LITER", label: "LITER (Liquids)" },
] as const;

export const SHIPPING_CARRIERS = [
    "Lanka Heavy Transport",
    "SL Logistics",
    "PromptX",
    "Domex",
    "Company Own Fleet",
    "Customer Self-Pickup",
    "Other",
] as const;

export const NOTIFICATION_CHANNELS = [
    "IN_APP",
    "EMAIL",
    "SMS",
    "WEBHOOK",
] as const;