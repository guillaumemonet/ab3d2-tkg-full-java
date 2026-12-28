package ab3d2.full.menu;

import ab3d2.full.Data;
import ab3d2.full.defs.Database;
import ab3d2.full.sim.Campaign;
import ab3d2.full.sim.Inventory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * LA COQUILLE : ce que le menu fait quand on choisit quelque chose.
 *
 * <p>{@code game_ReadMainMenu} (controlloop.s:353) est une suite de comparaisons sur l'indice
 * choisi, et chacune mene a une page ou a une action. On la porte telle quelle — un aiguillage,
 * pas une table.
 *
 * <h2>On ne choisit pas son niveau</h2>
 *
 * <p>Regle de 1996 (exe $441830) : la ligne du nom du niveau n'est qu'une etiquette, et la valider
 * lance la partie au niveau le plus avance atteint. Les pages de niveaux etaient un ajout de
 * Rebuilt.
 */
public final class MenuShell {

    /** Ce que la coquille demande au programme qui la conduit. */
    public enum Outcome {
        /** Rien encore : on est toujours dans le menu. */
        NONE,
        /** {@code PLAY GAME} : lancer la partie au niveau courant. */
        PLAY,
        /** {@code EXIT}. */
        QUIT
    }

    /** Quelle page est ouverte. */
    private enum Page { CREDITS, MAIN, OPTIONS, KEYS_ONE, KEYS_TWO, LOAD, SAVE }

    private final MenuFire fire;
    private final MenuPalette palette;
    private final Menu menu;
    private final Campaign campaign;
    private final Options options;
    private final SaveSlots slots;
    private final Database glf;

    private Page page = Page.MAIN;
    private Outcome outcome = Outcome.NONE;

    /** Le tampon d'ecran : un octet par pixel, chaque octet un rang de la palette du menu. */
    private final byte[] pixels = new byte[MenuFire.WIDTH * MenuFire.HEIGHT];

    /** Un fondu prend dix-sept images : une d'attente, puis seize pas. */
    private static final int FADE_IMAGES = 17;
    private static final int FADE_SPEED = 16;

    /** Le fondu courant, de zero a 256, et ce qu'il lui reste d'images ; zero, il est fini. */
    private int fade;
    private int fadeLeft;
    private boolean fadingIn;

    /** Ce qui suit le fondu. */
    private Runnable afterFade;

    /** Dix secondes a cinquante images par seconde. */
    private static final int CREDITS_FRAMES = 500;

    private int creditsLeft;

    /** En attente d'une touche pour l'affecter a une action, ou -1. */
    private int awaitingKey = -1;

    public MenuShell(Campaign campaign) {
        this.campaign = campaign;
        this.glf = Data.database();
        this.fire = new MenuFire(Data.menu("back2.raw"), Data.menu("font16x16.raw2"), Data.menuSines());
        this.palette = new MenuPalette(Data.menu("back.pal"), Data.menu("firepal.pal2"),
                Data.menu("font16x16.pal2"));
        this.menu = new Menu(fire);
        Path racine = Data.saveDir();
        this.options = new Options(racine.resolve("prefs.cfg"));
        this.slots = new SaveSlots(racine.resolve("boot.dat"));
        // Les credits d'abord ; le menu vient apres eux, par un autre fondu.
        fadeIn(() -> { });
        openCredits();
        afterCredits = () -> fadeOut(this::reopen);
    }

    /** Ce qui suit les credits : au lancement un fondu, ensuite le menu principal. */
    private Runnable afterCredits;

    /** Rouvre le menu principal, au lancement et au retour d'une partie. */
    public void reopen() {
        outcome = Outcome.NONE;
        fire.quench();
        fadeIn(this::openMain);
    }

    private void fadeIn(Runnable next) {
        fadingIn = true;
        fade = 0;
        fadeLeft = FADE_IMAGES;
        afterFade = next;
    }

    private void fadeOut(Runnable next) {
        fadingIn = false;
        fade = 256;
        fadeLeft = FADE_IMAGES;
        afterFade = next;
    }

    private void fadeFrame() {
        menu.idle(false);
        int steps = Math.max(0, FADE_IMAGES - fadeLeft - 1) * FADE_SPEED;
        fade = fadingIn ? steps : 256 - steps;
        fadeLeft--;
        if (fadeLeft == 0) {
            afterFade.run();
        }
    }

    /** Les reglages du joueur, que la partie consulte. */
    public Options options() {
        return options;
    }

    public Outcome outcome() {
        return outcome;
    }

    /** La palette du menu : elle n'est pas celle du jeu. */
    public MenuPalette palette() {
        return palette;
    }

    /** Vrai quand le menu attend la touche a affecter a une action. */
    public boolean awaitingKey() {
        return awaitingKey >= 0;
    }

    /** Le fondu courant, a appliquer a la palette. */
    public int fade() {
        return fade;
    }

    /** L'ecran du menu, compose. */
    public byte[] pixels() {
        fire.composite(pixels);
        return pixels;
    }

    /**
     * Une image de menu.
     *
     * <p>Les commandes sont des FRONTS : le jeu lit l'octet de la touche puis le remet a zero,
     * donc une touche tenue n'agit qu'une fois.
     *
     * @param rawKey le code d'une touche fraichement enfoncee ({@link Keys}), ou {@link Keys#NONE} :
     *               pour l'affectation des commandes, ou n'importe quelle touche convient
     */
    public void frame(boolean haut, boolean bas, boolean valider, boolean annuler, int rawKey) {
        if (fadeLeft > 0) {
            fadeFrame();
            return;
        }
        fade = 256;
        if (awaitingKey >= 0) {
            menu.idle(true);
            if (rawKey != Keys.NONE) {
                options.key(awaitingKey, rawKey);
                awaitingKey = -1;
                menu.awaitKey(false);
                menu.resume();
                redrawKeys();
            }
            return;
        }
        if (page == Page.CREDITS) {
            fire.frame();
            if (--creditsLeft == 0 || haut || bas || valider || annuler || rawKey != Keys.NONE) {
                Runnable next = afterCredits;
                afterCredits = this::openMain;
                next.run();
            }
            return;
        }
        menu.frame(haut, bas, valider, annuler);
        if (menu.state() == Menu.State.CHOSEN) {
            choisir(menu.chosen());
        } else if (menu.state() == Menu.State.CANCELLED) {
            openMain();
        }
    }

    // ------------------------------------------------- l'aiguillage

    private void choisir(int item) {
        switch (page) {
            case MAIN -> mainMenu(item);
            case OPTIONS -> optionsMenu(item);
            case KEYS_ONE -> keys(item, Menus.KEYS_ONE.length, Page.KEYS_TWO, 0);
            case KEYS_TWO -> keys(item, Menus.KEYS_TWO.length, Page.MAIN,
                    Menus.KEYS_ONE.length);
            case LOAD -> load(item);
            case SAVE -> save(item);
            default -> openMain();
        }
    }

    /** {@code game_ReadMainMenu}. */
    private void mainMenu(int item) {
        switch (item) {
            case Menus.MAIN_PLAY, Menus.MAIN_LEVEL -> fadeOut(() -> outcome = Outcome.PLAY);
            case Menus.MAIN_CONTROLS -> open(Page.KEYS_ONE, Menus.keysOne());
            case Menus.MAIN_CREDITS -> openCredits();
            case Menus.MAIN_LOAD -> open(Page.LOAD, Menus.load(labels(1, Menus.SLOTS)));
            case Menus.MAIN_SAVE -> open(Page.SAVE, Menus.save(labels(1, Menus.SLOTS)));
            case Menus.MAIN_OPTIONS -> openOptions();
            case Menus.MAIN_EXIT -> outcome = Outcome.QUIT;
            // 1 PLAYER mene au menu a deux joueurs, qui n'est pas porte : on reste ici.
            default -> openMain();
        }
    }

    /** {@code customOptions} : chaque item retourne sa bascule, le dernier ramene. */
    private void optionsMenu(int item) {
        if (item == Menus.OPTION_BACK) {
            openMain();
            return;
        }
        options.toggle(item);
        openOptions();
    }

    /** {@code CHANGECONTROLS} : choisir une action, puis appuyer sur la touche voulue. */
    private void keys(int item, int combien, Page suivante, int premier) {
        if (item >= combien) {
            if (suivante == Page.MAIN) {
                openMain();
            } else {
                open(suivante, Menus.keysTwo());
            }
            return;
        }
        awaitingKey = premier + item;
        menu.awaitKey(true);
        redrawKeys();
    }

    private void load(int item) {
        if (item == 0) {                               // NEW GAME
            campaign.newGame();
            openMain();
            return;
        }
        if (item > Menus.SLOTS) {                      // CANCEL
            openMain();
            return;
        }
        Inventory inv = campaign.party();
        if (slots.used(item)) {
            slots.read(item, inv);
            campaign.goTo(slots.level(item));
        }
        openMain();
    }

    private void save(int item) {
        if (item >= Menus.SLOTS) {                     // CANCEL
            openMain();
            return;
        }
        slots.write(item + 1, campaign.level(), campaign.party());
        openMain();
    }

    // ------------------------------------------------- l'ouverture des pages

    /** Les credits : au lancement et depuis le menu, jusqu'a une touche ou dix secondes. */
    private void openCredits() {
        page = Page.CREDITS;
        creditsLeft = CREDITS_FRAMES;
        fire.clearText();
        fire.putCredits(Data.menu("credits_only.raw"));
    }

    private void openMain() {
        MenuDef d = Menus.main();
        d.line(Menus.MAIN_LEVEL_LINE, levelName());
        open(Page.MAIN, d);
    }

    private void openOptions() {
        MenuDef d = Menus.options();
        optionLines(d);
        open(Page.OPTIONS, d);
    }

    private void open(Page p, MenuDef d) {
        page = p;
        if (p == Page.KEYS_ONE || p == Page.KEYS_TWO) {
            keyLines(d);
        }
        menu.open(d);
    }

    /**
     * {@code game_SetMenuLevelName} : le nom du niveau courant, centre dans la ligne.
     *
     * <p>Le nom vient de la base de liaison, sur quarante octets ; l'original le recopie dans
     * la ligne du menu sans la redimensionner.
     */
    private String levelName() {
        Database.LevelInfo i = glf.levels().get(campaign.level());
        String nom = i.name().trim();
        int marge = Math.max(0, (20 - nom.length()) / 2);
        return " ".repeat(marge) + nom;
    }

    /** Les lignes de reglage, avec leur {@code Y} ou leur {@code N}. */
    private void optionLines(MenuDef d) {
        for (int i = 0; i < Options.COUNT; i++) {
            String base = Menus.OPTION_NAMES[i];
            StringBuilder b = new StringBuilder(base);
            while (b.length() < Menus.OPTION_COLUMN) {
                b.append(' ');
            }
            b.setLength(Menus.OPTION_COLUMN);
            b.append(options.on(i) ? 'Y' : 'N');
            d.line(Menus.OPTION_FIRST_LINE + i, b.toString());
        }
    }

    /** Reecrit la page des touches telle qu'elle est maintenant. */
    private void redrawKeys() {
        keyLines(menu.def());
        fire.clearText();
        menu.redraw();
    }

    /** Les lignes de touches, avec le glyphe de chacune. */
    private void keyLines(MenuDef d) {
        String[] noms = page == Page.KEYS_ONE ? Menus.KEYS_ONE : Menus.KEYS_TWO;
        int premier = page == Page.KEYS_ONE ? 0 : Menus.KEYS_ONE.length;
        for (int i = 0; i < noms.length; i++) {
            StringBuilder b = new StringBuilder(noms[i]);
            while (b.length() < Menus.OPTION_COLUMN) {
                b.append(' ');
            }
            b.setLength(Menus.OPTION_COLUMN);
            // La touche qu'on attend ne s'affiche pas : c'est le signe qu'on attend.
            b.append(awaitingKey == premier + i ? ' ' : Keys.glyph(options.key(premier + i)));
            d.line(i, b.toString());
        }
    }

    private List<String> labels(int premier, int combien) {
        List<String> l = new ArrayList<>(combien);
        for (int i = 0; i < combien; i++) {
            l.add(slots.label(premier + i));
        }
        return l;
    }
}
