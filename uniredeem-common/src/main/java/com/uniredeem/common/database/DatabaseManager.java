// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.database;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.*;
import com.uniredeem.common.placeholder.PlaceholderParser;
import com.zaxxer.hikari.*;
import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

public class DatabaseManager {
  private final UniRedeemPlugin plugin;
  private StorageType storageType;
  private HikariDataSource dataSource;
  private final Gson gson = new Gson();
  private final Type listType = new TypeToken<List<String>>() {}.getType();
  private String owner;

  public DatabaseManager(UniRedeemPlugin plugin) {
    this.plugin = plugin;
  }

  public void init() {
    this.storageType =
        StorageType.valueOf(
            plugin.getConfigString("database.type", "SQLITE").toUpperCase(java.util.Locale.ROOT));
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
      config.addDataSourceProperty("busy_timeout", "10000");
    } else {
      String host = this.plugin.getConfigString("database.mysql.host", "localhost");
      int port = this.plugin.getConfigInt("database.mysql.port", 3306);
      String database = this.plugin.getConfigString("database.mysql.database", "uniredeem");
      String username = this.plugin.getConfigString("database.mysql.username", "root");
      String password = this.plugin.getConfigString("database.mysql.password", "");
      boolean useSSL = this.plugin.getConfigBoolean("database.mysql.useSSL", false);
      config.setJdbcUrl(
          "jdbc:mysql://"
              + host
              + ":"
              + port
              + "/"
              + database
              + "?useSSL="
              + useSSL
              + "&serverTimezone=UTC");
      config.setDriverClassName("com.mysql.cj.jdbc.Driver");
      config.setUsername(username);
      config.setPassword(password);
      int poolSize = this.plugin.getConfigInt("database.mysql.pool.maximum-pool-size", 10);
      long connectionTimeout =
          this.plugin.getConfigInt("database.mysql.pool.connection-timeout", 30000);
      long idleTimeout = this.plugin.getConfigInt("database.mysql.pool.idle-timeout", 600000);
      long maxLifetime = this.plugin.getConfigInt("database.mysql.pool.max-lifetime", 1800000);
      config.setMaximumPoolSize(poolSize);
      config.setConnectionTimeout(connectionTimeout);
      config.setIdleTimeout(idleTimeout);
      config.setMaxLifetime(maxLifetime);
      config.addDataSourceProperty("cachePrepStmts", (Object) "true");
      config.addDataSourceProperty("prepStmtCacheSize", (Object) "250");
      config.addDataSourceProperty("prepStmtCacheSqlLimit", (Object) "2048");
    }
    config.setPoolName("UniRedeemPool");
    this.dataSource = new HikariDataSource(config);
    try {
      setupTables();
    } catch (Exception e) {
      close();
      throw new IllegalStateException("Database migration failed; original data retained", e);
    }
  }

  private void setupTables() throws Exception {
    Files.createDirectories(plugin.getDataFolder().toPath());
    Path identity = plugin.getDataFolder().toPath().resolve("instance-id.txt");
    if (!Files.exists(identity))
      Files.write(
          identity,
          UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE_NEW);
    owner = new String(Files.readAllBytes(identity), StandardCharsets.UTF_8).trim();
    try (Connection c = getConnection();
        Statement s = c.createStatement()) {
      boolean mysql = storageType == StorageType.MYSQL;
      if (mysql) {
        try (ResultSet lock = s.executeQuery("SELECT GET_LOCK('uniredeem_schema_v2', 30)")) {
          if (!lock.next() || lock.getInt(1) != 1)
            throw new SQLException("Another instance is migrating; retry startup shortly");
        }
      }
      try {
        boolean existing = tableExists(c, "uniredeem_codes");
        int version = 0;
        if (tableExists(c, "uniredeem_schema")) {
          try (ResultSet r = s.executeQuery("SELECT version FROM uniredeem_schema WHERE id=1")) {
            if (r.next()) version = r.getInt(1);
          }
        }
        if (version > 2)
          throw new SQLException(
              "Database belongs to a newer UniRedeem version; refusing downgrade");
        if (existing && version < 2) backup(c);
        String auto = mysql ? "AUTO_INCREMENT" : "AUTOINCREMENT";
        s.execute(
            "CREATE TABLE IF NOT EXISTS uniredeem_codes (code VARCHAR(64) PRIMARY KEY,"
                + " max_global_uses INT, current_global_uses INT, max_uses_per_player INT,"
                + " expiry_time BIGINT, permission VARCHAR(128), commands TEXT)");
        s.execute(
            "CREATE TABLE IF NOT EXISTS uniredeem_logs (id INTEGER PRIMARY KEY "
                + auto
                + ", player_uuid VARCHAR(36), player_name VARCHAR(16), code VARCHAR(64), timestamp"
                + " BIGINT)");
        addColumn(c, "uniredeem_logs", "player_ip", "VARCHAR(45)");
        addColumn(c, "uniredeem_codes", "campaign", "VARCHAR(64) NOT NULL DEFAULT ''");
        addColumn(c, "uniredeem_codes", "paused", "INT NOT NULL DEFAULT 0");
        addColumn(c, "uniredeem_codes", "starts_at", "BIGINT NOT NULL DEFAULT 0");
        addColumn(c, "uniredeem_codes", "server_scope", "VARCHAR(64) NOT NULL DEFAULT ''");
        addColumn(c, "uniredeem_codes", "recipient", "VARCHAR(36) NOT NULL DEFAULT ''");
        addColumn(c, "uniredeem_codes", "preview", "VARCHAR(512) NOT NULL DEFAULT ''");
        s.execute(
            "CREATE TABLE IF NOT EXISTS uniredeem_deliveries (id VARCHAR(36) PRIMARY KEY, owner"
                + " VARCHAR(36), player_uuid VARCHAR(36), claim_id VARCHAR(36), code VARCHAR(64),"
                + " ordinal INT, command TEXT, status VARCHAR(16), error TEXT, created_at BIGINT,"
                + " updated_at BIGINT)");
        s.execute(
            "CREATE TABLE IF NOT EXISTS uniredeem_templates (name VARCHAR(64) PRIMARY KEY,"
                + " definition TEXT)");
        s.execute("CREATE TABLE IF NOT EXISTS uniredeem_schema (id INT PRIMARY KEY, version INT)");
        if (version == 0)
          s.executeUpdate("INSERT INTO uniredeem_schema (id, version) VALUES (1, 2)");
        else s.executeUpdate("UPDATE uniredeem_schema SET version=2 WHERE id=1");
        index(c, "uniredeem_logs", "uniredeem_player_code", "player_uuid, code");
        index(c, "uniredeem_logs", "uniredeem_ip_code", "player_ip, code");
        index(c, "uniredeem_deliveries", "uniredeem_mailbox", "owner, player_uuid, status");
        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE uniredeem_deliveries SET status='UNCERTAIN', error='Server stopped during"
                    + " command execution; inspect before retrying' WHERE owner=? AND"
                    + " status='RUNNING'")) {
          p.setString(1, owner);
          p.executeUpdate();
        }
      } finally {
        if (mysql) s.execute("SELECT RELEASE_LOCK('uniredeem_schema_v2')");
      }
    }
  }

  private boolean tableExists(Connection c, String table) throws SQLException {
    try (ResultSet r =
        c.getMetaData().getTables(c.getCatalog(), null, table, new String[] {"TABLE"})) {
      return r.next();
    }
  }

  private void addColumn(Connection c, String table, String column, String type)
      throws SQLException {
    try (Statement s = c.createStatement();
        ResultSet r = s.executeQuery("SELECT * FROM " + table + " WHERE 1=0")) {
      for (int i = 1; i <= r.getMetaData().getColumnCount(); i++)
        if (column.equalsIgnoreCase(r.getMetaData().getColumnName(i))) return;
    }
    try (Statement s = c.createStatement()) {
      s.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
    }
  }

  private void index(Connection c, String table, String name, String columns) throws SQLException {
    try (ResultSet r = c.getMetaData().getIndexInfo(c.getCatalog(), null, table, false, false)) {
      while (r.next()) if (name.equalsIgnoreCase(r.getString("INDEX_NAME"))) return;
    }
    try (Statement s = c.createStatement()) {
      s.execute("CREATE INDEX " + name + " ON " + table + " (" + columns + ")");
    }
  }

  /**
   * Consistent SQLite snapshot; MySQL exports both legacy tables in one repeatable-read
   * transaction.
   */
  private Path backup(Connection c) throws Exception {
    Path dir = plugin.getDataFolder().toPath().resolve("backups");
    Files.createDirectories(dir);
    Path target =
        dir.resolve(
            "pre-v2-"
                + System.currentTimeMillis()
                + "-"
                + UUID.randomUUID().toString().substring(0, 8)
                + (storageType == StorageType.SQLITE ? ".db" : ".json"));
    if (storageType == StorageType.SQLITE) {
      try (Statement s = c.createStatement()) {
        s.execute("VACUUM INTO '" + target.toAbsolutePath().toString().replace("'", "''") + "'");
      }
    } else {
      c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
      c.setAutoCommit(false);
      try {
        Map<String, Object> tables = new LinkedHashMap<>();
        for (String table :
            Arrays.asList(
                "uniredeem_codes",
                "uniredeem_logs",
                "uniredeem_deliveries",
                "uniredeem_templates",
                "uniredeem_schema")) {
          if (!tableExists(c, table)) continue;
          List<Map<String, Object>> rows = new ArrayList<>();
          try (Statement s = c.createStatement();
              ResultSet r = s.executeQuery("SELECT * FROM " + table)) {
            while (r.next()) {
              Map<String, Object> row = new LinkedHashMap<>();
              for (int i = 1; i <= r.getMetaData().getColumnCount(); i++)
                row.put(r.getMetaData().getColumnName(i), r.getObject(i));
              rows.add(row);
            }
          }
          tables.put(table, rows);
        }
        Files.write(
            target,
            gson.toJson(tables).getBytes(StandardCharsets.UTF_8),
            StandardOpenOption.CREATE_NEW);
        c.commit();
      } catch (Exception e) {
        c.rollback();
        throw e;
      } finally {
        c.setAutoCommit(true);
      }
    }
    plugin.getLogger().info("Created pre-upgrade backup: " + target.getFileName());
    return target;
  }

  public Path backup() throws Exception {
    try (Connection c = getConnection()) {
      return backup(c);
    }
  }

  public Connection getConnection() throws SQLException {
    if (dataSource == null) throw new SQLException("Database is not ready");
    return dataSource.getConnection();
  }

  public void close() {
    if (dataSource != null) dataSource.close();
  }

  private IllegalStateException failure(SQLException e) {
    return new IllegalStateException("Database operation failed", e);
  }

  private RedeemCode read(ResultSet r) throws SQLException {
    List<String> commands = gson.fromJson(r.getString("commands"), listType);
    RedeemCode code =
        new RedeemCode(
            r.getString("code"),
            r.getInt("max_global_uses"),
            r.getInt("current_global_uses"),
            r.getInt("max_uses_per_player"),
            r.getLong("expiry_time"),
            r.getString("permission"),
            commands == null ? Collections.emptyList() : commands);
    code.setPreview(r.getString("preview"));
    code.setCampaign(r.getString("campaign"));
    code.setPaused(r.getInt("paused") != 0);
    code.setStartsAt(r.getLong("starts_at"));
    code.setServerScope(r.getString("server_scope"));
    code.setRecipient(r.getString("recipient"));
    return code;
  }

  public RedeemCode getRedeemCode(String code) {
    try (Connection c = getConnection();
        PreparedStatement p = c.prepareStatement("SELECT * FROM uniredeem_codes WHERE code=?")) {
      p.setString(1, code);
      try (ResultSet r = p.executeQuery()) {
        return r.next() ? read(r) : null;
      }
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public List<RedeemCode> getAllCodes() {
    try (Connection c = getConnection();
        Statement p = c.createStatement();
        ResultSet r = p.executeQuery("SELECT * FROM uniredeem_codes ORDER BY code")) {
      List<RedeemCode> codes = new ArrayList<>();
      while (r.next()) codes.add(read(r));
      return codes;
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  /** Creation is insert-only: duplicate names never reset usage or overwrite rewards. */
  public boolean saveRedeemCode(RedeemCode code) {
    try (Connection c = getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO uniredeem_codes"
                    + " (code,max_global_uses,current_global_uses,max_uses_per_player,expiry_time,permission,commands,campaign,paused,starts_at,server_scope,recipient,preview)"
                    + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
      p.setString(1, code.getCode());
      p.setInt(2, code.getMaxGlobalUses());
      p.setInt(3, code.getCurrentGlobalUses());
      p.setInt(4, code.getMaxUsesPerPlayer());
      p.setLong(5, code.getExpiryTime());
      p.setString(6, code.getPermission());
      p.setString(7, gson.toJson(code.getCommands()));
      p.setString(8, code.getCampaign());
      p.setInt(9, code.isPaused() ? 1 : 0);
      p.setLong(10, code.getStartsAt());
      p.setString(11, code.getServerScope());
      p.setString(12, code.getRecipient());
      p.setString(13, code.getPreview());
      return p.executeUpdate() == 1;
    } catch (SQLException e) {
      if (e.getErrorCode() == 19
          || "23000".equals(e.getSQLState())
          || "23505".equals(e.getSQLState())) return false;
      throw failure(e);
    }
  }

  public boolean deleteRedeemCode(String code) {
    return update("DELETE FROM uniredeem_codes WHERE code=?", code) > 0;
  }

  public boolean setPaused(String code, boolean paused) {
    return update("UPDATE uniredeem_codes SET paused=? WHERE code=?", paused ? 1 : 0, code) > 0;
  }

  public int pauseCampaign(String campaign, boolean paused) {
    return update("UPDATE uniredeem_codes SET paused=? WHERE campaign=?", paused ? 1 : 0, campaign);
  }

  public boolean edit(String code, String field, Object value) {
    if (!Arrays.asList(
            "campaign", "starts_at", "server_scope", "recipient", "expiry_time", "preview")
        .contains(field)) throw new IllegalArgumentException("Unsupported edit");
    return update("UPDATE uniredeem_codes SET " + field + "=? WHERE code=?", value, code) > 0;
  }

  private int update(String sql, Object... args) {
    try (Connection c = getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
      return p.executeUpdate();
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  private int count(Connection c, String column, String value, String code) throws SQLException {
    try (PreparedStatement p =
        c.prepareStatement(
            "SELECT COUNT(*) FROM uniredeem_logs WHERE " + column + "=? AND code=?")) {
      p.setString(1, value);
      p.setString(2, code);
      try (ResultSet r = p.executeQuery()) {
        r.next();
        return r.getInt(1);
      }
    }
  }

  public int getPlayerRedemptionCount(UUID player, String code) {
    try (Connection c = getConnection()) {
      return count(c, "player_uuid", player.toString(), code);
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public int getIpRedemptionCount(String ip, String code) {
    try (Connection c = getConnection()) {
      return count(c, "player_ip", ip, code);
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public Claim reserve(PlayerContext player, String codeValue, boolean checkIp) {
    try (Connection c = getConnection()) {
      boolean mysql = storageType == StorageType.MYSQL;
      if (mysql) c.setAutoCommit(false);
      else
        try (Statement s = c.createStatement()) {
          s.execute("BEGIN IMMEDIATE");
        }
      try {
        RedeemCode code;
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT * FROM uniredeem_codes WHERE code=?" + (mysql ? " FOR UPDATE" : ""))) {
          p.setString(1, codeValue);
          try (ResultSet r = p.executeQuery()) {
            code = r.next() ? read(r) : null;
          }
        }
        RedemptionResult result = validate(c, player, code, checkIp);
        if (result != RedemptionResult.SUCCESS) {
          rollback(c, mysql);
          return new Claim(result, code);
        }
        String claim = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO uniredeem_logs (player_uuid,player_name,player_ip,code,timestamp)"
                    + " VALUES (?,?,?,?,?)")) {
          p.setString(1, player.uuid.toString());
          p.setString(2, player.name);
          p.setString(3, player.ip);
          p.setString(4, code.getCode());
          p.setLong(5, now);
          p.executeUpdate();
        }
        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE uniredeem_codes SET current_global_uses=current_global_uses+1 WHERE"
                    + " code=?")) {
          p.setString(1, code.getCode());
          if (p.executeUpdate() != 1) throw new SQLException("Code disappeared");
        }
        code.incrementUses();
        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO uniredeem_deliveries"
                    + " (id,owner,player_uuid,claim_id,code,ordinal,command,status,error,created_at,updated_at)"
                    + " VALUES (?,?,?,?,?,?,?,'PENDING','',?,?)")) {
          int ordinal = 0;
          for (String command : code.getCommands()) {
            p.setString(1, UUID.randomUUID().toString());
            p.setString(2, owner);
            p.setString(3, player.uuid.toString());
            p.setString(4, claim);
            p.setString(5, code.getCode());
            p.setInt(6, ordinal++);
            p.setString(7, PlaceholderParser.parse(command, player, code));
            p.setLong(8, now);
            p.setLong(9, now);
            p.addBatch();
          }
          p.executeBatch();
        }
        if (mysql) c.commit();
        else
          try (Statement s = c.createStatement()) {
            s.execute("COMMIT");
          }
        return new Claim(RedemptionResult.SUCCESS, code);
      } catch (Exception e) {
        rollback(c, mysql);
        throw e;
      } finally {
        if (mysql) c.setAutoCommit(true);
      }
    } catch (Exception e) {
      plugin.getLogger().log(java.util.logging.Level.SEVERE, "Could not reserve redemption", e);
      return new Claim(RedemptionResult.DATABASE_ERROR, null);
    }
  }

  private void rollback(Connection c, boolean mysql) throws SQLException {
    if (mysql) c.rollback();
    else
      try (Statement s = c.createStatement()) {
        s.execute("ROLLBACK");
      }
  }

  private RedemptionResult validate(Connection c, PlayerContext p, RedeemCode code, boolean ip)
      throws SQLException {
    if (code == null) return RedemptionResult.CODE_NOT_FOUND;
    if (code.isPaused()) return RedemptionResult.CODE_PAUSED;
    if (code.getStartsAt() > System.currentTimeMillis()) return RedemptionResult.NOT_STARTED;
    if (code.isExpired()) return RedemptionResult.CODE_EXPIRED;
    if (code.hasPermissionRequirement()
        && (!p.permitted || !Objects.equals(code.getPermission(), p.permission)))
      return RedemptionResult.NO_PERMISSION;
    if (!code.getRecipient().isEmpty() && !code.getRecipient().equals(p.uuid.toString()))
      return RedemptionResult.WRONG_RECIPIENT;
    if (!code.getServerScope().isEmpty() && !code.getServerScope().equalsIgnoreCase(p.server))
      return RedemptionResult.WRONG_SERVER;
    if (code.isGlobalLimitReached()) return RedemptionResult.GLOBAL_LIMIT_REACHED;
    if (code.getMaxUsesPerPlayer() > 0
        && count(c, "player_uuid", p.uuid.toString(), code.getCode()) >= code.getMaxUsesPerPlayer())
      return RedemptionResult.PLAYER_LIMIT_REACHED;
    if (ip
        && p.ip != null
        && !p.ip.equals("offline")
        && code.getMaxUsesPerPlayer() > 0
        && count(c, "player_ip", p.ip, code.getCode()) >= code.getMaxUsesPerPlayer())
      return RedemptionResult.IP_LIMIT_REACHED;
    return RedemptionResult.SUCCESS;
  }

  public List<Delivery> deliveries(UUID player, boolean pendingOnly) {
    String sql =
        "SELECT d.* FROM uniredeem_deliveries d WHERE owner=? AND player_uuid=?"
            + (pendingOnly
                ? " AND status='PENDING' AND NOT EXISTS (SELECT 1 FROM uniredeem_deliveries earlier"
                    + " WHERE earlier.claim_id=d.claim_id AND earlier.ordinal<d.ordinal AND"
                    + " earlier.status<>'DELIVERED') ORDER BY created_at,claim_id,ordinal"
                : " ORDER BY created_at DESC,claim_id,ordinal")
            + " LIMIT 100";
    try (Connection c = getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      p.setString(1, owner);
      p.setString(2, player.toString());
      try (ResultSet r = p.executeQuery()) {
        List<Delivery> list = new ArrayList<>();
        while (r.next())
          list.add(
              new Delivery(
                  r.getString("id"),
                  r.getString("code"),
                  r.getString("command"),
                  r.getString("status"),
                  r.getString("error"),
                  r.getLong("created_at")));
        return list;
      }
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public boolean beginDelivery(String id) {
    return update(
            "UPDATE uniredeem_deliveries SET status='RUNNING',updated_at=? WHERE id=? AND owner=?"
                + " AND status='PENDING'",
            System.currentTimeMillis(),
            id,
            owner)
        == 1;
  }

  public void finishDelivery(String id, String status, String error) {
    update(
        "UPDATE uniredeem_deliveries SET status=?,error=?,updated_at=? WHERE id=? AND owner=? AND"
            + " status='RUNNING'",
        status,
        error == null ? "" : error,
        System.currentTimeMillis(),
        id,
        owner);
  }

  public boolean retryDelivery(String id) {
    return update(
            "UPDATE uniredeem_deliveries SET status='PENDING',error='' WHERE id=? AND owner=? AND"
                + " status IN ('FAILED','UNCERTAIN')",
            id,
            owner)
        == 1;
  }

  public List<Map<String, Object>> history(UUID player, int limit) {
    try (Connection c = getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT code,timestamp FROM uniredeem_logs WHERE player_uuid=? ORDER BY timestamp"
                    + " DESC LIMIT ?")) {
      p.setString(1, player.toString());
      p.setInt(2, Math.min(50, Math.max(1, limit)));
      try (ResultSet r = p.executeQuery()) {
        List<Map<String, Object>> list = new ArrayList<>();
        while (r.next()) {
          Map<String, Object> row = new LinkedHashMap<>();
          row.put("code", r.getString(1));
          row.put("timestamp", r.getLong(2));
          list.add(row);
        }
        return list;
      }
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public Map<String, Object> stats() {
    try (Connection c = getConnection();
        Statement s = c.createStatement()) {
      Map<String, Object> result = new LinkedHashMap<>();
      for (String table : Arrays.asList("codes", "logs", "deliveries")) {
        try (ResultSet r = s.executeQuery("SELECT COUNT(*) FROM uniredeem_" + table)) {
          r.next();
          result.put(table, r.getLong(1));
        }
      }
      try (ResultSet r =
          s.executeQuery(
              "SELECT campaign,COUNT(*) AS codes,SUM(current_global_uses) AS claims FROM"
                  + " uniredeem_codes GROUP BY campaign")) {
        List<Map<String, Object>> campaigns = new ArrayList<>();
        while (r.next()) {
          Map<String, Object> row = new LinkedHashMap<>();
          row.put("campaign", r.getString(1));
          row.put("codes", r.getLong(2));
          row.put("claims", r.getLong(3));
          campaigns.add(row);
        }
        result.put("campaigns", campaigns);
      }
      result.put("schemaVersion", 2);
      return result;
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public boolean saveTemplate(String name, RedeemCode code) {
    return update(
            "INSERT INTO uniredeem_templates (name,definition) VALUES (?,?)",
            name,
            gson.toJson(code))
        == 1;
  }

  public RedeemCode getTemplate(String name) {
    try (Connection c = getConnection();
        PreparedStatement p =
            c.prepareStatement("SELECT definition FROM uniredeem_templates WHERE name=?")) {
      p.setString(1, name);
      try (ResultSet r = p.executeQuery()) {
        return r.next() ? gson.fromJson(r.getString(1), RedeemCode.class) : null;
      }
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public List<String> templates() {
    try (Connection c = getConnection();
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery("SELECT name FROM uniredeem_templates ORDER BY name")) {
      List<String> names = new ArrayList<>();
      while (r.next()) names.add(r.getString(1));
      return names;
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public Set<java.time.LocalDate> dailyDates(UUID player) {
    try (Connection c = getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT DISTINCT code FROM uniredeem_logs WHERE player_uuid=? AND code LIKE"
                    + " 'UR-DAILY-%'")) {
      p.setString(1, player.toString());
      Set<java.time.LocalDate> dates = new HashSet<>();
      try (ResultSet r = p.executeQuery()) {
        while (r.next())
          try {
            dates.add(java.time.LocalDate.parse(r.getString(1).substring(9)));
          } catch (java.time.format.DateTimeParseException ignored) {
          }
      }
      return dates;
    } catch (SQLException e) {
      throw failure(e);
    }
  }

  public Path exportCodes() throws IOException {
    Path dir = plugin.getDataFolder().toPath().resolve("exports");
    Files.createDirectories(dir);
    Path out = dir.resolve("codes-" + System.currentTimeMillis() + ".csv");
    try (BufferedWriter w =
        Files.newBufferedWriter(out, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
      w.write("code,campaign,uses,max_uses,paused,expiry\n");
      for (RedeemCode code : getAllCodes())
        w.write(
            csv(code.getCode())
                + ","
                + csv(code.getCampaign())
                + ","
                + code.getCurrentGlobalUses()
                + ","
                + code.getMaxGlobalUses()
                + ","
                + code.isPaused()
                + ","
                + code.getExpiryTime()
                + "\n");
    }
    return out;
  }

  private String csv(String value) {
    if (value.matches("^[=+@\\-].*")) value = "'" + value;
    return "\"" + value.replace("\"", "\"\"") + "\"";
  }
}
