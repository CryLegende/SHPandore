package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.ecran.Decor;
import org.Cry_Legende.socle.ecran.Modele;
import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Le décor de la Boîte de Pandore : l'intérieur d'un temple, la nuit. De vraies colonnes de quartz, une porte sur un tourbillon, deux vasques de feu et,
 * au sol, un cercle d'or en cinq morceaux qui s'allument l'un après l'autre jusqu'au palier sans piège.
 * <p>
 * Aucune lueur n'est dessinée autour des feux ni du portail : le jeu n'a pas de dégradé, elle montrerait ses pixels et un bord net. Le violet des murs
 * est un dégradé assez fin pour qu'aucune bande ne se voie.
 * <p>
 * En blocs, dans le repère de {@link Decor} : x à droite, z vers le joueur. La caméra est à {@link #OEIL} du sol et à {@link #RECUL} du milieu.
 */
final class Temple {

    static final double OEIL = 2.62, RECUL = 5.0;
    static final float PLONGEE = 12f;
    static final int ARCS = 5;
    /** Un carreau du tourbillon : la porte en a deux de large et trois de haut. */
    static final double CARREAU_L = 1.53, CARREAU_H = 1.62;
    private static final int SEGMENTS = 7, NUANCES = 44;
    /** De l'œil du joueur à la porte du fond. */
    static final double JUSQU_A_LA_PORTE = RECUL + 14;
    private static final double GRAND = 3.62, PETIT = 1.22, CERCLE_Z = 0.12, COLONNES_X = 7.3, FOND = -17, PORTE_Z = RECUL - JUSQU_A_LA_PORTE, FEU_X = 5.35;
    static final double FEU_Z = -0.75;
    private static final int OR = 0xFFC94A, OR_ETEINT = 0x4A3416, NUIT = 0x06030C;
    private static final BlockData FUT = bloc("quartz_pillar[axis=y]"), QUARTZ = bloc("smooth_quartz"), BLOC_OR = bloc("gold_block"), FEU = bloc("fire"), FEU_CALME = bloc("soul_fire"),
            PIERRE = bloc("polished_blackstone_bricks"), AIR = bloc("air");

    private record Dalle(Decor.Aplat aplat, double x, double z, double hasard) {
    }

    private record Bande(Decor.Aplat aplat, double part, double force) {
    }

    /** {@code nuit} : sa clarté dont la nuit part ; la même pour les deux moitiés d'un fût, sinon l'arrondi les sépare. */
    private record Pierre(Decor.Bloc bloc, int clarte, int nuit) {
    }

    private final Decor d;
    private final Random hasard = new Random(7);
    private final List<Dalle> dalles = new ArrayList<>();
    private final List<Bande> murs = new ArrayList<>();
    private final List<Pierre> pierres = new ArrayList<>();
    private final List<Decor.Piece> portail = new ArrayList<>();
    private final Decor.Aplat[][] cercle = new Decor.Aplat[ARCS][SEGMENTS];
    private final List<Decor.Bloc> feux = new ArrayList<>();
    private final List<Decor.Acteur> vasques = new ArrayList<>();
    private final List<Decor.Aplat> etincelles = new ArrayList<>();
    private int teinte = 0x5A28B4, lueur = 0xFFA63D, or = OR, allumes;
    private double nuit, sature = 0.35;
    private boolean eteint, calme;
    /**
     * La teinte et l'éclat de chaque salle. La première est violette ; d'une salle à la suivante, il y a au moins un huitième du cercle des couleurs : on voit
     * qu'on a changé d'endroit.
     */
    private static final double[][] SALLES = {{266, 0.68}, {216, 0.66}, {165, 0.52}, {115, 0.46}, {44, 0.52}, {356, 0.62}, {308, 0.60}, {258, 0.66}, {206, 0.64}, {160, 0.50}, {40, 0.50}, {352, 0.62}};

    Temple(Decor d) {
        this.d = d;
    }

    private static BlockData bloc(String nom) {
        return Bukkit.createBlockData("minecraft:" + nom);
    }

    /** Tout le décor, déjà de la couleur de cette salle : repeint ensuite, il pèserait un tiers de plus. {@code sansPiege} : ses feux sont bleus. */
    void naitre(Modele vasque, int salle, boolean sansPiege) {
        teindre(salle);
        calme = sansPiege;
        lueur = sansPiege ? 0x4FD8FF : 0xFFA63D;
        murs();
        sol();
        colonnes();
        porte();
        cercle();
        vasques(vasque);
    }

    // ------------------------------------------------------------------ construction

    /** Le fond et les côtés, en bandes de plus en plus sombres vers le haut : l'image est remplie à tous les champs de vision. */
    private void murs() {
        for (int i = 0; i < NUANCES; i++) {
            double bas = etage(i), haut = etage(i + 1), part = i / (NUANCES - 1.0);
            murs.add(new Bande(d.fixe.aplat(0, (bas + haut) / 2, FOND, 32, haut - bas + 0.02, null, mur(part, 1)), part, 1));
            // de côté, les colonnes cachent presque tout : une bande pour deux
            if (i % 2 == 0) for (int c = -1; c <= 1; c += 2) {
                double large = etage(i + 2) - bas;
                murs.add(new Bande(d.fixe.aplat(c * 14.5, bas + large / 2, (FOND + 4.5) / 2, 4.5 - FOND + 0.1, large + 0.02, new Quaternionf().rotationY((float) (-c * Math.PI / 2)), mur(part, 0.45)), part, 0.45));
            }
        }
    }

    /** Le bas d'une bande : fines près du sol, où le violet change le plus vite ; la dernière monte plus haut que tout écran. */
    private static double etage(int i) {
        return i == NUANCES ? 38 : 21.5 * Math.pow(i / (double) NUANCES, 1.75) - 0.5;
    }

    private int mur(double part, double force) {
        return 0xFF000000 | Allure.melange(NUIT, teinte, 0.80 * force * Math.pow(1 - part, 1.9)) & 0xFFFFFF;
    }

    /** Des dalles polies, chacune éclairée d'après sa distance aux feux et au milieu. */
    private void sol() {
        double l = 1.3, p = 0.95;
        for (int i = -7; i < 7; i++) for (int k = -4; k < 5; k++) {
            double cx = (i + 0.5) * l, cz = (k + 0.5) * p;
            double part = hasard.nextDouble();
            dalles.add(new Dalle(d.fixe.aplat(cx, 0, cz, l - 0.025, p - 0.025, Decor.AU_SOL, dalle(cx, cz, part)), cx, cz, part));
        }
        // au-delà, le sol se perd dans le noir et la brume ; en deux moitiés, dessinées avant tout ce qui est transparent. Vers le joueur, il va jusque sous la
        // caméra quand elle entre dans une salle, trois blocs en arrière de sa place
        double[] z = {10, 5 * p, -4 * p, -6, -9, FOND};
        for (int i = 0; i + 1 < z.length; i++) for (int c = -1; c <= 1; c += 2) {
            double part = i == 1 ? 0.75 : i == 0 ? 0.95 : 0.62 - 0.16 * (i - 2);
            if (i == 1) murs.add(new Bande(d.fixe.aplat(c * 12.05, -0.004, (z[i] + z[i + 1]) / 2, 5.9, z[i] - z[i + 1], Decor.AU_SOL, mur(part, 1)), part, 1));
            else murs.add(new Bande(d.fixe.aplat(c * 7.5, -0.004, (z[i] + z[i + 1]) / 2, 15, z[i] - z[i + 1] + 0.01, Decor.AU_SOL, mur(part, 1)), part, 1));
        }
        // sous les dalles : leurs joints
        for (int c = -1; c <= 1; c += 2) d.fixe.aplat(c * 4.55, -0.003, p / 2, 9.1, 9 * p, Decor.AU_SOL_LOIN, 0xFF020105);
    }

    private int dalle(double x, double z, double part) {
        double milieu = Math.exp(-(x * x / 14 + z * z / 3.2)), feu = eteint ? 0 : Math.max(Math.exp(-(Math.pow(x - FEU_X, 2) / 2 + Math.pow(z + 0.3, 2) / 2)), Math.exp(-(Math.pow(x + FEU_X, 2) / 2 + Math.pow(z + 0.3, 2) / 2)));
        int c = Allure.melange(0x0B0814, Allure.melange(0x3A3350, teinte, sature), (eteint ? 0.18 : penombre ? 0.4 : 0.62) * milieu + 0.07 * part);
        c = 0xFF000000 | Allure.melange(c, lueur, 0.42 * feu * (0.8 + 0.3 * part)) & 0xFFFFFF;
        return 0xFF000000 | Allure.melange(0x030208, c & 0xFFFFFF, 1 - 0.8 * nuit);
    }

    /** Un bloc, et l'éclairage qu'il a quand rien ne menace : la nuit de la perte le baisse. */
    private void poser(BlockData b, double x, double y, double z, double l, double h, double p, Quaternionf tour, int clarte) {
        poser(b, x, y, z, l, h, p, tour, clarte, clarte);
    }

    private void poser(BlockData b, double x, double y, double z, double l, double h, double p, Quaternionf tour, int clarte, int nuit) {
        pierres.add(new Pierre(d.fixe.bloc(b, x, y, z, l, h, p, tour, clarte), clarte, nuit));
    }

    private void colonnes() {
        double[] z = {1.5, -1.5, -4.4, -7.3, -10.2};
        for (int i = 0; i < z.length; i++) for (int c = -1; c <= 1; c += 2) {
            // les deux dernières un peu plus dehors : vu de la caméra, le bord de la quatrième tombait sur celui de la troisième, et un trait de nuit passait entre
            double x = c * (COLONNES_X + (i >= 3 ? 0.25 : 0));
            int clarte = 11 - 2 * i;
            poser(QUARTZ, x, 0.2, z[i], 1.7, 0.4, 1.7, null, clarte);
            poser(BLOC_OR, x, 0.48, z[i], 1.42, 0.16, 1.42, null, clarte);
            for (int k = 0; k < 2; k++) poser(FUT, x, 2.06 + 3 * k, z[i], 1.16, 3, 1.16, null, clarte - k, clarte);
            poser(BLOC_OR, x, 6.64, z[i], 1.36, 0.16, 1.36, null, clarte - 1);
            poser(QUARTZ, x, 6.97, z[i], 1.75, 0.5, 1.75, null, clarte - 1);
            if (i + 1 < z.length) poser(QUARTZ, x, 7.72, (z[i] + z[i + 1]) / 2, 1.4, 1, z[i] - z[i + 1], null, clarte - 2);
        }
    }

    /** Au fond, la porte de la boîte : un vrai portail du jeu, qui tourne tout seul, dans un cadre d'or. */
    private void porte() {
        double l = 2 * CARREAU_L, h = 3 * CARREAU_H;
        // le tourbillon est à demi transparent, et le jeu le dessine avant tout le reste : sans un noir derrière chaque carreau, on verrait le ciel au travers
        for (int i = 0; i < 2; i++) for (int k = 0; k < 3; k++) {
            double x = (i - 0.5) * l / 2, y = (k + 0.5) * h / 3;
            // un peu plus grand : son bord est caché par le cadre, même vu de biais
            portail.add(d.fixe.texture("black_concrete", x, y, PORTE_Z - 0.015, l / 2 + 0.20, h / 3 + 0.20, 0x606060));
            portail.add(d.fixe.texture("nether_portal", x, y, PORTE_Z, l / 2, h / 3, 0xFFFFFF));
        }
        for (int c = -1; c <= 1; c += 2) {
            poser(BLOC_OR, c * (l / 2 + 0.15), h / 2, PORTE_Z + 0.1, 0.30, h, 0.5, null, 8);
            poser(PIERRE, c * (l / 2 + 0.67), h / 2 + 0.1, PORTE_Z, 0.72, h + 0.2, 0.7, null, 7);
            poser(BLOC_OR, c * 1.46, h + 1.46, PORTE_Z + 0.2, 3.15, 0.22, 0.6, new Quaternionf().rotationZ((float) Math.toRadians(-c * 19)), 8);
        }
        poser(BLOC_OR, 0, h + 0.15, PORTE_Z + 0.1, l + 0.61, 0.30, 0.5, null, 8);
        poser(PIERRE, 0, h + 0.59, PORTE_Z, l + 2.25, 0.58, 0.7, null, 7);
        poser(BLOC_OR, 0, h + 0.92, PORTE_Z + 0.15, l + 2.61, 0.14, 0.7, null, 8);
    }

    private void cercle() {
        for (int a = 0; a < ARCS; a++) for (int s = 0; s < SEGMENTS; s++) {
            double[] p = point(a, s), q = point(a, s + 1);
            double dx = q[0] - p[0], dz = q[1] - p[1], l = Math.hypot(dx, dz) + 0.02;
            Quaternionf tour = new Quaternionf().rotationY((float) -Math.atan2(dz, dx)).mul(Decor.AU_SOL);
            cercle[a][s] = d.fixe.aplat((p[0] + q[0]) / 2, 0.012, (p[1] + q[1]) / 2, l, 0.085, tour, 0xFF000000 | OR_ETEINT);
        }
    }

    /** Le cercle part de la gauche et passe devant : ses premiers morceaux sont les plus visibles. */
    private static double[] point(int arc, double segment) {
        double a = Math.PI - (arc + 0.03 + 0.94 * segment / SEGMENTS) * 2 * Math.PI / ARCS;
        return new double[]{GRAND * Math.cos(a), CERCLE_Z + PETIT * Math.sin(a)};
    }

    private void vasques(Modele vasque) {
        for (int c = -1; c <= 1; c += 2) {
            vasques.add(d.fixe.acteur(vasque, c * FEU_X, 0, FEU_Z, 1.02, 0));
            feux.add(d.fixe.bloc(calme ? FEU_CALME : FEU, c * FEU_X, 1.52, FEU_Z, 0.82, 0.95, 0.82, null, 15));
        }
        for (int i = 0; i < 16; i++) etincelles.add(d.fixe.aplat(0, -1, 0, 0.02, 0.02, null, 0xFF000000 | OR));
    }

    // ------------------------------------------------------------------ vie

    /** Des étincelles montent : chacune n'est envoyée qu'à son départ, son jeu trace le reste. */
    void vivre(int t) {
        for (int i = 0; i < etincelles.size(); i++) {
            int duree = 70 + i % 4 * 16, age = Math.floorMod(t + i * 11, duree + 3);
            if (age != 0 && age != 3) continue;
            if (age == 0) departs[i] = new double[]{(i % 3 == 0 ? (hasard.nextDouble() - 0.5) * 7 : (i % 2 * 2 - 1) * (FEU_X + (hasard.nextDouble() - 0.5) * 0.6)), hasard.nextDouble() * 1.6 - 1.3, 0.018 + 0.02 * hasard.nextDouble()};
            double[] p = departs[i];
            if (p == null) continue;
            if (age == 0) etincelles.get(i).aller(p[0], i % 3 == 0 ? 0.1 : 1.5, p[1], p[2], p[2], null, 0);
            else etincelles.get(i).aller(p[0] + (hasard.nextDouble() - 0.5) * 1.4, 4.6 + 1.6 * hasard.nextDouble(), p[1], 0.003, 0.003, null, duree - 3);
        }
    }

    private final double[][] departs = new double[16][];

    /** La salle change de couleur tous les cinq paliers : les murs, le sol au milieu et le cercle. */
    void salle(int numero, int ticks) {
        teindre(numero);
        allumes = -1;
        peindre(ticks);
    }

    private void teindre(int numero) {
        double[] c = SALLES[Math.floorMod(numero, SALLES.length)];
        teinte = Allure.teinte(c[0], 0.80, c[1]);
        sature = numero == 0 ? 0.35 : 0.62;
        or = numero == 0 ? OR : Allure.melange(Allure.teinte(c[0], 0.42, 1), OR, 0.15);
    }

    /** La nuit tombe : chaque bloc perd de sa lumière, le portail aussi. Rien ne passe devant la caméra. {@code part} de 0 à 1. */
    void nuit(double part, int ticks) {
        nuit = part;
        for (Pierre x : pierres) x.bloc.clarte(part == 0 ? x.clarte : Math.max(1, (int) Math.round(x.nuit * (1 - part))));
        portail((int) Math.round(15 * (1 - 0.7 * part)));
        peindre(ticks);
    }

    /** L'éclat du tourbillon, de 0 à 15. */
    void portail(int clarte) {
        for (Decor.Piece x : portail) x.clarte(clarte);
    }

    /** La hauteur des flammes, 1 au repos. */
    void flammes(double haut, int ticks) {
        for (int i = 0; i < feux.size(); i++) flamme(i, haut, ticks);
    }

    private void flamme(int i, double haut, int ticks) {
        feux.get(i).aller(feu(i), 1.045 + 0.475 * haut, FEU_Z, 0.82, 0.95 * haut, 0.82, null, ticks);
    }

    /** Où brûle celui de gauche (0) ou de droite (1). */
    static double feu(int cote) {
        return (cote == 0 ? -1 : 1) * FEU_X;
    }

    /** Le temps d'une ouverture, le temple s'assombrit autour du coffret choisi. */
    void penombre(boolean oui, int ticks) {
        if (penombre == oui) return;
        penombre = oui;
        peindre(ticks);
    }

    private boolean penombre;

    /** Un palier sans piège : les feux passent au bleu. La flamme se tasse, change de couleur au plus bas et rejaillit ; {@code suite} nul : d'un coup, personne ne la voit. */
    void calme(boolean oui, Suite suite) {
        if (calme == oui) return;
        calme = oui;
        lueur = oui ? 0x4FD8FF : 0xFFA63D;
        peindre(suite == null ? 0 : 10);
        if (eteint) return;
        if (suite == null) {
            feux.forEach(f -> f.bloc(oui ? FEU_CALME : FEU));
            return;
        }
        flammes(0.2, 3);
        suite.dans(3, this, () -> {
            feux.forEach(f -> f.bloc(oui ? FEU_CALME : FEU));
            flammes(1.35, 3);
        });
        suite.dans(6, this, () -> flammes(1, 5));
    }

    /** Les feux s'éteignent, l'un après l'autre : la flamme s'écrase au fond de sa vasque. */
    void eteindre(int cote, Suite suite) {
        eteint = true;
        flamme(cote, 0.08, 3);
        suite.dans(3, this, () -> feux.get(cote).bloc(AIR));
        vasques.get(cote).clarte(5);
        peindre(6);
    }

    private void peindre(int ticks) {
        double nuit = (eteint ? 0.35 : penombre ? 0.5 : 1) * (1 - 0.8 * this.nuit);
        for (Dalle x : dalles) x.aplat.couleur(dalle(x.x, x.z, x.hasard), ticks);
        for (Bande b : murs) b.aplat.couleur(mur(b.part, b.force * nuit), ticks);
    }

    // ------------------------------------------------------------------ cercle

    /** @param n morceaux allumés, de 0 à {@link #ARCS} */
    void cercle(int n, int ticks) {
        for (int a = 0; a < ARCS; a++) {
            boolean oui = a < n;
            if (allumes >= 0 && oui == a < allumes) continue;
            for (Decor.Aplat s : cercle[a]) s.couleur(0xFF000000 | (oui ? or : OR_ETEINT), ticks);
        }
        allumes = n;
    }

    /** Il s'allume de proche en proche dans cette couleur, en dix pas. */
    void courir(Suite suite, int rvb) {
        for (int a = 0; a < ARCS; a++) for (int s = 0; s < SEGMENTS; s++) {
            Decor.Aplat x = cercle[a][s];
            suite.dans((a * SEGMENTS + s) * 10 / (ARCS * SEGMENTS), this, () -> x.couleur(0xFF000000 | rvb, 2));
        }
        allumes = -1;
    }

    /** Un éclat blanc fait le tour du cercle, en autant de pas, sur la couleur déjà posée. */
    void tour(Suite suite, int rvb, int pas) {
        for (int a = 0; a < ARCS; a++) for (int s = 0; s < SEGMENTS; s++) {
            Decor.Aplat x = cercle[a][s];
            int quand = (a * SEGMENTS + s) * pas / (ARCS * SEGMENTS);
            suite.dans(quand, this, () -> x.couleur(0xFFFFFFFF, 1));
            suite.dans(quand + 2, this, () -> x.couleur(0xFF000000 | rvb, 5));
        }
    }

    /** Le cercle entier change de couleur : complet, ou perdu. */
    void cercle(int rvb) {
        for (Decor.Aplat[] arc : cercle) for (Decor.Aplat s : arc) s.couleur(0xFF000000 | rvb, 6);
        allumes = -1;
    }
}
