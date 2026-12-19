package ab3d2.full.view;

import ab3d2.full.Data;
import ab3d2.full.render.Screen;

/**
 * L'EPILOGUE, apres le niveau P : {@code ENDGAMESCROLL} (source_4000/hires.s:7426-7506, exe
 * $40c454-$40c56c).
 *
 * <p>Rebuilt l'avait retire (« back to the start for now ») ; l'exe de 1996 l'atteint par
 * {@code cmp.w #16,MAXLEVEL ; bne.s wevelost ; jmp ENDGAMESCROLL} (exe $40c416), apres la
 * musique de victoire. Le portage le joue de meme (commit 7bd580d).
 *
 * <h2>Deux plans, quatre couleurs</h2>
 *
 * <p>Un ecran de six cent quarante pixels, deux plans : le second est le premier decale d'une
 * ligne ({@code TSPT2 = TEXTSCRN+80}). Un pixel allume seul vaut {@code TXTCOLL}, allume
 * seulement sur la ligne du dessous {@code TOPCOLL}, les deux {@code MIXCOLL = $fff}. Le texte
 * monte d'une ligne de pixels toutes les huit images : sept images de fondu des deux couleurs
 * ({@link #SHADES}), avec la musique du niveau, puis une sans musique, puis la copie au blitter
 * de la ligne n+1 sur la ligne n. Toutes les seize montees, une ligne de texte se dessine en bas,
 * hors de la fenetre. A la fin du texte, l'exe repart du debut, sans fin : seul Echap en sort
 * (l'Amiga demandait un redemarrage).
 *
 * <p>Pour l'ecran de trois cent vingt, chaque paire de pixels devient un rang (quatre bits) dont
 * la couleur est la moyenne des deux, comme le portage.
 */
final class Epilogue {

    /** SCROLLSHADES (source_4000/hires.s:7508, exe $40c56e). */
    private static final int[] SHADES = {0x000, 0x333, 0x666, 0x888, 0xAAA, 0xCCC, 0xDDD, 0xEEE};

    /** MIXCOLL : les deux plans allumes. */
    private static final int MIX = 0xFFF;

    /** TEXTSCRN : 640 pixels sur 257 lignes. */
    private static final int WIDE = 640;
    private static final int ROWS = 257;

    /** diwstrt $2c81, diwstop $1cc1 (BOTOFTXT) : 240 lignes montrees. */
    private static final int SHOWN = 240;

    /**
     * ENDGAMETEXT, octet pour octet celui de l'exe (exe $40c57e) : chaque ligne porte son drapeau
     * de centrage (premier caractere) puis ses quatre-vingts caracteres. La police est toujours
     * la zero.
     */
    private static final String[] TEXT = {
        "0                                                                                ",
        "1As the beast and its four servants die, a breathless silence falls, broken      ",
        "1only by the hammering of my own heart in my chest.                              ",
        "1I run to the now open exit, and out into the maze of corridors through which I  ",
        "1came. I encounter many, many aliens, lying twitching on the ground, or utterly  ",
        "1still with glazed eyes and green froth drying on their lips. Many seem to have  ",
        "1turned their weapons on themselves, unable to bear either the pain or the       ",
        "1sudden silence in their minds.                                                  ",
        "0                                                                                ",
        "1It takes me several hours to locate a working teleport to take me back aboard   ",
        "1the orbiting alien ship. The scene there is the same; hordes of aliens, either  ",
        "1dead or catatonic, I cannot tell.                                               ",
        "1I walk slowly, exhausted, back to the INDOMITABLE, averting my eyes from the    ",
        "1pitiful scenes around me. I know that my work is not finished yet.              ",
        "1Once aboard, I make my way to the bridge. I manage to restart the main power    ",
        "1generators and get basic navigation back on-line. Working from the memories     ",
        "1implanted by the dying marine, I painstakingly program the computer to deal     ",
        "1the killing blow to the enemy. At last the task is finished. The ship hums into ",
        "1life, accellerating slowly out of orbit, towing the massive alien craft and     ",
        "1its mindless cargo behind it.                                                   ",
        "1As the image of the alien sun grows in the viewscreen, I think about what I     ",
        "1have seen. Fragments of technology, stolen from civilisations - how long ago?   ",
        "1How long since they were exterminated by these parasites? And how many more     ",
        "1if they are allowed to continue?                                                ",
        "1The sun looms hideously large before me, seeming at the last moment to slip to  ",
        "1one side as the cruiser slingshots itself through the immense gravity well,     ",
        "1its speed doubling and doubling again. The ship shudders and groans as the      ",
        "1ponderous mass of the alien ship tries to tear itself free. I feel a distant    ",
        "1twinge of curiosity as to whether it will succeed.                              ",
        "1The navigation computer chatters quietly to itself as it makes tiny             ",
        "1course corrections, bringing the payload to bear on its target. I only sit,     ",
        "1watching blankly as we hurtle back towards the planet. The navicom beeps        ",
        "1quietly to signal the blowing of the explosive bolts holding the docking ring.  ",
        "1So great is our speed that the alien ship does not receed, but simply vanishes  ",
        "1from sight, tracked only on the readouts of the computers in front of me.       ",
        "1One readout in particular occupies my attention. Red numbers spin towards zero  ",
        "1as my invisible agent of destruction spins towards oblivion. Three digits, now  ",
        "1two, and now only one. I shift my attention to the image of the alien world,    ",
        "1receeding behind my ship.                                                       ",
        "0                                                                                ",
        "1Three...                                                                        ",
        "0                                                                                ",
        "1Two...                                                                          ",
        "0                                                                                ",
        "1One...                                                                          ",
        "0                                                                                ",
        "1Zero.                                                                           ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "1Travelling at nearly a quarter of the speed of light, the alien ship smashed    ",
        "1into the planet, flashing past the useless orbital defences which should have   ",
        "1neutralized it millions of miles earlier. It passed through the twenty miles    ",
        "1of atmosphere in a little more than one ten-thousandth of a second. The air     ",
        "1directly beneath had no time to be pushed out of the way, and in another        ",
        "1tenth of a second it was a molecule-thick layer a thousand miles below the      ",
        "1planet's surface.                                                               ",
        "1Such was the heat and pressure caused by the impact, that part of the molten    ",
        "1core of the planet underwent nuclear fusion, vapourising thousands of billions  ",
        "1of tonnes of surrounding material. This expanding superhot plasma cloud forced  ",
        "1its way up through the mantle and crust, fracturing the surface of the planet,  ",
        "1blowing continent-sized chunks into space and heating the tortured atmosphere   ",
        "1to ignition point. Within two minutes of impact, the doomed planet was a        ",
        "1misshapen, incandescent ball, with burning fragments spinning deceptively       ",
        "1slowly in their brief orbits before re-impacting with fantastic, majestic       ",
        "1force.                                                                          ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "1In a matter of weeks, the small amount of matter which had undergone fusion     ",
        "1burned itself out, but the planet still glowed sullenly from a million cracks   ",
        "1and holes in the crust, as it would continue to do for millions of years to     ",
        "1come. The world was barren and dead, and the creatures who once roamed its      ",
        "1surface no more than a memory in the mind of one man, sleeping dreamlessly      ",
        "1as the invisible speck of his ship sped silently on, towards home.              ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "1ALIEN BREED 3D II                                                               ",
        "1THE KILLING GROUNDS                                                             ",
        "0                                                                                ",
        "0                                                                                ",
        "1A Team 17 Game                                                                  ",
        "0                                                                                ",
        "1Produced in association with OCEAN Software                                     ",
        "0                                                                                ",
        "0                                                                                ",
        "1Game Design, Game Code, Editor Code and In-Game Text                            ",
        "0                                                                                ",
        "1Andrew Clitheroe                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "1Graphics                                                                        ",
        "0                                                                                ",
        "1Michael Green                                                                   ",
        "0                                                                                ",
        "0                                                                                ",
        "13D Object Designs, 3D Editors, Serial and OS code                               ",
        "0                                                                                ",
        "1Charles Blessing                                                                ",
        "0                                                                                ",
        "0                                                                                ",
        "1Music                                                                           ",
        "0                                                                                ",
        "1Ben Chanter                                                                     ",
        "0                                                                                ",
        "0                                                                                ",
        "1Project Manager                                                                 ",
        "0                                                                                ",
        "1Phil Quirke-Webster                                                             ",
        "0                                                                                ",
        "0                                                                                ",
        "1Playtesting                                                                     ",
        "0                                                                                ",
        "1Phil and the Wolves                                                             ",
        "0                                                                                ",
        "0                                                                                ",
        "1Additional Graphics                                                             ",
        "0                                                                                ",
        "1Pete Lyons                                                                      ",
        "0                                                                                ",
        "0                                                                                ",
    };

    private final byte[] font = Data.endFont();
    private final byte[] widths = Data.charWidths();
    private final byte[] scr = new byte[WIDE * ROWS];
    private final byte[] pixels = new byte[Screen.WIDTH * Screen.HEIGHT];

    /** Les deux couleurs du fondu en cours. */
    private int txt;
    private int top;

    /** do16 : les montees restantes avant la prochaine ligne de texte (dbra d0). */
    private int montee = 15;

    /** fadeupp : le pas du fondu, de zero a sept (le huitieme est .wtup2). */
    private int pas;

    /** a0 : la ligne de texte a dessiner ensuite. */
    private int ligne;

    /** Vrai si la musique du niveau avance a cette image (fadeupp : jsr mt_music). */
    private boolean musique;

    /**
     * Une image (un balayage) de l'epilogue.
     *
     * @return vrai si la musique du niveau doit avancer d'un pas a cette image
     */
    boolean frame() {
        if (pas < 7) {
            top = SHADES[pas];                         // move.w (a5,d6.w*2),TOPCOLL
            txt = SHADES[7 - pas];                     // move.w (a5,d7.w*2),TXTCOLL
            musique = true;                            // jsr mt_music
        } else {
            txt = SHADES[1];                           // .wtup2
            top = SHADES[6];
            musique = false;
        }
        compose();
        if (++pas == 8) {
            pas = 0;
            // Blitter : D = TEXTSCRN, A = TEXTSCRN+80, 255 lignes (bltsize 255*64+40).
            System.arraycopy(scr, WIDE, scr, 0, 255 * WIDE);
            if (--montee < 0) {                        // dbra d0,do16
                montee = 15;
                dessiner(TEXT[ligne], 15);             // move.w #15,d0 ; jsr DRAWLINEOFTEXT
                ligne++;                               // add.l #82,a0
                if (ligne >= TEXT.length) {            // cmp.l #ENDENDGAMETEXT,a0 ; blt
                    ligne = 0;                         // move.l #ENDGAMETEXTy,a0
                }
            }
        }
        return musique;
    }

    /** L'ecran, un rang par pixel : quatre bits, la paire de pixels de l'ecran large. */
    byte[] pixels() {
        return pixels;
    }

    /** La couleur d'un rang : la moyenne des deux pixels larges qu'il reunit. */
    int argb(int rang) {
        int a = couleur((rang >> 2) & 3);
        int b = couleur(rang & 3);
        return 0xFF000000 | (((a >> 1) & 0x7F7F7F) + ((b >> 1) & 0x7F7F7F));
    }

    private int couleur(int c) {
        int mot = switch (c) {
            case 1 -> txt;                             // col1 : TXTCOLL
            case 2 -> top;                             // col2 : TOPCOLL
            case 3 -> MIX;                             // col3 : MIXCOLL
            default -> 0;
        };
        return (((mot >> 8) & 0xF) * 17 << 16) | (((mot >> 4) & 0xF) * 17 << 8) | ((mot & 0xF) * 17);
    }

    /** Les deux plans, ramenes a trois cent vingt pixels de large. */
    private void compose() {
        java.util.Arrays.fill(pixels, (byte) 0);
        for (int y = 0; y < SHOWN && y < Screen.HEIGHT; y++) {
            int p1 = y * WIDE;                         // plan 1 : TEXTSCRN
            int p2 = p1 + WIDE;                        // plan 2 : TEXTSCRN+80
            for (int x = 0; x < Screen.WIDTH; x++) {
                int a = scr[p1 + 2 * x] | (scr[p2 + 2 * x] << 1);
                int b = scr[p1 + 2 * x + 1] | (scr[p2 + 2 * x + 1] << 1);
                pixels[y * Screen.WIDTH + x] = (byte) ((a << 2) | b);
            }
        }
    }

    /**
     * DRAWLINEOFTEXT (source_4000/hires.s:486-543, exe $400e8a) dans l'ecran large, a la ligne
     * {@code rang} * 16 : centrage sur le dernier caractere non blanc, puis bfins de chaque
     * rangee de glyphe (les {@code largeur} bits bas du mot).
     */
    private void dessiner(String enregistrement, int rang) {
        if (font == null || widths == null) {
            return;
        }
        boolean centre = enregistrement.charAt(0) != '0';
        String s = enregistrement.substring(1);
        int base = rang * 16;
        int x = 0;
        int dernier = 79;                              // move.w #79,d6
        if (centre) {
            int somme = 0;
            for (int i = 0; i < 80; i++) {             // .addup
                int c = s.charAt(i);
                somme += widths[c - 32] & 0xFF;
                if (c != 32) {
                    dernier = i;
                    x = somme;
                }
            }
            x = 320 - ((short) x >> 1);                // asr.w #1,d1 ; neg.w d1 ; add.w #320,d1
        }
        for (int i = 0; i <= dernier; i++) {           // DOACHAR ... dbra d7
            int c = s.charAt(i) - 32;
            int w = widths[c] & 0xFF;
            int glyphe = c * 32;
            for (int row = 0; row < 16; row++) {       // REPT 16
                int mot = ((font[glyphe + row * 2] & 0xFF) << 8) | (font[glyphe + row * 2 + 1] & 0xFF);
                int y = base + row;
                for (int px = 0; px < w; px++) {       // bfins d0,(a1){d1:d6}
                    int xx = x + px;
                    if (xx >= 0 && xx < WIDE && y < ROWS) {
                        scr[y * WIDE + xx] = (byte) ((mot >> (w - 1 - px)) & 1);
                    }
                }
            }
            x += w;                                    // add.w d6,d1
        }
    }
}
