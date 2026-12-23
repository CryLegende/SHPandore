package org.Cry_Legende.sHPandore;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Les réglages de config.yml (hors base de données, lue une fois au démarrage). Rien ne change si le fichier est invalide. */
final class Reglages {

    record Son(String nom, float volume, float hauteur) {

        static Son lire(String texte) {
            if (texte == null || texte.isBlank()) {
                return null;
            }
            String[] m = texte.trim().split("\\s+");
            try {
                return new Son(m[0], m.length > 1 ? Float.parseFloat(m[1]) : 1f, m.length > 2 ? Float.parseFloat(m[2]) : 1f);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("son invalide : " + texte);
            }
        }

        void jouer(Player p) {
            p.playSound(p.getLocation(), nom, volume, hauteur);
        }
    }

    record Monnaie(String id, String nom, String type, String solde, String paiement) {
    }

    record Reprise(Monnaie monnaie, long prix) {
    }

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

    final String fichierDelais;
    final String fichierGains;

    Reglages(YamlConfiguration c) {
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
        recompenses = lireRecompenses(c.getConfigurationSection("recompenses"), paliers);
        Map<String, Monnaie> monnaies = lireMonnaies(c.getConfigurationSection("monnaies"));
        reprises = lireReprises(c.getConfigurationSection("reprises"), monnaies, paliers);

        titre = c.getString("menu.titre");
        titreGagnotte = c.getString("menu.titre-gagnotte");
        titreReprise = c.getString("menu.titre-reprise");
        cadre = materiau(c, "menu.cadre");
        accent = materiau(c, "menu.accent");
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
        iconeArret = materiau(c, "menu.icone-arret");
        iconeGagnotte = materiau(c, "menu.icone-gagnotte");
        iconeCoffre = materiau(c, "menu.icone-coffre");
        iconePiege = materiau(c, "menu.icone-piege");
        iconeAucunGain = materiau(c, "menu.icone-aucun-gain");
        etatAttente = materiau(c, "menu.etat-attente");
        etatGagne = materiau(c, "menu.etat-gagne");
        etatPerdu = materiau(c, "menu.etat-perdu");
        etatSansPiege = materiau(c, "menu.etat-sans-piege");
        iconeRetour = materiau(c, "menu.icone-retour");
        iconeAbandon = materiau(c, "menu.icone-abandon");
        iconeReprise = materiau(c, "menu.icone-reprise");
        caseAbandon = c.getInt("menu.case-abandon");
        caseReprise = c.getInt("menu.case-reprise");
        if (caseAbandon < 0 || caseAbandon > 26 || caseReprise < 0 || caseReprise > 26) {
            throw new IllegalArgumentException("menu.case-abandon et menu.case-reprise : entre 0 et 26 (menu de 3 lignes)");
        }

        sonClic = Son.lire(c.getString("sons.clic"));
        sonNavigation = Son.lire(c.getString("sons.navigation"));
        sonRevelation = Son.lire(c.getString("sons.revelation"));
        sonGagne = Son.lire(c.getString("sons.gagne"));
        sonPerdu = Son.lire(c.getString("sons.perdu"));
        sonFin = Son.lire(c.getString("sons.fin"));
        sonRefus = Son.lire(c.getString("sons.refus"));

        fichierDelais = c.getString("reprise.fichier-delais", "");
        fichierGains = c.getString("reprise.fichier-gains", "");
    }

    private static void verifierCase(int i, String ou) {
        if (i < 0 || i > 53) {
            throw new IllegalArgumentException(ou + " : la case " + i + " n'existe pas (0 à 53)");
        }
    }

    private static Material materiau(YamlConfiguration c, String chemin) {
        String nom = c.getString(chemin);
        Material m = nom == null ? null : Material.matchMaterial(nom);
        if (m == null || m.isAir()) {
            throw new IllegalArgumentException(chemin + " : matériau inconnu " + nom);
        }
        return m;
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

    private static Map<String, Recompense> lireRecompenses(ConfigurationSection s, int paliers) {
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
            Material icone = Material.matchMaterial(r.getString("icone", ""));
            if (icone == null || icone.isAir()) {
                throw new IllegalArgumentException(ou + ".icone : matériau inconnu " + r.getString("icone"));
            }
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
            out.put(id, new Recompense(id, out.size(), r.getString("nom", id), icone, r.getStringList("description"),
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
