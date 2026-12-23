package org.Cry_Legende.sHPandore;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Les trois menus : le jeu (coffres), la gagnotte et la reprise. Dessinés d'après config.yml et messages.yml. */
final class Menus {

    enum Type { JEU, GAGNOTTE, REPRISE }

    /** Un menu ouvert : à quelle session il appartient, de quel genre il est. */
    static final class Ecran implements InventoryHolder {
        final Session session;
        final Type type;
        private Inventory inventaire;

        Ecran(Session session, Type type) {
            this.session = session;
            this.type = type;
        }

        @Override
        public Inventory getInventory() {
            return inventaire;
        }
    }

    private final SHPandore plugin;

    Menus(SHPandore plugin) {
        this.plugin = plugin;
    }

    // ---- Ouverture ----

    void ouvrirJeu(Player p, Session s) {
        Reglages r = plugin.reglages();
        Ecran e = new Ecran(s, Type.JEU);
        e.inventaire = Bukkit.createInventory(e, 54, Textes.objet(r.titre));
        dessinerJeu(e);
        p.openInventory(e.inventaire);
    }

    void ouvrirGagnotte(Player p, Session s) {
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        Pot.Contenu pot = s.pot();
        int lignes = Math.min(6, Math.max(2, (pot.lots.size() + 8) / 9 + 1));
        Ecran e = new Ecran(s, Type.GAGNOTTE);
        e.inventaire = Bukkit.createInventory(e, lignes * 9, Textes.objet(r.titreGagnotte));
        remplirCadre(e.inventaire);
        int case_ = 0;
        for (Session.Gagne g : regrouper(s)) {
            if (case_ >= (lignes - 1) * 9) {
                break;
            }
            e.inventaire.setItem(case_++, objetRecompense(g.recompense(), g.quantite(), "", false));
        }
        e.inventaire.setItem(lignes * 9 - 5, objet(r.iconeRetour, t.texte("menu.retour.nom"), List.of(), false, 1));
        p.openInventory(e.inventaire);
    }

    void ouvrirReprise(Player p, Session s, Reglages.Reprise reprise) {
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        Ecran e = new Ecran(s, Type.REPRISE);
        e.inventaire = Bukkit.createInventory(e, 27, Textes.objet(r.titreReprise));
        remplirCadre(e.inventaire);
        String palier = Integer.toString(s.palier);
        String restantes = Integer.toString(r.reprises.size() - s.reprises);
        String prix = Nombres.entier(reprise.prix());
        e.inventaire.setItem(r.caseAbandon, objet(r.iconeAbandon, t.texte("menu.reprise.abandon.nom"),
                lignes(t.liste("menu.reprise.abandon.lore")), false, 1));
        e.inventaire.setItem(r.caseReprise, objet(r.iconeReprise,
                t.texte("menu.reprise.continuer.nom", "palier", palier),
                lignes(t.liste("menu.reprise.continuer.lore", "palier", palier, "prix", prix,
                        "monnaie", reprise.monnaie().nom(), "restantes", restantes)), false, 1));
        p.openInventory(e.inventaire);
    }

    // ---- Menu du jeu ----

    /** Redessine tout le menu du jeu d'après l'état de la session. */
    void dessinerJeu(Ecran e) {
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        Session s = e.session;
        Inventory inv = e.inventaire;
        remplirCadre(inv);
        boolean sansPiege = sansPiege(s);

        String palier = Integer.toString(s.palier);
        inv.setItem(r.caseArret, objet(r.iconeArret, t.texte("menu.arret.nom", "palier", palier),
                lignes(t.liste("menu.arret.lore", "palier", palier)), sansPiege, Math.min(64, s.palier)));
        inv.setItem(r.caseGagnotte, objet(r.iconeGagnotte, t.texte("menu.gagnotte.nom"),
                lignes(t.liste("menu.gagnotte.lore", "record", record(s))), false, 1));
        dessinerEtat(e);
        dessinerCoffres(e);
        dessinerGains(e);
    }

    void dessinerEtat(Ecran e) {
        Session s = e.session;
        Reglages r = plugin.reglages();
        Material m = switch (s.phase) {
            case GAGNE -> r.etatGagne;
            case PERDU -> r.etatPerdu;
            case REVELATION -> s.clignote % 2 == 0 ? r.etatGagne : r.etatPerdu;
            default -> sansPiege(s) ? r.etatSansPiege : r.etatAttente;
        };
        List<String> lore = m == r.etatSansPiege && s.phase == Session.Phase.CHOIX
                ? t().liste("menu.etat.sans-piege") : List.of();
        ItemStack item = objet(m, " ", lignes(lore), false, 1);
        for (int i : r.casesEtat) {
            e.inventaire.setItem(i, item);
        }
    }

    void dessinerCoffres(Ecran e) {
        Session s = e.session;
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        for (int i = 0; i < 4; i++) {
            int slot = r.casesCoffres.get(i);
            if (s.coffres == null) {
                boolean sansPiege = sansPiege(s);
                e.inventaire.setItem(slot, objet(r.iconeCoffre, t.texte("menu.coffre.nom"),
                        lignes(t.liste(sansPiege ? "menu.coffre.lore-sans-piege" : "menu.coffre.lore",
                                "chance", Integer.toString(sansPiege ? 100 : r.chances[s.palier]))), false, 1));
                continue;
            }
            boolean choisi = i == s.coffreCliquee;
            Recompense rec = s.coffres[i];
            if (rec == null) {
                String resultat = t.texte(choisi ? "menu.resultat.perdu" : "menu.resultat.pas-piege");
                e.inventaire.setItem(slot, objet(r.iconePiege, t.texte("menu.piege.nom"),
                        lignes(t.liste("menu.piege.lore", "resultat", resultat)), choisi, 1));
            } else {
                String resultat = t.texte(choisi ? "menu.resultat.gagne" : "menu.resultat.pas-gagne");
                e.inventaire.setItem(slot, objetRecompense(rec, rec.quantite(s.palier), resultat, choisi));
            }
        }
    }

    /** Les cinq dernières récompenses gagnées, la plus récente à droite ; une vitre jaune là où il n'y en a pas. */
    void dessinerGains(Ecran e) {
        Session s = e.session;
        Reglages r = plugin.reglages();
        Textes t = plugin.textes();
        int cases = r.casesGains.size();
        for (int i = 0; i < cases; i++) {
            int palier = s.palier - cases + i + (s.phase == Session.Phase.GAGNE || s.phase == Session.Phase.FIN ? 1 : 0);
            Session.Gagne g = s.gagnes.get(palier);
            int slot = r.casesGains.get(i);
            if (g == null) {
                e.inventaire.setItem(slot, objet(r.iconeAucunGain, t.texte("menu.aucun-gain.nom"), List.of(), false, 1));
            } else {
                e.inventaire.setItem(slot, objetRecompense(g.recompense(), g.quantite(), "", false, Math.max(1, Math.min(64, palier))));
            }
        }
    }

    boolean sansPiege(Session s) {
        Reglages r = plugin.reglages();
        return Jeu.sansPiege(s.palier, s.victoiresForcees, r.sansPiegeActif, r.sansPiegeTousLes);
    }

    /** « palier 7 », ou le texte de celui qui n'a encore rien emporté. */
    private String record(Session s) {
        int palier = plugin.record(s.joueur);
        return palier > 0 ? t().texte("menu.gagnotte.record", "palier", Integer.toString(palier)) : t().texte("menu.gagnotte.sans-record");
    }

    // ---- Objets ----

    private Textes t() {
        return plugin.textes();
    }

    private void remplirCadre(Inventory inv) {
        Reglages r = plugin.reglages();
        ItemStack cadre = objet(r.cadre, " ", List.of(), false, 1);
        ItemStack accent = objet(r.accent, " ", List.of(), false, 1);
        int taille = inv.getSize();
        for (int i = 0; i < taille; i++) {
            inv.setItem(i, i < 9 || i >= taille - 9 ? cadre : accent);
        }
    }

    ItemStack objetRecompense(Recompense r, int quantite, String resultat, boolean brille) {
        return objetRecompense(r, quantite, resultat, brille, 1);
    }

    ItemStack objetRecompense(Recompense r, int quantite, String resultat, boolean brille, int nombre) {
        String q = Integer.toString(quantite);
        List<String> lore = new ArrayList<>();
        lore.add("");
        for (String l : r.description) {
            lore.add(Textes.remplacer(l, "quantite", q));
        }
        if (!resultat.isEmpty()) {
            lore.add("");
            lore.add(resultat);
        }
        return objet(r.icone, Textes.remplacer(r.nom, "quantite", q), lignes(lore), brille, nombre);
    }

    /** Les lignes d'une description, chacune pouvant s'étendre sur plusieurs lignes (un « \n » écrit dans un texte). */
    private static List<String> lignes(List<String> l) {
        List<String> out = new ArrayList<>(l.size());
        for (String s : l) {
            for (String morceau : s.split("\n", -1)) {
                out.add(morceau);
            }
        }
        return out;
    }

    static ItemStack objet(Material m, String nom, List<String> lore, boolean brille, int nombre) {
        ItemStack item = new ItemStack(m, Math.max(1, Math.min(nombre, m.getMaxStackSize())));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Textes.objet(nom));
        if (!lore.isEmpty()) {
            meta.lore(Textes.objets(lore));
        }
        if (brille) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    /** Les regroupements de la gagnotte : une entrée par récompense, quantités additionnées, dans l'ordre de config.yml. */
    static List<Session.Gagne> regrouper(Session s) {
        List<Session.Gagne> out = new ArrayList<>();
        outer:
        for (Session.Gagne g : s.gagnes.values()) {
            for (int i = 0; i < out.size(); i++) {
                if (out.get(i).recompense().id.equals(g.recompense().id)) {
                    out.set(i, new Session.Gagne(g.recompense(), out.get(i).quantite() + g.quantite()));
                    continue outer;
                }
            }
            out.add(g);
        }
        out.sort(java.util.Comparator.comparingInt(g -> g.recompense().ordre));
        return out;
    }
}
