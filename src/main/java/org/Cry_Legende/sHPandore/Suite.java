package org.Cry_Legende.sHPandore;

import java.util.ArrayList;
import java.util.List;

/** Ce qui doit arriver dans quelques pas. Chaque geste se rattache à ce qu'il anime : l'oublier n'arrête que lui. */
final class Suite {

    private record Geste(int quand, Object de, Runnable quoi) {
    }

    private final List<Geste> gestes = new ArrayList<>();
    private int t;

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
