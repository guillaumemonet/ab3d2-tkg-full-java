package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.level.Palette;
import fr.eloane.ab3d2.full.render.AutoMap;
import fr.eloane.ab3d2.full.render.Hud;
import fr.eloane.ab3d2.full.render.Screen;
import fr.eloane.ab3d2.full.sim.Campaign;
import fr.eloane.ab3d2.full.sim.Messages;
import fr.eloane.ab3d2.full.sim.PlayerSim;
import fr.eloane.ab3d2.full.sim.World;

/**
 * UN NIVEAU EN TRAIN D'ETRE JOUE : la simulation, le rendu et le son, et ce qui se passe quand
 * ce niveau s'acheve.
 *
 * <p>Cette classe ne connait ni fenetre, ni clavier, ni haut-parleur. Elle prend une intention
 * par image et rend un ecran — trois cent vingt octets par ligne, deux cent cinquante-six
 * lignes, chaque octet un rang de palette. Ce qui la conduit peut etre une fenetre du kit, une
 * surface Android ou un harnais qui ne dessine rien : c'est la raison d'etre de ce decoupage.
 *
 * <h2>Les deux temps d'un niveau</h2>
 *
 * <p>On joue jusqu'a la sortie ou jusqu'a la mort. Alors le jeu ne dessine plus rien : l'ecran
 * reste sur la derniere image pendant que la musique va jusqu'a son terme. Ensuite on revient au
 * MENU, ou le nom du niveau d'apres s'affiche deja ; c'est a l'appelant de le voir, par
 * {@link #done()}.
 */
public final class Session {

    /** Ou en est le niveau. */
    public enum Phase {
        /** On joue : la simulation avance et l'image se refait. */
        PLAYING,
        /** Le niveau est fini : l'image est figee, la musique finit de se jouer. */
        ENDING,
        /** Le niveau P est gagne : l'epilogue defile, jusqu'a Echap. */
        EPILOGUE,
        /** La musique s'est tue : il n'y a plus rien a faire ici. */
        OVER
    }

    /** Ou en est la pause : elle commence et finit au RELACHEMENT des touches. */
    private enum Pause { RUNNING, ENTERING, PAUSED, LEAVING }

    /** Un demi-tour, en unites de la table de sinus. */
    private static final int HALF_TURN = 4096;

    private Pause pause = Pause.RUNNING;

    private final Campaign campaign;
    private final Viewer viewer;
    private final World world;

    private Phase phase = Phase.PLAYING;
    private Campaign.Outcome outcome;

    /** L'epilogue, monte quand le niveau P est gagne. */
    private Epilogue epilogue;

    /** Le niveau courant de la partie, monte de zero. */
    public Session(Campaign campaign) {
        this(campaign, null);
    }

    /** @param sortie ou le son part, ou null pour une partie muette */
    public Session(Campaign campaign, fr.eloane.kit.audio.Speaker sortie) {
        this.campaign = campaign;
        this.world = campaign.begin();
        this.viewer = new Viewer(campaign.letter(), world.level, sortie);
        // L'eclairage est le MEME objet des deux cotes : la simulation y ecrit (torches, tirs),
        // le peintre y lit. C'est le seul point ou les deux moities du jeu se touchent.
        world.light = viewer.lights();
        world.aliens.dynLight = viewer.lights();
        world.shots.dynLight = viewer.lights();
        viewer.lights().heights(Viewer.hauteurs(world));
    }

    public Campaign campaign() {
        return campaign;
    }

    public World world() {
        return world;
    }

    public Viewer viewer() {
        return viewer;
    }

    public Phase phase() {
        return phase;
    }

    /** Vrai tant qu'on joue, pause comprise. */
    public boolean playing() {
        return phase == Phase.PLAYING;
    }

    /** Vrai quand le niveau est derriere nous, musique comprise. */
    public boolean done() {
        return phase == Phase.OVER;
    }

    /** Ce que le niveau a donne, ou {@code null} tant qu'il n'est pas fini. */
    public Campaign.Outcome outcome() {
        return outcome;
    }

    /** La palette du jeu. */
    public Palette palette() {
        return Data.palette();
    }

    public void closeSound() {
        viewer.endMusic(null);
        viewer.closeSound();
    }

    /** Une image, dessinee. */
    public void frame(World.Input in) {
        frame(in, true);
    }

    public void frame(World.Input in, boolean dessiner) {
        Orders o = new Orders();
        o.play.copyFrom(in);
        frame(o, dessiner);
    }

    /**
     * Une image.
     *
     * @param dessiner faux pour une image de rattrapage : le jeu avance, l'ecran ne change pas
     */
    public void frame(Orders o, boolean dessiner) {
        switch (phase) {
            case PLAYING -> {
                if (o.back) {
                    // Quitter le niveau : ni musique de fin, ni inventaire emporte.
                    phase = Phase.OVER;
                } else if (!pause(o)) {
                    jouer(o, dessiner);
                }
            }
            case ENDING -> finir();
            case EPILOGUE -> {
                viewer.epilogueFrame(epilogue.frame());
                // L'original demandait un redemarrage ; ici Echap en sort, et la partie repart du
                // premier niveau.
                if (o.back) {
                    phase = Phase.OVER;
                }
            }
            default -> { }
        }
    }

    /**
     * La PAUSE : l'image reste, un message le dit, et rien n'avance jusqu'a ce qu'on enfonce puis
     * relache la touche de pause ou le tir.
     *
     * @return vrai si le jeu est arrete pendant cette image
     */
    private boolean pause(Orders o) {
        boolean pressed = o.pause || o.play.fire;
        switch (pause) {
            case RUNNING -> pause = o.pause ? Pause.ENTERING : Pause.RUNNING;
            case ENTERING -> {
                if (!o.pause) {
                    viewer.board().replace(Data.text("textes/pause"));
                    pause = Pause.PAUSED;
                }
            }
            case PAUSED -> pause = pressed ? Pause.LEAVING : Pause.PAUSED;
            case LEAVING -> {
                if (!pressed) {
                    viewer.board().clear();
                    pause = Pause.RUNNING;
                }
            }
        }
        return pause != Pause.RUNNING;
    }

    /** Les reglages qu'une touche change en cours de partie, et l'arme qu'on prend en main. */
    private void settings(Orders o) {
        MessageBoard board = viewer.board();
        if (o.nextCrosshair) {
            viewer.crosshairColour = (viewer.crosshairColour + 1) % Hud.CROSSHAIR_COLOURS;
        }
        if (o.toggleLights) {
            viewer.lights().movingLights = !viewer.lights().movingLights;
            board.send(Data.screenText("lumiere", viewer.lights().movingLights ? 1 : 0));
        }
        if (o.recallMessage) {
            board.recall();
        }
        if (o.toggleQuality) {
            viewer.painter().goodRender = !viewer.painter().goodRender;
            board.send(Data.screenText("qualite", viewer.painter().goodRender ? 0 : 1));
        }
        if (o.toggleSimpleWalls) {
            viewer.painter().forceSimpleWalls = !viewer.painter().forceSimpleWalls;
        }
        if (o.toggleView) {
            viewer.fullView(world, !viewer.view().fullScreen());
        }
        map(o);
        if (o.nextGun) {
            world.nextGun();
            showGunName();
        }
        if (o.gun >= 0 && world.objects.inventory.hasGun(o.gun)) {
            world.selectGun(o.gun);
            showGunName();
        }
    }

    private void map(Orders o) {
        AutoMap map = viewer.map();
        viewer.mapOn ^= o.toggleMap;
        if (o.mapX != 0 || o.mapZ != 0) {
            map.scroll(o.mapX, o.mapZ);
        }
        if (o.mapCentre) {
            map.centre();
        }
        if (viewer.mapOn) {
            if (o.mapZoomIn) {
                map.zoomIn();
            }
            if (o.mapZoomOut) {
                map.zoomOut();
            }
            if (o.mapTransparent) {
                map.toggleTransparent();
            }
        }
    }

    private void showGunName() {
        viewer.board().sendName(world.glf.gun(world.gun).name());
    }

    /** Une image de jeu. */
    private void jouer(Orders o, boolean dessiner) {
        MessageBoard board = viewer.board();
        board.tick();
        settings(o);
        world.frame(o.play);
        for (Messages.Message m : world.messages.drain()) {
            if (m.isName()) {
                board.sendName(m.text());
            } else {
                board.send(m.text());
            }
        }

        PlayerSim player = world.player;
        // La dematerialisation se consomme une unite par image, zone de sortie ou non.
        int shimmer = world.shimmerStep();
        if (player.zone >= 0) {
            int x = player.xOff >> 16;
            int z = player.zOff >> 16;
            // Regarder derriere soi : un demi-tour, et l'arme ne se voit plus.
            int angle = o.lookBehind ? player.angPos ^ HALF_TURN : player.angPos;
            viewer.lookBehind = o.lookBehind;
            if (dessiner) {
                viewer.draw(world, x, z, player.zone, angle, player.yOff);
            }
            viewer.sound(world, x, z, angle);
            if (dessiner) {
                viewer.overlay(world, shimmer);
            }
        }
        if (world.finished) {
            outcome = campaign.endLevel();
            viewer.endMusic(outcome == Campaign.Outcome.WON
                    ? Data.wellDone() : Data.gameOver());
            phase = Phase.ENDING;
        }
    }

    /** L'image est figee, la musique va jusqu'au bout. */
    private void finir() {
        if (viewer.endMusicFrame()) {
            // Le seizieme niveau gagne ($40c416) : l'epilogue.
            if (outcome == Campaign.Outcome.WON && campaign.level() == Campaign.LEVELS) {
                epilogue = new Epilogue();
                viewer.epilogueMusic();
                phase = Phase.EPILOGUE;
                return;
            }
            phase = Phase.OVER;
        }
    }

    /** La couleur d'un rang, dans la palette qui vaut pour la phase courante. */
    public int argb(int rang) {
        if (phase == Phase.EPILOGUE) {
            return epilogue.argb(rang);
        }
        return 0xFF000000 | palette().at(rang);
    }

    /** L'ecran a montrer ; pendant l'epilogue, deux fois plus fin ({@link #fine}). */
    public byte[] pixels() {
        if (phase == Phase.EPILOGUE) {
            return epilogue.pixels();
        }
        return viewer.shown().pixels();
    }

    /** Vrai quand l'ecran compte deux pixels la ou le jeu n'en a qu'un. */
    boolean fine() {
        return phase == Phase.EPILOGUE;
    }

    public int height() {
        return Screen.HEIGHT;
    }

    public int width() {
        return Screen.WIDTH;
    }
}
