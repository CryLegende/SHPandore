package org.Cry_Legende.sHPandore;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** Le déroulement d'une partie : clics, révélation, paliers, arrêt, perte, reprise. Chaque session est touchée sous son verrou. */
final class Parties {

    static final String EN_COURS = "EN_COURS";
    static final String PERDU = "PERDU";

    private final SHPandore plugin;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    Parties(SHPandore plugin) {
        this.plugin = plugin;
    }

    Session session(UUID joueur) {
        return sessions.get(joueur);
    }

    java.util.Collection<Session> toutes() {
        return sessions.values();
    }

    // ---- Ouverture ----

    /** /pandore : ouvre la boîte si elle s'est rouverte depuis la dernière partie, rouvre la partie en cours sinon. */
    void ouvrir(Player p) {
        Textes t = plugin.textes();
        if (!plugin.pret()) {
            t.envoyer(p, "ouverture.pas-pret");
            return;
        }
        Session existante = sessions.get(p.getUniqueId());
        if (existante != null) {
            synchronized (existante) {
                rouvrir(p, existante);
            }
            return;
        }
        if (!plugin.peutJouer(p.getUniqueId())) {
            t.envoyer(p, "ouverture.attente", "temps", Nombres.duree(plugin.restantSecondes(p.getUniqueId())),
                    "heure", plugin.heureDeReouverture(p.getUniqueId()));
            Reglages.jouer(plugin.reglages().sonRefus, p);
            return;
        }
        demarrer(p, false, 0);
    }

    /** Une partie lancée par le staff : sans délai, avec n victoires forcées. */
    boolean lancerPour(Player cible, int victoiresForcees) {
        if (!plugin.pret() || sessions.containsKey(cible.getUniqueId())) {
            return false;
        }
        demarrer(cible, true, victoiresForcees);
        return true;
    }

    private void demarrer(Player p, boolean forcee, int victoires) {
        Session s = new Session(p.getUniqueId(), p.getName(), forcee, victoires);
        sessions.put(p.getUniqueId(), s);
        synchronized (s) {
            plugin.menus().ouvrirJeu(p, s);
        }
    }

    private void rouvrir(Player p, Session s) {
        switch (s.phase) {
            case GAGNOTTE -> plugin.menus().ouvrirGagnotte(p, s);
            case REPRISE -> plugin.menus().ouvrirReprise(p, s, reprise(s));
            default -> plugin.menus().ouvrirJeu(p, s);
        }
    }

    // ---- Clics ----

    void clic(Player p, Menus.Ecran e, int slot) {
        Session s = e.session;
        synchronized (s) {
            if (sessions.get(s.joueur) != s) {
                p.closeInventory();
                return;
            }
            switch (e.type) {
                case JEU -> clicJeu(p, s, slot);
                case GAGNOTTE -> {
                    int retour = e.getInventory().getSize() - 5;
                    // seulement depuis l'écran de la gagnotte en cours : un clic de plus ne fait pas passer un palier
                    if (slot == retour && s.phase == Session.Phase.GAGNOTTE) {
                        Reglages.jouer(plugin.reglages().sonNavigation, p);
                        retourGagnotte(p, s);
                    }
                }
                case REPRISE -> clicReprise(p, s, slot);
            }
        }
    }

    private void clicJeu(Player p, Session s, int slot) {
        Reglages r = plugin.reglages();
        if (s.phase == Session.Phase.REVELATION) {
            s.arreterTache();
            jouer(p, s);
            return;
        }
        if (slot == r.caseArret) {
            arreter(p, s);
            return;
        }
        if (slot == r.caseGagnotte) {
            if (s.phase == Session.Phase.CHOIX || s.phase == Session.Phase.GAGNE || s.phase == Session.Phase.PERDU) {
                Reglages.jouer(r.sonNavigation, p);
                s.arreterTache();
                s.avantGagnotte = s.phase;
                s.phase = Session.Phase.GAGNOTTE;
                plugin.menus().ouvrirGagnotte(p, s);
            }
            return;
        }
        int coffre = r.casesCoffres.indexOf(slot);
        if (coffre < 0) {
            return;
        }
        if (s.phase == Session.Phase.CHOIX) {
            Reglages.jouer(r.sonClic, p);
            s.coffreCliquee = coffre;
            if (r.revelationInstantanee) {
                jouer(p, s);
            } else {
                s.phase = Session.Phase.REVELATION;
                s.ticks = 0;
                s.clignote = 0;
                Reglages.jouer(r.sonRevelation, p);
                demarrerRevelation(p, s);
            }
        } else if (s.phase == Session.Phase.GAGNE) {
            Reglages.jouer(r.sonClic, p);
            suivant(p, s);
        }
    }

    private void demarrerRevelation(Player p, Session s) {
        UUID joueur = s.joueur;
        s.tache = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            synchronized (s) {
                Player en = Bukkit.getPlayer(joueur);
                if (en == null || s.phase != Session.Phase.REVELATION || sessions.get(joueur) != s) {
                    s.arreterTache();
                    return;
                }
                Reglages r = plugin.reglages();
                s.ticks++;
                if (s.ticks % r.clignotementTicks == 0) {
                    s.clignote++;
                    Menus.Ecran e = ecranDuJeu(en, s);
                    if (e != null) {
                        plugin.menus().dessinerEtat(e);
                    }
                }
                if (s.ticks >= r.attenteTicks) {
                    s.arreterTache();
                    jouer(en, s);
                }
            }
        }, 1L, 1L);
    }

    // ---- Un palier ----

    private void jouer(Player p, Session s) {
        Reglages r = plugin.reglages();
        int palier = s.palier;
        if (s.coffreCliquee < 0) {
            s.coffreCliquee = 0;
        }
        if (!s.forcee && !s.delaiPris) {
            s.delaiPris = true;
            plugin.commencerDelai(s.joueur, System.currentTimeMillis());
        }
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        boolean sansPiege = plugin.menus().sansPiege(s);
        boolean gagne = sansPiege || Jeu.gagne(r.chances[palier], hasard);
        s.coffres = Jeu.coffres(r.recompenses.values(), palier, s.coffreCliquee, gagne, sansPiege, hasard);
        if (gagne) {
            Recompense rec = s.coffres[s.coffreCliquee];
            s.gagnes.put(palier, new Session.Gagne(rec, rec.quantite(palier)));
            if (s.victoiresForcees > 0) {
                s.victoiresForcees--;
            }
            s.phase = Session.Phase.GAGNE;
            Reglages.jouer(r.sonGagne, p);
            ecrirePartie(s, EN_COURS);
            programmerSuite(p, s);
        } else {
            s.phase = Session.Phase.PERDU;
            Reglages.jouer(r.sonPerdu, p);
            if (reprisePossible(s)) {
                ecrirePartie(s, PERDU);
            } else {
                plugin.remises().effacerPartie(s.joueur, false);
            }
        }
        redessiner(p, s);
    }

    /** Après une victoire : le palier suivant arrive tout seul quand l'affichage est fini. */
    private void programmerSuite(Player p, Session s) {
        UUID joueur = s.joueur;
        int palier = s.palier;
        s.tache = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            synchronized (s) {
                Player en = Bukkit.getPlayer(joueur);
                s.tache = null;
                if (en != null && sessions.get(joueur) == s && s.phase == Session.Phase.GAGNE && s.palier == palier) {
                    suivant(en, s);
                }
            }
        }, plugin.reglages().affichageTicks);
    }

    private void suivant(Player p, Session s) {
        s.arreterTache();
        if (s.palier >= plugin.reglages().paliers) {
            plugin.textes().envoyer(p, "partie.fin");
            terminer(p, s);
            return;
        }
        s.palier++;
        s.phase = Session.Phase.CHOIX;
        s.coffres = null;
        s.coffreCliquee = -1;
        redessiner(p, s);
    }

    // ---- Arrêt, perte, reprise ----

    private void arreter(Player p, Session s) {
        switch (s.phase) {
            case PERDU -> {
                if (reprisePossible(s)) {
                    s.phase = Session.Phase.REPRISE;
                    plugin.menus().ouvrirReprise(p, s, reprise(s));
                } else {
                    perdre(p, s, true);
                }
            }
            case GAGNE -> terminer(p, s);
            case CHOIX -> {
                if (s.gagnes.isEmpty()) {
                    annuler(p, s);
                } else {
                    terminer(p, s);
                }
            }
            default -> {
                // révélation en cours, menus annexes : le bouton ne fait rien
            }
        }
    }

    private void annuler(Player p, Session s) {
        s.phase = Session.Phase.FIN;
        s.arreterTache();
        sessions.remove(s.joueur);
        plugin.textes().envoyer(p, "partie.annulee");
        p.closeInventory();
    }

    /** Le joueur repart avec sa gagnotte. */
    private void terminer(Player p, Session s) {
        s.phase = Session.Phase.FIN;
        s.arreterTache();
        sessions.remove(s.joueur);
        plugin.remises().terminer(p, s);
        p.closeInventory();
    }

    /** Le joueur perd sa gagnotte. {@code reprisesRefusees} : le message dit qu'il n'y a plus de reprise. */
    private void perdre(Player p, Session s, boolean reprisesRefusees) {
        int palier = s.palier;
        s.phase = Session.Phase.FIN;
        s.arreterTache();
        sessions.remove(s.joueur);
        plugin.remises().effacerPartie(s.joueur, false);
        Textes t = plugin.textes();
        if (reprisesRefusees && !plugin.reglages().reprises.isEmpty()) {
            t.envoyer(p, "partie.plus-de-reprise");
        }
        t.envoyer(p, "partie.perdu", "palier", Integer.toString(palier));
        plugin.journal("partie", s.nom + " perdu au palier " + palier + " (gagnotte perdue : " + Remises.resume(s.pot()) + ")");
        p.closeInventory();
    }

    private boolean reprisePossible(Session s) {
        return s.reprises < plugin.reglages().reprises.size();
    }

    private Reglages.Reprise reprise(Session s) {
        return plugin.reglages().reprises.get(s.reprises);
    }

    private void clicReprise(Player p, Session s, int slot) {
        Reglages r = plugin.reglages();
        if (s.paiementEnCours) {
            return;
        }
        if (slot == r.caseAbandon) {
            Reglages.jouer(r.sonClic, p);
            perdre(p, s, false);
        } else if (slot == r.caseReprise && s.phase == Session.Phase.REPRISE && reprisePossible(s)) {
            Reglages.jouer(r.sonClic, p);
            Reglages.Reprise reprise = reprise(s);
            s.paiementEnCours = true;
            plugin.paiement().payer(p, reprise, ok -> {
                Player en = Bukkit.getPlayer(s.joueur);
                synchronized (s) {
                    s.paiementEnCours = false;
                    if (en == null || sessions.get(s.joueur) != s) {
                        return;
                    }
                    if (!ok) {
                        plugin.textes().envoyer(en, "reprise.insuffisant", "monnaie", reprise.monnaie().nom(),
                                "prix", Nombres.entier(reprise.prix()));
                        Reglages.jouer(plugin.reglages().sonRefus, en);
                        perdre(en, s, false);
                        return;
                    }
                    plugin.textes().envoyer(en, "reprise.payee", "palier", Integer.toString(s.palier), "monnaie",
                            reprise.monnaie().nom(), "prix", Nombres.entier(reprise.prix()));
                    s.reprises++;
                    s.victoiresForcees = Math.max(1, s.victoiresForcees);
                    s.phase = Session.Phase.CHOIX;
                    s.coffres = null;
                    s.coffreCliquee = -1;
                    ecrirePartie(s, EN_COURS);
                    plugin.menus().ouvrirJeu(en, s);
                }
            });
        }
    }

    private void retourGagnotte(Player p, Session s) {
        s.phase = s.avantGagnotte;
        plugin.menus().ouvrirJeu(p, s);
        if (s.phase == Session.Phase.GAGNE) {
            suivant(p, s);
        }
    }

    // ---- Fermeture d'un menu (un tick après) ----

    void fermeture(Player p, Menus.Ecran e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Session s = e.session;
            synchronized (s) {
                if (sessions.get(s.joueur) != s || !p.isOnline()) {
                    return;
                }
                if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menus.Ecran autre && autre.session == s) {
                    return;
                }
                switch (e.type) {
                    case JEU -> fermetureJeu(p, s);
                    case GAGNOTTE -> {
                        if (s.phase == Session.Phase.GAGNOTTE) {
                            retourGagnotte(p, s);
                        }
                    }
                    case REPRISE -> {
                        if (s.phase == Session.Phase.REPRISE && !s.paiementEnCours) {
                            perdre(p, s, false);
                        }
                    }
                }
            }
        }, 1L);
    }

    private void fermetureJeu(Player p, Session s) {
        switch (s.phase) {
            case REVELATION -> {
                s.arreterTache();
                plugin.menus().ouvrirJeu(p, s);
                jouer(p, s);
            }
            case PERDU -> arreter(p, s);
            case CHOIX -> {
                if (s.gagnes.isEmpty()) {
                    annuler(p, s);
                } else {
                    plugin.menus().ouvrirJeu(p, s);
                    plugin.textes().envoyer(p, "partie.comment-arreter");
                }
            }
            case GAGNE -> {
                plugin.menus().ouvrirJeu(p, s);
                suivant(p, s);
            }
            default -> {
                // rien : la partie est finie ou un autre menu va s'ouvrir
            }
        }
    }

    // ---- Départ du joueur ----

    /** Le joueur se déconnecte : sa gagnotte l'attend, sauf s'il avait déjà perdu. */
    void parti(UUID joueur) {
        Session s = sessions.remove(joueur);
        if (s == null) {
            return;
        }
        synchronized (s) {
            reglerDepart(s, false);
        }
    }

    /** Arrêt du plugin : chaque partie en cours est réglée tout de suite, base fermée ensuite. */
    void toutesFinies() {
        for (Session s : sessions.values()) {
            synchronized (s) {
                reglerDepart(s, true);
            }
        }
        sessions.clear();
    }

    private void reglerDepart(Session s, boolean synchrone) {
        s.arreterTache();
        if (s.phase == Session.Phase.FIN) {
            // déjà réglée (remise, annulée ou perdue) pendant que le départ attendait le verrou : rien de plus
            return;
        }
        // l'écran de la gagnotte ne change rien : une partie perdue reste perdue
        Session.Phase phase = s.phase == Session.Phase.GAGNOTTE ? s.avantGagnotte : s.phase;
        s.phase = Session.Phase.FIN;
        if (phase == Session.Phase.PERDU || phase == Session.Phase.REPRISE) {
            plugin.remises().effacerPartie(s.joueur, synchrone);
            plugin.paiement().annuler(s.joueur);
        } else {
            plugin.remises().mettreEnAttente(s, synchrone);
        }
    }

    // ---- Dessin et écriture ----

    private void redessiner(Player p, Session s) {
        Menus.Ecran e = ecranDuJeu(p, s);
        if (e != null) {
            plugin.menus().dessinerJeu(e);
        }
    }

    private Menus.Ecran ecranDuJeu(Player p, Session s) {
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menus.Ecran e
                && e.session == s && e.type == Menus.Type.JEU) {
            return e;
        }
        return null;
    }

    private void ecrirePartie(Session s, String etat) {
        Pot.Contenu pot = s.pot();
        String json = Pot.ecrire(pot);
        UUID joueur = s.joueur;
        plugin.ecrire(() -> plugin.base().ecrirePartie(joueur, etat, pot.palier, json));
    }
}
