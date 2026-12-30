package org.Cry_Legende.sHPandore;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.text.Component;
import org.Cry_Legende.socle.Couleurs;
import org.Cry_Legende.socle.ecran.Curseur;
import org.Cry_Legende.socle.ecran.Decor;
import org.Cry_Legende.socle.ecran.Modele;
import org.Cry_Legende.socle.ecran.PleinEcran;
import org.Cry_Legende.socle.ecran.Pointeur;
import org.Cry_Legende.socle.ecran.Scene;
import org.bukkit.Material;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.IntConsumer;

/**
 * Une partie de Boîte de Pandore en plein écran. Des portes se ferment sur le joueur et se rouvrent sur un temple, la nuit : quatre coffrets
 * identiques, et un curseur qui saute de l'un à l'autre, ou sur le bouton du bas, quand il pousse sa souris. Celui qu'il désigne se soulève et s'entrouvre ; celui qu'il
 * ouvre lui donne un lot, ou libère les maux qui emportent sa cagnotte.
 * <p>
 * Rien ne se décide ici : au clic, le jeu a déjà fait son tirage ({@link Jeu#choisir}), la scène ne fait que le montrer. Un clic passe l'attente.
 * <p>
 * Appelée hors du fil du serveur. Ce que le jeu lui dit ({@link Spectacle}) attend le pas suivant.
 */
final class ScenePandore implements Scene, Spectacle {

    /** Ce que la scène demande au jeu. */
    record Jeu(IntConsumer choisir, Runnable suivant, Runnable partir, Runnable perdu, Runnable renoncer) {
    }

    record Modeles(Modele coffre, Modele socle, Modele vasque, Modele mal, Modele sceau) {
    }

    /** Sa première partie : les portes restent fermées un instant de plus, le temps que son jeu télécharge les images, de ce poids en tout. En pas, et en octets. */
    private static final int TELECHARGE = 6, IMAGES = 80_000;
    /** Quand elle a commencé, en vrai temps : sur une ligne trop lente, elle s'arrête souvent. */
    private final long depart = System.nanoTime();

    private enum Etat {ENTREE, VOYAGE, ARRIVEE, CHOIX, SUSPENSE, GAGNE, PERDU, BILAN, SORTIE}

    /** Distances à l'œil de ce qui est dessiné devant le temple. */
    private static final double CURSEUR = 0.27, TITRES = 0.32, BRUME = 0.335, TEXTES = 0.36, VOL = 0.40, LOTS = 0.42, MOTIF = 0.43, VOILE = 0.55;
    /** Hauteurs à l'écran : 0 au centre, 0,7 au bord haut du champ de vision normal. */
    private static final double TITRE_Y = 0.604, SOUS_Y = 0.502, NOM_Y = -0.360, CAGNOTTE_Y = -0.521, BOUTON_Y = -0.630;
    /** Tailles d'un point de la police. Au plus large champ de vision, les capitales sont encore aussi hautes que celles du chat. */
    private static final double TITRE = 0.0100, TOTAL = 0.0074, SOUS = 0.0086, PHRASE = 0.0080, AIDE = 0.0080, NOM = 0.0088, BOUTON = 0.0076;
    private static final int FOND = 0xD0120A20, OR = 0xFFC94A, ROUGE = 0xFF2B2B;
    private static final double SIN = Math.sin(Math.toRadians(Temple.PLONGEE)), COS = Math.cos(Math.toRadians(Temple.PLONGEE));
    private static final int MAUX = 14;
    /** Le bord d'un écran normal, moins une marge. PHRASE_LARGE : une phrase plus large rétrécit, pour tenir aussi sur un écran 16:10. */
    private static final double BORD = 1.20, PHRASE_LARGE = 2.10;
    /** Quand chaque coffret commence à tomber : un roulement, pas une salve. */
    private static final int[] CHUTES = {0, 2, 3, 5};
    private static final int POSES = CHUTES[3] + 6;

    private final Reglages.PleinEcran reglages;
    private final Textes textes;
    private final Modeles modeles;
    private final Jeu jeu;
    private final Random hasard = new Random();
    private final Queue<Runnable> ordres = new ConcurrentLinkedQueue<>();
    private final Suite suite = new Suite();

    private PleinEcran e;
    private PleinEcran.Plan plan;
    private Decor decor;
    private Temple temple;
    private Eclats eclats;
    private Portes devant, dedans;
    private Decor.Acteur sceau;
    private List<PleinEcran.Piece> images = List.of();
    private final boolean premiere;
    /** Pas passés devant les portes fermées, le temps que tout arrive chez lui. */
    private int attente;
    private boolean pret;
    private final Coffre[] coffres = new Coffre[4];
    private final List<Decor.Image> poussiere = new ArrayList<>();
    private final List<Mal> maux = new ArrayList<>();
    private PleinEcran.Piece voile, brume;
    private Ecriteau titre, total, sous, nom;
    private Bouton bouton;
    private Curseur curseur;
    private Cagnotte cagnotte;

    /** Ce qui couvre l'écran l'a fait chez lui aussi. */
    private PleinEcran.Repere couvert;
    private boolean retenu;
    private Etat etat = Etat.ENTREE;
    private int t, d;
    private boolean neuf;
    private Palier palier, prochain;
    private Resultat resultat;
    /** Un clic pendant l'attente : tout ce qui n'est que du spectacle est passé. */
    private boolean presse;
    private boolean fini, nouveauRecord;
    /** Il a déjà passé une attente d'un clic : inutile de lui redire que c'est possible. */
    private boolean saitPasser;
    /** Les coffrets de 0 à 3, le bouton du bas, ou rien ({@code -1}). {@code vise} : ce que le curseur désigne à l'écran. */
    private int choisi = -1, vise = -1;
    private static final int BAS = 4;
    /** Le choix où il en est : sa souris le fait sauter de l'un à l'autre. */
    private Pointeur pointeur;
    /** Il a déjà fait sauter le curseur ou ouvert un coffret : il sait ce que fait un clic. */
    private boolean saitChoisir;
    /** « Cliquez pour continuer » est à l'écran, et le curseur l'y rejoint dès que la vue ne bouge plus. */
    private boolean invite;
    /** {@code coup} : un choc net, vers le bas, qui remonte et s'éteint. {@code secousse} : un tremblement. */
    private double camX, camY, camZ, versX, versY, versZ, secousse, coup;
    /** L'écran lui est déjà rendu : il ne reste que les portes, qui finissent de s'ouvrir. */
    private boolean rendu;

    /** Un des maux : il jaillit du coffret, tournoie, et passe à côté du joueur. */
    private final class Mal {
        final Decor.Acteur acteur;
        final double[][] trajet;
        /** Le pas où il part vers chacune de ses places, et en combien de pas il y va ; {@code fin} : celui où il disparaît. */
        final int[] quand, durees;
        final int fin;
        /** Sa tête, à l'échelle 1 : où est sa lèvre du haut, sous le milieu, son visage devant ce milieu, et de combien sa mâchoire descend quand il avale. */
        private static final double LEVRE = 0.0625, DEVANT = 0.21875, BEANTE = 0.36;
        private Decor.Aplat gueule, machoire;

        Mal(double x, double y, double z, int i) {
            double a = 2 * Math.PI * i / MAUX + hasard.nextDouble() * 0.5, large = 1.1 + 1.5 * hasard.nextDouble();
            trajet = new double[][]{{x, y, z, 0.05}, {x + 0.5 * Math.cos(a), y + 0.75 + 0.35 * hasard.nextDouble(), z + 0.25, 0.42}, {x * 0.5 + large * Math.cos(a), 2.1 + 0.9 * Math.sin(a), 1.6, 0.62},
                    {1.5 * large * Math.cos(a + 0.5), 2.2 + 1.2 * Math.sin(a + 0.6), 3.1, 0.66}, {2.4 * Math.cos(a + 0.9), 2.3 + 1.7 * Math.sin(a + 1), 5.0, 0.7}, {3.4 * Math.cos(a + 1), 2.3 + 2.4 * Math.sin(a + 1.1), 6.8, 0.7}};
            durees = egales(4);
            quand = departs(i / 2, 4);
            fin = i / 2 + 4 * durees.length;
            acteur = decor.fixe.acteur(modeles.mal(), x, y, z, 0.001, 0);
        }

        /**
         * Le plus grand : il vient se planter devant le joueur, les trois quarts de l'écran, prend un peu de recul en ouvrant la gueule, puis fonce : elle s'ouvre toute grande et
         * passe sur lui. Le dernier point met son milieu dans l'axe du regard, à un dixième de bloc de l'œil : son noir couvre l'écran à tous les champs de vision.
         */
        Mal(double x, double y, double z) {
            double[] oeil = monde(0, 0, 0.088);
            trajet = new double[][]{{x, y, z, 0.05}, {x * 0.8, y + 0.70, z + 0.5, 0.5}, devant(0.03, 0.69), devant(0, 0.77),
                    {oeil[0], oeil[1] + LEVRE + (0.125 + BEANTE) / 2, oeil[2] - DEVANT - 0.006, 1}};
            quand = new int[]{0, 4, 9, FOND_SUR_LUI};
            durees = new int[]{4, 4, 3, AVALE - FOND_SUR_LUI};
            fin = AVALE;
            acteur = decor.fixe.acteur(modeles.mal(), x, y, z, 0.001, 0);
        }

        private double[] devant(double haut, double loin) {
            double[] m = monde(0, haut, loin);
            return new double[]{m[0], m[1], m[2], 1};
        }

        /** Un voleur : il passe par ces places, l'une après l'autre. */
        Mal(double[][] trajet, int depart, int ticks) {
            this.trajet = trajet;
            durees = egales(ticks);
            quand = departs(depart, ticks);
            fin = depart + ticks * durees.length;
            acteur = decor.fixe.acteur(modeles.mal(), trajet[0][0], trajet[0][1], trajet[0][2], 0.001, 0);
        }

        private int[] egales(int ticks) {
            int[] t = new int[trajet.length - 1];
            java.util.Arrays.fill(t, ticks);
            return t;
        }

        private int[] departs(int depart, int ticks) {
            int[] t = new int[trajet.length - 1];
            for (int n = 0; n < t.length; n++) t[n] = depart + n * ticks;
            return t;
        }

        /** Son noir disparaît d'un coup, un voile ne change qu'au tick suivant : il reste devant jusqu'à ce que l'autre soit là. */
        void refermer() {
            machoire.retirer();
            gueule.retirer();
        }

        /** De combien sa mâchoire est descendue, et la largeur de sa gueule. Le noir est posé sur celui de son visage, la mâchoire dessous ; tout avance avec la tête. */
        private void bouche(double[] p, double ouverte, double large, int ticks) {
            double z = p[2] + p[3] * DEVANT, haut = 0.125 + ouverte;
            machoire.aller(p[0], p[1] - p[3] * (0.22 + ouverte / 2), z + 0.003, p[3] * 0.46, ouverte == 0 ? 0.000001 : p[3] * (0.10 + ouverte), null, ticks);
            gueule.aller(p[0], p[1] - p[3] * (LEVRE + haut / 2), z + 0.006, p[3] * large, p[3] * haut, null, ticks);
        }

        void avancer(int age) {
            if (fin == AVALE) {
                if (age == quand[1] + durees[1]) {
                    machoire = decor.fixe.aplat(0, -1, 0, 0.000001, 0.000001, null, 0xFF1A0C23);
                    gueule = decor.fixe.aplat(0, -1, 0, 0.000001, 0.000001, null, 0xFF050103);
                    bouche(trajet[2], 0, 0.25, 0);
                }
                if (age == quand[2]) bouche(trajet[3], 0.10, 0.27, durees[2]);
                if (age == quand[3]) bouche(trajet[4], BEANTE, 0.60, durees[3]);
            }
            // au bout, hors de l'image : il disparaît, sinon il y reviendrait quand la vue recule
            if (age == fin) {
                double[] p = trajet[trajet.length - 1];
                acteur.aller(p[0], p[1], p[2], 0.001, 0, 0);
                return;
            }
            for (int n = 0; n < quand.length; n++) if (age == quand[n]) {
                double[] p = trajet[n + 1];
                acteur.aller(p[0], p[1], p[2], p[3], fin == AVALE ? 0 : 14 * Math.sin(age + quand[0]), durees[n]);
            }
        }
    }

    /** Le plus grand des maux, compté depuis l'ouverture : quand il fond sur le joueur, et quand tout devient noir. */
    private static final int FOND_SUR_LUI = 12, AVALE = 17;

    /** @param premiere son jeu n'a pas encore vu les modèles depuis le démarrage du serveur */
    ScenePandore(Reglages.PleinEcran reglages, Textes textes, Modeles modeles, Jeu jeu, Palier depart, boolean premiere) {
        this.premiere = premiere;
        this.reglages = reglages;
        this.textes = textes;
        this.modeles = modeles;
        this.jeu = jeu;
        this.palier = depart;
    }

    // ------------------------------------------------------------------ ce que dit le jeu

    @Override
    public void palier(Palier p) {
        ordres.add(() -> prochain = p);
    }

    @Override
    public void resultat(Resultat r) {
        ordres.add(() -> resultat = r);
    }

    @Override
    public void gains(int numero, boolean record) {
        ordres.add(() -> {
            nouveauRecord = record;
            aller(Etat.BILAN);
        });
    }

    @Override
    public void fermer() {
        ordres.add(() -> {
            if (etat != Etat.SORTIE) aller(Etat.SORTIE);
        });
    }

    @Override
    public boolean retientLeChat() {
        return true;
    }

    @Override
    public boolean suitLaConnexion() {
        return true;
    }

    @Override
    public int auPlus() {
        // vingt minutes : une partie laissée là rend l'écran, elle se reprend avec /pandore
        return 24_000;
    }

    // ------------------------------------------------------------------ un pas

    @Override
    public boolean pas(PleinEcran ecran, int pas) {
        e = ecran;
        // les portes viennent de claquer : elles restent fermées tant que le temple n'est pas arrivé chez lui, puis tout reprend où c'en était
        if (pas > ATTEND && !pret) {
            attente = pas - ATTEND - 1;
            // arrivé trop tard, il aurait autant de mal pour la suite
            if (tropTard()) return renoncer();
            pret = e.charge() && attente >= telecharge();
            if (!pret) {
                patienter();
                return true;
            }
        }
        t = pas > ATTEND ? pas - attente : pas;
        for (Runnable r; (r = ordres.poll()) != null; ) r.run();
        // jamais au milieu d'un état : la moitié d'un geste jouée d'une façon et le reste d'une autre, il lui manquerait un morceau
        if (d == 0 || etat == Etat.ENTREE || etat == Etat.CHOIX) {
            suite.lente = e.lente();
            suite.fragile = e.fragile();
        }
        suite.avancer(t);
        if (curseur != null) curseur.avancer();
        neuf = false;
        switch (etat) {
            case ENTREE -> entree();
            case VOYAGE -> voyage();
            case ARRIVEE -> arrivee();
            case CHOIX -> choix();
            case SUSPENSE -> suspense();
            case GAGNE -> gagne();
            case PERDU -> perdu();
            case BILAN -> bilan();
            case SORTIE -> sortie();
        }
        // un état commence toujours par son pas 0, et reste au même tant que son jeu n'a pas vu ce qu'il fallait
        if (!neuf && !retenu) d++;
        retenu = false;
        if (pret && !rendu) {
            temple.vivre(t);
            if (t % 52 == 0 && etat != Etat.PERDU && etat != Etat.SORTIE) son("ambiance");
            for (int i = 0; i < 4; i++) {
                if (coffres[i].avancer(t)) atterrir(i);
                if (coffres[i].bientot()) coup = 0.024;
            }
            cagnotte.balancer(t);
            camera();
            rejoindre();
        }
        return !fini;
    }

    /** Le temple n'est toujours pas là : sa connexion ne suit vraiment pas, la partie passe dans le menu. */
    private boolean tropTard() {
        return System.nanoTime() - depart > reglages.chargement() * 1_000_000_000L;
    }

    private boolean renoncer() {
        e.joueur.getServer().getLogger().info("[SHPandore] " + e.joueur.getName() + " : plein écran abandonné, connexion trop lente (" + e.connexion() + ")");
        jeu.renoncer.run();
        return false;
    }

    /** Sa connexion ne répond plus. Pendant le chargement, la partie passe dans le menu ; ensuite, elle attend le joueur. */
    @Override
    public boolean patiente(long depuis) {
        return !pret && tropTard() ? renoncer() : depuis < 20_000;
    }

    /** Pas qu'il faut à son jeu pour aller chercher les images : une petite connexion en demande plus. */
    private int telecharge() {
        return !premiere ? 0 : TELECHARGE + (e.debit() == 0 ? 0 : (int) Math.min(40, IMAGES / e.debit() * 20));
    }

    /** Une petite connexion : un coeur bat derrière les portes, et l'or luit à leur joint. Une bonne n'a pas le temps de le voir. */
    private void patienter() {
        int n = attente % 20;
        if (n == 7) {
            son("hesite");
            devant.luire(true, 2);
        }
        if (n == 9) devant.luire(false, 8);
    }

    private void aller(Etat suivant) {
        etat = suivant;
        d = 0;
        neuf = true;
        presse = false;
    }

    private double k() {
        return reglages.taille();
    }

    private static Component ecrire(String texte) {
        return Couleurs.composant(texte);
    }

    private void son(String moment) {
        for (String s : reglages.sons().getOrDefault(moment, List.of())) e.son(s);
    }

    /** Le même son, plus aigu ou plus grave : une montée, un roulement. */
    private void son(String moment, double hauteur) {
        for (String s : reglages.sons().getOrDefault(moment, List.of())) {
            String[] p = s.trim().split("\\s+");
            e.son(p[0] + " " + (p.length > 1 ? p[1] : "1") + " " + String.format(Locale.ROOT, "%.3f", Math.clamp((p.length > 2 ? Double.parseDouble(p[2]) : 1) * hauteur, 0.5, 2)));
        }
    }

    // ------------------------------------------------------------------ entrée

    /**
     * DEPART : elles partent deux pas après leur naissance. Un seul ne suffit pas : une fois sur huit, les deux arrivent ensemble chez le joueur, qui les voit d'emblée
     * fermées. CLAQUE : elles se ferment en autant de pas. CHOC : elles se touchent. JOINTES : de nouveau immobiles, la vue passe dans le temple, où les mêmes sont fermées :
     * rien ne se voit. SCELLEES : le sceau s'y écrase. OUVRE : elles s'ouvrent. ATTEND : là où tout s'arrête un instant à la première partie.
     */
    private static final int DEPART = 2, CLAQUE = 6, CHOC = DEPART + CLAQUE, ATTEND = CHOC + 3, JOINTES = CHOC + 5, SCELLEES = JOINTES + 5, OUVRE = SCELLEES + 6;

    /**
     * Le choc : toute la porte tremble, un pas après le contact. Les battants ne reculent pas : le réseau avance ou retarde un ordre d'un pas, et un recul arrivé trop tôt les
     * arrêterait avant qu'ils se touchent. Celui-ci, dans ce cas, finit leur course.
     */
    private void cogner(Portes p) {
        son("choc");
        suite.dans(1, p, () -> p.ecarter(0, -TREMBLE, 1));
        suite.dans(2, p, () -> p.ecarter(0, 0, 3));
    }

    /** De combien elle descend : six points sur un écran de 720 lignes. */
    private static final double TREMBLE = 0.012;
    /** Où le sceau touche les portes, et sa taille une fois posé. */
    private static final double CONTACT = 0.205, SCEAU = 0.190;

    private void entree() {
        if (t == 0) {
            // les portes d'abord, seules. Pas de voile sombre sur le monde : ses nuages disparaîtraient d'un coup
            // Elles se ferment devant ses propres yeux : sa main et sa barre d'objets ne disparaissent qu'au choc
            devant = new Portes(e.yeux, false);
            e.asseoir();
            suite.dans(DEPART, devant, () -> devant.claquer(CLAQUE));
            son("portes");
        }
        if (t == CHOC) cogner(devant);
        if (t == CHOC + 1) e.ouvrir();
        // le temple se charge derrière elles, à la vitesse de sa connexion : il pèse cent kilo-octets, et ce qui se joue devant ne l'attend pas
        if (t == DEPART + 1) e.enFond(() -> {
            // les images d'abord : son jeu va les chercher pendant que le reste arrive
            images = e.charger(modeles.sceau(), modeles.coffre(), modeles.socle(), modeles.vasque(), modeles.mal());
            plan = e.nouveauCiel(0, Temple.PLONGEE);
            decor = plan.decor(Temple.OEIL, Temple.RECUL);
            temple = new Temple(decor);
            eclats = new Eclats(decor, suite);
            sceau = decor.fixe.acteur(modeles.sceau(), 0, 0, 0, 0.001, 0);
            temple.naitre(modeles.vasque(), salle(palier.numero()), palier.sansPiege());
            for (int i = 0; i < 4; i++) coffres[i] = new Coffre(decor, suite, i, modeles.coffre(), modeles.socle());
            dedans = new Portes(plan, true);
            affichage();
        });
        if (t == JOINTES) e.regarder(plan);
        // le sceau est lancé d'en bas, comme par la main du joueur : né sous l'écran, il monte, passe un peu haut et s'écrase au milieu des portes
        if (t == JOINTES - 2) placerSceau(SCEAU, 0, -2.60, 0.100, 0);
        if (t == SCELLEES - 6) placerSceau(SCEAU, 0, -0.95, 0.125, 2);
        if (t == SCELLEES - 4) placerSceau(SCEAU, 0, 0.12, 0.155, 2);
        if (t == SCELLEES - 2) placerSceau(SCEAU, 0, 0.08, 0.178, 1);
        if (t == SCELLEES - 1) placerSceau(SCEAU * 1.15, CONTACT, 1);
        if (t == SCELLEES) {
            son("sceau");
            dedans.ecarter(0.007, 0.004, 1);
            placerSceau(SCEAU * 0.96, CONTACT, 1);
        }
        if (t == SCELLEES + 1) {
            dedans.ecarter(0, 0, 2);
            placerSceau(SCEAU, CONTACT, 2);
        }
        // trois crans, avec un temps entre chacun
        for (int i = 0; i < 3; i++) if (t == SCELLEES + 1 + 2 * i) {
            sceau.partie("soleil", 0, 0, 0, new Quaternionf().rotationZ((float) -Math.toRadians(30 * (i + 1))), 1, 1);
            son("cran", 0.8 + 0.1 * i);
        }
        if (t == OUVRE) {
            son("ouverture");
            placerSceau(0.001, CONTACT, 4);
            dedans.ouvrir(15);
            // plus rien à voir d'eux avant la sortie : autant de moins à dessiner pour un petit PC
            suite.dans(6, sceau, sceau::retirer);
            suite.dans(17, dedans, dedans::cacher);
        }
        if (t == OUVRE + 1) {
            images.forEach(PleinEcran.Piece::retirer);
            e.souris();
            cagnotte.remplir(palier.cagnotte(), null, 3);
            aller(Etat.ARRIVEE);
        }
    }

    /** Le soleil du coffret, en grand, au milieu de l'écran, à cette distance de l'œil. */
    private void placerSceau(double echelle, double loin, int ticks) {
        placerSceau(echelle, 0, 0, loin, ticks);
    }

    private void placerSceau(double echelle, double x, double y, double loin, int ticks) {
        // le modèle est compté depuis le pied du coffret : son soleil est à 11,3 pixels de haut
        sceau.aller(x * loin, Temple.OEIL + loin * (y * COS - SIN) - 11.3 / 16 * echelle, Temple.RECUL - loin * (COS + y * SIN) - 7.4 / 16 * echelle, echelle, 0, ticks);
    }

    /** Tout ce qui sera écrit ou montré devant le temple, invisible en attendant. */
    private void affichage() {
        voile = plan.rectangle(0, 0, 9, 5, 0, VOILE, 0);
        brume = plan.rectangle(0, 0, 9, 5, 0, BRUME, 0);
        titre = new Ecriteau(plan, suite, TITRES, 0, TITRE_Y * k());
        total = new Ecriteau(plan, suite, TEXTES, 0.45 * k(), TITRE_Y * k());
        sous = new Ecriteau(plan, suite, TEXTES, 0, SOUS_Y * k());
        nom = new Ecriteau(plan, suite, TEXTES - 0.004, 0, CAGNOTTE_Y * k());
        bouton = new Bouton(plan, suite, BOUTON_Y * k(), BOUTON * k(), TEXTES);
        cagnotte = new Cagnotte(plan, suite, textes.texte("plein-ecran.cagnotte"), CAGNOTTE_Y * k(), k(), LOTS, TEXTES, part -> son("compte", 1 + part));
        curseur = plan.curseur(0.082 * k(), CURSEUR);
        Pointeur.Choix[] choix = new Pointeur.Choix[5];
        for (int i = 0; i < 4; i++) {
            double[] p = leve(i);
            choix[i] = new Pointeur.Choix(p[0], p[1]);
        }
        choix[BAS] = new Pointeur.Choix(0, BOUTON_Y * k());
        pointeur = new Pointeur(reglages.souris(), choix);
        pointeur.poser(1);
        for (int i = 0; i < 12; i++) poussiere.add(decor.fixe.image("generic_7", 0, -1, 0, 0.01, 0.01, 0xE6DCFF, 0));
    }

    private static ItemStack objet(org.bukkit.inventory.ItemStack i) {
        return SpigotConversionUtil.fromBukkitItemStack(i);
    }

    // ------------------------------------------------------------------ un palier

    private static int salle(int numero) {
        return (numero - 1) / Temple.ARCS;
    }

    /**
     * Le plongeon vers la porte du fond : de combien elle grossit à chaque pas (en logarithme). Le jeu du joueur passe par toutes ces places, trois pas plus tard. La
     * caméra ralentit à un demi-bloc de la porte, et le motif continue à sa place.
     */
    private static final double[] ELAN = {0, 0.06, 0.16, 0.28, 0.38, 0.45, 0.48, 0.48, 0.46, 0.42, 0.36, 0.10, 0.05};
    /**
     * RELAIS : la place de la caméra où le même motif, collé à la vue, se pose exactement sur la porte. PLEIN : le pas où cela se voit. PASSE : il couvre tout, la salle
     * change derrière, et une brume de sa couleur monte devant lui. FONDU : elle le cache, il disparaît, et elle se dissipe sur la salle. NOMMEE : le nom de la salle s'en
     * va avant que le premier coffret n'entre dans l'image.
     */
    private static final int RELAIS = 10, PLEIN = RELAIS + 3, PASSE = PLEIN + 2, FONDU = PASSE + 6, DISSIPE = 8, NOMMEE = 35;
    /** La couleur moyenne du tourbillon : le jeu fond un voile uni à sa propre cadence, alors qu'une image ne s'efface que par marches. */
    private static final int VIOLET = 0x430991;
    /** Celle d'une salle, en moyenne : la brume finit ainsi, car sous un dixième d'opacité le jeu ne dessine plus rien, et ce dernier dixième se verrait partir. */
    private static final int OMBRE = 0x15111F;
    /** De combien elle entre dans la salle en arrière de sa place, et en combien de pas elle la rejoint : elle court toujours vers l'avant. */
    private static final double ENTREE_SALLE = 3;
    private static final int GLISSE = 10;
    /** La hauteur de l'œil devant la porte, à la fin du plongeon. */
    private static final double DEVANT_LA_PORTE = Temple.OEIL - 0.12;
    private static final double PENCHE = Math.toRadians(Temple.PLONGEE);
    private final List<PleinEcran.Piece> motif = new ArrayList<>();
    private double parcouru;

    /** Un plongeon à travers la porte du fond : son tourbillon remplit l'écran, et la salle qui s'ouvre derrière est d'une autre couleur. */
    private void voyage() {
        if (d == 0) {
            son("voyage");
            cagnotte.cacher(3);
            parcouru = 0;
            // nés d'avance et effacés, déjà exactement sur les carreaux de la porte telle qu'on la verra quand ils s'écriront : le tourbillon, et le noir qui le double
            for (int i = 0; i < 8; i++) motif.add(plan.texture("black_concrete", 0, 0, 0.000001, 0.000001, PENCHE, MOTIF, 0));
            for (PleinEcran.Piece p : motif) p.texte(Component.text(" "));
            motif(RESTE, 0);
        }
        if (d < ELAN.length) {
            parcouru += ELAN[d];
            camZ = Temple.JUSQU_A_LA_PORTE * (1 - Math.exp(-parcouru));
            camY = (DEVANT_LA_PORTE - Temple.OEIL) * camZ / Temple.JUSQU_A_LA_PORTE;
        }
        // il s'écrit d'un coup et continue à la même allure
        if (d == PLEIN) {
            for (int i = 0; i < 8; i++) motif.get(i).texte(i < 4 ? PleinEcran.Plan.texture("nether_portal", 0xFFFFFF) : PleinEcran.Plan.texture("black_concrete", 0x606060));
            motif(RESTE * 0.607, 2);
        }
        if (d == PASSE) {
            motif(RESTE * 0.440, FONDU - PASSE);
            brume.fond(Allure.voile(0, VIOLET), 0);
            suite.dans(1, brume, () -> {
                brume.fond(Allure.voile(1, VIOLET), 3);
                couvert = e.repere();
            });
            temple.salle(salle(palier.numero()), 0);
            temple.calme(palier.sansPiege(), null);
            allumer(0);
            camZ = -ENTREE_SALLE;
            camY = 0;
        }
        // son jeu montre chaque place trois pas plus tard : elle glisse déjà quand la brume se lève
        if (d > PASSE && d <= PASSE + 1 + GLISSE) camZ = -ENTREE_SALLE * Math.pow(1 - (d - PASSE - 1) / (double) GLISSE, 2);
        if (d == PASSE - 1) {
            int s = salle(palier.numero());
            titre.claquer(ecrire(textes.texte("plein-ecran.salle", "debut", Integer.toString(s * Temple.ARCS + 1), "fin", Integer.toString((s + 1) * Temple.ARCS))), 0, TITRE_Y * k(), TITRE * k());
        }
        // pleine depuis un pas, et encore un pas après : une pièce retirée disparaît tout de suite, un voile ne change qu'au pas suivant, et la salle se verrait une image
        if (d == FONDU - 1) {
            if (couvert.depuis() < 3) {
                retenu = true;
                return;
            }
            motif.forEach(PleinEcran.Piece::retirer);
            motif.clear();
        }
        if (d == FONDU) {
            brume.fond(Allure.voile(0, OMBRE), DISSIPE);
            // transparente mais colorée, le jeu la dessinerait encore, en plein écran et pour rien
            suite.dans(DISSIPE + 2, brume, () -> brume.fond(0, 0));
        }
        if (d == PASSE + 4) son("salle");
        if (d == PASSE + 1 + GLISSE) {
            versX = versY = versZ = camX = camY = camZ = 0;
            cagnotte.montrer(3);
        }
        // un clic, une fois la salle visible : la vue finit d'avancer pendant que les coffrets tombent
        if (presse && d > FONDU + DISSIPE - 2 && d < NOMMEE) {
            if (d < PASSE + 1 + GLISSE) cagnotte.montrer(3);
            d = NOMMEE;
        }
        // le premier coffret n'entre dans l'image que cinq pas plus tard
        if (d == NOMMEE) {
            titre.cacher(3);
            aller(Etat.ARRIVEE);
        }
    }

    /** À quelle distance de la porte est la caméra au pas du relais. */
    private static final double RESTE = Temple.JUSQU_A_LA_PORTE * Math.exp(-java.util.Arrays.stream(ELAN).limit(RELAIS + 1).sum());

    /**
     * Quatre carreaux par couche, là où l'on verrait ceux du milieu et du bas de la porte à cette distance : penchés comme elle, puisque la vue plonge. Une couche plus
     * loin de l'œil est plus grande d'autant, elles se superposent toutes.
     */
    private void motif(double distance, int ticks) {
        for (int i = 0; i < motif.size(); i++) {
            double loin = MOTIF + 0.002 * (i / 4), k = loin / distance, l = Temple.CARREAU_L * k, haut = Temple.CARREAU_H * k, x = (i / 2 % 2 - 0.5) * l;
            // le milieu du carreau, au-dessus de l'œil, puis dans le repère de la vue
            double h = (1.5 * Temple.CARREAU_H - DEVANT_LA_PORTE) * k - i % 2 * haut, axe = loin * COS - h * SIN;
            motif.get(i).texture(x / axe, (h * COS + loin * SIN) / axe, l / axe, haut / axe, PENCHE, axe, ticks);
        }
    }

    private void arrivee() {
        if (d == 0) {
            resultat = null;
            choisi = vise = -1;
            pointeur.poser(pointeur.ici());
            temple.calme(palier.sansPiege(), suite);
        }
        for (int i = 0; i < 4; i++) if (d == CHUTES[i]) coffres[i].tomber();
        // un clic : il n'attend pas la fin du roulement. Au pas 3, les derniers coffrets d'avant ont fini de s'envoler
        if (presse && d >= 3 && d < POSES - 1) {
            for (int i = 0; i < 4; i++) {
                if (d < CHUTES[i]) coffres[i].tomber();
                coffres[i].presser();
            }
            d = Math.max(d, POSES - 3);
        }
        // le quatrième est posé : on lit
        if (d == POSES + 1) ecrirePalier();
        if (d >= POSES + 2) {
            aller(Etat.CHOIX);
            montrerBouton();
            double[] p = place(pointeur.ici());
            curseur.montrer(p[0], p[1]);
            viser(pointeur.ici());
        }
    }

    /** Le numéro du palier, ce qui attend le joueur, et le cercle au sol qui compte jusqu'au prochain palier sans piège. */
    private void ecrirePalier() {
        String reste = Integer.toString(palier.avantSansPiege()), prochain = Integer.toString(palier.numero() + palier.avantSansPiege());
        String n = textes.texte(palier.sansPiege() ? "plein-ecran.titre-sans-piege" : "plein-ecran.titre", "palier", Integer.toString(palier.numero())), sur = textes.texte("plein-ecran.sur", "total", Integer.toString(palier.total()));
        double l = Largeurs.de(n) * TITRE * k(), m = Largeurs.de(sur) * TOTAL * k(), entre = 0.035 * k();
        // le titre reste dans l'axe de la porte ; le total s'accroche à sa droite et s'en va sans le déplacer
        titre.claquer(ecrire(n), 0, TITRE_Y * k(), TITRE * k());
        // une fois le titre posé, sinon il flotterait à côté pendant qu'il grandit
        total.suivre(ecrire(sur), (l + m) / 2 + entre, (TITRE_Y - 3.5 * (TITRE - TOTAL)) * k(), TOTAL * k(), m, 6);
        String cle = palier.sansPiege() ? "sans-piege" : palier.avantSansPiege() == 1 ? "prochain-sans-piege" : palier.avantSansPiege() > 1 ? "avant-sans-piege" : "aucun-sans-piege";
        // combien de coffrets sont piégés ; dès qu'il a quelque chose à perdre, on le lui dit
        String pieges = palier.sansPiege() ? "" : textes.texte("plein-ecran." + (cagnotte.vide() ? "pieges." : "risque.") + palier.pieges());
        String phrase = textes.texte("plein-ecran." + cle, "pieges", pieges, "reste", reste, "palier", prochain);
        sous.montrer(ecrire(phrase), 0, SOUS_Y * k(), Math.min(SOUS * k(), PHRASE_LARGE / Math.max(1, Largeurs.de(phrase))));
        int allumes = allumer(6);
        if (palier.sansPiege()) son("sans-piege");
        else son("palier", NOTES[Math.clamp(allumes - 1, 0, NOTES.length - 1)]);
    }

    /** Un arc du cercle par palier, jusqu'au palier sans piège. */
    private int allumer(int ticks) {
        int n = palier.sansPiege() ? Temple.ARCS : palier.avantSansPiege() > 0 ? Math.clamp(Temple.ARCS - palier.avantSansPiege(), 0, Temple.ARCS) : 0;
        temple.cercle(n, ticks);
        return n;
    }

    /** De plus en plus haut à mesure que le cercle se remplit : do, ré, mi, sol, do. */
    private static final double[] NOTES = {1, 1.122, 1.26, 1.498, 2};

    private void atterrir(int i) {
        son("pose", 1 + 0.07 * i);
        // la poussière part au contact, vers les côtés, pas devant le coffret
        for (int j = 0; j < 3; j++) {
            Decor.Image p = poussiere.get(i * 3 + j);
            double cote = j == 0 ? -1 : j == 1 ? 1 : i % 2 == 0 ? -0.8 : 0.8, x = coffres[i].x, z = coffres[i].z + (j == 2 ? 0.30 : 0.05);
            suite.dans(1, p, () -> {
                p.aller(x + cote * 0.54, Coffre.SOCLE + 0.07, z, 0.22, 0.22, null, 0);
                p.force(1, 0);
            });
            suite.dans(2, p, () -> {
                p.aller(x + cote * 0.90, Coffre.SOCLE + 0.17, z, 0.54, 0.54, null, 7);
                p.force(0, 7);
            });
        }
    }

    private void choix() {
        // celui qui finissait de se poser quand le curseur était déjà sur lui
        if (vise >= 0 && vise < 4) coffres[vise].viser(true);
        // il a quelque chose à perdre : un coeur bat tout bas pendant qu'il hésite, un peu plus vite de salle en salle, puis se tait s'il s'est éloigné de son clavier
        if (!palier.sansPiege() && !cagnotte.vide() && d < 1200 && d % Math.max(24, 40 - 3 * salle(palier.numero())) == 12) {
            son("hesite");
            cagnotte.battre();
        }
    }

    /** Le titre, son total et la phrase d'en dessous s'effacent. */
    private void taire(int ticks) {
        titre.cacher(ticks);
        total.cacher(ticks);
        sous.cacher(ticks);
    }

    // ------------------------------------------------------------------ curseur

    @Override
    public void souris(PleinEcran ecran, double droite, double bas) {
        e = ecran;
        // pendant que les coffrets tombent, il peut déjà choisir : le curseur apparaîtra là
        if (etat != Etat.CHOIX && etat != Etat.ARRIVEE || !pointeur.bouger(droite, bas)) return;
        saitChoisir = true;
        if (etat == Etat.ARRIVEE) return;
        double[] p = place(pointeur.ici());
        curseur.sauter(p[0], p[1]);
        viser(pointeur.ici());
    }

    /** Le milieu d'un coffret soulevé, à l'écran, quand la vue est à sa place. */
    private double[] leve(int i) {
        return ecran(coffres[i].x, Coffre.SOCLE + 0.47, coffres[i].z + 0.36, 0, 0, 0);
    }

    /** Où se pose la pointe du curseur : au bord du soleil du coffret, assez haut pour que son contour doré ne passe pas devant, ou au bout du bouton, pour ne rien cacher de son texte. */
    private double[] place(int c) {
        if (c == BAS) return new double[]{bouton.bout(), (BOUTON_Y + 0.020) * k()};
        double[] p = leve(c);
        return new double[]{p[0] + 0.022, p[1] + 0.024};
    }

    private void viser(int c) {
        int avant = vise;
        vise = c;
        if (avant >= 0 && avant < 4) coffres[avant].viser(false);
        if (avant == BAS || c == BAS) bouton.viser(c == BAS);
        if (c != BAS) coffres[c].viser(true);
        son("vise", c == BAS ? 0.8 : 1);
    }

    @Override
    public void clic(PleinEcran ecran, boolean droit) {
        e = ecran;
        switch (etat) {
            case CHOIX -> {
                // un clic de trop, parti pendant l'arrivée des coffrets, n'en ouvre pas un. Au premier choix, il a pu cliquer d'impatience devant les portes
                if (d < (saitChoisir ? 4 : 10)) return;
                saitChoisir = true;
                int c = pointeur.clic();
                boolean part = c == BAS;
                choisi = part ? -1 : c;
                son("clic");
                if (part) jeu.partir.run();
                else jeu.choisir.accept(choisi);
                congedier();
                nom.cacher(3);
                vise = -1;
                aller(Etat.SUSPENSE);
            }
            case VOYAGE, ARRIVEE, SUSPENSE, GAGNE -> presse = true;
            case PERDU, BILAN -> {
                if (d > 14) presse = true;
            }
            default -> {
                // les portes : rien à passer
            }
        }
    }

    /** Un clic est la seule chose à faire : le bouton est allumé, le curseur attend dessus. */
    private void inviter() {
        bouton.montrer(textes.texte("plein-ecran.fermer"), Bouton.Genre.CONTINUER, true);
        invite = true;
    }

    /** Le curseur ne suit pas la vue : tant qu'elle glisse, il s'écarterait du bouton. */
    private void rejoindre() {
        if (!invite || Math.abs(versX - camX) + Math.abs(versY - camY) + Math.abs(versZ - camZ) > 0.002 || secousse + Math.abs(coup) > 0) return;
        invite = false;
        double[] p = place(BAS);
        curseur.montrer(p[0], p[1]);
    }

    /** Le bouton s'en va, et le curseur avec lui. */
    private void congedier() {
        invite = false;
        bouton.cacher();
        curseur.cacher();
    }

    private void montrerBouton() {
        boolean vide = cagnotte.vide();
        bouton.montrer(textes.texte(vide ? "plein-ecran.quitter" : "plein-ecran.repartir"), vide ? Bouton.Genre.QUITTER : Bouton.Genre.REPARTIR, false);
        // au tout premier palier, la place de la cagnotte dit quoi faire
        if (vide) {
            nom.montrer(ecrire("  " + textes.texte("plein-ecran.aide") + "  "), 0, CAGNOTTE_Y * k(), AIDE * k());
            nom.fond(FOND);
        }
    }

    // ------------------------------------------------------------------ suspense

    private void suspense() {
        if (choisi < 0) return;     // il repart : le jeu répond par ses gains, ou ferme l'écran
        Coffre c = coffres[choisi];
        boolean sur = palier.sansPiege();
        int duree = sur ? Math.min(12, reglages.suspense(palier.numero())) : reglages.suspense(palier.numero());
        if (d == 0) {
            battement = 6;
            versX = c.x * 0.21;
            versY = -0.10;
            versZ = 1.25;
            c.choisir();
            for (int i = 0; i < 4; i++) if (i != choisi) coffres[i].clarte(9);
            temple.penombre(true, 6);
            titre.estomper();
            total.cacher(3);
            sous.cacher(3);
        }
        if (d >= 5 && d < duree) c.trembler(t, (d - 5) / (double) Math.max(1, duree - 5));
        if (sur) {
            // rien à craindre : pas de coeur qui bat, trois notes qui montent
            for (int i = 0; i < 3; i++) if (d == 2 + 4 * i) son("attente", new double[]{1, 1.26, 1.5}[i]);
        } else if (d == battement && d < duree) {
            son("coeur");
            c.battre();
            cagnotte.battre();
            battement += (int) Math.max(4, 11 - 8.0 * d / duree);
        }
        // tout se tait et s'immobilise, le temps d'une inspiration
        if (d == duree) c.calmer();
        if (resultat != null && (d >= duree + 3 || presse && d >= 3)) {
            c.calmer();
            aller(resultat.gagne() ? Etat.GAGNE : Etat.PERDU);
        }
    }

    private int battement;

    // ------------------------------------------------------------------ gagné

    private static final int[] CUBES = {0, 12, 24, 40};
    private static final double[] TAILLES = {0.64, 0.80, 0.86, 0.96};

    private Decor.Objet lot;
    private int fin, nomme;
    /** Le plus rare des lots gagnés jusqu'ici, et sa couleur : celle de la pluie du bilan. */
    private int plusRare, couleurRare = OR;
    /** Les coffrets qu'il n'a pas pris, dans l'ordre où ils s'ouvrent : le piège en dernier. */
    private final List<Integer> autres = new ArrayList<>();
    private int ouverts;

    private void gagne() {
        Coffre c = coffres[choisi];
        Lot gain = resultat.coffres()[choisi];
        int rare = Math.clamp(resultat.rarete(), 0, 3);
        double bx = c.x, by = c.y() + Coffre.BOUCHE - 0.36, bz = c.z, hx = c.x * 0.845, hy = 2.20, hz = 0.75, taille = TAILLES[rare];
        if (d == 0) {
            // plus le lot est rare, plus il prend son temps
            nomme = rare == 3 ? 17 : 7;
            fin = Math.max(34, reglages.affichage()) + (rare == 3 ? 16 : 0);
            autres.clear();
            ouverts = 0;
            for (int i = 1; i < 4; i++) if (resultat.coffres()[(choisi + i) % 4] != null) autres.add((choisi + i) % 4);
            for (int i = 1; i < 4; i++) if (resultat.coffres()[(choisi + i) % 4] == null) autres.add((choisi + i) % 4);
            c.ouvrir(true);
            c.eclairer(0xFFD36A, 1);
            son("gagne");
            son("gagne-" + rare);
            secousse = 0.05 + 0.02 * rare;
            if (rare >= plusRare) {
                plusRare = rare;
                couleurRare = gain.couleur();
            }
            if (rare >= 2) {
                // plus près, et presque plus de côté : le coffret d'en face garde sa marge au bord de l'écran
                versZ += 0.3;
                versX *= 0.5;
            }
        }
        // il part du fond du coffret, deux pas après le couvercle, et n'a son contour qu'une fois dehors
        if (d == (suite.fragile ? 0 : 2)) lot = decor.fixe.objet(objet(gain.objet()), bx, by, bz, 0.20);
        if (d == 3) {
            if (CUBES[rare] > 0) eclats.jaillir(bx, by + 0.30, bz, 0.5, CUBES[rare], gain.couleur(), rare == 3 ? 1.2 : 1);
            if (rare == 3) temple.flammes(1.6, 6);
        }
        // le plus rare de tous : trois gerbes, la dernière jaillit des vasques, un éclat fait le tour du cercle, et le lot tourne sur lui-même
        if (rare == 3) {
            if (d == 10) for (int c2 = -1; c2 <= 1; c2 += 2) eclats.jaillir(bx + c2 * 0.75, by + 0.10, bz + 0.2, 0.3, 18, gain.couleur(), 1.15);
            if (d == 17) for (int c2 = -1; c2 <= 1; c2 += 2) eclats.jaillir(c2 * 4.7, 1.7, -0.3, 0.6, 26, gain.couleur(), 1.7);
            if (d == 17 || d == 37) temple.tour(suite, gain.couleur(), 16);
            if (d == 17) temple.flammes(2.0, 5);
            if (d >= 26 && d < 42 && d % 2 == 0) lot.aller(hx, hy, hz, taille, Allure.tour(gain.objet(), 45 * ((d - 24) / 2)), 2);
        }
        if (d == 4 && rare >= 2) temple.courir(suite, gain.couleur());
        // tout droit d'abord, jusqu'à passer le rebord, puis vers le joueur
        if (d >= 3 && d <= 13 && (suite.fragile ? d == 3 || d == 8 : d % 2 == 1)) {
            // sur une ligne fragile, deux longs mouvements au lieu de six petits
            int n = suite.fragile ? 5 : 2, fait = suite.fragile ? d + 5 : d;
            double haut = Allure.elan((fait - 1) / 9.0), m = Allure.douce((fait - 5) / 8.0);
            lot.aller(Allure.entre(bx, hx, m), Allure.entre(by, hy, haut), Allure.entre(bz, hz, m), taille * (0.30 + 0.70 * Allure.elan((fait - 1) / 12.0)), Allure.tour(gain.objet(), 0), n);
        }
        // une cage à trous aurait un contour autour de chaque trou
        if (d == 6 && gain.objet().getType() != Material.SPAWNER) lot.contour(gain.couleur());
        if (d >= 16 && d % 5 == 0 && d < fin - 8 && (rare < 3 || d > 42)) lot.aller(hx, hy + 0.03 * Math.sin(d / 7.0), hz, taille, Allure.tour(gain.objet(), Allure.balance(gain.objet(), 26) * Math.sin((d - 14) / 9.0)), 5);
        if (d == nomme) {
            // sous son coffret, sur le fût du piédestal
            double point = NOM * k() * (rare == 3 ? 1.4 : 1), l = Largeurs.de(gain.nom()) + 8;
            point = Math.min(point, 1.7 / l);
            double demi = l * point / 2, x = Math.clamp(ecran(c.x, 0.4, c.z, versX, versY, versZ)[0], -Math.max(0, BORD - demi), Math.max(0, BORD - demi));
            Component ecrit = ecrire(" " + gain.nom() + " ");
            if (rare == 3) nom.tomber(ecrit, x, NOM_Y * k(), point, l * point);
            else nom.claquer(ecrit, x, NOM_Y * k(), point);
            nom.fond(FOND);
        }
        // il s'écrase sur l'écran : la vue encaisse au même instant
        if (rare == 3 && d == nomme + Ecriteau.CHUTE - RETARD) coup = 0.085;
        if (rare == 3 && d == nomme + Ecriteau.CHUTE) son("nom-rare");
        // les autres s'ouvrent après lui, un par un ; le piège seul, en dernier
        int premier = nomme + 8;
        for (int i = ouverts; i < autres.size(); i++) if (d == premier + 2 * i + (resultat.coffres()[autres.get(i)] == null ? 4 : 0)) reveler(autres.get(ouverts++));
        if (!saitPasser && d == nomme + 10) inviter();
        if (presse && d >= 9 && d < fin - 9) {
            saitPasser = true;
            while (ouverts < autres.size()) reveler(autres.get(ouverts++));
            d = fin - 9;
        }
        // il se remet bien de face ; son double, dessiné sur l'écran, naît invisible, puis se pose exactement devant lui deux pas avant de partir
        if (d == fin - 8) lot.aller(hx, hy, hz, taille, Allure.tour(gain.objet(), 0), 4);
        double[] de = ecran(hx, hy, hz);
        double grand = taille / de[2];
        if (d == fin - 4) vol = plan.objet(objet(gain.objet()), de[0], de[1], 0.0001, VOL, Allure.tour(gain.objet(), 0));
        if (d == fin - 1) vol.objet(de[0], de[1], grand, VOL, null, 0);
        if (d == fin) {
            lot.contour(-1);
            cagnotte.remplir(resultat.cagnotte(), gain.id(), 4);
            nom.cacher(3);
            congedier();
            taire(3);
            temple.penombre(false, 8);
            if (rare == 3) temple.flammes(1, 8);
            for (int i : autres) coffres[i].ravaler();
            for (Coffre x : coffres) x.clarte(Decor.PLEINE);
            if (!resultat.dernier()) jeu.suivant.run();
            son("range");
        }
        if (d == fin + 1) {
            // il rejoint sa case en cloche ; la caméra ne recule qu'une fois qu'il est parti
            cadrer(0, 0, 0);
            Cagnotte.Place a = cagnotte.place(gain.id());
            int saut = suite.fragile ? 2 : 1;
            for (int q = saut; q <= 4; q += saut) {
                double u = q / 4.0, x = Allure.entre(de[0], a.x(), Allure.douce(u)), y = Allure.entre(de[1], a.y(), u * u) + 0.10 * Math.sin(Math.PI * u), g = Allure.entre(grand, a.large() * 1.35, Allure.douce(u));
                suite.dans(2 * (q - saut), vol, () -> vol.objet(x, y, g, VOL, null, 2 * saut));
            }
            suite.dans(1, lot, lot::retirer);
            suite.dans(8, vol, () -> {
                vol.retirer();
                cagnotte.arriver(gain.id());
                son("cagnotte");
            });
        }
        // le tout dernier palier : le bilan s'ouvre une fois ce lot dans la cagnotte
        if (resultat.dernier() && d == fin + 10) jeu.partir.run();
        // les couvercles se ferment, puis les coffrets s'envolent ; ceux du palier suivant tombent dès que les premiers sont hors de l'image
        if (d == fin + 2) for (int i = 0; i < 4; i++) coffres[i].partir(3 + i);
        if (d == fin + 5) son("envol");
        if (prochain != null && d >= fin + (salle(prochain.numero()) != salle(palier.numero()) ? 16 : 8)) {
            boolean salle = salle(prochain.numero()) != salle(palier.numero());
            palier = prochain;
            prochain = null;
            aller(salle ? Etat.VOYAGE : Etat.ARRIVEE);
        }
    }

    private PleinEcran.Piece vol;

    /** Ce qu'un autre coffret contenait vraiment, ou le piège. */
    private void reveler(int i) {
        Coffre c = coffres[i];
        Lot l = resultat.coffres()[i];
        c.clarte(l == null ? Decor.PLEINE : 13);
        c.reveler(l == null ? null : objet(l.objet()), l == null ? null : Allure.tour(l.objet(), 0), modeles.mal(), l == null ? ROUGE : 0x8F7BB8);
        son("couvercle");
        if (l == null) suite.dans(4, c, () -> son("piege-vu"));
    }

    // ------------------------------------------------------------------ perdu

    /** Le pas où le noir tombe : plus tard quand les maux ont de quoi emporter. */
    private int noir;

    private void perdu() {
        Coffre c = coffres[choisi];
        double by = c.y() + Coffre.BOUCHE;
        if (d == 0) {
            // le couvercle s'entrouvre, tout doucement
            c.incliner(-13, 9);
            c.eclairer(ROUGE, 6);
            titre.cacher(4);
            // le dernier voleur a le temps de prendre son lot et de sortir de l'image
            noir = cagnotte.vide() ? 43 : 19 + plonge(Math.min(8, cagnotte.taille()) - 1) + 25;
            son("grince");
        }
        if (d == 5 || d == 9) {
            int f = d == 5 ? 0 : 1;
            temple.eteindre(f, suite);
            fumer(f);
            temple.nuit(f == 0 ? 0.40 : 0.68, 3);
            for (int i = 0; i < 4; i++) {
                if (i == choisi) coffres[i].pied(f == 0 ? 9 : 5);
                else coffres[i].clarte(f == 0 ? 6 : 3);
            }
            son("souffle");
        }
        if (d == 11 || d == 15) son("coeur");
        if (d == 13) {
            maux.add(new Mal(c.x, by - 0.1, c.z));
            for (int i = 1; i < MAUX; i++) maux.add(new Mal(c.x, by - 0.1, c.z, i));
            for (int i = 0; i < Math.min(8, cagnotte.taille()); i++) voler(i, c, by);
        }
        if (d == 19) {
            c.ouvrir(true);
            temple.cercle(0xA01616);
            secousse = 0.16;
            son("maux");
        }
        if (d >= 19) for (Mal m : maux) m.avancer(d - 19);
        // il fond sur lui : la cagnotte se retire, il passerait au travers
        if (d == 19 + FOND_SUR_LUI) cagnotte.cacher(2);
        // il est sur lui : tout devient noir, le temps d'un claquement de mâchoires, puis on voit les voleurs à l'œuvre
        if (d == 19 + AVALE) {
            voile.fond(Allure.voile(1, 0x080104), 0);
            couvert = e.repere();
            son("avale");
        }
        // le noir est là chez lui aussi : la gueule s'en va derrière, et il se dissipe
        if (d == 19 + AVALE + 2) {
            if (couvert.depuis() < 1) {
                retenu = true;
                return;
            }
            maux.getFirst().refermer();
            voile.fond(0, 5);
            cagnotte.montrer(3);
        }
        if (d >= 19 && d < noir && d % 5 == 0) secousse = Math.max(secousse, 0.05);
        if (d == noir) {
            voile.fond(Allure.voile(0.90, 0x080104), 9);
            cadrer(0, 0, 0);
        }
        if (d == noir + 6) {
            boolean vide = cagnotte.vide();
            cagnotte.vider();
            titre.claquer(ecrire(textes.texte("plein-ecran.perdu")), 0, 0.20 * k(), TITRE * k() * 1.5);
            sous.montrer(ecrire(textes.texte(vide ? "plein-ecran.perdu-vide" : "plein-ecran.perdu-detail", "palier", Integer.toString(palier.numero()))), 0, 0.06 * k(), PHRASE * k() * 1.05);
            if (!vide) cagnotte.rappeler(-0.06 * k());
            son("perdu");
        }
        if (d == noir + 10) new Regards(plan, suite, TEXTES + 0.02);
        if (d == noir + 18) {
            son("reouverture");
            nom.fond(0);
            nom.montrer(ecrire(textes.texte(resultat.rouvre().isEmpty() ? "plein-ecran.reouverture-ouverte" : "plein-ecran.reouverture", "heure", resultat.rouvre())), 0, -0.20 * k(), PHRASE * k() * 0.95);
            inviter();
        }
        if (d == 330 || presse && d >= noir + 10) {
            jeu.perdu.run();
            aller(Etat.SORTIE);
        }
    }

    /** Quatre bouffées de fumée montent d'une vasque éteinte, attirées vers le milieu de la salle : à un champ de vision normal, le feu est au bord de l'image. */
    private void fumer(int cote) {
        for (int j = 0; j < 4; j++) {
            Decor.Image p = poussiere.get(cote * 4 + j);
            double vers = cote == 0 ? 1 : -1, x = Temple.feu(cote) + vers * (0.12 + 0.10 * j), derive = vers * (0.35 + 0.35 * hasard.nextDouble()), haut = 2.35 + 0.25 * j, z = Temple.FEU_Z + 0.45;
            suite.dans(2 + 2 * j, p, () -> {
                p.image("big_smoke_4", 0xCFC7E2);
                p.aller(x, 1.45, z, 0.45, 0.45, null, 0);
                p.force(1, 0);
            });
            suite.dans(3 + 2 * j, p, () -> {
                p.aller(x + derive, haut, z, 1.15, 1.15, null, 15);
                p.force(0, 15);
            });
        }
    }

    /** Le pas où le voleur de ce rang quitte le coffret : une fois la grande tête passée devant la cagnotte, puis à trois pas d'écart, moins s'ils sont nombreux. */
    private int plonge(int rang) {
        return AVALE - 4 + rang * Math.min(3, Math.max(1, 12 / Math.max(1, cagnotte.taille() - 1)));
    }

    /** Un des maux plonge sur un lot de la cagnotte et l'emporte hors de l'écran. */
    private void voler(int i, Coffre c, double by) {
        Cagnotte.Place p = cagnotte.place(i);
        double cote = p.x() < 0 || p.x() == 0 && i % 2 == 0 ? -1 : 1;
        double[][] route = {{p.x(), p.y() + 0.05, 1.6, 0.42}, {p.x() + cote * 0.22, -0.20, 1.5, 0.44}, {cote * 1.25, 0.20, 1.35, 0.46}, {cote * 2.9, 0.75, 1.2, 0.46}};
        double[][] trajet = new double[route.length + 2][], prise = new double[route.length][];
        trajet[0] = new double[]{c.x, by - 0.1, c.z, 0.05};
        trajet[1] = new double[]{c.x + 0.35 * cote, by + 0.75, c.z + 0.5, 0.40};
        for (int j = 0; j < route.length; j++) {
            double[] r = route[j], m = monde(r[0], r[1], r[2]);
            trajet[j + 2] = new double[]{m[0], m[1], m[2], r[3]};
            prise[j] = new double[]{r[0], r[1] - 0.05, p.large() * (1.1 + 0.2 * j)};
        }
        int depart = plonge(i);
        maux.add(new Mal(trajet, depart, 5));
        // la tête est sur lui au bout de dix pas : il part avec elle
        suite.dans(6 + depart + 10, this, () -> {
            cagnotte.emporter(i, new double[][]{prise[1], prise[2], prise[3]}, 5);
            son("emporte", 0.9 + 0.06 * i);
        });
    }

    // ------------------------------------------------------------------ bilan

    private int montes;

    /** Il repart gagnant : tout s'éclaire, et ses lots montent un par un devant lui. */
    private void bilan() {
        if (d == 0) {
            boolean partent = false;
            for (int i = 0; i < 4; i++) if (coffres[i].pose()) {
                coffres[i].partir(i);
                partent = true;
            }
            if (partent) son("envol");
            for (Coffre c : coffres) c.clarte(Decor.PLEINE);
            temple.penombre(false, 6);
            temple.flammes(1.55, 8);
            temple.cercle(Temple.ARCS, 8);
            cadrer(0, 0.10, 0.80);
            taire(3);
            nom.cacher(3);
            congedier();
        }
        // les piédestaux rentrent dans le sol, l'un après l'autre : la place est libre pour ses gains
        if (d >= 6 && d <= 9) coffres[d - 6].ranger();
        if (d == 6) son("socles");
        // entre deux cartes, le tourbillon ferait une bande vive
        if (d >= 6 && d <= 9) temple.portail(new int[]{13, 10, 8, 6}[d - 6]);
        boolean videe = resultat != null && resultat.dernier();
        if (d == 10) {
            String vide = textes.texte("plein-ecran.videe");
            if (videe) titre.tomber(ecrire(vide), 0, TITRE_Y * k(), TITRE * k() * 1.22, Largeurs.de(vide) * TITRE * k() * 1.22);
            else titre.claquer(ecrire(textes.texte("plein-ecran.bilan")), 0, (TITRE_Y + 0.006) * k(), TITRE * k() * 1.15);
            sous.montrer(ecrire(textes.texte("plein-ecran." + (videe ? "videe-detail" : nouveauRecord ? "bilan-record" : "bilan-detail"), "palier", Integer.toString(palierGagne()))), 0, (SOUS_Y + (videe ? 0.002 : 0.014)) * k(), PHRASE * k());
            montes = d + cagnotte.monter((videe ? -0.02 : -0.005) * k(), rang -> son("monte", Math.pow(2, Math.min(rang, 12) * 2 / 12.0)));
            son(videe ? "videe" : "gains");
        }
        // une pluie d'or et de la couleur de son lot le plus rare : douze éclats, et quatre de plus par palier gagné. La boîte vidée en a trois, et le cercle tourne
        if (d == 13 || videe && (d == 21 || d == 29)) for (int c = -1; c <= 1; c += 2) {
            int n = videe ? 32 : Math.min(70, 12 + 4 * palierGagne()) / 2;
            eclats.jaillir(c * 3.8, 1.5, 0.4, 1.4, n / 2, OR, 1.6, 1.5);
            eclats.jaillir(c * 3.8, 1.5, 0.4, 1.4, n - n / 2, couleurRare, 1.6, 1.5);
        }
        if (videe && (d == 14 || d == 32)) temple.tour(suite, OR, 16);
        if (videe && d == 10 + Ecriteau.CHUTE - RETARD) coup = 0.085;
        if (d >= 12 && d == montes + 6) inviter();
        if (d == 300 || presse && d > 14 && d >= montes) aller(Etat.SORTIE);
    }

    private int palierGagne() {
        return resultat != null ? palier.numero() : Math.max(1, palier.numero() - 1);
    }

    // ------------------------------------------------------------------ sortie

    private void sortie() {
        if (d == 0) {
            son("portes");
            cadrer(0, 0, 0);
            congedier();
            suite.oublier(dedans);
            dedans.attendre();
            suite.dans(DEPART, dedans, () -> {
                dedans.claquer(CLAQUE);
                couvert = e.repere();
            });
        }
        if (d == CHOC) cogner(dedans);
        // jointes des deux côtés : c'est là que la vue revient au monde
        if (d == JOINTES) {
            if (couvert.depuis() < CLAQUE) {
                retenu = true;
                return;
            }
            e.regarder(e.sol);
        }
        // dès qu'elles s'ouvrent sur le monde, sa main, sa barre d'objets et ses mouvements lui sont rendus
        if (d == JOINTES + 2) {
            e.rendre();
            rendu = true;
            suite.vider();
            son("sortie");
            devant.ouvrir(12);
        }
        if (d == JOINTES + 14) fini = true;
    }

    // ------------------------------------------------------------------ caméra

    /** Son jeu montre une place de la caméra trois pas plus tard que ce qui est écrit ou dessiné : un choc se donne d'autant à l'avance. */
    private static final int RETARD = 3;
    /** Les trois premiers pas d'un mouvement qui ne répond pas à un clic : elle s'ébranle au lieu de partir à pleine vitesse. */
    private static final double[] EBRANLE = {0.15, 0.45, 0.80};
    private int ebranle = EBRANLE.length;

    /** Elle ira là, en s'ébranlant d'abord. */
    private void cadrer(double x, double y, double z) {
        versX = x;
        versY = y;
        versZ = z;
        ebranle = 0;
    }

    /** Elle rejoint sa place en douceur, et tremble quand ça cogne. */
    private void camera() {
        if (etat != Etat.VOYAGE) {
            double part = ebranle < EBRANLE.length ? EBRANLE[ebranle++] : 1;
            camX += (versX - camX) * 0.24 * part;
            camY += (versY - camY) * 0.24 * part;
            camZ += (versZ - camZ) * 0.20 * part;
        }
        double tx = 0, ty = 0;
        if (secousse > 0.004) {
            tx = secousse * (hasard.nextDouble() - 0.5);
            ty = secousse * (hasard.nextDouble() - 0.5);
            secousse *= 0.72;
        } else secousse = 0;
        if (Math.abs(coup) > 0.004) {
            ty -= coup;
            coup *= -0.5;
        } else coup = 0;
        double x = camX + tx, y = camY + ty;
        if (Math.abs(x - dernier[0]) + Math.abs(y - dernier[1]) + Math.abs(camZ - dernier[2]) > 0.0008) {
            plan.deplacer(x, y, camZ);
            dernier = new double[]{x, y, camZ};
        }
    }

    private double[] dernier = {0, 0, 0};

    /** Où un point du temple se voit à l'écran, et à quelle distance de l'œil. */
    private double[] ecran(double x, double y, double z) {
        return ecran(x, y, z, camX, camY, camZ);
    }

    /** Pareil, une fois la caméra arrivée là. */
    private static double[] ecran(double x, double y, double z, double cx, double cy, double cz) {
        double vx = x - cx, vy = y - Temple.OEIL - cy, vz = z - Temple.RECUL + cz, loin = -vy * SIN - vz * COS;
        return new double[]{vx / loin, (vy * COS - vz * SIN) / loin, loin};
    }

    /** L'inverse : le point du temple qui se voit à cet endroit, à cette distance de l'œil. */
    private double[] monde(double ex, double ey, double loin) {
        return new double[]{camX + ex * loin, Temple.OEIL + camY + loin * (ey * COS - SIN), Temple.RECUL - camZ - loin * (COS + ey * SIN)};
    }
}
