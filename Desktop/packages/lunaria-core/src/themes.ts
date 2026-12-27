/** Base Midnight & Neon tokens — matches Android `Color.kt` / `ThemeManager`. */
export const baseTokens = {
  backgroundDark: "#080A15",
  surfaceDark: "#0F1424",
  surfaceVariantDark: "#161E36",
  metallicText: "#C2D1F0",
  metallicMuted: "#8899B7",
  copyrightColor: "#4F5970",
  deepCosmicNavy: "#03050B",
  neonPink: "#FF2A85",
} as const;

export type LunariaPaletteId =
  | "celestial"
  | "cyberpunk"
  | "matrix"
  | "solar"
  | "vaporwave"
  | "aurora";

export interface LunariaPalette {
  id: LunariaPaletteId;
  title: string;
  primaryGlow: string;
  secondaryAccent: string;
}

export const themePresets: LunariaPalette[] = [
  {
    id: "celestial",
    title: "Celestial Neon",
    primaryGlow: "#9C47FC",
    secondaryAccent: "#00F0FF",
  },
  {
    id: "cyberpunk",
    title: "Cyberpunk",
    primaryGlow: "#FF007F",
    secondaryAccent: "#FFE600",
  },
  {
    id: "matrix",
    title: "Matrix Green",
    primaryGlow: "#00FF66",
    secondaryAccent: "#39FF14",
  },
  {
    id: "solar",
    title: "Solar Flare",
    primaryGlow: "#FF2A2A",
    secondaryAccent: "#FFB800",
  },
  {
    id: "vaporwave",
    title: "Vaporwave",
    primaryGlow: "#B967FF",
    secondaryAccent: "#01CDFE",
  },
  {
    id: "aurora",
    title: "Aurora Mint",
    primaryGlow: "#05D9E8",
    secondaryAccent: "#00FFA3",
  },
];

export const defaultPaletteId: LunariaPaletteId = "celestial";

export function getPaletteById(id: LunariaPaletteId): LunariaPalette {
  return themePresets.find((p) => p.id === id) ?? themePresets[0];
}

export function applyPaletteToDocument(palette: LunariaPalette): void {
  const root = document.documentElement;
  root.style.setProperty("--lunaria-bg", baseTokens.backgroundDark);
  root.style.setProperty("--lunaria-surface", baseTokens.surfaceDark);
  root.style.setProperty("--lunaria-surface-variant", baseTokens.surfaceVariantDark);
  root.style.setProperty("--lunaria-primary", palette.primaryGlow);
  root.style.setProperty("--lunaria-secondary", palette.secondaryAccent);
  root.style.setProperty("--lunaria-text", baseTokens.metallicText);
  root.style.setProperty("--lunaria-text-muted", baseTokens.metallicMuted);
  root.style.setProperty("--lunaria-deep", baseTokens.deepCosmicNavy);
  root.style.setProperty("--lunaria-neon-pink", baseTokens.neonPink);
}