import { useCurrentFrame, useVideoConfig } from "remotion";
import { Halo } from "../Stage";
import { Phone3D } from "../Phone3D";
import { KineticLine, Kicker, Caption, GoldRule } from "../Type";
import { Prop, FloatCard } from "../Props";
import { clamp01, float, orbit, pop, ramp } from "../motion";
import { stage } from "../../theme";

/**
 * Beat 1 - the hook. Darkness, one gold star igniting behind the type, a
 * dumbbell whipping past the lens, and the phone rising out of the floor glow.
 * Everything is already moving when the first frame lands.
 */
export const HookBeat: React.FC<{ readonly duration: number }> = ({ duration }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const o = orbit(frame, fps, { start: 0, end: duration / fps, fromY: -24, toY: 2 });

  const phoneRise = pop(frame, fps, 0.15, { damping: 17, stiffness: 70, mass: 1.2 });
  const glow = ramp(frame, fps, 0.1, 1.2);

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1500}
        color={`rgba(229,169,96,${0.22 * glow})`}
        style={{ left: "50%", top: 900, translate: "-50% 0" }}
      />

      {/* The star hangs between the type and the phone - a hero object in the
          middle distance, so the first frame already has three planes. */}
      <Prop
        kind="star"
        size={620}
        x={230}
        y={700}
        z={-320}
        delay={0.05}
        spin={-4}
        opacity={0.9}
        blur={16}
        seed={2}
      />

      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 148,
          translate: "-50% 0",
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          gap: 26,
        }}
      >
        <Kicker text="RepIo" start={0.05} size={26} style={{ letterSpacing: "0.5em" }} />
      </div>

      <div style={{ position: "absolute", left: 0, right: 0, top: 268 }}>
        <KineticLine
          text={"TRAIN LIKE\nA GAME."}
          start={0.18}
          size={150}
          stagger={0.1}
          gold={false}
          letterSpacing="-0.045em"
          lineHeight={0.96}
        />
      </div>

      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 632,
          display: "flex",
          justifyContent: "center",
        }}
      >
        <GoldRule start={0.85} width={220} />
      </div>

      <Caption
        text="Your workouts already count. Now they level up."
        start={0.95}
        size={38}
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 682,
          textAlign: "center",
          color: "rgba(251,248,244,0.7)",
        }}
      />

      {/* Phone emerges from the floor, already tilted in 3D. */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 1090,
          translate: "-50% 0",
          perspective: 1600,
          transformStyle: "preserve-3d",
          transform: `translateY(${(1 - phoneRise) * 420}px)`,
          opacity: clamp01(phoneRise * 1.5),
        }}
      >
        <div
          style={{
            transformStyle: "preserve-3d",
            transform: `rotateX(${22 - phoneRise * 12}deg) rotateY(${o.rotateY * 0.95}deg) scale(${
              0.86 + phoneRise * 0.05
            })`,
          }}
        >
          <Phone3D shot="shots/home.png" width={720} graceAt={0.6} glow={1.2} />
        </div>
      </div>

      {/* Chrome dumbbell swings in from the bottom left, in front of the phone,
          so the first beat already has a foreground, midground and background. */}
      <Prop
        kind="dumbbell"
        size={560}
        x={560}
        y={1490}
        z={420}
        delay={0.35}
        rotate={-16}
        rotateY={-32}
        spin={7}
        blur={20}
        seed={7}
      />
    </div>
  );
};

/**
 * Beat 2 - "Free. No ads." The promise gets the biggest type in the film, the
 * phone is turned nearly side-on so its edge catches the light, and cards peel
 * out into the foreground.
 */
export const FreeBeat: React.FC<{ readonly duration: number }> = ({ duration }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const o = orbit(frame, fps, {
    start: 0,
    end: duration / fps,
    fromY: 20,
    toY: 8,
    fromX: -4,
    toX: 4,
  });
  const drift = float(frame, fps, 5.2, 10, 4);
  const phoneIn = pop(frame, fps, 0.1, { damping: 18, stiffness: 85 });

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1300}
        color="rgba(229,169,96,0.30)"
        style={{ left: "78%", top: 780, translate: "-50% 0" }}
      />

      <div style={{ position: "absolute", left: 92, top: 150 }}>
        <Kicker text="No subscription" start={0.15} size={24} />
      </div>

      <div style={{ position: "absolute", left: 86, top: 208, right: 40 }}>
        <KineticLine
          text={"Free."}
          start={0.2}
          align="left"
          size={228}
          stagger={0.06}
          letterSpacing="-0.055em"
        />
        <div style={{ marginTop: 8 }}>
          <KineticLine
            text={"No ads."}
            start={0.42}
            align="left"
            size={228}
            stagger={0.06}
            gold
            letterSpacing="-0.055em"
          />
        </div>
      </div>

      <div style={{ position: "absolute", left: 92, top: 950 }}>
        <GoldRule start={0.95} width={300} />
      </div>

      <Caption
        text="Every exercise. Every level. Nothing locked."
        start={1.05}
        size={38}
        style={{ position: "absolute", left: 94, top: 995 }}
      />

      {/* Phone swung toward camera, cropped by the right edge so it feels close. */}
      <div
        style={{
          position: "absolute",
          left: 470,
          top: 1100,
          perspective: 1500,
          transformStyle: "preserve-3d",
          transform: `translateY(${(1 - phoneIn) * 300 + drift.y}px) translateX(${drift.x}px)`,
          opacity: clamp01(phoneIn * 1.6),
        }}
      >
        <div
          style={{
            transformStyle: "preserve-3d",
            transform: `rotateY(${-34 + o.rotateY * 0.4}deg) rotateX(${6 + o.rotateX * 0.4}deg) scale(${
              0.92 + phoneIn * 0.04
            })`,
          }}
        >
          <Phone3D shot="shots/workout.png" width={760} graceAt={0.75} glow={1.4} />
        </div>
      </div>

      <FloatCard
        src="cards/a_level.png"
        width={430}
        x={18}
        y={1270}
        z={320}
        rotate={-5}
        delay={0.8}
        seed={5}
      />

      <Prop
        kind="orb"
        size={190}
        x={760}
        y={300}
        z={300}
        delay={0.55}
        blur={14}
        seed={9}
      />
    </div>
  );
};

/** Shared background helper for beats that want the paper-light look. */
export const LightStage: React.FC<{ readonly children: React.ReactNode }> = ({
  children,
}) => (
  <div
    style={{
      position: "absolute",
      inset: 0,
      background:
        "radial-gradient(ellipse at 50% 30%, #1a1310 0%, #0d0a08 55%, #070504 100%)",
      overflow: "hidden",
    }}
  >
    <div style={{ position: "absolute", inset: 0, color: stage.paper }}>{children}</div>
  </div>
);
