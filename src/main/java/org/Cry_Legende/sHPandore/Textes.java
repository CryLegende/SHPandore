package org.Cry_Legende.sHPandore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import org.Cry_Legende.socle.Couleurs;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Textes de messages.yml. Le fichier du jar sert de valeurs par défaut : une clé absente du fichier du serveur garde le
 * texte du jar, une valeur vide posée exprès reste muette. Codes &amp; et &amp;#rrggbb, [/commande] cliquable.
 */
final class Textes {

    private static final Pattern COMMANDE = Pattern.compile("\\[(/[^\\[\\]]+)]");
    /** {@code <degrade #rrggbb #rrggbb>texte</degrade>} : un dégradé lettre par lettre, comme les menus DeluxeMenus. */
    private static final Pattern DEGRADE = Pattern.compile("<degrade #([0-9a-fA-F]{6}) #([0-9a-fA-F]{6})>(.*?)</degrade>");

    private final YamlConfiguration fichier;

    Textes(YamlConfiguration fichier) {
        this.fichier = fichier;
    }

    /** Le texte de « cle » avec ses remplacements {nom}, vide si absent. */
    String texte(String cle, String... remplacements) {
        String texte = fichier.getString(cle);
        return texte == null ? "" : remplacer(texte, remplacements);
    }

    /** Les lignes de « cle » (une liste YAML), remplacements faits ; vide si absente. */
    List<String> liste(String cle, String... remplacements) {
        List<String> out = new ArrayList<>();
        for (String l : fichier.getStringList(cle)) {
            out.add(remplacer(l, remplacements));
        }
        return out;
    }

    static String remplacer(String texte, String... remplacements) {
        String t = texte;
        for (int i = 0; i + 1 < remplacements.length; i += 2) {
            t = t.replace("{" + remplacements[i] + "}", remplacements[i + 1]);
        }
        return t;
    }

    /** Envoie « cle » dans le chat ; un message vide n'est pas envoyé. */
    void envoyer(CommandSender a, String cle, String... remplacements) {
        String texte = texte(cle, remplacements);
        if (!texte.isEmpty()) {
            a.sendMessage(chat(texte));
        }
    }

    /** Remplace chaque dégradé par une couleur &#rrggbb devant chaque lettre. */
    static String degrades(String texte) {
        if (texte.indexOf("<degrade") < 0) {
            return texte;
        }
        java.util.regex.Matcher m = DEGRADE.matcher(texte);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            int de = Integer.parseInt(m.group(1), 16);
            int a = Integer.parseInt(m.group(2), 16);
            String contenu = m.group(3);
            int n = contenu.codePointCount(0, contenu.length());
            StringBuilder out = new StringBuilder();
            int i = 0;
            for (int k = 0; k < contenu.length(); ) {
                int cp = contenu.codePointAt(k);
                double f = n <= 1 ? 0 : (double) i / (n - 1);
                int r = (int) Math.round(((de >> 16) & 0xFF) + f * (((a >> 16) & 0xFF) - ((de >> 16) & 0xFF)));
                int g = (int) Math.round(((de >> 8) & 0xFF) + f * (((a >> 8) & 0xFF) - ((de >> 8) & 0xFF)));
                int b = (int) Math.round((de & 0xFF) + f * ((a & 0xFF) - (de & 0xFF)));
                out.append(String.format("&#%02X%02X%02X", r, g, b)).appendCodePoint(cp);
                k += Character.charCount(cp);
                i++;
            }
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(out.toString()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Un message de chat : couleurs, et chaque [/commande] devient la commande cliquable (sans les crochets). */
    static Component chat(String texte) {
        Component c = Couleurs.composant(degrades(texte));
        return c.replaceText(TextReplacementConfig.builder().match(COMMANDE).replacement((r, b) -> {
            String commande = r.group(1);
            return b.content(commande).clickEvent(ClickEvent.runCommand(commande));
        }).build());
    }

    /** Un texte d'objet (nom, ligne de description) : couleurs, jamais en italique. */
    static Component objet(String texte) {
        return Couleurs.droit(degrades(texte));
    }

    /** Un nom de lot sans sa quantité ni ses « (s) » : « &eClé&8(&es&8) &eOrdinaire &8| &6x2 » devient « &eClé Ordinaire ». */
    static String court(String nom) {
        String s = nom.replaceAll("\\s*(&[0-9a-fk-or])*\\|.*$", "").replaceAll("(&[0-9a-f])?\\((&[0-9a-f])?s(&[0-9a-f])?\\)", "").trim();
        String tete = s.matches("&[0-9a-f].*") ? s.substring(0, 2) : "&f";
        return tete + s.replaceAll("&[0-9a-fk-or]", "").replaceAll("\\s+", " ").trim();
    }

    /** Le même nom, lisible sur un fond sombre : une première couleur presque noire est éclaircie. Ses « (s) » et sa barre restent discrets. */
    static String clair(String nom) {
        int i = nom.length() > 1 && nom.charAt(0) == '&' ? "08145".indexOf(nom.charAt(1)) : -1;
        return i < 0 ? nom : "&" + "779cd".charAt(i) + nom.substring(2);
    }

    /** La première couleur d'un texte, pour éclairer ce qu'il nomme ; blanc s'il n'en a pas. Un gris sombre est éclairci : il ne se verrait pas la nuit. */
    static int couleur(String texte) {
        TextColor c = premiere(Couleurs.composant(degrades(texte)));
        if (c == null) {
            return 0xFFFFFF;
        }
        return c.value() == 0x555555 || c.value() == 0 ? 0xB9B2C8 : c.value();
    }

    private static TextColor premiere(Component c) {
        if (c.color() != null) {
            return c.color();
        }
        for (Component x : c.children()) {
            TextColor t = premiere(x);
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    static List<Component> objets(List<String> lignes) {
        List<Component> out = new ArrayList<>(lignes.size());
        for (String l : lignes) {
            out.add(objet(l));
        }
        return out;
    }
}
