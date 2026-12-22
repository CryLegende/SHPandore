package org.Cry_Legende.sHPandore;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class Ecouteurs implements Listener {

    private final SHPandore plugin;

    Ecouteurs(SHPandore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void connexion(PlayerJoinEvent e) {
        plugin.aLaConnexion(e.getPlayer());
    }

    @EventHandler
    public void deconnexion(PlayerQuitEvent e) {
        plugin.alaDeconnexion(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void clic(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menus.Ecran ecran)) {
            return;
        }
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory() || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        if (e.getCurrentItem() == null) {
            return;
        }
        plugin.parties().clic(p, ecran, e.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void glisser(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menus.Ecran) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void fermeture(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menus.Ecran ecran && e.getPlayer() instanceof Player p) {
            plugin.parties().fermeture(p, ecran);
        }
    }
}
