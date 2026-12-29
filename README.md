# Alien Breed 3D II: The Killing Grounds, in modern Java

*[Version française](README_fr.md)*

The Amiga game **Alien Breed 3D II: The Killing Grounds** (Team17 / Ocean, 1996) in Java, for PC and Android, run
**from the original game disks**. The repository contains no game data.

The engine is written in ordinary Java, with classes, named fields and collections: no processor emulation, no copy of
the Amiga's memory. The rules and the picture are those of the 1996 program, checked number by number and pixel by
pixel. The picture is computed by the engine itself; the
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) window (OpenGL) shows it at 50 frames per second and
reads the keyboard, the mouse and the gamepads.

## Screenshots

| | |
|---|---|
| ![The menu](docs/img/menu.png) | ![Level D](docs/img/level_d.png) |
| ![Level N](docs/img/level_n.png) | ![Level O](docs/img/level_o.png) |
| ![Level B](docs/img/level_b.png) | ![A message at the bottom of the picture](docs/img/message.png) |
| ![The menu on Android](docs/img/android_menu.png) | ![Level A on Android, with the touch pad](docs/img/android_message.png) |

*These pictures are taken from this port running. The name, title, graphics and all original elements of Alien Breed
3D II remain the property of their respective authors and rights holders (Team17).*

## Playing

Get the latest version from the [Releases](../../releases) page:

- **PC (Windows)**: `AlienBreed3D2-TKG-Full-<version>-windows.zip`; unzip it and run `AlienBreed3D2-TKG.exe`. Java is
  included.
- **Android**: `AlienBreed3D2-TKG-Full-<version>-android.apk` (Android 8.0 or later).

The disks are not provided: at first launch the program offers to import them (see [Game data](#game-data)).

## Buying the game

*Alien Breed 3D II* is sold again by Team17 in the **Alien Breed 35th Anniversary Collection** (2026):
[Steam page](https://store.steampowered.com/app/4870460/Alien_Breed_35th_Anniversary_Collection/).

**Compatibility with this port not verified.** The port needs images of the original Amiga disks (SPS 0280, see
below). It is not known whether the collection provides them in a usable form. Buying the collection supports the
rights holders, but does not guarantee that this port can be run with it. Second-hand original disks also work.

## Game data

The port needs the **disks of the original release**, which you must own. It reads the **IPF** images of the
unmodified original disks (the Software Preservation Society's preservation format); ADF images taken from the same
disks work too. Modified or cracked versions are not supported.

| Disk | SPS number | IPF file | Needed |
|---|---|---|---|
| Program, 4 MB (volume `TKG1`) | SPS 0280 | `AlienBreed3DII_ProgramDisk4Mb.ipf` | **yes** |
| Levels (volume `TKG2`) | SPS 0280 | `AlienBreed3DII_LevelsDisk.ipf` | **yes** |
| Sounds (volume `SFX`) | SPS 0280 | `AlienBreed3DII_SoundFXDisk.ipf` | **yes** |
| Program, 2 MB (volume `TKG1`) | SPS 0280 | `AlienBreed3DII_ProgramDisk2Mb.ipf` | no |
| Editors (volume `Edit`) | SPS 0280 | `AlienBreed3DII_GameEditors.ipf` | no |

All five come from the 1996 Team17 / Ocean AGA release. The port follows the 4 MB version, the richer of the two.

Images can be given as `.ipf`, `.adf`, `.adz` or `.zip`: they are recognised by their content, whatever their name.
At start-up the [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) launcher looks for them in
`-Dab3d2.adf=<folder>`, `~/.amiga-ports/ab3d2-tkg/adf`, `./adf` and `../adf`; if they are not there it offers to
**import** them. The port never downloads the game.

Nothing is extracted to disk: the disks are mounted in memory and their compressed files (`=SB=` format, which is
LHA `-lh6-`) are unpacked on the fly. The tables, fonts, menu pictures and end-of-level music that the original
program had built in are read from the program on the 4 MB disk, at the places noted in
`src/main/resources/fr/eloane/ab3d2/full/tkg-exe.properties`.

## Building and running

The [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) library is built with the game and must sit two
folders up:

```
git clone https://github.com/guillaumemonet/amiga-port-kit.git ports/amiga-port-kit
git clone https://github.com/guillaumemonet/ab3d2-tkg-full-java.git ports/ab3d2-tkg-java/ab3d2-tkg-full
cd ports/ab3d2-tkg-java/ab3d2-tkg-full
./gradlew run                           # the game
./gradlew game -PnoIntro                # without the introduction
./gradlew game -Plevel=c                # straight into level C
./gradlew packageApp                    # Windows application in build/jpackage/
./gradlew -p android assembleRelease    # Android package in android/build/outputs/apk/release/
```

Java 21, OpenGL.

## Manual

### The goal

Fight your way through sixteen levels, A to P. Each one opens with a story text and ends when you reach its exit. The
main menu plays the furthest level reached; games can be saved and loaded.

### Controls on PC

They can be changed in the menu (Control options), which is the 1996 one. To leave the game, close the window. Keys are matched by their **position** on a QWERTY keyboard.

| Key | Action |
|---|---|
| `W` / `S` | forward / back |
| ← → arrows | turn |
| `A` / `D` | sidestep (or Alt + left / right) |
| Left Shift | run |
| Ctrl | fire |
| `F` | operate a door or a switch |
| `C` / Space | crouch / jump |
| `=` / `-` / `;` | look up / down / centre |
| `L` | look behind |
| `1` to `9`, `0`, `\` | choose a weapon, next weapon |
| Tab, F1 / F2, keypad | map: show, zoom, move |
| Keypad Enter, keypad `.` | full-screen 3D view, crosshair |
| F5 | show the previous message again |
| `M`, `J` / `K` | mouse (press again to invert it), back to the keyboard |
| `P` / Esc | pause / leave the level |
| F11 (or Alt+Enter) / F12 | full screen / change the rendering |

**Mouse**: moving it turns and aims, the left button fires, the right one takes the next weapon.

**Gamepad**: stick or d-pad to move and turn, `A` fire, `B` operate, `X` run, `Y` next weapon, `LB` / `RB` sidestep,
`Select` jump, `Start` back to the menu.

### Controls on Android

The game is played in landscape on a touch pad: d-pad on the left (a switch turns it into a stick) with STEP L and
JUMP, FIRE, USE, RUN and WEAPON on the right with STEP R and ESC. OPTIONS changes the pad's look, size and opacity and
the rendering. A gamepad or a keyboard work too.

### Messages

As in 1996, messages are typed on a single line at the very bottom of the picture: the weapon or object you pick up,
and the texts of the level. **F5** goes back through the previous ones.

### Two players

The local network takes the place of the serial cable. The first player chooses the mode, on the third line of the page:

- `DEATHMATCH`, the 1996 duel: one player against the other, no monsters;
- `CO-OP`, an addition: both players against the monsters, on any of the sixteen levels. Each monster goes for the
  nearest player, and you cannot shoot each other. The first to reach the exit finishes the level for both; it is
  lost when both are dead.

Both players start with all ten weapons, and side by side in `CO-OP`.

1. In the main menu, choose the `1 PLAYER` line: the page `2 PLAYER MASTER` opens. The first player picks the level
   and the mode there, then `PLAY GAME`.
2. The second player goes one page further, by choosing the title line: `2 PLAYER SLAVE`, then `PLAY GAME`.
   There is no mode to choose there.

The two games find each other; Esc gives up waiting. `P` pauses for both players, and each must press it again to
resume. Esc ends the match for both. If the network blocks the search, give the first player's
address with `./gradlew game -PnetHost=<address>`.

### Doors

- **automatic doors** open when you walk up to them: all those of levels D, H, L, O and P;
- **the others** open with **`F`**: all those of levels A and C.

A **keycard** door stays locked until you pick up its card. In some levels a monster carries the card, and the door
unlocks when you kill it.

## How the code is organised

| Package (`fr.eloane.ab3d2.full`, in `src/main/java`) | Contents |
|---|---|
| `boot` | the disks, mounted in memory; the tables read from the original program |
| `level`, `defs` | the levels, textures, palettes and models; the weapons, monsters and objects |
| `sim` | the simulation: players, enemies, shots, doors, lifts, the game session |
| `render` | the software drawing: walls, floors, water, sky, sprites, 3D models |
| `sound` | the mixer and the music, played by the kit |
| `menu`, `intro` | the menu, its fire and the saves; the 1996 introduction |
| `view` | the game loop, the panel, the messages, the link with the kit's display |
| `src/desktop/java`, `android/` | what is specific to each platform: the window, the touch pad |

[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) provides the disks (IPF and ADF), the start-up
screen, the display, the inputs, the sound, the saves and the link between two players.

## Origin of the sources

The source code of Alien Breed 3D II was released in **March 1997** on the cover CD of **Amiga Format** magazine
(AFCD11, issue 95). The text that came with the CD described it so: *"the code's freeware […] the only thing you
can't do with it is release your own commercial game based on this code"*.

This version was converted, class by class, from the [literal port](https://github.com/guillaumemonet/ab3d2-tkg-java).
That port was first translated from [mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2) ("TKG
Rebuilt"), a community version of these sources which declares no licence, then brought back to the behaviour of the
1996 program. The original source code is not included in this repository.

## What is missing

Linux and macOS versions have not been tested, nor has a two-player match on a real Android device.

## Legal Notice & Game Assets

### Independent Engine Implementation

This project is an independent and unofficial Java version of the *Alien Breed 3D II* engine, designed to reproduce
the original game's behaviour on modern platforms. It was written from the published source code (see
[Origin of the sources](#origin-of-the-sources)); it neither includes nor redistributes that source code or the
original game's executables.

### Rights holders

The holders of the rights were researched in December 2026 (this is not legal advice):

- *Alien Breed 3D II* was developed by **Team17** and published in 1996 by **Ocean Software**; the terms of the
  publishing contract are not public.
- The Team17 company is now **Team 17 Digital Limited** (Companies House no. 02621976), a subsidiary of **everplay
  group plc**. It holds the *Alien Breed* trade mark and republishes the game in 2026 in the *Alien Breed 35th
  Anniversary Collection*: it is the likely holder of the rights to the game.
- No sign was found of any right kept by Ocean or its successors (Infogrames, Atari).
- The additions made by TKG Rebuilt belong to their contributors.
- The 1997 Amiga Format text allows non-commercial use of the code, but it was written by the magazine's staff; this
  project does not rely on it alone.

A request for permission for this non-commercial port is to be sent to Team 17 Digital Limited; this README will be
updated with its answer. Until then, any request for removal will be honoured without argument.

### Original Game Files

This project requires files from the original game in order to run. **The game disks are not included.**

Each user must obtain and supply their own game files from a legally authorised source. Before downloading or using
this engine, the user must confirm that they own a legally obtained copy of the original game. The project relies on
no cracked or modified version of the game, and does not support them.

Neither the repository nor the PC and Android packages contain game data, and the port never downloads it. The tables the
original program contained are read from the player's disk; the repository records only their position
(`tkg-exe.properties`), without any of their bytes.

Eloane Studio does not host, distribute or provide disk images of the game.

### Screenshots

The screenshots in this README are taken from this port running, only to illustrate the project. The name, title,
graphics and all original elements of the game shown in them remain the property of their respective authors and
rights holders.

### Copyright & Trademarks

The names, trademarks, graphics, music and other proprietary elements of *Alien Breed 3D II: The Killing Grounds*
remain the property of their respective holders (Team17). This project is not affiliated with, approved or endorsed
by the developers or publishers of the original game.

This project is strictly non-commercial. If a rights holder wishes it removed, simply open an *issue* or contact the
author.

### Preservation

This project aims to preserve the technical behaviour and playing experience of classic video games, while making
them accessible on modern systems. The engine is provided for compatibility, preservation and educational purposes.

### License

The code of this repository is under the [PolyForm Noncommercial 1.0.0](LICENSE.md) license: it may be used, changed
and shared, but not for commercial purposes. This matches the terms under which the original sources were released
(*"the only thing you can't do with it is release your own commercial game based on this code"*). It covers only what
Eloane Studio wrote. It covers neither the game data, which this repository does not contain, nor the original source
code and the TKG Rebuilt additions the port was written from, which stay with their rights holders (see
[Rights holders](#rights-holders)), nor the Eloane Studio name and logo. The libraries used (amiga-port-kit, LWJGL) keep
their own licenses.

## Credits

Original game: **Team17** (1996), Andy Clitheroe et al. Reference sources:
[mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2). Java version:
**[Guillaume Monet](https://github.com/guillaumemonet)**, [Eloane Studio](https://studio.eloane.fr/).
Start-up screen and data reading: [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit).
