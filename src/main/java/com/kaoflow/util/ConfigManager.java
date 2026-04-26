package com.kaoflow.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/**
 * Singleton configuration manager.
 * Loads config.properties from the working directory (or classpath fallback).
 * Supports runtime reload and saving updated values back to disk.
 */
public class ConfigManager {

    private static final Logger log = LoggerFactory.getLogger(ConfigManager.class);
    private static final String CONFIG_FILE = "config.properties";
    private static final Path   CONFIG_PATH = Paths.get(CONFIG_FILE);

    private static ConfigManager instance;
    private final Properties props = new Properties();

    private ConfigManager() {
        load();
    }

    public static synchronized ConfigManager getInstance() {
        if (instance == null) instance = new ConfigManager();
        return instance;
    }

    private void load() {
        // Priority 1: file next to the jar / working directory
        if (Files.exists(CONFIG_PATH)) {
            try (InputStream is = Files.newInputStream(CONFIG_PATH)) {
                props.load(is);
                log.info("Config loaded from {}", CONFIG_PATH.toAbsolutePath());
                return;
            } catch (IOException e) {
                log.warn("Failed to load external config: {}", e.getMessage());
            }
        }
        // Priority 2: classpath (bundled defaults)
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(CONFIG_FILE)) {
            if (is != null) {
                props.load(is);
                log.info("Config loaded from classpath resource");
            } else {
                log.warn("config.properties not found — using defaults");
            }
        } catch (IOException e) {
            log.error("Failed to load classpath config: {}", e.getMessage());
        }
    }

    public void reload() {
        props.clear();
        load();
    }

    public void save() {
        try (OutputStream os = Files.newOutputStream(CONFIG_PATH)) {
            props.store(os, "kaoFlow Configuration");
            log.info("Config saved to {}", CONFIG_PATH.toAbsolutePath());
        } catch (IOException e) {
            log.error("Failed to save config: {}", e.getMessage());
        }
    }

    public String get(String key) {
        return props.getProperty(key);
    }

    public String get(String key, String defaultValue) {
        return props.getProperty(key, defaultValue);
    }

    public int getInt(String key, int defaultValue) {
        String v = props.getProperty(key);
        if (v == null) return defaultValue;
        try { return Integer.parseInt(v.trim()); } catch (NumberFormatException e) { return defaultValue; }
    }

    public long getLong(String key, long defaultValue) {
        String v = props.getProperty(key);
        if (v == null) return defaultValue;
        try { return Long.parseLong(v.trim()); } catch (NumberFormatException e) { return defaultValue; }
    }

    public double getDouble(String key, double defaultValue) {
        String v = props.getProperty(key);
        if (v == null) return defaultValue;
        try { return Double.parseDouble(v.trim()); } catch (NumberFormatException e) { return defaultValue; }
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String v = props.getProperty(key);
        if (v == null) return defaultValue;
        return "true".equalsIgnoreCase(v.trim()) || "1".equals(v.trim()) || "yes".equalsIgnoreCase(v.trim());
    }

    public void set(String key, String value) {
        props.setProperty(key, value);
    }

    // Convenience accessors
    public String getDbHost()     { return get("db.host", "localhost"); }
    public int    getDbPort()     { return getInt("db.port", 3306); }
    public String getDbName()     { return get("db.name", "kaoflow"); }
    public String getDbUser()     { return get("db.username", "root"); }
    public String getDbPassword() { return get("db.password", ""); }
    public int    getDbPoolSize() { return getInt("db.pool.size", 10); }

    public String getBotToken()    { return get("bot.token", ""); }
    public String getBotUsername() { return get("bot.username", ""); }

    public long[] getAdminIds() {
        String raw = get("bot.admin.ids", "");
        if (raw.isBlank()) return new long[0];
        String[] parts = raw.split("[,;\\s]+");
        long[] ids = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { ids[i] = Long.parseLong(parts[i].trim()); } catch (NumberFormatException ignored) {}
        }
        return ids;
    }

    public String getBinanceWsUrl()   { return get("binance.ws.url", "wss://stream.binance.com:9443/stream"); }
    public String getBinanceRestUrl() { return get("binance.rest.url", "https://api.binance.com/api/v3"); }

    public String[] getActivePairs() {
        String raw = get("pairs", "BTCUSDT,ETHUSDT,SOLUSDT");
        return raw.split("[,\\s]+");
    }

    public String getExportDir() { return get("export.dir", "exports"); }
}
