// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import com.uniredeem.common.api.handler.*;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.*;
import com.uniredeem.common.model.*;
import com.uniredeem.common.update.UpdateService;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.logging.Logger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

public class CoreIntegrationTest {
  @TempDir Path temp;
  Fake plugin;

  @BeforeEach
  void setup() {
    plugin = new Fake(temp);
  }

  @AfterEach
  void close() {
    plugin.close();
  }

  void start() {
    plugin.db = new DatabaseManager(plugin);
    plugin.db.init();
    plugin.manager = new RedeemManager(plugin);
  }

  RedeemCode create(String value, int global, int per) {
    return plugin.manager.generateCode(
        value, global, per, 0, "", Arrays.asList("[CONSOLE] give %player_name% diamond 1"));
  }

  PlayerContext player(UUID id) {
    return new PlayerContext(id, "Tester", "127.0.0.1", 1, "", true, "test");
  }

  Claim claim(UUID id, String code) {
    return plugin.db.reserve(player(id), code, false);
  }

  @Test
  void upgradesLegacyDatabaseWithoutLosingCountersOrLogs() throws Exception {
    Class.forName("org.sqlite.JDBC");
    UUID id = UUID.randomUUID();
    try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + temp.resolve("database.db"));
        Statement s = c.createStatement()) {
      s.execute(
          "CREATE TABLE uniredeem_codes(code VARCHAR(64) PRIMARY KEY,max_global_uses"
              + " INT,current_global_uses INT,max_uses_per_player INT,expiry_time BIGINT,permission"
              + " VARCHAR(128),commands TEXT)");
      s.execute(
          "CREATE TABLE uniredeem_logs(id INTEGER PRIMARY KEY AUTOINCREMENT,player_uuid"
              + " VARCHAR(36),player_name VARCHAR(16),code VARCHAR(64),timestamp BIGINT)");
      s.execute("INSERT INTO uniredeem_codes VALUES ('OLD',10,3,5,-1,'','[\"say legacy\"]')");
      s.execute(
          "INSERT INTO uniredeem_logs(player_uuid,player_name,code,timestamp) VALUES ('"
              + id
              + "','Tester','OLD',1)");
    }
    start();
    assertEquals(3, plugin.db.getRedeemCode("OLD").getCurrentGlobalUses());
    assertEquals(1, plugin.db.getPlayerRedemptionCount(id, "OLD"));
    assertEquals(1, Files.list(temp.resolve("backups")).count());
    assertEquals(RedemptionResult.SUCCESS, claim(id, "OLD").result);
    assertEquals(4, plugin.db.getRedeemCode("OLD").getCurrentGlobalUses());
    plugin.db.close();
    plugin.db = new DatabaseManager(plugin);
    plugin.db.init();
    assertEquals(4, plugin.db.getRedeemCode("OLD").getCurrentGlobalUses());
    assertEquals(1, Files.list(temp.resolve("backups")).count());
  }

  @Test
  void globalLimitIsAtomicAcrossIndependentPools() throws Exception {
    start();
    create("ONCE", 1, 0);
    DatabaseManager other = new DatabaseManager(plugin);
    other.init();
    ExecutorService workers = Executors.newFixedThreadPool(8);
    try {
      List<Callable<Claim>> tasks = new ArrayList<>();
      for (int i = 0; i < 24; i++) {
        DatabaseManager db = i % 2 == 0 ? plugin.db : other;
        tasks.add(() -> db.reserve(player(UUID.randomUUID()), "ONCE", false));
      }
      int successes = 0;
      for (Future<Claim> f : workers.invokeAll(tasks))
        if (f.get().result == RedemptionResult.SUCCESS) successes++;
      assertEquals(1, successes);
      assertEquals(1, plugin.db.getRedeemCode("ONCE").getCurrentGlobalUses());
    } finally {
      workers.shutdownNow();
      other.close();
    }
  }

  @Test
  void playerAndIpLimitsAreEnforcedInsideTransaction() throws Exception {
    start();
    create("PERSONAL", 0, 1);
    UUID id = UUID.randomUUID();
    ExecutorService workers = Executors.newFixedThreadPool(6);
    try {
      List<Callable<Claim>> tasks = new ArrayList<>();
      for (int i = 0; i < 12; i++) tasks.add(() -> claim(id, "PERSONAL"));
      int successes = 0;
      for (Future<Claim> f : workers.invokeAll(tasks))
        if (f.get().result == RedemptionResult.SUCCESS) successes++;
      assertEquals(1, successes);
    } finally {
      workers.shutdownNow();
    }
    assertEquals(
        RedemptionResult.IP_LIMIT_REACHED,
        plugin.db.reserve(player(UUID.randomUUID()), "PERSONAL", true).result);
  }

  @Test
  void duplicateCreationNeverResetsUsage() {
    start();
    create("KEEP", 5, 0);
    claim(UUID.randomUUID(), "KEEP");
    assertNull(create("KEEP", 500, 0));
    assertEquals(1, plugin.db.getRedeemCode("KEEP").getCurrentGlobalUses());
    assertEquals(5, plugin.db.getRedeemCode("KEEP").getMaxGlobalUses());
  }

  @Test
  void revokedCodeCannotCreateDelivery() {
    start();
    create("GONE", 1, 1);
    plugin.db.deleteRedeemCode("GONE");
    UUID id = UUID.randomUUID();
    assertEquals(RedemptionResult.CODE_NOT_FOUND, claim(id, "GONE").result);
    assertTrue(plugin.db.deliveries(id, false).isEmpty());
  }

  @Test
  void campaignPauseAndRestrictionsPreserveCounts() {
    start();
    create("EVENT", 10, 1);
    plugin.db.edit("EVENT", "campaign", "summer");
    assertEquals(1, plugin.db.pauseCampaign("summer", true));
    UUID id = UUID.randomUUID();
    assertEquals(RedemptionResult.CODE_PAUSED, claim(id, "EVENT").result);
    plugin.db.pauseCampaign("summer", false);
    plugin.db.edit("EVENT", "starts_at", System.currentTimeMillis() + 60000);
    assertEquals(RedemptionResult.NOT_STARTED, claim(id, "EVENT").result);
    plugin.db.edit("EVENT", "starts_at", 0);
    plugin.db.edit("EVENT", "server_scope", "other");
    assertEquals(RedemptionResult.WRONG_SERVER, claim(id, "EVENT").result);
    plugin.db.edit("EVENT", "server_scope", "");
    plugin.db.edit("EVENT", "recipient", UUID.randomUUID().toString());
    assertEquals(RedemptionResult.WRONG_RECIPIENT, claim(id, "EVENT").result);
    plugin.db.edit("EVENT", "recipient", id.toString());
    assertEquals(RedemptionResult.SUCCESS, claim(id, "EVENT").result);
    assertEquals(1, plugin.db.getRedeemCode("EVENT").getCurrentGlobalUses());
  }

  @Test
  void changedPermissionCannotUseStaleSnapshot() {
    start();
    plugin.manager.generateCode("PERM", 1, 1, 0, "new.permission", Arrays.asList("say hi"));
    PlayerContext stale =
        new PlayerContext(
            UUID.randomUUID(), "Tester", "offline", 0, "old.permission", true, "test");
    assertEquals(RedemptionResult.NO_PERMISSION, plugin.db.reserve(stale, "PERM", false).result);
  }

  @Test
  void reserveAndMailboxAreOneTransaction() {
    start();
    create("MAIL", 1, 1);
    UUID id = UUID.randomUUID();
    assertEquals(RedemptionResult.SUCCESS, claim(id, "MAIL").result);
    List<Delivery> items = plugin.db.deliveries(id, true);
    assertEquals(1, items.size());
    assertEquals("[CONSOLE] give Tester diamond 1", items.get(0).command);
    assertEquals(1, plugin.db.getPlayerRedemptionCount(id, "MAIL"));
  }

  @Test
  void concurrentWorkersCannotRunTheSameDelivery() throws Exception {
    start();
    create("WORK", 1, 1);
    UUID id = UUID.randomUUID();
    claim(id, "WORK");
    String delivery = plugin.db.deliveries(id, true).get(0).id;
    assertTrue(plugin.db.beginDelivery(delivery));
    assertFalse(plugin.db.beginDelivery(delivery));
    plugin.db.finishDelivery(delivery, "DELIVERED", "");
    assertTrue(plugin.db.deliveries(id, true).isEmpty());
    assertFalse(plugin.db.retryDelivery(delivery));
  }

  @Test
  void restartPreservesPendingAndQuarantinesUncertainCommands() {
    start();
    create("RESTART", 2, 0);
    UUID id = UUID.randomUUID();
    claim(id, "RESTART");
    claim(id, "RESTART");
    String first = plugin.db.deliveries(id, true).get(0).id;
    plugin.db.beginDelivery(first);
    plugin.db.close();
    plugin.db = new DatabaseManager(plugin);
    plugin.db.init();
    List<Delivery> rows = plugin.db.deliveries(id, false);
    assertEquals(1, rows.stream().filter(d -> d.status.equals("UNCERTAIN")).count());
    assertEquals(1, rows.stream().filter(d -> d.status.equals("PENDING")).count());
  }

  @Test
  void rewardExceptionIsRetainedForReview() throws Exception {
    start();
    create("FAIL", 1, 1);
    plugin.throwOnDispatch = true;
    UUID id = UUID.randomUUID();
    assertEquals(RedemptionResult.SUCCESS, plugin.manager.redeemCode(id, "FAIL"));
    await(
        () -> plugin.db.deliveries(id, false).stream().anyMatch(d -> d.status.equals("UNCERTAIN")));
    assertEquals(1, plugin.db.getRedeemCode("FAIL").getCurrentGlobalUses());
    assertEquals(0, plugin.dispatched.get());
  }

  @Test
  void offlineDeliveryIsAvailableInInboxOnReturn() throws Exception {
    start();
    create("OFFLINE", 1, 1);
    UUID id = UUID.randomUUID();
    claim(id, "OFFLINE");
    plugin.online = false;
    plugin.manager.deliverPending(id);
    await(() -> !plugin.db.deliveries(id, false).get(0).status.equals("RUNNING"));
    plugin.online = true;
    await(
        () -> {
          plugin.manager.deliverPending(id);
          return plugin.db.deliveries(id, false).get(0).status.equals("DELIVERED");
        });
    assertEquals(1, plugin.dispatched.get());
  }

  @Test
  void templatesAndExportsRoundTrip() throws Exception {
    start();
    RedeemCode code = create("CSV", 10, 1);
    assertTrue(plugin.db.saveTemplate("welcome", code));
    assertNotNull(plugin.manager.fromTemplate("welcome", "COPY"));
    assertEquals(0, plugin.db.getRedeemCode("COPY").getCurrentGlobalUses());
    String csv = new String(Files.readAllBytes(plugin.db.exportCodes()), StandardCharsets.UTF_8);
    assertTrue(csv.contains("CSV"));
    assertTrue(csv.contains("COPY"));
  }

  @Test
  void invalidGenerationCannotCreateUnlimitedOrOverflowedCodes() {
    start();
    assertThrows(
        IllegalArgumentException.class,
        () -> plugin.manager.generateCode("BAD", -1, 1, 0, "", Arrays.asList("say hi")));
    assertThrows(
        ArithmeticException.class,
        () ->
            plugin.manager.generateCode(
                "OVERFLOW", 1, 1, Long.MAX_VALUE, "", Arrays.asList("say hi")));
    assertThrows(
        IllegalArgumentException.class,
        () -> plugin.manager.generateBatch(1001, "X", 1, 1, 0, "", Arrays.asList("say hi")));
    assertTrue(plugin.db.getAllCodes().isEmpty());
  }

  @Test
  void semanticVersionComparisonDoesNotDowngrade() {
    assertTrue(UpdateService.newer("2.10.0", "2.9.9"));
    assertTrue(UpdateService.newer("2.0.0", "2.0.0-rc.1"));
    assertFalse(UpdateService.newer("1.1.0", "2.0.0"));
    assertFalse(UpdateService.newer("2.0.0-beta.1", "2.0.0"));
    assertFalse(UpdateService.newer("bad", "2.0.0"));
  }

  @Test
  void restApiRejectsQueryTokensDuplicatesAndOversizedInput() throws Exception {
    start();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/api/generate", new GenerateHandler(plugin));
    server.createContext("/api/v2/", new V2Handler(plugin));
    server.start();
    try {
      String base = "http://127.0.0.1:" + server.getAddress().getPort();
      String body = "{\"code\":\"API\",\"commands\":[\"say hi\"]}";
      assertEquals(401, request(base + "/api/generate?token=" + Fake.TOKEN, "POST", body, false));
      assertEquals(
          400,
          request(
              base + "/api/generate",
              "POST",
              "{\"code\":\"BADINT\",\"maxGlobalUses\":4294967296,\"commands\":[\"say hi\"]}",
              true));
      assertEquals(
          400,
          request(
              base + "/api/generate", "POST", "{\"code\":null,\"commands\":[\"say hi\"]}", true));
      assertEquals(201, request(base + "/api/generate", "POST", body, true));
      assertEquals(409, request(base + "/api/generate", "POST", body, true));
      assertEquals(400, request(base + "/api/generate", "POST", "not json", true));
      assertEquals(
          413,
          request(
              base + "/api/generate",
              "POST",
              String.join("", Collections.nCopies(70000, "x")),
              true));
      assertEquals(200, request(base + "/api/v2/stats", "GET", null, true));
      assertEquals(1, plugin.db.getAllCodes().size());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void laterRewardWaitsForEarlierCommandResolution() {
    start();
    plugin.manager.generateCode("ORDER", 1, 1, 0, "", Arrays.asList("say first", "say second"));
    UUID id = UUID.randomUUID();
    claim(id, "ORDER");
    List<Delivery> eligible = plugin.db.deliveries(id, true);
    assertEquals(1, eligible.size());
    String first = eligible.get(0).id;
    assertTrue(plugin.db.beginDelivery(first));
    plugin.db.finishDelivery(first, "UNCERTAIN", "review needed");
    assertTrue(plugin.db.deliveries(id, true).isEmpty());
    assertTrue(plugin.db.retryDelivery(first));
    assertTrue(plugin.db.beginDelivery(first));
    plugin.db.finishDelivery(first, "DELIVERED", "");
    assertEquals("say second", plugin.db.deliveries(id, true).get(0).command);
  }

  @Test
  void dailyRewardsAreOptionalAndCanOnlyBeClaimedOncePerUtcDay() throws Exception {
    start();
    UUID id = UUID.randomUUID();
    assertThrows(IllegalArgumentException.class, () -> plugin.manager.daily(id));
    plugin.dailyEnabled = true;
    assertEquals(RedemptionResult.SUCCESS, plugin.manager.daily(id));
    assertEquals(RedemptionResult.PLAYER_LIMIT_REACHED, plugin.manager.daily(id));
    assertEquals(1, plugin.manager.dailyStreak(id));
    await(() -> plugin.dispatched.get() == 1);
  }

  @Test
  void previewsDoNotChangeUsageAndTemplateKeepsDescription() {
    start();
    RedeemCode c = create("PREVIEW", 5, 1);
    plugin.db.edit("PREVIEW", "preview", "Five diamonds");
    c = plugin.db.getRedeemCode("PREVIEW");
    assertEquals(0, c.getCurrentGlobalUses());
    assertEquals("Five diamonds", c.getPreview());
    plugin.db.saveTemplate("gift", c);
    plugin.manager.fromTemplate("gift", "NEWGIFT");
    assertEquals("Five diamonds", plugin.db.getRedeemCode("NEWGIFT").getPreview());
  }

  @Test
  void clonedCodesAreInsertedWithRestrictionsAlreadyApplied() {
    start();
    create("RESTRICTED", 5, 1);
    UUID recipient = UUID.randomUUID();
    plugin.db.edit("RESTRICTED", "recipient", recipient.toString());
    plugin.db.edit("RESTRICTED", "server_scope", "private");
    plugin.db.setPaused("RESTRICTED", true);
    plugin.manager.cloneCode("RESTRICTED", "CLONE");
    RedeemCode copy = plugin.db.getRedeemCode("CLONE");
    assertTrue(copy.isPaused());
    assertEquals("private", copy.getServerScope());
    assertEquals(recipient.toString(), copy.getRecipient());
    assertEquals(0, copy.getCurrentGlobalUses());
  }

  @Test
  void detailedResultContainsCommittedRemainingCount() {
    start();
    create("REMAIN", 1, 1);
    Claim claim = plugin.manager.redeemDetailed(UUID.randomUUID(), "REMAIN");
    assertEquals(RedemptionResult.SUCCESS, claim.result);
    assertEquals(1, claim.code.getCurrentGlobalUses());
    assertEquals(0, claim.code.getMaxGlobalUses() - claim.code.getCurrentGlobalUses());
  }

  static int request(String url, String method, String body, boolean auth) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setRequestMethod(method);
    c.setConnectTimeout(5000);
    c.setReadTimeout(5000);
    if (auth) c.setRequestProperty("Authorization", "Bearer " + Fake.TOKEN);
    if (body != null) {
      c.setDoOutput(true);
      try (OutputStream out = c.getOutputStream()) {
        out.write(body.getBytes(StandardCharsets.UTF_8));
      }
    }
    try {
      return c.getResponseCode();
    } finally {
      c.disconnect();
    }
  }

  interface Condition {
    boolean check() throws Exception;
  }

  static void await(Condition condition) throws Exception {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
    while (System.nanoTime() < end) {
      if (condition.check()) return;
      Thread.sleep(10);
    }
    fail("Timed out waiting for delivery");
  }

  public static class Fake implements UniRedeemPlugin, AutoCloseable {
    static final String TOKEN = "0123456789abcdef0123456789abcdef";
    final Path folder;
    final ExecutorService workers = Executors.newCachedThreadPool();
    final AtomicInteger dispatched = new AtomicInteger();
    public DatabaseManager db;
    public RedeemManager manager;
    volatile boolean online = true, throwOnDispatch;
    boolean dailyEnabled;

    public Fake(Path folder) {
      this.folder = folder;
    }

    public UniRedeemPlatform getPlatform() {
      return UniRedeemPlatform.BUKKIT;
    }

    public Logger getLogger() {
      return Logger.getLogger("UniRedeem-test");
    }

    public File getDataFolder() {
      return folder.toFile();
    }

    public DatabaseManager getDatabaseManager() {
      return db;
    }

    public RedeemManager getRedeemManager() {
      return manager;
    }

    public void runTaskAsync(Runnable task) {
      workers.submit(task);
    }

    public void runTaskSync(Runnable task) {
      task.run();
    }

    public void executeConsoleCommand(String command) {
      dispatched.incrementAndGet();
    }

    public void executePlayerCommand(UUID player, String command) {
      dispatched.incrementAndGet();
    }

    public void executeProxyCommand(String command) {
      dispatched.incrementAndGet();
    }

    public boolean hasPermission(UUID player, String permission) {
      return true;
    }

    public String getPlayerName(UUID player) {
      return "Tester";
    }

    public String getPlayerIp(UUID player) {
      return "127.0.0.1";
    }

    public int getPlayerPing(UUID player) {
      return 1;
    }

    public boolean isPlayerOnline(UUID player) {
      return online;
    }

    public String getConfigString(String path, String fallback) {
      if (path.equals("api.secret-token")) return TOKEN;
      return path.equals("server-name") ? "test" : fallback;
    }

    public int getConfigInt(String path, int fallback) {
      return path.equals("general.cooldown-seconds") ? 0 : fallback;
    }

    public boolean getConfigBoolean(String path, boolean fallback) {
      return path.equals("daily.enabled") && dailyEnabled;
    }

    public List<String> getConfigStringList(String path) {
      return path.equals("daily.commands")
          ? Arrays.asList("say daily reward")
          : Collections.emptyList();
    }

    public String getMessage(String path, String fallback) {
      return fallback;
    }

    public CompletableFuture<Boolean> dispatchReward(UUID id, String command) {
      if (throwOnDispatch) {
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        f.completeExceptionally(new IllegalStateException("simulated failure"));
        return f;
      }
      if (!online) return CompletableFuture.completedFuture(false);
      dispatched.incrementAndGet();
      return CompletableFuture.completedFuture(true);
    }

    public void close() {
      workers.shutdown();
      try {
        workers.awaitTermination(5, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      workers.shutdownNow();
      if (db != null) db.close();
    }
  }
}
