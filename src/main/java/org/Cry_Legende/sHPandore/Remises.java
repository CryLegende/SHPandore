package org.Cry_Legende.sHPandore;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.logging.Level;

/**
 * La remise des récompenses, une seule fois. Une partie qui finit est écrite dans la base (état {@code REMIS}) AVANT que
 * ses commandes partent ; une partie interrompue est écrite {@code ATTENTE} et prise en charge à la connexion suivante
 * par un changement d'état que un seul des deux candidats gagne. Une commande qui plante entre l'écriture et le départ
 * se retrouve dans {@code /shpandore payouts} et se remet avec {@code /shpandore resend}.
 */
final class Remises {

    private final SHPandore plugin;

    Remises(SHPandore plugin) {
        this.plugin = plugin;
    }

    /** Fin de partie d'un joueur connecté : la gagnotte est écrite puis remise. */
    void terminer(Player p, Session s) {
        Pot.Contenu pot = s.pot();
        UUID joueur = s.joueur;
        String nom = s.nom;
        if (pot.lots.isEmpty()) {
            plugin.ecrire(() -> plugin.base().supprimerPartie(joueur));
            return;
        }
        String json = Pot.ecrire(pot);
        plugin.enBase(() -> plugin.base().regler(joueur, nom, "partie", pot.palier, json, Base.REMIS))
                .whenComplete((id, erreur) -> plugin.surFilPrincipal(() -> {
                    long numero = erreur == null ? id : 0;
                    if (erreur != null) {
                        plugin.getLogger().log(Level.SEVERE, "Gagnotte de " + nom + " non écrite dans la base, remise quand même : "
                                + json, erreur);
                    }
                    Player en = Bukkit.getPlayer(joueur);
                    if (en == null) {
                        // parti entre-temps : la remise attend sa prochaine connexion
                        if (numero > 0) {
                            plugin.aRecevoir(joueur);
                            plugin.ecrire(() -> plugin.base().statut(numero, Base.ATTENTE, Base.REMIS));
                        }
                        return;
                    }
                    livrer(en, numero, pot, "remise.titre", true);
                    int avant = plugin.emporter(joueur, pot.palier);
                    if (avant > 0 && pot.palier > avant) {
                        plugin.textes().envoyer(en, "remise.nouveau-record", "palier", Integer.toString(pot.palier),
                                "ancien", Integer.toString(avant));
                    }
                    plugin.journal("partie", nom + " palier " + pot.palier + " : " + resume(pot));
                }));
    }

    /** Le joueur part avec une gagnotte (déconnexion, arrêt du serveur) : elle l'attend à sa prochaine connexion. */
    void mettreEnAttente(Session s, boolean synchrone) {
        Pot.Contenu pot = s.pot();
        UUID joueur = s.joueur;
        String nom = s.nom;
        if (pot.lots.isEmpty()) {
            effacerPartie(joueur, synchrone);
            return;
        }
        String json = Pot.ecrire(pot);
        plugin.aRecevoir(joueur);
        try {
            if (synchrone) {
                plugin.base().regler(joueur, nom, "partie", pot.palier, json, Base.ATTENTE);
            } else {
                plugin.enBase(() -> plugin.base().regler(joueur, nom, "partie", pot.palier, json, Base.ATTENTE));
            }
            plugin.journal("partie", nom + " palier " + pot.palier + " parti avant la fin, remis à sa prochaine connexion : " + resume(pot));
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Gagnotte de " + nom + " non écrite dans la base : " + json, e);
        }
    }

    /** La partie est perdue : sa ligne disparaît de la base. */
    void effacerPartie(UUID joueur, boolean synchrone) {
        try {
            if (synchrone) {
                plugin.base().supprimerPartie(joueur);
            } else {
                plugin.ecrire(() -> plugin.base().supprimerPartie(joueur));
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Partie de " + joueur + " non effacée de la base", e);
        }
    }

    /**
     * À la connexion : règle la partie laissée en cours (plantage), puis remet les récompenses en attente. Tout est lu
     * hors du fil du serveur ; seules les commandes partent sur le fil principal.
     */
    void recuperer(Player p) {
        UUID joueur = p.getUniqueId();
        String nom = p.getName();
        // Une partie en cours sur ce serveur écrit sa propre ligne : elle n'est pas une partie interrompue. Lu avant l'envoi
        // au fil de la base (un seul fil, dans l'ordre) : une partie commencée après passe après cette lecture.
        boolean enJeu = plugin.parties().session(joueur) != null;
        plugin.enBase(() -> {
            Base base = plugin.base();
            Base.Partie partie = enJeu ? null : base.lirePartie(joueur);
            if (partie != null) {
                if (Parties.EN_COURS.equals(partie.etat())) {
                    Pot.Contenu c = Pot.lire(partie.contenu());
                    if (!c.lots.isEmpty()) {
                        base.regler(joueur, nom, "interrompue", partie.palier(), partie.contenu(), Base.ATTENTE);
                    } else {
                        base.supprimerPartie(joueur);
                    }
                } else {
                    base.supprimerPartie(joueur);
                }
            }
            return base.reclamer(joueur, nom);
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
                    plugin.ecrire(() -> plugin.base().statut(g.id(), Base.ATTENTE, Base.REMIS));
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

    /**
     * Écrit le titre, puis pour chaque récompense sa ligne et ses commandes. Une commande refusée par le serveur passe la
     * remise à {@code ECHEC} (visible dans /shpandore payouts). Fil principal.
     */
    void livrer(Player p, long numero, Pot.Contenu pot, String titre, boolean sonFin) {
        Textes t = plugin.textes();
        t.envoyer(p, titre, "palier", Integer.toString(pot.palier));
        boolean echec = false;
        for (Pot.Lot lot : pot.lots) {
            String ligne = Pot.ligne(lot);
            if (!ligne.isEmpty()) {
                p.sendMessage(Textes.chat(ligne));
            }
            for (String commande : Pot.commandes(lot, p.getName())) {
                boolean ok;
                try {
                    ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commande);
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.SEVERE, "Commande de remise en erreur : " + commande, e);
                    ok = false;
                }
                if (!ok) {
                    echec = true;
                    plugin.getLogger().severe("Commande de remise refusée pour " + p.getName() + " (remise " + numero + ") : " + commande);
                }
            }
        }
        if (echec && numero > 0) {
            plugin.ecrire(() -> plugin.base().statut(numero, Base.ECHEC, null));
        }
        if (sonFin) {
            Reglages.jouer(plugin.reglages().sonFin, p);
        }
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

    /** Remet une remise connue (staff), à un joueur connecté. */
    void remettre(Player p, Base.Gain g) {
        livrer(p, g.id(), Pot.lire(g.contenu()), "remise.titre-recuperee", false);
    }
}
