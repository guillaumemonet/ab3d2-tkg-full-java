package ab3d2.full.view;

import ab3d2.full.render.Screen;

/**
 * L'epilogue de 1996, apres la musique de victoire du dernier niveau : le recit et le generique
 * montent, avec la musique du niveau. Le texte recommence sans fin ; seul Echap en sort.
 *
 * <p>Il se dessine deux fois, la seconde decalee d'une ligne vers le haut. Les deux dessins
 * echangent leurs gris pendant sept images, puis tout monte d'une ligne : c'est ce fondu qui rend
 * la montee, d'une ligne toutes les huit images, si douce.
 *
 * <p>Le texte est deux fois plus fin que l'ecran du jeu. Chaque pixel garde donc ce que valent les
 * deux pixels fins qu'il recouvre, et sa couleur est leur moyenne.
 */
final class Epilogue {

    /** Les gris du fondu. */
    private static final int[] SHADES = {0x00, 0x33, 0x66, 0x88, 0xAA, 0xCC, 0xDD, 0xEE};
    /** Un pixel que les deux dessins allument. */
    private static final int WHITE = 0xFF;

    /** Combien d'images entre deux montees, et pendant combien la musique avance. */
    private static final int PERIOD = 8;
    private static final int MUSIC = 7;

    private static final int WIDE = Screen.WIDTH * 2;
    /** Les lignes montrees ; en dessous, hors de vue, se dessine la ligne de texte suivante. */
    private static final int SHOWN = 240;
    private static final int ROWS = SHOWN + EndFont.HEIGHT;

    /** Le texte, a la lettre pres celui du jeu, fautes comprises. Chaque ligne est centree. */
    private static final String[] TEXT = {
        "",
        "As the beast and its four servants die, a breathless silence falls, broken",
        "only by the hammering of my own heart in my chest.",
        "I run to the now open exit, and out into the maze of corridors through which I",
        "came. I encounter many, many aliens, lying twitching on the ground, or utterly",
        "still with glazed eyes and green froth drying on their lips. Many seem to have",
        "turned their weapons on themselves, unable to bear either the pain or the",
        "sudden silence in their minds.",
        "",
        "It takes me several hours to locate a working teleport to take me back aboard",
        "the orbiting alien ship. The scene there is the same; hordes of aliens, either",
        "dead or catatonic, I cannot tell.",
        "I walk slowly, exhausted, back to the INDOMITABLE, averting my eyes from the",
        "pitiful scenes around me. I know that my work is not finished yet.",
        "Once aboard, I make my way to the bridge. I manage to restart the main power",
        "generators and get basic navigation back on-line. Working from the memories",
        "implanted by the dying marine, I painstakingly program the computer to deal",
        "the killing blow to the enemy. At last the task is finished. The ship hums into",
        "life, accellerating slowly out of orbit, towing the massive alien craft and",
        "its mindless cargo behind it.",
        "As the image of the alien sun grows in the viewscreen, I think about what I",
        "have seen. Fragments of technology, stolen from civilisations - how long ago?",
        "How long since they were exterminated by these parasites? And how many more",
        "if they are allowed to continue?",
        "The sun looms hideously large before me, seeming at the last moment to slip to",
        "one side as the cruiser slingshots itself through the immense gravity well,",
        "its speed doubling and doubling again. The ship shudders and groans as the",
        "ponderous mass of the alien ship tries to tear itself free. I feel a distant",
        "twinge of curiosity as to whether it will succeed.",
        "The navigation computer chatters quietly to itself as it makes tiny",
        "course corrections, bringing the payload to bear on its target. I only sit,",
        "watching blankly as we hurtle back towards the planet. The navicom beeps",
        "quietly to signal the blowing of the explosive bolts holding the docking ring.",
        "So great is our speed that the alien ship does not receed, but simply vanishes",
        "from sight, tracked only on the readouts of the computers in front of me.",
        "One readout in particular occupies my attention. Red numbers spin towards zero",
        "as my invisible agent of destruction spins towards oblivion. Three digits, now",
        "two, and now only one. I shift my attention to the image of the alien world,",
        "receeding behind my ship.",
        "",
        "Three...",
        "",
        "Two...",
        "",
        "One...",
        "",
        "Zero.",
        "",
        "",
        "",
        "",
        "Travelling at nearly a quarter of the speed of light, the alien ship smashed",
        "into the planet, flashing past the useless orbital defences which should have",
        "neutralized it millions of miles earlier. It passed through the twenty miles",
        "of atmosphere in a little more than one ten-thousandth of a second. The air",
        "directly beneath had no time to be pushed out of the way, and in another",
        "tenth of a second it was a molecule-thick layer a thousand miles below the",
        "planet's surface.",
        "Such was the heat and pressure caused by the impact, that part of the molten",
        "core of the planet underwent nuclear fusion, vapourising thousands of billions",
        "of tonnes of surrounding material. This expanding superhot plasma cloud forced",
        "its way up through the mantle and crust, fracturing the surface of the planet,",
        "blowing continent-sized chunks into space and heating the tortured atmosphere",
        "to ignition point. Within two minutes of impact, the doomed planet was a",
        "misshapen, incandescent ball, with burning fragments spinning deceptively",
        "slowly in their brief orbits before re-impacting with fantastic, majestic",
        "force.",
        "",
        "",
        "",
        "",
        "In a matter of weeks, the small amount of matter which had undergone fusion",
        "burned itself out, but the planet still glowed sullenly from a million cracks",
        "and holes in the crust, as it would continue to do for millions of years to",
        "come. The world was barren and dead, and the creatures who once roamed its",
        "surface no more than a memory in the mind of one man, sleeping dreamlessly",
        "as the invisible speck of his ship sped silently on, towards home.",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "",
        "ALIEN BREED 3D II",
        "THE KILLING GROUNDS",
        "",
        "",
        "A Team 17 Game",
        "",
        "Produced in association with OCEAN Software",
        "",
        "",
        "Game Design, Game Code, Editor Code and In-Game Text",
        "",
        "Andrew Clitheroe",
        "",
        "",
        "Graphics",
        "",
        "Michael Green",
        "",
        "",
        "3D Object Designs, 3D Editors, Serial and OS code",
        "",
        "Charles Blessing",
        "",
        "",
        "Music",
        "",
        "Ben Chanter",
        "",
        "",
        "Project Manager",
        "",
        "Phil Quirke-Webster",
        "",
        "",
        "Playtesting",
        "",
        "Phil and the Wolves",
        "",
        "",
        "Additional Graphics",
        "",
        "Pete Lyons",
        "",
        "",
    };

    private final EndFont font = new EndFont();
    /** Le texte qui monte, un octet par pixel fin. */
    private final byte[] wide = new byte[WIDE * ROWS];
    private final byte[] pixels = new byte[Screen.WIDTH * Screen.HEIGHT];

    /** Le gris du dessin, et celui de son double decale d'une ligne. */
    private int own;
    private int shifted;

    private int step;
    /** Les montees depuis la derniere ligne de texte. */
    private int climbed;
    private int nextLine;

    /**
     * Une image de l'epilogue.
     *
     * @return vrai si la musique du niveau doit avancer d'un pas a cette image
     */
    boolean frame() {
        int fade = Math.min(step, MUSIC - 1);
        shifted = SHADES[fade];
        own = SHADES[SHADES.length - 1 - fade];
        boolean music = step < MUSIC;
        compose();
        step = (step + 1) % PERIOD;
        if (step == 0) {
            climb();
        }
        return music;
    }

    /** Tout monte d'une ligne ; quand la place est libre en bas, la ligne de texte suivante entre. */
    private void climb() {
        System.arraycopy(wide, WIDE, wide, 0, wide.length - WIDE);
        climbed++;
        if (climbed == EndFont.HEIGHT) {
            climbed = 0;
            write(TEXT[nextLine]);
            nextLine = (nextLine + 1) % TEXT.length;
        }
    }

    private void write(String line) {
        int x = WIDE / 2 - line.chars().map(font::width).sum() / 2;
        for (int i = 0; i < line.length(); i++) {
            x += font.draw(wide, WIDE, line.charAt(i), x, SHOWN);
        }
    }

    /** L'ecran : quatre bits par pixel, deux pour chacun des pixels fins qu'il recouvre. */
    private void compose() {
        for (int i = 0; i < SHOWN * Screen.WIDTH; i++) {
            pixels[i] = (byte) (fine(i * 2) << 2 | fine(i * 2 + 1));
        }
    }

    private int fine(int at) {
        return wide[at] | wide[at + WIDE] << 1;
    }

    /** L'ecran, un rang par pixel. */
    byte[] pixels() {
        return pixels;
    }

    /** La couleur d'un rang. */
    int argb(int rang) {
        return 0xFF000000 | 0x010101 * ((grey(rang >> 2 & 3) >> 1) + (grey(rang & 3) >> 1));
    }

    private int grey(int fine) {
        return switch (fine) {
            case 1 -> own;
            case 2 -> shifted;
            case 3 -> WHITE;
            default -> 0;
        };
    }
}
