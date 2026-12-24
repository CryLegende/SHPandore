package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class SHPandore extends JavaPlugin {

    /** Une écriture dans la base qui ne rend rien. */
    @FunctionalInterface
    interface Ecriture {
        void faire() throws Exception;
    }

    private volatile Reglages reglages;
    private volatile Textes textes;
    private volatile boolean pret;
    private Thread filPrincipal;
    private Base base;
    private ExecutorService fil;
    private Menus menus;
    private Parties parties;
    private Remises remises;
    private Paiement paiement;
    private LienPapi papi;

    /** Premier choix de la dernière partie de chaque joueur (millisecondes) : lu dans la mémoire, jamais dans la base. */
    private final Map<UUID, Long> delais = new ConcurrentHashMap<>();
    /** Les joueurs qui ont des récompenses ou une partie interrompue à régler à leur connexion. */
    private final Set<UUID> aRecevoir = ConcurrentHashMap.newKeySet();
    /** Les mêmes, connus seulement par leur nom (reprise), en minuscules. */
    private final Set<String> aRecevoirNoms = ConcurrentHashMap.newKeySet();
    /** Les délais repris dont le joueur n'a pas encore été reconnu, en minuscules. */
    private final Set<String> anciens = ConcurrentHashMap.newKeySet();
    private final Map<UUID, BukkitTask> rappels = new ConcurrentHashMap<>();
    /** Le plus haut palier que chaque joueur a emporté. */
    private final Map<UUID, Integer> records = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        filPrincipal = Thread.currentThread();
        // un chargement à chaud n'enregistre pas les permissions de plugin.yml : on déclare celles qui manquent
        for (Permission p : getPluginMeta().getPermissions()) {
            if (getServer().getPluginManager().getPermission(p.getName()) == null) {
                getServer().getPluginManager().addPermission(p);
            }
        }
        String erreur = lireFichiers();
        if (erreur != null) {
            getLogger().severe("Fichiers invalides, plugin arrêté : " + erreur);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        fil = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "SHPandore-base");
            t.setDaemon(true);
            return t;
        });
        try {
            YamlConfiguration config = FichierConfig.charger(this, "config.yml", "recompenses", "chances-de-gagner", "reprises", "monnaies");
            base = new Base(config.getConfigurationSection("base-de-donnees"));
            base.creerTables();
            delais.putAll(base.chargerDelais(reglages.reouverture.finies(System.currentTimeMillis())));
            for (Base.Attente a : base.chargerAttentes()) {
                aRecevoirNom(a.joueur(), a.nom());
            }
            aRecevoir.addAll(base.chargerParties());
            records.putAll(base.chargerRecords());
            for (String nom : base.chargerAnciens()) {
                anciens.add(nom);
            }
            String resume = Reprise.faire(this);
            if (resume != null) {
                getLogger().info("Reprise faite : " + resume + ".");
            }
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Base de données ou reprise en erreur, plugin arrêté", e);
            if (base != null) {
                base.fermer();
                base = null;
            }
            fil.shutdownNow();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        menus = new Menus(this);
        parties = new Parties(this);
        remises = new Remises(this);
        paiement = new Paiement(this);
        getServer().getPluginManager().registerEvents(new Ecouteurs(this), this);
        Commandes commandes = new Commandes(this);
        for (String nom : List.of("pandore", "shpandore")) {
            PluginCommand c = getCommand(nom);
            c.setExecutor(commandes);
            c.setTabCompleter(commandes);
        }
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            papi = new LienPapi(this);
            papi.register();
        }
        pret = true;
        Bukkit.getScheduler().runTaskTimer(this, remises::effacerRestes, 600L, 600L);
        // les joueurs déjà en ligne (chargement à chaud)
        for (Player p : Bukkit.getOnlinePlayers()) {
            aLaConnexion(p);
        }
        getLogger().info(reglages.recompenses.size() + " récompenses, " + reglages.paliers + " paliers, " + delais.size()
                + " délai(s) en cours, " + (aRecevoir.size() + aRecevoirNoms.size()) + " joueur(s) avec des récompenses à recevoir.");
    }

    @Override
    public void onDisable() {
        pret = false;
        if (papi != null) {
            try {
                papi.unregister();
            } catch (RuntimeException ignored) {
                // PlaceholderAPI déjà arrêté
            }
        }
        for (BukkitTask t : rappels.values()) {
            t.cancel();
        }
        rappels.clear();
        if (parties != null) {
            // Les parties en cours, puis les remises dont les commandes ne sont pas parties : chaque joueur retrouve sa
            // cagnotte à sa connexion. Tout passe par le fil de la base, dans l'ordre et en dix secondes au plus.
            parties.toutesFinies();
            remises.arreter();
            fil.shutdown();
            try {
                if (!fil.awaitTermination(10, TimeUnit.SECONDS)) {
                    getLogger().severe("La base ne répond pas : les parties qu'elle garde en cours seront réglées à la connexion des joueurs.");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menus.Ecran) {
                    p.closeInventory();
                }
            }
        } else if (fil != null) {
            fil.shutdownNow();
        }
        if (base != null) {
            base.fermer();
        }
    }

    // ---- Fichiers ----

    /** Lit config.yml et messages.yml ; rien ne change si l'un est invalide. Rend l'erreur ou null. */
    private String lireFichiers() {
        try {
            Reglages r = new Reglages(FichierConfig.charger(this, "config.yml", "recompenses", "chances-de-gagner", "reprises",
                    "monnaies"), getLogger());
            Textes t = new Textes(FichierConfig.charger(this, "messages.yml"));
            this.reglages = r;
            this.textes = t;
            return null;
        } catch (Exception e) {
            return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }
    }

    /** /shpandore reload : rend l'erreur ou null. */
    String recharger() {
        return lireFichiers();
    }

    // ---- Fil de la base ----

    <T> CompletableFuture<T> enBase(Callable<T> travail) {
        CompletableFuture<T> futur = new CompletableFuture<>();
        try {
            fil.execute(() -> {
                try {
                    futur.complete(travail.call());
                } catch (Throwable e) {
                    futur.completeExceptionally(e);
                }
            });
        } catch (RuntimeException e) {
            futur.completeExceptionally(e);
        }
        return futur;
    }

    /** Une écriture dans la base, dans l'ordre des autres ; une erreur est écrite dans la console. */
    void ecrire(Ecriture travail) {
        enBase(() -> {
            travail.faire();
            return null;
        }).whenComplete((v, e) -> {
            if (e != null) {
                getLogger().log(Level.SEVERE, "Écriture dans la base en erreur", e);
            }
        });
    }

    void surFilPrincipal(Runnable r) {
        if (Thread.currentThread() == filPrincipal) {
            r.run();
        } else if (isEnabled()) {
            Bukkit.getScheduler().runTask(this, r);
        }
    }

    // ---- Délais ----

    boolean peutJouer(UUID joueur) {
        return restantSecondes(joueur) == 0;
    }

    long restantSecondes(UUID joueur) {
        Long debut = delais.get(joueur);
        return debut == null ? 0
                : Math.max(0, (reglages.reouverture.apres(debut) - System.currentTimeMillis() + 999) / 1000);
    }

    /** L'heure où la boîte se rouvre pour ce joueur (« minuit ») ; vide s'il n'attend pas et que chacun a la sienne. */
    String heureDeReouverture(UUID joueur) {
        Reouverture r = reglages.reouverture;
        Long debut = peutJouer(joueur) ? null : delais.get(joueur);
        if (debut == null && !r.chaqueJour()) {
            return "";
        }
        return r.texte(r.apres(debut == null ? System.currentTimeMillis() : debut));
    }

    void commencerDelai(UUID joueur, long debut) {
        delais.put(joueur, debut);
        ecrire(() -> base.ecrireDelai(joueur, debut));
    }

    void reinitialiserDelai(UUID joueur) {
        delais.remove(joueur);
        ecrire(() -> base.supprimerDelai(joueur));
    }

    /** Un délai repris de l'ancien fichier. */
    void delaiRepris(UUID joueur, long debut) {
        delais.put(joueur, debut);
    }

    void ancien(String nom) {
        anciens.add(nom.toLowerCase(Locale.ROOT));
    }

    // ---- Records ----

    /** Le plus haut palier emporté par ce joueur, 0 s'il n'en a pas. */
    int record(UUID joueur) {
        return records.getOrDefault(joueur, 0);
    }

    /** Le joueur repart avec les gains de ce palier : rend son record d'avant. */
    int emporter(UUID joueur, int palier) {
        Integer avant = records.get(joueur);
        records.merge(joueur, palier, Math::max);
        return avant == null ? 0 : avant;
    }

    // ---- Récompenses à recevoir ----

    void aRecevoir(UUID joueur) {
        aRecevoir.add(joueur);
    }

    void aRecevoirNom(UUID joueur, String nom) {
        if (joueur != null) {
            aRecevoir.add(joueur);
        } else {
            aRecevoirNoms.add(nom.toLowerCase(Locale.ROOT));
        }
    }

    void dejaRecu(UUID joueur, String nom) {
        aRecevoir.remove(joueur);
        aRecevoirNoms.remove(nom.toLowerCase(Locale.ROOT));
    }

    // ---- Connexion ----

    void aLaConnexion(Player p) {
        if (!pret) {
            return;
        }
        UUID id = p.getUniqueId();
        String nom = p.getName();
        String minuscules = nom.toLowerCase(Locale.ROOT);
        if (anciens.remove(minuscules)) {
            enBase(() -> base.consommerAncien(minuscules)).whenComplete((debut, e) -> {
                if (e == null && debut > 0 && reglages.reouverture.apres(debut) > System.currentTimeMillis()) {
                    commencerDelai(id, debut);
                }
            });
        }
        if (aRecevoir.contains(id) || aRecevoirNoms.contains(minuscules)) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                Player en = Bukkit.getPlayer(id);
                if (en != null) {
                    remises.recuperer(en);
                }
            }, 60L);
        }
        int secondes = reglages.rappelSecondes;
        if (secondes > 0 && peutJouer(id)) {
            BukkitTask ancienne = rappels.put(id, Bukkit.getScheduler().runTaskLater(this, () -> {
                rappels.remove(id);
                Player en = Bukkit.getPlayer(id);
                if (en != null && peutJouer(id) && parties.session(id) == null) {
                    textes.envoyer(en, "rappel");
                }
            }, secondes * 20L));
            if (ancienne != null) {
                ancienne.cancel();
            }
        }
    }

    void alaDeconnexion(Player p) {
        BukkitTask t = rappels.remove(p.getUniqueId());
        if (t != null) {
            t.cancel();
        }
        if (parties != null) {
            parties.parti(p.getUniqueId());
            paiement.annuler(p.getUniqueId());
        }
    }

    // ---- Journal ----

    void journal(String fichier, String message) {
        Journal.ecrire(this, fichier, message);
    }

    // ---- Accès ----

    boolean pret() {
        return pret;
    }

    Reglages reglages() {
        return reglages;
    }

    Textes textes() {
        return textes;
    }

    Base base() {
        return base;
    }

    Menus menus() {
        return menus;
    }

    Parties parties() {
        return parties;
    }

    Remises remises() {
        return remises;
    }

    Paiement paiement() {
        return paiement;
    }
}
