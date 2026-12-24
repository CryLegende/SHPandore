package org.Cry_Legende.sHPandore;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * La remise des récompenses, une seule fois. Une partie qui finit est écrite dans la base (état {@code REMIS}) AVANT que
 * ses commandes partent ; une partie interrompue est écrite {@code ATTENTE} et prise en charge à la connexion suivante
 * par un changement d'état que un seul des deux candidats gagne. Un arrêt du serveur entre l'écriture et le départ des
 * commandes remet la remise en attente ; après un plantage au même moment, elle se retrouve dans {@code /shpandore payouts}
 * et se remet avec {@code /shpandore resend}.
 */
final class Remises {

    private final SHPandore plugin;
    /** Les remises prises en charge ({@code REMIS} dans la base) dont les commandes ne sont pas encore parties. */
    private final Set<Long> enRoute = ConcurrentHashMap.newKeySet();
    /** Les joueurs dont la partie est réglée mais que la base n'a pas pu effacer : elle serait donnée une deuxième fois. */
    private final Set<UUID> aEffacer = ConcurrentHashMap.newKeySet();

    Remises(SHPandore plugin) {
        this.plugin = plugin;
    }

    // ---- La partie dans la base ----

    /** La partie en cours et sa cagnotte, écrites à chaque palier : ce qu'un plantage laisse à régler. */
    void ecrirePartie(Session s, String etat) {
        Pot.Contenu pot = s.pot();
        String json = Pot.ecrire(pot);
        UUID joueur = s.joueur;
        plugin.ecrire(() -> {
            plugin.base().ecrirePartie(joueur, etat, pot.palier, json);
            aEffacer.remove(joueur);
        });
    }

    /** La partie est réglée : sa ligne disparaît de la base, tout de suite ou dès que la base répond. */
    void effacerPartie(UUID joueur) {
        plugin.enBase(() -> {
            plugin.base().supprimerPartie(joueur);
            return null;
        }).whenComplete((v, e) -> {
            if (e == null) {
                aEffacer.remove(joueur);
            } else if (aEffacer.add(joueur)) {
                plugin.getLogger().log(Level.WARNING, "Partie de " + joueur + " non effacée de la base, nouvel essai toutes les 30 secondes", e);
            }
        });
    }

    /** Toutes les 30 secondes : réessaie ce que la base n'a pas pu effacer. Une partie en cours écrit elle-même sa ligne. */
    void effacerRestes() {
        for (UUID joueur : aEffacer) {
            if (plugin.parties().session(joueur) == null) {
                effacerPartie(joueur);
            }
        }
    }

    /** Arrêt du plugin, parties en cours réglées : ce qui est pris en charge sans être parti repasse en attente. */
    void arreter() {
        plugin.ecrire(() -> {
            for (long numero : enRoute) {
                plugin.base().statut(numero, Base.ATTENTE, Base.REMIS);
            }
            for (UUID joueur : aEffacer) {
                plugin.base().supprimerPartie(joueur);
            }
        });
    }

    // ---- Fin d'une partie ----

    /** Fin de partie d'un joueur connecté : la cagnotte est écrite puis remise. */
    void terminer(Session s) {
        Pot.Contenu pot = s.pot();
        UUID joueur = s.joueur;
        String nom = s.nom;
        if (pot.lots.isEmpty()) {
            effacerPartie(joueur);
            return;
        }
        String json = Pot.ecrire(pot);
        plugin.enBase(() -> {
            long numero = plugin.base().regler(joueur, nom, "partie", pot.palier, json, Base.REMIS);
            enRoute.add(numero);
            return numero;
        }).whenComplete((id, erreur) -> {
            if (erreur != null) {
                plugin.getLogger().log(Level.SEVERE, "Cagnotte de " + nom + " non écrite dans la base : " + json, erreur);
            }
            plugin.surFilPrincipal(() -> {
                long numero = erreur == null ? id : 0;
                Player en = Bukkit.getPlayer(joueur);
                if (en == null) {
                    // parti entre-temps : la remise (ou la partie encore dans la base) attend sa prochaine connexion
                    plugin.aRecevoir(joueur);
                    if (numero > 0) {
                        rendre(numero, Base.ATTENTE);
                    }
                    return;
                }
                if (erreur != null) {
                    // donnée quand même : sa partie, encore dans la base, ne doit pas être donnée une deuxième fois
                    aEffacer.add(joueur);
                }
                livrer(en, numero, pot, "remise.titre", true);
                int avant = plugin.emporter(joueur, pot.palier);
                if (avant > 0 && pot.palier > avant) {
                    plugin.textes().envoyer(en, "remise.nouveau-record", "palier", Integer.toString(pot.palier),
                            "ancien", Integer.toString(avant));
                }
                plugin.journal("partie", nom + " palier " + pot.palier + " : " + resume(pot));
            });
        });
    }

    /** Le joueur part avec une cagnotte (déconnexion, arrêt du serveur) : elle l'attend à sa prochaine connexion. */
    void mettreEnAttente(Session s) {
        Pot.Contenu pot = s.pot();
        UUID joueur = s.joueur;
        String nom = s.nom;
        if (pot.lots.isEmpty()) {
            effacerPartie(joueur);
            return;
        }
        String json = Pot.ecrire(pot);
        plugin.aRecevoir(joueur);
        plugin.enBase(() -> plugin.base().regler(joueur, nom, "partie", pot.palier, json, Base.ATTENTE)).whenComplete((id, e) -> {
            if (e != null) {
                plugin.getLogger().log(Level.SEVERE, "Cagnotte de " + nom + " non écrite dans la base : " + json, e);
            }
        });
        plugin.journal("partie", nom + " palier " + pot.palier + " parti avant la fin, remis à sa prochaine connexion : " + resume(pot));
    }

    // ---- Remises en attente ----

    /**
     * À la connexion : règle la partie laissée en cours (plantage), puis remet les récompenses en attente. Tout est lu
     * hors du fil du serveur ; seules les commandes partent sur le fil principal.
     */
    void recuperer(Player p) {
        UUID joueur = p.getUniqueId();
        String nom = p.getName();
        // Une partie en cours sur ce serveur écrit sa propre ligne : elle n'est pas une partie interrompue, pas plus qu'une
        // partie déjà réglée qui reste à effacer. Lu avant l'envoi au fil de la base (un seul fil, dans l'ordre) : une
        // partie commencée après passe après cette lecture.
        boolean aRegler = plugin.parties().session(joueur) == null && !aEffacer.contains(joueur);
        plugin.enBase(() -> {
            Base base = plugin.base();
            Base.Partie partie = aRegler ? base.lirePartie(joueur) : null;
            if (partie != null) {
                if (Parties.EN_COURS.equals(partie.etat()) && !Pot.lire(partie.contenu()).lots.isEmpty()) {
                    base.regler(joueur, nom, "interrompue", partie.palier(), partie.contenu(), Base.ATTENTE);
                } else {
                    base.supprimerPartie(joueur);
                }
            }
            List<Base.Gain> prises = base.reclamer(joueur, nom);
            for (Base.Gain g : prises) {
                enRoute.add(g.id());
            }
            return prises;
        }).whenComplete((prises, erreur) -> plugin.surFilPrincipal(() -> {
            if (erreur != null) {
                plugin.getLogger().log(Level.SEVERE, "Récompenses en attente de " + nom + " non lues", erreur);
                return;
            }
            if (prises.isEmpty()) {
                plugin.dejaRecu(joueur, nom);
                return;
            }
            Player en = Bukkit.getPlayer(joueur);
            if (en == null) {
                // reparti avant la remise : elles repassent en attente
                for (Base.Gain g : prises) {
                    rendre(g.id(), Base.ATTENTE);
                }
                return;
            }
            plugin.dejaRecu(joueur, nom);
            for (Base.Gain g : prises) {
                livrer(en, g.id(), Pot.lire(g.contenu()), "remise.titre-recuperee", false);
                plugin.emporter(joueur, g.palier());
            }
            plugin.journal("partie", nom + " : " + prises.size() + " remise(s) en attente livrée(s)");
        }));
    }

    // ---- Remise demandée par le staff ----

    /** Prend en charge une remise connue, si elle est encore dans l'état {@code depuis}. Fil de la base. */
    boolean prendre(long numero, String depuis) throws SQLException {
        boolean prise = plugin.base().statut(numero, Base.REMIS, depuis);
        if (prise) {
            enRoute.add(numero);
        }
        return prise;
    }

    /** Une remise prise en charge qui n'a pas pu être donnée revient à l'état {@code etat}. */
    void rendre(long numero, String etat) {
        enRoute.remove(numero);
        plugin.ecrire(() -> plugin.base().statut(numero, etat, Base.REMIS));
    }

    /** Donne une remise prise en charge à un joueur connecté. Faux si une commande a encore été refusée. */
    boolean remettre(Player p, Base.Gain g) {
        return livrer(p, g.id(), Pot.lire(g.contenu()), "remise.titre-recuperee", false);
    }

    // ---- Livraison ----

    /**
     * Écrit le titre, puis pour chaque récompense sa ligne et ses commandes. Une commande refusée par le serveur passe la
     * remise à {@code ECHEC} avec ce qui reste à donner (visible dans /shpandore payouts). Vrai si tout a été donné. Fil
     * principal.
     */
    private boolean livrer(Player p, long numero, Pot.Contenu pot, String titre, boolean sonFin) {
        enRoute.remove(numero);
        plugin.textes().envoyer(p, titre, "palier", Integer.toString(pot.palier));
        Pot.Contenu reste = Pot.donner(pot, p.getName(), lot -> {
            String ligne = Pot.ligne(lot);
            if (!ligne.isEmpty()) {
                p.sendMessage(Textes.chat(ligne));
            }
        }, commande -> lancer(commande, p.getName(), numero));
        if (!reste.lots.isEmpty() && numero > 0) {
            String json = Pot.ecrire(reste);
            plugin.ecrire(() -> plugin.base().echec(numero, json));
        }
        if (sonFin) {
            Reglages.jouer(plugin.reglages().sonFin, p);
        }
        return reste.lots.isEmpty();
    }

    private boolean lancer(String commande, String joueur, long numero) {
        RuntimeException erreur = null;
        try {
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commande)) {
                return true;
            }
        } catch (RuntimeException e) {
            erreur = e;
        }
        plugin.getLogger().log(Level.SEVERE, "Commande de remise refusée pour " + joueur + " (remise " + numero + ") : " + commande, erreur);
        return false;
    }

    static String resume(Pot.Contenu pot) {
        StringBuilder sb = new StringBuilder();
        for (Pot.Lot l : pot.lots) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(l.id).append(" x").append(l.quantite);
        }
        return sb.toString();
    }
}
