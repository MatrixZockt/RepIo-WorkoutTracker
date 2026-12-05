import { interpolate, useCurrentFrame, useVideoConfig } from "remotion";
import { Halo } from "../Stage";
import { KineticLine, Kicker, Caption } from "../Type";
import { Prop } from "../Props";
import { clamp01, clampOpts, hash, pop, ramp } from "../motion";
import { goldText, stage } from "../../theme";

/**
 * The payoff beat: the workout ends, the app levels you up. Gold rays open
 * behind a star that slams in from depth, sparks fly past the lens, and the
 * level counter rolls 13 -> 14. This is the moment the ad is actually selling.
 */
export const LevelUpBeat: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const t = frame / fps;

  const rays = ramp(frame, fps, 0, 0.85);
  const text = pop(frame, fps, 0.42, { damping: 18, stiffness: 140 });
  const counter = ramp(frame, fps, 0.75, 1.25);

  // The counter rolls 13 -> 14 as it lands.
  const level = Math.round(interpolate(frame, [0.75 * fps, 1.35 * fps], [13, 14], clampOpts));

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1900}
        color={`rgba(229,169,96,${0.3 + rays * 0.2})`}
        style={{ left: "50%", top: 860, translate: "-50% -50%" }}
      />

      {/* Rays: a repeating conic gradient, rotated slowly, masked into a disc. */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 870,
          width: 2000,
          height: 2000,
          translate: "-50% -50%",
          transform: `rotate(${t * 9}deg) scale(${0.6 + rays * 0.4})`,
          background:
            "repeating-conic-gradient(from 0deg, rgba(255,214,160,0.16) 0deg 1.5deg, rgba(255,214,160,0) 1.5deg 11deg)",
          maskImage:
            "radial-gradient(circle, rgba(0,0,0,0.9) 0%, rgba(0,0,0,0.5) 34%, rgba(0,0,0,0) 62%)",
          WebkitMaskImage:
            "radial-gradient(circle, rgba(0,0,0,0.9) 0%, rgba(0,0,0,0.5) 34%, rgba(0,0,0,0) 62%)",
          opacity: rays,
        }}
      />

      {/* Sparks thrown outward, each on its own arc. */}
      {new Array(26).fill(0).map((_, i) => {
        const seed = i + 1;
        const angle = hash(seed * 3.1) * Math.PI * 2;
        const dist = (240 + hash(seed * 7.3) * 620) * clamp01(rays * 1.2);
        const size = 3 + hash(seed * 5.7) * 7;
        const fade = 1 - clamp01((frame / fps - 0.5) / 2.4);
        return (
          <div
            key={i}
            style={{
              position: "absolute",
              left: 540,
              top: 830,
              width: size,
              height: size,
              borderRadius: "50%",
              background: "radial-gradient(circle, #FFF2DA 0%, rgba(255,214,160,0) 72%)",
              transform: `translate(${Math.cos(angle) * dist}px, ${
                Math.sin(angle) * dist * 0.92
              }px)`,
              opacity: fade * 0.9,
            }}
          />
        );
      })}

      <Prop
        kind="star"
        size={500}
        x={290}
        y={620}
        z={260}
        delay={0.05}
        spin={-5}
        blur={26}
        seed={31}
      />

      <div style={{ position: "absolute", left: 0, right: 0, top: 300, display: "flex", justifyContent: "center" }}>
        <Kicker text="Level up" start={0.35} size={26} />
      </div>

      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 400,
          opacity: clamp01(text * 1.4),
          transform: `translateY(${(1 - text) * 70}px) scale(${0.9 + text * 0.1})`,
        }}
      >
        <KineticLine
          text="LEVEL UP"
          start={0.34}
          size={186}
          stagger={0.07}
          gold
          letterSpacing="-0.04em"
        />
      </div>

      {/* Level counter */}
      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 1120,
          display: "flex",
          justifyContent: "center",
          alignItems: "center",
          gap: 34,
          opacity: counter,
          transform: `translateY(${(1 - counter) * 30}px)`,
        }}
      >
        <div style={{ fontSize: 54, fontWeight: 700, color: "rgba(251,248,244,0.42)" }}>
          Lv. 13
        </div>
        <div
          style={{
            fontSize: 46,
            color: stage.gold,
            transform: `translateX(${(1 - counter) * -8}px)`,
          }}
        >
          →
        </div>
        <div
          style={{
            fontSize: 96,
            fontWeight: 800,
            letterSpacing: "-0.03em",
            backgroundImage: goldText,
            WebkitBackgroundClip: "text",
            backgroundClip: "text",
            color: "transparent",
            filter: "drop-shadow(0 8px 26px rgba(217,165,102,0.35))",
          }}
        >
          Lv. {level}
        </div>
      </div>

      <Caption
        text="Every set logged. Every level earned."
        start={1.15}
        size={38}
        style={{ position: "absolute", left: 0, right: 0, top: 1260, textAlign: "center" }}
      />

      <Prop kind="ring" size={210} x={-40} y={1330} z={320} delay={0.75} spin={10} blur={14} seed={37} />
      <Prop kind="orb" size={170} x={880} y={420} z={300} delay={0.9} blur={12} seed={41} />
    </div>
  );
};
