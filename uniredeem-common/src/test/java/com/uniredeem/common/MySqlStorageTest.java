// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common;

import static org.junit.jupiter.api.Assertions.*;

import com.uniredeem.common.CoreIntegrationTest.Fake;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.*;
import com.uniredeem.common.model.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

@EnabledIfSystemProperty(named = "uniredeem.mysqlTests", matches = "true")
class MySqlStorageTest {
  @TempDir Path temp;
  String database;
  Fake first, second;

  String password() {
    return System.getenv().getOrDefault("UNIREDEEM_TEST_DB_PASSWORD", "uniredeem-test-only");
  }

  int port() {
    return Integer.getInteger("uniredeem.mysqlPort", 33079);
  }

  Connection root() throws SQLException {
    return DriverManager.getConnection(
        "jdbc:mysql://127.0.0.1:" + port() + "/?useSSL=false&allowPublicKeyRetrieval=true",
        "root",
        password());
  }

  Fake fixture(Path folder) {
    return new Fake(folder) {
      @Override
      public String getConfigString(String path, String fallback) {
        if (path.equals("database.type")) return "MYSQL";
        if (path.equals("database.mysql.host")) return "127.0.0.1";
        if (path.equals("database.mysql.database")) return database;
        if (path.equals("database.mysql.username")) return "root";
        if (path.equals("database.mysql.password")) return password();
        return super.getConfigString(path, fallback);
      }

      @Override
      public int getConfigInt(String path, int fallback) {
        if (path.equals("database.mysql.port")) return port();
        return super.getConfigInt(path, fallback);
      }
    };
  }

  @BeforeEach
  void setup() throws Exception {
    database = "uniredeem_it_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection c = root();
        Statement s = c.createStatement()) {
      s.execute("CREATE DATABASE " + database);
    }
  }

  void start() throws Exception {
    first = fixture(temp.resolve("first"));
    Files.createDirectories(first.getDataFolder().toPath());
    first.db = new DatabaseManager(first);
    first.db.init();
    first.manager = new RedeemManager(first);
    second = fixture(temp.resolve("second"));
    Files.createDirectories(second.getDataFolder().toPath());
    second.db = new DatabaseManager(second);
    second.db.init();
    second.manager = new RedeemManager(second);
  }

  @AfterEach
  void close() throws Exception {
    if (first != null) first.close();
    if (second != null) second.close();
    if (database != null && database.matches("uniredeem_it_[a-f0-9]{32}"))
      try (Connection c = root();
          Statement s = c.createStatement()) {
        s.execute("DROP DATABASE " + database);
      }
  }

  PlayerContext player(UUID id) {
    return new PlayerContext(id, "Tester", "127.0.0.1", 1, "", true, "test");
  }

  @Test
  void onlyOneNetworkInstanceCanClaimTheLastUse() throws Exception {
    start();
    first.manager.generateCode("LAST", 1, 0, 0, "", Arrays.asList("say reward"));
    ExecutorService pool = Executors.newFixedThreadPool(12);
    try {
      List<Callable<Claim>> tasks = new ArrayList<>();
      for (int i = 0; i < 32; i++) {
        DatabaseManager db = i % 2 == 0 ? first.db : second.db;
        tasks.add(() -> db.reserve(player(UUID.randomUUID()), "LAST", false));
      }
      int successes = 0;
      for (Future<Claim> f : pool.invokeAll(tasks))
        if (f.get().result == RedemptionResult.SUCCESS) successes++;
      assertEquals(1, successes);
      assertEquals(1, first.db.getRedeemCode("LAST").getCurrentGlobalUses());
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void perPlayerLimitWorksAcrossTwoServers() throws Exception {
    start();
    first.manager.generateCode("PLAYER", 0, 1, 0, "", Arrays.asList("say reward"));
    UUID id = UUID.randomUUID();
    assertEquals(RedemptionResult.SUCCESS, first.db.reserve(player(id), "PLAYER", false).result);
    assertEquals(
        RedemptionResult.PLAYER_LIMIT_REACHED,
        second.db.reserve(player(id), "PLAYER", false).result);
    assertEquals(
        RedemptionResult.IP_LIMIT_REACHED,
        second.db.reserve(player(UUID.randomUUID()), "PLAYER", true).result);
    assertTrue(second.db.deliveries(id, false).isEmpty());
    assertEquals(1, first.db.deliveries(id, false).size());
  }

  @Test
  void mysqlLegacyDataIsBackedUpAndMigrated() throws Exception {
    try (Connection c = root();
        Statement s = c.createStatement()) {
      s.execute("USE " + database);
      s.execute(
          "CREATE TABLE uniredeem_codes(code VARCHAR(64) PRIMARY KEY,max_global_uses"
              + " INT,current_global_uses INT,max_uses_per_player INT,expiry_time BIGINT,permission"
              + " VARCHAR(128),commands TEXT) ENGINE=InnoDB");
      s.execute(
          "CREATE TABLE uniredeem_logs(id INTEGER PRIMARY KEY AUTO_INCREMENT,player_uuid"
              + " VARCHAR(36),player_name VARCHAR(16),code VARCHAR(64),timestamp BIGINT)"
              + " ENGINE=InnoDB");
      s.execute("INSERT INTO uniredeem_codes VALUES('OLD',10,4,0,-1,'','[\"say legacy\"]')");
    }
    start();
    assertEquals(4, first.db.getRedeemCode("OLD").getCurrentGlobalUses());
    try (java.util.stream.Stream<Path> backups =
        Files.list(first.getDataFolder().toPath().resolve("backups"))) {
      assertEquals(1, backups.count());
    }
    assertEquals(
        RedemptionResult.SUCCESS, first.db.reserve(player(UUID.randomUUID()), "OLD", false).result);
    assertEquals(5, second.db.getRedeemCode("OLD").getCurrentGlobalUses());
    assertTrue(Files.size(first.db.backup()) > 0);
  }
}
