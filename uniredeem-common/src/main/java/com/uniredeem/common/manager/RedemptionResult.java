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
    IP_LIMIT_REACHED;

}

