package com.kyrox.farmshop.service;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Persistent single-use token ledger. A token is reserved before a build starts. */
public final class ToolLedger {
    private enum State { ISSUED, RESERVED }

    private record Entry(UUID owner, String farmId, State state) { }

    private final JavaPlugin plugin;
    private final File file;
    private final Map<UUID, Entry> entries = new HashMap<>();

    public ToolLedger(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "tool-ledger.yml");
        load();
    }

    public synchronized void load() {
        entries.clear();
        if (!file.isFile()) {
            return;
        }
        boolean staleReservations = false;
        FileConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("tokens");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                UUID owner = UUID.fromString(section.getString(key + ".owner", ""));
                String farm = section.getString(key + ".farm", "");
                State state = State.valueOf(section.getString(key + ".state", "ISSUED"));
                // Active builds do not survive a full plugin/server restart.
                // Keeping their reserved token would only leak ledger entries;
                // removing it also keeps any copied stale item permanently invalid.
                if (state == State.RESERVED) {
                    staleReservations = true;
                    continue;
                }
                entries.put(id, new Entry(owner, farm, state));
            } catch (IllegalArgumentException | NullPointerException ignored) {
                plugin.getLogger().warning("Ignoring malformed tool ledger entry: " + key);
            }
        }
        if (staleReservations) save();
    }

    public synchronized void issue(UUID id, UUID owner, String farmId) {
        entries.put(id, new Entry(owner, farmId, State.ISSUED));
        save();
    }

    public synchronized boolean isIssued(UUID id, UUID owner, String farmId) {
        Entry entry = entries.get(id);
        return entry != null && entry.state == State.ISSUED
                && entry.owner.equals(owner) && entry.farmId.equalsIgnoreCase(farmId);
    }

    public synchronized boolean reserve(UUID id, UUID owner, String farmId) {
        Entry entry = entries.get(id);
        if (entry == null || entry.state != State.ISSUED
                || !entry.owner.equals(owner) || !entry.farmId.equalsIgnoreCase(farmId)) {
            return false;
        }
        entries.put(id, new Entry(entry.owner, entry.farmId, State.RESERVED));
        save();
        return true;
    }

    public synchronized void release(UUID id, UUID owner, String farmId) {
        Entry entry = entries.get(id);
        if (entry != null && entry.state == State.RESERVED
                && entry.owner.equals(owner) && entry.farmId.equalsIgnoreCase(farmId)) {
            entries.put(id, new Entry(owner, farmId, State.ISSUED));
            save();
        }
    }

    /** Permanently consumes the reservation after a build finishes or is cancelled. */
    public synchronized boolean consume(UUID id, UUID owner, String farmId) {
        Entry entry = entries.get(id);
        if (entry == null || entry.state != State.RESERVED
                || !entry.owner.equals(owner) || !entry.farmId.equalsIgnoreCase(farmId)) {
            return false;
        }
        entries.remove(id);
        save();
        return true;
    }

    public synchronized void revoke(UUID id, UUID owner, String farmId) {
        Entry entry = entries.get(id);
        if (entry != null && entry.state == State.ISSUED
                && entry.owner.equals(owner) && entry.farmId.equalsIgnoreCase(farmId)) {
            entries.remove(id);
            save();
        }
    }

    /** Atomically transfers an unused deployer to the player who picked it up. */
    public synchronized boolean transfer(UUID id, UUID from, UUID to, String farmId) {
        if (from == null || to == null || from.equals(to)) return from != null && from.equals(to);
        Entry entry = entries.get(id);
        if (entry == null || entry.state != State.ISSUED
                || !entry.owner.equals(from) || !entry.farmId.equalsIgnoreCase(farmId)) {
            return false;
        }
        entries.put(id, new Entry(to, entry.farmId, State.ISSUED));
        save();
        return true;
    }

    public synchronized int size() { return entries.size(); }

    public synchronized void save() {
        FileConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Entry> entry : entries.entrySet()) {
            String path = "tokens." + entry.getKey();
            yaml.set(path + ".owner", entry.getValue().owner.toString());
            yaml.set(path + ".farm", entry.getValue().farmId);
            yaml.set(path + ".state", entry.getValue().state.name());
        }
        try {
            yaml.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save tool ledger: " + exception.getMessage());
        }
    }
}
