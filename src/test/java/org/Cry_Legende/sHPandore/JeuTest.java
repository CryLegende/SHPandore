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
        return new Recompense(id, 0, id, Material.STONE, "STONE", List.of(), List.of("give {joueur} stone {quantite}"), "", q, w);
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
    void attenteParPalier() {
        org.bukkit.configuration.file.YamlConfiguration c = new org.bukkit.configuration.file.YamlConfiguration();
        assertEquals(30, Reglages.PleinEcran.lire(c).suspense(7));
        c.set("suspense-ticks", 24);
        assertEquals(24, Reglages.PleinEcran.lire(c).suspense(60));
        c.set("suspense-ticks", null);
        c.set("suspense-ticks.1-5", 30);
        c.set("suspense-ticks.6-15", 36);
        c.set("suspense-ticks.20", 900);
        Reglages.PleinEcran e = Reglages.PleinEcran.lire(c);
        assertEquals(30, e.suspense(1));
        assertEquals(30, e.suspense(5));
        assertEquals(36, e.suspense(6));
        assertEquals(36, e.suspense(17), "un palier oublié garde l'attente d'avant");
        assertEquals(100, e.suspense(20), "cinq secondes au plus");
        assertEquals(100, e.suspense(60));
        c.set("suspense-ticks.5-1", 30);
        assertThrows(IllegalArgumentException.class, () -> Reglages.PleinEcran.lire(c));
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
                for (int pieges = 1; pieges <= 3; pieges++) {
                    Recompense[] perdu = Jeu.coffres(toutes, 1, choisi, false, pieges, hasard);
                    assertNull(perdu[choisi]);
                    assertEquals(pieges, nulls(perdu));
                    Recompense[] gagne = Jeu.coffres(toutes, 1, choisi, true, pieges, hasard);
                    assertNotNull(gagne[choisi]);
                    assertEquals(pieges, nulls(gagne));
                }
                Recompense[] libre = Jeu.coffres(toutes, 5, choisi, true, 0, hasard);
                assertEquals(0, nulls(libre));
            }
        }
    }

    /** Ce que l'écran annonce suit la vraie chance, avec toujours un coffre piégé et un bon coffre. */
    @Test
    void nombreDePiegesDApresLaChance() {
        assertEquals(1, Jeu.pieges(80));
        assertEquals(1, Jeu.pieges(65));
        assertEquals(2, Jeu.pieges(50));
        assertEquals(2, Jeu.pieges(40));
        assertEquals(3, Jeu.pieges(25));
        assertEquals(1, Jeu.pieges(100));
        assertEquals(3, Jeu.pieges(0));
    }

    /** Aucune place n'est plus souvent piégée qu'une autre : rien à deviner. */
    @Test
    void piegesPartoutAussiSouvent() {
        List<Recompense> toutes = List.of(recompense("a", 1, 1));
        RandomGenerator hasard = new java.util.Random(5);
        int[] vus = new int[4];
        for (int i = 0; i < 30_000; i++) {
            Recompense[] c = Jeu.coffres(toutes, 1, 1, true, 2, hasard);
            for (int j = 0; j < 4; j++) {
                vus[j] += c[j] == null ? 1 : 0;
            }
        }
        assertEquals(0, vus[1]);
        for (int j : new int[]{0, 2, 3}) {
            assertTrue(Math.abs(vus[j] / 30_000.0 - 2 / 3.0) < 0.02, "coffre " + j + " : " + vus[j]);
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
        Recompense deuxCommandes = new Recompense("b", 1, "b", Material.STONE, "STONE", List.of(),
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
