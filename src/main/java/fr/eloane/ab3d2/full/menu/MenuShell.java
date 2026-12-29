package fr.eloane.ab3d2.full.menu;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.defs.Database;
import fr.eloane.ab3d2.full.sim.Campaign;

/**
 * LA COQUILLE : ce que le menu fait quand on choisit quelque chose.
 *
 * <p>Chaque ligne choisie mene a une page ou a une action. On ne choisit pas son niveau : la ligne
 * de son nom n'est qu'une etiquette, et la valider lance la partie au niveau le plus avance atteint.
 *
 * <p>A deux, {@code PLAY GAME} ouvre une page d'attente que 1996 n'avait pas : son cable etait deja
 * branche. Le programme qui conduit la coquille cherche l'autre joueur jusqu'a ce qu'on la quitte.
 */
public final class MenuShell {

    /** Ce que la coquille demande au programme qui la conduit. */
    public enum Outcome {
        /** Rien encore : on est toujours dans le menu. */
        NONE,
        /** {@code PLAY GAME} : lancer la partie au niveau courant. */
        PLAY,
        /** La page d'attente est ouverte : chercher l'autre joueur, comme maitre ou comme esclave. */
        MASTER, SLAVE
    }

    /** Quelle page est ouverte. */
    private enum Page { CREDITS, MAIN, MASTER, SLAVE, KEYS_ONE, KEYS_TWO, LOAD, SAVE, NOTICE }

    private final MenuFire fire;
    private final MenuPalette palette;
    private final Menu menu;
    private final Campaign campaign;
    private final Options options;
    private final SaveSlots slots;
    private final Database glf;

    private Page page = Page.MAIN;

    /** Le menu ou les touches ramenent. */
    private Page keysFrom = Page.MAIN;

    /** Le niveau que le premier de deux joueurs propose. */
    private int masterLevel;

    /** Il propose le CO-OP plutot que le duel de 1996. */
    private boolean coop;

    private Outcome outcome = Outcome.NONE;

    /** Le tampon d'ecran : un octet par pixel, chaque octet un rang de la palette du menu. */
    private final byte[] pixels = new byte[MenuFire.WIDTH * MenuFire.HEIGHT];

    /** Un fondu prend dix-sept images : une d'attente, puis seize pas. */
    private static final int FADE_IMAGES = 17;
    private static final int FADE_SPEED = 16;
    private static final int FULL = 255;

    /** Le fondu courant, de zero a 255, et ce qu'il lui reste d'images ; zero, il est fini. */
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
        this.options = new Options(Data.saves());
        this.slots = new SaveSlots(Data.saves());
        // Les credits d'abord ; le menu vient apres eux, par un autre fondu.
        fadeIn(() -> { });
        openCredits();
        afterCredits = () -> fadeOut(this::reopen);
    }

    /** Ce qui suit les credits : au lancement un fondu, ensuite le menu principal. */
    private Runnable afterCredits;

    /** Rouvre le menu au lancement ou apres une partie : le principal, ou celui du jeu a deux. */
    public void reopen() {
        outcome = Outcome.NONE;
        fire.quench();
        if (page == Page.NOTICE) {
            fire.clearText();                          // l'attente d'avant la partie est finie
            masterLevel = 0;
            fadeIn(() -> openPage(noticeFrom));
        } else {
            fadeIn(this::openMain);
        }
    }

    private void fadeIn(Runnable next) {
        fadingIn = true;
        fade = 0;
        fadeLeft = FADE_IMAGES;
        afterFade = next;
    }

    private void fadeOut(Runnable next) {
        fadingIn = false;
        fade = FULL;
        fadeLeft = FADE_IMAGES;
        afterFade = next;
    }

    private void fadeFrame() {
        menu.idle(false);
        int steps = Math.max(0, FADE_IMAGES - fadeLeft - 1) * FADE_SPEED;
        fade = fadingIn ? steps : FULL - steps;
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

    /** Le niveau que le maitre propose. */
    public int masterLevel() {
        return masterLevel;
    }

    /** Vrai s'il propose le CO-OP. */
    public boolean coop() {
        return coop;
    }

    /** Un niveau gagne en CO-OP : le maitre propose le suivant. */
    public void nextLevel(int won) {
        masterLevel = (won + 1) % Campaign.LEVELS;
    }

    /** Montre un texte seul dans le feu, jusqu'a une touche. */
    public void notice(String text) {
        outcome = Outcome.NONE;
        openNotice(text);
        if (fadeLeft > 0) {
            afterFade = () -> { };                     // l'image se leve sur ce texte
        }
    }

    private void openNotice(String text) {
        if (page == Page.MASTER || page == Page.SLAVE) {
            noticeFrom = page;
        } else if (page != Page.NOTICE) {
            noticeFrom = Page.MAIN;
        }
        page = Page.NOTICE;
        fire.clearText();
        fire.print(text, 0, NOTICE_Y);
    }

    /** L'attente de l'autre joueur, que seule la touche Echap interrompt. */
    private void await(Outcome role) {
        openNotice(WAITING);
        outcome = role;
    }

    private void noticeFrame(boolean ok, int rawKey) {
        fire.frame();
        boolean waiting = outcome != Outcome.NONE;
        // Une manette n'a pas de touche Echap : son bouton arrive comme une validation sans touche.
        if (waiting ? rawKey == Keys.ESCAPE || ok && rawKey == Keys.NONE : ok || rawKey != Keys.NONE) {
            outcome = Outcome.NONE;
            openPage(noticeFrom);
        }
    }

    private static final String WAITING = "  WAITING FOR THE   \n    OTHER PLAYER    ";
    private static final int NOTICE_Y = 108;

    /** Le menu ou un de ces textes ramene. */
    private Page noticeFrom = Page.MAIN;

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
    public void frame(boolean haut, boolean bas, boolean valider, int rawKey) {
        if (fadeLeft > 0) {
            fadeFrame();
            return;
        }
        fade = FULL;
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
            if (--creditsLeft == 0 || haut || bas || valider || rawKey != Keys.NONE) {
                Runnable next = afterCredits;
                afterCredits = this::openMain;
                next.run();
            }
            return;
        }
        if (page == Page.NOTICE) {
            noticeFrame(valider || haut || bas, rawKey);
            return;
        }
        menu.frame(haut, bas, valider);
        if (menu.state() == Menu.State.CHOSEN) {
            choisir(menu.chosen());
        } else if (rawKey != Keys.NONE && !haut && !bas) {
            menu.wrong();
        }
    }

    // ------------------------------------------------- l'aiguillage

    private void choisir(int item) {
        switch (page) {
            case MAIN -> mainMenu(item);
            case MASTER -> masterMenu(item);
            case SLAVE -> slaveMenu(item);
            case KEYS_ONE -> keys(item, 0, Menus.KEYS_ONE, () -> openKeys(Page.KEYS_TWO, Menus.keysTwo()));
            case KEYS_TWO -> keys(item, Menus.KEYS_ONE, Menus.KEYS_TWO, () -> openPage(keysFrom));
            case LOAD -> load(item);
            case SAVE -> save(item);
            default -> openMain();
        }
    }

    private void mainMenu(int item) {
        switch (item) {
            case Menus.MAIN_TWO_PLAYERS -> {
                masterLevel = 0;
                openPage(Page.MASTER);
            }
            case Menus.MAIN_CONTROLS -> openKeys();
            case Menus.MAIN_CREDITS -> openCredits();
            case Menus.MAIN_LOAD -> refresh(() -> openSlots(Page.LOAD, Menus.load(),
                    Menus.LOAD_FIRST_LINE));
            case Menus.MAIN_SAVE -> refresh(() -> openSlots(Page.SAVE, Menus.save(),
                    Menus.SAVE_FIRST_LINE));
            default -> fadeOut(() -> outcome = Outcome.PLAY);   // PLAY GAME, et le nom du niveau
        }
    }

    private void masterMenu(int item) {
        switch (item) {
            case Menus.MASTER_TITLE -> openPage(Page.SLAVE);
            case Menus.MASTER_LEVEL -> {
                masterLevel = masterLevel + 1 < masterLevels() ? masterLevel + 1 : 0;
                redrawMaster();
            }
            case Menus.MASTER_MODE -> {
                coop = !coop;
                if (masterLevel >= masterLevels()) {
                    masterLevel = 0;
                }
                redrawMaster();
            }
            case Menus.MASTER_CONTROLS -> openKeys();
            default -> await(Outcome.MASTER);
        }
    }

    /** En duel, les niveaux deja atteints en solo ; en CO-OP, tous. */
    private int masterLevels() {
        return coop ? Campaign.LEVELS : campaign.level();
    }

    private void redrawMaster() {
        masterLines(menu.def());
        menu.redraw();
        menu.resume();
    }

    private void masterLines(MenuDef d) {
        d.line(Menus.MASTER_LEVEL, levelName(masterLevel));
        d.line(Menus.MASTER_MODE, coop ? Menus.COOP : Menus.DEATHMATCH);
    }

    private void slaveMenu(int item) {
        switch (item) {
            case Menus.SLAVE_TITLE -> openMain();
            case Menus.SLAVE_CONTROLS -> openKeys();
            default -> await(Outcome.SLAVE);
        }
    }

    /** Choisir une action, puis appuyer sur la touche voulue ; la derniere ligne quitte la page. */
    private void keys(int item, int first, int count, Runnable leave) {
        if (item >= count) {
            leave.run();
            return;
        }
        awaitingKey = first + item;
        menu.awaitKey(true);
        redrawKeys();
    }

    /** Le premier emplacement est celui d'une nouvelle partie, que porte la disquette. */
    private void load(int item) {
        if (item <= Menus.SLOTS) {
            slots.read(item, campaign.party());
            campaign.goTo(slots.level(item));
        }
        openMain();
    }

    private void save(int item) {
        if (item >= Menus.SLOTS) {                     // CANCEL
            openMain();
            return;
        }
        refresh(() -> {
            slots.write(item + 1, campaign.level(), campaign.party());
            openMain();
        });
    }

    // ------------------------------------------------- l'ouverture des pages

    /** Les credits : au lancement et depuis le menu, jusqu'a une touche ou dix secondes. */
    private void openCredits() {
        page = Page.CREDITS;
        creditsLeft = CREDITS_FRAMES;
        fire.clearText();
        fire.putCredits(Data.menu("credits_only.raw"));
    }

    /** Le menu s'eteint et se rallume : il le fait autour de chaque acces a la disquette. */
    private void refresh(Runnable next) {
        fadeOut(() -> {
            fire.quench();
            fadeIn(next);
        });
    }

    private void openMain() {
        openPage(Page.MAIN);
    }

    /** Un des trois menus d'ou l'on joue. */
    private void openPage(Page p) {
        MenuDef d = switch (p) {
            case MASTER -> Menus.master();
            case SLAVE -> Menus.slave();
            default -> Menus.main();
        };
        if (p == Page.MAIN) {
            d.line(Menus.MAIN_LEVEL_LINE, levelName(campaign.level()));
        } else if (p == Page.MASTER) {
            masterLines(d);
        }
        page = p;
        menu.open(d);
    }

    /** Les touches, depuis un de ces menus. */
    private void openKeys() {
        keysFrom = page;
        openKeys(Page.KEYS_ONE, Menus.keysOne());
    }

    private void openKeys(Page p, MenuDef d) {
        page = p;
        keyLines(d);
        menu.open(d);
    }

    /** Chaque emplacement montre le nom de son niveau. */
    private void openSlots(Page p, MenuDef d, int firstLine) {
        page = p;
        for (int i = 0; i < Menus.SLOTS; i++) {
            d.line(firstLine + i, levelName(slots.level(i + 1)));
        }
        menu.open(d);
    }

    /** Le nom d'un niveau, tel que la base le range : c'est elle qui le centre. */
    private String levelName(int level) {
        String name = glf.levels().get(level).name();
        return name.substring(0, Math.min(MenuDef.LINE, name.length()));
    }

    /** Reecrit la page des touches telle qu'elle est maintenant. */
    private void redrawKeys() {
        keyLines(menu.def());
        fire.clearText();
        menu.redraw();
    }

    /** Les lignes de touches, avec le glyphe de chacune. */
    private void keyLines(MenuDef d) {
        int first = page == Page.KEYS_ONE ? 0 : Menus.KEYS_ONE;
        int count = page == Page.KEYS_ONE ? Menus.KEYS_ONE : Menus.KEYS_TWO;
        for (int i = 0; i < count; i++) {
            // La touche qu'on attend ne s'affiche pas : c'est le signe qu'on attend.
            char key = awaitingKey == first + i ? ' ' : Keys.glyph(options.key(first + i));
            d.line(i, d.line(i).substring(0, Menus.KEY_COLUMN) + key + "  ");
        }
    }
}
