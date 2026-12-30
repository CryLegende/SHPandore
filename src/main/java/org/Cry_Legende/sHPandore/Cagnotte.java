package org.Cry_Legende.sHPandore;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.Cry_Legende.socle.Couleurs;
import org.Cry_Legende.socle.ecran.PleinEcran;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ce que le joueur emporte s'il repart maintenant : sur une ligne, sous le cercle, chaque lot et son nombre. À la fin de la partie, les mêmes lots
 * montent au milieu de l'écran avec leur nom, ou bien les maux les emportent.
 */
final class Cagnotte {

    /** Une place dans la ligne : là où un lot doit arriver. */
    record Place(double x, double y, double large) {
    }

    private static final double ICONE = 0.074, NOMBRE = 0.0074, LIBELLE = 0.0068, ENTRE = 0.050, COLLE = 0.012, AU_PLUS = 2.26, HAUT = 0.092;
    /** Un violet assez clair pour qu'un lot sombre s'y détache. Le filet violet n'est pas celui d'un bouton : rien à cliquer ici. */
    private static final int FOND = 0xFF24163F, FILET = 0xFF5E4692, DANGER = 0xFFD8323C;
    /** Derrière un lot qui tourne, ses coins compris. */
    private static final double DERRIERE = 0.030, CARREAU = 1.06, CARTE = 0.085, EPAIS = 0.0084, JEU = 0.035;
    /** Le carreau derrière un lot presque noir, et le même sur l'écran de la perte. */
    private static final int CLAIR = 0xFF5A3FA0, CLAIR_PERDU = 0xFF46376B;
    /** Assez petit pour qu'aucun point d'une longue phrase ne reste à l'écran. */
    private static final double RIEN = 0.000001;

    private static final class Case {
        final Spectacle.Lot lot;
        final ItemStack image;
        final PleinEcran.Piece objet, nombre;
        /** Le carreau clair d'un lot presque noir ; null : il n'en a pas besoin. */
        final PleinEcran.Piece carreau;
        /** Une tête se reconnaît à son visage : elle est un peu plus grande que les autres lots. */
        final double gros;
        String ecrit;
        double x, y, large, nx, point;
        /** Il bouge déjà : ne pas le balancer. */
        boolean pris, attendu;

        Case(PleinEcran.Plan plan, Spectacle.Lot lot, double y, double lots, double textes) {
            this.lot = lot;
            image = SpigotConversionUtil.fromBukkitItemStack(lot.objet());
            ecrit = lot.nombre();
            gros = gros(lot);
            objet = plan.objet(image, 0, y, RIEN, lots, Allure.tour(lot.objet(), 0, 0, y));
            nombre = plan.texte(Component.text(ecrit, NamedTextColor.WHITE), 0, y, RIEN, textes);
            carreau = lot.sombre() ? plan.rectangle(0, y, RIEN, RIEN, 0, lots + DERRIERE - 0.008, CLAIR) : null;
        }

        static double gros(Spectacle.Lot l) {
            return Allure.visage(l.objet()) ? 1.22 : 1;
        }

        void carreau(double x, double cote, double loin, int ticks) {
            if (carreau != null) carreau.rectangle(x, y, cote, cote, 0, loin + DERRIERE - 0.008, ticks);
        }
    }

    private final PleinEcran.Plan plan;
    private final Suite suite;
    /** Appelé pendant qu'un nombre défile, avec le chemin fait, de 0 à 1. */
    private final java.util.function.DoubleConsumer compte;
    private int dernierCompte = -9;
    /** Ce qui ramène la plaque après un battement : le suivant l'annule. */
    private final Object retour = new Object();
    private final double k, lots, textes;
    private double y;
    private final PleinEcran.Piece bord, fond, libelle;
    private final Map<String, Case> cases = new LinkedHashMap<>();
    private final String titre;
    private List<Spectacle.Lot> lignes = List.of();
    /** Ce qu'il avait quand tout a été emporté, dans le même ordre. */
    private List<Spectacle.Lot> perdus = List.of();
    private double largeur;
    private boolean montree;
    /** Pas pendant lesquels la ligne se range encore : aucun lot ne se balance, il finirait son trajet après son nombre. */
    private int range;

    Cagnotte(PleinEcran.Plan plan, Suite suite, String titre, double y, double k, double lots, double textes, java.util.function.DoubleConsumer compte) {
        this.compte = compte;
        this.plan = plan;
        this.suite = suite;
        this.titre = titre;
        this.y = y;
        this.k = k;
        this.lots = lots;
        this.textes = textes;
        bord = plan.rectangle(0, y, RIEN, RIEN, 0, lots + DERRIERE + 0.004, FILET);
        fond = plan.rectangle(0, y, RIEN, RIEN, 0, lots + DERRIERE, FOND);
        libelle = plan.texte(Couleurs.composant(titre), 0, y, RIEN, textes);
    }

    /** La plaque sous la ligne ; largeur nulle : aucune. */
    private void plaque(double large, int ticks) {
        double l = large > 0 ? large : RIEN, h = large > 0 ? HAUT * k : RIEN, e = large > 0 ? EPAIS * k : 0;
        bord.rectangle(0, y, l + e, h + e, 0, lots + DERRIERE + 0.004, ticks);
        fond.rectangle(0, y, l, h, 0, lots + DERRIERE, ticks);
    }

    boolean vide() {
        return cases.isEmpty();
    }

    int taille() {
        return cases.size();
    }

    /** La place du lot de ce rang, dans l'ordre de la ligne. */
    Place place(int rang) {
        return place(new ArrayList<>(cases.keySet()).get(rang));
    }

    // ------------------------------------------------------------------ la ligne

    /** Les lots, tels qu'ils seront. Celui d'{@code arrive} garde sa place vide, ou son ancien nombre, jusqu'à {@link #arriver}. */
    void remplir(List<Spectacle.Lot> nouveaux, String arrive, int ticks) {
        lignes = nouveaux;
        for (Spectacle.Lot l : nouveaux) {
            Case c = cases.get(l.id());
            if (c == null) {
                c = new Case(plan, l, y, lots, textes);
                c.attendu = l.id().equals(arrive);
                cases.put(l.id(), c);
            } else if (!l.id().equals(arrive)) ecrire(c, l.nombre());
        }
        montree = !cases.isEmpty();
        disposer(ticks);
    }

    private void ecrire(Case c, String n) {
        if (c.ecrit.equals(n)) return;
        c.ecrit = n;
        c.nombre.texte(Component.text(n, NamedTextColor.WHITE));
    }

    private Spectacle.Lot futur(Case c) {
        for (Spectacle.Lot l : lignes) if (l.id().equals(c.lot.id())) return l;
        return c.lot;
    }

    /**
     * Chaque lot à sa place : la ligne est centrée et rétrécit plutôt que de sortir de l'écran. Cachée, tout est réduit à rien en son milieu : elle grandit et
     * s'en va d'un bloc.
     */
    private void disposer(int ticks) {
        range = ticks + 2;
        double total = Largeurs.de(titre) * LIBELLE + ENTRE;
        for (Case c : cases.values()) total += ICONE + COLLE + Largeurs.de(futur(c).nombre()) * NOMBRE + ENTRE;
        total -= ENTRE;
        double f = Math.min(1, AU_PLUS / total) * k, x = -total * f / 2;
        largeur = total * f;
        double w = Largeurs.de(titre) * LIBELLE * f;
        libelle.texte(montree ? x + w / 2 : 0, y, montree ? LIBELLE * f : RIEN, textes, ticks);
        plaque(montree ? largeur + 0.07 * k : 0, ticks);
        x += w + ENTRE * f;
        for (Case c : cases.values()) {
            double n = Largeurs.de(futur(c).nombre()) * NOMBRE * f;
            c.x = x + ICONE * f / 2;
            c.y = y;
            c.large = ICONE * f;
            c.nx = x + (ICONE + COLLE) * f + n / 2;
            c.point = NOMBRE * f;
            if (!c.pris) {
                boolean la = montree && !c.attendu;
                c.objet.objet(montree ? c.x : 0, y, la ? c.large * c.gros : RIEN, lots, null, ticks);
                c.nombre.texte(montree ? c.nx : 0, y, la ? c.point : RIEN, textes, ticks);
                c.carreau(montree ? c.x : 0, la ? c.large * CARREAU : RIEN, lots, ticks);
            }
            x += (ICONE + COLLE + ENTRE) * f + n;
        }
    }

    Place place(String id) {
        Case c = cases.get(id);
        return c == null ? new Place(0, y, ICONE * k) : new Place(c.x, c.y, c.large);
    }

    /** Le lot est arrivé dans sa case : elle grossit, puis son nombre défile jusqu'au nouveau. */
    void arriver(String id) {
        Case c = cases.get(id);
        if (c == null) return;
        boolean neuf = c.attendu;
        c.attendu = false;
        c.pris = true;
        c.objet.objet(c.x, c.y, c.large * c.gros * 1.35, lots, null, 0);
        suite.dans(1, c, () -> c.objet.objet(c.x, c.y, c.large * c.gros, lots, null, 4));
        suite.dans(6, c, () -> c.pris = false);
        c.carreau(c.x, c.large * CARREAU, lots, 2);
        c.nombre.texte(c.nx, y, neuf ? RIEN : c.point * 1.15, textes, 0);
        suite.dans(1, c, () -> c.nombre.texte(c.nx, y, c.point, textes, 5));
        defiler(c, neuf ? "0" : c.ecrit, futur(c).nombre(), 6);
    }

    /** « 250 » devient « 2 750 » en passant par ce qu'il y a entre les deux ; « x2 » change d'un coup, à la fin. */
    private void defiler(Case c, String de, String a, int ticks) {
        long d = valeur(de), v = valeur(a);
        c.ecrit = a;
        if (d < 0 || v < 0 || v - d < 3) {
            suite.dans(ticks / 2, c, () -> c.nombre.texte(Component.text(a, NamedTextColor.WHITE)));
            return;
        }
        for (int i = 0; i <= ticks; i++) {
            long n = i == ticks ? v : d + Math.round((v - d) * Allure.vive(i / (double) ticks));
            double part = i / (double) ticks;
            boolean sonne = i % 2 == 0 && i < ticks;
            suite.dans(i, c, () -> {
                c.nombre.texte(Component.text(Nombres.entier(n), NamedTextColor.WHITE));
                // plusieurs nombres défilent ensemble : un seul tic à la fois
                if (!sonne || suite.maintenant() - dernierCompte < 2) return;
                dernierCompte = suite.maintenant();
                compte.accept(part);
            });
        }
    }

    /** Un battement : la plaque gonfle à peine, son filet rougit, et tout revient. Il a quelque chose à perdre. */
    void battre() {
        if (!montree || range > 0 || cases.isEmpty()) return;
        suite.oublier(retour);
        double large = largeur + 0.07 * k, e = EPAIS * k;
        bord.fond(DANGER, 0);
        bord.rectangle(0, y, large * 1.03 + e, HAUT * k * 1.16 + e, 0, lots + DERRIERE + 0.004, 2);
        fond.rectangle(0, y, large * 1.03, HAUT * k * 1.16, 0, lots + DERRIERE, 2);
        suite.dans(2, retour, () -> {
            if (montree) plaque(large, 5);
        });
        suite.dans(7, retour, () -> bord.fond(FILET, 6));
    }

    private static long valeur(String s) {
        String n = s.replaceAll("[\\s\\u00A0\\u202F]", "");
        return n.matches("\\d{1,15}") ? Long.parseLong(n) : -1;
    }

    /** Au repos, chaque lot se balance un peu, chacun à son tour. */
    void balancer(int t) {
        if (range > 0) {
            range--;
            return;
        }
        if (!montree) return;
        int i = 0;
        for (Case c : cases.values()) {
            if (!c.pris && !c.attendu && (t + i * 3) % 12 == 0) c.objet.objet(c.x, c.y, c.large * c.gros, lots, new Quaternionf().rotationZ((float) (Math.toRadians(6) * Math.sin((t + i * 11) / 9.5))).mul(Allure.tour(c.lot.objet(), 0, c.x, c.y)), 12);
            i++;
        }
    }

    void cacher(int ticks) {
        montree = false;
        for (Case c : cases.values()) {
            // celui qui venait d'arriver finit de compter hors de l'écran
            suite.oublier(c);
            c.pris = c.attendu = false;
            c.ecrit = futur(c).nombre();
            c.nombre.texte(Component.text(c.ecrit, NamedTextColor.WHITE));
        }
        disposer(ticks);
    }

    void montrer(int ticks) {
        montree = !cases.isEmpty();
        disposer(ticks);
    }

    // ------------------------------------------------------------------ il repart avec

    /**
     * La grille du bilan : ses colonnes, la taille d'une carte, et celle de ce qu'elle porte (l'image, puis un point du nombre et, au plus, un point du nom). Trois cartes de
     * front au plus tant qu'on peut : au-delà, elles cacheraient les feux. {@code serree} : le nombre se met à côté de l'image, il ne reste de place que pour le nom dessous.
     */
    private record Grille(int colonnes, double l, double h, double image, double nombre, double nom, boolean serree) {

        static Grille pour(int n) {
            if (n <= 3) return new Grille(Math.max(1, n), 0.620, 0.600, 0.205, 0.0092, 0.0096, false);
            if (n == 4) return new Grille(2, 0.800, 0.440, 0.125, 0.0080, 0.0090, false);
            if (n <= 6) return new Grille(3, 0.620, 0.440, 0.125, 0.0080, 0.0088, false);
            int c = n <= 9 ? 3 : n <= 12 ? 4 : n <= 15 ? 5 : 6, rangees = Math.max(3, (n + c - 1) / c);
            double h = (1 + JEU) / rangees - JEU, part = h / 0.31;
            return new Grille(c, c == 3 ? 0.620 : c == 4 ? 0.562 : c == 5 ? 0.444 : 0.366, h, 0.088 * part, 0.0078 * part, 0.0081 * part, true);
        }
    }

    /** Un nom coupé en une ou deux lignes. */
    private record Nom(List<String> lignes, double point) {

        /** La coupe qui l'écrit le plus grand dans cette place, et ce point de la police. */
        static Nom pour(String nom, double large, double haut, double auPlus) {
            Nom mieux = new Nom(List.of(nom), Math.min(auPlus, Math.min(haut / 7, large / Math.max(1, Largeurs.de(nom)))));
            for (int i = nom.indexOf(' '); i > 0; i = nom.indexOf(' ', i + 1)) {
                String a = nom.substring(0, i), b = nom.substring(i + 1);
                double point = Math.min(auPlus, Math.min(haut / 16.5, large / Math.max(1, Math.max(Largeurs.de(a), Largeurs.de(b)))));
                if (point > mieux.point * 1.02) mieux = new Nom(List.of(a, b), point);
            }
            return mieux;
        }
    }

    /** Une carte du bilan : une plaque au filet d'or, vide jusqu'à l'arrivée de son lot. */
    private final class Carte {
        private static final int PLAQUE = 0xFF1A0F30, NICHE = 0xFF33205A, OR = 0xFFC08F2C, OR_VIF = 0xFFFFE9A8;
        final double x, y, l, h, creux;
        final PleinEcran.Piece bord, plaque, niche;

        /**
         * @param creux  hauteur de la niche plus claire où se pose l'image, comme un panneau des portes
         * @param sombre une niche encore plus claire, pour un lot presque noir
         */
        Carte(double x, double y, double l, double h, double creux, boolean sombre) {
            this.x = x;
            this.y = y;
            this.l = l;
            this.h = h;
            this.creux = creux;
            bord = plan.rectangle(x, y, RIEN, RIEN, 0, lots + CARTE + 0.004, OR);
            plaque = plan.rectangle(x, y, RIEN, RIEN, 0, lots + CARTE, PLAQUE);
            niche = plan.rectangle(x, y, RIEN, RIEN, 0, lots + CARTE - 0.004, sombre ? CLAIR : NICHE);
        }

        void poser(double part, int ticks) {
            double e = EPAIS * k * Math.min(1, part);
            bord.rectangle(x, y, l * part + e, h * part + e, 0, lots + CARTE + 0.004, ticks);
            plaque.rectangle(x, y, l * part, h * part, 0, lots + CARTE, ticks);
            double marge = 0.022 * k;
            niche.rectangle(x, y + part * (h / 2 - marge - creux / 2), (l - 2 * marge) * part, creux * part, 0, lots + CARTE - 0.004, ticks);
        }

        void naitre() {
            poser(0.000001, 0);
            suite.dans(1, this, () -> poser(1.03, 4));
            suite.dans(5, this, () -> poser(1, 2));
        }

        /** Son lot se pose dedans : elle cède un peu et son filet s'illumine. */
        void recevoir() {
            bord.fond(OR_VIF, 1);
            poser(1.05, 1);
            suite.dans(1, this, () -> poser(1, 4));
            suite.dans(5, this, () -> bord.fond(OR, 8));
        }
    }

    /**
     * Les cartes s'alignent au milieu de l'écran, puis chaque lot quitte la ligne à son tour et monte dans la sienne, avec son nombre et son nom.
     * {@code note} : appelé à l'arrivée de chacun, avec son rang.
     *
     * @return le pas où le dernier est arrivé
     */
    int monter(double milieu, java.util.function.IntConsumer note) {
        int n = cases.size(), i = 0;
        Grille g = Grille.pour(n);
        int rangees = (n + g.colonnes - 1) / g.colonnes;
        double l = g.l * k, h = g.h * k, jeu = JEU * k, image = g.image * k, nombre = g.nombre * k, centre = milieu - (g.serree ? 0.04 * k : 0);
        // à trois rangées, la dernière descend jusqu'à elle : elle se pose à la place du bouton, encore libre
        if (g.serree) {
            y -= 0.108 * k;
            disposer(4);
        }
        // la ligne reste là jusqu'à ce que le dernier lot l'ait quittée, nombre compris
        suite.dans(3 * n + 3, this, () -> {
            libelle.texte(0, y, RIEN, textes, 4);
            plaque(0, 4);
        });
        montree = false;
        // du haut vers le bas : la niche et son image, le nombre, puis le nom
        double marge = 0.022 * k, creux = image * 1.16, entre = 0.020 * k, haut = h - marge - creux - (g.serree ? 0 : 7 * nombre + entre) - 2 * entre;
        // tous les noms à la même taille : celle du plus long
        double point = g.nom * k, place = l - 0.062 * k;
        for (Case c : cases.values()) point = Math.min(point, Nom.pour(nomDe(c), place, haut, g.nom * k).point);
        double petit = point;
        for (Case c : cases.values()) {
            int rangee = i / g.colonnes, dans = Math.min(g.colonnes, n - rangee * g.colonnes), rang = i;
            Carte carte = new Carte((i % g.colonnes - (dans - 1) / 2.0) * (l + jeu), centre + ((rangees - 1) / 2.0 - rangee) * (h + jeu), l, h, creux, c.lot.sombre());
            suite.dans(suite.air() + i / 2, carte, carte::naitre);
            Spectacle.Lot lot = futur(c);
            // l'image au milieu de sa niche, ou à gauche de son nombre
            double ny = Largeurs.de(lot.nombre()) * nombre, ecart = g.serree ? (image + 0.03 * k + ny) / 2 : 0, vx = carte.x - (g.serree ? ecart - image / 2 : 0), vy = carte.y + h / 2 - marge - creux / 2;
            double nx = carte.x + (g.serree ? ecart - ny / 2 : 0), nombreY = g.serree ? vy : vy - creux / 2 - entre - 3.5 * nombre, dessous = g.serree ? vy - creux / 2 : nombreY - 3.5 * nombre;
            String nom = nomDe(c);
            List<String> lignes = Largeurs.de(nom) * petit <= place ? List.of(nom) : Nom.pour(nom, place, 1, 1).lignes;
            // le nom est au milieu de ce qui reste dessous
            double premier = (dessous + carte.y - h / 2) / 2 + 4.75 * (lignes.size() - 1) * petit;
            List<PleinEcran.Piece> ecrits = new ArrayList<>();
            // déjà à leur place, réduits à rien : partis de l'image, ils traverseraient le nombre
            for (int m = 0; m < lignes.size(); m++) ecrits.add(plan.texte(Couleurs.composant(lot.teinte() + lignes.get(m)), carte.x, ligne(premier, m, petit), RIEN, textes));
            c.pris = true;
            suite.oublier(c);
            suite.dans(3 + 3 * i, c, () -> {
                double dx = c.x, dy = c.y, dl = c.large;
                c.nombre.texte(c.nx, c.y, RIEN, textes, 3);
                // caché, il rejoint sa place bien avant de s'y montrer
                suite.dans(4, c, () -> c.nombre.texte(nx, nombreY, RIEN, textes, 0));
                c.carreau(c.x, RIEN, lots, 3);
                for (int q = 1; q <= 4; q++) {
                    double u = Allure.douce(q / 4.0), s = Math.sin(Math.PI * q / 4.0);
                    suite.dans(2 * (q - 1), c, () -> c.objet.objet(Allure.entre(dx, vx, u), Allure.entre(dy, vy, u) + 0.06 * s, Allure.entre(dl, image, u) * c.gros * (1 + 0.16 * s), lots, null, 2));
                }
                suite.dans(8, c, () -> {
                    c.x = vx;
                    c.y = vy;
                    c.large = image;
                    carte.recevoir();
                    nommer(c, nx, nombreY, nombre, carte.x, premier, petit, ecrits);
                    note.accept(rang);
                    pencher(c, rang, 1);
                });
            });
            i++;
        }
        return 3 + Math.max(0, 3 * (n - 1)) + 8;
    }

    /** Son nom, sans la précision entre parenthèses qui le rallonge, sauf si un autre lot porterait alors le même : le nom entier, il l'a vu en le gagnant. */
    private String nomDe(Case c) {
        String nom = nom(c), simple = simple(nom);
        for (Case x : cases.values()) if (x != c && simple(nom(x)).equals(simple)) return nom;
        return simple;
    }

    private String nom(Case c) {
        Spectacle.Lot l = futur(c);
        return l.court().substring(l.teinte().length());
    }

    private static String simple(String nom) {
        String s = nom.replaceAll("\\s*\\([^)]*\\)$", "");
        return s.isEmpty() ? nom : s;
    }

    /** Le nombre, qui défile depuis zéro, et dessous le nom du lot dans sa couleur. {@code premier} : la hauteur de sa première ligne. */
    private void nommer(Case c, double nx, double ny, double gros, double x, double premier, double petit, List<PleinEcran.Piece> mots) {
        Spectacle.Lot l = futur(c);
        c.nombre.texte(Component.text(valeur(l.nombre()) >= 0 ? "0" : l.nombre(), NamedTextColor.WHITE));
        c.nombre.texte(nx, ny, RIEN, textes, 0);
        suite.dans(1, c, () -> c.nombre.texte(nx, ny, gros * 1.12, textes, 3));
        suite.dans(4, c, () -> c.nombre.texte(nx, ny, gros, textes, 3));
        if (valeur(l.nombre()) >= 0) defiler(c, "0", l.nombre(), 12);
        for (int i = 0; i < mots.size(); i++) {
            double y = ligne(premier, i, petit);
            PleinEcran.Piece t = mots.get(i);
            suite.dans(1, c, () -> t.texte(x, y, petit, textes, 4));
        }
    }

    /** La hauteur de cette ligne d'un nom. */
    private static double ligne(double premier, int i, double point) {
        return premier - 9.5 * i * point;
    }

    /** Il se tourne d'un côté puis de l'autre, en quatre secondes, jamais de profil : une image plate n'y serait plus qu'un trait. */
    private void pencher(Case c, int rang, int i) {
        c.objet.objet(c.x, c.y, c.large * c.gros, lots, Allure.tour(c.lot.objet(), Allure.balance(c.lot.objet(), 38) * Math.sin(Math.PI / 4 * i + 0.9 * rang) * Math.min(1, i / 4.0), c.x, c.y), 10);
        suite.dans(10, c, () -> pencher(c, rang, i + 1));
    }

    // ------------------------------------------------------------------ les maux emportent tout

    /** Ce qui l'attrape passe par ces places, une tous les {@code ticks} ; le nombre, lui, tombe. */
    void emporter(int rang, double[][] chemin, int ticks) {
        Case c = new ArrayList<>(cases.values()).get(rang);
        c.pris = true;
        suite.oublier(c);
        c.carreau(c.x, RIEN, lots, 3);
        // une demi-encre d'abord : au-dessus, le jeu ne sait pas fondre un texte
        c.nombre.encre(0.49, 0);
        suite.dans(1, c, () -> {
            c.nombre.texte(c.nx, y - 0.16, c.point, textes, 6);
            c.nombre.encre(0.03, 6);
        });
        suite.dans(7, c, () -> c.nombre.texte(c.nx, y - 0.16, RIEN, textes, 0));
        for (int i = 0; i < chemin.length; i++) {
            double[] p = chemin[i];
            Quaternionf q = new Quaternionf().rotationZ((float) ((rang % 2 == 0 ? 0.7 : -0.7) * (i + 1))).mul(Allure.tour(c.lot.objet(), 0));
            suite.dans(i * ticks, c, () -> c.objet.objet(p[0], p[1], p[2], lots, q, ticks));
        }
    }

    /** La ligne vide s'efface. */
    void vider() {
        libelle.texte(0, y, RIEN, textes, 3);
        plaque(0, 3);
        perdus = cases.values().stream().map(this::futur).toList();
        for (Case c : cases.values()) {
            suite.oublier(c);
            c.objet.retirer();
            c.nombre.retirer();
            if (c.carreau != null) c.carreau.retirer();
        }
        cases.clear();
        montree = false;
    }

    /** Ce qui vient d'être perdu, éteint, sur une ligne. */
    void rappeler(double haut) {
        double total = -ENTRE;
        for (Spectacle.Lot l : perdus) total += ICONE + COLLE + Largeurs.de(l.nombre()) * NOMBRE + ENTRE;
        double f = Math.min(1, AU_PLUS / Math.max(0.1, total)) * k, x = -total * f / 2, large = total * f + 0.07 * k, h = HAUT * k;
        PleinEcran.Piece b = plan.rectangle(0, haut, RIEN, RIEN, 0, lots + DERRIERE + 0.004, 0xFF43325F), p = plan.rectangle(0, haut, RIEN, RIEN, 0, lots + DERRIERE, 0xFF21172F);
        suite.dans(suite.air(), this, () -> {
            b.rectangle(0, haut, large + EPAIS * k, h + EPAIS * k, 0, lots + DERRIERE + 0.004, 4);
            p.rectangle(0, haut, large, h, 0, lots + DERRIERE, 4);
        });
        for (Spectacle.Lot l : perdus) {
            double n = Largeurs.de(l.nombre()) * NOMBRE * f, ox = x + ICONE * f / 2, tx = x + (ICONE + COLLE) * f + n / 2;
            PleinEcran.Piece o = plan.objet(SpigotConversionUtil.fromBukkitItemStack(l.objet()), 0, haut, RIEN, lots, Allure.tour(l.objet(), 0, ox, haut)), t = plan.texte(Component.text(l.nombre(), TextColor.color(0x9A92A6)), 0, haut, RIEN, textes);
            PleinEcran.Piece q = l.sombre() ? plan.rectangle(0, haut, RIEN, RIEN, 0, lots + DERRIERE - 0.008, CLAIR_PERDU) : null;
            o.clarte(10);
            suite.dans(suite.air(), this, () -> {
                if (q != null) q.rectangle(ox, haut, ICONE * f * CARREAU, ICONE * f * CARREAU, 0, lots + DERRIERE - 0.008, 4);
                o.objet(ox, haut, ICONE * f * Case.gros(l), lots, null, 4);
                t.texte(tx, haut, NOMBRE * f, textes, 4);
            });
            x += (ICONE + COLLE + ENTRE) * f + n;
        }
    }
}
