package org.Cry_Legende.sHPandore;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import org.Cry_Legende.socle.ecran.Decor;
import org.Cry_Legende.socle.ecran.Modele;
import org.joml.Quaternionf;

/**
 * Un des quatre coffrets, sur son piédestal. Il se déplace d'un seul paquet ; son couvercle et son soleil tournent sur leurs charnières. Tous sont
 * identiques : rien, avant l'ouverture, ne dit lequel est piégé.
 */
final class Coffre {

    /** Taille d'un pixel du modèle : un coffret fait un peu plus d'un bloc de large. */
    static final double TAILLE = 0.77, SOCLE = 17.1 / 16 * TAILLE;
    /** Où s'ouvre le coffret, au-dessus de son pied. */
    static final double BOUCHE = 11.8 / 16 * TAILLE;
    private static final double[] X = {-2.58, -0.87, 0.87, 2.58}, Z = {0.30, 0, 0, 0.30}, TOUR = {8, 3, -3, -8};
    private static final int VIOLET = 0xC04BFF, DORE = 0xFFD978;
    /** Le couvercle choisi saute et retombe ; celui des trois autres s'ouvre en deux poses : chaque pose renvoie toutes ses pièces. */
    private static final int[] SAUT = {-28, -66, -100, -112, -105}, SIMPLE = {-58, -105};

    final double x, z;
    private final int rang;
    private final Decor decor;
    private final Suite suite;
    private final Decor.Groupe groupe;
    private final Decor.Acteur acteur, socle;
    /** Ce qu'il montre une fois ouvert : un lot, ou un des maux. */
    private Decor.Objet lot;
    private Quaternionf sens;
    private Decor.Acteur mal;
    private double y, soleil;
    /** Pas depuis le début du geste ; -1 : aucun. {@code attente} : pas avant qu'il commence. */
    private int geste = -1, chute = -1, envol = -1, attente;
    private int[] poses = SAUT;
    private boolean leve;
    /** Sa chute ou son envol part en un seul long mouvement : décidé à son premier pas, sa connexion peut changer d'avis en route. {@code debute} : rien n'est encore parti. */
    private boolean trait, debute;

    Coffre(Decor d, Suite suite, int i, Modele coffre, Modele socle) {
        rang = i;
        decor = d;
        this.suite = suite;
        x = X[i];
        z = Z[i];
        this.socle = d.fixe.acteur(socle, x, 0, z, TAILLE, TOUR[i]);
        y = AILLEURS;
        groupe = d.groupe(x, y, z);
        acteur = groupe.acteur(coffre, 0, 0, 0, TAILLE, TOUR[i]);
    }

    /** D'où il tombe, hors de l'image à tous les champs de vision ; et où il attend, bien plus haut. */
    private static final double HAUT = 11.5, AILLEURS = 60;
    /** Écart entre l'axe du coffret et celui de son couvercle levé, vus de la caméra : ce qu'il montre se place entre les deux. Un des maux, plus large, se serre vers le milieu. */
    private static final double AXE = 0.968, AXE_MAL = 0.938;

    double y() {
        return y;
    }

    /** Il touchera son piédestal au pas suivant : c'est maintenant qu'il faut secouer la vue. Son jeu la montre trois pas plus tard, et le coffret deux. */
    boolean bientot() {
        return chute == 5;
    }

    boolean pose() {
        return chute < 0 && envol < 0 && attente == 0 && y < SOCLE + 0.5;
    }

    // ------------------------------------------------------------------ arrivée et départ

    /** Il tombe du ciel sur son piédestal. */
    void tomber() {
        // il montait encore, déjà hors de l'image : il redescend comme neuf
        if (envol >= 0) fermer();
        envol = -1;
        chute = 0;
        attente = 0;
        debute = true;
    }

    /** Le joueur n'attend pas : il se pose tout de suite. Faux : il y était déjà. */
    boolean presser() {
        if (chute < 0 || chute >= 4) return false;
        attente = 0;
        chute = 4;
        // déjà lancé d'un seul mouvement : il finit plus vite
        if (trait && !debute) aller(SOCLE, 2);
        return true;
    }

    /** Il se referme en quatre pas ; après {@code attente} pas, il est aspiré vers le haut. */
    void partir(int attente) {
        chute = -1;
        geste = -1;
        if (leve) {
            acteur.contour(-1);
            if (!ouvert) incliner(0, 2);
        }
        leve = false;
        if (ouvert) {
            incliner(-48, 2);
            suite.dans(2, this, () -> incliner(0, 2));
        }
        ouvert = false;
        envol = 0;
        debute = true;
        this.attente = attente;
    }

    /** Un pas. Vrai à l'instant où il touche son piédestal. */
    boolean avancer(int t) {
        boolean touche = false;
        if (attente > 0) {
            attente--;
            return false;
        }
        if (envol >= 0) {
            envol++;
            if (debuter()) aller(HAUT, 6);
            if (!trait) aller(SOCLE - 0.10 * Math.sin(Math.min(1, envol / 2.0) * Math.PI) + (HAUT - SOCLE) * Allure.lourde((envol - 1) / 4.5), 1);
            if (envol > 6) {
                envol = -1;
                aller(AILLEURS, 0);
                fermer();
            }
        } else if (chute >= 0) {
            chute++;
            if (debuter()) {
                // pressé par un clic, il commence sa chute à la fin : il ne lui reste que deux pas
                aller(HAUT, 0);
                aller(SOCLE, 7 - chute);
            }
            if (trait) {
                // il est déjà en route
            } else if (chute <= 6) aller(SOCLE + (HAUT - SOCLE) * (1 - Allure.lourde(chute / 6.0)), 1);
            else if (chute <= 10) aller(SOCLE + 0.13 * Math.sin((chute - 6) / 4.0 * Math.PI), 1);
            touche = chute == 6;
            if (touche && !suite.lente) {
                // le choc : il s'écrase un instant, puis rebondit
                acteur.ecraser(0.90, 1.05, 1);
                suite.dans(1, this, () -> acteur.ecraser(1, 1, 2));
            }
            if (chute >= 10) chute = -1;
        } else if (leve && t % 10 == 0) {
            aller(SOCLE + 0.17 + 0.025 * Math.sin(t / 10.0 * 1.3), 10);
        } else if (!leve && !ouvert && y < SOCLE + 0.5) attendre(t);
        if (geste >= 0) ouvrir();
        return touche;
    }

    /** Au premier pas d'une chute ou d'un envol : comment il se fera. Vrai : d'un seul mouvement, à donner maintenant. */
    private boolean debuter() {
        if (!debute) return false;
        debute = false;
        trait = suite.fragile;
        return trait;
    }

    /**
     * Au repos il respire, et de temps en temps les quatre sautillent l'un après l'autre, de gauche à droite : toujours les quatre et toujours dans cet
     * ordre, pour que personne n'y cherche un indice.
     */
    private void attendre(int t) {
        int vague = Math.floorMod(t - 4 * rang, 100);
        if (vague == 0) aller(SOCLE + 0.055, 2);
        else if (vague == 2) aller(SOCLE, 2);
        else if (vague > 6 && vague < 90 && (t + 2 * rang) % 10 == 0) aller(SOCLE + 0.0146 + 0.0146 * Math.sin(2 * Math.PI * (t / 60.0 + rang / 4.0)), 10);
    }

    private boolean ouvert;

    private void aller(double ny, int ticks) {
        y = ny;
        groupe.aller(x, y, z, ticks);
    }

    // ------------------------------------------------------------------ visé

    /** Le curseur est dessus : il se soulève et s'entrouvre à peine, juste assez pour qu'un trait de lumière en sorte ; le contour doré du jeu le détache des autres. */
    void viser(boolean oui) {
        if (leve == oui || !pose()) return;
        leve = oui;
        aller(SOCLE + (oui ? 0.17 : 0), oui ? 3 : 4);
        acteur.contour(oui ? DORE : -1);
        if (suite.lente && oui) return;
        lueur(oui ? 1 : 0, VIOLET, 3);
        incliner(oui ? -4 : 0, 3);
    }

    /** Il est choisi : il se referme et s'enfonce sous le clic, rebondit, et son contour blanchit avant de s'éteindre. */
    void choisir() {
        incliner(0, 1);
        acteur.contour(0xFFFFFF);
        suite.dans(3, this, () -> acteur.contour(-1));
        if (!suite.lente) {
            acteur.ecraser(0.94, 1.03, 1);
            suite.dans(1, this, () -> acteur.ecraser(1, 1, 3));
        }
        double la = y;
        groupe.aller(x, la - 0.05, z, 1);
        suite.dans(1, this, () -> groupe.aller(x, la + 0.06, z, 2));
        suite.dans(3, this, () -> groupe.aller(x, la, z, 2));
    }

    /** Un battement de coeur : le couvercle se soulève à peine. */
    void battre() {
        if (suite.lente) return;
        incliner(-3.5, 1);
        suite.dans(1, this, () -> incliner(0, 3));
    }

    /** La lumière qui passe par la fente, plus blanche avec {@code force}, de 0 à 1. */
    void lueur(double force, int trait, int ticks) {
        acteur.lueur("fente", Allure.voile(1, Allure.melange(trait, 0xFFFFFF, 0.45 * force)), ticks);
    }

    /** Il tremble de plus en plus fort et son soleil tourne de plus en plus vite. {@code part} de 0 à 1. */
    void trembler(int t, double part) {
        double a = 0.012 + 0.042 * part * part;
        groupe.aller(x + (t % 2 == 0 ? a : -a), y + (t % 4 < 2 ? a * 0.5 : 0), z, 1);
        if (t % 3 == 0) {
            soleil += 14 + 76 * part;
            acteur.partie("soleil", 0, 0, 0, new Quaternionf().rotationZ((float) Math.toRadians(-soleil)), 1 + 0.10 * part, 3);
            lueur(part, VIOLET, 3);
        }
    }

    void calmer() {
        groupe.aller(x, y, z, 1);
    }

    // ------------------------------------------------------------------ couvercle

    /** Le couvercle s'ouvre. {@code choisi} : il saute, dépasse et retombe. */
    void ouvrir(boolean choisi) {
        poses = choisi ? SAUT : SIMPLE;
        geste = 0;
        ouvert = true;
    }

    /** Il s'ouvre à son tour et montre ce qu'il contenait : {@code objet}, ou un des maux. Rien ne sort avant que le couvercle soit assez levé. */
    void reveler(ItemStack objet, Quaternionf tour, Modele maux, int trait) {
        ouvrir(false);
        eclairer(trait, 3);
        double fond = SOCLE + 0.22, bouche = SOCLE + BOUCHE, lx = x * (objet == null ? AXE_MAL : AXE);
        suite.dans(1, this, () -> {
            if (objet == null) mal = decor.fixe.acteur(maux, lx, fond, z, 0.30, 0);
            else {
                lot = decor.fixe.objet(objet, lx, fond, z, 0.20);
                lot.aller(lx, fond, z, 0.20, tour, 0);
                sens = tour;
            }
        });
        suite.dans(4, this, () -> {
            if (mal != null) mal.aller(lx, bouche + 0.29, z + 0.20, 0.54, -x * 6, 4);
            if (lot != null) lot.aller(lx, bouche + 0.34, z, 0.36, tour, 4);
        });
    }

    /** Ce qu'il montrait redescend dedans. */
    void ravaler() {
        double fond = SOCLE + 0.20;
        if (mal != null) mal.aller(x * AXE_MAL, fond, z, 0.25, 0, 3);
        if (lot != null) lot.aller(x * AXE, fond, z, 0.12, sens, 3);
        suite.dans(4, this, () -> {
            if (mal != null) mal.retirer();
            if (lot != null) lot.retirer();
            mal = null;
            lot = null;
        });
    }

    private void ouvrir() {
        int pas = poses == SAUT ? 2 : 3;
        if (geste % pas == 0) incliner(poses[geste / pas], pas);
        if (++geste >= poses.length * pas) geste = -1;
    }

    /** Il s'entrouvre, sans plus. */
    void incliner(double degres, int ticks) {
        acteur.partie("couvercle", 0, 0, 0, new Quaternionf().rotationX((float) Math.toRadians(degres)), 1, ticks);
    }

    /** Fermé d'un coup, comme neuf : seulement hors de l'image. */
    private void fermer() {
        leve = false;
        ouvert = false;
        geste = -1;
        soleil = 0;
        acteur.contour(-1);
        acteur.partie("soleil", 0, 0, 0, null, 1, 0);
        incliner(0, 0);
        lueur(0, VIOLET, 0);
        clarte = voulue = Decor.PLEINE;
        acteur.clarte(clarte);
    }

    /** Son piédestal rentre dans le sol : la partie est finie. */
    void ranger() {
        socle.aller(x, -SOCLE - 0.25, z, TAILLE, TOUR[rang], 9);
        // son plateau vient de passer sous le sol : il se verrait dans les joints des dalles
        suite.dans(7, socle, () -> socle.aller(x, AILLEURS, z, TAILLE, TOUR[rang], 0));
    }

    private int clarte = Decor.PLEINE, voulue = Decor.PLEINE, pied = Decor.PLEINE;
    private final Object lumiere = new Object();

    /** Son éclairage et celui de son piédestal, en trois paliers : une lampe qu'on baisse, pas qu'on coupe. */
    void clarte(int n) {
        if (voulue == n) return;
        voulue = n;
        int de = clarte;
        suite.oublier(lumiere);
        for (int i = suite.lente ? 3 : 1; i <= 3; i++) {
            int a = Math.round(de + (n - de) * i / 3f);
            suite.dans(suite.lente ? 0 : i - 1, lumiere, () -> {
                clarte = a;
                acteur.clarte(a);
                pied(a);
            });
        }
    }

    /** Celui de son piédestal seul : le coffret choisi reste éclairé quand la nuit tombe sur le temple. */
    void pied(int n) {
        if (pied == n) return;
        pied = n;
        socle.clarte(n);
    }

    /** La couleur de ce qu'il y a dedans : le trait de lumière au bord du coffret ouvert. */
    void eclairer(int rvb, int ticks) {
        lueur(0.5, rvb, ticks);
    }
}
