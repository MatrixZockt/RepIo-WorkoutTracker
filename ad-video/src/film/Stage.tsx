import { AbsoluteFill, Img, interpolate, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { beatEnvelope, hash, handheld, clampOpts } from "./motion";
import { stage } from "../theme";

/**
 * The film's stage: a warm near-black room with bronze light, a soft floor,
 * floating dust, grain and a vignette.
 *
 * It exists so the app's light UI can behave like a lit physical object - every
 * screenshot gets a rim, a glow and something to cast a shadow onto.
 */

export const Backdrop: React.FC<{ readonly seed?: number }> = ({ seed = 0 }) => {
  const frame = useCurrentFrame();
  const { fps, durationInFrames } = useVideoConfig();
  const t = frame / fps;

  return (
    <AbsoluteFill style={{ backgroundColor: stage.black, overflow: "hidden" }}>
      {/* Warm core light, breathing slowly. */}
      <div
        style={{
          position: "absolute",
          width: 1500,
          height: 1500,
          left: "50%",
          top: 180,
          borderRadius: "50%",
          background:
            "radial-gradient(circle, rgba(229,169,96,0.20) 0%, rgba(229,169,96,0.06) 34%, rgba(229,169,96,0) 68%)",
          transform: `translate(-50%, ${Math.sin(t * 0.5 + seed) * 24}px) scale(${
            1 + Math.sin(t * 0.33) * 0.04
          })`,
          filter: "blur(20px)",
        }}
      />
      {/* Two slow-drifting bronze blobs give the darkness depth. */}
      <div
        style={{
          position: "absolute",
          width: 900,
          height: 900,
          left: -240 + Math.sin(t * 0.4 + seed) * 60,
          top: 900,
          borderRadius: "50%",
          background:
            "radial-gradient(circle, rgba(181,122,59,0.20) 0%, rgba(181,122,59,0) 66%)",
          filter: "blur(60px)",
        }}
      />
      <div
        style={{
          position: "absolute",
          width: 1000,
          height: 1000,
          right: -320 + Math.cos(t * 0.35) * 70,
          top: 120,
          borderRadius: "50%",
          background:
            "radial-gradient(circle, rgba(140,98,57,0.18) 0%, rgba(140,98,57,0) 64%)",
          filter: "blur(70px)",
        }}
      />
      {/* A cool counter-light in the far corner. One cool pack opposite the warm
          key is what stops a bronze-on-black frame from going muddy. */}
      <div
        style={{
          position: "absolute",
          width: 1200,
          height: 1200,
          right: -420,
          top: -260 + Math.cos(t * 0.27) * 40,
          borderRadius: "50%",
          background:
            "radial-gradient(circle, rgba(96,132,180,0.16) 0%, rgba(96,132,180,0) 62%)",
          filter: "blur(80px)",
        }}
      />
      {/* Floor: a dim, warm plane the objects can sit on. */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          bottom: -560,
          width: 2000,
          height: 1100,
          borderRadius: "50%",
          transform: "translateX(-50%)",
          background:
            "radial-gradient(ellipse at 50% 40%, rgba(229,169,96,0.16) 0%, rgba(229,169,96,0.04) 42%, rgba(0,0,0,0) 70%)",
          filter: "blur(30px)",
        }}
      />
      {/* Hairline horizon, which is what sells the 3D space. */}
      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 1340,
          height: 1,
          background:
            "linear-gradient(90deg, rgba(217,165,102,0) 0%, rgba(217,165,102,0.22) 32%, rgba(217,165,102,0.3) 50%, rgba(217,165,102,0.22) 68%, rgba(217,165,102,0) 100%)",
          opacity: interpolate(
            frame,
            [0, durationInFrames],
            [0.75, 1],
            clampOpts,
          ),
        }}
      />
    </AbsoluteFill>
  );
};

/**
 * Dust at several Z depths. Because the camera dollies, these drift at
 * different speeds - the cheapest, most convincing depth cue there is.
 */
export const Dust: React.FC<{ readonly count?: number }> = ({ count = 34 }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = frame / fps;

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        transformStyle: "preserve-3d",
        pointerEvents: "none",
      }}
    >
      {new Array(count).fill(0).map((_, i) => {
        const seed = i + 1;
        const depth = hash(seed) * 900 - 220;
        const size = 2 + hash(seed * 3.3) * 5;
        const drift = 18 + hash(seed * 5.1) * 46;
        const x = hash(seed * 7.7) * 1080;
        const y = hash(seed * 11.3) * 1920;
        return (
          <div
            key={i}
            style={{
              position: "absolute",
              left: x,
              top: y + Math.sin(t * 0.35 + seed) * drift,
              width: size,
              height: size,
              borderRadius: "50%",
              background:
                "radial-gradient(circle, rgba(255,236,205,0.85) 0%, rgba(255,236,205,0) 72%)",
              opacity: 0.14 + hash(seed * 13.9) * 0.4,
              transform: `translateZ(${depth}px) translateX(${
                Math.cos(t * 0.28 + seed) * drift * 0.5
              }px)`,
              filter: `blur(${depth < -100 ? 1.6 : 0.4}px)`,
            }}
          />
        );
      })}
    </div>
  );
};

/**
 * A receding floor grid. Two hairlines of bronze light in perspective, drifting
 * toward the camera: the cheapest way to turn a black backdrop into a room.
 */
export const FloorGrid: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = frame / fps;

  return (
    <div
      style={{
        position: "absolute",
        left: -400,
        right: -400,
        bottom: -120,
        height: 2400,
        transformStyle: "preserve-3d",
        transform: "perspective(820px) rotateX(73deg)",
        transformOrigin: "50% 100%",
        backgroundImage:
          "repeating-linear-gradient(0deg, rgba(217,165,102,0.5) 0 1.5px, transparent 1.5px 130px), repeating-linear-gradient(90deg, rgba(217,165,102,0.34) 0 1.5px, transparent 1.5px 130px)",
        backgroundPosition: `0px ${(t * 26) % 130}px`,
        maskImage:
          "linear-gradient(to top, rgba(0,0,0,0.85) 0%, rgba(0,0,0,0.35) 45%, rgba(0,0,0,0) 78%)",
        WebkitMaskImage:
          "linear-gradient(to top, rgba(0,0,0,0.85) 0%, rgba(0,0,0,0.35) 45%, rgba(0,0,0,0) 78%)",
        opacity: 0.8,
      }}
    />
  );
};

export const Vignette: React.FC = () => (
  <AbsoluteFill
    style={{
      pointerEvents: "none",
      background:
        "radial-gradient(ellipse at 50% 44%, rgba(0,0,0,0) 42%, rgba(0,0,0,0.42) 78%, rgba(0,0,0,0.72) 100%)",
    }}
  />
);

export const Grain: React.FC<{ readonly opacity?: number }> = ({ opacity = 0.07 }) => {
  const frame = useCurrentFrame();
  return (
    <AbsoluteFill style={{ pointerEvents: "none", opacity, mixBlendMode: "overlay" }}>
      {/* A still noise plate, nudged every frame so it reads as moving film grain.
          A real asset rather than a CSS background keeps Remotion's loader happy. */}
      <Img
        src={staticFile("grain.png")}
        style={{
          width: "112%",
          height: "112%",
          objectFit: "cover",
          transform: `translate(${(frame * 13) % 40 - 20}px, ${(frame * 29) % 40 - 20}px)`,
        }}
      />
    </AbsoluteFill>
  );
};

/**
 * The camera. A single perspective container for the whole film, so every beat
 * shares one continuous flight: a slow dolly in, a lazy breathing yaw and a
 * touch of handheld drift.
 */
export const World: React.FC<{
  readonly children: React.ReactNode;
  readonly dolly?: number;
  readonly yaw?: number;
  readonly shake?: number;
}> = ({ children, dolly = 1, yaw = 1, shake = 1 }) => {
  const frame = useCurrentFrame();
  const { fps, durationInFrames } = useVideoConfig();
  const t = frame / fps;
  const h = handheld(frame, fps, shake);

  const camZ = interpolate(frame, [0, durationInFrames], [-40, 150], {
    ...clampOpts,
  });
  const camYaw = Math.sin(t * 0.42) * 1.5 * yaw;
  const camPitch = Math.cos(t * 0.31 + 0.6) * 0.9 * yaw;

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        perspective: 1900,
        perspectiveOrigin: "50% 46%",
      }}
    >
      <div
        style={{
          position: "absolute",
          inset: 0,
          transformStyle: "preserve-3d",
          transform: `translateZ(${camZ * dolly}px) translate3d(${h.x}px, ${h.y}px, 0) rotateY(${camYaw}deg) rotateX(${camPitch}deg) rotate(${h.rotate}deg)`,
        }}
      >
        {children}
      </div>
    </div>
  );
};

/**
 * Wraps one beat in its entrance/exit flight. Beats overlap in time, so the
 * outgoing plane flying past the lens and the incoming one arriving from depth
 * cross each other in 3D - a cut that reads as one continuous camera move.
 */
export const BeatShell: React.FC<{
  readonly duration: number;
  readonly flight?: number;
  readonly children: React.ReactNode;
}> = ({ duration, flight = 420, children }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const env = beatEnvelope(frame, duration, fps, { flight });

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        transformStyle: "preserve-3d",
        transformOrigin: "50% 46%",
        transform: `translateZ(${env.z}px) rotateY(${env.rotateY}deg) rotateX(${env.rotateX}deg)`,
        opacity: env.opacity,
        filter: env.blur > 0.3 ? `blur(${env.blur}px)` : undefined,
      }}
    >
      {children}
    </div>
  );
};

/** A soft halo placed behind a subject. */
export const Halo: React.FC<{
  readonly size: number;
  readonly color?: string;
  readonly intensity?: number;
  readonly blur?: number;
  readonly style?: React.CSSProperties;
}> = ({ size, color = "rgba(229,169,96,0.42)", intensity = 1, blur = 0, style }) => (
  <div
    style={{
      position: "absolute",
      width: size,
      height: size,
      borderRadius: "50%",
      background: `radial-gradient(circle, ${color} 0%, rgba(229,169,96,0) 68%)`,
      opacity: intensity,
      filter: blur ? `blur(${blur}px)` : undefined,
      pointerEvents: "none",
      ...style,
    }}
  />
);
