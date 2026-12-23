package org.Cry_Legende.sHPandore;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/** Les placeholders %shpandore_…% : lus dans la mémoire, sûrs depuis n'importe quel fil. */
final class LienPapi extends PlaceholderExpansion {

    private final SHPandore plugin;

    LienPapi(SHPandore plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "shpandore";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Cry_Legende";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer joueur, @NotNull String params) {
        if (joueur == null || !plugin.pret()) {
            return "";
        }
        boolean peut = plugin.peutJouer(joueur.getUniqueId());
        long restant = peut ? 0 : plugin.restantSecondes(joueur.getUniqueId());
        return switch (params.toLowerCase(java.util.Locale.ROOT)) {
            case "statut" -> peut ? plugin.textes().texte("placeholder.disponible")
                    : plugin.textes().texte("placeholder.attente", "temps", Nombres.duree(restant));
            case "disponible" -> peut ? "oui" : "non";
            case "restant" -> peut ? "" : Nombres.duree(restant);
            case "restant_secondes" -> Long.toString(restant);
            case "heure" -> plugin.heureDeReouverture(joueur.getUniqueId());
            case "record" -> Integer.toString(plugin.record(joueur.getUniqueId()));
            default -> null;
        };
    }
}
