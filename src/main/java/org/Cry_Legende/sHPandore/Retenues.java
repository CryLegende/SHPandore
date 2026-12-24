package org.Cry_Legende.sHPandore;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.LongSupplier;
import java.util.logging.Logger;

/**
 * Les cagnottes des parties finies, gardées en mémoire jusqu'à ce que la base les ait écrites. Quand elle ne répond pas,
 * l'écriture est réessayée de moins en moins souvent ; un joueur qui revient entre-temps reçoit la sienne d'ici.
 * <p>
 * Une cagnotte n'est écrite et donnée qu'une fois. Le fil de la base écrit et prend, l'un après l'autre ; une cagnotte prise
 * n'est plus écrite tant que le fil principal n'a pas dit si son joueur l'a reçue.
 */
final class Retenues {

    /** Millisecondes entre deux essais : 30 secondes, puis le double à chaque échec, 10 minutes au plus. */
    static final long PREMIERE_ATTENTE = 30_000L;
    static final long ATTENTE_MAX = 600_000L;
    /** Après un échec, rien n'est tenté pendant ce temps : quand la base ne répond pas, chaque essai dure plusieurs secondes. */
    static final long REPIT = 10_000L;

    enum Etat {
        /** Elle attend son joueur. */
        A_DONNER,
        /** Son joueur va la recevoir, sur le fil principal. */
        PRISE,
        /** Son joueur l'a reçue, il ne reste qu'à l'écrire. */
        DONNEE
    }

    /** Écrit une cagnotte dans la base avec cet état et rend son numéro. Une partie déjà écrite ne l'est pas une deuxième fois. */
    @FunctionalInterface
    interface Ecriture {
        long regler(Cagnotte c, String statut) throws Exception;
    }

    /** La cagnotte d'une partie finie. */
    static final class Cagnotte {
        final UUID joueur;
        final String nom;
        final int palier;
        /** L'instant où la partie a fini : avec le joueur, il reconnaît cette partie dans la base. */
        final long fin;
        /** Ce qu'il reste à donner, en JSON : la cagnotte, ou ses commandes refusées une fois qu'elle est donnée. */
        private volatile String contenu;
        private volatile boolean refusee;
        private volatile Etat etat;
        /** La console sait qu'elle est gardée ici. */
        private boolean signalee;

        private Cagnotte(UUID joueur, String nom, Pot.Contenu pot, long fin, Etat etat) {
            this.joueur = joueur;
            this.nom = nom;
            this.palier = pot.palier;
            this.fin = fin;
            this.contenu = Pot.ecrire(pot);
            this.etat = etat;
        }

        String contenu() {
            return contenu;
        }

        /** Fil principal, cagnotte prise : son joueur l'a reçue, sauf {@code reste} (null : rien n'a été refusé). */
        void donnee(Pot.Contenu reste) {
            if (reste != null && !reste.lots.isEmpty()) {
                contenu = Pot.ecrire(reste);
                refusee = true;
            }
            etat = Etat.DONNEE;
        }

        /** Fil principal, cagnotte prise : son joueur est reparti avant de la recevoir. */
        void rendue() {
            etat = Etat.A_DONNER;
        }

        private String statut() {
            return etat != Etat.DONNEE ? Base.ATTENTE : refusee ? Base.ECHEC : Base.REMIS;
        }
    }

    private final Ecriture ecriture;
    /** En millisecondes. */
    private final LongSupplier horloge;
    private final Logger log;
    private final Queue<Cagnotte> file = new ConcurrentLinkedQueue<>();
    private volatile long prochain = Long.MIN_VALUE;
    private volatile boolean arret;
    // Fil de la base seulement
    private long attente = PREMIERE_ATTENTE;
    private long finRepit = Long.MIN_VALUE;
    private String erreur = "";

    Retenues(Ecriture ecriture, LongSupplier horloge, Logger log) {
        this.ecriture = ecriture;
        this.horloge = horloge;
        this.log = log;
    }

    /** Une partie vient de finir : sa cagnotte est gardée ici jusqu'à son écriture. */
    Cagnotte garder(UUID joueur, String nom, Pot.Contenu pot, long fin, Etat etat) {
        Cagnotte c = new Cagnotte(joueur, nom, pot, fin, etat);
        file.add(c);
        return c;
    }

    // ---- Fil de la base ----

    /** Écrit cette cagnotte avec cet état. Rend son numéro, ou 0 quand la base ne répond pas : elle reste alors gardée ici. */
    long ecrire(Cagnotte c, String statut) {
        if (horloge.getAsLong() >= finRepit) {
            try {
                long numero = ecriture.regler(c, statut);
                file.remove(c);
                attente = PREMIERE_ATTENTE;
                if (c.signalee) {
                    log.info("Cagnotte de " + c.nom + " écrite, la base répond de nouveau.");
                }
                return numero;
            } catch (Exception e) {
                erreur = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().lines().findFirst().orElse("");
                long maintenant = horloge.getAsLong();
                finRepit = maintenant + REPIT;
                prochain = maintenant + attente;
                attente = Math.min(ATTENTE_MAX, attente * 2);
                // au bout de la file : une cagnotte que la base refuse toujours n'empêche pas les autres de passer
                if (file.remove(c)) {
                    file.add(c);
                }
            }
        }
        if (!c.signalee && !arret) {
            c.signalee = true;
            log.warning("Cagnotte de " + c.nom + " (palier " + c.palier + ") gardée en mémoire et réessayée, la base ne répond pas ("
                    + erreur + ") : " + c.contenu);
        }
        return 0;
    }

    /** Écrit tout ce qui attend ; ce qui est pris pour un joueur ne l'est qu'une fois son sort connu. */
    void essayer() {
        for (Cagnotte c : file) {
            if (c.etat != Etat.PRISE) {
                ecrire(c, c.statut());
            }
        }
    }

    /**
     * Prend pour ce joueur les cagnottes que la base n'a toujours pas : le fil principal les lui donne, puis dit
     * {@link Cagnotte#donnee} ou {@link Cagnotte#rendue}.
     */
    List<Cagnotte> prendre(UUID joueur) {
        List<Cagnotte> prises = new ArrayList<>();
        for (Cagnotte c : file) {
            if (c.joueur.equals(joueur) && c.etat == Etat.A_DONNER) {
                c.etat = Etat.PRISE;
                prises.add(c);
            }
        }
        return prises;
    }

    /** Vrai tant qu'une partie finie de ce joueur n'est pas écrite : ce que la base garde de lui date d'avant. */
    boolean retient(UUID joueur) {
        for (Cagnotte c : file) {
            if (c.joueur.equals(joueur)) {
                return true;
            }
        }
        return false;
    }

    /** Arrêt du plugin : plus personne ne recevra ce qui était pris, et tout est essayé une dernière fois. */
    void dernierEssai() {
        for (Cagnotte c : file) {
            if (c.etat == Etat.PRISE) {
                c.etat = Etat.A_DONNER;
            }
        }
        finRepit = Long.MIN_VALUE;
        essayer();
    }

    // ---- Fil principal ----

    /** Vrai quand il est temps de réessayer. */
    boolean aReessayer() {
        return !file.isEmpty() && horloge.getAsLong() >= prochain;
    }

    /** Le fil de la base a fini, ou n'a pas répondu à temps : ce qui n'est pas écrit est dit une dernière fois. */
    void direRestes() {
        arret = true;
        for (Cagnotte c : file) {
            if (c.etat == Etat.DONNEE) {
                log.warning("Cagnotte de " + c.nom + " (palier " + c.palier + ") bien donnée, mais pas notée dans la base avant l'arrêt.");
            } else {
                log.severe("Cagnotte de " + c.nom + " (palier " + c.palier + ") pas écrite avant l'arrêt, la base ne répond pas. À sa"
                        + " connexion il n'aura que ce qu'elle gardait d'avant, le reste est à donner à la main : " + c.contenu);
            }
        }
    }
}
