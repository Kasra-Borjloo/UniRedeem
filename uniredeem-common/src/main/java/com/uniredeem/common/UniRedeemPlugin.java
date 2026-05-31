package com.uniredeem.common;

import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import java.io.File;
import java.util.UUID;
import java.util.logging.Logger;

public interface UniRedeemPlugin {
    
    UniRedeemPlatform getPlatform();
    
    Logger getLogger();
    
    File getDataFolder();
    
    DatabaseManager getDatabaseManager();
    
    RedeemManager getRedeemManager();
    
    void runTaskAsync(Runnable runnable);
    
    void runTaskSync(Runnable runnable);
    
    void executeConsoleCommand(String command);
    
    void executePlayerCommand(UUID playerUuid, String command);
    
    void executeProxyCommand(String command);
    
    boolean hasPermission(UUID playerUuid, String permission);
    
    String getPlayerName(UUID playerUuid);
    
    String getPlayerIp(UUID playerUuid);
    
    int getPlayerPing(UUID playerUuid);
    
    boolean isPlayerOnline(UUID playerUuid);
    
    String getConfigString(String path, String def);
    
    int getConfigInt(String path, int def);
    
    boolean getConfigBoolean(String path, boolean def);
    
    java.util.List<String> getConfigStringList(String path);
    
    String getMessage(String path, String def);
}
