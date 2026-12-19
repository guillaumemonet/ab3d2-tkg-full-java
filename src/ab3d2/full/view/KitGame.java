package ab3d2.full.view;

import ab3d2.full.defs.Database;
import ab3d2.full.render.Screen;
import ab3d2.full.sim.Inventory;
import ab3d2.full.sim.World;

import fr.eloane.kit.display.Button;
import fr.eloane.kit.display.Frame;
import fr.eloane.kit.display.Game;
import fr.eloane.kit.display.Geometry;
import fr.eloane.kit.display.Pad;

/**
 * LE JEU TEL QUE L'AFFICHE LE KIT du studio (amiga-port-kit), sur l'ordinateur comme sur le
 * telephone : {@link Shell} entre la manette logique du kit et l'image qu'il montre.
 *
 * <p>Le kit appelle {@link #step} cinquante fois par seconde, cale sur l'ecran, puis
 * {@link #frame} : c'est exactement le battement que tenaient le minuteur de la fenetre Swing et
 * le fil de la surface Android, et tous les compteurs du jeu sont en images de balayage. Les deux
 * appels viennent du meme fil, celui de l'affichage ; rien ici ne sait sur quelle plateforme il
 * tourne.
 *
 * <p>La manette logique (clavier, manettes, pad tactile) devient l'intention du joueur :
 *
 * <ul>
 *   <li>haut et bas avancent et reculent (et deplacent le curseur du menu), gauche et droite
 *       tournent — ou font des pas chasses quand le clavier tient MAJ ;</li>
 *   <li>FIRE tire, valide le menu et ecourte le recit ; FIRE2 actionne (les portes a cle) ;</li>
 *   <li>X court, Y passe a l'arme suivante, L et R font des pas chasses ;</li>
 *   <li>START recule dans le menu (ECHAP), SELECT saute.</li>
 * </ul>
 *
 * <p>Le clavier de l'ordinateur ajoute ce que la manette n'a pas : MAJ, ALT (ALT + ESPACE
 * saute), C (s'accroupir), ENTREE (valider), les chiffres des armes et la lettre frappee pour
 * l'affectation des commandes. Ces appels viennent du fil de l'affichage, comme {@link #step}.
 */
public final class KitGame implements Game {

    /** L'ecran du jeu : trois cent vingt sur deux cent cinquante-six, en basse resolution. */
    public static final Geometry GEOMETRY = Geometry.of(Screen.WIDTH, Screen.HEIGHT);

    /** De combien tourne une image tenue a gauche ou a droite, comme la fleche du clavier. */
    private static final int TOURNE = 60;

    /** Ce que le clavier tient en plus de la manette. */
    public static final int MAJ = 1;
    public static final int ALT = 2;
    public static final int ACCROUPI = 4;

    private final Shell shell;
    private final Runnable quitter;
    private final World.Input entree = new World.Input();
    private final int largeur;
    private final int haut;
    private final int[] rgb;

    private int tenues;
    private boolean valider;
    private int frappe;
    private int arme = -1;
    private boolean neuve;
    private boolean fini;

    /** Les tops de 50 Hz ecoules entre deux pas : voir {@link Cadence}. */
    private final Cadence cadence = new Cadence();

    /** Les fronts arrives pendant un pas sans top, gardes pour le pas suivant. */
    private boolean attenteHaut, attenteBas, attenteOk, attenteRetour;
    private int attenteFrappe;

    /**
     * @param quitter appele une fois, sur le fil de l'affichage, quand le menu demande a quitter
     */
    public KitGame(Shell shell, Runnable quitter) {
        this.shell = shell;
        this.quitter = quitter;
        this.largeur = shell.width();
        // Les DEUX CENT CINQUANTE-SIX lignes de l'ecran : les deux cent trente-deux premieres
        // sont la vue, le reste est le tableau de bord.
        this.haut = shell.height();
        this.rgb = new int[largeur * haut];
    }

    public Shell shell() {
        return shell;
    }

    /** Une touche de l'ordinateur sans bouton de manette : {@link #MAJ}, {@link #ALT}... */
    public void hold(int touche, boolean enfoncee) {
        tenues = enfoncee ? tenues | touche : tenues & ~touche;
    }

    /** ENTREE : valide, au prochain pas. */
    public void ok() {
        valider = true;
    }

    /** Le caractere frappe, pour l'affectation des commandes. */
    public void type(int c) {
        if (c >= 32 && c < 127) {
            frappe = Character.toUpperCase(c);
        }
    }

    /** Une arme demandee par son numero (zero pour la premiere). */
    public void weapon(int n) {
        arme = n;
    }

    @Override
    public void step(Pad pad) {
        if (fini) {
            return;
        }
        if (shell.mode() == Shell.Mode.QUIT) {
            fini = true;
            quitter.run();
            return;
        }
        lire(pad);
        if (pad.pressed(Button.Y)) {
            armeSuivante();
        }
        if (arme >= 0) {
            choisir(arme);
            arme = -1;
        }

        int santeAvant = sante();
        if (frappe != 0) {
            attenteFrappe = frappe;
        }
        frappe = 0;
        attenteOk |= valider || pad.pressed(Button.FIRE) || pad.pressed(Button.X);
        valider = false;
        attenteHaut |= pad.pressed(Button.UP);
        attenteBas |= pad.pressed(Button.DOWN);
        attenteRetour |= pad.pressed(Button.START);

        // Autant d'images de jeu que de tops ecoules sur l'horloge a 50 Hz : aucune si le pas
        // du kit arrive avant le top (waitfortop), jusqu'a quinze apres un a-coup (TempFrames).
        // Seule la derniere se dessine : l'ecran n'en montrerait pas davantage.
        int tops = cadence.due();
        if (tops == 0) {
            return;
        }
        for (int i = 0; i < tops && shell.mode() != Shell.Mode.QUIT; i++) {
            boolean premier = i == 0;
            shell.draw(i == tops - 1);
            shell.frame(entree, premier && attenteHaut, premier && attenteBas,
                    premier && attenteOk, premier && attenteRetour, premier ? attenteFrappe : 0);
        }
        shell.draw(true);
        attenteHaut = attenteBas = attenteOk = attenteRetour = false;
        attenteFrappe = 0;
        if (shell.mode() == Shell.Mode.GAME && sante() < santeAvant
                && shell.session() != null) {
            shell.session().viewer().board().push("touche : -" + (santeAvant - sante()),
                    MessageBoard.OTHER);
        }
        neuve = true;
    }

    /** La manette, et ce que le clavier tient en plus, deviennent l'intention du joueur. */
    private void lire(Pad pad) {
        boolean maj = (tenues & MAJ) != 0;
        boolean alt = (tenues & ALT) != 0;
        entree.forward = pad.up();
        entree.backward = pad.down();
        entree.stepLeft = pad.held(Button.L) || maj && pad.left();
        entree.stepRight = pad.held(Button.R) || maj && pad.right();
        entree.run = pad.held(Button.X);
        // ALT + ESPACE saute, ESPACE seul tire : c'est le clavier d'origine.
        entree.jump = pad.held(Button.SELECT) || alt && pad.fire();
        entree.duck = (tenues & ACCROUPI) != 0;
        entree.fire = pad.fire() && !alt;
        entree.action = pad.held(Button.FIRE2);
        entree.aim = 0;
        entree.turn = 0;
        if (!maj) {
            if (pad.left()) {
                entree.turn -= TOURNE;
            }
            if (pad.right()) {
                entree.turn += TOURNE;
            }
        }
    }

    /** La suivante des armes que le joueur possede. */
    private void armeSuivante() {
        if (shell.mode() != Shell.Mode.GAME || shell.session() == null) {
            return;
        }
        World monde = shell.session().world();
        int n = Inventory.NUM_ITEMS - Inventory.WEAPON_START;
        for (int i = 1; i <= n; i++) {
            int g = (monde.gun + i) % n;
            if (monde.objects.inventory.hasGun(g)) {
                choisir(g);
                return;
            }
        }
    }

    private void choisir(int n) {
        if (shell.mode() != Shell.Mode.GAME || shell.session() == null) {
            return;
        }
        World monde = shell.session().world();
        monde.gun = n;
        Database.Gun g = monde.glf.gun(monde.gun);
        shell.session().viewer().board().push("arme " + (monde.gun + 1) + " : "
                + (g == null ? "?" : g.name()), MessageBoard.OPTIONS);
    }

    private int sante() {
        return shell.session() == null ? 0 : shell.session().world().health();
    }

    /** Du tampon d'octets a des couleurs : un octet du jeu est un RANG, pas une teinte. */
    @Override
    public Frame frame() {
        if (neuve) {
            neuve = false;
            byte[] pixels = shell.pixels();
            for (int i = 0; i < rgb.length; i++) {
                rgb[i] = shell.argb(pixels[i] & 0xFF) & 0xFFFFFF;
            }
        }
        return new Frame(rgb, largeur, haut);
    }
}
