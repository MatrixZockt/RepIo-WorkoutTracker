"""GENERATED from strengthlevel.com on 2026-11-11 (data cutoff stated on the pages:
10 March 2026) by curl + a row-by-row parse of each page's "By Bodyweight" tables.
Do not hand-edit a number here: re-fetch the page and regenerate.

Five tiers per entry - Beginner, Novice, Intermediate, Advanced, Elite = stronger
than 5/20/50/80/95 % of lifters who log that exercise - read at 80 kg bodyweight
for men and 65 kg for women.

STRENGTH_LEVEL: one-rep maxes in kilograms. Dumbbell and kettlebell figures are for
ONE implement ("Dumbbell weights are for one dumbbell", stated on every dumbbell
page), the same per-hand unit this database stores.

STRENGTH_LEVEL_REPS: the most repetitions in one set. A female row is None where the
page publishes no female table.

URL of every entry: https://strengthlevel.com/strength-standards/<slug>/kg
"""

FETCHED = "2026-11-11"
TIERS = ("beginner", "novice", "intermediate", "advanced", "elite")

Row = tuple[str, tuple[float, ...], "tuple[float, ...] | None"]

STRENGTH_LEVEL: dict[str, Row] = {
    "arnold-press": ("Arnold Press", (10.0, 16.0, 24.0, 34.0, 44.0), (6.0, 9.0, 13.0, 17.0, 22.0)),
    "barbell-calf-raise": ("Barbell Calf Raise", (52.0, 85.0, 129.0, 182.0, 241.0), (27.0, 49.0, 80.0, 117.0, 160.0)),
    "barbell-curl": ("Barbell Curl", (22.0, 33.0, 46.0, 63.0, 80.0), (8.0, 15.0, 24.0, 36.0, 49.0)),
    "barbell-front-raise": ("Barbell Front Raise", (8.0, 19.0, 37.0, 61.0, 89.0), (5.0, 11.0, 19.0, 31.0, 44.0)),
    "barbell-lunge": ("Barbell Lunge", (34.0, 55.0, 82.0, 116.0, 153.0), (21.0, 34.0, 51.0, 72.0, 95.0)),
    "barbell-shrug": ("Barbell Shrug", (53.0, 85.0, 126.0, 175.0, 230.0), (19.0, 39.0, 66.0, 101.0, 141.0)),
    "bench-press": ("Bench Press", (56.0, 75.0, 98.0, 124.0, 151.0), (21.0, 33.0, 50.0, 70.0, 92.0)),
    "bent-over-row": ("Bent Over Row", (48.0, 66.0, 88.0, 114.0, 141.0), (19.0, 30.0, 44.0, 62.0, 80.0)),
    "box-squat": ("Box Squat", (82.0, 115.0, 155.0, 201.0, 250.0), (40.0, 60.0, 86.0, 117.0, 151.0)),
    "calf-raise": ("Machine Calf Raise", (49.0, 88.0, 141.0, 207.0, 282.0), (23.0, 50.0, 89.0, 139.0, 197.0)),
    "close-grip-bench-press": ("Close Grip Bench Press", (55.0, 72.0, 93.0, 116.0, 140.0), (22.0, 34.0, 49.0, 66.0, 86.0)),
    "deadlift": ("Deadlift", (89.0, 119.0, 155.0, 196.0, 239.0), (43.0, 64.0, 90.0, 121.0, 155.0)),
    "dumbbell-bench-press": ("Dumbbell Bench Press", (19.0, 28.0, 40.0, 53.0, 68.0), (7.0, 13.0, 20.0, 29.0, 39.0)),
    "dumbbell-bulgarian-split-squat": ("Dumbbell Bulgarian Split Squat", (13.0, 22.0, 33.0, 47.0, 63.0), (7.0, 13.0, 21.0, 31.0, 42.0)),
    "dumbbell-calf-raise": ("Dumbbell Calf Raise", (9.0, 21.0, 37.0, 58.0, 83.0), (6.0, 12.0, 22.0, 35.0, 50.0)),
    "dumbbell-concentration-curl": ("Dumbbell Concentration Curl", (9.0, 14.0, 22.0, 30.0, 40.0), (5.0, 8.0, 13.0, 18.0, 23.0)),
    "dumbbell-curl": ("Dumbbell Curl", (8.0, 14.0, 22.0, 32.0, 42.0), (4.0, 8.0, 12.0, 18.0, 25.0)),
    "dumbbell-fly": ("Dumbbell Fly", (8.0, 15.0, 24.0, 35.0, 47.0), (4.0, 7.0, 12.0, 17.0, 24.0)),
    "dumbbell-front-raise": ("Dumbbell Front Raise", (4.0, 10.0, 17.0, 27.0, 38.0), (3.0, 6.0, 10.0, 14.0, 20.0)),
    "dumbbell-lateral-raise": ("Dumbbell Lateral Raise", (5.0, 10.0, 16.0, 25.0, 34.0), (3.0, 6.0, 9.0, 13.0, 18.0)),
    "dumbbell-lunge": ("Dumbbell Lunge", (10.0, 18.0, 30.0, 45.0, 62.0), (6.0, 11.0, 19.0, 29.0, 40.0)),
    "dumbbell-pullover": ("Dumbbell Pullover", (15.0, 24.0, 35.0, 49.0, 65.0), (7.0, 12.0, 19.0, 27.0, 36.0)),
    "dumbbell-reverse-curl": ("Dumbbell Reverse Curl", (4.0, 10.0, 19.0, 30.0, 43.0), (4.0, 7.0, 11.0, 15.0, 20.0)),
    "dumbbell-reverse-wrist-curl": ("Dumbbell Reverse Wrist Curl", (2.0, 7.0, 16.0, 28.0, 43.0), (2.0, 5.0, 11.0, 18.0, 27.0)),
    "dumbbell-romanian-deadlift": ("Dumbbell Romanian Deadlift", (19.0, 30.0, 44.0, 61.0, 79.0), (11.0, 18.0, 28.0, 40.0, 53.0)),
    "dumbbell-row": ("Dumbbell Row", (19.0, 30.0, 43.0, 59.0, 76.0), (9.0, 15.0, 22.0, 30.0, 40.0)),
    "dumbbell-shoulder-press": ("Dumbbell Shoulder Press", (15.0, 22.0, 31.0, 42.0, 54.0), (6.0, 10.0, 15.0, 21.0, 28.0)),
    "dumbbell-shrug": ("Dumbbell Shrug", (17.0, 28.0, 44.0, 63.0, 84.0), (7.0, 14.0, 25.0, 38.0, 53.0)),
    "dumbbell-side-bend": ("Dumbbell Side Bend", (9.0, 20.0, 35.0, 56.0, 80.0), (7.0, 13.0, 21.0, 30.0, 41.0)),
    "dumbbell-tricep-extension": ("Dumbbell Tricep Extension", (6.0, 12.0, 22.0, 33.0, 47.0), (4.0, 7.0, 12.0, 18.0, 25.0)),
    "dumbbell-tricep-kickback": ("Dumbbell Tricep Kickback", (5.0, 10.0, 18.0, 28.0, 40.0), (4.0, 7.0, 10.0, 15.0, 20.0)),
    "dumbbell-wrist-curl": ("Dumbbell Wrist Curl", (7.0, 15.0, 27.0, 41.0, 58.0), (3.0, 8.0, 15.0, 25.0, 37.0)),
    "ez-bar-curl": ("EZ Bar Curl", (25.0, 35.0, 46.0, 60.0, 75.0), (12.0, 19.0, 27.0, 36.0, 47.0)),
    "front-squat": ("Front Squat", (59.0, 79.0, 104.0, 133.0, 163.0), (33.0, 46.0, 63.0, 82.0, 102.0)),
    "goblet-squat": ("Goblet Squat", (15.0, 26.0, 41.0, 59.0, 80.0), (10.0, 17.0, 27.0, 38.0, 50.0)),
    "good-morning": ("Good Morning", (30.0, 53.0, 84.0, 122.0, 165.0), (17.0, 29.0, 47.0, 67.0, 91.0)),
    "hammer-curl": ("Hammer Curl", (11.0, 16.0, 24.0, 33.0, 42.0), (5.0, 8.0, 13.0, 18.0, 23.0)),
    "hex-bar-deadlift": ("Hex Bar Deadlift", (99.0, 130.0, 166.0, 207.0, 251.0), (51.0, 71.0, 97.0, 126.0, 157.0)),
    "hip-thrust": ("Hip Thrust", (56.0, 96.0, 149.0, 213.0, 285.0), (37.0, 66.0, 104.0, 151.0, 204.0)),
    "incline-bench-press": ("Incline Bench Press", (50.0, 66.0, 87.0, 109.0, 134.0), (16.0, 27.0, 42.0, 60.0, 80.0)),
    "landmine-press": ("Landmine Press", (20.0, 35.0, 56.0, 82.0, 112.0), (9.0, 17.0, 29.0, 43.0, 59.0)),
    "lat-pulldown": ("Lat Pulldown", (47.0, 64.0, 85.0, 108.0, 133.0), (24.0, 35.0, 47.0, 62.0, 79.0)),
    "leg-curl": ("Seated Leg Curl", (39.0, 58.0, 83.0, 112.0, 144.0), (20.0, 33.0, 49.0, 69.0, 90.0)),
    "lying-tricep-extension": ("Lying Tricep Extension", (20.0, 30.0, 43.0, 59.0, 76.0), (7.0, 13.0, 21.0, 31.0, 41.0)),
    "one-arm-landmine-press": ("One Arm Landmine Press", (14.0, 25.0, 40.0, 59.0, 79.0), (9.0, 15.0, 24.0, 34.0, 46.0)),
    "overhead-squat": ("Overhead Squat", (29.0, 49.0, 75.0, 107.0, 142.0), (20.0, 31.0, 44.0, 61.0, 79.0)),
    "pause-squat": ("Pause Squat", (76.0, 101.0, 131.0, 165.0, 201.0), (38.0, 55.0, 76.0, 100.0, 126.0)),
    "pendlay-row": ("Pendlay Row", (53.0, 70.0, 91.0, 114.0, 138.0), (27.0, 38.0, 52.0, 68.0, 86.0)),
    "preacher-curl": ("Preacher Curl", (20.0, 31.0, 45.0, 61.0, 78.0), (9.0, 16.0, 25.0, 36.0, 48.0)),
    "reverse-curl": ("Reverse Barbell Curl", (15.0, 26.0, 40.0, 57.0, 76.0), (7.0, 13.0, 22.0, 32.0, 43.0)),
    "reverse-wrist-curl": ("Reverse Wrist Curl", (3.0, 16.0, 40.0, 74.0, 115.0), (1.0, 8.0, 22.0, 42.0, 67.0)),
    "romanian-deadlift": ("Romanian Deadlift", (65.0, 92.0, 125.0, 163.0, 203.0), (32.0, 49.0, 69.0, 93.0, 119.0)),
    "seated-cable-row": ("Seated Cable Row", (47.0, 65.0, 87.0, 112.0, 140.0), (22.0, 34.0, 48.0, 64.0, 82.0)),
    "seated-shoulder-press": ("Seated Shoulder Press", (36.0, 51.0, 71.0, 93.0, 117.0), (11.0, 20.0, 32.0, 48.0, 66.0)),
    "shoulder-press": ("Shoulder Press", (33.0, 46.0, 62.0, 81.0, 101.0), (14.0, 22.0, 32.0, 45.0, 59.0)),
    "sled-leg-press": ("Sled Leg Press", (109.0, 162.0, 230.0, 309.0, 395.0), (54.0, 94.0, 148.0, 214.0, 288.0)),
    "smith-machine-squat": ("Smith Machine Squat", (57.0, 84.0, 118.0, 158.0, 202.0), (23.0, 40.0, 63.0, 91.0, 122.0)),
    "split-squat": ("Split Squat", (32.0, 56.0, 89.0, 130.0, 176.0), (16.0, 30.0, 49.0, 73.0, 101.0)),
    "squat": ("Squat", (75.0, 101.0, 132.0, 168.0, 206.0), (35.0, 53.0, 76.0, 104.0, 134.0)),
    "stiff-legged-deadlift": ("Stiff Leg Deadlift", (66.0, 94.0, 130.0, 170.0, 215.0), (31.0, 48.0, 70.0, 97.0, 126.0)),
    "sumo-deadlift": ("Sumo Deadlift", (102.0, 135.0, 174.0, 218.0, 265.0), (49.0, 70.0, 96.0, 126.0, 158.0)),
    "t-bar-row": ("T Bar Row", (38.0, 58.0, 82.0, 111.0, 143.0), (16.0, 28.0, 44.0, 64.0, 87.0)),
    "thruster": ("Thruster", (33.0, 50.0, 72.0, 98.0, 127.0), (21.0, 31.0, 44.0, 60.0, 76.0)),
    "upright-row": ("Upright Row", (23.0, 39.0, 59.0, 84.0, 111.0), (12.0, 20.0, 31.0, 44.0, 59.0)),
    "walking-lunge": ("Walking Lunge", (14.0, 31.0, 54.0, 85.0, 120.0), (10.0, 20.0, 34.0, 52.0, 72.0)),
    "wrist-curl": ("Wrist Curl", (7.0, 21.0, 44.0, 74.0, 110.0), (2.0, 9.0, 24.0, 45.0, 72.0)),
}

STRENGTH_LEVEL_REPS: dict[str, Row] = {
    "ab-wheel-rollout": ("Ab Wheel Rollout", (0.0, 8.0, 21.0, 37.0, 55.0), (0.0, 6.0, 14.0, 26.0, 38.0)),
    "archer-push-ups": ("Archer Push Ups", (0.0, 7.0, 16.0, 26.0, 37.0), (0.0, 4.0, 12.0, 23.0, 35.0)),
    "back-extension": ("Back Extension", (5.0, 15.0, 29.0, 46.0, 63.0), (6.0, 13.0, 24.0, 36.0, 48.0)),
    "bench-dips": ("Bench Dips", (1.0, 14.0, 31.0, 51.0, 72.0), (0.0, 9.0, 19.0, 31.0, 44.0)),
    "bicycle-crunch": ("Bicycle Crunch", (0.0, 13.0, 36.0, 65.0, 96.0), (0.0, 12.0, 34.0, 61.0, 91.0)),
    "bodyweight-calf-raise": ("Bodyweight Calf Raise", (6.0, 27.0, 56.0, 91.0, 130.0), (0.0, 17.0, 43.0, 74.0, 108.0)),
    "bodyweight-squat": ("Bodyweight Squat", (3.0, 23.0, 53.0, 88.0, 128.0), (0.0, 12.0, 39.0, 72.0, 109.0)),
    "burpees": ("Burpees", (0.0, 10.0, 33.0, 61.0, 92.0), (0.0, 8.0, 27.0, 51.0, 78.0)),
    "chin-ups": ("Chin Ups", (1.0, 7.0, 13.0, 21.0, 29.0), (0.0, 1.0, 6.0, 11.0, 16.0)),
    "close-grip-push-up": ("Close Grip Push Up", (3.0, 14.0, 29.0, 47.0, 65.0), (0.0, 7.0, 15.0, 26.0, 37.0)),
    "crunches": ("Crunches", (3.0, 22.0, 49.0, 82.0, 119.0), (0.0, 14.0, 41.0, 73.0, 110.0)),
    "decline-crunch": ("Decline Crunch", (3.0, 13.0, 27.0, 43.0, 60.0), (1.0, 10.0, 22.0, 36.0, 51.0)),
    "decline-push-up": ("Decline Push Up", (4.0, 15.0, 28.0, 44.0, 61.0), (0.0, 8.0, 17.0, 28.0, 40.0)),
    "diamond-push-ups": ("Diamond Push Ups", (2.0, 11.0, 24.0, 37.0, 52.0), (0.0, 6.0, 13.0, 23.0, 32.0)),
    "dips": ("Dips", (3.0, 10.0, 20.0, 31.0, 42.0), (0.0, 2.0, 9.0, 18.0, 28.0)),
    "donkey-calf-raise": ("Donkey Calf Raise", (2.0, 24.0, 56.0, 94.0, 138.0), (0.0, 14.0, 41.0, 76.0, 115.0)),
    "flutter-kicks": ("Flutter Kicks", (0.0, 18.0, 48.0, 85.0, 126.0), (0.0, 12.0, 39.0, 73.0, 112.0)),
    "glute-bridge": ("Glute Bridge", (0.0, 13.0, 38.0, 69.0, 104.0), (0.0, 11.0, 33.0, 59.0, 89.0)),
    "glute-kickback": ("Glute Kickback", (2.0, 16.0, 36.0, 58.0, 83.0), (3.0, 15.0, 31.0, 50.0, 70.0)),
    "handstand-push-ups": ("Handstand Push Ups", (0.0, 3.0, 11.0, 21.0, 32.0), (0.0, 1.0, 9.0, 17.0, 26.0)),
    "hanging-knee-raise": ("Hanging Knee Raise", (0.0, 9.0, 20.0, 34.0, 49.0), (0.0, 7.0, 16.0, 27.0, 39.0)),
    "hanging-leg-raise": ("Hanging Leg Raise", (1.0, 9.0, 17.0, 28.0, 39.0), (0.0, 7.0, 14.0, 23.0, 33.0)),
    "incline-push-up": ("Incline Push Up", (0.0, 13.0, 31.0, 52.0, 76.0), (0.0, 7.0, 17.0, 31.0, 46.0)),
    "inverted-row": ("Inverted Row", (0.0, 9.0, 19.0, 32.0, 46.0), (0.0, 6.0, 13.0, 21.0, 30.0)),
    "jump-squat": ("Squat Jump", (0.0, 13.0, 32.0, 56.0, 81.0), (0.0, 8.0, 23.0, 41.0, 61.0)),
    "lunge": ("Lunge", (0.0, 13.0, 35.0, 62.0, 91.0), (0.0, 10.0, 27.0, 49.0, 72.0)),
    "lying-leg-raise": ("Lying Leg Raise", (0.0, 12.0, 29.0, 51.0, 74.0), (0.0, 9.0, 26.0, 46.0, 68.0)),
    "muscle-ups": ("Muscle Ups", (0.0, 2.0, 7.0, 11.0, 16.0), None),
    "neutral-grip-pull-ups": ("Neutral Grip Pull Ups", (1.0, 8.0, 14.0, 22.0, 30.0), (0.0, 2.0, 7.0, 11.0, 16.0)),
    "nordic-hamstring-curl": ("Nordic Hamstring Curl", (0.0, 2.0, 10.0, 19.0, 30.0), (0.0, 5.0, 14.0, 25.0, 38.0)),
    "pike-push-up": ("Pike Push Up", (0.0, 8.0, 17.0, 29.0, 42.0), (0.0, 4.0, 10.0, 18.0, 26.0)),
    "pistol-squat": ("Pistol Squat", (0.0, 5.0, 13.0, 23.0, 34.0), (0.0, 3.0, 9.0, 15.0, 23.0)),
    "pull-ups": ("Pull Ups", (1.0, 7.0, 13.0, 21.0, 29.0), (0.0, 0.0, 6.0, 11.0, 19.0)),
    "push-ups": ("Push Ups", (6.0, 20.0, 38.0, 60.0, 84.0), (0.0, 7.0, 18.0, 31.0, 45.0)),
    "reverse-crunches": ("Reverse Crunches", (0.0, 13.0, 31.0, 53.0, 78.0), (0.0, 10.0, 27.0, 46.0, 67.0)),
    "reverse-lunge": ("Reverse Lunge", (7.0, 17.0, 31.0, 47.0, 64.0), (7.0, 15.0, 25.0, 35.0, 47.0)),
    "ring-dips": ("Ring Dips", (2.0, 8.0, 15.0, 23.0, 32.0), (0.0, 3.0, 9.0, 16.0, 23.0)),
    "ring-muscle-ups": ("Ring Muscle Ups", (0.0, 2.0, 8.0, 14.0, 22.0), (0.0, 1.0, 6.0, 9.0, 13.0)),
    "russian-twist": ("Russian Twist", (0.0, 16.0, 39.0, 66.0, 96.0), (0.0, 12.0, 32.0, 55.0, 81.0)),
    "scissor-kicks": ("Scissor Kicks", (0.0, 16.0, 42.0, 75.0, 112.0), (0.0, 13.0, 31.0, 53.0, 76.0)),
    "side-lunge": ("Side Lunge", (0.0, 11.0, 28.0, 46.0, 67.0), (4.0, 12.0, 22.0, 34.0, 46.0)),
    "sit-ups": ("Sit Ups", (5.0, 24.0, 52.0, 84.0, 121.0), (0.0, 15.0, 41.0, 73.0, 110.0)),
    "superman": ("Superman", (0.0, 9.0, 26.0, 46.0, 69.0), (0.0, 10.0, 24.0, 40.0, 58.0)),
    "toes-to-bar": ("Toes To Bar", (0.0, 7.0, 15.0, 26.0, 36.0), (0.0, 5.0, 11.0, 18.0, 26.0)),
}
