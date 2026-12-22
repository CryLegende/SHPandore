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
     * Les quatre coffres d'un palier : une récompense par coffre, sauf le coffre piégé (null). Gagné sans piège : quatre
     * récompenses. Gagné avec piège : le piège est dans un autre coffre que celui choisi. Perdu : le piège est dans le
     * coffre choisi.
     */
    static Recompense[] coffres(Iterable<Recompense> toutes, int palier, int choisi, boolean gagne, boolean sansPiege,
                                RandomGenerator hasard) {
        Recompense[] coffres = new Recompense[4];
        int piege;
        if (sansPiege && gagne) {
            piege = -1;
        } else if (gagne) {
            int autre = hasard.nextInt(3);
            piege = autre >= choisi ? autre + 1 : autre;
        } else {
            piege = choisi;
        }
        for (int i = 0; i < coffres.length; i++) {
            coffres[i] = i == piege ? null : tirer(toutes, palier, hasard);
        }
        return coffres;
    }
}
