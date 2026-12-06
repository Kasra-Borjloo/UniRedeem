// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.model;

public final class Delivery {
  public final String id, code, command, status, error;
  public final long createdAt;

  public Delivery(
      String id, String code, String command, String status, String error, long createdAt) {
    this.id = id;
    this.code = code;
    this.command = command;
    this.status = status;
    this.error = error;
    this.createdAt = createdAt;
  }
}
