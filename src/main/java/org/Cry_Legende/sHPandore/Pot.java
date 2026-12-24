package org.Cry_Legende.sHPandore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * La gagnotte d'une partie ou le contenu d'une remise : les lots gagnés regroupés par récompense. Chaque lot garde les
 * commandes et la ligne de chat de sa récompense telles qu'elles étaient au moment du gain : changer la config ensuite ne
 * change pas ce qu'un joueur a déjà gagné. Écrit en JSON dans la base.
 */
final class Pot {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** Une récompense gagnée. Les commandes gardent {joueur} ; {quantite} est remplacé à la remise. */
    static final class Lot {
        String id;
        int quantite;
        String ligne = "";
        List<String> commandes = new ArrayList<>();
    }

    static final class Contenu {
        int palier;
        List<Lot> lots = new ArrayList<>();

        /** Ajoute une récompense gagnée ; une récompense déjà dans le pot voit sa quantité augmenter. */
        void ajouter(Recompense r, int quantite) {
            for (Lot l : lots) {
                if (l.id.equals(r.id)) {
                    l.quantite += quantite;
                    return;
                }
            }
            Lot l = new Lot();
            l.id = r.id;
            l.quantite = quantite;
            l.ligne = r.ligne;
            l.commandes = new ArrayList<>(r.commandes);
            lots.add(l);
        }
    }

    private Pot() {
    }

    static String ecrire(Contenu c) {
        return GSON.toJson(c);
    }

    static Contenu lire(String json) {
        Contenu c = GSON.fromJson(json, Contenu.class);
        if (c == null) {
            return new Contenu();
        }
        if (c.lots == null) {
            c.lots = new ArrayList<>();
        }
        for (Lot l : c.lots) {
            if (l.commandes == null) {
                l.commandes = new ArrayList<>();
            }
            if (l.ligne == null) {
                l.ligne = "";
            }
        }
        return c;
    }

    /** Une commande d'un lot pour un joueur, la quantité et le nom remplacés. */
    static String commande(String commande, Lot l, String joueur) {
        return Textes.remplacer(commande, "joueur", joueur, "quantite", Integer.toString(l.quantite));
    }

    /**
     * Donne chaque lot : {@code annonce}, puis ses commandes dans l'ordre. Rend ce qui a été refusé : les lots concernés, avec
     * leurs seules commandes refusées. Redonner ce reste ne donne donc rien deux fois.
     */
    static Contenu donner(Contenu pot, String joueur, Consumer<Lot> annonce, Predicate<String> lancer) {
        Contenu reste = new Contenu();
        reste.palier = pot.palier;
        for (Lot lot : pot.lots) {
            annonce.accept(lot);
            List<String> refusees = new ArrayList<>();
            for (String c : lot.commandes) {
                if (!lancer.test(commande(c, lot, joueur))) {
                    refusees.add(c);
                }
            }
            if (!refusees.isEmpty()) {
                Lot r = new Lot();
                r.id = lot.id;
                r.quantite = lot.quantite;
                r.ligne = lot.ligne;
                r.commandes = refusees;
                reste.lots.add(r);
            }
        }
        return reste;
    }

    static String ligne(Lot l) {
        return Textes.remplacer(l.ligne, "quantite", Integer.toString(l.quantite));
    }
}
