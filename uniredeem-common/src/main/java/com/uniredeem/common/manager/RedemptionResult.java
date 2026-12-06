// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.manager;

public enum RedemptionResult {
  SUCCESS,
  CODE_NOT_FOUND,
  CODE_EXPIRED,
  GLOBAL_LIMIT_REACHED,
  PLAYER_LIMIT_REACHED,
  NO_PERMISSION,
  DATABASE_ERROR,
  PLAYER_OFFLINE,
  COOLDOWN_ACTIVE,
  IP_LIMIT_REACHED,
  CODE_PAUSED,
  NOT_STARTED,
  WRONG_SERVER,
  WRONG_RECIPIENT;
}
