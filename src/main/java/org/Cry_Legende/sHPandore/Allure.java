package org.Cry_Legende.sHPandore;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.joml.Quaternionf;

/** Comment un mouvement avance, de 0 à 1, et des couleurs entre deux. */
final class Allure {

    private Allure() {
    }

    static double borne(double u) {
        return Math.clamp(u, 0, 1);
    }

    /** Part et arrive en douceur. */
    static double douce(double u) {
        double c = borne(u);
        return c * c * (3 - 2 * c);
    }

    /** Part vite, arrive doucement. */
    static double vive(double u) {
        return 1 - Math.pow(1 - borne(u), 3);
    }

    /** Part doucement et accélère : une chute. */
    static double lourde(double u) {
        return Math.pow(borne(u), 2);
    }

    /** Dépasse un peu l'arrivée avant de s'y poser. */
    static double elan(double u) {
        double v = borne(u) - 1, c = 1.7;
        return 1 + (c + 1) * v * v * v + c * v * v;
    }

    /**
     * Un objet vu comme dans l'inventaire, tourné de tant de degrés. Un bloc ou une tête y est penché vers le joueur : il tourne sur son propre axe, sinon il
     * se couche. Une image plate tourne comme une carte.
     */
    static Quaternionf tour(ItemStack i, double degres) {
        Material m = i.getType();
        float a = (float) Math.toRadians(degres + (visage(i) ? DE_FACE : 0));
        boolean cube = m == Material.SPAWNER || m.isBlock() && (m.isOccluding() || m.name().endsWith("_HEAD") || m.name().endsWith("_SKULL"));
        Quaternionf q = cube ? new Quaternionf().rotationAxis(a, 0, 0.8660f, 0.5f) : new Quaternionf().rotationY(a);
        // l'inventaire la montre aussi de haut : un visage se relève
        return visage(i) ? new Quaternionf().rotationX((float) Math.toRadians(-20)).mul(q) : q;
    }

    /** L'inventaire montre une tête de trois quarts : de combien la tourner pour qu'elle regarde le joueur. */
    private static final double DE_FACE = -45;

    /** Une tête de créature : c'est à son visage qu'on la reconnaît. Une tête de joueur, elle, habille le plus souvent un cube. */
    static boolean visage(ItemStack i) {
        String m = i.getType().name();
        return i.getType() != Material.PLAYER_HEAD && (m.endsWith("_HEAD") || m.endsWith("_SKULL"));
    }

    /** Le même, dessiné à cet endroit de l'écran : loin du milieu, on verrait un visage de côté ou d'en haut, il se tourne donc vers l'œil du joueur. */
    static Quaternionf tour(ItemStack i, double degres, double x, double y) {
        Quaternionf q = tour(i, degres);
        return visage(i) ? new Quaternionf().rotationY((float) -Math.atan(x)).rotateX((float) Math.atan(y)).mul(q) : q;
    }

    /** De combien un objet se balance : à peine quand il montre son visage. */
    static double balance(ItemStack i, double degres) {
        return visage(i) ? Math.min(12, degres) : degres;
    }

    static double entre(double de, double a, double part) {
        return de + (a - de) * part;
    }

    static int melange(int de, int a, double part) {
        int c = 0xFF;
        for (int d = 16; d >= 0; d -= 8) c = c << 8 | (int) Math.round(entre(de >> d & 0xFF, a >> d & 0xFF, borne(part)));
        return c;
    }

    /** Cette couleur, à cette opacité. Sous un dixième, le jeu ne dessine rien : mieux vaut 0 qu'un trait qui disparaît d'un coup. */
    static int voile(double opacite, int rvb) {
        return (int) Math.round(255 * borne(opacite)) << 24 | rvb & 0xFFFFFF;
    }

    /** Teinte de 0 à 360, saturation et clarté de 0 à 1. */
    static int teinte(double t, double s, double v) {
        return java.awt.Color.HSBtoRGB((float) (t / 360), (float) s, (float) v) & 0xFFFFFF;
    }
}
