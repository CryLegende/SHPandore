package org.Cry_Legende.sHPandore;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Les tables MariaDB :
 * <ul>
 *     <li>{@code delais} : le premier choix de la dernière partie de chaque joueur ;</li>
 *     <li>{@code parties} : la partie en cours d'un joueur et sa gagnotte, mise à jour à chaque victoire (une partie
 *     interrompue est réglée à la connexion suivante) ;</li>
 *     <li>{@code gains} : chaque remise de récompenses, une ligne par partie, avec son état ({@code ATTENTE} : à remettre
 *     à la connexion, {@code REMIS} : prise en charge, {@code ECHEC} : une commande a été refusée) ;</li>
 *     <li>{@code anciens} : des délais repris dont le joueur n'a pas encore été reconnu (par son nom) ;</li>
 *     <li>{@code meta} : les repères du plugin (reprises faites).</li>
 * </ul>
 */
final class Base {

    static final String ATTENTE = "ATTENTE";
    static final String REMIS = "REMIS";
    static final String ECHEC = "ECHEC";

    private static final Pattern PREFIXE = Pattern.compile("[A-Za-z0-9_]{0,32}");
    private static final String TABLE = " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci";

    record Partie(String etat, int palier, String contenu) {
    }

    record Gain(long id, UUID joueur, String nom, String source, int palier, String contenu, String statut, long cree,
                long remis) {
    }

    /** Un joueur qui a des récompenses à recevoir : son identifiant (absent pour une reprise par nom) et son nom. */
    record Attente(UUID joueur, String nom) {
    }

    private final HikariDataSource source;
    private final String delais;
    private final String parties;
    private final String gains;
    private final String anciens;
    private final String meta;

    Base(ConfigurationSection c) {
        String prefixe = c.getString("prefixe", "shpandore_");
        if (!PREFIXE.matcher(prefixe).matches()) {
            throw new IllegalArgumentException("base-de-donnees.prefixe : lettres, chiffres et _ seulement (" + prefixe + ")");
        }
        this.delais = "`" + prefixe + "delais`";
        this.parties = "`" + prefixe + "parties`";
        this.gains = "`" + prefixe + "gains`";
        this.anciens = "`" + prefixe + "anciens`";
        this.meta = "`" + prefixe + "meta`";
        HikariConfig h = new HikariConfig();
        h.setDriverClassName("org.mariadb.jdbc.Driver");
        h.setJdbcUrl("jdbc:mariadb://" + c.getString("hote", "localhost") + ":" + c.getInt("port", 3306) + "/"
                + c.getString("base", "Opale") + "?useBulkStmts=true&rewriteBatchedStatements=true");
        h.setUsername(c.getString("utilisateur", "Serveur"));
        h.setPassword(c.getString("mot-de-passe", ""));
        h.setMaximumPoolSize(Math.max(1, c.getInt("connexions", 2)));
        h.setMinimumIdle(1);
        h.setConnectionTimeout(5000);
        h.setPoolName("SHPandore");
        this.source = new HikariDataSource(h);
    }

    void creerTables() throws SQLException {
        try (Connection co = source.getConnection(); Statement s = co.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + delais + " ("
                    + "joueur CHAR(36) NOT NULL PRIMARY KEY,"
                    + "debut BIGINT NOT NULL)" + TABLE);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + parties + " ("
                    + "joueur CHAR(36) NOT NULL PRIMARY KEY,"
                    + "etat VARCHAR(10) NOT NULL,"
                    + "palier INT NOT NULL,"
                    + "contenu MEDIUMTEXT NOT NULL,"
                    + "maj BIGINT NOT NULL)" + TABLE);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + gains + " ("
                    + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                    + "joueur CHAR(36) NULL,"
                    + "nom VARCHAR(40) NOT NULL,"
                    + "source VARCHAR(16) NOT NULL,"
                    + "palier INT NOT NULL,"
                    + "contenu MEDIUMTEXT NOT NULL,"
                    + "statut VARCHAR(10) NOT NULL,"
                    + "cree BIGINT NOT NULL,"
                    + "remis BIGINT NOT NULL DEFAULT 0,"
                    + "INDEX idx_joueur (joueur, statut),"
                    + "INDEX idx_nom (nom, statut))" + TABLE);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + anciens + " ("
                    + "nom VARCHAR(40) NOT NULL PRIMARY KEY,"
                    + "debut BIGINT NOT NULL)" + TABLE);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + meta + " ("
                    + "cle VARCHAR(64) NOT NULL PRIMARY KEY,"
                    + "valeur VARCHAR(255) NOT NULL)" + TABLE);
        }
    }

    // ---- Délais ----

    /** Les parties qui retiennent encore leur joueur ; celles commencées à {@code finies} ou avant sont effacées. */
    Map<UUID, Long> chargerDelais(long finies) throws SQLException {
        Map<UUID, Long> out = new HashMap<>();
        try (Connection co = source.getConnection()) {
            try (PreparedStatement del = co.prepareStatement("DELETE FROM " + delais + " WHERE debut <= ?")) {
                del.setLong(1, finies);
                del.executeUpdate();
            }
            try (PreparedStatement ps = co.prepareStatement("SELECT joueur, debut FROM " + delais);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try {
                        out.put(UUID.fromString(rs.getString(1)), rs.getLong(2));
                    } catch (IllegalArgumentException ignored) {
                        // ligne abîmée
                    }
                }
            }
        }
        return out;
    }

    void ecrireDelai(UUID joueur, long debut) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("INSERT INTO " + delais + " (joueur, debut) VALUES (?,?)"
                     + " ON DUPLICATE KEY UPDATE debut = VALUES(debut)")) {
            ps.setString(1, joueur.toString());
            ps.setLong(2, debut);
            ps.executeUpdate();
        }
    }

    void supprimerDelai(UUID joueur) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("DELETE FROM " + delais + " WHERE joueur = ?")) {
            ps.setString(1, joueur.toString());
            ps.executeUpdate();
        }
    }

    // ---- Parties en cours ----

    void ecrirePartie(UUID joueur, String etat, int palier, String contenu) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("INSERT INTO " + parties + " (joueur, etat, palier, contenu, maj)"
                     + " VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE etat = VALUES(etat), palier = VALUES(palier),"
                     + " contenu = VALUES(contenu), maj = VALUES(maj)")) {
            ps.setString(1, joueur.toString());
            ps.setString(2, etat);
            ps.setInt(3, palier);
            ps.setString(4, contenu);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    Partie lirePartie(UUID joueur) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT etat, palier, contenu FROM " + parties + " WHERE joueur = ?")) {
            ps.setString(1, joueur.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Partie(rs.getString(1), rs.getInt(2), rs.getString(3)) : null;
            }
        }
    }

    void supprimerPartie(UUID joueur) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("DELETE FROM " + parties + " WHERE joueur = ?")) {
            ps.setString(1, joueur.toString());
            ps.executeUpdate();
        }
    }

    List<UUID> chargerParties() throws SQLException {
        List<UUID> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT joueur FROM " + parties);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    out.add(UUID.fromString(rs.getString(1)));
                } catch (IllegalArgumentException ignored) {
                    // ligne abîmée
                }
            }
        }
        return out;
    }

    // ---- Remises ----

    /**
     * Règle une partie en une seule transaction : la partie en cours disparaît et la remise est écrite avec son état.
     * Rend le numéro de la remise (0 quand il n'y avait rien à remettre).
     */
    long regler(UUID joueur, String nom, String origine, int palier, String contenu, String statut) throws SQLException {
        try (Connection co = source.getConnection()) {
            co.setAutoCommit(false);
            try {
                try (PreparedStatement del = co.prepareStatement("DELETE FROM " + parties + " WHERE joueur = ?")) {
                    del.setString(1, joueur.toString());
                    del.executeUpdate();
                }
                long id = 0;
                if (contenu != null) {
                    id = insererGain(co, joueur, nom, origine, palier, contenu, statut);
                }
                co.commit();
                return id;
            } catch (SQLException e) {
                co.rollback();
                throw e;
            } finally {
                co.setAutoCommit(true);
            }
        }
    }

    /** Écrit une remise d'un joueur qui n'a peut-être pas encore été reconnu (reprise par nom : joueur nul). */
    long ajouterGain(UUID joueur, String nom, String origine, int palier, String contenu, String statut) throws SQLException {
        try (Connection co = source.getConnection()) {
            return insererGain(co, joueur, nom, origine, palier, contenu, statut);
        }
    }

    private long insererGain(Connection co, UUID joueur, String nom, String origine, int palier, String contenu,
                             String statut) throws SQLException {
        try (PreparedStatement ps = co.prepareStatement("INSERT INTO " + gains
                + " (joueur, nom, source, palier, contenu, statut, cree, remis) VALUES (?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            if (joueur == null) {
                ps.setNull(1, Types.CHAR);
            } else {
                ps.setString(1, joueur.toString());
            }
            ps.setString(2, nom);
            ps.setString(3, origine);
            ps.setInt(4, palier);
            ps.setString(5, contenu);
            ps.setString(6, statut);
            long maintenant = System.currentTimeMillis();
            ps.setLong(7, maintenant);
            ps.setLong(8, REMIS.equals(statut) ? maintenant : 0);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    /**
     * Prend en charge les remises en attente d'un joueur (par son identifiant, ou par son nom pour une reprise) : chacune
     * passe à {@code REMIS} d'un seul coup, seul celui qui la voit passer la reçoit. Rend les remises prises.
     */
    List<Gain> reclamer(UUID joueur, String nom) throws SQLException {
        List<Gain> prises = new ArrayList<>();
        try (Connection co = source.getConnection()) {
            List<Gain> candidates = new ArrayList<>();
            try (PreparedStatement ps = co.prepareStatement(SELECT_GAIN + gains + " WHERE statut = ? AND (joueur = ? OR (joueur IS NULL"
                    + " AND nom = ?)) ORDER BY id")) {
                ps.setString(1, ATTENTE);
                ps.setString(2, joueur.toString());
                ps.setString(3, nom);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        candidates.add(lire(rs));
                    }
                }
            }
            if (candidates.isEmpty()) {
                return prises;
            }
            long maintenant = System.currentTimeMillis();
            // tout ou rien : une coupure au milieu ne laisse pas de remise marquée donnée que personne n'a reçue
            co.setAutoCommit(false);
            try (PreparedStatement up = co.prepareStatement("UPDATE " + gains + " SET statut = ?, joueur = ?, remis = ?"
                    + " WHERE id = ? AND statut = ?")) {
                for (Gain g : candidates) {
                    up.setString(1, REMIS);
                    up.setString(2, joueur.toString());
                    up.setLong(3, maintenant);
                    up.setLong(4, g.id());
                    up.setString(5, ATTENTE);
                    if (up.executeUpdate() == 1) {
                        prises.add(g);
                    }
                }
                co.commit();
            } catch (SQLException e) {
                co.rollback();
                throw e;
            } finally {
                co.setAutoCommit(true);
            }
        }
        return prises;
    }

    /** Change l'état d'une remise, seulement si elle est encore dans l'état {@code depuis}. */
    boolean statut(long id, String statut, String depuis) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("UPDATE " + gains + " SET statut = ?, remis = ? WHERE id = ? AND statut = ?")) {
            ps.setString(1, statut);
            ps.setLong(2, ATTENTE.equals(statut) ? 0 : System.currentTimeMillis());
            ps.setLong(3, id);
            ps.setString(4, depuis);
            return ps.executeUpdate() == 1;
        }
    }

    /** Une remise dont des commandes ont été refusées : sa ligne ne garde que {@code reste}, ce qui n'a pas été donné. */
    void echec(long id, String reste) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("UPDATE " + gains + " SET statut = ?, contenu = ?, remis = ? WHERE id = ?")) {
            ps.setString(1, ECHEC);
            ps.setString(2, reste);
            ps.setLong(3, System.currentTimeMillis());
            ps.setLong(4, id);
            ps.executeUpdate();
        }
    }

    private static final String SELECT_GAIN = "SELECT id, joueur, nom, source, palier, contenu, statut, cree, remis FROM ";

    private Gain lire(ResultSet rs) throws SQLException {
        String j = rs.getString(2);
        UUID joueur = null;
        if (j != null) {
            try {
                joueur = UUID.fromString(j);
            } catch (IllegalArgumentException ignored) {
                // identifiant abîmé : le nom sert
            }
        }
        return new Gain(rs.getLong(1), joueur, rs.getString(3), rs.getString(4), rs.getInt(5), rs.getString(6),
                rs.getString(7), rs.getLong(8), rs.getLong(9));
    }

    Gain gain(long id) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement(SELECT_GAIN + gains + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? lire(rs) : null;
            }
        }
    }

    /** Les dernières remises d'un joueur, les plus récentes d'abord. */
    List<Gain> derniers(UUID joueur, String nom, int combien) throws SQLException {
        List<Gain> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement(SELECT_GAIN + gains + " WHERE joueur = ? OR (joueur IS NULL AND nom = ?)"
                     + " ORDER BY id DESC LIMIT ?")) {
            ps.setString(1, joueur == null ? "" : joueur.toString());
            ps.setString(2, nom);
            ps.setInt(3, combien);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(lire(rs));
                }
            }
        }
        return out;
    }

    /** Le plus haut palier emporté par chaque joueur, d'après ses remises. */
    Map<UUID, Integer> chargerRecords() throws SQLException {
        Map<UUID, Integer> out = new HashMap<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT joueur, MAX(palier) FROM " + gains
                     + " WHERE joueur IS NOT NULL AND palier > 0 GROUP BY joueur");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    out.put(UUID.fromString(rs.getString(1)), rs.getInt(2));
                } catch (IllegalArgumentException ignored) {
                    // ligne abîmée
                }
            }
        }
        return out;
    }

    long nombreGains(String origine) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT COUNT(*) FROM " + gains + " WHERE source = ?")) {
            ps.setString(1, origine);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    /** Ceux qui ont des remises en attente. */
    List<Attente> chargerAttentes() throws SQLException {
        List<Attente> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT DISTINCT joueur, nom FROM " + gains + " WHERE statut = ?")) {
            ps.setString(1, ATTENTE);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String j = rs.getString(1);
                    UUID u = null;
                    if (j != null) {
                        try {
                            u = UUID.fromString(j);
                        } catch (IllegalArgumentException ignored) {
                            // le nom sert
                        }
                    }
                    out.add(new Attente(u, rs.getString(2)));
                }
            }
        }
        return out;
    }

    // ---- Reprise des délais par nom ----

    void ecrireAncien(String nomMinuscule, long debut) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("INSERT INTO " + anciens + " (nom, debut) VALUES (?,?)"
                     + " ON DUPLICATE KEY UPDATE debut = GREATEST(debut, VALUES(debut))")) {
            ps.setString(1, nomMinuscule);
            ps.setLong(2, debut);
            ps.executeUpdate();
        }
    }

    /** Le délai repris pour ce nom (0 s'il n'y en a pas), effacé. */
    long consommerAncien(String nomMinuscule) throws SQLException {
        try (Connection co = source.getConnection()) {
            long debut = 0;
            try (PreparedStatement ps = co.prepareStatement("SELECT debut FROM " + anciens + " WHERE nom = ?")) {
                ps.setString(1, nomMinuscule);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        debut = rs.getLong(1);
                    }
                }
            }
            if (debut > 0) {
                try (PreparedStatement ps = co.prepareStatement("DELETE FROM " + anciens + " WHERE nom = ?")) {
                    ps.setString(1, nomMinuscule);
                    ps.executeUpdate();
                }
            }
            return debut;
        }
    }

    List<String> chargerAnciens() throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT nom FROM " + anciens);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(rs.getString(1));
            }
        }
        return out;
    }

    // ---- Repères ----

    String meta(String cle) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT valeur FROM " + meta + " WHERE cle = ?")) {
            ps.setString(1, cle);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    void meta(String cle, String valeur) throws SQLException {
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("INSERT INTO " + meta + " (cle, valeur) VALUES (?,?)"
                     + " ON DUPLICATE KEY UPDATE valeur = VALUES(valeur)")) {
            ps.setString(1, cle);
            ps.setString(2, valeur);
            ps.executeUpdate();
        }
    }

    void fermer() {
        source.close();
    }
}
