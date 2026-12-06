// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.model;

import com.uniredeem.common.manager.RedemptionResult;

public final class Claim {
  public final RedemptionResult result;
  public final RedeemCode code;

  public Claim(RedemptionResult result, RedeemCode code) {
    this.result = result;
    this.code = code;
  }
}
