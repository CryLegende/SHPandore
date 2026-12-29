package org.Cry_Legende.sHPandore;

import java.text.Normalizer;

/** La largeur d'un texte dans la police du jeu, en points, espace entre deux lettres comprise. */
final class Largeurs {

    private Largeurs() {
    }

    /** @param texte avec ses codes « &6 » et « &l » ; une couleur annule le gras, comme dans le jeu */
    static int de(String texte) {
        String s = Normalizer.normalize(texte, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        int l = 0;
        boolean gras = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length()) {
                char code = Character.toLowerCase(s.charAt(++i));
                if (code == '#') i += 6;
                gras = code == 'l' || gras && "kmno".indexOf(code) >= 0;
                continue;
            }
            l += lettre(c) + (gras ? 1 : 0);
        }
        return l;
    }

    private static int lettre(char c) {
        return switch (c) {
            case 'i', '!', '.', ',', ':', ';', '|', '\'', '·' -> 2;
            case 'l' -> 3;
            case 't', 'I', ' ', '\u00A0', '\u202F', '[', ']' -> 4;
            case 'f', 'k', '(', ')', '{', '}', '"', '*', '<', '>' -> 5;
            default -> 6;
        };
    }
}
