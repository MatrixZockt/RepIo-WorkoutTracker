import { Img, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { Halo } from "../Stage";
import { KineticLine, Caption, Kicker } from "../Type";
import { Prop } from "../Props";
import { clamp01, float, pop, ramp } from "../motion";
import { stage } from "../../theme";

/** The Play triangle, drawn from the real logo's four facets. */
const PlayBadge: React.FC<{ readonly size: number }> = ({ size }) => (
  <svg width={size} height={size * 1.1} viewBox="0 0 40 44">
    <path d="M2 2 L24 22 L2 42 Z" fill="#34A853" />
    <path d="M2 2 L24 22 L33 13 Z" fill="#4285F4" />
    <path d="M24 22 L33 13 L38 22 Z" fill="#FBBC04" />
    <path d="M2 42 L24 22 L33 31 Z" fill="#EA4335" />
  </svg>
);

/**
 * Beat 6 - the close. Everything converges on the icon: the halo blooms, the
 * phone drops back into the haze, and the store badge lands with weight.
 */
export const CtaBeat: React.FC<{ readonly duration: number }> = ({ duration }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const icon = pop(frame, fps, 0.05, { damping: 14, stiffness: 90, mass: 1 });
  const bloom = ramp(frame, fps, 0, 1.4);
  const badge = pop(frame, fps, 0.75, { damping: 16, stiffness: 95 });
  const t = frame / fps;
  const drift = float(frame, fps, 1.7, 6, 3);

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1500 + bloom * 200}
        color={`rgba(229,169,96,${0.16 + bloom * 0.2})`}
        style={{ left: "50%", top: 620, translate: "-50% 0" }}
      />

      <div style={{ position: "absolute", left: 0, right: 0, top: 200, display: "flex", justifyContent: "center" }}>
        <Kicker text="RepIo" start={0.05} size={24} style={{ letterSpacing: "0.5em" }} />
      </div>

      {/* Icon: a real photo of the app icon, tilted like an object on a table. */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 300,
          translate: "-50% 0",
          perspective: 1200,
          transformStyle: "preserve-3d",
        }}
      >
        <div
          style={{
            transform: `translateZ(${(1 - icon) * -260}px) rotateX(${(1 - icon) * 36}deg) rotateY(${
              -14 + Math.sin(t * 0.45) * 5 + drift.x * 0.2
            }deg) scale(${0.8 + icon * 0.2})`,
            opacity: clamp01(icon * 1.4),
            filter: `drop-shadow(0 40px 70px rgba(0,0,0,0.75)) drop-shadow(0 0 60px rgba(255,214,160,0.18))`,
          }}
        >
          <Img
            name="App icon"
            src={staticFile("icon.png")}
            style={{ width: 240, height: 240, borderRadius: 56, display: "block" }}
          />
        </div>
      </div>

      <div style={{ position: "absolute", left: 0, right: 0, top: 610 }}>
        <KineticLine text="RepIo" start={0.22} size={168} letterSpacing="-0.05em" />
      </div>

      <Caption
        text="Now on Google Play."
        start={0.5}
        size={54}
        color="rgba(251,248,244,0.86)"
        style={{ position: "absolute", left: 0, right: 0, top: 830, textAlign: "center" }}
      />

      {/* Store badge */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 950,
          translate: "-50% 0",
          transform: `translateY(${(1 - badge) * 60}px) scale(${0.86 + badge * 0.14})`,
          opacity: clamp01(badge * 1.5),
          display: "flex",
          alignItems: "center",
          gap: 26,
          padding: "28px 58px",
          borderRadius: 26,
          background: "linear-gradient(160deg, #F7F3EC 0%, #E7DED0 100%)",
          boxShadow:
            "0 34px 70px -22px rgba(0,0,0,0.85), 0 1px 0 rgba(255,255,255,0.9) inset, 0 0 60px rgba(217,165,102,0.18)",
        }}
      >
        <PlayBadge size={58} />
        <div style={{ display: "flex", flexDirection: "column", lineHeight: 1.1, color: "#1C1815" }}>
          <span style={{ fontSize: 26, fontWeight: 600, opacity: 0.72, letterSpacing: "0.08em" }}>
            GET IT ON
          </span>
          <span style={{ fontSize: 56, fontWeight: 800, letterSpacing: "-0.02em" }}>
            Google Play
          </span>
        </div>
      </div>

      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 1180,
          display: "flex",
          justifyContent: "center",
          gap: 22,
          opacity: ramp(frame, fps, 1.15, 1.7),
        }}
      >
        <span style={{ fontSize: 40, fontWeight: 800, color: stage.gold, letterSpacing: "0.06em" }}>
          FREE
        </span>
        <span style={{ fontSize: 40, fontWeight: 500, color: "rgba(251,248,244,0.4)" }}>·</span>
        <span style={{ fontSize: 40, fontWeight: 800, color: stage.gold, letterSpacing: "0.06em" }}>
          NO ADS
        </span>
        <span style={{ fontSize: 40, fontWeight: 500, color: "rgba(251,248,244,0.4)" }}>·</span>
        <span style={{ fontSize: 40, fontWeight: 800, color: stage.gold, letterSpacing: "0.06em" }}>
          ANDROID
        </span>
      </div>

      <Caption
        text="The smart way to train."
        start={1.3}
        size={34}
        color="rgba(251,248,244,0.42)"
        style={{ position: "absolute", left: 0, right: 0, top: 1268, textAlign: "center" }}
      />

      <Prop kind="star" size={330} x={-40} y={690} z={300} delay={0.5} spin={-6} blur={16} seed={23} />
      <Prop kind="ring" size={240} x={830} y={980} z={380} delay={0.7} spin={9} blur={12} seed={27} />
      <Prop kind="orb" size={190} x={60} y={1370} z={300} delay={0.9} blur={12} seed={29} />

      {/* Final bloom pulse. */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          background:
            "radial-gradient(circle at 50% 58%, rgba(255,226,186,0.18) 0%, rgba(255,226,186,0) 55%)",
          opacity: Math.max(0, Math.sin((t - duration / fps + 0.7) * 2)) * 0.9,
          pointerEvents: "none",
        }}
      />
    </div>
  );
};
