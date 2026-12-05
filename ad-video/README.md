# RepIo ad film

1080x1920, 30fps, 23.8s. One continuous 3D camera move through a warm, dark
studio: six product beats plus a level-up climax, no flat scene swaps.

**Render**

```console
npm run dev                                   # Remotion Studio
npx remotion render RepIoAd out/RepIoAd-3D.mp4 --concurrency=12
npx remotion still RepIoAd out/frame.png --frame=430
```

## Structure

| Beat | Frames | What happens |
| --- | --- | --- |
| Hook | 0-112 | "TRAIN LIKE A GAME." - star emblem, phone rises out of the floor glow |
| Free | 107-213 | "Free. No ads." with the phone swung nearly side-on and a card peeling out |
| Today | 208-316 | Home screen, fragment cards floating at three depths |
| Train | 311-417 | Workout screen, dumbbell crossing in front of the lens |
| Level up | 412-508 | Gold rays, slamming star, sparks, Lv. 13 -> 14 |
| Progress | 503-611 | Analytics screen and extruded gold bars rising |
| CTA | 606-714 | Icon, store badge, "FREE - NO ADS - ANDROID" |

Beats overlap by 5 frames; each one flies toward the lens on exit and arrives
from depth on entry, so cuts happen inside the camera move.

## Code map

- `src/film/motion.ts` - easing, springs, handheld drift, beat envelope, orbit.
- `src/film/Stage.tsx` - backdrop light, dust, grain, vignette, the shared
  `World` camera (`perspective` + dolly + breathing yaw + handheld) and
  `BeatShell` (per-beat entrance/exit flight).
- `src/film/Phone3D.tsx` - the device as a real slab: bezel, side walls, glass
  glare sweep, live screen push, floor reflection.
- `src/film/Type.tsx` - per-word 3D mask reveals, kicker, gold rule, captions.
- `src/film/Props.tsx` - raymarched props, app cards as floating slabs, the 3D
  bar chart, glass stat chips.
- `src/film/beats/*.tsx` - layout and choreography per beat.
- `src/theme.ts` - the app palette (sampled from real screenshots) plus the
  film's stage palette and gold gradients.

## The 3D props

`tools/render-props.mjs` is a small SDF raymarcher (worker threads, bounding
sphere rejection, soft shadows, procedural studio environment) that renders the
gold star, chrome dumbbell, ring and pearl to transparent PNGs:

```console
node tools/render-props.mjs            # all props at 1200px
node tools/render-props.mjs star 1200  # one prop
```

Output lands in `public/props/`. Because they are flat renders, keep their Y
spin small in the film - a few degrees reads as a turn, twenty turns them
edge-on.
