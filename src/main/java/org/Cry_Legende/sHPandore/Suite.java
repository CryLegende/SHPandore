package org.Cry_Legende.sHPandore;

import java.util.ArrayList;
import java.util.List;

/** Ce qui doit arriver dans quelques pas. Chaque geste se rattache à ce qu'il anime : l'oublier n'arrête que lui. */
final class Suite {

    private record Geste(int quand, Object de, Runnable quoi) {
    }

    private final List<Geste> gestes = new ArrayList<>();
    private int t;
    /** La connexion du joueur est petite : ce qui n'ajoute qu'une nuance ne part pas, pour que le reste arrive à l'heure. */
    boolean lente;
    /** Elle décroche : un mouvement part en un seul long envoi, sinon il se jouerait en deux images quand tout arrive ensemble. */
    boolean fragile;

    /** Pas à laisser entre la naissance d'une pièce, ou sa mise en place, et son premier mouvement : ils ne doivent pas arriver chez lui dans le même tick. */
    int air() {
        return fragile ? 3 : 1;
    }

    void dans(int pas, Object de, Runnable quoi) {
        if (pas <= 0) quoi.run();
        else gestes.add(new Geste(t + pas, de, quoi));
    }

    void oublier(Object de) {
        gestes.removeIf(g -> g.de == de);
    }

    /** Plus rien n'est attendu. */
    void vider() {
        gestes.clear();
    }

    int maintenant() {
        return t;
    }

    void avancer(int pas) {
        t = pas;
        List<Geste> venus = new ArrayList<>();
        gestes.removeIf(g -> g.quand <= pas && venus.add(g));
        for (Geste g : venus) g.quoi.run();
    }
}
