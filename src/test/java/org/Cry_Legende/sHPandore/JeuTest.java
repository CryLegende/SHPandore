package org.Cry_Legende.sHPandore;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeuTest {

    private static Recompense recompense(String id, int quantite, int poids) {
        int[] q = new int[61];
        int[] w = new int[61];
        java.util.Arrays.fill(q, quantite);
        java.util.Arrays.fill(w, poids);
        return new Recompense(id, 0, id, Material.STONE, List.of(), List.of("give {joueur} stone {quantite}"), "", q, w);
    }

    @Test
    void tranches() {
        assertEquals(List.of(9, 10, 11, 20, 22), Tranches.liste("9-11,20,22", "x"));
        assertEquals(List.of(), Tranches.liste("", "x"));
        assertEquals(60, Tranches.borne("60", "x")[1]);
        assertThrows(IllegalArgumentException.class, () -> Tranches.borne("5-1", "x"));
        assertThrows(IllegalArgumentException.class, () -> Tranches.borne("a", "x"));
    }

    @Test
    void palierSansPiege() {
        assertTrue(Jeu.sansPiege(5, 0, true, 5));
        assertTrue(Jeu.sansPiege(60, 0, true, 5));
        assertFalse(Jeu.sansPiege(6, 0, true, 5));
        assertFalse(Jeu.sansPiege(5, 0, false, 5));
        assertTrue(Jeu.sansPiege(7, 1, false, 5));
    }

    @Test
    void tirageAuPoidsEtAbsentSiPoidsNul() {
        Recompense a = recompense("a", 1, 3);
        Recompense b = recompense("b", 1, 1);
        Recompense c = recompense("c", 1, 0);
        List<Recompense> toutes = List.of(a, b, c);
        int[] comptes = new int[2];
        java.util.Random hasard = new java.util.Random(7);
        for (int i = 0; i < 40_000; i++) {
            Recompense r = Jeu.tirer(toutes, 1, hasard);
            comptes[r == a ? 0 : 1]++;
            assertTrue(r != c);
        }
        double part = comptes[0] / 40_000.0;
        assertTrue(Math.abs(part - 0.75) < 0.02, "part de a : " + part);
        assertNull(Jeu.tirer(List.of(c), 1, hasard));
    }

    @Test
    void chancesDeGagner() {
        java.util.Random hasard = new java.util.Random(3);
        int gagnes = 0;
        for (int i = 0; i < 20_000; i++) {
            if (Jeu.gagne(25, hasard)) {
                gagnes++;
            }
        }
        assertTrue(Math.abs(gagnes / 20_000.0 - 0.25) < 0.02);
        assertFalse(Jeu.gagne(0, hasard));
        assertTrue(Jeu.gagne(100, hasard));
    }

    @Test
    void coffresPiegesOuNon() {
        List<Recompense> toutes = List.of(recompense("a", 1, 1));
        RandomGenerator hasard = new java.util.Random(11);
        for (int choisi = 0; choisi < 4; choisi++) {
            for (int essai = 0; essai < 200; essai++) {
                Recompense[] perdu = Jeu.coffres(toutes, 1, choisi, false, false, hasard);
                assertNull(perdu[choisi]);
                assertEquals(1, nulls(perdu));
                Recompense[] gagne = Jeu.coffres(toutes, 1, choisi, true, false, hasard);
                assertNotNull(gagne[choisi]);
                assertEquals(1, nulls(gagne));
                Recompense[] libre = Jeu.coffres(toutes, 5, choisi, true, true, hasard);
                assertEquals(0, nulls(libre));
            }
        }
    }

    @Test
    void gagnotteRegroupeParRecompense() {
        Pot.Contenu c = new Pot.Contenu();
        Recompense a = recompense("a", 1, 1);
        Recompense b = recompense("b", 1, 1);
        c.ajouter(a, 2);
        c.ajouter(b, 1);
        c.ajouter(a, 3);
        assertEquals(2, c.lots.size());
        assertEquals(5, c.lots.get(0).quantite);
        Pot.Contenu relu = Pot.lire(Pot.ecrire(c));
        assertEquals(5, relu.lots.get(0).quantite);
        assertEquals(List.of("give Alix stone 5", "give Alix stone 1"), donnees(relu, "Alix"));
        assertEquals(0, Pot.lire("").lots.size());
    }

    /** Une remise « ECHEC » redonnée ne donne que ce qui avait été refusé, jamais le reste une deuxième fois. */
    @Test
    void remiseEnEchecNeRedonneQueLeReste() {
        Pot.Contenu pot = new Pot.Contenu();
        pot.palier = 12;
        pot.ajouter(recompense("a", 1, 1), 2);
        Recompense deuxCommandes = new Recompense("b", 1, "b", Material.STONE, List.of(),
                List.of("cles donner {joueur} {quantite}", "give {joueur} dirt {quantite}"), "+{quantite} b", new int[61], new int[61]);
        pot.ajouter(deuxCommandes, 3);

        List<String> lignes = new ArrayList<>();
        Pot.Contenu reste = Pot.donner(pot, "Alix", l -> lignes.add(Pot.ligne(l)), c -> !c.startsWith("cles"));
        assertEquals(List.of("", "+3 b"), lignes);

        // relu dans la base, le plugin des clés est revenu : seules les clés partent, avec la même quantité
        Pot.Contenu relu = Pot.lire(Pot.ecrire(reste));
        assertEquals(12, relu.palier);
        assertEquals(List.of("cles donner Alix 3"), donnees(relu, "Alix"));

        // encore refusées : il reste la même chose à donner
        assertEquals(Pot.ecrire(reste), Pot.ecrire(Pot.donner(relu, "Alix", l -> { }, c -> false)));
        // tout est passé : plus rien à donner
        assertEquals(0, Pot.donner(relu, "Alix", l -> { }, c -> true).lots.size());
    }

    /** Les commandes lancées pour ce pot, toutes acceptées. */
    private static List<String> donnees(Pot.Contenu pot, String joueur) {
        List<String> out = new ArrayList<>();
        Pot.donner(pot, joueur, l -> { }, out::add);
        return out;
    }

    @Test
    void duree() {
        assertEquals("3h12m05s", Nombres.duree(3 * 3600 + 12 * 60 + 5));
        assertEquals("12m05s", Nombres.duree(12 * 60 + 5));
        assertEquals("7s", Nombres.duree(7));
        assertEquals("1 500 000", Nombres.entier(1_500_000));
    }

    @Test
    void pointsDExp() {
        assertEquals(0, Paiement.Experience.pointsAuNiveau(0));
        assertEquals(352, Paiement.Experience.pointsAuNiveau(16));
        assertEquals(1395, Paiement.Experience.pointsAuNiveau(30));
        assertEquals(2920, Paiement.Experience.pointsAuNiveau(40));
    }

    private static int nulls(Recompense[] r) {
        int n = 0;
        for (Recompense x : r) {
            if (x == null) {
                n++;
            }
        }
        return n;
    }
}
