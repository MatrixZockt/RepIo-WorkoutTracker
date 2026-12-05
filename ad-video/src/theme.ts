import { loadFont } from "@remotion/google-fonts/Manrope";

const { fontFamily } = loadFont("normal", {
  weights: ["400", "500", "600", "700", "800"],
  subsets: ["latin"],
});

export const font = fontFamily;

/**
 * Two palettes, one brand.
 *
 * `app` is sampled from real renders of the app on the phone (SM-S906B,
 * 1080x2340 screencaps), so the screenshots in the ad match the store listing
 * exactly: canvas #F9F7F4, surface #F3F1ED, ink #2C2520 / #63564A, and the
 * bronze/gold pair #8C6239 / #D9A566 from the app's own WarmBeige palette.
 *
 * `stage` is the film's own world: a warm near-black graphite so the light UI
 * reads as a lit object, lit by bronze and gold light.
 */
export const palette = {
  canvas: "#F9F7F4",
  canvasBright: "#FDFCFB",
  surface: "#F3F1ED",
  ink: "#2C2520",
  inkSoft: "#63564A",
  bronze: "#8C6239",
  gold: "#D9A566",
  bezel: "#211D19",
} as const;

export const stage = {
  black: "#060608",
  deep: "#0A0A0F",
  warm: "#141012",
  floor: "#050403",
  paper: "#FBF8F4",
  muted: "rgba(251,248,244,0.58)",
  gold: "#E7B978",
  goldDeep: "#B57A3B",
  bronze: "#8C6239",
  glow: "rgba(217,165,102,0.55)",
} as const;

/** Gold gradient used on display words and the 3D bars. */
export const goldText =
  "linear-gradient(180deg, #FFF0D8 0%, #F0C083 34%, #D9A566 62%, #A96F35 100%)";

export const goldBar =
  "linear-gradient(180deg, #FFDFB0 0%, #E9B472 30%, #C2843F 72%, #8C5A2B 100%)";
