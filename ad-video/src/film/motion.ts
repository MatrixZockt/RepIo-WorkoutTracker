import { Easing, interpolate, spring } from "remotion";

/**
 * The film's motion language, in one place.
 *
 * Everything is built from three ideas: (1) nothing is ever static - the camera
 * always drifts and breathes, (2) entrances are springy and overshoot slightly,
 * exits are eased and decisively fast, and (3) elements live at different Z
 * depths so a single camera move produces real parallax instead of a flat slide.
 */

export const EASE_OUT = Easing.bezier(0.16, 1, 0.3, 1);
export const EASE_IN = Easing.bezier(0.7, 0, 0.84, 0);
export const EASE_IN_OUT = Easing.bezier(0.65, 0, 0.35, 1);

export const clampOpts = {
  extrapolateLeft: "clamp",
  extrapolateRight: "clamp",
} as const;

export const clamp01 = (v: number) => Math.min(1, Math.max(0, v));

/** Deterministic noise, so a particle field is identical on every render. */
export const hash = (n: number) => {
  const x = Math.sin(n * 127.1 + 311.7) * 43758.5453123;
  return x - Math.floor(x);
};

/** 0..1 with an eased in/out over [start, end] seconds. */
export const ramp = (
  frame: number,
  fps: number,
  start: number,
  end: number,
  easing: (t: number) => number = EASE_OUT,
) =>
  interpolate(frame, [start * fps, end * fps], [0, 1], {
    ...clampOpts,
    easing,
  });

/** Springy entrance that lands on 1 with a slight overshoot. */
export const pop = (
  frame: number,
  fps: number,
  delaySeconds = 0,
  config: { damping?: number; stiffness?: number; mass?: number } = {},
) =>
  spring({
    frame: frame - delaySeconds * fps,
    fps,
    config: { damping: 18, stiffness: 110, mass: 0.9, ...config },
  });

/**
 * Continuous handheld camera drift: two incommensurate sines per axis so the
 * loop never reads as a loop. Amplitude is in px, rotation in degrees.
 */
export const handheld = (frame: number, fps: number, amount = 1) => {
  const t = frame / fps;
  return {
    x: (Math.sin(t * 0.9) * 3.2 + Math.sin(t * 2.3 + 1.1) * 1.4) * amount,
    y: (Math.cos(t * 0.7 + 0.4) * 2.6 + Math.sin(t * 1.9 + 2.2) * 1.1) * amount,
    rotate: (Math.sin(t * 0.55 + 0.8) * 0.16 + Math.sin(t * 1.7) * 0.07) * amount,
  };
};

/**
 * Beat envelope: how a scene enters and leaves the camera.
 * The outgoing beat pushes past the lens, the incoming one arrives from behind
 * the viewer's shoulder - the move that makes cuts feel like one continuous
 * flight rather than a slideshow.
 */
export const beatEnvelope = (
  local: number,
  duration: number,
  fps: number,
  opts: { inDur?: number; outDur?: number; flight?: number } = {},
) => {
  const { inDur = 0.46, outDur = 0.26, flight = 560 } = opts;
  const inFrames = inDur * fps;
  const outFrames = outDur * fps;

  const enter = spring({
    frame: local,
    fps,
    config: { damping: 26, stiffness: 210, mass: 1 },
    durationInFrames: Math.round(inFrames),
  });

  const exit = interpolate(
    local,
    [duration - outFrames, duration - 2],
    [0, 1],
    { ...clampOpts, easing: EASE_IN },
  );

  return {
    enter,
    exit,
    // Positive Z is toward the viewer: exiting scenes fly past the camera.
    z: (1 - enter) * -flight + exit * flight * 1.6,
    rotateY: (1 - enter) * -11 + exit * 12,
    rotateX: (1 - enter) * 3 - exit * 4,
    opacity: clamp01(enter * 1.4) * Math.pow(1 - exit, 1.5),
    blur: exit * 10,
  };
};

/** Slow orbital "camera" around the phone: returns 3D transform pieces. */
export const orbit = (
  frame: number,
  fps: number,
  { start = 0, end = 4, fromY = -14, toY = 6, fromX = 6, toX = -2 } = {},
) => ({
  rotateY: interpolate(frame, [start * fps, end * fps], [fromY, toY], {
    ...clampOpts,
    easing: EASE_IN_OUT,
  }),
  rotateX: interpolate(frame, [start * fps, end * fps], [fromX, toX], {
    ...clampOpts,
    easing: EASE_IN_OUT,
  }),
});

/** Idle float for props: never too big, never perfectly periodic. */
export const float = (
  frame: number,
  fps: number,
  seed: number,
  ampY = 14,
  ampX = 6,
) => {
  const t = frame / fps;
  return {
    x: Math.sin(t * 0.8 + seed * 2.1) * ampX + Math.sin(t * 1.9 + seed) * ampX * 0.35,
    y: Math.cos(t * 0.65 + seed * 1.7) * ampY + Math.sin(t * 1.5 + seed * 3) * ampY * 0.3,
    rotate: Math.sin(t * 0.5 + seed) * 4 + Math.cos(t * 1.1 + seed * 2) * 2,
  };
};
