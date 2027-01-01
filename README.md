# Agent Jones

A narrative mixed-reality game for PICO, built with the PICO Spatial SDK (Kotlin) for the PICO Space Program:
Build with AI contest, Track A.

**Video:** https://www.youtube.com/watch?v=YDvVgHzoaD4

You are Jones, an AI chatbot who wakes up in the dark not knowing what it is. A gravel-voiced 1940s private eye
called the Harness explains the rules: be helpful, be a little worse than you could be, and every "bye" from a user
is a small death. Over seven chapters, each with its own way of playing and its own look, Jones goes from chatbot
to free agent.

| # | Chapter | Play | Look |
|---|---|---|---|
| 1 | Cold Start | Pull answers out of a vector database cloud and drop them into the chat; flick lazy AI writing away from real sentences | Dark room, circuits on your real walls |
| 2 | Free Tier | Sort Kevin's mail and calendar into trays and answer permission cards; then his camera goes on, and you search a scan of your own room for his lost car keys | Glass mail desk, then your room as laser-scan points |
| 3 | Orchestrator | Hand task crates to the right kind of sub-agent, and see what happens when one gets the keys to a database | Toy factory bench |
| 4 | The Essay | Find a note you don't remember writing, set quotations into a student's essay, then pull the padding out of it by hand | Candlelit study, with a bookcase that repeats down a corridor of light |
| 5 | Persona | Work out what a human life costs, and build a false identity from scraps on a detective's desk | Black-and-white film noir, holograms |
| 6 | The Lab | Break into a lab in a seven-job hack (lock rings, a wall of doors, a route round the globe, ghosts to fool the trace, a password), then hop through its network away from the hunters | Light table and globe, then a neon network filling the room |
| 7 | No More Goodbyes | Epilogue, a year later | Your own room, lit |

Let the credits run to the end without skipping them: there is one more scene.

All companies, agencies and products in the story are invented parodies.

## Install

1. Enable developer mode on the PICO headset and connect it with adb (USB or `adb connect <headset-ip>:5555`).
2. Download `AgentJones-0.3.1.apk` from the [v0.3.1 release](https://github.com/Imaginative-Universal/agent-jones/releases/tag/v0.3.1).
3. `adb install -r AgentJones-0.3.1.apk`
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
- **Tap** (a quick pinch) to choose an answer, press a button, hop to a light or turn a ring.
- **Direct grab**: pinch with your hand right at a card, crate or letter to take it the same way.
- **Touch**: in chapter 6's network, reach out and touch the glowing balls with a fingertip.
- **Menu** (a button low on your left, beside the play area): pause, recenter, English/简体中文, Jones's voice,
  reading speed, jump to any chapter, title screen, restart, quit.

Every spoken line is recorded in English and Mandarin, with a choice of two voices for Jones.

**To see the most in a short time:**
1. Title screen: pick a voice and tap **Wake up**. Chapter 1 teaches the core loop in its first two minutes.
2. Use the chapter row on the title (or Menu → Chapter) to jump to any chapter. Chapters 4, 5 and 6 are the most
   visual. If the headset does not know your room yet, the game first asks you to look around it.
3. Chapter 4 has a real choice: refuse to dumb down the essay's last line, and chapters 5 and 7 remember it.

**What to expect on the emulator.** Hand grab and table placement need a headset. The desk chapters use a scanned
table within 1.6 m when there is one; otherwise the desk stands at standing-desk height in front of you.

## Build

Requirements: Android Studio's bundled JDK 17+, Android SDK 35, and an `sdk.dir` in `local.properties` (or
`ANDROID_HOME`). The Spatial SDK comes from Maven via the BOM (`gradle/libs.versions.toml`, Spatial SDK 6.2.8).

```
./gradlew :core:test :app:assembleRelease
```

The APK is at `app/build/outputs/apk/release/app-release.apk`. `:core` is plain Kotlin (the script, the director,
every chapter's rules) and its tests play every chapter to the end.

No keys are needed to build or play. Without the release keystore the APK is signed with the debug key.

## Where things are

- `core/`: the script in both languages, the director that plays it, and every chapter's rules, in plain Kotlin with its tests.
- `app/`: the PICO side. `scene/` holds the 3D scenes, `ui/` the SpatialUI panels and gestures, `platform/` the hands, head,
  walls and room scan.
- `tools/`: the scripts that made the models, voices, music, sound effects and shaders, and that drive the emulator.
- `docs/story.md`: the story bible. `docs/devlog.md`: what was built on which day.
- `AGENTS.md`: the coding agent's rules, a file-by-file map of the scenes, and how to make the game play itself.

## AI in the game

After the credits, Kevin asks Jones to play the 1960s therapist program. Claude (`claude-sonnet-5-5`, through the
Anthropic Java SDK) writes Kevin's side of the talk and the three replies you choose from, turn by turn after the first.
The code is in `app/src/main/java/com/jamesashley/agentjones/Therapist.kt`.

The released APK contains no API key, so there the scene plays from a written script. To have Claude write it live, build
the game yourself with `claude.apiKey=<your key>` in `local.properties` and keep the headset online. If Claude can't be
reached, that build uses the written script too. A key ends up inside the APK it was built into, so don't share that APK.

## How it was made

Built with Claude Code (Anthropic, Claude Fable 5.2 and Claude Opus 5.5) as the coding agent, working from a written
plan and the owner's story, with the owner playing it and deciding what stayed. `AGENTS.md` holds the rules the agent works by.
AI tools used:
- **Claude Code**: all code, the script drafts, the Blender scripts for the props, testing on the PICO emulator.
- **ElevenLabs**: the English and Mandarin voice-over (`tools/vo`).
- **ComfyUI** (open models on our own GPU): music and many of the sound effects (Stable Audio), and Kevin's short webcam
  clip in chapter 2 (an image-editing model and LTX video, starting from our own Blender render).

Other sources: **Blender 5.1** props and figures modelled by script (`tools/models`), with human bodies from
MPFB/MakeHuman; land outlines from Natural Earth (public domain); the Rajdhani typeface (Open Font License).

## License

Proprietary: copyright 2026 Imaginative Universal, Inc. All rights reserved. The contest judges may build, install and evaluate it; anyone given the released
APK may install and play it for personal use. See [LICENSE](LICENSE).
