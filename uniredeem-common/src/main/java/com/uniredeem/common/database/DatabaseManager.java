package com.uniredeem.common.database;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.model.RedemptionLog;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.File;
import java.lang.reflect.Type;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DatabaseManager {
    private final UniRedeemPlugin plugin;
    private final StorageType storageType;
    private HikariDataSource dataSource;
    private final Gson gson = new Gson();
    private final Type listType = new TypeToken<List<String>>(){}.getType();

    public DatabaseManager(UniRedeemPlugin plugin) {
        this.plugin = plugin;
        String typeStr = plugin.getConfigString("database.type", "SQLITE").toUpperCase();
        this.storageType = typeStr.equals("MYSQL") ? StorageType.MYSQL : StorageType.SQLITE;
    }

    public void init() {
        HikariConfig config = new HikariConfig();

        if (storageType == StorageType.SQLITE) {
            File dbFile = new File(plugin.getDataFolder(), "database.db");
            if (!dbFile.getParentFile().exists()) {
                dbFile.getParentFile().mkdirs();
            }
            config.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            config.setDriverClassName("org.sqlite.JDBC");
            config.setMaximumPoolSize(1); // SQLite locks on concurrent writes, pool size 1 is optimal
            config.setConnectionTestQuery("SELECT 1");
        } else {
            String host = plugin.getConfigString("database.mysql.host", "localhost");
            int port = plugin.getConfigInt("database.mysql.port", 3306);
            String database = plugin.getConfigString("database.mysql.database", "uniredeem");
            String username = plugin.getConfigString("database.mysql.username", "root");
            String password = plugin.getConfigString("database.mysql.password", "");
            boolean useSSL = plugin.getConfigBoolean("database.mysql.useSSL", false);

            config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database + "?useSSL=" + useSSL + "&serverTimezone=UTC");
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            config.setUsername(username);
            config.setPassword(password);

            // Hikari connection pool optimization settings
            int poolSize = plugin.getConfigInt("database.mysql.pool.maximum-pool-size", 10);
            long connectionTimeout = plugin.getConfigInt("database.mysql.pool.connection-timeout", 30000);
            long idleTimeout = plugin.getConfigInt("database.mysql.pool.idle-timeout", 600000);
            long maxLifetime = plugin.getConfigInt("database.mysql.pool.max-lifetime", 1800000);

            config.setMaximumPoolSize(poolSize);
            config.setConnectionTimeout(connectionTimeout);
            config.setIdleTimeout(idleTimeout);
            config.setMaxLifetime(maxLifetime);
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        }

        config.setPoolName("UniRedeemPool");
        this.dataSource = new HikariDataSource(config);

        setupTables();
    }

    private void setupTables() {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            // Create codes table
            stmt.execute("CREATE TABLE IF NOT EXISTS uniredeem_codes (" +
                    "code VARCHAR(64) PRIMARY KEY, " +
                    "max_global_uses INT, " +
                    "current_global_uses INT, " +
                    "max_uses_per_player INT, " +
                    "expiry_time BIGINT, " +
                    "permission VARCHAR(128), " +
                    "commands TEXT" +
                    ")");

            // Create redemption log table
            String autoIncrement = (storageType == StorageType.MYSQL) ? "AUTO_INCREMENT" : "AUTOINCREMENT";
            stmt.execute("CREATE TABLE IF NOT EXISTS uniredeem_logs (" +
                    "id INTEGER PRIMARY KEY " + autoIncrement + ", " +
                    "player_uuid VARCHAR(36), " +
                    "player_name VARCHAR(16), " +
                    "code VARCHAR(64), " +
                    "timestamp BIGINT" +
                    ")");
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to initialize database tables: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public Connection getConnection() throws SQLException {
        if (dataSource == null) {
            throw new SQLException("DataSource is not initialized!");
        }
        return dataSource.getConnection();
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    // DAO operations

    public RedeemCode getRedeemCode(String code) {
        String query = "SELECT * FROM uniredeem_codes WHERE code = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    List<String> commands = gson.fromJson(rs.getString("commands"), listType);
                    return new RedeemCode(
                            rs.getString("code"),
                            rs.getInt("max_global_uses"),
                            rs.getInt("current_global_uses"),
                            rs.getInt("max_uses_per_player"),
                            rs.getLong("expiry_time"),
                            rs.getString("permission"),
                            commands != null ? commands : new ArrayList<>()
                    );
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to retrieve redeem code: " + e.getMessage());
            e.printStackTrace();
        }
        return null;
    }

    public boolean saveRedeemCode(RedeemCode redeemCode) {
        String query = "INSERT INTO uniredeem_codes (code, max_global_uses, current_global_uses, max_uses_per_player, expiry_time, permission, commands) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE max_global_uses = ?, current_global_uses = ?, max_uses_per_player = ?, expiry_time = ?, permission = ?, commands = ?";
        
        // SQLite doesn't support ON DUPLICATE KEY, so we handle SQLite replacement manually or using ON CONFLICT REPLACE
        if (storageType == StorageType.SQLITE) {
            query = "INSERT OR REPLACE INTO uniredeem_codes (code, max_global_uses, current_global_uses, max_uses_per_player, expiry_time, permission, commands) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)";
        }

        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, redeemCode.getCode());
            ps.setInt(2, redeemCode.getMaxGlobalUses());
            ps.setInt(3, redeemCode.getCurrentGlobalUses());
            ps.setInt(4, redeemCode.getMaxUsesPerPlayer());
            ps.setLong(5, redeemCode.getExpiryTime());
            ps.setString(6, redeemCode.getPermission());
            ps.setString(7, gson.toJson(redeemCode.getCommands()));

            if (storageType == StorageType.MYSQL) {
                ps.setInt(8, redeemCode.getMaxGlobalUses());
                ps.setInt(9, redeemCode.getCurrentGlobalUses());
                ps.setInt(10, redeemCode.getMaxUsesPerPlayer());
                ps.setLong(11, redeemCode.getExpiryTime());
                ps.setString(12, redeemCode.getPermission());
                ps.setString(13, gson.toJson(redeemCode.getCommands()));
            }

            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to save redeem code: " + e.getMessage());
            e.printStackTrace();
        }
        return false;
    }

    public boolean deleteRedeemCode(String code) {
        String query = "DELETE FROM uniredeem_codes WHERE code = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, code);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to delete redeem code: " + e.getMessage());
            e.printStackTrace();
        }
        return false;
    }

    public int getPlayerRedemptionCount(UUID playerUuid, String code) {
        String query = "SELECT COUNT(*) FROM uniredeem_logs WHERE player_uuid = ? AND code = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, code);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to count player redemptions: " + e.getMessage());
            e.printStackTrace();
        }
        return 0;
    }

    public boolean logRedemption(UUID playerUuid, String playerName, String code) {
        String logQuery = "INSERT INTO uniredeem_logs (player_uuid, player_name, code, timestamp) VALUES (?, ?, ?, ?)";
        String updateCodeUses = "UPDATE uniredeem_codes SET current_global_uses = current_global_uses + 1 WHERE code = ?";
        
        Connection conn = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement logPs = conn.prepareStatement(logQuery);
                 PreparedStatement updatePs = conn.prepareStatement(updateCodeUses)) {
                
                logPs.setString(1, playerUuid.toString());
                logPs.setString(2, playerName);
                logPs.setString(3, code);
                logPs.setLong(4, System.currentTimeMillis());
                logPs.executeUpdate();

                updatePs.setString(1, code);
                updatePs.executeUpdate();

                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to log redemption transaction: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
        }
        return false;
    }
}
