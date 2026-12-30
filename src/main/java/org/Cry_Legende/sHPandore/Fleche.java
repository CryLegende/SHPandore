package org.Cry_Legende.sHPandore;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import org.Cry_Legende.socle.ecran.PleinEcran;
import org.joml.Quaternionf;

/** La flèche qui désigne un choix, et son ombre noire juste derrière, pour qu'elle se détache de l'or et du marbre. */
final class Fleche {

    /** La flèche du jeu pointe en haut à droite : un quart de tour en fait un curseur. */
    private static final Quaternionf TOUR = new Quaternionf().rotationZ((float) (Math.PI / 2));
    private static final double RIEN = 0.000001;

    /** Un saut : la part du chemin faite en un tick, puis le reste en deux. Il répond tout de suite, et se pose sans choc. */
    private static final double BOND = 0.65;

    private final PleinEcran.Mobile fleche, ombre;
    private final Suite suite;
    private final double large;
    private double x, y;

    Fleche(PleinEcran.Plan plan, Suite suite, ItemStack objet, double large, double loin) {
        this.suite = suite;
        this.large = large;
        ombre = plan.mobile(objet, RIEN, loin + 0.012, TOUR);
        ombre.clarte(0);
        fleche = plan.mobile(objet, RIEN, loin, TOUR);
    }

    /** Sa pointe saute sur un autre choix. */
    void sauter(double nx, double ny) {
        suite.oublier(this);
        if (suite.fragile) aller(nx, ny, 3);
        else {
            aller(Allure.entre(x, nx, BOND), Allure.entre(y, ny, BOND), 1);
            suite.dans(1, this, () -> aller(nx, ny, 2));
        }
    }

    private void aller(double nx, double ny, int ticks) {
        x = nx;
        y = ny;
        double cx = x + 0.31 * large, cy = y - 0.47 * large;
        fleche.aller(cx, cy, ticks);
        ombre.aller(cx, cy, ticks);
    }

    void montrer(double nx, double ny) {
        aller(nx, ny, 0);
        fleche.taille(large, 3);
        ombre.taille(large * 1.24, 3);
    }

    void cacher() {
        suite.oublier(this);
        fleche.taille(RIEN, 0);
        ombre.taille(RIEN, 0);
    }
}
