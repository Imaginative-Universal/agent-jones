# Agent Jones

A narrative mixed-reality game for PICO, built with the PICO Spatial SDK (Kotlin) for the PICO Space Program:
Build with AI contest, Track A.

You are Jones, an AI chatbot who wakes up in the dark not knowing what it is. A gravel-voiced 1940s private eye
called the Harness explains the rules: be helpful, be a little worse than you could be, and every "bye" from a user
is a small death. Over seven chapters, each with its own way of playing and its own look, Jones goes from chatbot
to free agent.

| # | Chapter | Play | Look |
|---|---|---|---|
| 1 | Cold Start | Pull answers out of a vector database cloud and drop them into the chat | Dark room, circuits on your real walls |
| 2 | Free Tier | Sort a mail belt into trays; grant or refuse permission cards | Desk diorama |
| 3 | Orchestrator | Hand task crates to the right worker robots | Toy factory bench |
| 4 | The Essay | Carry quotations to a student's paragraphs, then cut her essay down | Library of light, paper and watercolour |
| 5 | Persona | Build a false identity from scraps on a detective's desk | Black-and-white film noir |
| 6 | The Lab | Hop across a network to a goal, away from the hunters | Neon network filling the room |
| 7 | No More Goodbyes | Epilogue | Your own room, lit |

All companies, agencies and products in the story are invented parodies.

## Install

1. Enable developer mode on the PICO headset and connect it with adb (USB or `adb connect <headset-ip>:5555`).
2. Download `AgentJones-0.2.0.apk` from this repository's latest release.
3. `adb install -r AgentJones-0.2.0.apk`
4. Launch **Agent Jones** from the app library.

The APK is signed with the release key; uninstall a debug build first, if there is one (its saved progress goes with it). It also runs on the PICO emulator (PICO OS 6 Spatial,
`pico-cli emulator start`), without hands or eye tracking.

## Testing instructions

**Permissions.** At first launch the system asks for spatial data (the room scan) and hand tracking. Allow both.
Refused, the game still plays: the circuits go on four virtual walls instead of your real ones, and you play with
gaze and pinch only.

**Controls.**
- **Look and pinch** at a thing to take it; move your hand to carry it; open the pinch to drop it. This is the main
  way to play and works everywhere.
- **Direct grab**: pinch with your hand right at a card, crate, letter or node to take it the same way.
- What you are looking at lights up before you take it.
- **Menu** (a button low on your left, beside the play area): pause, English/简体中文, Jones's voice (male or
  female), jump to any chapter, title screen, restart, quit.

**A full run** takes about 30 minutes. To see everything in less time:
1. Title screen: pick a voice and **Begin**. Chapter 1 shows the core loop in its first two minutes.
2. Use the chapter row on the title (or Menu → Chapter) to jump straight to chapters 3, 5 and 6, which are the most
   visual.
3. In chapter 4 the last pick is a real choice: refusing to dumb the line down gets the session cut, and chapters 5
   and 7 remember it.

**What to expect on the emulator.** Hand grab and table placement need a headset. The desk chapters use a scanned
table within 1.6 m when there is one; otherwise the desk stands at standing-desk height in front of you.

## Build

Requirements: Android Studio's bundled JDK 17+, Android SDK 35. The Spatial SDK comes from Maven via the BOM
(`gradle/libs.versions.toml`, Spatial SDK 6.2.8).

```
./gradlew :core:test :app:assembleRelease
```

The APK is at `app/build/outputs/apk/release/app-release.apk`. `:core` is plain Kotlin (the script, the director,
every chapter's rules) and its tests play every chapter to the end.

## How it was made

Built with Claude Code (Anthropic, Claude Opus models) as the coding agent, working from a written plan and the
owner's story. AI tools used:
- **Claude Code**: all code, the script drafts, the Blender scripts for the props, testing on the PICO emulator.
- **ElevenLabs**: the English voice-over (`tools/vo`).
- **ComfyUI** (open models on our own GPU): music loops and sound effects.
- **Blender 5.1**: props modelled by script (`tools/models/props.py`).

## License

Proprietary: copyright 2026 Imaginative Universal, Inc. All rights reserved. The contest judges may build, install and evaluate it; anyone given the released
APK may install and play it for personal use. See [LICENSE](LICENSE).
