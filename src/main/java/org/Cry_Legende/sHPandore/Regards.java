package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.ecran.PleinEcran;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Après la perte, les maux regardent encore : des paires d'yeux s'ouvrent dans le noir, clignent, jettent un œil au texte, se referment. Loin de lui, et sans rien éclairer. */
final class Regards {

    /** Milieu de chaque paire et sa taille. Les trois dernières ne se voient qu'à un grand champ de vision. */
    private static final double[][] PLACES = {{-0.95, 0.33, 1.5}, {1.02, 0.12, 1.1}, {-0.88, -0.42, 1.0}, {0.84, -0.47, 1.4}, {0.72, 0.54, 0.9}, {-1.85, -0.30, 1.9}, {1.95, 0.70, 1.6}, {1.70, -0.75, 2.1}};
    private static final int ROUGE = 0xFFA81414, CLAIR = 0xFFD89A72;
    private static final double RIEN = 0.000001;

    private final Suite suite;
    private final double loin;
    private final Random hasard = new Random();
    private final List<PleinEcran.Piece[]> yeux = new ArrayList<>();
    /** Ceux qui sont ouverts, et vers où chacun regarde : 0 droit devant, -1 ou 1 de côté. */
    private final boolean[] ouverts = new boolean[PLACES.length];
    private final int[] cotes = new int[PLACES.length];
    private int dernier = -1;

    Regards(PleinEcran.Plan plan, Suite suite, double loin) {
        this.suite = suite;
        this.loin = loin;
        for (int i = 0; i < PLACES.length; i++) {
            PleinEcran.Piece[] p = new PleinEcran.Piece[4];
            for (int j = 0; j < 4; j++) p[j] = plan.rectangle(PLACES[i][0], PLACES[i][1], RIEN, RIEN, 0, loin - (j > 1 ? 0.002 : 0), j > 1 ? CLAIR : ROUGE);
            yeux.add(p);
            int rang = i;
            suite.dans(8 + 9 * i + hasard.nextInt(8), this, () -> ouvrir(rang));
        }
        suite.dans(34, this, this::regarder);
    }

    /** Une paire après l'autre jette un œil de côté, le plus souvent vers le texte, puis revient au joueur. */
    private void regarder() {
        for (int essai = 1; essai <= PLACES.length; essai++) {
            int i = (dernier + essai) % PLACES.length;
            if (!ouverts[i]) continue;
            dernier = i;
            cotes[i] = PLACES[i][0] < 0 == hasard.nextInt(4) > 0 ? 1 : -1;
            poser(i, 1, 1);
            suite.dans(13 + hasard.nextInt(8), this, () -> {
                cotes[i] = 0;
                if (ouverts[i]) poser(i, 1, 1);
            });
            break;
        }
        suite.dans(16 + hasard.nextInt(10), this, this::regarder);
    }

    /** {@code part} : de combien les paupières sont levées. */
    private void poser(int i, double part, int ticks) {
        double[] o = PLACES[i];
        double l = 0.026 * o[2], h = 0.022 * o[2] * part, ecart = 0.030 * o[2];
        for (int j = 0; j < 4; j++) {
            int cote = j % 2 == 0 ? -1 : 1;
            boolean clair = j > 1;
            // le point clair est en bas, vers le nez, comme sur leur visage ; de côté, les deux vont du même
            double point = !clair ? 0 : cotes[i] == 0 ? -cote * l / 4 : cotes[i] * l / 4;
            yeux.get(i)[j].rectangle(o[0] + cote * ecart + point, o[1] - (clair ? h / 4 : 0), Math.max(RIEN, clair ? l / 2 : l), Math.max(RIEN, clair ? h / 2 : h), 0, loin - (clair ? 0.002 : 0), ticks);
        }
    }

    private void ouvrir(int i) {
        cotes[i] = 0;
        ouverts[i] = true;
        poser(i, 1, 4);
        int garde = 30 + hasard.nextInt(50);
        suite.dans(garde, this, () -> {
            ouverts[i] = false;
            poser(i, 0, 1);
        });
        // un clignement, ou bien il s'en va et revient plus tard
        suite.dans(garde + (hasard.nextInt(3) > 0 ? 3 : 25 + hasard.nextInt(40)), this, () -> ouvrir(i));
    }
}
