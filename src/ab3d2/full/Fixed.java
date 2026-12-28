package ab3d2.full;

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
}
