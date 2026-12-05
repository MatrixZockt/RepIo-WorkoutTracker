import { interpolate, useCurrentFrame, useVideoConfig } from "remotion";
import { EASE_OUT, clamp01, clampOpts, pop, ramp } from "./motion";
import { goldText, stage } from "../theme";

/**
 * Display type, animated the way a motion designer would key it: words arrive
 * one at a time, each rotating up from behind its own baseline mask, with the
 * whole line settling as tracking tightens. No fade-ups, no bounce-house.
 */

type KineticLineProps = {
  readonly text: string;
  readonly start?: number;
  readonly size?: number;
  readonly weight?: number;
  readonly color?: string;
  readonly gold?: boolean;
  readonly align?: "left" | "center" | "right";
  readonly stagger?: number;
  readonly lineHeight?: number;
  readonly letterSpacing?: string;
  readonly uppercase?: boolean;
  readonly style?: React.CSSProperties;
};

export const KineticLine: React.FC<KineticLineProps> = ({
  text,
  start = 0.1,
  size = 120,
  weight = 800,
  color = stage.paper,
  gold = false,
  align = "center",
  stagger = 0.085,
  lineHeight = 1.02,
  letterSpacing = "-0.035em",
  uppercase = false,
  style,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  // Tracking settles as the line lands: the small "snap" that reads as expensive.
  const settle = interpolate(frame, [start * fps, (start + 0.9) * fps], [0.02, 0], {
    ...clampOpts,
    easing: EASE_OUT,
  });

  const lines = text.split("\n");
  let wordIndex = 0;

  return (
    <div
      style={{
        display: "flex",
        flexDirection: "column",
        alignItems:
          align === "center" ? "center" : align === "right" ? "flex-end" : "flex-start",
        textAlign: align,
        fontFamily: "inherit",
        fontSize: size,
        fontWeight: weight,
        lineHeight,
        letterSpacing,
        color,
        ...style,
      }}
    >
      {lines.map((line, li) => (
        <div
          key={li}
          style={{
            display: "flex",
            flexWrap: "wrap",
            justifyContent:
              align === "center" ? "center" : align === "right" ? "flex-end" : "flex-start",
            columnGap: size * 0.22,
            paddingBottom: size * 0.16,
            marginBottom: -size * 0.16,
          }}
        >
          {line.split(" ").map((word, wi) => {
            const delay = start + (wordIndex + wi) * stagger;
            const p = pop(frame, fps, delay, { damping: 20, stiffness: 105 });
            const shown = gate(frame, fps, delay);
            wordIndex += 1;
            return (
              <span
                key={`${li}-${wi}`}
                style={{
                  display: "inline-block",
                  overflow: "hidden",
                  paddingBottom: size * 0.1,
                  marginBottom: -size * 0.1,
                  verticalAlign: "top",
                }}
              >
                <span
                  style={{
                    display: "inline-block",
                    transformOrigin: "50% 100%",
                    transform: `translateY(${(1 - clamp01(p)) * 108}%) rotateX(${
                      (1 - p) * -92
                    }deg) translateZ(${(1 - p) * -60}px)`,
                    opacity: shown,
                    letterSpacing: `${settle}em`,
                    ...(gold
                      ? {
                          backgroundImage: goldText,
                          WebkitBackgroundClip: "text",
                          backgroundClip: "text",
                          color: "transparent",
                          // A thin dark plate keeps the gradient from clipping to mush.
                          textShadow: "0 2px 0 rgba(0,0,0,0.18)",
                        }
                      : null),
                  }}
                >
                  {uppercase ? word.toUpperCase() : word}
                </span>
              </span>
            );
          })}
        </div>
      ))}
    </div>
  );
};

/** Hide a word completely before its delay so clipped glyphs never peek out. */
const gate = (frame: number, fps: number, delay: number) =>
  frame < delay * fps ? 0 : 1;

/**
 * Kicker: upper-case, wide-tracked, arriving as tracking collapses. Used as the
 * small label above each headline.
 */
export const Kicker: React.FC<{
  readonly text: string;
  readonly start?: number;
  readonly size?: number;
  readonly color?: string;
  readonly style?: React.CSSProperties;
}> = ({ text, start = 0.1, size = 30, color = stage.gold, style }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = ramp(frame, fps, start, start + 0.7);
  const track = interpolate(t, [0, 1], [0.62, 0.4]);

  return (
    <div
      style={{
        display: "flex",
        alignItems: "center",
        gap: size * 0.7,
        fontSize: size,
        fontWeight: 700,
        letterSpacing: `${track}em`,
        textTransform: "uppercase",
        color,
        opacity: t,
        fontFamily: "inherit",
        ...style,
      }}
    >
      <span
        style={{
          display: "inline-block",
          width: interpolate(t, [0, 1], [0, size * 2.1]),
          height: 2,
          background: `linear-gradient(90deg, rgba(231,185,120,0) 0%, ${stage.gold} 100%)`,
        }}
      />
      {text}
    </div>
  );
};

/** Gold-ruled sub-line under a headline. */
export const GoldRule: React.FC<{
  readonly start?: number;
  readonly width?: number;
  readonly style?: React.CSSProperties;
}> = ({ start = 0.9, width = 260, style }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const w = ramp(frame, fps, start, start + 0.75);
  return (
    <div
      style={{
        width: width * w,
        height: 3,
        borderRadius: 2,
        background: `linear-gradient(90deg, ${stage.goldDeep}, ${stage.gold}, rgba(231,185,120,0))`,
        boxShadow: `0 0 18px ${stage.glow}`,
        ...style,
      }}
    />
  );
};

/** Small caption that rises into place. */
export const Caption: React.FC<{
  readonly text: string;
  readonly start?: number;
  readonly size?: number;
  readonly color?: string;
  readonly style?: React.CSSProperties;
}> = ({ text, start = 1, size = 42, color = stage.muted, style }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = ramp(frame, fps, start, start + 0.6);
  const y = interpolate(t, [0, 1], [26, 0]);
  return (
    <div
      style={{
        fontSize: size,
        fontWeight: 600,
        letterSpacing: "0.01em",
        color,
        opacity: t,
        transform: `translateY(${y}px)`,
        fontFamily: "inherit",
        ...style,
      }}
    >
      {text}
    </div>
  );
};
