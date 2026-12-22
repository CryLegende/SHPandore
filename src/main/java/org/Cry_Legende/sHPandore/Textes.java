package org.Cry_Legende.sHPandore;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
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

    static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&').hexCharacter('#').hexColors().build();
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

    /** Vrai quand « cle » existe dans le fichier. */
    boolean existe(String cle) {
        return fichier.contains(cle);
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
        Component c = LEGACY.deserialize(degrades(texte));
        return c.replaceText(TextReplacementConfig.builder().match(COMMANDE).replacement((r, b) -> {
            String commande = r.group(1);
            return b.content(commande).clickEvent(ClickEvent.runCommand(commande));
        }).build());
    }

    /** Un texte d'objet (nom, ligne de description) : couleurs, jamais en italique. */
    static Component objet(String texte) {
        return LEGACY.deserialize(degrades(texte)).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static List<Component> objets(List<String> lignes) {
        List<Component> out = new ArrayList<>(lignes.size());
        for (String l : lignes) {
            out.add(objet(l));
        }
        return out;
    }
}
