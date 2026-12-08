package dev.blessings;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Stores each player's blessing slots, curse and counters in their persistent data
 * container, so everything survives restarts without any extra files.
 */
public final class PlayerData {
    private static final String NONE = "none";

    private final NamespacedKey slot1Key;
    private final NamespacedKey slot2Key;
    private final NamespacedKey curseKey;
    private final NamespacedKey initKey;
    private final NamespacedKey bonusKey;
    private final NamespacedKey phantomReadyKey;

    public PlayerData(BlessingsPlugin plugin) {
        this.slot1Key = new NamespacedKey(plugin, "slot1");
        this.slot2Key = new NamespacedKey(plugin, "slot2");
        this.curseKey = new NamespacedKey(plugin, "curse");
        this.initKey = new NamespacedKey(plugin, "initialized");
        this.bonusKey = new NamespacedKey(plugin, "bloodthirst_bonus");
        this.phantomReadyKey = new NamespacedKey(plugin, "phantom_ready");
    }

    private NamespacedKey slotKey(int slot) {
        return slot == 1 ? slot1Key : slot2Key;
    }

    /** @param slot 1 or 2 */
    public Blessing get(Player p, int slot) {
        String v = p.getPersistentDataContainer().get(slotKey(slot), PersistentDataType.STRING);
        if (v == null || v.equals(NONE)) return null;
        return Blessing.fromId(v);
    }

    /** @param slot 1 or 2; pass null to empty the slot */
    public void set(Player p, int slot, Blessing b) {
        p.getPersistentDataContainer().set(slotKey(slot), PersistentDataType.STRING, b == null ? NONE : b.id);
    }

    /** Held blessings in slot order (0-2 entries). */
    public List<Blessing> held(Player p) {
        List<Blessing> list = new ArrayList<>(2);
        for (int s = 1; s <= 2; s++) {
            Blessing b = get(p, s);
            if (b != null) list.add(b);
        }
        return list;
    }

    public boolean has(Player p, Blessing b) {
        return get(p, 1) == b || get(p, 2) == b;
    }

    /** @return 1 or 2 for the first empty slot, or 0 if both are full */
    public int firstEmptySlot(Player p) {
        if (get(p, 1) == null) return 1;
        if (get(p, 2) == null) return 2;
        return 0;
    }

    public void clearBlessings(Player p) {
        set(p, 1, null);
        set(p, 2, null);
    }

    public Curse getCurse(Player p) {
        String v = p.getPersistentDataContainer().get(curseKey, PersistentDataType.STRING);
        if (v == null || v.equals(NONE)) return null;
        return Curse.fromId(v);
    }

    public void setCurse(Player p, Curse c) {
        p.getPersistentDataContainer().set(curseKey, PersistentDataType.STRING, c == null ? NONE : c.id);
    }

    public boolean isInitialized(Player p) {
        return p.getPersistentDataContainer().has(initKey, PersistentDataType.BYTE);
    }

    public void markInitialized(Player p) {
        p.getPersistentDataContainer().set(initKey, PersistentDataType.BYTE, (byte) 1);
    }

    /** Extra max health (in half-hearts) earned through Bloodthirst kills. */
    public double getBonusHp(Player p) {
        Double v = p.getPersistentDataContainer().get(bonusKey, PersistentDataType.DOUBLE);
        return v == null ? 0.0 : v;
    }

    public void setBonusHp(Player p, double hp) {
        p.getPersistentDataContainer().set(bonusKey, PersistentDataType.DOUBLE, Math.max(0.0, hp));
    }

    /** Epoch millis when Phantom's full invisibility is ready again (0 = ready). */
    public long getPhantomReady(Player p) {
        Long v = p.getPersistentDataContainer().get(phantomReadyKey, PersistentDataType.LONG);
        return v == null ? 0L : v;
    }

    public void setPhantomReady(Player p, long epochMillis) {
        p.getPersistentDataContainer().set(phantomReadyKey, PersistentDataType.LONG, epochMillis);
    }
}
