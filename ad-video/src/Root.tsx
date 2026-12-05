import { Composition } from "remotion";
import { AdVideo, TOTAL_FRAMES } from "./AdVideo";

export const RemotionRoot: React.FC = () => {
  return (
    <Composition
      id="RepIoAd"
      component={AdVideo}
      durationInFrames={TOTAL_FRAMES}
      fps={30}
      width={1080}
      height={1920}
    />
  );
};
