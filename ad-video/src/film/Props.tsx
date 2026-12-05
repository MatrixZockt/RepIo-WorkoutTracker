import { Img, interpolate, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { EASE_OUT, clamp01, clampOpts, float, pop, ramp } from "./motion";
import { goldBar, stage } from "../theme";

/**
 * Objects in the room: the raymarched 3D props, real app cards treated as
 * physical slabs, and an extruded bar chart. All of them take a `z` so the
 * shared camera produces genuine parallax as it drifts.
 */

export type PropKind = "dumbbell" | "star" | "ring" | "orb";

type PropProps = {
  readonly kind: PropKind;
  readonly size: number;
  readonly x: number;
  readonly y: number;
  readonly z?: number;
  readonly rotate?: number;
  readonly rotateY?: number;
  readonly delay?: number;
  readonly spin?: number;
  readonly opacity?: number;
  readonly blur?: number;
  readonly seed?: number;
  readonly style?: React.CSSProperties;
};

/** A hero object flying in from depth, with an entry blur that reads as motion. */
export const Prop: React.FC<PropProps> = ({
  kind,
  size,
  x,
  y,
  z = 0,
  rotate = 0,
  rotateY = 0,
  delay = 0,
  spin = 0,
  opacity = 1,
  blur = 10,
  seed = 1,
  style,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = pop(frame, fps, delay, { damping: 16, stiffness: 80, mass: 1.1 });
  const shown = frame >= delay * fps ? 1 : 0;
  const entryBlur = blur * (1 - clamp01(p));
  const drift = float(frame, fps, seed, 12, 5);

  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        width: size,
        height: size,
        transformStyle: "preserve-3d",
        transform: `translateZ(${z + (1 - p) * -520}px) translate3d(${drift.x}px, ${
          drift.y
        }px, 0) rotate(${rotate + drift.rotate}deg) rotateY(${
          rotateY + (1 - p) * -70 + spin * (frame / fps)
        }deg) scale(${0.86 + p * 0.14})`,
        opacity: shown * opacity * clamp01(p * 1.6),
        filter: entryBlur > 0.4 ? `blur(${entryBlur}px)` : undefined,
        ...style,
      }}
    >
      <Img
        src={staticFile(`props/${kind}.png`)}
        style={{
          width: "100%",
          height: "100%",
          display: "block",
          filter: `drop-shadow(0 ${size * 0.09}px ${size * 0.14}px rgba(0,0,0,0.55))`,
        }}
      />
    </div>
  );
};

/**
 * A cropped card from a real app screenshot, floating at its own depth. It
 * peels out of the phone: starts pushed back and turned away, then settles.
 */
export const FloatCard: React.FC<{
  readonly src: string;
  readonly width: number;
  readonly x: number;
  readonly y: number;
  readonly z?: number;
  readonly rotate?: number;
  readonly rotateY?: number;
  readonly delay?: number;
  readonly seed?: number;
  readonly style?: React.CSSProperties;
}> = ({ src, width, x, y, z = 120, rotate = 0, rotateY = 0, delay = 0.4, seed = 1, style }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = pop(frame, fps, delay, { damping: 15, stiffness: 80, mass: 1 });
  const shown = frame >= delay * fps ? 1 : 0;
  const drift = float(frame, fps, seed, 9, 4);

  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        width,
        transformStyle: "preserve-3d",
        transform: `translateZ(${z * clamp01(p)}px) translate3d(${drift.x}px, ${
          drift.y
        }px, 0) rotate(${rotate + drift.rotate * 0.4}deg) rotateY(${
          rotateY + (1 - p) * -55
        }deg) rotateX(${(1 - p) * 18}deg) scale(${0.82 + p * 0.18})`,
        opacity: shown * clamp01(p * 2),
        filter: `drop-shadow(0 ${28 + z * 0.06}px ${40 + z * 0.09}px rgba(0,0,0,0.55))`,
        ...style,
      }}
    >
      <Img
        src={staticFile(src)}
        style={{ width: "100%", display: "block", borderRadius: 16 }}
      />
    </div>
  );
};

/**
 * Extruded gold bars, built as real 3D boxes so they parallax with the camera.
 * Heights spring up in sequence - the visual for "every rep adds up".
 */
export const Bars3D: React.FC<{
  readonly values?: readonly number[];
  readonly width: number;
  readonly height: number;
  readonly x: number;
  readonly y: number;
  readonly z?: number;
  readonly delay?: number;
  readonly rotate?: number;
}> = ({ values = [0.34, 0.46, 0.4, 0.62, 0.78, 1], width, height, x, y, z = 0, delay = 0.35, rotate = -16 }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const count = values.length;
  const gap = width * 0.055;
  const barW = (width - gap * (count - 1)) / count;
  const depth = barW * 0.55;

  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        width,
        height,
        transformStyle: "preserve-3d",
        transform: `translateZ(${z}px) rotateY(${rotate}deg) rotateX(6deg)`,
      }}
    >
      {values.map((v, i) => {
        const p = pop(frame, fps, delay + i * 0.08, {
          damping: 13,
          stiffness: 90,
          mass: 1,
        });
        const h = Math.max(6, height * v * clamp01(p));
        return (
          <div
            key={i}
            style={{
              position: "absolute",
              left: i * (barW + gap),
              bottom: 0,
              width: barW,
              height: h,
              transformStyle: "preserve-3d",
            }}
          >
            {/* Front face */}
            <div
              style={{
                position: "absolute",
                inset: 0,
                background: goldBar,
                borderRadius: "4px 4px 2px 2px",
                boxShadow: `0 0 26px rgba(217,165,102,${0.16 + v * 0.14})`,
              }}
            />
            {/* Top face */}
            <div
              style={{
                position: "absolute",
                left: 0,
                top: 0,
                width: barW,
                height: depth,
                background: "linear-gradient(180deg, #FFEBCB 0%, #E9B472 100%)",
                transformOrigin: "top",
                transform: "rotateX(90deg)",
                opacity: 0.95,
              }}
            />
            {/* Side face */}
            <div
              style={{
                position: "absolute",
                top: 0,
                right: 0,
                width: depth,
                height: h,
                background: "linear-gradient(90deg, #8C5A2B 0%, #5c3a1c 100%)",
                transformOrigin: "right",
                transform: "rotateY(90deg)",
                opacity: 0.9,
              }}
            />
          </div>
        );
      })}
      {/* Baseline glow */}
      <div
        style={{
          position: "absolute",
          left: -width * 0.06,
          bottom: -6,
          width: width * 1.12,
          height: 4,
          background: `linear-gradient(90deg, rgba(217,165,102,0) 0%, ${stage.gold} 50%, rgba(217,165,102,0) 100%)`,
          filter: "blur(1px)",
          opacity: ramp(frame, fps, delay, delay + 0.5),
        }}
      />
    </div>
  );
};

/** Small glass chip with a stat, floating at depth. */
export const StatChip: React.FC<{
  readonly label: string;
  readonly value: string;
  readonly x: number;
  readonly y: number;
  readonly z?: number;
  readonly delay?: number;
  readonly style?: React.CSSProperties;
}> = ({ label, value, x, y, z = 60, delay = 0.6, style }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = pop(frame, fps, delay, { damping: 16, stiffness: 100 });
  const t = ramp(frame, fps, delay, delay + 0.5);

  return (
    <div
      style={{
        position: "absolute",
        left: x,
        top: y,
        transformStyle: "preserve-3d",
        transform: `translateZ(${z * clamp01(p)}px) translateY(${(1 - p) * 40}px) scale(${
          0.9 + p * 0.1
        }) rotateY(-10deg)`,
        opacity: t,
        padding: "20px 30px",
        borderRadius: 22,
        background:
          "linear-gradient(150deg, rgba(255,245,230,0.16) 0%, rgba(255,245,230,0.06) 100%)",
        border: "1px solid rgba(255,236,208,0.22)",
        boxShadow: "0 24px 50px -20px rgba(0,0,0,0.7), 0 1px 0 rgba(255,255,255,0.18) inset",
        backdropFilter: "blur(6px)",
        color: stage.paper,
        ...style,
      }}
    >
      <div style={{ fontSize: 22, letterSpacing: "0.18em", opacity: 0.6, fontWeight: 700 }}>
        {label}
      </div>
      <div style={{ fontSize: 52, fontWeight: 800, marginTop: 4 }}>{value}</div>
    </div>
  );
};

/** Interpolated helper kept local so beats can key small numbers inline. */
export const range = (
  frame: number,
  fps: number,
  from: number,
  to: number,
  out: [number, number],
) =>
  interpolate(frame, [from * fps, to * fps], out, {
    ...clampOpts,
    easing: EASE_OUT,
  });
