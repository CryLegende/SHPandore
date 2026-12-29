package org.Cry_Legende.sHPandore;

import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Ce qui montre une partie en plein écran. Le jeu, lui, reste dans {@link Parties} : le tirage, la cagnotte et la base ne dépendent pas de la façon
 * dont la partie s'affiche. Une partie sans spectacle se joue dans le menu à cases.
 */
interface Spectacle {

    /**
     * Un lot, tel qu'il se montre.
     *
     * @param id     le même pour tout ce qui se compte ensemble dans la cagnotte
     * @param nombre ce qui s'écrit à côté : « x2 », ou un total comme « 3 500 »
     * @param court  son nom sans quantité ni « (s) », pour le bilan : « &bClé Rare », « &eSHCoins »
     * @param sombre son image est presque noire : il lui faut un fond clair
     */
    record Lot(String id, ItemStack objet, String nom, String nombre, String court, int couleur, boolean sombre) {

        /** Le code de sa couleur : « &b ». */
        String teinte() {
            return court.startsWith("&") && court.length() > 1 ? court.substring(0, court.charAt(1) == '#' ? 8 : 2) : "&f";
        }
    }

    /**
     * Ce que montre un palier : son numéro sur le total, combien de ses coffres sont piégés (0 : aucun), dans combien de paliers vient le prochain sans
     * piège (0 : jamais), le record du joueur et sa cagnotte.
     */
    record Palier(int numero, int total, int pieges, int avantSansPiege, int record, List<Lot> cagnotte) {

        boolean sansPiege() {
            return pieges == 0;
        }
    }

    /**
     * Le coffre choisi est ouvert.
     *
     * @param coffres ce que contient chacun des quatre ; null : un coffre piégé
     * @param rarete  0 (courant) à 3 (rare), d'après la vraie chance du lot gagné
     * @param dernier le dernier palier est gagné : la partie est finie
     */
    record Resultat(int choisi, boolean gagne, Lot[] coffres, int rarete, boolean dernier, List<Lot> cagnotte, String rouvre) {
    }

    /** Un nouveau palier : quatre coffres fermés. */
    void palier(Palier p);

    void resultat(Resultat r);

    /** Le joueur repart avec sa cagnotte. */
    void gains(int palier, boolean record);

    /** L'écran est rendu au joueur, sans attendre. */
    void fermer();
}
