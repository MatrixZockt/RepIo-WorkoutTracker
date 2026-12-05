import { AbsoluteFill, Sequence } from "remotion";
import { Backdrop, BeatShell, Dust, Grain, Vignette, World } from "./film/Stage";
import { HookBeat, FreeBeat } from "./film/beats/IntroBeats";
import { ProgressBeat, TodayBeat, TrainBeat } from "./film/beats/MidBeats";
import { CtaBeat } from "./film/beats/CtaBeat";
import { LevelUpBeat } from "./film/beats/LevelUpBeat";
import { font, stage } from "./theme";

/**
 * RepIo - 20 seconds, vertical, one continuous flight.
 *
 * There is no scene-to-scene background swap: a single warm room, a single
 * camera that never stops drifting, and six beats that fly toward the lens as
 * they hand over. Beats overlap by ~0.4s, so the cuts happen inside the move.
 */

type Beat = {
  readonly id: string;
  readonly start: number;
  readonly len: number;
  readonly beat: React.ReactNode;
};

export const BEATS: Beat[] = [
  { id: "Hook", start: 0, len: 112, beat: <HookBeat duration={112} /> },
  { id: "Free", start: 107, len: 106, beat: <FreeBeat duration={106} /> },
  { id: "Today", start: 208, len: 108, beat: <TodayBeat duration={108} /> },
  { id: "Train", start: 311, len: 106, beat: <TrainBeat duration={106} /> },
  { id: "LevelUp", start: 412, len: 96, beat: <LevelUpBeat /> },
  { id: "Progress", start: 503, len: 108, beat: <ProgressBeat duration={108} /> },
  { id: "CTA", start: 606, len: 108, beat: <CtaBeat duration={108} /> },
];

export const TOTAL_FRAMES = 714;

export const AdVideo: React.FC = () => {
  return (
    <AbsoluteFill style={{ backgroundColor: stage.black, fontFamily: font }}>
      <Backdrop />
      <World>
        <Dust />
        {BEATS.map((b) => (
          <Sequence key={b.id} name={b.id} from={b.start} durationInFrames={b.len}>
            <BeatShell duration={b.len}>{b.beat}</BeatShell>
          </Sequence>
        ))}
      </World>
      <Vignette />
      <Grain />
      {/* A hairline of warm light at the very bottom: the room's edge. */}
      <AbsoluteFill style={{ pointerEvents: "none" }}>
        <div
          style={{
            position: "absolute",
            left: 0,
            right: 0,
            bottom: 0,
            height: 260,
            background:
              "linear-gradient(0deg, rgba(229,169,96,0.10) 0%, rgba(229,169,96,0) 100%)",
          }}
        />
      </AbsoluteFill>
    </AbsoluteFill>
  );
};
