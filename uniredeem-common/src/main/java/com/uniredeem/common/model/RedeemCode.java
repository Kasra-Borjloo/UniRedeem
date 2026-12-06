// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.model;

import java.util.List;

public class RedeemCode {
  private final String code;
  private final int maxGlobalUses;
  private int currentGlobalUses;
  private final int maxUsesPerPlayer;
  private final long expiryTime; // Timestamp in milliseconds, -1 for never
  private final String permission; // Permission node, empty/null for none
  private final List<String> commands; // Commands to run
  private String campaign = "";
  private String preview = "";
  private boolean paused;
  private long startsAt;
  private String serverScope = "";
  private String recipient = "";

  public RedeemCode(
      String code,
      int maxGlobalUses,
      int currentGlobalUses,
      int maxUsesPerPlayer,
      long expiryTime,
      String permission,
      List<String> commands) {
    this.code = code;
    this.maxGlobalUses = maxGlobalUses;
    this.currentGlobalUses = currentGlobalUses;
    this.maxUsesPerPlayer = maxUsesPerPlayer;
    this.expiryTime = expiryTime;
    this.permission = permission;
    this.commands = commands;
  }

  public String getCode() {
    return code;
  }

  public int getMaxGlobalUses() {
    return maxGlobalUses;
  }

  public int getCurrentGlobalUses() {
    return currentGlobalUses;
  }

  public void setCurrentGlobalUses(int currentGlobalUses) {
    this.currentGlobalUses = currentGlobalUses;
  }

  public void incrementUses() {
    this.currentGlobalUses++;
  }

  public int getMaxUsesPerPlayer() {
    return maxUsesPerPlayer;
  }

  public long getExpiryTime() {
    return expiryTime;
  }

  public String getPermission() {
    return permission;
  }

  public List<String> getCommands() {
    return commands;
  }

  public boolean isExpired() {
    return expiryTime != -1 && System.currentTimeMillis() > expiryTime;
  }

  public boolean isGlobalLimitReached() {
    return maxGlobalUses > 0 && currentGlobalUses >= maxGlobalUses;
  }

  public boolean hasPermissionRequirement() {
    return permission != null && !permission.trim().isEmpty();
  }

  public String getPreview() {
    return preview == null ? "" : preview;
  }

  public void setPreview(String value) {
    preview = value == null ? "" : value;
  }

  public String getCampaign() {
    return campaign == null ? "" : campaign;
  }

  public void setCampaign(String value) {
    campaign = value == null ? "" : value;
  }

  public boolean isPaused() {
    return paused;
  }

  public void setPaused(boolean value) {
    paused = value;
  }

  public long getStartsAt() {
    return startsAt;
  }

  public void setStartsAt(long value) {
    startsAt = value;
  }

  public String getServerScope() {
    return serverScope == null ? "" : serverScope;
  }

  public void setServerScope(String value) {
    serverScope = value == null ? "" : value;
  }

  public String getRecipient() {
    return recipient == null ? "" : recipient;
  }

  public void setRecipient(String value) {
    recipient = value == null ? "" : value;
  }
}
