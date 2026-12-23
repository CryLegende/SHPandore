package org.Cry_Legende.sHPandore;

import org.bukkit.configuration.ConfigurationSection;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Quand la boîte se rouvre après une partie commencée : chaque jour à la même heure pour tout le monde (minuit), ou un
 * nombre d'heures après le premier choix du joueur. Le plugin ne garde que l'heure du premier choix : changer de règle
 * s'applique tout de suite aux joueurs qui attendent.
 */
record Reouverture(boolean chaqueJour, LocalTime heure, ZoneId fuseau, long delaiMs) {

    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H:mm");

    /** Lit la section « jeu » de config.yml. */
    static Reouverture lire(ConfigurationSection jeu) {
        String regle = String.valueOf(jeu.getString("reouverture")).trim().toLowerCase(Locale.ROOT);
        if (!regle.equals("heure") && !regle.equals("delai")) {
            throw new IllegalArgumentException("jeu.reouverture : heure ou delai (" + regle + ")");
        }
        ZoneId fuseau;
        try {
            fuseau = ZoneId.of(String.valueOf(jeu.getString("fuseau")).trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("jeu.fuseau : fuseau inconnu " + jeu.getString("fuseau"));
        }
        return new Reouverture(regle.equals("heure"), lireHeure(jeu.get("heure-de-reouverture")), fuseau,
                (long) (Math.max(0, jeu.getDouble("delai-heures")) * 3_600_000L));
    }

    /** « 6:30 » entre guillemets, ou sans : YAML en fait alors un nombre de minutes. */
    static LocalTime lireHeure(Object valeur) {
        try {
            if (valeur instanceof Number minutes) {
                return LocalTime.of(minutes.intValue() / 60, minutes.intValue() % 60);
            }
            return LocalTime.parse(String.valueOf(valeur).trim(), HEURE);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("jeu.heure-de-reouverture : une heure comme \"00:00\" (" + valeur + ")");
        }
    }

    /** Le moment où un joueur qui a commencé sa partie à {@code debut} peut rejouer. */
    long apres(long debut) {
        if (!chaqueJour) {
            return debut + delaiMs;
        }
        LocalDate jour = Instant.ofEpochMilli(debut).atZone(fuseau).toLocalDate();
        long ceJour = leJour(jour);
        return ceJour > debut ? ceJour : leJour(jour.plusDays(1));
    }

    /** Les parties commencées à ce moment ou avant ne retiennent plus personne à {@code maintenant}. */
    long finies(long maintenant) {
        if (!chaqueJour) {
            return maintenant - delaiMs;
        }
        LocalDate jour = Instant.ofEpochMilli(maintenant).atZone(fuseau).toLocalDate();
        long ceJour = leJour(jour);
        return (ceJour <= maintenant ? ceJour : leJour(jour.minusDays(1))) - 1;
    }

    private long leJour(LocalDate jour) {
        return ZonedDateTime.of(jour, heure, fuseau).toInstant().toEpochMilli();
    }

    /** L'heure de ce moment, écrite pour un joueur : « minuit », « 6 h », « 18 h 30 ». */
    String texte(long moment) {
        LocalTime t = Instant.ofEpochMilli(moment).atZone(fuseau).toLocalTime();
        if (t.getHour() == 0 && t.getMinute() == 0) {
            return "minuit";
        }
        return t.getHour() + " h" + (t.getMinute() == 0 ? "" : String.format(" %02d", t.getMinute()));
    }
}
