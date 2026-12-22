package org.Cry_Legende.sHPandore;

/** Écriture des nombres dans les textes : « 1 500 000 », « 12 ». */
final class Nombres {

    private Nombres() {
    }

    /** Un entier avec une espace tous les trois chiffres. */
    static String entier(long n) {
        String brut = Long.toString(Math.abs(n));
        StringBuilder sb = new StringBuilder(brut.length() + brut.length() / 3);
        int premier = brut.length() % 3;
        for (int i = 0; i < brut.length(); i++) {
            if (i > 0 && (i - premier) % 3 == 0) {
                sb.append(' ');
            }
            sb.append(brut.charAt(i));
        }
        return n < 0 ? "-" + sb : sb.toString();
    }

    /** Une durée en secondes : « 3h12m05s », « 12m05s », « 7s ». */
    static String duree(long secondes) {
        long s = Math.max(0, secondes);
        long h = s / 3600;
        long m = s / 60 - h * 60;
        long r = s % 60;
        if (h > 0) {
            return String.format("%dh%02dm%02ds", h, m, r);
        }
        if (m > 0) {
            return String.format("%dm%02ds", m, r);
        }
        return r + "s";
    }
}
