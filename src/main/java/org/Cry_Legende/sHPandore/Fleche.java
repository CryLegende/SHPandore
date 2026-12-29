package org.Cry_Legende.sHPandore;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import org.Cry_Legende.socle.ecran.PleinEcran;
import org.joml.Quaternionf;

/** La flèche au bout de la souris, et son ombre noire juste derrière, pour qu'elle se détache de l'or et du marbre. */
final class Fleche {

    /** La flèche du jeu pointe en haut à droite : un quart de tour en fait un curseur. */
    private static final Quaternionf TOUR = new Quaternionf().rotationZ((float) (Math.PI / 2));
    private static final double RIEN = 0.000001;

    private final PleinEcran.Mobile fleche, ombre;
    private final double large;

    Fleche(PleinEcran.Plan plan, ItemStack objet, double large, double loin) {
        this.large = large;
        ombre = plan.mobile(objet, RIEN, loin + 0.012, TOUR);
        ombre.clarte(0);
        fleche = plan.mobile(objet, RIEN, loin, TOUR);
    }

    /** Sa pointe glisse jusque-là. */
    void aller(double x, double y, int ticks) {
        double cx = x + 0.31 * large, cy = y - 0.47 * large;
        fleche.aller(cx, cy, ticks);
        ombre.aller(cx, cy, ticks);
    }

    void montrer(double x, double y) {
        aller(x, y, 0);
        fleche.taille(large, 3);
        ombre.taille(large * 1.24, 3);
    }

    void cacher() {
        fleche.taille(RIEN, 0);
        ombre.taille(RIEN, 0);
    }
}
