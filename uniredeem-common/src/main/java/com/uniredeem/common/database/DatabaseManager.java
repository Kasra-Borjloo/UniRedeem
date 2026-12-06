package com.uniredeem.common.database;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.database.StorageType;
import com.uniredeem.common.model.RedeemCode;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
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
        if (this.storageType == StorageType.SQLITE) {
            File dbFile = new File(this.plugin.getDataFolder(), "database.db");
            if (!dbFile.getParentFile().exists()) {
                dbFile.getParentFile().mkdirs();
            }
            config.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            config.setDriverClassName("org.sqlite.JDBC");
            config.setMaximumPoolSize(1);
            config.setConnectionTestQuery("SELECT 1");
        } else {
            String host = this.plugin.getConfigString("database.mysql.host", "localhost");
            int port = this.plugin.getConfigInt("database.mysql.port", 3306);
            String database = this.plugin.getConfigString("database.mysql.database", "uniredeem");
            String username = this.plugin.getConfigString("database.mysql.username", "root");
            String password = this.plugin.getConfigString("database.mysql.password", "");
            boolean useSSL = this.plugin.getConfigBoolean("database.mysql.useSSL", false);
            config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database + "?useSSL=" + useSSL + "&serverTimezone=UTC");
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            config.setUsername(username);
            config.setPassword(password);
            int poolSize = this.plugin.getConfigInt("database.mysql.pool.maximum-pool-size", 10);
            long connectionTimeout = this.plugin.getConfigInt("database.mysql.pool.connection-timeout", 30000);
            long idleTimeout = this.plugin.getConfigInt("database.mysql.pool.idle-timeout", 600000);
            long maxLifetime = this.plugin.getConfigInt("database.mysql.pool.max-lifetime", 1800000);
            config.setMaximumPoolSize(poolSize);
            config.setConnectionTimeout(connectionTimeout);
            config.setIdleTimeout(idleTimeout);
            config.setMaxLifetime(maxLifetime);
            config.addDataSourceProperty("cachePrepStmts", (Object)"true");
            config.addDataSourceProperty("prepStmtCacheSize", (Object)"250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", (Object)"2048");
        }
        config.setPoolName("UniRedeemPool");
        this.dataSource = new HikariDataSource(config);
        this.setupTables();
    }

    private void setupTables() {
        try (Connection conn = this.dataSource.getConnection();
             Statement stmt = conn.createStatement();){
            stmt.execute("CREATE TABLE IF NOT EXISTS uniredeem_codes (code VARCHAR(64) PRIMARY KEY, max_global_uses INT, current_global_uses INT, max_uses_per_player INT, expiry_time BIGINT, permission VARCHAR(128), commands TEXT)");
            String autoIncrement = this.storageType == StorageType.MYSQL ? "AUTO_INCREMENT" : "AUTOINCREMENT";
            stmt.execute("CREATE TABLE IF NOT EXISTS uniredeem_logs (id INTEGER PRIMARY KEY " + autoIncrement + ", player_uuid VARCHAR(36), player_name VARCHAR(16), player_ip VARCHAR(45), code VARCHAR(64), timestamp BIGINT)");
            try {
                stmt.execute("ALTER TABLE uniredeem_logs ADD COLUMN player_ip VARCHAR(45)");
            }
            catch (SQLException sQLException) {
                // empty catch block
            }
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to initialize database tables: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public Connection getConnection() throws SQLException {
        if (this.dataSource == null) {
            throw new SQLException("DataSource is not initialized!");
        }
        return this.dataSource.getConnection();
    }

    public void close() {
        if (this.dataSource != null && !this.dataSource.isClosed()) {
            this.dataSource.close();
        }
    }

    public List<RedeemCode> getAllCodes() {
        ArrayList<RedeemCode> list = new ArrayList<RedeemCode>();
        String query = "SELECT * FROM uniredeem_codes";
        try (Connection conn = this.getConnection();
             PreparedStatement ps = conn.prepareStatement(query);
             ResultSet rs = ps.executeQuery();){
            while (rs.next()) {
                List commands = (List)this.gson.fromJson(rs.getString("commands"), this.listType);
                list.add(new RedeemCode(rs.getString("code"), rs.getInt("max_global_uses"), rs.getInt("current_global_uses"), rs.getInt("max_uses_per_player"), rs.getLong("expiry_time"), rs.getString("permission"), commands != null ? commands : new ArrayList()));
            }
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to retrieve all redeem codes: " + e.getMessage());
            e.printStackTrace();
        }
        return list;
    }

    public RedeemCode getRedeemCode(String code) {
        String query = "SELECT * FROM uniredeem_codes WHERE code = ?";
        try (Connection conn = this.getConnection();
             PreparedStatement ps = conn.prepareStatement(query);){
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery();){
                if (!rs.next()) return null;
                List commands = (List)this.gson.fromJson(rs.getString("commands"), this.listType);
                RedeemCode redeemCode = new RedeemCode(rs.getString("code"), rs.getInt("max_global_uses"), rs.getInt("current_global_uses"), rs.getInt("max_uses_per_player"), rs.getLong("expiry_time"), rs.getString("permission"), commands != null ? commands : new ArrayList());
                return redeemCode;
            }
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to retrieve redeem code: " + e.getMessage());
            e.printStackTrace();
        }
        return null;
    }

    public boolean saveRedeemCode(RedeemCode redeemCode) {
        String query = "INSERT INTO uniredeem_codes (code, max_global_uses, current_global_uses, max_uses_per_player, expiry_time, permission, commands) VALUES (?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE max_global_uses = ?, current_global_uses = ?, max_uses_per_player = ?, expiry_time = ?, permission = ?, commands = ?";
        if (this.storageType == StorageType.SQLITE) {
            query = "INSERT OR REPLACE INTO uniredeem_codes (code, max_global_uses, current_global_uses, max_uses_per_player, expiry_time, permission, commands) VALUES (?, ?, ?, ?, ?, ?, ?)";
        }
        try (Connection conn = this.getConnection();){
            boolean bl;
            block16: {
                PreparedStatement ps = conn.prepareStatement(query);
                try {
                    ps.setString(1, redeemCode.getCode());
                    ps.setInt(2, redeemCode.getMaxGlobalUses());
                    ps.setInt(3, redeemCode.getCurrentGlobalUses());
                    ps.setInt(4, redeemCode.getMaxUsesPerPlayer());
                    ps.setLong(5, redeemCode.getExpiryTime());
                    ps.setString(6, redeemCode.getPermission());
                    ps.setString(7, this.gson.toJson(redeemCode.getCommands()));
                    if (this.storageType == StorageType.MYSQL) {
                        ps.setInt(8, redeemCode.getMaxGlobalUses());
                        ps.setInt(9, redeemCode.getCurrentGlobalUses());
                        ps.setInt(10, redeemCode.getMaxUsesPerPlayer());
                        ps.setLong(11, redeemCode.getExpiryTime());
                        ps.setString(12, redeemCode.getPermission());
                        ps.setString(13, this.gson.toJson(redeemCode.getCommands()));
                    }
                    boolean bl2 = bl = ps.executeUpdate() > 0;
                    if (ps == null) break block16;
                }
                catch (Throwable throwable) {
                    if (ps != null) {
                        try {
                            ps.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                ps.close();
            }
            return bl;
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to save redeem code: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    public boolean deleteRedeemCode(String code) {
        String query = "DELETE FROM uniredeem_codes WHERE code = ?";
        try (Connection conn = this.getConnection();){
            boolean bl;
            block14: {
                PreparedStatement ps = conn.prepareStatement(query);
                try {
                    ps.setString(1, code);
                    boolean bl2 = bl = ps.executeUpdate() > 0;
                    if (ps == null) break block14;
                }
                catch (Throwable throwable) {
                    if (ps != null) {
                        try {
                            ps.close();
                        }
                        catch (Throwable throwable2) {
                            throwable.addSuppressed(throwable2);
                        }
                    }
                    throw throwable;
                }
                ps.close();
            }
            return bl;
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to delete redeem code: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    public int getPlayerRedemptionCount(UUID playerUuid, String code) {
        String query = "SELECT COUNT(*) FROM uniredeem_logs WHERE player_uuid = ? AND code = ?";
        try (Connection conn = this.getConnection();
             PreparedStatement ps = conn.prepareStatement(query);){
            ps.setString(1, playerUuid.toString());
            ps.setString(2, code);
            try (ResultSet rs = ps.executeQuery();){
                if (!rs.next()) return 0;
                int n = rs.getInt(1);
                return n;
            }
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to count player redemptions: " + e.getMessage());
            e.printStackTrace();
        }
        return 0;
    }

    public int getIpRedemptionCount(String ip, String code) {
        if (ip == null) return 0;
        if (ip.equalsIgnoreCase("offline")) {
            return 0;
        }
        String query = "SELECT COUNT(*) FROM uniredeem_logs WHERE player_ip = ? AND code = ?";
        try (Connection conn = this.getConnection();
             PreparedStatement ps = conn.prepareStatement(query);){
            ps.setString(1, ip);
            ps.setString(2, code);
            try (ResultSet rs = ps.executeQuery();){
                if (!rs.next()) return 0;
                int n = rs.getInt(1);
                return n;
            }
        }
        catch (SQLException e) {
            this.plugin.getLogger().severe("Failed to count IP redemptions: " + e.getMessage());
            e.printStackTrace();
        }
        return 0;
    }

    public boolean logRedemption(UUID playerUuid, String playerName, String code, String ip) {
        String logQuery = "INSERT INTO uniredeem_logs (player_uuid, player_name, code, timestamp, player_ip) VALUES (?, ?, ?, ?, ?)";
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
                logPs.setString(5, ip);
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
