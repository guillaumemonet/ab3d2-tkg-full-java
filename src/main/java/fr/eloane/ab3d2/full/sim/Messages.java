package fr.eloane.ab3d2.full.sim;

import java.util.ArrayList;
import java.util.List;

/** Ce que la simulation veut dire au joueur ; l'affichage le prend apres chaque image. */
public final class Messages {

    /**
     * @param text   le texte du niveau, ou le nom d'un objet
     * @param isName vrai pour un nom, qui se montre sans se retenir
     */
    public record Message(String text, boolean isName) { }

    private final List<Message> pending = new ArrayList<>();

    /** Un texte du niveau. */
    void push(String text) {
        pending.add(new Message(text, false));
    }

    /** Le nom d'un objet ramasse. */
    void pushName(String name) {
        pending.add(new Message(name, true));
    }

    /** Les messages depuis le dernier appel. */
    public List<Message> drain() {
        if (pending.isEmpty()) {
            return List.of();
        }
        List<Message> out = List.copyOf(pending);
        pending.clear();
        return out;
    }
}
