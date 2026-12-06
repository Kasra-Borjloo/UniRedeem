// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.update;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.*;
import com.uniredeem.common.CoreIntegrationTest.Fake;
import com.uniredeem.common.database.DatabaseManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class UpdateServiceTest {
  @TempDir Path temp;
  Fake plugin;
  byte[] jar;
  String metadata;

  @BeforeEach
  void setup() throws Exception {
    Path plugins = temp.resolve("plugins");
    Files.createDirectories(plugins);
    Files.write(plugins.resolve("UniRedeem.jar"), "old plugin".getBytes(StandardCharsets.UTF_8));
    Path data = plugins.resolve("UniRedeem");
    Files.createDirectories(data);
    plugin =
        new Fake(data) {
          @Override
          public File getPluginFile() {
            return plugins.resolve("UniRedeem.jar").toFile();
          }

          @Override
          public File getUpdateDirectory() {
            return plugins.resolve("update").toFile();
          }

          @Override
          public String getGameVersion() {
            return "26.3";
          }
        };
    plugin.db = new DatabaseManager(plugin);
    plugin.db.init();
    jar = artifact(52);
    metadata =
        metadata(
            "https://cdn.modrinth.com/data/lbC58Iai/versions/test/plugin.jar", hash(jar), "26.3");
  }

  @AfterEach
  void close() {
    plugin.close();
  }

  byte[] artifact(int major) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (JarOutputStream out = new JarOutputStream(bytes)) {
      out.putNextEntry(new JarEntry("com/uniredeem/bukkit/BukkitUniRedeem.class"));
      DataOutputStream data = new DataOutputStream(out);
      data.writeInt(0xCAFEBABE);
      data.writeShort(0);
      data.writeShort(major);
      out.closeEntry();
    }
    return bytes.toByteArray();
  }

  String hash(byte[] bytes) throws Exception {
    StringBuilder out = new StringBuilder();
    for (byte b : MessageDigest.getInstance("SHA-512").digest(bytes))
      out.append(String.format(Locale.ROOT, "%02x", b & 255));
    return out.toString();
  }

  String metadata(String url, String checksum, String game) {
    JsonObject v = new JsonObject();
    v.addProperty("version_number", "2.1.0");
    v.addProperty("version_type", "release");
    JsonArray loaders = new JsonArray();
    loaders.add("paper");
    v.add("loaders", loaders);
    JsonArray games = new JsonArray();
    games.add(game);
    v.add("game_versions", games);
    JsonObject file = new JsonObject();
    file.addProperty("primary", true);
    file.addProperty("url", url);
    file.addProperty("size", jar.length);
    JsonObject hashes = new JsonObject();
    hashes.addProperty("sha512", checksum);
    file.add("hashes", hashes);
    JsonArray files = new JsonArray();
    files.add(file);
    v.add("files", files);
    JsonArray versions = new JsonArray();
    versions.add(v);
    return versions.toString();
  }

  UpdateService service() {
    return new UpdateService(
        plugin,
        url ->
            new HttpURLConnection(url) {
              @Override
              public void connect() {}

              @Override
              public void disconnect() {}

              @Override
              public boolean usingProxy() {
                return false;
              }

              @Override
              public InputStream getInputStream() {
                return new ByteArrayInputStream(
                    url.getHost().equals("api.modrinth.com")
                        ? metadata.getBytes(StandardCharsets.UTF_8)
                        : jar);
              }
            });
  }

  @Test
  void stagesVerifiedJarWithoutTouchingRunningPlugin() throws Exception {
    UpdateService updates = service();
    updates.check();
    assertEquals("2.1.0", updates.availableVersion());
    assertTrue(updates.stage().contains("Restart"));
    assertArrayEquals(
        jar, Files.readAllBytes(plugin.getUpdateDirectory().toPath().resolve("UniRedeem.jar")));
    assertEquals(
        "old plugin",
        new String(Files.readAllBytes(plugin.getPluginFile().toPath()), StandardCharsets.UTF_8));
    try (java.util.stream.Stream<Path> files =
        Files.list(plugin.getDataFolder().toPath().resolve("backups"))) {
      assertEquals(2, files.count());
    }
  }

  @Test
  void badChecksumNeverStagesAnUpdate() throws Exception {
    metadata =
        metadata(
            "https://cdn.modrinth.com/data/lbC58Iai/versions/test/plugin.jar",
            String.join("", Collections.nCopies(128, "0")),
            "26.3");
    assertThrows(IOException.class, () -> service().stage());
    assertFalse(Files.exists(plugin.getUpdateDirectory().toPath()));
  }

  @Test
  void foreignDownloadOriginIsRejected() throws Exception {
    metadata = metadata("https://example.com/plugin.jar", hash(jar), "26.3");
    assertThrows(IOException.class, () -> service().stage());
  }

  @Test
  void incompatibleGameIsNotOffered() {
    metadata =
        metadata(
            "https://cdn.modrinth.com/data/lbC58Iai/versions/test/plugin.jar",
            "irrelevant",
            "1.20.4");
    UpdateService updates = service();
    updates.check();
    assertNull(updates.availableVersion());
  }

  @Test
  void incompatibleJavaIsRejectedBeforeReplacingFiles() throws Exception {
    jar = artifact(99);
    metadata =
        metadata(
            "https://cdn.modrinth.com/data/lbC58Iai/versions/test/plugin.jar", hash(jar), "26.3");
    assertThrows(IOException.class, () -> service().stage());
    assertFalse(Files.exists(plugin.getUpdateDirectory().toPath()));
  }
}
