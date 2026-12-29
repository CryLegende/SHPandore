package org.Cry_Legende.sHPandore;

import org.bukkit.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Une cagnotte que la base n'a pas pu écrire : réessayée, écrite une fois, donnée une fois. */
class RetenuesTest {

    private static final UUID ALIX = new UUID(0, 1);
    private static final UUID BENE = new UUID(0, 2);

    private final List<String> console = new ArrayList<>();
    /** Ce que la base a écrit : « nom état contenu ». */
    private final List<String> ecrites = new ArrayList<>();
    private final Logger log = Logger.getAnonymousLogger();
    private long maintenant = 1_000_000;
    private boolean coupee;
    private String refusee = "";
    private int essais;
    private Retenues retenues;

    @BeforeEach
    void preparer() {
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                console.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        retenues = new Retenues((c, statut) -> {
            essais++;
            if (coupee || c.nom.equals(refusee)) {
                throw new java.sql.SQLException("base coupée");
            }
            ecrites.add(c.nom + " " + statut + " " + Pot.lire(c.contenu()).lots.size());
            return ecrites.size();
        }, () -> maintenant, log);
    }

    private static Pot.Contenu pot(int palier) {
        Pot.Contenu c = new Pot.Contenu();
        c.palier = palier;
        c.ajouter(new Recompense("a", 0, "a", Material.STONE, "STONE", List.of(), List.of("give {joueur} stone {quantite}"), "", new int[61], new int[61]), palier);
        return c;
    }

    @Test
    void ecriteUneFoisQuandLaBaseRepond() {
        retenues.garder(ALIX, "Alix", pot(3), 10, Retenues.Etat.A_DONNER);
        retenues.essayer();
        retenues.essayer();
        assertEquals(List.of("Alix ATTENTE 1"), ecrites);
        assertFalse(retenues.retient(ALIX));
        assertEquals(List.of(), console);
    }

    /** Une panne d'une heure : l'attente s'allonge, une ligne au début, une à la fin, une seule écriture. */
    @Test
    void reessayeeDeMoinsEnMoinsSouvent() {
        coupee = true;
        retenues.garder(ALIX, "Alix", pot(3), 10, Retenues.Etat.A_DONNER);
        retenues.essayer();
        long debut = maintenant;
        List<Long> aPartirDe = new ArrayList<>();
        for (; maintenant < debut + 3_600_000; maintenant += 30_000) {
            if (retenues.aReessayer()) {
                aPartirDe.add((maintenant - debut) / 1000);
                retenues.essayer();
            }
        }
        assertEquals(List.of(30L, 90L, 210L, 450L, 930L), aPartirDe.subList(0, 5));
        for (int i = 6; i < aPartirDe.size(); i++) {
            assertEquals(600, aPartirDe.get(i) - aPartirDe.get(i - 1));
        }
        assertEquals(1, console.size(), console.toString());
        assertTrue(console.getFirst().contains("Alix") && console.getFirst().contains("base coupée") && console.getFirst().contains("\"palier\":3"));

        coupee = false;
        maintenant += 600_000;
        assertTrue(retenues.aReessayer());
        retenues.essayer();
        assertEquals(List.of("Alix ATTENTE 1"), ecrites);
        assertEquals(2, console.size(), console.toString());
        assertFalse(retenues.aReessayer());
    }

    /** Dix joueurs partent pendant la panne : la base n'est pas attendue dix fois de suite, et tout est écrit à son retour. */
    @Test
    void unSeulEssaiParRepit() {
        coupee = true;
        for (int i = 0; i < 10; i++) {
            retenues.garder(new UUID(1, i), "Joueur" + i, pot(2), 10, Retenues.Etat.A_DONNER);
            retenues.essayer();
        }
        assertEquals(1, essais);
        assertEquals(10, console.size());
        coupee = false;
        maintenant += Retenues.REPIT;
        retenues.essayer();
        assertEquals(10, ecrites.size());
        assertEquals(20, console.size());
    }

    /** Il revient pendant la panne : il reçoit la vraie cagnotte, une fois, et la base la note comme donnée à son retour. */
    @Test
    void joueurRevenuPendantLaPanne() {
        coupee = true;
        retenues.garder(ALIX, "Alix", pot(7), 10, Retenues.Etat.A_DONNER);
        retenues.garder(BENE, "Bene", pot(2), 11, Retenues.Etat.A_DONNER);
        retenues.essayer();
        List<Retenues.Cagnotte> prises = retenues.prendre(ALIX);
        assertEquals(1, prises.size());
        assertEquals(7, Pot.lire(prises.getFirst().contenu()).palier);
        assertEquals(List.of(), retenues.prendre(ALIX));
        // tant qu'il ne l'a pas reçue, elle n'est pas écrite « en attente » : elle serait donnée deux fois
        coupee = false;
        maintenant += Retenues.REPIT;
        retenues.essayer();
        assertEquals(List.of("Bene ATTENTE 1"), ecrites);
        assertTrue(retenues.retient(ALIX));
        prises.getFirst().donnee(new Pot.Contenu());
        assertEquals(List.of(), retenues.prendre(ALIX));
        retenues.essayer();
        assertEquals(List.of("Bene ATTENTE 1", "Alix REMIS 1"), ecrites);
        assertFalse(retenues.retient(ALIX));
    }

    @Test
    void repartiAvantDeLaRecevoir() {
        coupee = true;
        retenues.garder(ALIX, "Alix", pot(7), 10, Retenues.Etat.A_DONNER);
        retenues.essayer();
        retenues.prendre(ALIX).getFirst().rendue();
        assertEquals(1, retenues.prendre(ALIX).size());
    }

    /** Des commandes refusées pendant la panne : la base garde seulement ce qui reste à donner. */
    @Test
    void commandesRefuseesPendantLaPanne() {
        coupee = true;
        Pot.Contenu deux = pot(7);
        deux.ajouter(new Recompense("b", 1, "b", Material.STONE, "STONE", List.of(), List.of("cles donner {joueur}"), "", new int[61], new int[61]), 1);
        Retenues.Cagnotte c = retenues.garder(ALIX, "Alix", deux, 10, Retenues.Etat.PRISE);
        assertEquals(0, retenues.ecrire(c, Base.REMIS));
        c.donnee(Pot.donner(deux, "Alix", l -> { }, x -> !x.startsWith("cles")));
        coupee = false;
        maintenant += Retenues.REPIT;
        retenues.essayer();
        assertEquals(List.of("Alix ECHEC 1"), ecrites);
    }

    /** Une cagnotte que la base refuse toujours n'empêche pas celles des autres d'être écrites. */
    @Test
    void uneSeuleRefuseeNeBloquePasLesAutres() {
        refusee = "Alix";
        retenues.garder(ALIX, "Alix", pot(7), 10, Retenues.Etat.A_DONNER);
        retenues.garder(BENE, "Bene", pot(2), 11, Retenues.Etat.A_DONNER);
        for (int i = 0; i < 4; i++) {
            retenues.essayer();
            maintenant += Retenues.ATTENTE_MAX;
        }
        assertEquals(List.of("Bene ATTENTE 1"), ecrites);
        assertTrue(retenues.retient(ALIX));
    }

    /** Arrêt : un dernier essai sans attendre ; ce que personne n'a reçu redevient à donner, et le reste est dit une fois. */
    @Test
    void dernierEssaiAlArret() {
        coupee = true;
        retenues.garder(ALIX, "Alix", pot(7), 10, Retenues.Etat.A_DONNER);
        retenues.essayer();
        retenues.prendre(ALIX);
        coupee = false;
        retenues.dernierEssai();
        assertEquals(List.of("Alix ATTENTE 1"), ecrites);

        coupee = true;
        console.clear();
        retenues.garder(BENE, "Bene", pot(2), 11, Retenues.Etat.A_DONNER);
        retenues.garder(ALIX, "Alix", pot(4), 12, Retenues.Etat.PRISE).donnee(null);
        retenues.dernierEssai();
        console.clear();
        retenues.direRestes();
        assertEquals(2, console.size(), console.toString());
        assertTrue(console.stream().anyMatch(l -> l.contains("Bene") && l.contains("à donner à la main") && l.contains("\"palier\":2")));
        assertTrue(console.stream().anyMatch(l -> l.contains("Alix") && l.contains("bien donnée")));
    }
}
