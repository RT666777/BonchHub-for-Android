---
name: install-on-phone
description: Build Bonch Hub with demo data and install it on the user's Android phone.
---

1. Ask the user to turn on USB debugging: Settings, About phone, tap Build number seven times, then Developer options, USB debugging. On Xiaomi phones also "Install via USB".
2. Ask them to connect the phone by cable and allow debugging on its screen.
3. Run `bash Scripts/install.sh`. With several devices set `DEVICE` to a serial from `adb devices`.
4. The app is called Bonch Hub and opens with demo data. It can live next to the official app, because its id is different.

If the phone reports a signature mismatch, an older copy was built on another computer. Removing it deletes its data, so ask the user first.

Real accounts need a server key, see `Documentation/Configuration.md`.
