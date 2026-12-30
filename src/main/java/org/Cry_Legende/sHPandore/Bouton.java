package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.Couleurs;
import org.Cry_Legende.socle.ecran.PleinEcran;
import net.kyori.adventure.text.Component;

/** Le bouton du bas : une plaque au filet d'or, qui grossit et prend la couleur de ce qu'elle fait quand le curseur est dessus. */
final class Bouton {

    enum Genre {
        QUITTER(0xE66E1B22), REPARTIR(0xE61E6E38), CONTINUER(0xE6432878);

        private final int vise;

        Genre(int vise) {
            this.vise = vise;
        }
    }

    private static final int PLAQUE = 0xEE261448, FILET = 0xFFC08F2C, FILET_VISE = 0xFFFFE08A;
    private static final double MARGE = 0.030, EPAIS = 0.0042;
    /** De combien il grossit quand le curseur est dessus. */
    private static final double VISE = 1.06;

    private final Suite suite;
    private final double y, point, loin;
    private final PleinEcran.Piece plaque, texte;
    private final PleinEcran.Piece[] filets = new PleinEcran.Piece[4];
    private String ecrit = "";
    private Genre genre = Genre.CONTINUER;
    private double large;
    private boolean la;

    Bouton(PleinEcran.Plan plan, Suite suite, double y, double point, double loin) {
        this.suite = suite;
        this.y = y;
        this.point = point;
        this.loin = loin;
        plaque = plan.rectangle(0, y, 0.000001, 0.000001, 0, loin + 0.006, PLAQUE);
        for (int i = 0; i < 4; i++) filets[i] = plan.rectangle(0, y, 0.000001, 0.000001, 0, loin + 0.004, FILET);
        texte = plan.texte(Component.text(" "), 0, y, 0.000001, loin);
    }

    /** {@code vise} : le curseur est déjà dessus. */
    void montrer(String libelle, Genre g, boolean vise) {
        suite.oublier(this);
        ecrit = libelle;
        genre = g;
        la = true;
        large = Largeurs.de(libelle) * point + 2 * MARGE;
        habiller(vise);
        poser(0.000001, 0);
        suite.dans(1, this, () -> poser(vise ? VISE : 1, 4));
    }

    void viser(boolean oui) {
        if (!la) return;
        suite.oublier(this);
        habiller(oui);
        poser(oui ? VISE : 1, 2);
    }

    void cacher() {
        if (!la) return;
        la = false;
        suite.oublier(this);
        poser(0.000001, 3);
    }

    /** Son bord droit, une fois visé : la pointe du curseur s'y pose sans toucher la dernière lettre. */
    double bout() {
        return large / 2 * VISE - 0.004;
    }

    private double haut() {
        return 7 * point + 0.036;
    }

    private void habiller(boolean vise) {
        plaque.fond(vise ? genre.vise : PLAQUE, 2);
        for (PleinEcran.Piece f : filets) f.fond(vise ? FILET_VISE : FILET, 2);
        texte.texte(Couleurs.composant(vise ? "&f" + ecrit.replaceAll("&(#[0-9a-fA-F]{6}|[0-9a-fA-F])", "") : ecrit));
    }

    private void poser(double k, int ticks) {
        double l = large * k, h = haut() * k, e = EPAIS * Math.min(1, k);
        plaque.rectangle(0, y, l, h, 0, loin + 0.006, ticks);
        for (int s = -1; s <= 1; s += 2) {
            filets[s < 0 ? 0 : 1].rectangle(0, y + s * h / 2, l + e, e, 0, loin + 0.004, ticks);
            filets[s < 0 ? 2 : 3].rectangle(s * l / 2, y, e, h + e, 0, loin + 0.004, ticks);
        }
        texte.texte(0, y, point * k, loin, ticks);
    }
}
