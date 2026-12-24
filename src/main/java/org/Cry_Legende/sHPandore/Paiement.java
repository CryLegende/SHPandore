package org.Cry_Legende.sHPandore;

import me.clip.placeholderapi.PlaceholderAPI;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/** Le prix d'une reprise : Vault, EXP, ou une monnaie lue par placeholder et payée par une commande console. */
final class Paiement {

    private record Attente(Consumer<Boolean> suite, BukkitTask delai) {
    }

    private final SHPandore plugin;
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();

    Paiement(SHPandore plugin) {
        this.plugin = plugin;
    }

    /** Prend le prix puis rappelle {@code suite(vrai)} ; rend {@code suite(faux)} sans rien prendre quand le joueur ne peut pas payer. */
    void payer(Player p, Reglages.Reprise reprise, Consumer<Boolean> suite) {
        Reglages.Monnaie m = reprise.monnaie();
        switch (m.type()) {
            case "vault" -> suite.accept(retirerVault(p, reprise.prix()));
            case "exp" -> {
                if (Experience.total(p) < reprise.prix()) {
                    suite.accept(false);
                } else {
                    Experience.regler(p, Experience.total(p) - (int) reprise.prix());
                    suite.accept(true);
                }
            }
            default -> payerParCommande(p, reprise, suite);
        }
    }

    private void payerParCommande(Player p, Reglages.Reprise reprise, Consumer<Boolean> suite) {
        Reglages.Monnaie m = reprise.monnaie();
        long solde = solde(p, m.solde());
        if (solde >= 0 && solde < reprise.prix()) {
            suite.accept(false);
            return;
        }
        UUID id = p.getUniqueId();
        BukkitTask delai = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Attente a = attentes.remove(id);
            if (a != null) {
                plugin.getLogger().warning("Le paiement de " + p.getName() + " (" + m.id() + ") n'a pas répondu à temps, refusé.");
                a.suite().accept(false);
            }
        }, 8 * 20L);
        attentes.put(id, new Attente(suite, delai));
        String commande = Textes.remplacer(m.paiement(), "joueur", p.getName(), "prix", Long.toString(reprise.prix()));
        RuntimeException erreur = null;
        try {
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commande)) {
                return;
            }
        } catch (RuntimeException e) {
            erreur = e;
        }
        plugin.getLogger().log(Level.SEVERE, "Commande de paiement refusée : " + commande, erreur);
        Attente a = attentes.remove(id);
        if (a != null) {
            a.delai().cancel();
            a.suite().accept(false);
        }
    }

    /** La réponse de la commande de paiement : « shpandore payment ok|refus <joueur> ». Rend faux si rien n'attendait. */
    boolean reponse(String joueur, boolean ok) {
        Player p = Bukkit.getPlayerExact(joueur);
        if (p == null) {
            return false;
        }
        Attente a = attentes.remove(p.getUniqueId());
        if (a == null) {
            return false;
        }
        a.delai().cancel();
        a.suite().accept(ok);
        return true;
    }

    void annuler(UUID joueur) {
        Attente a = attentes.remove(joueur);
        if (a != null) {
            a.delai().cancel();
        }
    }

    /** Le solde lu par placeholder, -1 quand il n'est pas lisible. */
    private static long solde(Player p, String placeholder) {
        if (placeholder.isBlank() || !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return -1;
        }
        String texte = AvecPapi.lire(p, placeholder).replaceAll("[\\s\\u00a0\\u202f]", "").replace(',', '.');
        try {
            return (long) Math.floor(Double.parseDouble(texte));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private Economy economie() {
        if (!plugin.getServer().getPluginManager().isPluginEnabled("Vault")) {
            return null;
        }
        RegisteredServiceProvider<Economy> rsp = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        return rsp == null ? null : rsp.getProvider();
    }

    private boolean retirerVault(Player p, long prix) {
        Economy e = economie();
        if (e == null || !e.has(p, prix)) {
            return false;
        }
        EconomyResponse r = e.withdrawPlayer(p, prix);
        return r != null && r.transactionSuccess();
    }

    /** Seule classe qui touche à PlaceholderAPI. */
    private static final class AvecPapi {
        static String lire(Player p, String texte) {
            return PlaceholderAPI.setPlaceholders(p, texte);
        }
    }

    /** Les points d'EXP d'un joueur : niveau et barre, comme le jeu les compte. */
    static final class Experience {

        private Experience() {
        }

        static int pointsAuNiveau(int niveau) {
            if (niveau <= 16) {
                return niveau * niveau + 6 * niveau;
            }
            if (niveau <= 31) {
                return (int) (2.5 * niveau * niveau - 40.5 * niveau + 360);
            }
            return (int) (4.5 * niveau * niveau - 162.5 * niveau + 2220);
        }

        static int pointsPourMonter(int niveau) {
            if (niveau >= 31) {
                return 9 * niveau - 158;
            }
            if (niveau >= 16) {
                return 5 * niveau - 38;
            }
            return 2 * niveau + 7;
        }

        static int total(Player p) {
            return pointsAuNiveau(p.getLevel()) + Math.round(p.getExp() * pointsPourMonter(p.getLevel()));
        }

        static void regler(Player p, int total) {
            p.setLevel(0);
            p.setExp(0f);
            if (total > 0) {
                p.giveExp(total);
            }
        }
    }
}
