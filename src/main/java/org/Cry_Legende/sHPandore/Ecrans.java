package org.Cry_Legende.sHPandore;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import org.Cry_Legende.socle.ecran.Modele;
import org.Cry_Legende.socle.ecran.Scenes;
import org.Cry_Legende.socle.ecran.Vue;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Les parties en plein écran. Demande packetevents : ne pas charger cette classe sans lui. */
final class Ecrans {

    /** Avant la 1.21.9, le jeu ne sait pas écrire une de ses textures (le portail, la poussière) ; Bedrock non plus. Ces joueurs gardent le menu à cases. */
    private static final ClientVersion MINIMUM = ClientVersion.V_1_21_9;

    private final SHPandore plugin;
    private final Scenes scenes;
    private final ScenePandore.Modeles modeles;
    /** Ceux qui ont déjà joué en plein écran depuis le démarrage : leur jeu a les images. */
    private final Set<UUID> connus = ConcurrentHashMap.newKeySet();

    Ecrans(SHPandore plugin) throws IOException {
        this.plugin = plugin;
        modeles = new ScenePandore.Modeles(modele("coffre"), modele("socle"), modele("vasque"), modele("mal"), modele("sceau"));
        scenes = new Scenes(plugin, MINIMUM);
    }

    private Modele modele(String nom) throws IOException {
        return Modele.lire(plugin.getResource("scene/" + nom + ".json"));
    }

    void arreter() {
        scenes.arreter();
    }

    /** Une scène, d'ici ou d'un autre plugin, a déjà son écran. */
    static boolean occupe(Player p) {
        return Vue.prise(p);
    }

    /** Montre cette partie. Faux : son jeu ne sait pas le faire, ou une autre scène a déjà son écran. */
    boolean montrer(Player p, Session s, Spectacle.Palier depart) {
        Parties parties = plugin.parties();
        ScenePandore.Jeu jeu = new ScenePandore.Jeu(i -> surSonFil(p, j -> parties.choisir(j, s, i)), () -> surSonFil(p, j -> parties.continuer(j, s)),
                () -> surSonFil(p, j -> parties.partir(j, s)), () -> surSonFil(p, j -> parties.perduVue(j, s)), () -> s.dansLeMenu = true);
        ScenePandore scene = new ScenePandore(s.reglages.pleinEcran, plugin.textes(), modeles, jeu, depart, !connus.contains(p.getUniqueId()));
        if (p.getOpenInventory().getType() != InventoryType.CRAFTING) {
            p.closeInventory();
        }
        p.closeDialog();
        s.spectacle = scene;
        if (scenes.lancer(p, scene, () -> parties.ecranRendu(p, s, scene))) {
            connus.add(p.getUniqueId());
            return true;
        }
        s.spectacle = null;
        return false;
    }

    private void surSonFil(Player p, Consumer<Player> suite) {
        if (plugin.isEnabled()) {
            p.getScheduler().run(plugin, t -> suite.accept(p), null);
        }
    }
}
