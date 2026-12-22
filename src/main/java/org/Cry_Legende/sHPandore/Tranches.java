package org.Cry_Legende.sHPandore;

import java.util.ArrayList;
import java.util.List;

/** Lecture des listes de numéros écrites « 1-5 », « 60 » ou « 9-18,20,22 » (paliers, cases de menu). */
final class Tranches {

    private Tranches() {
    }

    /** Les bornes d'une tranche « a-b » ou d'un numéro seul « n » : {a, b}. */
    static int[] borne(String texte, String ou) {
        String t = texte.trim();
        try {
            int tiret = t.indexOf('-', 1);
            if (tiret < 0) {
                int n = Integer.parseInt(t);
                return new int[]{n, n};
            }
            int a = Integer.parseInt(t.substring(0, tiret).trim());
            int b = Integer.parseInt(t.substring(tiret + 1).trim());
            if (b < a) {
                throw new IllegalArgumentException(ou + " : la tranche " + t + " va à l'envers");
            }
            return new int[]{a, b};
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(ou + " : « " + texte + " » n'est pas un numéro ou une tranche");
        }
    }

    /** Les numéros d'une liste séparée par des virgules : « 9-18,20,22 » donne 9, 10, …, 18, 20, 22. */
    static List<Integer> liste(String texte, String ou) {
        List<Integer> out = new ArrayList<>();
        if (texte == null || texte.isBlank()) {
            return out;
        }
        for (String morceau : texte.split(",")) {
            if (morceau.isBlank()) {
                continue;
            }
            int[] b = borne(morceau, ou);
            for (int i = b[0]; i <= b[1]; i++) {
                out.add(i);
            }
        }
        return out;
    }
}
