package fr.eloane.ab3d2.full;

/**
 * La virgule fixe du jeu.
 *
 * <p>Les positions et les vitesses sont en 16.16, les coordonnees et les produits intermediaires
 * tiennent sur seize bits signes. Un transtypage {@code (short)} suffit partout ou un debordement
 * doit reboucler ; il ne reste ici que la division, dont le jeu exploite le cas impossible.
 */
public final class Fixed {

    private Fixed() {
    }

    /**
     * Divise en tronquant vers zero, ou rend le dividende tel quel si le diviseur est nul ou si le
     * quotient ne tient pas sur seize bits signes : une trajectoire d'origine en depend.
     */
    public static int div(int dividend, int divisor) {
        if (divisor == 0) {
            return dividend;
        }
        int quotient = dividend / divisor;
        return quotient == (short) quotient ? quotient : dividend;
    }

    /** La partie entiere d'un 16.16. */
    public static int whole(int fixed) {
        return fixed >> 16;
    }

    /** Remplace la partie entiere d'un 16.16 sans toucher a sa fraction. */
    public static int withWhole(int fixed, int whole) {
        return whole << 16 | fixed & 0xFFFF;
    }

    /**
     * La racine carree du jeu : {@code steps} pas de Newton depuis une puissance de deux. Avec si
     * peu de pas elle surestime (deux pas donnent 1022 pour mille), et le jeu compte la-dessus.
     */
    public static int sqrt(int square, int steps) {
        int root = firstRoot(square);
        for (int i = 0; i < steps; i++) {
            root = refine(root, root * root, square);
        }
        return root;
    }

    /** Le point de depart de {@link #sqrt} : la puissance de deux voisine de la racine. */
    public static int firstRoot(int square) {
        return (short) (1 << (31 - Integer.numberOfLeadingZeros(square) >> 1));
    }

    /** Un pas de Newton, {@code product} valant normalement le carre de {@code root}. */
    public static int refine(int root, int product, int square) {
        return Math.max(1, (short) (root - div(product - square >> 1, root)));
    }
}
