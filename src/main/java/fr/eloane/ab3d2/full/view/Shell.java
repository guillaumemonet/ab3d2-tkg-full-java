package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.intro.Intro;
import fr.eloane.ab3d2.full.sound.GameSound;
import fr.eloane.ab3d2.full.menu.MenuShell;
import fr.eloane.ab3d2.full.menu.Options;
import fr.eloane.ab3d2.full.render.Screen;
import fr.eloane.ab3d2.full.sim.Campaign;
import fr.eloane.ab3d2.full.sim.World;

import fr.eloane.kit.audio.ProTracker;
import fr.eloane.kit.audio.Speaker;

import fr.eloane.kit.net.LinkException;

import java.util.function.Supplier;

/**
 * LE JEU ENTIER, sans fenetre : le menu, la partie, et l'aller-retour entre les deux.
 *
 * <p>Une boucle qui ouvre le menu, attend qu'on choisisse {@code PLAY GAME}, joue un niveau, puis <b>revient au menu</b>. Le jeu ne passe
 * jamais directement d'un niveau au suivant — il repasse par le menu, ou le nom du niveau
 * d'apres s'affiche deja. Deux gestes pour continuer, et c'est ainsi depuis 1996.
 *
 * <p>Deux recopies encadrent chaque niveau, et toute la progression tient dans leur
 * dissymetrie : l'inventaire de la PARTIE est recopie dans celui du joueur AVANT, et le chemin
 * inverse n'est pris QUE si le niveau a ete fini. Voir {@link Campaign}.
 *
 * <h2>Deux palettes, pas une</h2>
 *
 * <p>Le menu et le jeu n'ont pas les memes couleurs. Le jeu lit la palette du niveau ; le menu
 * en CALCULE une, ou la teinte d'une flamme depend du fond qu'elle recouvre. Un octet d'ecran
 * ne veut donc pas dire la meme chose selon le mode, et c'est pourquoi {@link #argb(int)}
 * existe : l'appelant ne doit pas avoir a le savoir.
 */
public final class Shell {

    /** Ou l'on est. */
    public enum Mode {
        /** Dans le menu. */
        MENU,
        /** Le texte qui ouvre le niveau, avant d'y entrer. */
        STORY,
        /** L'intro des disquettes, avant le menu. */
        INTRO,
        /** En train de jouer. */
        GAME
    }

    private final Campaign campaign;
    private final MenuShell menu;

    private Session session;
    private final Story story = new Story();
    private Mode mode = Mode.MENU;

    /** Les reglages de rendu, poses par la ligne de commande et reposes a chaque niveau. */
    private boolean simpleWalls;
    private boolean gouraudFlats = true;
    private boolean music = true;

    private final fr.eloane.ab3d2.full.render.AutoMap map = new fr.eloane.ab3d2.full.render.AutoMap();

    private boolean fullView = true;

    /** La couleur du reticule : elle survit au changement de niveau. */
    private int crosshair = fr.eloane.ab3d2.full.render.Hud.CROSSHAIR_DEFAULT;

    /** Faux pour les images de rattrapage, qui avancent le jeu sans se dessiner. */
    private boolean dessiner = true;

    /** Une coquille muette : c'est ce que veulent les harnais. */
    public Shell() {
        this(() -> null);
    }

    /** @param sortie ouvre la sortie du son ; la plateforme la fournit */
    public Shell(Supplier<Speaker> sortie) {
        this.sortie = sortie;
        this.campaign = Campaign.start();
        this.menu = new MenuShell(campaign);
    }

    private final Supplier<Speaker> sortie;

    /** La sortie du son, la meme pour tous les niveaux ; null tant que le jeu est muet. */
    private Speaker speaker;

    /** Ouvre le son. A n'appeler qu'une fois. */
    public boolean openSound() {
        speaker = sortie.get();
        return speaker != null;
    }

    public void simpleWalls(boolean on) {
        simpleWalls = on;
    }

    public void gouraudFlats(boolean on) {
        gouraudFlats = on;
    }

    public void music(boolean on) {
        music = on;
    }

    /**
     * Dessine-t-on la prochaine image ? Quand plusieurs tops se sont ecoules depuis le pas
     * precedent, le jeu avance d'autant d'images, et seule la derniere se dessine
     * ({@link KitGame}).
     */
    public void draw(boolean on) {
        dessiner = on;
    }

    public Mode mode() {
        return mode;
    }

    public Campaign campaign() {
        return campaign;
    }

    /** Le niveau en cours, ou {@code null} si l'on est dans le menu. */
    public Session session() {
        return session;
    }

    /** Les reglages du joueur. */
    public Options options() {
        return menu.options();
    }

    /** Montre d'abord l'intro de 1996, si les disquettes la portent. */
    public void playIntro() {
        intro = new Intro();
        if (!intro.showing()) {
            intro = null;
            return;
        }
        mode = Mode.INTRO;
        if (speaker != null && music) {
            introMusic = GameSound.tracker(intro.music(), speaker.mixer().paula());
        }
    }

    private void introFrame(boolean skip) {
        if (!intro.frame(skip)) {
            if (introMusic != null) {
                introMusic.stop();
            }
            introMusic = null;
            intro = null;
            mode = Mode.MENU;
        } else if (introMusic != null && intro.musicStarts()) {
            introMusic.start();
        }
        if (speaker != null) {
            speaker.step();
        }
    }

    private Intro intro;
    private ProTracker introMusic;

    /** L'image de l'intro, deja en couleurs : elle en a plus de deux cent cinquante-six. */
    public int[] introPicture() {
        return intro.argb();
    }

    /** Saute le menu et lance tout de suite un niveau : c'est ce que fait {@code -Plevel}. */
    public void playNow(int niveau) {
        campaign.goTo(niveau);
        lancer();
    }

    /** Une image, l'intention du joueur et les gestes du menu donnes un par un. */
    public void frame(World.Input in, boolean haut, boolean bas, boolean ok, boolean back,
            int rawKey) {
        Orders o = new Orders();
        o.play.copyFrom(in);
        o.up = haut;
        o.down = bas;
        o.ok = ok;
        o.back = back;
        o.rawKey = rawKey;
        frame(o);
    }

    /** Une image. */
    public void frame(Orders o) {
        if (mode == Mode.INTRO) {
            introFrame(o.skip);
            return;
        }
        if (mode == Mode.MENU) {
            menu.frame(o.up, o.down, o.ok, o.rawKey);
            switch (menu.outcome()) {
                case PLAY -> lancer();
                case MASTER, SLAVE -> meet(menu.outcome() == MenuShell.Outcome.MASTER);
                default -> leaveLobby();
            }
            return;
        }
        if (mode == Mode.STORY) {
            if (!story.frame(o.ok || o.play.fire)) {
                entrer();
            }
            return;
        }
        if (mode != Mode.GAME || session == null) {
            return;
        }
        session.frame(o, dessiner);
        if (session.done()) {
            // L'inventaire n'est emporte que si le niveau a ete fini, puis le seizieme ramene au
            // premier, et l'on revient au menu.
            boolean two = session.two();
            if (!two) {
                campaign.carryInventory();
                campaign.wrapIfFinished();
            }
            LinkException.Reason lost = session.lost();
            int won = session.wonTogether();
            crosshair = session.viewer().crosshairColour;
            fullView = session.viewer().view().fullScreen();
            session.closeSound();
            session = null;
            mode = Mode.MENU;
            menu.reopen();
            if (won >= 0) {
                menu.nextLevel(won);
            }
            if (lost != null) {
                menu.notice(reason(lost));
            }
        }
    }

    // ------------------------------------------------- a deux

    private Lobby lobby;
    private AutoCloseable hold;
    private Supplier<AutoCloseable> radio = () -> null;

    /** @param open ce que la plateforme doit tenir ouvert pour que l'autre joueur trouve le maitre */
    public void radio(Supplier<AutoCloseable> open) {
        radio = open;
    }

    /** Cherche l'autre joueur, une image de menu apres l'autre. */
    private void meet(boolean master) {
        Match match;
        try {
            if (lobby == null) {
                hold = master ? radio.get() : null;
                lobby = master ? Lobby.host(menu.masterLevel(), menu.coop()) : Lobby.join();
            }
            match = lobby.poll();
        } catch (LinkException e) {
            leaveLobby();
            menu.notice(reason(e.reason()));
            return;
        }
        if (match != null) {
            leaveLobby();
            enter(new Session(match, speaker));
        } else if (lobby.incompatible()) {
            leaveLobby();
            menu.notice(reason(LinkException.Reason.INCOMPATIBLE));
        }
    }

    private void leaveLobby() {
        if (lobby != null) {
            lobby.close();
            lobby = null;
        }
        if (hold != null) {
            try {
                hold.close();
            } catch (Exception e) {
                System.err.println("[2 joueurs] " + e.getMessage());
            }
            hold = null;
        }
    }

    private static String reason(LinkException.Reason why) {
        return switch (why) {
            case PEER_LEFT -> "  THE OTHER PLAYER  \n   LEFT THE GAME    ";
            case INCOMPATIBLE -> "  THE OTHER PLAYER  \nHAS ANOTHER VERSION ";
            default -> "     CONNECTION     \n        LOST        ";
        };
    }

    /** Aucun top n'est du : une partie a deux peut quand meme attendre des nouvelles de l'autre. */
    boolean idle() {
        return mode == Mode.GAME && session != null && session.catchUp();
    }

    /**
     * {@code Game_Begin} : on quitte le menu pour le niveau courant.
     *
     * <p>Le recit vient D'ABORD. Sur l'Amiga il tenait l'ecran pendant que la disquette
     * chargeait ; ici le chargement ne prend rien, alors on le fait apres — ce qui revient au
     * meme pour qui regarde, et evite de monter un niveau qu'on va peut-etre quitter.
     */
    private void lancer() {
        if (story.begin(campaign.level())) {
            mode = Mode.STORY;
            return;
        }
        entrer();
    }

    /** Le niveau lui-meme, une fois le recit passe. */
    private void entrer() {
        enter(new Session(campaign, speaker));
    }

    private void enter(Session opened) {
        session = opened;
        session.viewer().simpleWalls(simpleWalls);
        session.viewer().gouraudFlats(gouraudFlats);
        session.viewer().crosshairColour = crosshair;
        session.viewer().map(map);
        session.viewer().fullView(session.world(), fullView);
        session.viewer().playMusic = music;
        mode = Mode.GAME;
    }

    /** Vrai pour le recit et l'epilogue : l'ecran compte deux pixels la ou le jeu n'en a qu'un. */
    boolean fine() {
        return mode == Mode.STORY || mode == Mode.GAME && session != null && session.fine();
    }

    /** La ligne de messages, ou {@code null} s'il n'y a pas de partie a l'ecran. */
    MessageBoard messages() {
        return mode == Mode.GAME && session != null && !session.fine() ? session.viewer().board() : null;
    }

    /** L'ecran a montrer, un octet par pixel. */
    public byte[] pixels() {
        if (mode == Mode.STORY) {
            return story.pixels();
        }
        return mode == Mode.GAME && session != null ? session.pixels() : menu.pixels();
    }

    /** La couleur d'un rang, dans la palette qui vaut pour le mode courant. */
    public int argb(int rang) {
        if (mode == Mode.STORY) {
            return story.argb(rang);
        }
        if (mode == Mode.GAME && session != null) {
            return session.argb(rang);
        }
        return 0xFF000000 | menu.palette().at(rang, menu.fade());
    }

    /** Le recit, pour qui veut le prendre en image. */
    public Story story() {
        return story;
    }

    public int width() {
        return Screen.WIDTH;
    }

    public int height() {
        return Screen.HEIGHT;
    }
}
