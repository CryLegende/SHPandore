package org.Cry_Legende.sHPandore;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
    /** Marque d'un joueur qui garde le menu à cases. */
    private final NamespacedKey sansEcran;

    Parties(SHPandore plugin) {
        this.plugin = plugin;
        sansEcran = new NamespacedKey(plugin, "sans-ecran");
    }

    Session session(UUID joueur) {
        return sessions.get(joueur);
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
                if (existante.spectacle == null) {
                    rouvrir(p, existante);
                }
            }
            return;
        }
        if (plugin.ecrans() != null && Ecrans.occupe(p)) {
            // ses gains ou une box sont encore à l'écran : le menu s'ouvrirait par-dessus
            t.envoyer(p, "ouverture.ecran-pris");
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
        Session s = new Session(p.getUniqueId(), p.getName(), plugin.reglages(), forcee, victoires);
        sessions.put(p.getUniqueId(), s);
        synchronized (s) {
            if (!pleinEcran(p, s)) {
                plugin.menus().ouvrirJeu(p, s);
            }
        }
    }

    private void rouvrir(Player p, Session s) {
        if (s.phase == Session.Phase.CHOIX && pleinEcran(p, s)) {
            return;
        }
        switch (s.phase) {
            case GAGNOTTE -> plugin.menus().ouvrirGagnotte(p, s);
            case REPRISE -> plugin.menus().ouvrirReprise(p, s, reprise(s));
            default -> plugin.menus().ouvrirJeu(p, s);
        }
    }

    // ---- Plein écran ----

    /** Montre la partie en plein écran, là où elle en est. Faux : elle se joue dans le menu à cases. */
    private boolean pleinEcran(Player p, Session s) {
        Ecrans e = plugin.ecrans();
        return e != null && !s.dansLeMenu && s.reglages.pleinEcran.actif() && !p.getPersistentDataContainer().has(sansEcran) && e.montrer(p, s, palierVu(s));
    }

    /** Coupe ou remet le plein écran d'un joueur connecté, et le garde pour ses prochaines connexions. Sa partie en cours finit comme elle a commencé. */
    void regler(Player p, boolean pleinEcran) {
        p.getScheduler().run(plugin, x -> {
            if (pleinEcran) {
                p.getPersistentDataContainer().remove(sansEcran);
            } else {
                p.getPersistentDataContainer().set(sansEcran, PersistentDataType.BYTE, (byte) 1);
            }
        }, null);
    }

    /** Il a cliqué un coffret. Le tirage est fait tout de suite : ce qui se joue ensuite à l'écran ne fait que le montrer. */
    void choisir(Player p, Session s, int coffre) {
        synchronized (s) {
            if (sessions.get(s.joueur) == s && s.phase == Session.Phase.CHOIX && coffre >= 0 && coffre < 4) {
                s.coffreCliquee = coffre;
                jouer(p, s);
            }
        }
    }

    void continuer(Player p, Session s) {
        synchronized (s) {
            if (sessions.get(s.joueur) == s && s.phase == Session.Phase.GAGNE) {
                suivant(p, s);
            }
        }
    }

    void partir(Player p, Session s) {
        synchronized (s) {
            if (sessions.get(s.joueur) == s && (s.phase == Session.Phase.CHOIX || s.phase == Session.Phase.GAGNE)) {
                arreter(p, s);
            }
        }
    }

    /** Il a vu ses gains partir : l'écran se ferme, la suite vient dans {@link #ecranRendu}. */
    void perduVue(Player p, Session s) {
        synchronized (s) {
            if (sessions.get(s.joueur) == s && s.phase == Session.Phase.PERDU && !reprisePossible(s)) {
                perdre(p, s, true);
            }
        }
    }

    /** L'écran est rendu : fin de la partie, ou scène coupée (téléportation, mort). Une partie qui n'est pas finie attend le joueur. */
    void ecranRendu(Player p, Session s, Spectacle spectacle) {
        synchronized (s) {
            if (s.spectacle == spectacle) {
                s.spectacle = null;
            }
            if (sessions.get(s.joueur) != s) {
                return;
            }
            switch (s.phase) {
                case PERDU -> arreter(p, s);
                case GAGNE, CHOIX -> {
                    if (s.phase == Session.Phase.GAGNE) {
                        suivant(p, s);
                    }
                    if (s.dansLeMenu && s.phase == Session.Phase.CHOIX) {
                        plugin.textes().envoyer(p, "partie.connexion-lente");
                        plugin.menus().ouvrirJeu(p, s);
                        return;
                    }
                    if (s.gagnes.isEmpty()) {
                        annuler(p, s);
                    } else if (sessions.get(s.joueur) == s) {
                        plugin.textes().envoyer(p, "partie.interrompue");
                    }
                }
                default -> {
                    // menu de la cagnotte ou de la reprise, partie finie : rien à reprendre
                }
            }
        }
    }

    private Spectacle.Palier palierVu(Session s) {
        Reglages r = s.reglages;
        int avant = 0;
        for (int n = s.palier; r.sansPiegeActif && avant == 0 && n <= r.paliers; n++) {
            if (Jeu.sansPiege(n, 0, true, r.sansPiegeTousLes)) {
                avant = n - s.palier;
                break;
            }
        }
        return new Spectacle.Palier(s.palier, r.paliers, Menus.pieges(s), avant, plugin.record(s.joueur), cagnotteVue(s));
    }

    private static List<Spectacle.Lot> cagnotteVue(Session s) {
        Map<String, Recompense> premieres = new LinkedHashMap<>();
        Map<String, Long> totaux = new LinkedHashMap<>();
        for (Session.Gagne g : Menus.regrouper(s)) {
            String id = compte(g.recompense());
            premieres.putIfAbsent(id, g.recompense());
            totaux.merge(id, g.quantite() * g.recompense().valeur, Long::sum);
        }
        List<Spectacle.Lot> lots = new ArrayList<>();
        premieres.forEach((id, r) -> lots.add(new Spectacle.Lot(id, r.objet(), r.nom, r.ensemble.isEmpty() ? "x" + totaux.get(id) : Nombres.entier(totaux.get(id)),
            Textes.clair(r.ensemble.isEmpty() ? Textes.court(r.nom) : Textes.court(r.nom).substring(0, 2) + r.ensemble), Textes.couleur(r.nom), r.sombre)));
        return lots;
    }

    private static String compte(Recompense r) {
        return r.ensemble.isEmpty() ? r.id : "ensemble " + r.ensemble;
    }

    private static Spectacle.Lot lotVu(Recompense r, int quantite) {
        return new Spectacle.Lot(compte(r), r.objet(), Textes.clair(Textes.remplacer(r.nom, "quantite", Integer.toString(quantite))), "x" + quantite, Textes.clair(Textes.court(r.nom)), Textes.couleur(r.nom), r.sombre);
    }

    /** À quel point son lot se fête, de 0 à 3 : ce que dit la configuration, ou sinon sa vraie chance à ce palier. */
    private static int fete(Session s) {
        Recompense r = s.coffres[s.coffreCliquee];
        return r.fete >= 0 ? r.fete : Jeu.rarete(s.reglages.recompenses.values(), r, s.palier);
    }

    private Spectacle.Resultat resultatVu(Session s, boolean gagne) {
        Spectacle.Lot[] lots = new Spectacle.Lot[4];
        for (int i = 0; i < 4; i++) {
            Recompense r = s.coffres[i];
            lots[i] = r == null ? null : lotVu(r, r.quantite(s.palier));
        }
        return new Spectacle.Resultat(s.coffreCliquee, gagne, lots, gagne ? fete(s) : 0,
                s.palier >= s.reglages.paliers, cagnotteVue(s), plugin.heureDeReouverture(s.joueur));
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
                    // seulement depuis l'écran de la cagnotte en cours : un clic de plus ne fait pas passer un palier
                    if (slot == retour && s.phase == Session.Phase.GAGNOTTE) {
                        Reglages.jouer(s.reglages.sonNavigation, p);
                        retourGagnotte(p, s);
                    }
                }
                case REPRISE -> clicReprise(p, s, slot);
            }
        }
    }

    private void clicJeu(Player p, Session s, int slot) {
        Reglages r = s.reglages;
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
                Reglages r = s.reglages;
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
        Reglages r = s.reglages;
        int palier = s.palier;
        if (s.coffreCliquee < 0) {
            s.coffreCliquee = 0;
        }
        if (!s.forcee && !s.delaiPris) {
            s.delaiPris = true;
            plugin.commencerDelai(s.joueur, System.currentTimeMillis());
        }
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        int pieges = Menus.pieges(s);
        boolean gagne = pieges == 0 || Jeu.gagne(r.chances[palier], hasard);
        s.coffres = Jeu.coffres(r.recompenses.values(), palier, s.coffreCliquee, gagne, pieges, hasard);
        if (gagne) {
            Recompense rec = s.coffres[s.coffreCliquee];
            s.gagnes.put(palier, new Session.Gagne(rec, rec.quantite(palier)));
            if (s.victoiresForcees > 0) {
                s.victoiresForcees--;
            }
            s.phase = Session.Phase.GAGNE;
            plugin.remises().ecrirePartie(s, EN_COURS);
            if (s.spectacle == null) {
                Reglages.jouer(r.sonGagne, p);
                programmerSuite(p, s);
            }
        } else {
            s.phase = Session.Phase.PERDU;
            if (s.spectacle == null) {
                Reglages.jouer(r.sonPerdu, p);
            }
            if (reprisePossible(s)) {
                plugin.remises().ecrirePartie(s, PERDU);
            } else {
                plugin.remises().effacerPartie(s.joueur);
            }
        }
        if (s.spectacle != null) {
            s.spectacle.resultat(resultatVu(s, gagne));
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
        }, s.reglages.affichageTicks);
    }

    private void suivant(Player p, Session s) {
        s.arreterTache();
        if (s.palier >= s.reglages.paliers) {
            plugin.textes().envoyer(p, "partie.fin");
            terminer(p, s);
            return;
        }
        s.palier++;
        s.phase = Session.Phase.CHOIX;
        s.coffres = null;
        s.coffreCliquee = -1;
        if (s.spectacle != null) {
            s.spectacle.palier(palierVu(s));
        }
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
        refermer(p, s);
    }

    /** Le menu se ferme, ou la scène finit d'elle-même. */
    private static void refermer(Player p, Session s) {
        if (s.spectacle != null) {
            s.spectacle.fermer();
        } else if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menus.Ecran) {
            p.closeInventory();
        }
    }

    /** Le joueur repart avec sa cagnotte. */
    private void terminer(Player p, Session s) {
        s.phase = Session.Phase.FIN;
        s.arreterTache();
        sessions.remove(s.joueur);
        int palier = s.pot().palier;
        if (s.spectacle != null) {
            s.spectacle.gains(palier, palier > plugin.record(s.joueur) && plugin.record(s.joueur) > 0);
        }
        plugin.remises().terminer(s);
        if (s.spectacle == null) {
            refermer(p, s);
        }
    }

    /** Le joueur perd sa cagnotte. {@code reprisesRefusees} : le message dit qu'il n'y a plus de reprise. */
    private void perdre(Player p, Session s, boolean reprisesRefusees) {
        int palier = s.palier;
        s.phase = Session.Phase.FIN;
        s.arreterTache();
        sessions.remove(s.joueur);
        plugin.remises().effacerPartie(s.joueur);
        Textes t = plugin.textes();
        if (reprisesRefusees && !s.reglages.reprises.isEmpty()) {
            t.envoyer(p, "partie.plus-de-reprise");
        }
        t.envoyer(p, "partie.perdu", "palier", Integer.toString(palier));
        plugin.journal("partie", s.nom + " perdu au palier " + palier + " (cagnotte perdue : " + Remises.resume(s.pot()) + ")");
        refermer(p, s);
    }

    private static boolean reprisePossible(Session s) {
        return s.reprises < s.reglages.reprises.size();
    }

    private static Reglages.Reprise reprise(Session s) {
        return s.reglages.reprises.get(s.reprises);
    }

    private void clicReprise(Player p, Session s, int slot) {
        Reglages r = s.reglages;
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
                        Reglages.jouer(r.sonRefus, en);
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
                    plugin.remises().ecrirePartie(s, EN_COURS);
                    if (!pleinEcran(en, s)) {
                        plugin.menus().ouvrirJeu(en, s);
                    }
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

    /** Le joueur se déconnecte : sa cagnotte l'attend, sauf s'il avait déjà perdu. */
    void parti(UUID joueur) {
        Session s = sessions.remove(joueur);
        if (s == null) {
            return;
        }
        synchronized (s) {
            reglerDepart(s);
        }
    }

    /** Arrêt du plugin : chaque partie en cours est réglée comme si son joueur partait. */
    void toutesFinies() {
        for (Session s : sessions.values()) {
            synchronized (s) {
                reglerDepart(s);
            }
        }
        sessions.clear();
    }

    private void reglerDepart(Session s) {
        s.arreterTache();
        if (s.phase == Session.Phase.FIN) {
            // déjà réglée (remise, annulée ou perdue) pendant que le départ attendait le verrou : rien de plus
            return;
        }
        // l'écran de la cagnotte ne change rien : une partie perdue reste perdue
        Session.Phase phase = s.phase == Session.Phase.GAGNOTTE ? s.avantGagnotte : s.phase;
        s.phase = Session.Phase.FIN;
        if (phase == Session.Phase.PERDU || phase == Session.Phase.REPRISE) {
            plugin.remises().effacerPartie(s.joueur);
            plugin.paiement().annuler(s.joueur);
        } else {
            plugin.remises().mettreEnAttente(s);
        }
    }

    // ---- Dessin ----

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
}
