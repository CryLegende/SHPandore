package org.Cry_Legende.sHPandore;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /pandore (les joueurs) et /shpandore (le staff, aussi depuis la console). */
final class Commandes implements TabExecutor {

    private static final List<String> SOUS_COMMANDES = List.of("reload", "play", "reset", "screen", "payouts", "resend");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final SHPandore plugin;

    Commandes(SHPandore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("pandore")) {
            pandore(sender, args);
        } else {
            admin(sender, args);
        }
        return true;
    }

    // ---- /pandore ----

    private void pandore(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        if (args.length == 0 || args.length == 1 && (args[0].equalsIgnoreCase("play") || args[0].equalsIgnoreCase("jouer"))) {
            if (!(sender instanceof Player p)) {
                t.envoyer(sender, "commande.joueur-requis");
                return;
            }
            if (!p.hasPermission("shpandore.use")) {
                t.envoyer(sender, "commande.permission");
                return;
            }
            plugin.parties().ouvrir(p);
            return;
        }
        if (args[0].equalsIgnoreCase("play") && args.length <= 3) {
            // /pandore play <joueur> [n] : le même lancement que /shpandore play
            jouerPour(sender, java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        t.envoyer(sender, "commande.inconnue");
    }

    // ---- /shpandore ----

    private void admin(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        if (args.length == 3 && args[0].equalsIgnoreCase("payment") && sender instanceof ConsoleCommandSender) {
            // La réponse du plugin de la monnaie : seule la console la donne, jamais un membre du staff
            boolean ok = args[1].equalsIgnoreCase("ok");
            if (!plugin.paiement().reponse(args[2], ok) && ok) {
                // réponse arrivée trop tard, ou joueur parti : la somme est prise et sa partie est finie
                String message = args[2] + " a payé une reprise alors que sa partie n'attendait plus : somme à lui rendre";
                plugin.getLogger().warning(message);
                plugin.journal("partie", message);
            }
            return;
        }
        if (args.length == 0 || !SOUS_COMMANDES.contains(args[0].toLowerCase(Locale.ROOT))) {
            List<String> permises = permises(sender);
            if (permises.isEmpty()) {
                t.envoyer(sender, "commande.permission");
            } else {
                t.envoyer(sender, "commande.usage", "sous-commandes", String.join("|", permises));
            }
            return;
        }
        String sous = args[0].toLowerCase(Locale.ROOT);
        if (!sender.hasPermission("shpandore.admin." + sous)) {
            t.envoyer(sender, "commande.permission");
            return;
        }
        String[] reste = java.util.Arrays.copyOfRange(args, 1, args.length);
        switch (sous) {
            case "reload" -> {
                String erreur = plugin.recharger();
                if (erreur == null) {
                    t.envoyer(sender, "commande.reload-ok");
                } else {
                    t.envoyer(sender, "commande.reload-erreur", "erreur", erreur);
                }
            }
            case "play" -> jouerPour(sender, reste);
            case "reset" -> reinitialiser(sender, reste);
            case "screen" -> ecran(sender, reste);
            case "payouts" -> remises(sender, reste);
            case "resend" -> remettre(sender, reste);
            default -> t.envoyer(sender, "commande.inconnue");
        }
    }

    private List<String> permises(CommandSender sender) {
        List<String> out = new ArrayList<>();
        for (String s : SOUS_COMMANDES) {
            if (sender.hasPermission("shpandore.admin." + s)) {
                out.add(s);
            }
        }
        return out;
    }

    /** Le plein écran ou le menu à cases, pour ce joueur : le bouton « Effets visuels » s'en sert, pour un jeu qui rame. */
    private void ecran(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        boolean oui = args.length == 2 && args[0].equalsIgnoreCase("on");
        if (args.length != 2 || !oui && !args[0].equalsIgnoreCase("off")) {
            t.envoyer(sender, "commande.usage-screen");
            return;
        }
        Player cible = Bukkit.getPlayerExact(args[1]);
        if (cible == null) {
            t.envoyer(sender, "commande.joueur-inconnu", "joueur", args[1]);
            return;
        }
        plugin.parties().regler(cible, oui);
        t.envoyer(sender, oui ? "commande.screen-on" : "commande.screen-off", "joueur", cible.getName());
    }

    private void jouerPour(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        if (!sender.hasPermission("shpandore.admin.play")) {
            t.envoyer(sender, "commande.permission");
            return;
        }
        if (args.length < 1 || args.length > 2) {
            t.envoyer(sender, "commande.usage-play");
            return;
        }
        Player cible = Bukkit.getPlayerExact(args[0]);
        if (cible == null) {
            t.envoyer(sender, "commande.joueur-inconnu", "joueur", args[0]);
            return;
        }
        int forcees = 0;
        if (args.length == 2) {
            try {
                forcees = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                forcees = -1;
            }
            if (forcees < 1 || forcees > plugin.reglages().paliers) {
                t.envoyer(sender, "commande.victoires-invalides", "max", Integer.toString(plugin.reglages().paliers));
                return;
            }
        }
        if (!plugin.parties().lancerPour(cible, forcees)) {
            t.envoyer(sender, "commande.deja-en-jeu", "joueur", cible.getName());
            return;
        }
        t.envoyer(sender, "commande.partie-lancee", "joueur", cible.getName(), "victoires", Integer.toString(forcees));
    }

    private void reinitialiser(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        if (args.length != 1) {
            t.envoyer(sender, "commande.usage-reset");
            return;
        }
        UUID id = identifiant(args[0]);
        if (id == null) {
            t.envoyer(sender, "commande.joueur-inconnu", "joueur", args[0]);
            return;
        }
        plugin.reinitialiserDelai(id);
        t.envoyer(sender, "commande.reset-fait", "joueur", args[0]);
    }

    private void remises(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        if (args.length != 1) {
            t.envoyer(sender, "commande.usage-payouts");
            return;
        }
        UUID id = identifiant(args[0]);
        String nom = args[0];
        plugin.enBase(() -> plugin.base().derniers(id, nom, 10)).whenComplete((liste, erreur) -> plugin.surFilPrincipal(() -> {
            if (erreur != null) {
                t.envoyer(sender, "commande.erreur-base");
                plugin.getLogger().log(java.util.logging.Level.WARNING, "payouts", erreur);
                return;
            }
            if (liste.isEmpty()) {
                t.envoyer(sender, "commande.payouts-aucune", "joueur", nom);
                return;
            }
            t.envoyer(sender, "commande.payouts-titre", "joueur", nom);
            for (Base.Gain g : liste) {
                t.envoyer(sender, "commande.payouts-ligne", "numero", Long.toString(g.id()), "statut", g.statut(),
                        "date", date(g.cree()), "origine", g.source(),
                        "lots", Remises.resume(Pot.lire(g.contenu())));
            }
        }));
    }

    private void remettre(CommandSender sender, String[] args) {
        Textes t = plugin.textes();
        boolean confirme = args.length == 2 && args[1].equalsIgnoreCase(t.texte("commande.mot-confirmer"));
        long numero;
        try {
            numero = args.length == 1 || confirme ? Long.parseLong(args[0]) : -1;
        } catch (NumberFormatException e) {
            numero = -1;
        }
        if (numero < 1) {
            t.envoyer(sender, "commande.usage-resend");
            return;
        }
        long n = numero;
        plugin.enBase(() -> plugin.base().gain(n)).whenComplete((gain, erreur) -> plugin.surFilPrincipal(() -> {
            if (erreur != null || gain == null) {
                t.envoyer(sender, "commande.remise-inconnue", "numero", Long.toString(n));
                return;
            }
            Player p = gain.joueur() == null ? Bukkit.getPlayerExact(gain.nom()) : Bukkit.getPlayer(gain.joueur());
            if (p == null) {
                t.envoyer(sender, "commande.remise-hors-ligne", "joueur", gain.nom());
                return;
            }
            if (Base.REMIS.equals(gain.statut()) && !confirme) {
                t.envoyer(sender, "commande.remise-deja-donnee", "numero", Long.toString(n), "joueur", gain.nom(),
                        "date", date(gain.remis()), "mot", t.texte("commande.mot-confirmer"));
                return;
            }
            // Le changement d'état d'abord : deux commandes en même temps, ou la connexion du joueur, ne la donnent qu'une fois
            UUID id = p.getUniqueId();
            plugin.enBase(() -> plugin.remises().prendre(n, gain.statut())).whenComplete((prise, e) -> plugin.surFilPrincipal(() -> {
                if (e != null) {
                    t.envoyer(sender, "commande.erreur-base");
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "resend", e);
                    return;
                }
                Player en = Bukkit.getPlayer(id);
                if (!prise || en == null) {
                    if (prise) {
                        plugin.remises().rendre(n, gain.statut());
                    }
                    t.envoyer(sender, prise ? "commande.remise-hors-ligne" : "commande.remise-changee",
                            "joueur", gain.nom(), "numero", Long.toString(n));
                    return;
                }
                boolean tout = plugin.remises().remettre(en, gain);
                t.envoyer(sender, tout ? "commande.remise-renvoyee" : "commande.remise-encore-refusee",
                        "numero", Long.toString(n), "joueur", en.getName());
                plugin.journal("partie", "remise " + n + " renvoyée à " + en.getName() + " par " + sender.getName()
                        + (tout ? "" : ", encore refusée en partie"));
            }));
        }));
    }

    private String date(long moment) {
        return DATE.format(Instant.ofEpochMilli(moment).atZone(plugin.reglages().reouverture.fuseau()));
    }

    /** Un joueur par son nom : connecté, ou déjà vu par le serveur. */
    private UUID identifiant(String nom) {
        Player p = Bukkit.getPlayerExact(nom);
        if (p != null) {
            return p.getUniqueId();
        }
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(nom);
        return o == null ? null : o.getUniqueId();
    }

    // ---- Complétion ----

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        boolean joueur = command.getName().equalsIgnoreCase("pandore");
        if (joueur) {
            if (args.length == 1 && sender.hasPermission("shpandore.admin.play")) {
                out.add("play");
            } else if (args.length == 2 && args[0].equalsIgnoreCase("play") && sender.hasPermission("shpandore.admin.play")) {
                noms(out);
            }
            return filtrer(out, args[args.length - 1]);
        }
        List<String> permises = permises(sender);
        if (args.length == 1) {
            out.addAll(permises);
        } else if (permises.contains(args[0].toLowerCase(Locale.ROOT))) {
            if (args.length == 2 && List.of("play", "reset", "payouts").contains(args[0].toLowerCase(Locale.ROOT))) {
                noms(out);
            } else if (args[0].equalsIgnoreCase("screen")) {
                if (args.length == 2) {
                    out.addAll(List.of("on", "off"));
                } else if (args.length == 3) {
                    noms(out);
                }
            } else if (args.length == 3 && args[0].equalsIgnoreCase("resend")) {
                out.add(plugin.textes().texte("commande.mot-confirmer"));
            }
        }
        return filtrer(out, args[args.length - 1]);
    }

    private static void noms(List<String> out) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            out.add(p.getName());
        }
    }

    private static List<String> filtrer(List<String> l, String debut) {
        String d = debut.toLowerCase(Locale.ROOT);
        l.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(d));
        return l;
    }
}
