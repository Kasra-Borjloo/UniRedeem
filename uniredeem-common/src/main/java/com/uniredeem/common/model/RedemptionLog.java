// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.model;

import java.util.UUID;

public class RedemptionLog {
  private final int id;
  private final UUID playerUuid;
  private final String playerName;
  private final String code;
  private final long timestamp;

  public RedemptionLog(int id, UUID playerUuid, String playerName, String code, long timestamp) {
    this.id = id;
    this.playerUuid = playerUuid;
    this.playerName = playerName;
    this.code = code;
    this.timestamp = timestamp;
  }

  public int getId() {
    return id;
  }

  public UUID getPlayerUuid() {
    return playerUuid;
  }

  public String getPlayerName() {
    return playerName;
  }

  public String getCode() {
    return code;
  }

  public long getTimestamp() {
    return timestamp;
  }
}
