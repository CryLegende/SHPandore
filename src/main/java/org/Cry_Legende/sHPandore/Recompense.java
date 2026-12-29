package org.Cry_Legende.sHPandore;

import org.Cry_Legende.socle.Icones;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Une récompense de la boîte : ce qu'elle montre dans le menu, les commandes console qui la donnent, et pour chaque
 * palier sa quantité et son poids de tirage (0 : elle ne sort pas à ce palier).
 */
final class Recompense {

    final String id;
    /** Rang dans config.yml : la gagnotte et les lignes de remise suivent cet ordre. */
    final int ordre;
    final String nom;
    final Material icone;
    /** L'icône telle qu'elle est écrite : un objet du jeu, ou une tête par l'empreinte de son image. */
    final String image;
    final List<String> description;
    final List<String> commandes;
    final String ligne;
    /** Dans la cagnotte du plein écran, les récompenses d'un même ensemble ne font qu'un lot, avec le total de leurs valeurs ; vide : elle se compte seule. */
    final String ensemble;
    final long valeur;
    /** La mise en scène de son gain, de 0 à 3 ; -1 : d'après sa chance de sortir. */
    final int fete;
    /** Son image est presque noire : le plein écran pose un carreau clair derrière elle. */
    final boolean sombre;
    private final int[] quantites;
    private final int[] poids;

    Recompense(String id, int ordre, String nom, Material icone, String image, List<String> description, List<String> commandes, String ligne,
               int[] quantites, int[] poids) {
        this(id, ordre, nom, icone, image, description, commandes, ligne, "", 1, -1, false, quantites, poids);
    }

    Recompense(String id, int ordre, String nom, Material icone, String image, List<String> description, List<String> commandes, String ligne,
               String ensemble, long valeur, int fete, boolean sombre, int[] quantites, int[] poids) {
        this.fete = fete;
        this.sombre = sombre;
        this.ensemble = ensemble;
        this.valeur = valeur;
        this.id = id;
        this.ordre = ordre;
        this.nom = nom;
        this.icone = icone;
        this.image = image;
        this.description = description;
        this.commandes = commandes;
        this.ligne = ligne;
        this.quantites = quantites;
        this.poids = poids;
    }

    /** L'objet de l'icône, neuf à chaque appel. */
    ItemStack objet() {
        return Icones.tete(image) ? Icones.objet(image, icone) : ItemStack.of(icone);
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
