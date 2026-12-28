package ab3d2.full.sound;

import ab3d2.full.Data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import fr.eloane.kit.audio.Module;
import fr.eloane.kit.audio.Paula;
import fr.eloane.kit.audio.ProTracker;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/**
 * Verifie que LE LECTEUR DU KIT joue la musique du jeu comme le jeu, image par image.
 *
 * <p>On joue mille images et plus — tout le morceau y passe — et on compare apres chacune la
 * position, la periode et le volume de chaque canal. L'echantillon, son depart et sa boucle se
 * jugent au SON : l'onde que l'oracle fait attendre est calculee a part, et doit etre celle que
 * la puce du kit rend.
 *
 * <p>Le lecteur du jeu n'est pas un Protracker complet, et celui du kit en est un. Ils ne
 * different que sur des effets que les deux modules du jeu n'emploient pas : on le verifie
 * ({@link #EFFETS_SURS}), et l'on ne rejoue des modules FABRIQUES que ceux qui s'y tiennent.
 */
public final class MusicCheck {

    /** La frequence du rendu : neuf cent soixante echantillons par image. */
    private static final int RATE = 48000;
    private static final int PAR_IMAGE = RATE / 50;

    /** Le jeu lit sa premiere ligne a la sixieme image, le kit des la premiere. */
    private static final int AVANCE = 5;

    /** Les effets ou les deux lecteurs s'accordent : saut, volume, vitesse. */
    private static final Set<Integer> EFFETS_SURS = Set.of(0x0, 0xB, 0xC, 0xF);

    /** Les modules fabriques que le kit joue autrement que le jeu, et pourquoi. */
    private static final Map<Integer, String> DIFFERENTS = Map.of(
            2, "vibrato : deux fois plus ample dans le jeu",
            3, "fondu de volume : le jeu ne part pas du volume pose par l'effet C",
            4, "vitesse au-dela de trente et un : le jeu la plafonne, le kit y lit un tempo",
            5, "reglage fin : le jeu l'ajoute au volume et l'ignore dans la hauteur",
            6, "sauts : le jeu ne suit que ceux des voix qu'il joue, et deux s'annulent",
            7, "glissando vers une periode hors gamme : le kit vise la note voisine",
            8, "fin de motif : le jeu tient compte de la parite des ruptures",
            9, "glissando au-dela de la derniere note : la periode deborde dans le jeu");

    /**
     * Les deux morceaux joues d'un bout a l'autre, plus loin que l'oracle : leur duree et leur
     * empreinte, relevees avec le lecteur porte du jeu, lui-meme verifie contre l'oracle.
     */
    private static final int DUREE_NIVEAU = 49152;
    private static final long EMPREINTE_NIVEAU = 981941792436405760L;
    private static final int DUREE_FIN = 476;
    private static final long EMPREINTE_FIN = -451812414966464976L;

    private MusicCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.music", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=musicplay");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }

        Path f = Data.asset("tkg2:music/packedtest");
        if (f == null || !Files.isRegularFile(f)) {
            System.out.println("module introuvable");
            System.exit(1);
        }
        byte[] module = Files.readAllBytes(f);
        if (module.length != root.get("moduleLength").getAsInt()) {
            System.out.printf("module de %d octets, l'oracle en donne %d%n", module.length,
                    root.get("moduleLength").getAsInt());
            System.exit(1);
        }

        int ecarts = 0;
        int images = 0;
        ecarts += effets("le morceau du jeu", module);
        ecarts += effets("la musique de fin", Data.wellDone());
        ecarts += serie("le morceau du jeu, une voix", module, false,
                root.getAsJsonArray("single"));
        images += root.getAsJsonArray("single").size();
        ecarts += serie("le morceau du jeu, quatre voix", module, true,
                root.getAsJsonArray("all"));
        images += root.getAsJsonArray("all").size();
        ecarts += entier("le morceau du jeu", module, false, DUREE_NIVEAU, EMPREINTE_NIVEAU);
        ecarts += entier("la musique de fin", Data.wellDone(), true, DUREE_FIN, EMPREINTE_FIN);

        JsonArray faits = root.getAsJsonArray("made");
        int rejoues = 0;
        for (int i = 0; i < faits.size(); i++) {
            if (DIFFERENTS.containsKey(i)) {
                System.out.printf("module %d non rejoue — %s%n", i, DIFFERENTS.get(i));
                continue;
            }
            rejoues++;
            JsonObject c = faits.get(i).getAsJsonObject();
            byte[] m = java.util.Base64.getDecoder().decode(c.get("module").getAsString());
            ecarts += serie("module " + i + ", une voix", m, false,
                    c.getAsJsonArray("single"));
            ecarts += serie("module " + i + ", quatre voix", m, true,
                    c.getAsJsonArray("all"));
            images += c.getAsJsonArray("single").size() + c.getAsJsonArray("all").size();
        }

        System.out.printf("%n%d etats compares sur %d morceaux, %d ecart(s) -> %s%n",
                images, 1 + rejoues, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    /** Un module du jeu ne doit rien employer que le kit joue autrement. */
    private static int effets(String nom, byte[] octets) throws IOException {
        Module module = Module.read(octets);
        int ecarts = 0;
        for (int i = 1; i < module.samples.length; i++) {
            ecarts += eq(nom + " : reglage fin de l'echantillon " + i,
                    module.samples[i].finetune, 0);
        }
        for (int motif = 0; motif < module.numPatterns; motif++) {
            for (int k = 0; k < Module.ROWS * Module.CHANNELS; k++) {
                int commande = module.cell(motif, k / Module.CHANNELS, k % Module.CHANNELS) & 0xFFF;
                int effet = commande >> 8;
                boolean arpege = effet == 0 && commande != 0;
                boolean tempo = effet == 0xF && (commande & 0xFF) > 0x1F;
                if (!EFFETS_SURS.contains(effet) || arpege || tempo) {
                    ecarts += eq(nom + ", motif " + motif + " : effet inattendu", commande, 0);
                }
            }
        }
        // Le jeu fait taire les quatre premiers octets de chaque echantillon, le kit non.
        ecarts += eq(nom + " : tetes d'echantillon deja muettes",
                Arrays.equals(octets, muet(octets)) ? 1 : 0, 1);
        return ecarts;
    }

    /** Joue un morceau jusqu'a son retour au debut, sans le rendre : periodes et volumes. */
    private static int entier(String nom, byte[] module, boolean toutes, int duree,
            long attendue) {
        Paula paula = new Paula(RATE);
        ProTracker lecteur = lecteur(module, toutes, paula);
        lecteur.start();
        long empreinte = 0;
        int image = 0;
        while (image <= duree) {
            lecteur.tick();
            if (lecteur.loops() > 0) {
                break;
            }
            for (int c = 0; c < 4; c++) {
                if (paula.channel(c).blocks() > 0) {
                    empreinte = empreinte * 131 + paula.channel(c).period();
                    empreinte = empreinte * 131 + paula.channel(c).volume();
                }
            }
            image++;
        }
        return eq(nom + " : duree", image, duree)
                + eqLong(nom + " : empreinte", empreinte, attendue);
    }

    /** Le lecteur que le jeu emploie, avec toutes les voix ou la seule premiere. */
    private static ProTracker lecteur(byte[] module, boolean toutes, Paula paula) {
        ProTracker lecteur = GameSound.tracker(module, paula);
        if (!toutes) {
            for (int c = 1; c < 4; c++) {
                lecteur.lend(c);
            }
        }
        return lecteur;
    }

    /** Ce qu'un canal devrait jouer, d'apres les seuls releves de l'oracle. */
    private static final class Attendu {
        private final byte[] ondes;
        private final int vide;
        private boolean lance;
        private double position;
        private int fin;

        Attendu(byte[] ondes, int vide) {
            this.ondes = ondes;
            this.vide = vide;
        }

        /** Les echantillons d'une image, ajoutes a {@code sortie}. */
        void image(JsonObject canal, boolean note, float[] sortie) {
            if (note) {
                lance = true;
                position = depart(canal.get("segLc").getAsInt());
                fin = (int) position + 2 * canal.get("segLen").getAsInt();
            }
            if (!lance) {
                return;
            }
            double pas = Paula.PAL_CLOCK / canal.get("per").getAsInt() / RATE;
            int volume = canal.get("vol").getAsInt();
            int boucle = depart(canal.get("lc").getAsInt());
            int longueur = 2 * canal.get("len").getAsInt();
            for (int i = 0; i < PAR_IMAGE; i++) {
                sortie[i] += ondes[(int) position] * volume / 16384f;
                position += pas;
                if (position >= fin) {
                    position = boucle + (position - fin) % longueur;
                    fin = boucle + longueur;
                }
            }
        }

        /** L'oracle note moins deux le depart de l'echantillon vide. */
        private int depart(int oracle) {
            return oracle == -2 ? vide : oracle;
        }
    }

    private static int serie(String nom, byte[] module, boolean toutes, JsonArray pas) {
        byte[] muet = muet(module);
        Paula paula = new Paula(RATE).crossfeed(0);
        ProTracker lecteur = lecteur(muet, toutes, paula);
        lecteur.start();

        int ecarts = 0;
        byte[] ondes = Arrays.copyOf(muet, module.length + 8);
        Attendu[] attendus = new Attendu[4];
        for (int c = 0; c < 4; c++) {
            attendus[c] = new Attendu(ondes, module.length);
        }
        float[] rendu = new float[2 * PAR_IMAGE];
        for (int i = 0; i < pas.size(); i++) {
            JsonObject c = pas.get(i).getAsJsonObject();
            int image = c.get("frame").getAsInt();
            String quoi = nom + ", image " + image;
            if (c.has("moduleHash")) {
                long somme = 0;
                for (int k = 0; k < module.length; k++) {
                    somme = somme * 131 + ondes[k];
                }
                ecarts += eqLong(quoi + " : signature du module", somme,
                        c.get("moduleHash").getAsLong());
            }
            if (image < AVANCE) {
                continue;
            }
            Arrays.fill(rendu, 0);
            paula.mix(rendu, PAR_IMAGE);
            ecarts += eq(quoi + " : position", lecteur.position(), c.get("songpos").getAsInt());

            JsonArray canaux = c.getAsJsonArray("channels");
            JsonArray voix = c.getAsJsonArray("voices");
            boolean ligne = c.get("counter").getAsInt() == 0;
            float[][] cotes = new float[2][PAR_IMAGE];
            for (int ch = 0; ch < 4; ch++) {
                JsonObject k = canaux.get(ch).getAsJsonObject();
                JsonObject v = voix.get(ch).getAsJsonObject();
                boolean note = ligne && (v.get("note").getAsInt() & 0xFFF) != 0
                        && (v.get("cmd").getAsInt() >> 8 & 0xF) != 3;
                boolean marche = (c.get("dmacon").getAsInt() >> ch & 1) != 0;
                ecarts += eq(quoi + " : canal " + ch + " lance",
                        paula.channel(ch).blocks() > 0 ? 1 : 0, marche ? 1 : 0);
                if (marche) {
                    ecarts += eq(quoi + " : canal " + ch + " periode",
                            paula.channel(ch).period(), k.get("per").getAsInt());
                    ecarts += eq(quoi + " : canal " + ch + " volume",
                            paula.channel(ch).volume(), k.get("vol").getAsInt());
                }
                attendus[ch].image(k, note, cotes[ch == 0 || ch == 3 ? 0 : 1]);
            }
            for (int k = 0; k < 2 * PAR_IMAGE; k++) {
                if (Math.abs(rendu[k] - cotes[k & 1][k >> 1]) > 1e-4) {
                    ecarts += eqFloat(quoi + " : onde, echantillon " + (k >> 1), rendu[k],
                            cotes[k & 1][k >> 1]);
                    break;
                }
            }
        }
        return ecarts;
    }

    /** Le module tel que le jeu le joue : quatre octets muets en tete de chaque echantillon. */
    private static byte[] muet(byte[] module) {
        byte[] muet = module.clone();
        int motifs = 0;
        for (int i = 0; i < 128; i++) {
            motifs = Math.max(motifs, module[952 + i] + 1);
        }
        int at = 1084 + motifs * 1024;
        for (int i = 0; i < 31; i++) {
            int entete = 20 + i * 30;
            int longueur = 2 * ((module[entete + 22] & 0xFF) << 8 | module[entete + 23] & 0xFF);
            if (longueur != 0) {
                Arrays.fill(muet, Math.min(at, module.length), Math.min(at + 4, module.length),
                        (byte) 0);
            }
            at += longueur;
        }
        return muet;
    }

    private static int compte;

    private static int eqLong(String quoi, long mien, long oracle) {
        if (mien == oracle) {
            return 0;
        }
        if (compte < 15) {
            System.out.printf("    %s = %d, l'oracle dit %d%n", quoi, mien, oracle);
        }
        compte++;
        return 1;
    }

    private static int eqFloat(String quoi, float mien, float oracle) {
        if (compte < 15) {
            System.out.printf("    %s = %s, l'oracle fait attendre %s%n", quoi, mien, oracle);
        }
        compte++;
        return 1;
    }

    private static int eq(String quoi, int mien, int oracle) {
        if (mien == oracle) {
            return 0;
        }
        if (compte < 15) {
            System.out.printf("    %s = %d, l'oracle dit %d%n", quoi, mien, oracle);
        }
        compte++;
        return 1;
    }
}
