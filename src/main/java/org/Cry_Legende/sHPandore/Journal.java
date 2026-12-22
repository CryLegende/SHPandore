package org.Cry_Legende.sHPandore;

import org.Cry_Legende.sHLogs.api.SHLogsAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/** Le journal des achats : SHLogs, ou la console sur un serveur sans SHLogs. */
final class Journal {

    private Journal() {
    }

    static void ecrire(JavaPlugin plugin, String fichier, String message) {
        if (Bukkit.getPluginManager().isPluginEnabled("SHLogs")) {
            try {
                if (AvecSHLogs.log(plugin, fichier, message)) {
                    return;
                }
            } catch (LinkageError ignored) {
                // SHLogs d'une autre version : console
            }
        }
        plugin.getLogger().info(message);
    }

    /** Seule classe qui touche à SHLogs : chargée seulement quand SHLogs est là. */
    private static final class AvecSHLogs {
        static boolean log(JavaPlugin plugin, String fichier, String message) {
            return SHLogsAPI.log(plugin, fichier, message);
        }
    }
}
