import { useCurrentFrame, useVideoConfig } from "remotion";
import { Halo } from "../Stage";
import { Phone3D } from "../Phone3D";
import { KineticLine, Kicker, Caption, GoldRule } from "../Type";
import { Prop, FloatCard, Bars3D } from "../Props";
import { clamp01, float, orbit, pop, ramp } from "../motion";
import { stage } from "../../theme";

/**
 * Beat 3 - today's plan. The one beat that is calm on purpose: the phone lands
 * square to camera, and the fragments of the app float out around it at three
 * depths. A breath between the hook and the training beat.
 */
export const TodayBeat: React.FC<{ readonly duration: number }> = ({ duration }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const o = orbit(frame, fps, {
    start: 0,
    end: duration / fps,
    fromY: -28,
    toY: -2,
    fromX: 8,
    toX: 2,
  });
  const phoneIn = pop(frame, fps, 0.08, { damping: 18, stiffness: 78 });
  const drift = float(frame, fps, 8.3, 8, 3);

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1250}
        color="rgba(229,169,96,0.24)"
        style={{ left: "50%", top: 700, translate: "-50% 0" }}
      />

      <div style={{ position: "absolute", left: 0, right: 0, top: 118 }}>
        <div style={{ display: "flex", justifyContent: "center" }}>
          <Kicker text="Today's plan" start={0.1} size={25} />
        </div>
      </div>

      <div style={{ position: "absolute", left: 0, right: 0, top: 186 }}>
        <KineticLine
          text={"Your workout,\nready before you are."}
          start={0.18}
          size={100}
          stagger={0.075}
          letterSpacing="-0.04em"
          lineHeight={1.04}
        />
      </div>

      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 596,
          translate: "-50% 0",
          perspective: 1600,
          transformStyle: "preserve-3d",
          transform: `translateY(${(1 - phoneIn) * 260 + drift.y}px)`,
          opacity: clamp01(phoneIn * 1.7),
        }}
      >
        <div
          style={{
            transformStyle: "preserve-3d",
            transform: `rotateY(${o.rotateY * 0.95}deg) rotateX(${o.rotateX * 0.5}deg) scale(${
              0.94 + phoneIn * 0.03
            })`,
          }}
        >
          <Phone3D shot="shots/home.png" width={560} graceAt={0.5} glow={1.1} />
        </div>
      </div>

      <FloatCard
        src="cards/a_level.png"
        width={330}
        x={640}
        y={660}
        z={210}
        rotate={5}
        delay={0.55}
        seed={3}
      />
      <FloatCard
        src="cards/a_donut.png"
        width={400}
        x={18}
        y={1160}
        z={320}
        rotate={-6}
        delay={0.72}
        seed={6}
      />
      <FloatCard
        src="cards/a_output.png"
        width={380}
        x={636}
        y={1440}
        z={380}
        rotate={4}
        delay={0.9}
        seed={11}
      />

      <Caption
        text="Sets, load and duration — decided for you."
        start={1.15}
        size={36}
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          bottom: 96,
          textAlign: "center",
        }}
      />
    </div>
  );
};

/**
 * Beat 4 - training. The phone turns away and the dumbbell flies in from the
 * right, motion-blurred, passing the camera plane. This is the loudest beat.
 */
export const TrainBeat: React.FC<{ readonly duration: number }> = ({ duration }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const o = orbit(frame, fps, {
    start: 0,
    end: duration / fps,
    fromY: 28,
    toY: 4,
    fromX: -3,
    toX: 5,
  });
  const phoneIn = pop(frame, fps, 0.05, { damping: 17, stiffness: 82 });
  const drift = float(frame, fps, 2.7, 9, 4);
  const sweep = ramp(frame, fps, 0.2, 1.6);

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1200}
        color={`rgba(229,169,96,${0.18 + sweep * 0.14})`}
        style={{ left: "62%", top: 720, translate: "-50% 0" }}
      />

      <div style={{ position: "absolute", left: 88, top: 132 }}>
        <Kicker text="Train" start={0.1} size={25} />
      </div>

      <div style={{ position: "absolute", left: 86, right: 80, top: 200 }}>
        <KineticLine
          text={"Every set,\ncounted."}
          start={0.16}
          align="left"
          size={116}
          stagger={0.08}
          letterSpacing="-0.042em"
          lineHeight={1.0}
        />
      </div>

      <div style={{ position: "absolute", left: 88, top: 480 }}>
        <GoldRule start={0.7} width={240} />
      </div>

      <div
        style={{
          position: "absolute",
          left: 262,
          top: 560,
          perspective: 1600,
          transformStyle: "preserve-3d",
          transform: `translateY(${(1 - phoneIn) * 300 + drift.y}px) translateX(${drift.x}px)`,
          opacity: clamp01(phoneIn * 1.7),
        }}
      >
        <div
          style={{
            transformStyle: "preserve-3d",
            transform: `rotateY(${8 + o.rotateY * 0.9}deg) rotateX(${6 + o.rotateX * 0.5}deg) scale(${
              0.93 + phoneIn * 0.04
            })`,
          }}
        >
          <Phone3D shot="shots/workout.png" width={560} graceAt={0.45} glow={1.2} />
        </div>
      </div>

      <FloatCard
        src="cards/w_workwent.png"
        width={400}
        x={18}
        y={880}
        z={320}
        rotate={-5}
        delay={0.62}
        seed={4}
      />

      {/* The dumbbell crosses in front of the phone's lower third, big and fast. */}
      <Prop
        kind="dumbbell"
        size={540}
        x={560}
        y={1215}
        z={420}
        delay={0.5}
        rotate={-14}
        rotateY={-26}
        spin={7}
        blur={22}
        seed={13}
      />

      <Prop
        kind="ring"
        size={300}
        x={770}
        y={330}
        z={320}
        delay={0.72}
        spin={-9}
        blur={12}
        seed={19}
      />

      <Caption
        text="Guided set by set, logged as you go."
        start={1.05}
        size={36}
        style={{ position: "absolute", left: 0, right: 0, bottom: 80, textAlign: "center" }}
      />
    </div>
  );
};

/**
 * Beat 5 - progress. The phone slides left and the numbers take over: extrued
 * gold bars rise out of the floor in 3D, each landing on its own beat.
 */
export const ProgressBeat: React.FC<{ readonly duration: number }> = ({ duration }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const o = orbit(frame, fps, {
    start: 0,
    end: duration / fps,
    fromY: -26,
    toY: -2,
    fromX: 4,
    toX: -2,
  });
  const phoneIn = pop(frame, fps, 0.06, { damping: 18, stiffness: 80 });
  const drift = float(frame, fps, 4.4, 7, 3);

  return (
    <div style={{ position: "absolute", inset: 0 }}>
      <Halo
        size={1150}
        color="rgba(229,169,96,0.2)"
        style={{ left: "28%", top: 760, translate: "-50% 0" }}
      />

      <div style={{ position: "absolute", left: 88, top: 132 }}>
        <Kicker text="Progress" start={0.1} size={25} />
      </div>

      <div style={{ position: "absolute", left: 86, right: 70, top: 200 }}>
        <KineticLine
          text={"Every rep\nadds up."}
          start={0.16}
          align="left"
          size={116}
          stagger={0.08}
          letterSpacing="-0.042em"
          lineHeight={1.0}
        />
      </div>

      <div style={{ position: "absolute", left: 88, top: 480 }}>
        <GoldRule start={0.7} width={240} />
      </div>

      <div
        style={{
          position: "absolute",
          left: 24,
          top: 600,
          perspective: 1600,
          transformStyle: "preserve-3d",
          transform: `translateY(${(1 - phoneIn) * 280 + drift.y}px) translateX(${drift.x}px)`,
          opacity: clamp01(phoneIn * 1.7),
        }}
      >
        <div
          style={{
            transformStyle: "preserve-3d",
            transform: `rotateY(${-14 + o.rotateY * 0.9}deg) rotateX(${4 + o.rotateX * 0.5}deg) scale(${
              0.93 + phoneIn * 0.04
            })`,
          }}
        >
          <Phone3D shot="shots/analytics.png" width={560} graceAt={0.55} glow={1.1} />
        </div>
      </div>

      {/* The 3D chart, in front of the phone and to its right. */}
      <Bars3D
        width={360}
        height={370}
        x={520}
        y={1170}
        z={220}
        delay={0.45}
        values={[0.3, 0.42, 0.36, 0.56, 0.72, 0.92]}
      />


      <FloatCard
        src="cards/a_output.png"
        width={370}
        x={640}
        y={540}
        z={320}
        rotate={5}
        delay={0.7}
        seed={8}
      />


      <Caption
        text="Strength trend, volume and consistency — in one place."
        start={1.15}
        size={34}
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          bottom: 72,
          textAlign: "center",
        }}
      />
    </div>
  );
};

export const StagePaper = stage.paper;
