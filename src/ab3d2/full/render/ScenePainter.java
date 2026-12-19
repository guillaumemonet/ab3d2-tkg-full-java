package ab3d2.full.render;

import static ab3d2.full.M68k.s16;

import ab3d2.full.SinCos;
import ab3d2.full.defs.Database;
import ab3d2.full.level.FloorTexture;
import ab3d2.full.level.Level;
import ab3d2.full.level.ShadeTable;
import ab3d2.full.level.SpriteSheet;
import ab3d2.full.level.TextureMaps;
import ab3d2.full.level.VectorModel;
import ab3d2.full.level.WaterFrames;
import ab3d2.full.level.WallTexture;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Le peintre : il execute ce que {@link Scene} decide.
 *
 * <p>{@link Scene} marche les secteurs, resserre les fenetres et ordonne les commandes, mais
 * ne touche pas un pixel. Celui-ci ne decide rien et les dessine tous. C'est la premiere fois
 * que le rendu de ce portage tourne en entier plutot que morceau par morceau.
 *
 * <h2>Les trois facons d'etre une chose</h2>
 *
 * <p>{@link Appearance} dit laquelle, et le peintre en sert deux. Un SPRITE passe par
 * {@link Bitmap} puis {@link BitmapPaint}, dans sa boucle simple ou dans son melange additif.
 * Un MIROITEMENT passe par {@link Glare} puis {@link GlarePaint} — routine a part, table a
 * part. Un MODELE en trois dimensions n'a pas de voie ici : il est compte et passe.
 *
 * <h2>Ce qu'il ne dessine pas encore</h2>
 *
 * <p>Les modeles vectoriels, donc — et c'est la moitie de ce que le jeu montre. L'image
 * ECLAIREE non plus, dont la palette se construit a chaque image d'apres l'eclairage
 * directionnel.
 *
 * <p>Les murs se peignent tous par la voie SIMPLE. Le degrade de Gouraud attend les lumieres
 * dynamiques, et le jeu lui-meme retombe sur la voie simple quand les quatre coins s'accordent.
 */
public final class ScenePainter implements Scene.Painter {

    private final Screen screen;
    private final View view;
    private final Lights lights;
    private final List<WallTexture> walls;
    private final FloorTexture floors;
    private final ShadeTable shades;

    private final Wall wall;
    private final WallPaint wallPaint;
    private final GouraudWall gourWall;
    private final GouraudWallPaint gourWallPaint;
    private final Flat flat;
    private final FlatPaint flatPaint;
    private final Sky sky;
    private final Sprites sprites = new Sprites();
    private final Bitmap bitmap;
    private final BitmapPaint bitmapPaint;
    private final Glare glare;
    private final GlarePaint glarePaint;

    private final ModelPoints modelPoints;
    private final ModelParts modelParts = new ModelParts();
    private final ModelFace modelFace = new ModelFace();
    private final ModelEdges modelEdges = new ModelEdges();
    private final ModelPaint modelPaint = new ModelPaint();
    private final Map<VectorModel, Map<Integer, List<VectorModel.Face>>> parModele =
            new IdentityHashMap<>();

    private LitPalette litPalette;
    private IntFunction<VectorModel> modeles;
    private TextureMaps maps;
    private BrightRings rings;
    private int[] objectAngles;
    private int weapon = -1;

    /**
     * {@code Draw_ForceSimpleWalls_b} : le reglage joueur « eclairage simple ». Il force la voie
     * SIMPLE pour tous les pans, et MOYENNE les deux luminosites de chaque bout. Il vient de
     * {@code Prefs_SimpleLighting_b}, nul au depart.
     */
    public boolean forceSimpleWalls;

    /**
     * {@code draw_GouraudFlatsSelected_b} : le reglage joueur pour les SOLS. Il vaut  au
     * demarrage ({@code Hires:1933}), donc le degrade est la facon NORMALE de peindre un sol ;
     * l'eau, elle, l'eteint toujours.
     */
    public boolean gouraudFlats = true;

    private ObjectView objectView;
    private List<ObjectView.Thing> choses;
    private List<Bitmap.Thing> apparences;
    private IntFunction<SpriteSheet> feuilles;

    private int playerY;
    private int centreY;

    /** draw_WallYOffset_w : le calage vertical de la texture des murs. */
    private int wallYOffset;

    /**
     * Ce que les portes et les ascenseurs font aux murs qu'ils emportent.
     *
     * <p>{@link Deform#NONE} par defaut : une prise d'image statique et les harnais dessinent
     * le niveau tel que le fichier le decrit.
     */
    private Deform deform = Deform.NONE;

    /** La boucle pose ici l'etat des portes de l'image en cours. */
    public void deform(Deform d) {
        this.deform = d == null ? Deform.NONE : d;
    }
    private int angle;

    private int wallsDrawn;
    private int flatsDrawn;
    private int watersDrawn;
    private int skiesDrawn;
    private int thingsDrawn;
    private int glaresDrawn;
    private int thingsSkipped;
    private int litDrawn;
    private int modelsDrawn;
    private int modelFacesDrawn;
    private int offTable;
    private int wallStrips;
    private int gourWallsDrawn;
    private int flatSpans;

    /**
     * DIAG — les tranches de sol de l'image en cours, pour se comparer au portage.
     *
     * <p>Neuf nombres par tranche, dans l'ordre : la ligne, le bord gauche, la largeur, la
     * luminosite de depart, son pas, la tuile, la rangee d'ombrage du rendu plat, puis les
     * deux accumulateurs de texture — ou on lit, et de combien on avance.
     *
     * <p>C'est, aux noms pres, ce que {@code GourFloorPixels} releve de l'autre cote : la
     * tache {@code shot -Pgourspans} et {@code levelTest -PgourSpans} s'impriment pareil, et
     * se comparent ligne a ligne.
     */
    public final java.util.List<int[]> diagSpans = new java.util.ArrayList<>();

    /** Arme {@link #diagSpans} et {@link #diagFlatList}. */
    public boolean diagFlats;

    /**
     * DIAG — une ligne par SURFACE, la ou {@link #diagSpans} en donne une par tranche.
     *
     * <p>Dix nombres : l'offset du record, son genre, sa tuile, combien de tranches elle a
     * rendu, combien de fois elle est sortie des tables, puis son etendue — haut, bas, si
     * elle se dessine, sa premiere ligne balayee et leur nombre.
     *
     * <p>C'est ce qui dit, quand une surface manque a l'image, si elle a ete ECARTEE ou si
     * elle a bien ete balayee sans rien produire.
     */
    public final java.util.List<int[]> diagFlatList = new java.util.ArrayList<>();

    /**
     * DIAG — une ligne par PAN : {@code offset, secteur, premiere colonne, derniere,
     * deforme, haut, bas, origine de texture, degrade}.
     */
    public final java.util.List<int[]> diagWalls = new java.util.ArrayList<>();

    /**
     * @param screen le tampon ou tout se depose
     * @param view   la vue, deja tournee
     * @param lights les luminosites du moment
     * @param walls  les textures de murs du niveau
     * @param floors les tuiles de sol du niveau
     * @param shades la table des teintes
     * @param ripples les images de l'eau
     * @param water  l'animation de l'eau
     * @param sinCos la table de sinus
     * @param sky    le ciel, ou {@code null} si le niveau n'en a pas
     * @param iterations la table des pas du placage des murs
     * @param glf    la base de liaison, pour les tailles d'images
     */
    public ScenePainter(Screen screen, View view, Lights lights, List<WallTexture> walls,
            FloorTexture floors, ShadeTable shades, WaterFrames ripples, Water water,
            SinCos sinCos, Sky sky, int[] iterations, Database glf) {
        this.screen = screen;
        this.view = view;
        this.lights = lights;
        this.walls = walls;
        this.floors = floors;
        this.shades = shades;
        this.wall = new Wall(iterations);
        this.wallPaint = new WallPaint(screen);
        this.gourWall = new GouraudWall(iterations);
        this.gourWallPaint = new GouraudWallPaint(screen);
        this.flat = new Flat();
        this.flatPaint = new FlatPaint(screen);
        this.flatPaint.water(ripples, water, sinCos);
        this.sky = sky;
        ScaleTable echelles = new ScaleTable();
        this.bitmap = new Bitmap(glf, echelles);
        this.bitmapPaint = new BitmapPaint(screen);
        this.glare = new Glare(glf, echelles);
        this.glarePaint = new GlarePaint(screen);
        this.modelPoints = new ModelPoints(sinCos);
    }

    /**
     * Donne au peintre de quoi dessiner les CHOSES.
     *
     * <p>Les deux listes sont indexees par le rang de l'entite dans le niveau, et ont donc la
     * meme longueur que lui : c'est ce rang que le tri manipule, et une chose absente doit
     * garder sa place. Une chose dont l'apparence porte une demi-largeur NULLE n'est pas
     * dessinee — c'est la sortie que prend le jeu lui-meme, et c'est ce qui arrive a tout ce
     * que la simulation n'anime pas encore.
     *
     * @param objectView les points des choses, deja tournes
     * @param choses     ou chaque chose se trouve
     * @param apparences ce que chaque chose montre
     * @param feuilles   ou trouver une feuille de sprites par son rang
     */
    public void things(ObjectView objectView, List<ObjectView.Thing> choses,
            List<Bitmap.Thing> apparences, IntFunction<SpriteSheet> feuilles) {
        this.objectView = objectView;
        this.choses = choses;
        this.apparences = apparences;
        this.feuilles = feuilles;
    }

    /**
     * Donne au peintre de quoi dessiner les MODELES EN RELIEF.
     *
     * <p>Tant que ceci n'est pas fourni, une chose qui porte la marque du relief est
     * simplement comptee et laissee de cote.
     *
     * @param modeles ou trouver un modele par son rang
     * @param maps    le bloc de textures des modeles, commun a tout le jeu
     * @param rings   les anneaux d'eclairage, deja attaches au niveau et aux lumieres
     * @param angles  l'orientation de chaque chose, indexee par le rang de l'entite
     * @param weapon  le rang de l'entite qui porte l'arme du joueur, la seule qu'on dessine
     *                a profondeur nulle
     */
    public void models(IntFunction<VectorModel> modeles, TextureMaps maps, BrightRings rings,
            int[] angles, int weapon) {
        this.modeles = modeles;
        this.maps = maps;
        this.rings = rings;
        this.objectAngles = angles;
        this.weapon = weapon;
    }

    /**
     * Donne au peintre de quoi dessiner les images ECLAIREES.
     *
     * <p>Les anneaux d'eclairage viennent de {@link #models}, car ce sont les memes. Tant que
     * les deux ne sont pas fournis, une chose eclairee est comptee et laissee de cote.
     *
     * @param pals le constructeur de palette, qui refait la sienne a chaque sprite
     */
    public void lit(LitPalette pals) {
        this.litPalette = pals;
    }

    /**
     * Pose ce qui ne change pas d'une commande a l'autre.
     *
     * @param playerX l'oeil
     * @param playerZ l'oeil
     * @param playerY la hauteur de l'oeil, en virgule fixe comme le jeu la tient
     * @param angle   l'orientation du regard
     * @param sinCos  la table de sinus
     */
    public void eye(int playerX, int playerZ, int playerY, int angle, SinCos sinCos) {
        eye(playerX, playerZ, playerY, angle, sinCos, 0, 0);
    }

    /**
     * Le point de vue, le BALANCEMENT DU PAS compris.
     *
     * @param wobbleX de combien le pas deporte le point de vue, porte dans le plan du sol
     * @param wobbleZ idem, selon l'autre axe ; les deux s'ajoutent EN CROIX
     */
    public void eye(int playerX, int playerZ, int playerY, int angle, SinCos sinCos,
            int wobbleX, int wobbleZ) {
        this.playerY = playerY;
        // draw_WallYOffset_w (DrawDisplay, hires.s) : le calage VERTICAL de la texture des
        // murs sur la hauteur d oeil.
        //
        //   move.l Plr_YOff_l,d0 ; asr.l #8,d0 ; add.w #224,d0 ; and.w #255,d0
        //
        // Sans lui, la geometrie du mur reste en place mais son habillage GLISSE dessus des
        // que le joueur monte ou descend : les murs ont l air de suivre le personnage. Le
        // deux cent vingt-quatre est un  moins trente-deux  module deux cent cinquante-six,
        // qui recale l origine de la texture sur le haut du pan.
        this.wallYOffset = ((playerY >> 8) + 224) & 255;
        this.angle = angle;
        this.centreY = view.height() / 2;
        wallPaint.eye(0, view.height(), 0, view.fullScreen());
        gourWallPaint.eye(0, view.height(), 0, view.fullScreen());
        flat.eye(view, playerX, playerZ, playerY, wobbleX, wobbleZ,
                sinCos.sin(angle), sinCos.cos(angle), centreY, 0);
        flat.water(true);
        flat.clearWaterTint();
        flat.gouraud(gouraudFlats);
    }

    /**
     * Le FOND de ciel, pose avant tout le reste.
     *
     * <p>Il ne vient pas de la boucle des secteurs : la commande de ciel du flux d'habillage
     * existe, mais sur les quarante et un mille commandes relevees aux seize niveaux, elle
     * n'est JAMAIS emise. Le jeu dessine son ciel ailleurs — a l'endroit ou il installe le
     * secteur du joueur, d'apres l'octet que ce secteur porte. C'est donc le secteur ou l'on
     * SE TIENT qui decide s'il y a un ciel, pas celui qu'on regarde.
     *
     * @param zone le secteur du joueur
     */
    public void backdrop(int zone) {
        if (sky == null) {
            return;
        }
        sky.draw(screen, zone, angle, centreY, view.fullScreen());
        skiesDrawn++;
    }

    /**
     * Remet les comptes a zero : ce que {@link #tally()} dira ne vaudra que pour l'image qui
     * commence. Sans cet appel les comptes s'additionnent, ce qui ne sert qu'a une image unique.
     */
    public void beginFrame() {
        wallsDrawn = 0;
        flatsDrawn = 0;
        watersDrawn = 0;
        skiesDrawn = 0;
        thingsDrawn = 0;
        glaresDrawn = 0;
        thingsSkipped = 0;
        litDrawn = 0;
        modelsDrawn = 0;
        modelFacesDrawn = 0;
        offTable = 0;
        wallStrips = 0;
        gourWallsDrawn = 0;
        flatSpans = 0;
        diagSpans.clear();
        diagFlatList.clear();
        diagWalls.clear();
    }

    /** Combien de pans de l'image ont pris la voie du DEGRADE. */
    public int gouraudWalls() {
        return gourWallsDrawn;
    }

    /** Combien de pans, de surfaces, de plans d'eau et de ciels ont ete peints. */
    public String tally() {
        return wallsDrawn + " pans (" + wallStrips + " colonnes), "
                + flatsDrawn + " surfaces (" + flatSpans + " tranches), " + watersDrawn + " plans d'eau, " + skiesDrawn + " ciels, " + thingsDrawn + " choses, "
                + glaresDrawn + " miroitements, " + modelsDrawn + " modeles ("
                + modelFacesDrawn + " faces), " + litDrawn + " eclairees ("
                + thingsSkipped + " passees, " + gourWallsDrawn + " pans en degrade), "
                + offTable
                + " hors table";
    }

    @Override
    public void wall(Scene.Pass pass, Level.Wall commande) {
        // Une porte ou un ascenseur REECRIT le pan pendant qu'il bouge : on dessine la version
        // que la simulation vient d'arreter, pas celle du fichier.
        Level.Wall w = deform.apply(commande);
        WallTexture peau = w.texture() < walls.size() ? walls.get(w.texture()) : null;
        if (peau == null) {
            return;
        }
        // Les QUATRE coins. Le bas et le haut d'un meme bout ne se lisent pas au meme endroit :
        // le champ de luminosite du mur porte deux quartets, l'un pour chaque etage.
        int gauche = Scene.wallBright(lights, pass, w, false, false);
        int droite = Scene.wallBright(lights, pass, w, false, true);
        int gaucheHaut = Scene.wallBright(lights, pass, w, true, false);
        int droiteHaut = Scene.wallBright(lights, pass, w, true, true);

        // .check_corners de 1996 (source_4000/hireswall.s:2688-2693, exe $421d0a-$421d2c) : le
        // pan se peint en degrade des que le haut et le bas different, a l'un ou l'autre bout
        // (Rebuilt attendait un ecart de plus de deux). Le reglage « eclairage simple »
        // court-circuite le tri et MOYENNE les deux luminosites de chaque bout.
        if (System.getProperty("ab3d2.wallBrightLog") != null) {
            System.out.printf("[murB] zone=%d offset=%d tex=%d bl=%d br=%d tl=%d tr=%d%n",
                    pass.zone(), w.offset(), w.texture(),
                    s16(gauche - 300) * 2, s16(droite - 300) * 2,
                    s16(gaucheHaut - 300) * 2, s16(droiteHaut - 300) * 2);
        }
        boolean simple;
        if (forceSimpleWalls) {
            gauche = s16(s16(gauche + gaucheHaut) >> 1);     // add.w ; asr.w #1
            droite = s16(s16(droite + droiteHaut) >> 1);
            simple = true;
        } else {
            // cmp.w rightwallbright,d0 ; bne gottagour ; cmp.w leftwallbright,d0 ; bne gottagour
            simple = s16(droiteHaut) == s16(droite) && s16(gaucheHaut) == s16(gauche);
        }

        if (!simple) {
            gourWall.draw(view, w, playerY, centreY, pass.leftClip(), pass.rightClip(),
                    gauche, droite, gaucheHaut, droiteHaut, true);
            if (gourWall.outOfTable() > 0) {
                offTable++;                            // voir le pan simple : on peint quand meme
            }
            gourWallPaint.wall(w, peau, wallYOffset);
            for (GouraudWall.Strip st : gourWall.strips()) {
                gourWallPaint.paint(st);
                wallStrips++;
            }
            gourWallsDrawn++;
            if (diagFlats) {
                int a = -1;
                int b = -1;
                for (GouraudWall.Strip st : gourWall.strips()) {
                    if (a < 0) {
                        a = st.x();
                    }
                    b = st.x();
                }
                diagWalls.add(new int[] {w.offset(), pass.zone(), a, b,
                    w.bottom() != commande.bottom() ? 1 : 0,
                    w.top(), w.bottom(), w.textureY(), 1});
            }
            wallsDrawn++;
            return;
        }

        wall.draw(view, w, playerY, centreY, pass.leftClip(), pass.rightClip(), gauche, droite,
                true);
        if (wall.outOfTable() > 0) {
            // La table des pas ne couvre que 512 largeurs. Au-dela, l'original lit APRES elle —
            // ce qu'il y trouve n'est pas reproductible, mais il DESSINE. Ne rien dessiner
            // serait pire que tout : colle contre un mur, chacun de ses pans depasse la table,
            // et l'ecran devient NOIR. On peint donc l'extension que Wall.beyond calcule, et on
            // se contente de compter les cas.
            offTable++;
        }
        wallPaint.wall(w, peau, wallYOffset);
        int premiere = -1;
        int derniere = -1;
        for (Wall.Strip s : wall.strips()) {
            wallPaint.paint(s);
            if (premiere < 0) {
                premiere = s.x();
            }
            derniere = s.x();
            wallStrips++;
        }
        if (diagFlats) {
            diagWalls.add(new int[] {w.offset(), pass.zone(), premiere, derniere,
                w.offset() != commande.offset() || w.bottom() != commande.bottom() ? 1 : 0,
                w.top(), w.bottom(), w.textureY(), 0});
        }
        wallsDrawn++;
    }

    @Override
    public void flat(Scene.Pass pass, Level.Flat commande) {
        // Le plafond d'une porte et le plancher d'un ascenseur bougent : on dessine la hauteur
        // que la simulation vient d'arreter, pas celle du fichier.
        Level.Flat f = deform.apply(commande);
        flat.room(pass.topOfRoom(), pass.bottomOfRoom(), pass.bright(), pass.leftClip(),
                pass.rightClip(), pass.rootZone());
        flat.brights(lights.pointBrights(), Scene.flatBrightsAt(pass, f));
        boolean eau = f.kind() == Level.Surface.WATER;
        if (eau) {
            flatPaint.flat(f, null, shades);
            flat.draw(f);
        } else {
            flat.draw(f);
            flatPaint.flat(f, floors, shades);
        }
        if (flat.offTable() > 0) {
            offTable++;
            return;                                    // contour hors des tables
        }
        for (Flat.Span span : flat.spans()) {
            if (eau) {
                flatPaint.paintWater(span, flat.above());
            } else if (gouraudFlats) {
                // draw_zone_graph.s:421 : move.b draw_GouraudFlatsSelected_b,draw_UseGouraudFlats_b
                // pour un sol ou un plafond, et clr.b pour l'eau. La boucle texel est la meme
                // des deux cotes ; ce qui change est D'OU vient la rangee d'ombrage — d'un
                // pointeur fixe, ou de la luminosite qui avance a chaque pixel.
                flatPaint.paintGouraud(span);
            } else {
                flatPaint.paint(span);
            }
            flatSpans++;
            if (diagFlats) {
                diagSpans.add(new int[] {span.y(), span.left(),
                    span.right() - span.left(), span.leftBright(), span.brightSpeed(),
                    f.tile(), span.bright() * 512, span.texture(), span.step()});
            }
        }
        if (diagFlats) {
            diagFlatList.add(new int[] {f.offset(), f.kind().ordinal(), f.tile(),
                flat.spans().size(), flat.offTable(), flat.diagTop(), flat.diagBottom(),
                flat.diagDrawIt() ? 1 : 0, flat.diagFirst, flat.diagCount});
        }
        if (eau) {
            watersDrawn++;
        } else {
            flatsDrawn++;
        }
    }

    @Override
    public void objects(Scene.Pass pass, Level.Objects o) {
        if (choses == null) {
            thingsSkipped++;
            return;
        }
        // draw_TopY_3D_l / draw_BottomY_3D_l : le moment de la commande decide de quelle
        // tranche du secteur les choses ont le droit d'occuper.
        bitmap.view(view.fullScreen(), view.centreX(), centreY, playerY,
                pass.objectsTop(o.moment()), pass.objectsBottom(o.moment()),
                0, view.height(), pass.leftClip(), pass.rightClip());
        glare.view(view.fullScreen(), view.centreX(), centreY, playerY,
                pass.objectsTop(o.moment()), pass.objectsBottom(o.moment()),
                0, view.height(), pass.leftClip(), pass.rightClip());
        sprites.sort(choses, objectView, pass.zone(), pass.upper() ? 1 : 0,
                pass.leftClip(), pass.rightClip());
        for (int i = 0; i < sprites.count(); i++) {
            int rang = sprites.at(i);
            Bitmap.Thing quoi = apparences.get(rang);
            if (quoi.halfWidth() == Appearance.VECTOR_MARK) {
                // cmp.b #$ff,6(a0) : la marque du relief.
                model(pass, rang, quoi);
                continue;
            }
            if (quoi.halfWidth() == 0) {
                thingsSkipped++;                       // rien a montrer
                continue;
            }
            // tst.l ObjT_YPos_l(a0) ; blt draw_bitmap_glare : le signe du rang de feuille.
            if (quoi.glare()) {
                glare.clearOffTable();
                Glare.Placed lueur = glare.place(quoi, objectView);
                if (lueur == null) {
                    continue;
                }
                SpriteSheet ou = feuilles.apply(Glare.sheetOf(quoi.sheet()));
                if (ou == null) {
                    thingsSkipped++;
                    continue;
                }
                glarePaint.paint(lueur, ou, shades);
                glaresDrawn++;
                continue;
            }
            bitmap.clearOffTable();
            Bitmap.Placed pose = bitmap.place(quoi, objectView);
            if (pose == null) {
                continue;
            }
            SpriteSheet feuille = feuilles.apply(quoi.sheet() & 0x7FFF);
            if (feuille == null) {
                thingsSkipped++;
                continue;
            }
            if (pose.light()) {
                // tst.b draw_LightIt_b ; bne draw_bitmap_lighted
                if (litPalette == null || rings == null) {
                    thingsSkipped++;                   // l'eclairage n'a pas ete fourni
                    continue;
                }
                ObjectView.Thing ou = choses.get(rang);
                // draw_ResetAngleBrights, et non draw_CalcBrightRings : voir BrightRings.
                rings.clearOffTable();
                rings.reset(pass.zone(), ou.upper() != 0, ou.x(), ou.z());
                litPalette.build(rings.rings(), angle, pose.flip(), pose.bright(),
                        pose.lightPal(), feuille);
                bitmapPaint.paintLit(pose, feuille, litPalette);
                litDrawn++;
                continue;
            }
            if (pose.additive()) {
                bitmapPaint.paintAdditive(pose, feuille);
            } else {
                bitmapPaint.paint(pose, feuille);
            }
            thingsDrawn++;
        }
    }

    /**
     * Dessine un modele en relief (objdrawhires.s:1684, {@code draw_PolygonModel}).
     *
     * <p>Toute la chaine en une page : les anneaux d'eclairage du secteur, la grille seize par
     * seize qui en decoule, la rotation et la projection des points, le tri des parties en
     * profondeur, puis face par face le garde-fou, le dos tourne, la teinte, les bords et les
     * pixels.
     *
     * <p>Une chose dont la profondeur est NULLE est derriere l'oeil et ne se dessine pas —
     * sauf une seule, l'arme du joueur, que le jeu reconnait a sa place dans la table et
     * dessine a la profondeur un, au milieu de l'ecran plutot qu'au milieu de la vue.
     */
    private void model(Scene.Pass pass, int rang, Bitmap.Thing quoi) {
        if (modeles == null) {
            thingsSkipped++;                           // le relief n'a pas ete fourni
            return;
        }
        ObjectView.Thing ou = choses.get(rang);
        int depth = objectView.rotZ(ou.point());
        int milieu = centreY;
        if (depth == 0 && rang == weapon) {            // cmp.l #DRAW_VECTOR_NEAR_PLANE,a3
            depth = 1;                                 // move.w #1,d1
            milieu = Screen.FULL_HEIGHT / 2;           // move.w #FS_HEIGHT/2,...
        }
        if (depth <= 0) {                              // blt polybehind
            thingsSkipped++;
            return;
        }
        VectorModel modele = modeles.apply(quoi.sheet());
        if (modele == null || quoi.frame() >= modele.frames().size()) {
            thingsSkipped++;
            return;
        }
        rings.clearOffTable();
        rings.calc(pass.zone(), ou.upper() != 0, ou.x(), ou.z());  // draw_CalcBrightRings
        modelPoints.buildGrid(rings);                  // MYacross
        if (!modelPoints.project(modele, quoi.frame(), objectAngles[rang], angle,
                objectView.worldX(ou.point()), depth, quoi.height(), playerY,
                view.centreX(), milieu)) {
            thingsSkipped++;                           // no_more_parts : un point trop loin
            return;
        }
        modelParts.clearOverflow();
        if (!modelParts.sort(modele, quoi.frame(), modelPoints)) {
            thingsSkipped++;
            return;
        }
        Map<Integer, List<VectorModel.Face>> parDeplacement = parModele.computeIfAbsent(modele,
                m -> {
                    Map<Integer, List<VectorModel.Face>> t = new HashMap<>();
                    for (VectorModel.Part p : m.parts()) {
                        t.put(p.at(), p.faces());
                    }
                    return t;
                });
        int[] faceAngles = modele.frames().get(quoi.frame()).angles();
        int topClip = 0;
        int botClip = view.height();                   // draw_TopClip_w / draw_BottomClip_w
        for (int pi = 0; pi < modelParts.count(); pi++) {
            List<VectorModel.Face> faces = parDeplacement.get(modelParts.where(pi));
            if (faces == null) {
                continue;                              // une partie qui sort du modele
            }
            for (VectorModel.Face f : faces) {
                if (modelFace.sort(f, modelPoints) != ModelFace.SHOWN) {
                    continue;
                }
                modelEdges.start();
                modelEdges.lines(f, modelPoints, pass.leftClip(), pass.rightClip(),
                        f.gouraud());
                if (!modelEdges.clip(pass.leftClip(), pass.rightClip())) {
                    continue;
                }
                modelPaint.fill(modelEdges, ModelFace.kind(f), modelFace.texture(f),
                        modelFace.palette(f, faceAngles, objectAngles[rang], modelPoints,
                                rings),
                        maps, shades, screen, topClip, botClip);
                modelFacesDrawn++;
            }
        }
        modelsDrawn++;
    }

    @Override
    public void sky(Scene.Pass pass, Level.Sky s) {
        if (sky == null) {
            return;
        }
        sky.draw(screen, pass.zone(), angle, centreY, view.fullScreen());
        skiesDrawn++;
    }
}
