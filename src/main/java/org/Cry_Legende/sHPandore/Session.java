package org.Cry_Legende.sHPandore;

import org.bukkit.scheduler.BukkitTask;

import java.util.TreeMap;
import java.util.UUID;

/** Une partie en cours : où en est le joueur, ce qu'il a gagné, ce que montre son menu. Touché sous le verrou de la session. */
final class Session {

    enum Phase {
        /** Le joueur choisit un coffre. */
        CHOIX,
        /** Un coffre est cliqué, la récompense se révèle. */
        REVELATION,
        /** Le coffre était gagnant : le palier suivant arrive tout seul ou au clic. */
        GAGNE,
        /** Le coffre était piégé : arrêter ou payer pour continuer. */
        PERDU,
        /** Le menu de la reprise est ouvert. */
        REPRISE,
        /** Le menu de la gagnotte est ouvert. */
        GAGNOTTE,
        /** Partie finie. */
        FIN
    }

    /** Une récompense gagnée à un palier. */
    record Gagne(Recompense recompense, int quantite) {
    }

    final UUID joueur;
    final String nom;
    /** Les réglages lus quand la partie a commencé : elle finit avec eux, même après un reload. */
    final Reglages reglages;
    /** Partie lancée par le staff : elle ne commence pas le délai du joueur. */
    final boolean forcee;
    Phase phase = Phase.CHOIX;
    /** La phase où le joueur était en ouvrant la gagnotte. */
    Phase avantGagnotte = Phase.CHOIX;
    int palier = 1;
    int victoiresForcees;
    int reprises;
    /** La case du coffre cliqué (index 0 à 3) pendant la révélation. */
    int coffreCliquee = -1;
    /** Ce que contiennent les quatre coffres après la révélation (null : un coffre piégé), null avant. */
    Recompense[] coffres;
    final TreeMap<Integer, Gagne> gagnes = new TreeMap<>();
    BukkitTask tache;
    int ticks;
    /** Le délai du joueur a été commencé par cette partie. */
    boolean delaiPris;
    /** Un paiement de reprise attend sa réponse. */
    boolean paiementEnCours;
    int clignote;
    /** Ce qui montre la partie en plein écran ; null : elle se joue dans le menu à cases. */
    volatile Spectacle spectacle;
    /** Sa connexion n'a pas pu charger le plein écran : cette partie se joue dans le menu à cases. */
    volatile boolean dansLeMenu;
    private long dernierInstant;

    Session(UUID joueur, String nom, Reglages reglages, boolean forcee, int victoiresForcees) {
        this.joueur = joueur;
        this.nom = nom;
        this.reglages = reglages;
        this.forcee = forcee;
        this.victoiresForcees = victoiresForcees;
    }

    /** L'instant présent en millisecondes, jamais avant un instant déjà rendu, même si l'horloge de la machine recule. */
    long instant() {
        dernierInstant = Math.max(dernierInstant, System.currentTimeMillis());
        return dernierInstant;
    }

    void arreterTache() {
        if (tache != null) {
            tache.cancel();
            tache = null;
        }
    }

    /** La cagnotte regroupée par récompense, dans l'ordre de config.yml. */
    Pot.Contenu pot() {
        Pot.Contenu c = new Pot.Contenu();
        c.palier = gagnes.isEmpty() ? 0 : gagnes.lastKey();
        gagnes.values().stream().sorted(java.util.Comparator.comparingInt(g -> g.recompense().ordre))
                .forEach(g -> c.ajouter(g.recompense(), g.quantite()));
        return c;
    }
}
