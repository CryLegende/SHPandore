package org.Cry_Legende.sHPandore;

import org.bukkit.Material;

import java.util.List;

/**
 * Une récompense de la boîte : ce qu'elle montre dans le menu, les commandes console qui la donnent, et pour chaque
 * palier sa quantité et son poids de tirage (0 : elle ne sort pas à ce palier).
 */
final class Recompense {

    final String id;
    final String nom;
    final Material icone;
    final List<String> description;
    final List<String> commandes;
    final String ligne;
    private final int[] quantites;
    private final int[] poids;

    Recompense(String id, String nom, Material icone, List<String> description, List<String> commandes, String ligne,
               int[] quantites, int[] poids) {
        this.id = id;
        this.nom = nom;
        this.icone = icone;
        this.description = description;
        this.commandes = commandes;
        this.ligne = ligne;
        this.quantites = quantites;
        this.poids = poids;
    }

    int quantite(int palier) {
        return palier >= 1 && palier < quantites.length ? quantites[palier] : 0;
    }

    int poids(int palier) {
        return palier >= 1 && palier < poids.length ? poids[palier] : 0;
    }

    boolean sortAu(int palier) {
        return quantite(palier) > 0 && poids(palier) > 0;
    }
}
