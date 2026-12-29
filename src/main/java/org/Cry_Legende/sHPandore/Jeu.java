package org.Cry_Legende.sHPandore;

import java.util.random.RandomGenerator;

/** Les règles du jeu, sans rien du serveur : qui gagne à un palier, quelles récompenses sortent. */
final class Jeu {

    private Jeu() {
    }

    /** Un palier sans coffre piégé : une victoire forcée en réserve, ou un palier multiple de {@code tousLes}. */
    static boolean sansPiege(int palier, int victoiresForcees, boolean actif, int tousLes) {
        if (victoiresForcees > 0) {
            return true;
        }
        return actif && tousLes > 0 && palier % tousLes == 0;
    }

    /** Vrai quand le tirage de 0 à 99 est sous la chance (en %) du palier. */
    static boolean gagne(int chance, RandomGenerator hasard) {
        return hasard.nextInt(100) < chance;
    }

    /** Une récompense tirée au poids parmi celles qui sortent au palier ; null s'il n'y en a aucune. */
    static Recompense tirer(Iterable<Recompense> toutes, int palier, RandomGenerator hasard) {
        long total = 0;
        for (Recompense r : toutes) {
            if (r.sortAu(palier)) {
                total += r.poids(palier);
            }
        }
        if (total <= 0) {
            return null;
        }
        long pointe = hasard.nextLong(total);
        for (Recompense r : toutes) {
            if (!r.sortAu(palier)) {
                continue;
            }
            pointe -= r.poids(palier);
            if (pointe < 0) {
                return r;
            }
        }
        return null;
    }

    /**
     * À quel point ce lot est rare à ce palier, d'après sa vraie part du tirage : 0 au-dessus de 10 %, 1 au-dessus de 5 %, 2 au-dessus de 2,5 %, 3 en
     * dessous.
     */
    static int rarete(Iterable<Recompense> toutes, Recompense lot, int palier) {
        long total = 0;
        for (Recompense r : toutes) {
            if (r.sortAu(palier)) {
                total += r.poids(palier);
            }
        }
        double part = total <= 0 ? 1 : lot.poids(palier) / (double) total;
        return part > 0.10 ? 0 : part > 0.05 ? 1 : part > 0.025 ? 2 : 3;
    }

    /**
     * Combien des quatre coffres sont piégés : le nombre le plus proche de la vraie chance de gagner, au moins un et au plus trois. À 80 % comme à
     * 65 %, un ; à 50 % et à 40 %, deux ; à 25 %, trois. C'est ce que l'écran annonce, le tirage reste celui de la configuration.
     */
    static int pieges(int chance) {
        return Math.clamp(Math.round(4 * (100 - chance) / 100f), 1, 3);
    }

    /**
     * Les quatre coffres d'un palier : une récompense par coffre, sauf les coffres piégés (null). Gagné : les pièges sont dans d'autres coffres que
     * celui choisi. Perdu : l'un d'eux est dans le coffre choisi.
     *
     * @param pieges 0 à un palier sans piège
     */
    static Recompense[] coffres(Iterable<Recompense> toutes, int palier, int choisi, boolean gagne, int pieges, RandomGenerator hasard) {
        boolean[] piege = new boolean[4];
        piege[choisi] = !gagne;
        for (int reste = gagne ? pieges : pieges - 1; reste > 0; reste--) {
            int i;
            do {
                i = hasard.nextInt(4);
            } while (i == choisi || piege[i]);
            piege[i] = true;
        }
        Recompense[] coffres = new Recompense[4];
        for (int i = 0; i < coffres.length; i++) {
            coffres[i] = piege[i] ? null : tirer(toutes, palier, hasard);
        }
        return coffres;
    }
}
