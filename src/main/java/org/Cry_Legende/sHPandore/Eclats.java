package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.ecran.Decor;
import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;
import org.joml.Quaternionf;

import java.util.Random;

/** De petits cubes de la couleur du lot, qui jaillissent du coffret et retombent. */
final class Eclats {

    /** Des blocs du jeu et leur couleur : le plus proche de celle qu'on demande. */
    private static final String[] NOMS = {"gold_block", "redstone_block", "emerald_block", "diamond_block", "lapis_block", "amethyst_block", "iron_block", "orange_concrete", "magenta_concrete", "lime_concrete",
            "pink_concrete", "light_blue_concrete"};
    private static final int[] COULEURS = {0xF6D03D, 0xAF1805, 0x2ACB58, 0x62EDE4, 0x1F438C, 0x8561BF, 0xDCDCDC, 0xE06101, 0xA9309F, 0x5EA919, 0xD6658F, 0x2489C7};
    private static final int PAS = 4, ETAPES = 5;

    private final Decor decor;
    private final Suite suite;
    private final Random hasard = new Random();

    Eclats(Decor decor, Suite suite) {
        this.decor = decor;
        this.suite = suite;
    }

    /** @param large de combien ils partent de côté, au départ ; @param force 1 : ils montent d'un bon bloc */
    void jaillir(double x, double y, double z, double large, int n, int rvb, double force) {
        jaillir(x, y, z, large, n, rvb, force, 1);
    }

    /** @param grosseur 1 : un vingtième de bloc de côté, ou un peu plus */
    void jaillir(double x, double y, double z, double large, int n, int rvb, double force, double grosseur) {
        BlockData bloc = bloc(rvb);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * (i + 0.8 * hasard.nextDouble()) / n, v = (0.5 + 0.9 * hasard.nextDouble()) * force, vx = v * Math.cos(a), vz = 0.5 * v * Math.sin(a) + 0.3,
                    haut = (3.0 + 1.9 * hasard.nextDouble()) * Math.sqrt(force), l = (0.045 + 0.045 * hasard.nextDouble()) * grosseur, x0 = x + large * (hasard.nextDouble() - 0.5), tour = (hasard.nextDouble() - 0.5) * 2.4, bascule = (hasard.nextDouble() - 0.5) * 2.4;
            Decor.Bloc b = decor.fixe.bloc(bloc, x0, y, z, 0.002, 0.002, 0.002, null, Decor.PLEINE);
            for (int k = 1; k <= ETAPES; k++) {
                double s = k * PAS / 20.0, taille = k == ETAPES ? 0.002 : l, py = Math.max(0.05, y + haut * s - 4.9 * s * s);
                Quaternionf q = new Quaternionf().rotationXYZ((float) (bascule * k), (float) (tour * k), 0);
                suite.dans(1 + (k - 1) * PAS, b, () -> b.aller(x0 + vx * s, py, z + vz * s, taille, taille, taille, q, PAS));
            }
            suite.dans(2 + ETAPES * PAS, b, b::retirer);
        }
    }

    private static BlockData bloc(int rvb) {
        int mieux = 0;
        double ecart = Double.MAX_VALUE;
        for (int i = 0; i < NOMS.length; i++) {
            double r = (rvb >> 16 & 255) - (COULEURS[i] >> 16 & 255), v = (rvb >> 8 & 255) - (COULEURS[i] >> 8 & 255), b = (rvb & 255) - (COULEURS[i] & 255), e = 2 * r * r + 4 * v * v + 3 * b * b;
            if (e < ecart) {
                ecart = e;
                mieux = i;
            }
        }
        return Bukkit.createBlockData("minecraft:" + NOMS[mieux]);
    }
}
