---
name: setup
description: Get Bonch Hub running from a fresh clone. Use when the user wants to run, launch or try the project, or when a build fails because of the computer.
---

1. Run `bash Scripts/setup.sh`. Allow at least 20 minutes for the first build, or run it in the background.
2. Pass each `TODO` line to the user in plain words and in their language. Do not run `sudo` and do not accept SDK licences for them.
3. Run the script again after the user has fixed something. Repeating it is safe.
4. If the build itself fails, read the first `e:` or `What went wrong` line. Do not change the code or the build scripts just to get past a problem with the computer.
5. Open `build/screenshots/schedule-light.png`, check that the timetable is there and show it to the user.

On Windows without a Unix shell, open the folder in Android Studio and press Run.
