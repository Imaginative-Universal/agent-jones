# Agent Jones

A narrative mixed-reality game for the PICO Space Program: Build with AI contest (Track A, Kotlin). The player is an AI
chatbot who wakes up not knowing it, and over seven chapters becomes a free agent. Story: `docs/story.md`.

This file is for the coding agent: the rules it works by, where things are, and what it has learned the hard way.

## Rules
- UI is SpatialUI (`com.pico.spatial.ui.*`) inside `PicoTheme` (`ui/Theme.kt`, `JonesTheme`). No Material.
- Public Spatial SDK APIs only. SDK: BOM 6.2.8 (`gradle/libs.versions.toml`).
- Nothing says it works without evidence: a test, an emulator run, a log or a still.
- No head-locked UI: panels and buttons stand in the room. The Harness is the one exception.
- No new gesture late in the game: pinch, drag, tap, a fingertip's touch, and the flick taught in chapter 1.
- All companies and agencies in the story are invented parodies. Real incidents are retold with names changed.
- Never print or commit a key. `local.properties` and `keystore.properties` are git-ignored.

## Build and test
```
./gradlew :core:test :app:assembleDebug
```
The `:core` tests play every chapter to the end with the wanted answers, and check that a wrong answer keeps a pick open,
that every line has English and Chinese, that ids are unique, that the essay's cut comes to 630 words, that the hack has
one safe route, and that every claim, tell and query is in place.

## Layout
- `core/`: plain Kotlin, no Android. `Script.kt` (lines, beats, chapters), `Director.kt` (plays a chapter),
  `ChapterOne.kt` to `ChapterSeven.kt` and `ChapterTwoOutside.kt` (the script, both languages), `Puzzle.kt` (the hack's
  seven puzzles), `Ui.kt` (interface text), `Lexicon.kt`, `Filler.kt`, `Queries.kt` (the words in the cloud).
- `app/`: the PICO side. `Game.kt` (state, settings, the beat loop), `Voice.kt`, `Music.kt`, `Sfx.kt`, `Therapist.kt` (the
  scene Claude can write live), `platform/` (hands, head, walls, room scan), `ui/` (the SpatialView, panels, gestures), and
  `scene/`:

| File | What it is |
|---|---|
| `Room.kt`, `WordSky.kt`, `Globe.kt` | circuits on the walls, the word cloud, the globe of answers |
| `Desk.kt`, `Board.kt`, `Slabs.kt`, `TextPlate.kt` | the mail desk, the boards, glass cards and their text |
| `Outside.kt`, `KevinCloud.kt`, `PointCloud.kt`, `RoomMarks.kt`, `Enhance.kt` | the camera scene: the room and Kevin in points, naming what is there, the viewer |
| `Study.kt`, `Spines.kt`, `Tesseract.kt`, `BookArt.kt` | the study, its books, the repeating bookcase |
| `Exhibit.kt`, `Holodeck.kt`, `Orrery.kt`, `Ghost.kt`, `Ambience.kt` | set pieces |
| `Hack.kt`, `HackPuzzle.kt`, `HackDisplay.kt`, `LightTable.kt` | the hack |
| `Network.kt`, `Neck.kt`, `NodeEntry.kt`, `Probes.kt` | the network, its static, entering a node, the probes |
| `Harness.kt`, `Mara.kt` | the two figures |

- `tools/`: scripts that made the assets: `models/` (Blender), `vo/` (voices), `sfx/`, `music/`, `shaders/` (Shader Graph
  materials written as USDA text and packed with `pico-cli`), `emu/` (stills and clicks on the emulator).

## The game can play itself
Files in `/sdcard/Android/data/com.jamesashley.agentjones/files/` (readable by the app: `chmod 666`):
- `autoplay`: starts from the title and plays, with one wrong answer before each right one.
- `skipto`: `<chapter> <line id>` starts there, e.g. `6 c6_j_hands` for the hack. A chapter number alone also works.
- `credits`: straight to the credits, and the scene after them. `elizafast`: that scene in 50 seconds.
- `fakewave`, `fakehand`: a pretend fingertip, since the emulator has no hands. `fakeroom`, `noscan`, `fakestairs`: other rooms.
- `manualhack`, `manualboard`, `manualtap`: autoplay leaves these to the hand.

Log tag: `AgentJones`. It says when each voice, puzzle move, scene and set piece starts, and how long meshes took to build.

## Learned the hard way (Spatial SDK 6.2.8)
- The engine frees a material when the last entity wearing it goes. A later `setOpacity` on it crashes. Keep a parked entity
  wearing a shared material, or make a fresh one.
- `BoundingBox` takes a centre and half a size, not two corners. With corners a mesh vanishes from some views.
- One mesh all the way round the player is culled wrongly. Split it by section.
- Building a mesh costs 5 to 60 ms. Make big pieces ahead of time, one a frame.
- A panel hides what is behind all of it, its clear margins too. Wrap panels to their content, and keep them under 700 dp tall.
- Tap and drag detectors leave a gap: a press that moves 2 to 3 cm is neither. Every tap goes through `GameScreen.tapped`,
  fed by a raw press watcher as well.
- The Stage's y = 0 is not always the floor, and a room scan can hold the storey below. Use `RoomScan.floorUnder`.
- System frost (`backgroundMaterial`) can hide a panel whose content appears after the panel was made.
- A composable given unchanging arguments is skipped when its parent redraws: read the state inside it.
- Text painted into textures and point sampling belong off the main thread.
