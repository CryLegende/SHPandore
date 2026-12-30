package org.Cry_Legende.sHPandore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.Cry_Legende.socle.ecran.PleinEcran;

import java.util.ArrayList;
import java.util.List;

/** Les deux battants qui ferment l'écran : pierre de nuit, tranche d'or et clous. Les mêmes devant le monde et devant le temple, pour passer de l'un à l'autre. */
final class Portes {

    /** Écart où rien ne se voit plus, même sur un écran très large au plus grand champ de vision, puis juste hors d'un écran normal. */
    static final double OUVERTES = 4.1, BORD = 2.62;
    static final double DISTANCE = 0.24;
    private static final int OR = 0xFFE2A62E, OR_CLAIR = 0xFFFFE59A, OR_SOMBRE = 0xFF8F6212, PANNEAU = 0xFF2C1B4B, CREUX = 0xFF150B28;

    private record Bout(PleinEcran.Piece piece, int cote, double x, double y, double l, double h, double angle, double d) {
    }

    /** Des carrés emboîtés, comme la frise d'un temple grec : un caractère du jeu, donc nets à toute taille. Elle s'arrête avant le montant. */
    private static final int MOTIFS = 54;
    private static final Component FRISE = Component.text("回".repeat(MOTIFS), TextColor.color(0xE2A62E));
    private static final double POINT = 0.0084, FRISE_X = 0.135 + MOTIFS * 9 * POINT / 2;

    private record Frise(PleinEcran.Piece piece, int cote, double y) {
    }

    private final List<Frise> frises = new ArrayList<>();
    private final PleinEcran.Plan plan;
    private final List<Bout> bouts = new ArrayList<>();

    /** D'où elles se ferment : deux fois plus loin de l'œil que leur place. Où elles finissent de s'ouvrir : bien plus près. */
    private static final double LOIN = 2, PRES = 0.4;

    /** Fermées, ou juste hors de l'écran, prêtes à {@link #claquer}. */
    Portes(PleinEcran.Plan plan, boolean fermees) {
        this.plan = plan;
        double ecart = fermees ? 0 : BORD;
        // des planches de plus en plus sombres vers le dehors, une par colonne de panneaux
        double[] joints = {0, 0.67, 1.21, 1.75, 2.29, 4.25};
        int[] pierre = {0xFF22133C, 0xFF1E1136, 0xFF1A0F30, 0xFF160D2A, 0xFF110A22};
        for (int c = -1; c <= 1; c += 2) {
            for (int i = 0; i < pierre.length; i++) poser(c, (joints[i] + joints[i + 1]) / 2, 0, joints[i + 1] - joints[i] + 0.004, 3.6, 0, 0, pierre[i], ecart);
            poser(c, 0.020, 0, 0.040, 3.6, 0, 4, OR, ecart);
            poser(c, 0.046, 0, 0.012, 3.6, 0, 5, OR_CLAIR, ecart);
            // deux panneaux en relief : l'ombre en haut et à gauche, le cadre d'or, le fond un peu plus clair que la pierre
            for (double x : new double[]{0.40, 0.94}) {
                poser(c, x, 0, 0.456, 0.546, 0, 1, OR_SOMBRE, ecart);
                poser(c, x, 0.004, 0.444, 0.530, 0, 2, OR, ecart);
                poser(c, x, 0, 0.424, 0.514, 0, 3, CREUX, ecart);
                poser(c, x, -0.006, 0.408, 0.490, 0, 4, PANNEAU, ecart);
            }
            // plus loin, là où seul un grand champ de vision regarde, les mêmes en plus simple
            for (int i = 0; i < 4; i++) for (int s = -1; s <= 1; s++) if (s != 0 || i > 1) {
                double x = 0.40 + 0.54 * i, y = s * 0.905, h = s == 0 ? 0.530 : 0.760;
                // l'or s'éteint peu à peu en s'éloignant du sceau
                double loin = Math.hypot((x - 0.67) / 1.6, y / 1.5);
                poser(c, x, y, 0.444, h, 0, 2, Allure.melange(OR, OR_SOMBRE, 0.2 + 0.9 * loin), ecart);
                poser(c, x, y - 0.004, 0.424, h - 0.024, 0, 3, Allure.melange(PANNEAU, 0x1A1030, 0.7 * loin), ecart);
            }
            for (double x : new double[]{0.115, 0.67}) for (int s = -1; s <= 1; s += 2) {
                poser(c, x, s * 0.17, 0.036, 0.036, Math.PI / 4, 1, OR_SOMBRE, ecart);
                poser(c, x, s * 0.17 + 0.003, 0.026, 0.026, Math.PI / 4, 2, OR_CLAIR, ecart);
            }
            for (int s = -1; s <= 1; s += 2) {
                poser(c, 2.18, s * 0.365, 4.13, 0.019, 0, 1, OR, ecart);
                poser(c, 2.18, s * 0.478, 4.13, 0.010, 0, 1, OR_SOMBRE, ecart);
                frises.add(new Frise(plan.texte(FRISE, c * (FRISE_X + ecart), s * 0.422, POINT, DISTANCE - 0.002), c, s * 0.422));
            }
        }
        if (!fermees) attendre();
    }

    private void poser(int cote, double x, double y, double l, double h, double angle, int rang, int argb, double ecart) {
        double d = DISTANCE - 0.001 * rang;
        bouts.add(new Bout(plan.rectangle(cote * (x + ecart), y, l, h, angle, d, argb), cote, x, y, l, h, angle, d));
    }

    /** De très peu, pour un choc. {@code dy} : le tremblement. */
    void ecarter(double ecart, double dy, int ticks) {
        placer(ecart, dy, 1, ticks);
    }

    /** Juste hors d'un écran normal, d'un coup. */
    void attendre() {
        if (cachees) montrer(true);
        placer(BORD, 0, LOIN, 0);
    }

    /** Un reflet passe sur les tranches d'or, là où elles se touchent : derrière, quelque chose se prépare. */
    void luire(boolean oui, int ticks) {
        for (Bout b : bouts) if (b.x < 0.03) b.piece.fond(oui ? OR_CLAIR : OR, ticks);
    }

    private boolean cachees;

    /** Grandes ouvertes, hors de tout écran : le jeu du joueur ne les dessine plus, une pièce sur quatre de toute la scène. {@link #attendre} les ramène. */
    void cacher() {
        montrer(false);
    }

    private void montrer(boolean oui) {
        cachees = !oui;
        for (Bout b : bouts) b.piece.montrer(oui);
        for (Frise f : frises) f.piece.montrer(oui);
    }

    /**
     * Elles se ferment de plus en plus vite. Un seul envoi pour tout le trajet, que le réseau ne peut donc pas interrompre : le jeu du joueur le trace d'une vitesse égale,
     * mais comme elles se rapprochent de l'œil en même temps, elles paraissent accélérer.
     */
    void claquer(int ticks) {
        placer(0, 0, 1, ticks);
    }

    /** Pareil, dans l'autre sens : lourdes à ébranler, puis de plus en plus vite, jusqu'à sortir de tout écran. */
    void ouvrir(int ticks) {
        placer(OUVERTES, 0, PRES, ticks);
    }

    /** {@code loin} : leur distance à l'œil, en fois la normale. Leur taille à l'écran n'en dépend pas. */
    private void placer(double ecart, double dy, double loin, int ticks) {
        for (Bout b : bouts) b.piece.rectangle(b.cote * (b.x + ecart), b.y + dy, b.l, b.h, b.angle, b.d * loin, ticks);
        for (Frise f : frises) f.piece.texte(f.cote * (FRISE_X + ecart), f.y + dy, POINT, (DISTANCE - 0.002) * loin, ticks);
    }
}
