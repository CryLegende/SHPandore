package org.Cry_Legende.sHPandore;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReouvertureTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final long JOUR = 24 * 3_600_000L;
    private static final Reouverture MINUIT = new Reouverture(true, LocalTime.MIDNIGHT, PARIS, JOUR);
    private static final Reouverture DELAI = new Reouverture(false, LocalTime.MIDNIGHT, PARIS, JOUR);

    private static long a(int annee, int mois, int jour, int heure, int minute, int seconde) {
        return ZonedDateTime.of(annee, mois, jour, heure, minute, seconde, 0, PARIS).toInstant().toEpochMilli();
    }

    @Test
    void minuitSuivantQuelleQueSoitLHeureDeLaPartie() {
        long minuit = a(2026, 12, 25, 0, 0, 0);
        assertEquals(minuit, MINUIT.apres(a(2026, 12, 24, 0, 0, 0)));
        assertEquals(minuit, MINUIT.apres(a(2026, 12, 24, 13, 30, 0)));
        assertEquals(minuit, MINUIT.apres(a(2026, 12, 24, 23, 59, 59)));
        // commencée pile à la remise : c'est la partie du jour, la suivante est au minuit d'après
        assertEquals(a(2026, 12, 26, 0, 0, 0), MINUIT.apres(minuit));
    }

    @Test
    void personneNAttendPlusLongtempsQuAvec24Heures() {
        // le passage de 24 h à minuit, pour chaque minute des deux jours qui précèdent le démarrage du 25/12
        long demarrage = a(2026, 12, 25, 6, 0, 0);
        for (long debut = demarrage - 2 * JOUR; debut <= demarrage; debut += 60_000) {
            assertTrue(MINUIT.apres(debut) <= DELAI.apres(debut), "partie de " + debut);
        }
    }

    @Test
    void changementsDHeure() {
        // 28 mars 2027 : journée de 23 heures ; 31 octobre 2027 : journée de 25 heures
        assertEquals(23 * 3_600_000L, MINUIT.apres(a(2027, 3, 28, 0, 0, 0)) - a(2027, 3, 28, 0, 0, 0));
        assertEquals(25 * 3_600_000L, MINUIT.apres(a(2027, 10, 31, 0, 0, 0)) - a(2027, 10, 31, 0, 0, 0));
        // une heure qui n'existe pas ce jour-là (2 h 30 le 28 mars) ou qui existe deux fois (le 31 octobre)
        Reouverture nuit = new Reouverture(true, LocalTime.of(2, 30), PARIS, JOUR);
        for (long debut = a(2027, 3, 27, 0, 0, 0); debut < a(2027, 3, 30, 0, 0, 0); debut += 600_000) {
            assertTrue(nuit.apres(debut) > debut && nuit.apres(debut) - debut <= 25 * 3_600_000L);
        }
        for (long debut = a(2027, 10, 30, 0, 0, 0); debut < a(2027, 11, 2, 0, 0, 0); debut += 600_000) {
            assertTrue(nuit.apres(debut) > debut && nuit.apres(debut) - debut <= 25 * 3_600_000L);
        }
    }

    @Test
    void triAuDemarrage() {
        // une partie est « finie » exactement quand elle ne retient plus son joueur
        for (Reouverture r : new Reouverture[]{MINUIT, DELAI, new Reouverture(true, LocalTime.of(6, 0), PARIS, JOUR)}) {
            long maintenant = a(2026, 12, 25, 6, 0, 0);
            long finies = r.finies(maintenant);
            for (long debut = maintenant - 3 * JOUR; debut <= maintenant; debut += 30_000) {
                assertEquals(debut <= finies, r.apres(debut) <= maintenant, r + " partie de " + debut);
            }
        }
    }

    @Test
    void heureEcrite() {
        assertEquals("minuit", MINUIT.texte(a(2026, 12, 25, 0, 0, 0)));
        assertEquals("6 h", MINUIT.texte(a(2026, 12, 25, 6, 0, 0)));
        assertEquals("18 h 05", MINUIT.texte(a(2026, 12, 25, 18, 5, 0)));
    }

    @Test
    void reglages() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("reouverture", "heure");
        c.set("heure-de-reouverture", "00:00");
        c.set("fuseau", "Europe/Paris");
        c.set("delai-heures", 24);
        assertEquals(MINUIT, Reouverture.lire(c));
        c.set("reouverture", "delai");
        c.set("delai-heures", 0.5);
        assertEquals(1_800_000L, Reouverture.lire(c).apres(0));
        // 6:30 sans guillemets : YAML rend 390
        assertEquals(LocalTime.of(6, 30), Reouverture.lireHeure(390));
        assertEquals(LocalTime.of(6, 30), Reouverture.lireHeure("6:30"));
        assertThrows(IllegalArgumentException.class, () -> Reouverture.lireHeure("25:00"));
        assertThrows(IllegalArgumentException.class, () -> Reouverture.lireHeure(null));
        c.set("fuseau", "Paris");
        assertThrows(IllegalArgumentException.class, () -> Reouverture.lire(c));
        c.set("fuseau", "Europe/Paris");
        c.set("reouverture", "jour");
        assertThrows(IllegalArgumentException.class, () -> Reouverture.lire(c));
    }
}
