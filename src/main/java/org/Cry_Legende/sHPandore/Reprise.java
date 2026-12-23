package org.Cry_Legende.sHPandore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Première mise en route sur un serveur qui avait déjà des parties : les délais et les récompenses en attente écrits dans
 * deux fichiers JSON sont repris une seule fois dans la base (repère « reprise » de la table meta), puis les fichiers sont
 * renommés « .importe ».
 * <ul>
 *     <li>délais : {@code [{"playerName": "Nom", "uuid": "…", "time": 1797714119709}]}, « time » est le début du délai
 *     en millisecondes ; « uuid » est facultatif ;</li>
 *     <li>gains : {@code [{"name": "Nom", "uuid": "…", "rewards": ["give %player% redstone 8"]}]}.</li>
 * </ul>
 * Un joueur sans identifiant est cherché dans les noms connus du serveur ; s'il n'y est pas, sa reprise attend sa
 * prochaine connexion (par son nom).
 */
final class Reprise {

    static final String CLE = "reprise";

    private Reprise() {
    }

    /** Rend le résumé de ce qui a été repris, ou null quand il n'y avait rien à faire. */
    static String faire(SHPandore plugin) throws Exception {
        Base base = plugin.base();
        if (base.meta(CLE) != null) {
            return null;
        }
        Reglages r = plugin.reglages();
        File fd = fichier(plugin, r.fichierDelais);
        File fg = fichier(plugin, r.fichierGains);
        if (!existe(fd) && !existe(fg)) {
            return null;
        }
        long maintenant = System.currentTimeMillis();
        int delais = 0;
        int differes = 0;
        int ignores = 0;
        if (existe(fd)) {
            for (JsonElement el : tableau(fd)) {
                JsonObject o = el.getAsJsonObject();
                String nom = texte(o, "playerName", texte(o, "name", ""));
                long debut = o.has("time") ? o.get("time").getAsLong() : 0;
                if (nom.isEmpty() || debut <= 0 || r.reouverture.apres(debut) <= maintenant) {
                    ignores++;
                    continue;
                }
                UUID id = identifiant(o, nom);
                if (id != null) {
                    base.ecrireDelai(id, debut);
                    plugin.delaiRepris(id, debut);
                    delais++;
                } else {
                    base.ecrireAncien(nom.toLowerCase(Locale.ROOT), debut);
                    plugin.ancien(nom);
                    differes++;
                }
            }
        }
        int gains = 0;
        if (existe(fg)) {
            if (base.nombreGains("reprise") == 0) {
                for (JsonElement el : tableau(fg)) {
                    JsonObject o = el.getAsJsonObject();
                    String nom = texte(o, "name", texte(o, "playerName", ""));
                    if (nom.isEmpty() || !o.has("rewards")) {
                        continue;
                    }
                    List<String> commandes = new ArrayList<>();
                    for (JsonElement c : o.getAsJsonArray("rewards")) {
                        commandes.add(c.getAsString().replace("%player%", "{joueur}"));
                    }
                    if (commandes.isEmpty()) {
                        continue;
                    }
                    Pot.Contenu contenu = new Pot.Contenu();
                    Pot.Lot lot = new Pot.Lot();
                    lot.id = "reprise";
                    lot.quantite = 1;
                    lot.commandes = commandes;
                    contenu.lots.add(lot);
                    UUID id = identifiant(o, nom);
                    base.ajouterGain(id, nom, "reprise", 0, Pot.ecrire(contenu), Base.ATTENTE);
                    plugin.aRecevoirNom(id, nom);
                    gains++;
                }
            }
        }
        base.meta(CLE, String.valueOf(maintenant));
        renommer(fd);
        renommer(fg);
        return delais + " délai(s) repris, " + differes + " reconnu(s) à leur connexion, " + ignores + " déjà finis, "
                + gains + " remise(s) en attente";
    }

    private static UUID identifiant(JsonObject o, String nom) {
        String u = texte(o, "uuid", "");
        if (!u.isEmpty()) {
            try {
                return UUID.fromString(u);
            } catch (IllegalArgumentException ignored) {
                // le nom sert
            }
        }
        OfflinePlayer connu = Bukkit.getOfflinePlayerIfCached(nom);
        return connu == null ? null : connu.getUniqueId();
    }

    private static String texte(JsonObject o, String cle, String defaut) {
        return o.has(cle) && !o.get(cle).isJsonNull() ? o.get(cle).getAsString() : defaut;
    }

    private static JsonArray tableau(File f) throws IOException {
        String json = Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
        if (json.isEmpty() || json.equals("{}")) {
            return new JsonArray();
        }
        JsonElement el = JsonParser.parseString(json);
        return el.isJsonArray() ? el.getAsJsonArray() : new JsonArray();
    }

    private static File fichier(SHPandore plugin, String chemin) {
        return chemin == null || chemin.isBlank() ? null : new File(plugin.getDataFolder(), chemin);
    }

    private static boolean existe(File f) {
        return f != null && f.isFile();
    }

    private static void renommer(File f) {
        if (existe(f)) {
            File cible = new File(f.getParentFile(), f.getName() + ".importe");
            if (!f.renameTo(cible)) {
                f.delete();
            }
        }
    }
}
