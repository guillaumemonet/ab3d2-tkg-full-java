package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.menu.Keys;
import fr.eloane.ab3d2.full.sim.World;

/**
 * CE QUE LE JOUEUR DEMANDE pour une image, menu et partie confondus. {@link Controls} le remplit
 * depuis le clavier, la souris et la manette ; un harnais peut l'ecrire lui-meme.
 */
public final class Orders {

    /** Le mouvement, le tir et l'action, tels que la simulation les prend. */
    public final World.Input play = new World.Input();

    /** Tenu : le joueur regarde derriere lui. */
    public boolean lookBehind;

    /** L'arme demandee par son numero, tant que sa touche est tenue ; -1 si aucune. */
    public int gun = -1;

    // Ce qui suit ne vaut qu'a l'instant ou la touche s'enfonce.

    /** Les gestes du menu ; {@link #back} quitte aussi le niveau en cours. */
    public boolean up;
    public boolean down;
    public boolean ok;
    public boolean back;

    /** N'importe quel geste : il fait passer l'intro. */
    public boolean skip;

    /** La touche enfoncee, pour l'affectation des commandes ({@link Keys}). */
    public int rawKey = Keys.NONE;

    public boolean nextGun;
    public boolean nextCrosshair;
    public boolean toggleLights;
    public boolean toggleQuality;
    public boolean toggleSimpleWalls;

    /** Passe de la grande vue a la vue reduite. */
    public boolean toggleView;

    /** Rappelle le message precedent. */
    public boolean recallMessage;

    /** La carte : la montrer ou la cacher, et la regler pendant qu'elle se voit. */
    public boolean toggleMap;
    public boolean mapZoomIn;
    public boolean mapZoomOut;
    public boolean mapTransparent;

    /** Tenu : le pave numerique fait defiler la carte, sa touche du milieu la recentre. */
    public int mapX;
    public int mapZ;
    public boolean mapCentre;

    /** Tenu : la touche de pause. */
    public boolean pause;

    /** Oublie les gestes instantanes : une image de rattrapage ne les refait pas. */
    void clearTaps() {
        up = false;
        down = false;
        ok = false;
        back = false;
        skip = false;
        rawKey = Keys.NONE;
        nextGun = false;
        nextCrosshair = false;
        toggleLights = false;
        toggleQuality = false;
        toggleSimpleWalls = false;
        toggleView = false;
        toggleMap = false;
        mapZoomIn = false;
        mapZoomOut = false;
        mapTransparent = false;
        recallMessage = false;
        play.turn = 0;
        play.look = 0;
        play.duck = false;
        play.lookAhead = false;
    }
}
