// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.update;

import com.google.gson.*;
import com.uniredeem.common.UniRedeemPlatform;
import com.uniredeem.common.UniRedeemPlugin;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;

/** Downloads are staged, verified and never loaded into the running classloader. */
public final class UpdateService {
  private static final String PROJECT = "lbC58Iai";
  private final UniRedeemPlugin plugin;
  private final java.util.function.Function<URL, HttpURLConnection> transport;
  private volatile JsonObject release;
  private volatile String status = "No update check completed yet";

  public UpdateService(UniRedeemPlugin plugin) {
    this(plugin, null);
  }

  UpdateService(
      UniRedeemPlugin plugin, java.util.function.Function<URL, HttpURLConnection> transport) {
    this.plugin = plugin;
    this.transport = transport;
  }

  public String status() {
    return status;
  }

  public String availableVersion() {
    return release == null ? null : release.get("version_number").getAsString();
  }

  public synchronized void check() {
    try {
      HttpURLConnection connection =
          connect(new URL("https://api.modrinth.com/v2/project/" + PROJECT + "/version"));
      JsonArray versions;
      try (InputStream in = connection.getInputStream()) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        copy(in, body, 4 * 1024 * 1024);
        versions =
            JsonParser.parseString(new String(body.toByteArray(), StandardCharsets.UTF_8))
                .getAsJsonArray();
      } finally {
        connection.disconnect();
      }
      String loader =
          plugin.getPlatform() == UniRedeemPlatform.BUKKIT
              ? "paper"
              : plugin.getPlatform() == UniRedeemPlatform.VELOCITY ? "velocity" : "bungeecord";
      JsonObject candidate = null;
      for (JsonElement item : versions) {
        JsonObject v = item.getAsJsonObject();
        if (!"release".equals(v.get("version_type").getAsString())
            || !newer(v.get("version_number").getAsString(), plugin.getPluginVersion())) continue;
        boolean supported = contains(v.getAsJsonArray("loaders"), loader);
        if (plugin.getPlatform() == UniRedeemPlatform.BUKKIT)
          supported =
              supported
                  || contains(v.getAsJsonArray("loaders"), "spigot")
                  || contains(v.getAsJsonArray("loaders"), "bukkit");
        if (!supported) continue;
        String game = plugin.getGameVersion();
        if (!game.isEmpty() && !contains(v.getAsJsonArray("game_versions"), game)) continue;
        if (candidate == null
            || newer(
                v.get("version_number").getAsString(),
                candidate.get("version_number").getAsString())) candidate = v;
      }
      release = candidate;
      status =
          candidate == null
              ? "You are up to date (compatible stable releases)"
              : "Update available: " + candidate.get("version_number").getAsString();
    } catch (Exception e) {
      status = "Could not reach Modrinth; current plugin is unchanged";
      plugin.getLogger().fine("Update check: " + e.getClass().getSimpleName());
    }
  }

  private boolean contains(JsonArray array, String value) {
    if (array != null)
      for (JsonElement item : array) if (value.equalsIgnoreCase(item.getAsString())) return true;
    return false;
  }

  public static boolean newer(String candidate, String current) {
    if (!candidate.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9.-]+)?")
        || !current.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9.-]+)?")) return false;
    String[] x = candidate.split("-", 2), y = current.split("-", 2);
    String[] a = x[0].split("\\."), b = y[0].split("\\.");
    for (int i = 0; i < 3; i++) {
      int cmp = new java.math.BigInteger(a[i]).compareTo(new java.math.BigInteger(b[i]));
      if (cmp != 0) return cmp > 0;
    }
    return x.length == 1 && y.length > 1;
  }

  private HttpURLConnection connect(URL url) throws IOException {
    if (transport != null) return transport.apply(url);
    HttpURLConnection c = (HttpURLConnection) url.openConnection();
    c.setInstanceFollowRedirects(false);
    c.setConnectTimeout(8000);
    c.setReadTimeout(15000);
    c.setRequestProperty(
        "User-Agent", "UniRedeem/" + plugin.getPluginVersion() + " (Modrinth lbC58Iai)");
    c.setRequestProperty("Accept", "application/json");
    return c;
  }

  private static void copy(InputStream in, OutputStream out, long limit) throws IOException {
    byte[] buffer = new byte[16384];
    long total = 0;
    int n;
    while ((n = in.read(buffer)) != -1) {
      total += n;
      if (total > limit) throw new IOException("Download exceeds size limit");
      out.write(buffer, 0, n);
    }
  }

  public synchronized String stage() throws Exception {
    if (release == null) check();
    if (release == null) return status;
    JsonObject selected = null;
    for (JsonElement f : release.getAsJsonArray("files")) {
      JsonObject file = f.getAsJsonObject();
      if (file.has("primary") && file.get("primary").getAsBoolean()) {
        selected = file;
        break;
      }
    }
    if (selected == null) throw new IOException("Release has no primary file");
    URL url = new URL(selected.get("url").getAsString());
    if (!url.getProtocol().equals("https")
        || !url.getHost().equals("cdn.modrinth.com")
        || !url.getPath().startsWith("/data/" + PROJECT + "/"))
      throw new IOException("Unexpected download origin");
    String expected = selected.getAsJsonObject("hashes").get("sha512").getAsString();
    if (!expected.matches("[0-9a-fA-F]{128}")) throw new IOException("Release hash is missing");
    Path own = plugin.getPluginFile().toPath().toAbsolutePath();
    if (!Files.isRegularFile(own) || !own.toString().endsWith(".jar"))
      throw new IOException("Updater requires an installed plugin JAR");
    Path temp = Files.createTempFile(plugin.getDataFolder().toPath(), "update-", ".part");
    try {
      HttpURLConnection connection = connect(url);
      try (InputStream in = connection.getInputStream();
          OutputStream out = Files.newOutputStream(temp)) {
        copy(in, out, 128L * 1024 * 1024);
      } finally {
        connection.disconnect();
      }
      MessageDigest digest = MessageDigest.getInstance("SHA-512");
      try (InputStream in = Files.newInputStream(temp)) {
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) != -1) digest.update(b, 0, n);
      }
      StringBuilder actual = new StringBuilder();
      for (byte b : digest.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
      if (!MessageDigest.isEqual(
          actual.toString().getBytes(StandardCharsets.US_ASCII),
          expected.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII)))
        throw new IOException("SHA-512 mismatch; update discarded");
      if (selected.has("size") && Files.size(temp) != selected.get("size").getAsLong())
        throw new IOException("File size mismatch");
      try (JarFile jar = new JarFile(temp.toFile())) {
        String main =
            "com/uniredeem/"
                + (plugin.getPlatform() == UniRedeemPlatform.BUKKIT
                    ? "bukkit/Bukkit"
                    : plugin.getPlatform() == UniRedeemPlatform.VELOCITY
                        ? "velocity/Velocity"
                        : "bungee/Bungee")
                + "UniRedeem.class";
        if (jar.getEntry(main) == null)
          throw new IOException("Release is missing this platform's entry point");
        try (DataInputStream in = new DataInputStream(jar.getInputStream(jar.getEntry(main)))) {
          if (in.readInt() != 0xCAFEBABE) throw new IOException("Invalid class file");
          in.readUnsignedShort();
          int required = in.readUnsignedShort() - 44;
          String runtime = System.getProperty("java.specification.version");
          int java = Integer.parseInt(runtime.startsWith("1.") ? runtime.substring(2) : runtime);
          if (required > java)
            throw new IOException("Update requires Java " + required + "; current Java is " + java);
        }
      }
      plugin.getDatabaseManager().backup();
      Path backups = plugin.getDataFolder().toPath().resolve("backups");
      Files.createDirectories(backups);
      Files.copy(
          own,
          backups.resolve(
              "plugin-" + plugin.getPluginVersion() + "-" + System.currentTimeMillis() + ".jar"));
      Path staged;
      if (plugin.getPlatform() == UniRedeemPlatform.BUKKIT) {
        Path update = plugin.getUpdateDirectory().toPath();
        Files.createDirectories(update);
        staged = update.resolve(own.getFileName());
      } else staged = own.resolveSibling(own.getFileName() + ".pending");
      Files.move(temp, staged, StandardCopyOption.REPLACE_EXISTING);
      if (plugin.getPlatform() != UniRedeemPlatform.BUKKIT)
        Files.write(
            staged.resolveSibling(staged.getFileName() + ".sha512"),
            expected.getBytes(StandardCharsets.US_ASCII));
      status =
          "Verified "
              + availableVersion()
              + " staged. "
              + (plugin.getPlatform() == UniRedeemPlatform.BUKKIT
                  ? "Restart the server to apply it."
                  : "Restart with the supplied UniRedeem start script to apply it.");
      return status;
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}
