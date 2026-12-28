# AB3D2 Full Java — the conversion, not the translation

*[Version française](README_fr.md)*

The third reading of *Alien Breed 3D II: The Killing Grounds* (Team17, Amiga, 1996), after the
faithful port and the 3D remake. This one converts the original assembly into **real Java**:
classes, named fields, collections. No flat memory, no registers.

**The game is complete.** The menu, the sixteen levels in sequence, the saves, the rendering and
the sound — fifty frames per second. It builds into a portable Windows application and an
**Android APK**.

![Level O, open to the sky](docs/img/full-niveau-o.png)

*Level O. Sky, floor shading, pickups, weapon in hand, status panel — all of it
is painted by this repository, pixel by pixel, in plain Java.*

---

## Quick start

### Windows

Download `AlienBreed3D2-TKG-Full-<version>-windows.zip` from the
[Releases](https://github.com/guillaumemonet/ab3d2-tkg-full-java/releases/latest), unzip it and run
**`AlienBreed3D2-TKG.exe`**. Java is included, there is nothing to install.

### Android

Download `AlienBreed3D2-TKG-Full-<version>-android.apk` from the
[Releases](https://github.com/guillaumemonet/ab3d2-tkg-full-java/releases/latest) and open it on the phone
(Android 8 or later; allow installation from that source). The game is played in landscape on a
touch pad dressed as an Amiga 1200 around the picture: D-pad on the left (a switch at the top left
turns it into a floating stick) with STEP L and JUMP under it, FIRE, USE, RUN and WEAPON on the
right with STEP R and ESC under them, OPTIONS at the top right. OPTIONS opens the settings over the
game, which waits: the pad's theme (Amiga 1200, Workbench 1.3, CD32, Copper neon, see-through
buttons over a full screen picture), its size and opacity, the rendering. Back closes them. A
gamepad or a keyboard work too; the touch pad hides while a gamepad is used.

### From source (PC)

Requirement: **Java 21** (JDK); the Gradle wrapper is provided. The shared library
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) is built with the game and must sit two folders up, as in the studio's
working folder:

```bash
git clone https://github.com/guillaumemonet/amiga-port-kit.git ports/amiga-port-kit
git clone https://github.com/guillaumemonet/ab3d2-tkg-full-java.git ports/ab3d2-tkg-java/ab3d2-tkg-full-java
cd ports/ab3d2-tkg-java/ab3d2-tkg-full-java
./gradlew run          # Windows: gradlew.bat run
```

### The disks

On launch, the Eloane Studio logo is shown while the disks are looked for (common start-up screen
of [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit)). If they are missing, a screen offers to:

- **Import files…**: pick your disk images, or drop them on the window. They
  are copied to `~/.amiga-ports/ab3d2-tkg/adf`, shared by the three AB3D2 projects;
- **Open folder**, **Retry**, **Quit**.

The disks are recognised by their content (the SHA-256 of the original disks, see `config_adf.json`),
whatever their names. Disks 2, 3 and 5 are needed; the game reads them **directly**, mounted in
memory, without extracting anything.

---

## The three readings

| repository | what it is |
| --- | --- |
| [**ab3d2-tkg-java**](https://github.com/guillaumemonet/ab3d2-tkg-java) | the **literal port**: the assembly translated instruction by instruction, flat 68000 RAM, simulated registers. It is the **oracle**. |
| [**ab3d2-tkg-rebirth**](https://github.com/guillaumemonet/ab3d2-tkg-rebirth) | the full 3D **remake** on jMonkeyEngine, which allows itself to diverge. It also hosts the extractors that produce the reference corpus. |
| **ab3d2-tkg-full-java** *(here)* | the **object conversion**: the original mechanics, exactly, but written the way one would write them today. |

The port reads like assembly written in Java, and every field in it is a number. The remake
goes to the other extreme. Here, the middle way: a sector is an object with a floor, a ceiling
and edges, not an offset into a block of bytes.

When a rule is in doubt, it is settled against the port — and if need be against the
original assembly.

---

## The rules

1. **No flat memory.** No `Mem`, no global addresses. Each original file is
   read by a local byte reader and becomes objects.
2. **No register emulation.** No instruction loop, no flags.
3. **Pure Java arithmetic.** Where a trajectory depends on the original's 16-bit rounding, the
   code says so with an ordinary Java `short` or a named fixed-point function (`Fixed`), nothing else.
4. **Names, not numbers.** `zone.floor()`, not `Mem.l(z + 2)`.
5. **Immutable for the level, mutable for the game state.** The file says what is placed and where,
   once and for all; what changes lives elsewhere.
6. **One dependency**: [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit), for the
   display, the sound, the inputs and the disks. Gson is only used by the validation tools.

---

## In pictures

![The menu](docs/img/full-menu.png)

*The menu, and its fire. It is not a cellular automaton but **three Amiga blitter blits
per frame**, `D = A_décalé | (B & C)`, where `A` is a plane of the **font**: that is why
the text burns. Checked plane by plane against the port.*

![A monster, and it bites](docs/img/full-monstre.png)

*The monsters are not extras: this one walked up to the player and hit him —
energy dropped to 185. The AI, the trajectories and the damage are those of 1996, checked
frame by frame against the port.*

![A room in level E](docs/img/full-salle.png)
![An organic corridor](docs/img/full-organique.png)

*Level E: sub-tiled walls, shaded floor, two ammo crates. Then level I, where
the texture covers the whole wall in a single piece.*

![Acid](docs/img/full-acide.png)
![A tunnel](docs/img/full-tunnel.png)

*Animated water and its loops; and a tunnel in level B, two monsters at the far end.*

![The dematerialisation](docs/img/full-teleport.png)

*The level exit. The effect computes nothing: it **looks at the image askew**, through a
table of offsets. Eight steps, from almost sharp to unreadable.*

---

## Where things stand

| piece | status |
| --- | --- |
| reading the 16 levels | **done** — 0 mismatches |
| link database (`test.lnk`) | **done** — 0 mismatches |
| simulation: player, AI, shots, objects, doors, lifts | **done** |
| software rasteriser: walls, floors, sky, water, sprites, models | **done** |
| lighting: sectors, dynamic lamps, shading | **done** |
| status panel, weapon in hand, messages | **done** |
| audio: Paula engine, sound effects, music | **done** |
| playable game loop | **done** — `./gradlew game` |
| menu, fire, font, submenus | **done** — 0 mismatches |
| sequence of the sixteen levels | **done** |
| saves and settings | **done** |
| portable Windows release | **done** — `./gradlew packageApp` |
| Android release (APK) | **done** — `./gradlew -p android assembleRelease` |
| 1996 intro: its images and its music | **done** — 0 mismatches |
| story text before a level | **done** |
| map of the level | **done** |
| two-player mode | to do |

About **37,200 lines** of Java, split as follows:

| package | files | lines | what it does |
| --- | ---: | ---: | --- |
| `level` | 11 | 1,848 | read a level: sectors, edges, textures, palettes, models |
| `defs` | 2 | 616 | the link database: weapons, monsters, objects |
| `sim` | 36 | 9,643 | the simulation: player, AI, shots, collisions, doors, the game session |
| `render` | 39 | 9,324 | the complete software rasteriser |
| `sound` | 7 | 1,574 | the Paula audio engine, the music player, the mixer |
| `menu` | 9 | 1,413 | the menu: the fire, the font, the pages, the saves |
| `boot` | 3 | 296 | the disks: mounted in memory from the `.adf` images (`AdfVolume`, with the kit) |
| `intro` | 8 | 862 | the 1996 intro: the relief, the flare, the logos |
| `view` | 17 | 3,298 | the loop on the kit's display, the window, the screenshot |
| `android` | 1 | 237 | the kit's game screen |
| root | 39 | 8,134 | the file readers, the fixed-point arithmetic, and the checkers |

---

## Playing

```bash
./gradlew game                   # the menu, then the game
./gradlew game -Plevel=c         # straight into a level, skipping the menu
./gradlew game -Pmute            # without sound
./gradlew game -PnoIntro         # without the 1996 intro
```

On first launch, if it cannot find the data, the game asks for your own disk
images. It never downloads them.

The game is shown in the window of [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit)
(OpenGL, LWJGL 3), in the rendering chosen in the Options: sharp pixels, smooth, scanlines or CRT
screen. It runs at 50 frames a second, as on a PAL Amiga: on a screen at a multiple of 50 Hz it
follows the screen, at 60 Hz it steps 5 times every 6 pictures, still in step with the screen.

The **Options** screen of the launcher (click "Options" or press O while the logo is shown)
chooses window or full screen, the screen and its resolution, the window size, the rendering, the
scaling, square pixels or a 4:3 picture, the pace and the gamepads; the choices are kept in
`~/.amiga-ports/ab3d2-tkg/display.properties`.

In the menu: **up** and **down** to choose, **ENTER** to confirm, **ESC** to
go back.

The keys are those of the original and can all be changed in the menu (CONTROL OPTIONS). Any key,
click or button skips the intro. Letters name the position on a QWERTY keyboard (ZQSD on AZERTY).

| key | action |
| --- | --- |
| **W** / **S** | forwards, backwards |
| left and right arrows | turn |
| **A** / **D** | sidestep (or **ALT** + left or right) |
| **LEFT SHIFT** | run |
| **CTRL** | fire |
| **SPACE** | jump |
| **C** | crouch |
| **F** | operate — opens doors |
| **-** / **=** / **;** | look down, look up, look ahead |
| **L** | look behind |
| **1**–**0**, **\** | choose a weapon, next weapon |
| mouse | turn and look up or down; left button fires, right button changes weapon |
| **M**, **J** / **K** | mouse (press again to invert it), back to the keyboard |
| **TAB**, **F1** / **F2**, keypad | map: show, zoom, move |
| keypad **ENTER**, keypad **.** | full or framed view, crosshair |
| **P**, **ESC** | pause, leave the level |
| **F11** or **ALT** + **ENTER** | full screen |
| **F12** | next rendering: sharp pixels, smooth, scanlines, CRT screen |

Gamepads work as they are plugged in (Xbox, PlayStation, 8BitDo…): stick or D-pad to walk and
turn, A to fire (and confirm in the menu), B to operate, X to run, Y for the next weapon, LB / RB
to sidestep, Select to jump, Start to go back in the menu.

Two lighting settings, to see what the shading brings: `-Psimple` turns off the one on
walls, `-Pflatshade` the one on floors.

```bash
./gradlew shot -Plevel=o -Pzone=55 -Pangle=7168 -Pframes=30 -Pout=une_image.png
./gradlew shot -Pshimmer=5       # the same image, dematerialising
./gradlew menuShot -Pframes=120  # a frame of the menu (the text only arrives at the 35th)
./gradlew play -Plevel=c         # the simulation alone, seen from above (keyboard only)
```

---

## Packaging

```bash
./gradlew packageApp                    # Windows: build/jpackage/AlienBreed3D2-TKG/
./gradlew -p android assembleRelease    # Android: android/build/outputs/apk/release/
./gradlew -p android installDebug       # … or a debug build on the connected device
```

**Neither one contains any game data at all.** The Windows application is 152 MB
— that is the embedded JRE — and the APK about **1.4 MB**. On first launch, the shared launch
screen of [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) (the studio logo)
looks for the disks and offers to import them.

The Android release is built with the Android Gradle plugin, like the other ports of the studio:
`android/` compiles the shared game of `src/` (minus the desktop-only window, sound and capture
classes) in the kit's game screen, and the kit's launcher activity starts first. The release is
signed when `android/keystore.properties` exists.

### What makes Android possible

Nothing in the game knows its platform. `render`, `sim`, `level` and `menu`
import only `java.*` (`boot` adds the kit's pure-Java disk reading), and `view.Shell` takes one intent per frame and returns a byte
buffer; `view.KitGame` hands that buffer to the display of
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) and turns its logical pad into the intent. All that is left
to write, per platform, is three things:

| | Windows | Android |
| --- | --- | --- |
| show the image | the kit's `KitWindow` (OpenGL) | the kit's `GameScreen` (OpenGL ES) |
| read the controls | keyboard, gamepads | touch pad, gamepads |
| push the sound | the kit's `kit-audio-desktop` | the kit's `kit-audio-android` |

On Android, the touch pad is the kit's, shared by all the studio's ports: a D-pad or a stick to
walk and turn, big round buttons on the right, dressed as a console around the picture.

---

## Checking

```bash
./gradlew checkAll               # all 54 tasks, in one go
```

Each one can be run on its own. They fall into five families.

**The file and the simulation**

| task | what it tests |
| --- | --- |
| `levelCheck` | the 16 levels, field by field |
| `defsCheck` | the link database, field by field |
| `moveTest` `alienTest` `shotTest` | movement, AI, shooting, on the 16 levels |
| `moveCheck` | where `MoveObject` stops, slides, changes sector |
| `animsCheck` | doors and lifts, frame by frame |
| `objectLifeCheck` | the life of objects: the four families |
| `blastCheck` | the blast of an explosion: damage, knockback, flames |
| `hitCheck` | the hit: who a bullet strikes, and what it leaves them |
| `shootCheck` | instant-hit fire: the accuracy roll and the recoil |
| `bitsCheck` | the spray of bits an entity leaves when it dies |
| `worldTest` `gameTest` | the **whole** loop, a thousand frames on each level |

**The staging**

| task | what it tests |
| --- | --- |
| `xformCheck` | the view transform, point by point |
| `zoneOrderCheck` `zoneGraphCheck` | the drawing order of sectors |
| `clipCheck` `edgePvsCheck` `visEdgesCheck` | the drawing window, the per-edge PVS, the visible openings |

**The pixels**

| task | what it tests |
| --- | --- |
| `wallCheck` `flatCheck` | the projection of walls, floors and ceilings |
| `wallPaintCheck` `gourWallPaintCheck` | wall texture mapping, column by column |
| `flatPaintCheck` `gourFlatPaintCheck` | floor texture mapping, span by span |
| `waterPaintCheck` `skyCheck` | animated water and the sky |
| `lightCheck` | lighting, sector by sector and point by point |

**The things**

| task | what it tests |
| --- | --- |
| `objXformCheck` `spriteOrderCheck` | the rotation and sorting of objects |
| `bitmapCheck` `bitmapPaintCheck` `bitmapLitCheck` | the placement and the pixels of a sprite |
| `objAnimCheck` `alienAnimCheck` | the appearance: what an animation step shows |
| `glareCheck` `brightRingsCheck` | the shimmer, and the rings of light in sixteen directions |
| `modelPointsCheck` `modelFacesCheck` `modelEdgesCheck` `modelPixelsCheck` | the 3D models, from points to pixels |

**The rest**

| task | what it tests |
| --- | --- |
| `hudCheck` `gunHoldCheck` | the status panel, and where the weapon sits on each frame |
| `paulaCheck` `musicCheck` | the audio engine and the music player, register by register |
| `shimmerCheck` | the dematerialisation, pixel by pixel — 1,966,080 pixels |
| `menuCheck` | the menu: noise, background, font, fire and palette — 274,688 bytes |
| `introCheck` | the 1996 intro: its 1,396 images and its music |
| `controlsCheck` | the whole game driven by its keys, mouse and menus, from the intro back to the menu |
| `campaignTest` | the game session: the exit, death, and what you carry over |

The simulation harnesses accept `-Plevel=a` (or `all`).

---

## How the checking works

This is the centrepiece of the project, and it deserves a word.

A conversion is not proven by rereading it. It is proven **differentially**, in three
steps:

1. a **probe** is placed in the literal port — a few lines that record what the original code
   actually computes, at the exact place where it computes it;
2. an **extractor**, in the remake, runs the port and writes the record out as JSON;
3. a **checker**, here, replays each case without flat memory and compares.

The comparison is not statistical: it is **exact**, field by field and pixel by pixel.
A single mismatch fails the task.

The corpus is built to bite. It does not hold convenient values but **edge
cases**: the distance at which a shot tips over, the angle at which a wall disappears, the seed that gives
exactly the limit value. Several families have been put through a **mutation campaign** —
the converted code is deliberately damaged, and any mutation that survives points to a hole in the corpus,
which then gets plugged.

It is this process that brought to light, in the original code, things you do not find by
reading: a word multiplication that overflows in the vertical aiming filter, a model's
representative point that refers to an index outside the model and reads what the previous object
left in the work table, an inverted view flag. None of them is fixed: **we port what
the game does, not what it should have done.**

---

## The data

Nothing is invented, and nothing executable is supplied. Everything comes from the player's disks.

- the disks — the levels and `Includes/test.lnk` come from the `.adf` images, **read
  directly**: disks 3, 2 and 5 are mounted in memory in that order, `=SB=` files unpacked on
  the fly, names case-insensitive as under AmigaDOS. Nothing is extracted to disk. The disks
  are looked for in `-Dab3d2.adf=…`, `~/.amiga-ports/ab3d2-tkg/adf`, `adf/` and `../adf`.
- the tables the assembly built into the executable are read from the `TKG` program on disk 3,
  unpacked in memory (`boot/ProgramTables`). The sine table is one of them, and it is **read**
  rather than recomputed: the trajectories depend on its rounding. The repository records only
  their positions (`data/ab3d2/full/tkg-exe.properties`, and
  `intro-exe.properties` for the intro, a separate program), without any of their bytes.

The reference corpus is the one the remake extracts (`../ab3d2-tkg-rebirth/assets`, or
`-Pref=<folder>`). If the reading **without flat memory**
finds the same values, the conversion is right.

---

## Building

JDK 21, Gradle, and `amiga-port-kit` cloned next to the project folder — Gson is only used by the checkers.

```bash
./gradlew build
./gradlew game
```

For the APK, you also need an Android SDK (found through `ANDROID_HOME`, or at its usual
location) with *build-tools* and a platform installed. The code targets **API 26**
(Android 8): data reading goes through `java.nio.file`, which the system only exposes from
that version on.

---

## Legal Notice & Game Assets

### Independent Engine Implementation

This project is an independent reimplementation of the *Alien Breed 3D II: The Killing Grounds* engine, designed to reproduce the original game's behavior on modern platforms.

The engine has been developed from the original source code (68000 assembly and C), as published in [mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2), through technical analysis and compatibility testing. That source code is not included in this repository: it is converted to Java.

### Original Game Files

This project requires original game files, the Amiga ADF disk images of the game, to run.

**Original game files are not included in this project.**

Users must obtain and provide their own game files from a legally authorized source. Before downloading or using this engine, users are required to confirm that they possess a legally obtained copy of the original game.

On first launch the game asks the user for their own disk images; it never downloads them. Neither the repository, the Windows package nor the APK contains the game data. The screenshots in this README only illustrate the project. The tables the assembler compiled into the executable are read from the player's disk; the repository records only their positions.

Eloane Studio does not host, distribute, or provide unauthorized copies of copyrighted game assets.

### Copyright & Trademarks

All original game names, trademarks, graphics, music, and other proprietary assets of *Alien Breed 3D II: The Killing Grounds* remain the property of their respective copyright holders (Team17).

This project is an independent, unofficial implementation and is not affiliated with, endorsed by, or sponsored by the original game's developers or publishers.

This project is strictly non-commercial; if a rights holder wishes it to be taken down, just open an issue or contact the author.

### Preservation

The purpose of this project is to preserve the technical behavior and gameplay experience of classic video games while making them accessible on modern systems.

The engine is provided for compatibility, preservation, and educational purposes.

### Credits

Original game: **Team17** (1996), engine by Andy Clitheroe et al. Reference ASM/C sources: [mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2). Java conversion: **Guillaume Monet**, [Eloane Studio](https://studio.eloane.fr/en/). Start-up screen, disk reading and download: [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit).
