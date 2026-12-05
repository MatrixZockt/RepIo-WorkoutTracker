import { Img, interpolate, staticFile, useCurrentFrame, useVideoConfig } from "remotion";
import { clamp01, clampOpts, float } from "./motion";
import { palette } from "../theme";

/**
 * The phone as a physical slab, not a picture in a rounded box.
 *
 * Three things do the heavy lifting: a real bezel with a specular edge, a glass
 * glare that sweeps across the screen (so the screen reads as glass and not as
 * an image), and a mirrored reflection on the floor below, faded with a mask.
 * The reflection is what makes the device look like it is standing in a room.
 */

type Phone3DProps = {
  readonly shot: string;
  readonly width?: number;
  /** Sweep phase in seconds - offset per beat so every scene gets its own glint. */
  readonly graceAt?: number;
  readonly reflection?: boolean;
  readonly glow?: number;
  readonly style?: React.CSSProperties;
};

export const Phone3D: React.FC<Phone3DProps> = ({
  shot,
  width = 596,
  graceAt = 0.35,
  reflection = true,
  glow = 1,
  style,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const bezel = Math.max(9, width * 0.017);
  const screenW = width - bezel * 2;
  // Every screenshot is 1080x2130, so height follows width exactly.
  const screenH = (screenW * 2130) / 1080;
  const height = screenH + bezel * 2;
  const radius = width * 0.088;

  // A single glint crosses the glass early in each beat.
  const sweep = ((frame / fps - graceAt) / 1.35) * 100;
  const sweepOn = frame / fps > graceAt ? 1 : 0;
  const breathe = float(frame, fps, 3.1, 5, 2);
  // The screen is never frozen: a slow push inside the glass keeps the UI alive.
  const live = interpolate(frame, [0, 160], [1.05, 1.0], clampOpts);

  return (
    <div
      style={{
        position: "relative",
        width,
        height,
        transformStyle: "preserve-3d",
        ...style,
      }}
    >
      {reflection ? (
        <div
          style={{
            position: "absolute",
            left: 0,
            top: height + 6,
            width,
            height: height * 0.6,
            overflow: "hidden",
            opacity: 0.16,
            transform: `scaleY(-1) translateY(${breathe.y * 0.4}px)`,
            maskImage:
              "linear-gradient(to bottom, rgba(0,0,0,0.85) 0%, rgba(0,0,0,0.35) 28%, rgba(0,0,0,0) 62%)",
            WebkitMaskImage:
              "linear-gradient(to bottom, rgba(0,0,0,0.85) 0%, rgba(0,0,0,0.35) 28%, rgba(0,0,0,0) 62%)",
            filter: "blur(3px)",
          }}
        >
          <div
            style={{
              width,
              height,
              borderRadius: radius,
              overflow: "hidden",
              backgroundColor: palette.canvas,
            }}
          >
            <Img
              src={staticFile(shot)}
              style={{ width: "100%", height: "100%", objectFit: "cover" }}
            />
          </div>
        </div>
      ) : null}

      {/* Back slab, offset in Z, giving the body a visible thickness at an angle. */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          borderRadius: radius,
          backgroundColor: "#080706",
          transform: "translateZ(-14px)",
          boxShadow: "0 0 0 1px rgba(255,226,186,0.10) inset",
        }}
      />

      {/* Real side walls: when the phone turns, these catch light and the device
          stops being a picture of a phone. */}
      <div
        style={{
          position: "absolute",
          left: 0,
          top: radius * 0.35,
          width: 14,
          height: height - radius * 0.7,
          transformOrigin: "left center",
          transform: "rotateY(-90deg)",
          borderRadius: 4,
          background:
            "linear-gradient(180deg, #6a5b4c 0%, #2a241f 30%, #0c0a09 70%, #4a3f35 100%)",
        }}
      />
      <div
        style={{
          position: "absolute",
          right: 0,
          top: radius * 0.35,
          width: 14,
          height: height - radius * 0.7,
          transformOrigin: "right center",
          transform: "rotateY(90deg)",
          borderRadius: 4,
          background:
            "linear-gradient(180deg, #5a4c3f 0%, #221d19 34%, #090807 72%, #3d332b 100%)",
        }}
      />

      {/* Bezel: a brushed metal frame lit from the top-left. */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          borderRadius: radius,
          padding: bezel,
          boxSizing: "border-box",
          background:
            "linear-gradient(152deg, #6b5f52 0%, #2b2521 16%, #141110 42%, #0b0908 62%, #3a3129 88%, #7d6a55 100%)",
          boxShadow: [
            `0 0 0 1px rgba(255,232,198,0.18) inset`,
            `0 55px 120px -30px rgba(0,0,0,0.85)`,
            `0 22px 50px -18px rgba(0,0,0,0.7)`,
            glow > 0
              ? `0 0 ${150 * glow}px rgba(255,224,178,${0.16 * glow})`
              : "",
          ]
            .filter(Boolean)
            .join(", "),
        }}
      >
        {/* Inner lip, catching light between frame and glass. */}
        <div
          style={{
            position: "absolute",
            inset: bezel - 1,
            borderRadius: radius - bezel + 1,
            boxShadow:
              "0 0 0 1.5px rgba(0,0,0,0.85), 0 1px 0 rgba(255,236,208,0.14) inset",
            pointerEvents: "none",
          }}
        />
        <div
          style={{
            position: "relative",
            width: screenW,
            height: screenH,
            borderRadius: radius - bezel,
            overflow: "hidden",
            backgroundColor: palette.canvas,
          }}
        >
          <Img
            name="Screenshot"
            src={staticFile(shot)}
            style={{
              width: "100%",
              height: "100%",
              objectFit: "cover",
              transform: `scale(${live})`,
              transformOrigin: "50% 40%",
              // A hair more contrast so the UI does not go milky on the dark stage.
              filter: "contrast(1.07) saturate(1.04) brightness(1.01)",
            }}
          />

          {/* Glass: a diagonal glint plus a faint top haze. */}
          <div
            style={{
              position: "absolute",
              inset: 0,
              background: `linear-gradient(114deg, rgba(255,255,255,0) 38%, rgba(255,255,255,${
                0.1 * sweepOn
              }) 46%, rgba(255,255,255,0.04) 51%, rgba(255,255,255,0) 58%)`,
              backgroundSize: "280% 100%",
              backgroundPosition: `${sweep}% 0`,
              mixBlendMode: "screen",
              opacity: clamp01(sweepOn),
              pointerEvents: "none",
            }}
          />
          <div
            style={{
              position: "absolute",
              inset: 0,
              background:
                "linear-gradient(180deg, rgba(255,255,255,0.05) 0%, rgba(255,255,255,0) 18%)",
              pointerEvents: "none",
            }}
          />
          {/* Punch-hole camera. */}
          <div
            style={{
              position: "absolute",
              top: screenH * 0.014,
              left: "50%",
              width: 16,
              height: 16,
              marginLeft: -8,
              borderRadius: 8,
              backgroundColor: "#100e0d",
              boxShadow: "0 0 0 1.5px rgba(255,255,255,0.06)",
            }}
          />
        </div>
      </div>

      {/* Screen bloom bleeding onto the bezel, so the UI lights the room. */}
      <div
        style={{
          position: "absolute",
          inset: bezel * 2,
          borderRadius: radius,
          boxShadow: `0 0 90px rgba(255,236,205,${0.1 * glow})`,
          pointerEvents: "none",
        }}
      />
      <div
        style={{
          position: "absolute",
          inset: 0,
          borderRadius: radius,
          boxShadow: `0 0 0 1px rgba(0,0,0,0.6) inset`,
          pointerEvents: "none",
        }}
      />
      <div
        style={{
          position: "absolute",
          left: "12%",
          right: "12%",
          top: -1,
          height: 2,
          borderRadius: 2,
          background:
            "linear-gradient(90deg, rgba(255,236,208,0) 0%, rgba(255,236,208,0.65) 50%, rgba(255,236,208,0) 100%)",
          filter: "blur(0.4px)",
          pointerEvents: "none",
        }}
      />
    </div>
  );
};
