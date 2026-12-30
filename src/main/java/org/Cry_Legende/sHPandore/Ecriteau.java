package org.Cry_Legende.sHPandore;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.socle.ecran.PleinEcran;

/** Un texte devant le temple. Il arrive et repart avec un peu d'élan, il ne surgit pas. */
final class Ecriteau {

    /** Assez petit pour qu'aucun point d'une longue phrase ne reste à l'écran. */
    private static final double RIEN = 0.000001;

    private final PleinEcran.Piece piece;
    private final Suite suite;
    private final double loin;
    private double x, y, point;
    /** La moitié de sa largeur, s'il grandit depuis son bord gauche ; 0 : depuis son milieu. */
    private double demi;
    private boolean la, pale;

    /** Il naît là où il servira d'abord : si ses deux premiers ordres arrivent ensemble, il ne traverse pas l'écran depuis le milieu. */
    Ecriteau(PleinEcran.Plan plan, Suite suite, double loin, double x, double y) {
        this.suite = suite;
        this.loin = loin;
        this.x = x;
        this.y = y;
        piece = plan.texte(Component.text(" "), x, y, RIEN, loin);
    }

    /** @param y milieu des capitales ; @param point taille d'un point de la police */
    void montrer(Component texte, double x, double y, double point) {
        placer(texte, x, y, point);
        suite.dans(suite.air(), this, () -> poser(1, 4));
    }

    /** Pareil, après {@code attente} pas, et accroché à ce qui le précède : il grandit depuis son bord gauche. {@code large} : sa largeur. */
    void suivre(Component texte, double x, double y, double point, double large, int attente) {
        suite.oublier(this);
        la = true;
        demi = large / 2;
        suite.dans(attente, this, () -> montrer(texte, x, y, point));
    }

    /** Un titre : il dépasse sa taille puis s'y pose. Il grandit vers le haut, son pied ne bouge pas. */
    void claquer(Component texte, double x, double y, double point) {
        placer(texte, x, y, point);
        suite.dans(suite.air(), this, () -> poser(1.12, 4));
        suite.dans(suite.air() + 4, this, () -> poser(1, 3));
    }

    /** Le bord d'un écran normal, moins une marge. */
    private static final double BORD = 1.19;
    /** Pas entre l'appel de {@link #tomber} et l'instant où le texte s'écrase. */
    static final int CHUTE = 5;

    /**
     * Il tombe sur l'écran de tout près, s'y écrase et rebondit à peine : pour le plus grand des gains. Il part aussi grand que l'écran le permet, entier, puis rejoint sa
     * place. {@code large} : sa largeur, une fois posé.
     */
    void tomber(Component texte, double x, double y, double point, double large) {
        double k = Math.clamp(2 * BORD / large, 1, 1.8), jeu = Math.max(0, BORD - large * k / 2), x0 = Math.clamp(x, -jeu, jeu);
        placer(texte, x, y, point);
        suite.dans(1, this, () -> {
            piece.texte(x0, y + 3.5 * point * (k - 1), point * k, loin, 0);
            suite.dans(1, this, () -> poser(0.95, CHUTE - 2));
        });
        suite.dans(CHUTE, this, () -> poser(1, 3));
    }

    /** Il naît effacé, réduit à rien : son texte et sa taille ne changent jamais dans la même image. */
    private void placer(Component texte, double x, double y, double point) {
        suite.oublier(this);
        this.x = x;
        this.y = y;
        this.point = point;
        la = true;
        piece.texte(texte);
        if (pale) foncer();
        piece.texte(x - demi, y, RIEN, loin, 0);
    }

    private void poser(double k, int ticks) {
        piece.texte(x + demi * (k - 1), y + 3.5 * point * (k - 1), point * k, loin, ticks);
    }

    void fond(int argb) {
        piece.fond(argb, 0);
    }

    void changer(Component texte) {
        piece.texte(texte);
    }

    /** Il s'efface à demi : on ne le lit plus, on sait qu'il est là. */
    void estomper() {
        pale = true;
        piece.encre(0.4, 0);
    }

    private void foncer() {
        pale = false;
        piece.encre(1, 0);
    }

    void cacher(int ticks) {
        if (!la) return;
        la = false;
        suite.oublier(this);
        piece.texte(x - demi, y, RIEN, loin, ticks);
        // il reprend toute son encre une fois caché, pas en revenant : si deux envois arrivaient ensemble, elle serait fondue avec sa taille, et il disparaîtrait
        if (pale) suite.dans(ticks + 2, this, this::foncer);
    }

    void glisser(double nx, double ny, int ticks) {
        x = nx;
        y = ny;
        poser(1, ticks);
    }

    void retirer() {
        suite.oublier(this);
        piece.retirer();
    }
}
