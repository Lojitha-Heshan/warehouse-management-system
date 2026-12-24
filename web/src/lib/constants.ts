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

export const ITEM_SUB_CATEGORIES: Record<string, readonly string[]> = {
    Electrical: [
        "Building Wires - Earth Wire",
        "Building Wires - Single Core Cu-PVC Insulation",
        "Building Wires - Twin & Earth Cable",
        "Switches & Sockets",
        "Breakers & Distribution Boards",
        "Conduits & Trunking",
        "Lighting & Fixtures",
    ],
    Construction: [
        "Cement & Binders",
        "Ready-Mix & Concrete",
        "Dry Mortar & Tile Adhesive",
        "Aggregates & Sand",
        "Blocks & Masonry",
        "Waterproofing",
    ],
    "Steel & Reinforcement": [
        "QST Re-Bars",
        "Mild Steel Bars",
        "Wire Rods & Binding Wire",
        "Welded Mesh",
        "GI Pipes & Box Bars",
        "Angles, Channels & Plates",
    ],
    "Plumbing & Water": [
        "uPVC Pressure Pipes",
        "Drainage & Waste Pipes",
        "Pipe Fittings & Valves",
        "Water Tanks & Pumps",
        "Taps & Sanitaryware",
    ],
    "Tools & Hardware": [
        "Power Tools",
        "Hand Tools",
        "Measuring & Layout",
        "Cutting & Grinding Discs",
    ],
    "Paints & Chemicals": [
        "Interior Emulsion",
        "Exterior Weatherproof",
        "Primers & Undercoats",
        "Adhesives & Sealants",
        "Thinners & Solvents",
    ],
    "Safety Equipment": [
        "Helmets & Head Protection",
        "Gloves & Hand Protection",
        "Safety Footwear",
        "Eye & Respiratory PPE",
        "Hi-Vis & Harnesses",
    ],
    "Fasteners & Fittings": [
        "Nails",
        "Screws & Wall Plugs",
        "Bolts, Nuts & Washers",
        "Anchor Bolts",
        "Hinges & Locks",
    ],
};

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