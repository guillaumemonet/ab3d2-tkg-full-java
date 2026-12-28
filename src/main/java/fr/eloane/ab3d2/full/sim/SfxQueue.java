package fr.eloane.ab3d2.full.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * File des bruitages demandes par la SIMULATION pendant une image.
 *
 * <p>L'identifiant, le drapeau et le numero d'echantillon RESTENT d'un bruit a l'autre :
 * plusieurs sites du jeu ne les posent pas tous et heritent de ce que le precedent y avait laisse.
 *
 * <h2>Trois facons de placer un bruit</h2>
 *
 * <p>La position que le moteur audio attend n'est pas celle du monde mais celle de la VUE, et
 * les sites du jeu l'obtiennent de trois manieres differentes :
 *
 * <ul>
 *   <li>{@link #at} : la position tournee que le RENDU a deja calculee pour cette chose.
 *       On garde ici les coordonnees du monde, et la couche d'affichage
 *       refait la meme rotation — c'est exactement la meme arithmetique, sur les memes
 *       nombres ;</li>
 *   <li>{@link #door} : une rotation ECRITE SUR PLACE par l'animation des portes, qui n'est pas
 *       tout a fait celle du rendu — sa profondeur RETRANCHE la ou l'autre ajoute, et elle ne
 *       corrige pas le rapport d'aspect. On garde donc le monde et la couche d'affichage
 *       applique cette rotation-la ;</li>
 *   <li>{@link #here} : les sites qui posent une position en dur, deja dans le repere de la
 *       vue — le joueur lui-meme, dont les bruits sont « sur » lui.</li>
 * </ul>
 */
public final class SfxQueue {

    /** Comment la position du bruit s'obtient. */
    public enum Place {
        /** Deja dans le repere de la vue. */
        VIEW,
        /** Un point du monde, tourne comme le rendu tourne les choses. */
        WORLD,
        /** Un point du monde, tourne comme l'animation des portes le fait. */
        DOOR
    }

    /** Un bruitage demande, avec tout ce que le jeu avait pose avant d'appeler. */
    public static final class Event {
        public final int num;
        public final int vol;
        public final int id;
        public final boolean notIfPlaying;
        public final Place place;
        public final int x;
        public final int z;

        Event(int num, int vol, int id, boolean notIfPlaying, Place place, int x, int z) {
            this.num = num;
            this.vol = vol;
            this.id = id;
            this.notIfPlaying = notIfPlaying;
            this.place = place;
            this.x = x;
            this.z = z;
        }
    }

    private final List<Event> events = new ArrayList<>();

    /**
     * Identifiant de la source, sur seize bits. Il reste d'un bruit a l'autre, et
     * {@link #idHigh} n'en change que la moitie haute.
     */
    public int id;

    /**
     * Refuser le bruit s'il joue deja sous le meme identifiant. Lui aussi reste : l'impact d'une
     * balle et le teleporteur ne le posent pas.
     */
    public boolean notIfPlaying;

    /**
     * Le dernier echantillon demande. Il reste d'un bruit a l'autre, et le tir d'un alien s'en
     * sert sans le vouloir : il ne choisit pas son echantillon et joue donc ce que le bruit
     * PRECEDENT a laisse — son propre cri, le fusil du joueur, une porte. C'est un oubli du jeu
     * d'origine, et il s'entend.
     */
    public int num;

    /** Ne change que l'octet de poids fort de l'identifiant. */
    public void idHigh(int high) {
        id = ((high & 0xFF) << 8) | (id & 0xFF);
    }

    /** Un bruit a une place du MONDE, tourne comme le rendu tourne les choses. */
    public void at(int num, int vol, int x, int z) {
        add(num, vol, Place.WORLD, x, z);
    }

    /** Un bruit a une place du monde, tourne comme l'animation des portes le fait. */
    public void door(int num, int vol, int x, int z) {
        add(num, vol, Place.DOOR, x, z);
    }

    /** Un bruit dont la place est deja celle de la vue : ceux du joueur. */
    public void here(int num, int vol, int x, int z) {
        add(num, vol, Place.VIEW, x, z);
    }

    /**
     * Un bruit qui ne choisit PAS son echantillon : il joue celui que le site precedent a
     * laisse dans {@link #num}. Un seul endroit du jeu fait cela — le tir d'un alien.
     */
    public void again(int vol, int x, int z) {
        add(num, vol, Place.WORLD, x, z);
    }

    private void add(int num, int vol, Place place, int x, int z) {
        this.num = num;
        if (num >= 0) {
            events.add(new Event(num, vol, id, notIfPlaying, place, x, z));
        }
    }

    /** Recupere et vide la file, une fois par image. */
    public List<Event> drain() {
        if (events.isEmpty()) {
            return List.of();
        }
        List<Event> out = new ArrayList<>(events);
        events.clear();
        return out;
    }
}
