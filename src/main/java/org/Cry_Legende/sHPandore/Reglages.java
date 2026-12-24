package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Les réglages de config.yml. Rien ne change si le fichier est invalide. Un nom d'objet ou de son inconnu (faute de frappe,
 * nom changé par une version du jeu) n'arrête pas le jeu : il est dit dans la console, l'objet du jar le remplace et le son
 * ne se joue pas.
 */
final class Reglages {

    record Son(Sound son, float volume, float hauteur) {

        void jouer(Player p) {
            p.playSound(p.getLocation(), son, volume, hauteur);
        }
    }

    record Monnaie(String id, String nom, String type, String solde, String paiement) {
    }

    record Reprise(Monnaie monnaie, long prix) {
    }

    final ConfigurationSection baseDeDonnees;
    final Reouverture reouverture;
    final int rappelSecondes;
    final int paliers;
    final boolean sansPiegeActif;
    final int sansPiegeTousLes;
    final boolean revelationInstantanee;
    final int attenteTicks;
    final int clignotementTicks;
    final int affichageTicks;
    /** Chance de gagner en %, indexée par palier (0 inutilisé). */
    final int[] chances;
    final Map<String, Recompense> recompenses;
    /** La reprise n° i + 1 est à l'index i ; sa liste s'arrête à la première reprise manquante. */
    final List<Reprise> reprises;

    final String titre;
    final String titreGagnotte;
    final String titreReprise;
    final Material cadre;
    final Material accent;
    final int caseArret;
    final int caseGagnotte;
    final List<Integer> casesCoffres;
    final List<Integer> casesEtat;
    final List<Integer> casesGains;
    final Material iconeArret;
    final Material iconeGagnotte;
    final Material iconeCoffre;
    final Material iconePiege;
    final Material iconeAucunGain;
    final Material etatAttente;
    final Material etatGagne;
    final Material etatPerdu;
    final Material etatSansPiege;
    final Material iconeRetour;
    final Material iconeAbandon;
    final Material iconeReprise;
    final int caseAbandon;
    final int caseReprise;

    final Son sonClic;
    final Son sonNavigation;
    final Son sonRevelation;
    final Son sonGagne;
    final Son sonPerdu;
    final Son sonFin;
    final Son sonRefus;

    Reglages(YamlConfiguration c, Logger log) {
        baseDeDonnees = c.getConfigurationSection("base-de-donnees");
        reouverture = Reouverture.lire(c.getConfigurationSection("jeu"));
        rappelSecondes = Math.max(0, c.getInt("jeu.rappel-secondes"));
        paliers = c.getInt("jeu.paliers");
        if (paliers < 1 || paliers > 500) {
            throw new IllegalArgumentException("jeu.paliers : entre 1 et 500");
        }
        sansPiegeActif = c.getBoolean("jeu.sans-piege.actif");
        sansPiegeTousLes = Math.max(1, c.getInt("jeu.sans-piege.tous-les"));
        revelationInstantanee = c.getBoolean("jeu.revelation.instantanee");
        attenteTicks = Math.max(1, c.getInt("jeu.revelation.attente-ticks"));
        clignotementTicks = Math.max(1, c.getInt("jeu.revelation.clignotement-ticks"));
        affichageTicks = Math.max(1, c.getInt("jeu.revelation.affichage-ticks"));
        chances = lireChances(c.getConfigurationSection("chances-de-gagner"), paliers);
        recompenses = lireRecompenses(c.getConfigurationSection("recompenses"), paliers, log);
        Map<String, Monnaie> monnaies = lireMonnaies(c.getConfigurationSection("monnaies"));
        reprises = lireReprises(c.getConfigurationSection("reprises"), monnaies, paliers);

        titre = c.getString("menu.titre");
        titreGagnotte = c.getString("menu.titre-gagnotte");
        titreReprise = c.getString("menu.titre-reprise");
        cadre = materiau(c, "menu.cadre", log);
        accent = materiau(c, "menu.accent", log);
        caseArret = c.getInt("menu.case-arret");
        caseGagnotte = c.getInt("menu.case-gagnotte");
        casesCoffres = Tranches.liste(c.getString("menu.cases-coffres"), "menu.cases-coffres");
        if (casesCoffres.size() != 4) {
            throw new IllegalArgumentException("menu.cases-coffres : quatre cases attendues");
        }
        casesEtat = Tranches.liste(c.getString("menu.cases-etat"), "menu.cases-etat");
        casesGains = Tranches.liste(c.getString("menu.cases-gains"), "menu.cases-gains");
        for (int i : casesCoffres) {
            verifierCase(i, "menu.cases-coffres");
        }
        for (int i : casesEtat) {
            verifierCase(i, "menu.cases-etat");
        }
        for (int i : casesGains) {
            verifierCase(i, "menu.cases-gains");
        }
        verifierCase(caseArret, "menu.case-arret");
        verifierCase(caseGagnotte, "menu.case-gagnotte");
        iconeArret = materiau(c, "menu.icone-arret", log);
        iconeGagnotte = materiau(c, "menu.icone-gagnotte", log);
        iconeCoffre = materiau(c, "menu.icone-coffre", log);
        iconePiege = materiau(c, "menu.icone-piege", log);
        iconeAucunGain = materiau(c, "menu.icone-aucun-gain", log);
        etatAttente = materiau(c, "menu.etat-attente", log);
        etatGagne = materiau(c, "menu.etat-gagne", log);
        etatPerdu = materiau(c, "menu.etat-perdu", log);
        etatSansPiege = materiau(c, "menu.etat-sans-piege", log);
        iconeRetour = materiau(c, "menu.icone-retour", log);
        iconeAbandon = materiau(c, "menu.icone-abandon", log);
        iconeReprise = materiau(c, "menu.icone-reprise", log);
        caseAbandon = c.getInt("menu.case-abandon");
        caseReprise = c.getInt("menu.case-reprise");
        if (caseAbandon < 0 || caseAbandon > 26 || caseReprise < 0 || caseReprise > 26) {
            throw new IllegalArgumentException("menu.case-abandon et menu.case-reprise : entre 0 et 26 (menu de 3 lignes)");
        }

        sonClic = son(c, "sons.clic", log);
        sonNavigation = son(c, "sons.navigation", log);
        sonRevelation = son(c, "sons.revelation", log);
        sonGagne = son(c, "sons.gagne", log);
        sonPerdu = son(c, "sons.perdu", log);
        sonFin = son(c, "sons.fin", log);
        sonRefus = son(c, "sons.refus", log);
    }

    private static void verifierCase(int i, String ou) {
        if (i < 0 || i > 53) {
            throw new IllegalArgumentException(ou + " : la case " + i + " n'existe pas (0 à 53)");
        }
    }

    /** L'objet d'une option de config.yml ; celui du jar quand le nom est inconnu ou n'est pas un objet. */
    private static Material materiau(YamlConfiguration c, String chemin, Logger log) {
        Material m = icone(c.getString(chemin), log, chemin);
        if (m == null) {
            Configuration jar = c.getDefaults();
            m = jar == null ? null : icone(jar.getString(chemin), null, chemin);
        }
        return m == null ? Material.PAPER : m;
    }

    /** Un nom d'objet de config.yml, null (et un avertissement) quand il ne peut pas s'afficher dans un menu. */
    private static Material icone(String nom, Logger log, String chemin) {
        Material m = NomsJeu.materiau(nom, log, "config.yml, " + chemin);
        boolean vide = nom == null || nom.isBlank();
        if (log != null && (vide || m != null && !affichable(m))) {
            log.warning("config.yml, " + chemin + " : " + (vide ? "aucun objet" : "« " + nom + " » n'est pas un objet")
                    + ", il faut le nom d'un objet du jeu.");
        }
        return m != null && affichable(m) ? m : null;
    }

    private static boolean affichable(Material m) {
        return m.isItem() && !m.isAir();
    }

    /** « identifiant volume hauteur » ; null (aucun son) quand l'option est vide ou le son inconnu. */
    private static Son son(YamlConfiguration c, String chemin, Logger log) {
        String texte = c.getString(chemin);
        if (texte == null || texte.isBlank()) {
            return null;
        }
        String[] m = texte.trim().split("\\s+");
        Sound son = NomsJeu.son(m[0], log, "config.yml, " + chemin);
        try {
            return son == null ? null
                    : new Son(son, m.length > 1 ? Float.parseFloat(m[1]) : 1f, m.length > 2 ? Float.parseFloat(m[2]) : 1f);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(chemin + " : « identifiant volume hauteur » attendu (" + texte + ")");
        }
    }

    private static int[] lireChances(ConfigurationSection s, int paliers) {
        int[] chances = new int[paliers + 1];
        java.util.Arrays.fill(chances, -1);
        if (s != null) {
            for (String cle : s.getKeys(false)) {
                int[] b = Tranches.borne(cle, "chances-de-gagner." + cle);
                int valeur = s.getInt(cle);
                if (valeur < 0 || valeur > 100) {
                    throw new IllegalArgumentException("chances-de-gagner." + cle + " : un pourcentage de 0 à 100");
                }
                for (int p = Math.max(1, b[0]); p <= Math.min(paliers, b[1]); p++) {
                    chances[p] = valeur;
                }
            }
        }
        for (int p = 1; p <= paliers; p++) {
            if (chances[p] < 0) {
                throw new IllegalArgumentException("chances-de-gagner : le palier " + p + " n'a pas de chance");
            }
        }
        return chances;
    }

    private static Map<String, Recompense> lireRecompenses(ConfigurationSection s, int paliers, Logger log) {
        Map<String, Recompense> out = new LinkedHashMap<>();
        if (s == null) {
            throw new IllegalArgumentException("recompenses : aucune récompense");
        }
        for (String id : s.getKeys(false)) {
            ConfigurationSection r = s.getConfigurationSection(id);
            String ou = "recompenses." + id;
            if (r == null) {
                throw new IllegalArgumentException(ou + " : une récompense attendue");
            }
            Material icone = icone(r.getString("icone"), log, ou + ".icone");
            List<String> commandes = new ArrayList<>();
            if (r.isList("commandes")) {
                commandes.addAll(r.getStringList("commandes"));
            } else if (r.isString("commandes")) {
                commandes.add(r.getString("commandes"));
            }
            commandes.removeIf(String::isBlank);
            if (commandes.isEmpty()) {
                throw new IllegalArgumentException(ou + ".commandes : au moins une commande");
            }
            int[] quantites = new int[paliers + 1];
            int[] poids = new int[paliers + 1];
            ConfigurationSection p = r.getConfigurationSection("paliers");
            if (p != null) {
                for (String tranche : p.getKeys(false)) {
                    int[] b = Tranches.borne(tranche, ou + ".paliers." + tranche);
                    int q = p.getInt(tranche + ".quantite");
                    int w = p.getInt(tranche + ".poids");
                    if (q < 0 || w < 0) {
                        throw new IllegalArgumentException(ou + ".paliers." + tranche + " : quantite et poids positifs");
                    }
                    for (int n = Math.max(1, b[0]); n <= Math.min(paliers, b[1]); n++) {
                        quantites[n] = q;
                        poids[n] = w;
                    }
                }
            }
            out.put(id, new Recompense(id, out.size(), r.getString("nom", id), icone == null ? Material.PAPER : icone, r.getStringList("description"),
                    List.copyOf(commandes), r.getString("ligne", ""), quantites, poids));
        }
        for (int p = 1; p <= paliers; p++) {
            boolean une = false;
            for (Recompense r : out.values()) {
                une |= r.sortAu(p);
            }
            if (!une) {
                throw new IllegalArgumentException("recompenses : aucune récompense ne sort au palier " + p);
            }
        }
        return out;
    }

    private static Map<String, Monnaie> lireMonnaies(ConfigurationSection s) {
        Map<String, Monnaie> out = new LinkedHashMap<>();
        if (s == null) {
            return out;
        }
        for (String id : s.getKeys(false)) {
            ConfigurationSection m = s.getConfigurationSection(id);
            String ou = "monnaies." + id;
            if (m == null) {
                throw new IllegalArgumentException(ou + " : une monnaie attendue");
            }
            String type = m.getString("type", "").toLowerCase(Locale.ROOT);
            if (!List.of("vault", "exp", "commande").contains(type)) {
                throw new IllegalArgumentException(ou + ".type : vault, exp ou commande");
            }
            if (type.equals("commande") && m.getString("paiement", "").isBlank()) {
                throw new IllegalArgumentException(ou + ".paiement : la commande de paiement manque");
            }
            out.put(id, new Monnaie(id, m.getString("nom", id), type, m.getString("solde", ""), m.getString("paiement", "")));
        }
        return out;
    }

    private static List<Reprise> lireReprises(ConfigurationSection s, Map<String, Monnaie> monnaies, int paliers) {
        Reprise[] parNumero = new Reprise[paliers + 2];
        if (s != null) {
            for (String cle : s.getKeys(false)) {
                int[] b = Tranches.borne(cle, "reprises." + cle);
                Monnaie m = monnaies.get(s.getString(cle + ".monnaie", ""));
                if (m == null) {
                    throw new IllegalArgumentException("reprises." + cle + ".monnaie : monnaie inconnue " + s.getString(cle + ".monnaie"));
                }
                long prix = s.getLong(cle + ".prix");
                if (prix < 1) {
                    throw new IllegalArgumentException("reprises." + cle + ".prix : un prix d'au moins 1");
                }
                for (int n = Math.max(1, b[0]); n <= Math.min(paliers + 1, b[1]); n++) {
                    parNumero[n] = new Reprise(m, prix);
                }
            }
        }
        List<Reprise> out = new ArrayList<>();
        for (int n = 1; n < parNumero.length && parNumero[n] != null; n++) {
            out.add(parNumero[n]);
        }
        return List.copyOf(out);
    }

    static void jouer(Son son, Player p) {
        if (son != null) {
            son.jouer(p);
        }
    }
}
