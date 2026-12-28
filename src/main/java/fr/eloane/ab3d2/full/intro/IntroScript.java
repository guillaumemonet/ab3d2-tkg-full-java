package fr.eloane.ab3d2.full.intro;

import java.util.List;

/**
 * Le deroule de l'intro : ou passe la camera, ou va la lumiere, quand les logos paraissent.
 *
 * <p>Deux listes d'etapes avancent cote a cote, une image a la fois. La premiere porte la camera
 * et fixe la duree de l'intro ; la seconde porte les fondus.
 */
final class IntroScript {

    /** Une ligne de la carte du sol : la camera est un numero de case, ligne x 512 + colonne. */
    private static final int ROW = FloorMap.SIZE;

    /** Une etape de camera : sa duree, le pas par image, et si la lumiere bouge pendant ce temps. */
    private record Move(int images, int step, boolean lightMoves) {
    }

    /** Une etape de fondu : sa duree et le pas de chaque logo par image. */
    private record Fade(int images, int team17, int ocean) {
    }

    private static final List<Move> MOVES = List.of(
            new Move(270, 0, true),                     // la lumiere entre sur le sol immobile
            new Move(120, ROW, true),
            new Move(150, ROW + 1, true),
            new Move(400, 1 - ROW, false),              // le long du titre, lumiere figee
            new Move(100, ROW, true),
            new Move(100, ROW - 1, true),
            new Move(40, ROW, true),
            new Move(140, 2 * ROW - 2, true));          // la sortie, deux fois plus vite

    private static final List<Fade> FADES = List.of(
            new Fade(256, 2, 0),
            new Fade(256, -2, 2),
            new Fade(256, 0, -2),
            new Fade(256, 2, 2),
            new Fade(100, 0, 0),
            new Fade(256, -2, -2));

    /** Le plein d'un fondu : jamais 255, les pas sont de deux. */
    private static final int FULL = 254;

    /** La ligne de la tache de lumiere ou la lumiere cesse de descendre et se met a tourner. */
    private static final int ORBIT_ROW = 0x8C;

    private final IntroTables tables;

    private int image;
    private int move;
    private int moveAge;
    private int fade;
    private int fadeAge;

    private int camera = -0x30544;
    private int team17;
    private int ocean;

    // La lumiere : une case de la tache 256 x 256 (FloorView). Elle part hors du sol.
    private int lightRow = 255;
    private int lightColumn = 0x88;
    private boolean orbiting;
    // Les phases sont en 1024es de tour, deux fois plus fines que la table des sinus.
    private int columnPhase1;
    private int columnPhase2;
    private int rowPhase1;
    private int rowPhase2;

    IntroScript(IntroTables tables) {
        this.tables = tables;
    }

    /**
     * Une image de plus.
     *
     * @return faux quand la camera n'a plus d'etape : l'intro est finie
     */
    boolean advance() {
        image++;
        if (move < MOVES.size() && moveAge == MOVES.get(move).images()) {
            move++;
            moveAge = 0;
        }
        if (move == MOVES.size()) {
            return false;
        }
        moveAge++;
        Move m = MOVES.get(move);
        camera += m.step();
        if (m.lightMoves() && (image & 1) != 0) {       // une image sur deux
            moveLight();
        }
        advanceFades();
        return true;
    }

    private void advanceFades() {
        if (fade < FADES.size() && fadeAge == FADES.get(fade).images()) {
            fade++;
            fadeAge = 0;
        }
        if (fade == FADES.size()) {
            return;
        }
        fadeAge++;
        Fade f = FADES.get(fade);
        team17 = Math.max(0, Math.min(FULL, team17 + f.team17()));
        ocean = Math.max(0, Math.min(FULL, ocean + f.ocean()));
    }

    /** La lumiere traverse, descend, puis tourne sur une courbe de Lissajous. */
    private void moveLight() {
        if (orbiting) {
            columnPhase1 -= 7;
            columnPhase2 += 2;
            rowPhase1 += 4;
            rowPhase2 -= 3;
            placeOnOrbit();
        } else if (lightColumn != 0) {
            lightColumn += 2;
            if (lightColumn == 256) {
                lightColumn = 0;
                lightRow = lightRow + 1 & 255;
            }
        } else if (lightRow != ORBIT_ROW) {
            lightRow += 2;
        } else {
            orbiting = true;
            placeOnOrbit();
        }
    }

    private void placeOnOrbit() {
        lightColumn = sway(columnPhase1, columnPhase2) & 255;
        lightRow = sway(rowPhase1, rowPhase2) + ORBIT_ROW & 255;
    }

    /** Deux sinus melanges, le second moitie moins fort. */
    private int sway(int phase1, int phase2) {
        return tables.sine(phase1 >> 1) + (tables.sine(phase2 >> 1) >> 1) >> 5;
    }

    /** La case de la carte au point de depart de la vue. */
    int camera() {
        return camera;
    }

    int lightRow() {
        return lightRow;
    }

    int lightColumn() {
        return lightColumn;
    }

    /** La force du logo Team17, 0 a 254. */
    int team17() {
        return team17;
    }

    int ocean() {
        return ocean;
    }
}
