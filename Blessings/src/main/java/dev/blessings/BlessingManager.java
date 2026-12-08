package dev.blessings;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** All the gameplay rules live here. */
public final class BlessingManager {
    private final BlessingsPlugin plugin;
    private final PlayerData data;
    private final BlessingItems items;
    private final EffectManager effects;
    private final InvisibilityManager invis;

    public BlessingManager(BlessingsPlugin plugin, PlayerData data, BlessingItems items,
                           EffectManager effects, InvisibilityManager invis) {
        this.plugin = plugin;
        this.data = data;
        this.items = items;
        this.effects = effects;
        this.invis = invis;
    }

    // ------------------------------------------------------------------ rules helpers

    /** Rule: the Recklessness curse forbids holding the Vitality blessing. */
    public boolean canHold(Player p, Blessing b) {
        return !(b == Blessing.VITALITY && data.getCurse(p) == Curse.RECKLESSNESS);
    }

    public Blessing randomBlessing(Set<Blessing> excluded) {
        List<Blessing> pool = new ArrayList<>();
        for (Blessing b : Blessing.values()) {
            if (!excluded.contains(b)) pool.add(b);
        }
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    /**
     * Sets or clears a player's curse. Enforces the Recklessness/Vitality rule by ejecting a held
     * Vitality blessing as an item, and resets Bloodthirst's earned bonus health when the curse changes.
     */
    public void setCurse(Player p, Curse curse) {
        Curse old = data.getCurse(p);
        if (old != curse) data.setBonusHp(p, 0);
        data.setCurse(p, curse);

        if (curse == Curse.RECKLESSNESS) {
            for (int slot = 1; slot <= 2; slot++) {
                if (data.get(p, slot) == Blessing.VITALITY) {
                    data.set(p, slot, null);
                    giveItem(p, items.create(Blessing.VITALITY));
                    Msg.bad(p, "Recklessness forbids Vitality - it was removed and returned to you as an item.");
                }
            }
        }
        effects.refresh(p);
    }

    // ------------------------------------------------------------------ joining

    /** Rule: every player starts with 1 random blessing. */
    public void ensureInitialized(Player p) {
        if (data.isInitialized(p)) {
            effects.refresh(p);
            return;
        }
        data.markInitialized(p);
        Blessing b = randomBlessing(Set.of());
        data.set(p, 1, b);
        effects.refresh(p);
        Msg.good(p, "You start with a random blessing: " + b.label() + " - " + b.description);
        Msg.info(p, "Use /blessings to see your blessings.");
    }

    // ------------------------------------------------------------------ kills / death / stealing

    /**
     * Called whenever a player kills something.
     * Lifeblood: regeneration for a while. Bloodthirst: a permanent heart per kill, stacking up to the
     * configured cap, until the player dies or the curse is removed.
     */
    public void onKill(Player killer, boolean victimIsPlayer) {
        FileConfiguration cfg = plugin.getConfig();

        if (data.has(killer, Blessing.LIFEBLOOD)) {
            int ticks = cfg.getInt("lifeblood.regen-seconds", 15) * 20;
            int amp = cfg.getInt("lifeblood.regen-amplifier", 0);
            killer.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, amp, false, true, true));
        }

        if (data.getCurse(killer) == Curse.BLOODTHIRST
                && (victimIsPlayer || !cfg.getBoolean("bloodthirst.player-kills-only", true))) {
            AttributeInstance max = killer.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = max == null ? 20.0 : max.getValue();
            double cap = cfg.getDouble("bloodthirst.max-hearts", 20.0) * 2.0;
            double perKill = cfg.getDouble("bloodthirst.hearts-per-kill", 1.0) * 2.0;
            double grow = Math.min(perKill, Math.max(0.0, cap - maxHp));
            if (grow > 0) {
                data.setBonusHp(killer, data.getBonusHp(killer) + grow);
                effects.refresh(killer);
                killer.setHealth(Math.min(killer.getHealth() + grow,
                        killer.getAttribute(Attribute.MAX_HEALTH).getValue()));
                Msg.good(killer, Curse.BLOODTHIRST.label() + ": +" + (grow / 2.0) + " heart ("
                        + (int) ((maxHp + grow) / 2.0) + " total). Lost on death.");
            }
        }
    }

    /**
     * Rules: dying loses held blessings; killing a player steals one of their blessings;
     * if the killer can't take it (slots full, already held, or Recklessness vs Vitality)
     * it drops as an item instead. Curses are untouched and can never be stolen.
     */
    public void handleDeath(Player victim, Player killer) {
        invis.end(victim, false);
        data.setBonusHp(victim, 0);

        List<Blessing> held = data.held(victim);

        if (killer != null && !killer.equals(victim)) {
            onKill(killer, true);
            if (!held.isEmpty()) {
                Blessing stolen = held.get(ThreadLocalRandom.current().nextInt(held.size()));
                int empty = data.firstEmptySlot(killer);
                if (empty != 0 && !data.has(killer, stolen) && canHold(killer, stolen)) {
                    data.set(killer, empty, stolen);
                    effects.refresh(killer);
                    Msg.good(killer, "You stole " + stolen.label() + " from " + victim.getName() + "!");
                } else {
                    dropBlessingItem(victim.getLocation(), items.create(stolen), true);
                    Msg.info(killer, victim.getName() + "'s " + stolen.label()
                            + " blessing dropped as an item (you can't take it right now).");
                }
            }
        }

        if (!held.isEmpty()) {
            data.clearBlessings(victim);
            Msg.bad(victim, "You died and lost your blessings. Curses remain. Use /blessings reroll to get a new blessing.");
        }
    }

    // ------------------------------------------------------------------ items

    public void dropBlessingItem(Location loc, ItemStack stack, boolean natural) {
        if (loc.getWorld() == null) return;
        Item drop = natural
                ? loc.getWorld().dropItemNaturally(loc, stack)
                : loc.getWorld().dropItem(loc, stack);
        FileConfiguration cfg = plugin.getConfig();
        if (cfg.getBoolean("dropped-blessings.glow", true)) drop.setGlowing(true);
        if (cfg.getBoolean("dropped-blessings.never-despawn", true)) {
            drop.setUnlimitedLifetime(true);
            drop.setInvulnerable(true);
        }
    }

    public void giveItem(Player p, ItemStack stack) {
        Map<Integer, ItemStack> leftover = p.getInventory().addItem(stack);
        for (ItemStack rest : leftover.values()) {
            dropBlessingItem(p.getLocation(), rest, false);
        }
    }

    private void consumeOne(Player p, EquipmentSlot hand) {
        ItemStack held = p.getInventory().getItem(hand);
        if (held == null) return;
        if (held.getAmount() <= 1) {
            p.getInventory().setItem(hand, null);
        } else {
            held.setAmount(held.getAmount() - 1);
        }
    }

    // ------------------------------------------------------------------ withdraw / swap / redeem

    /** Withdraw the blessing in a slot as a tradeable item. */
    public void withdraw(Player p, int slot) {
        Blessing b = data.get(p, slot);
        if (b == null) {
            Msg.bad(p, "Slot " + slot + " is empty.");
            return;
        }
        data.set(p, slot, null);
        giveItem(p, items.create(b));
        effects.refresh(p);
        Msg.good(p, "You withdrew " + b.label() + " from slot " + slot
                + ". Right-click the item to redeem it again.");
    }

    /** Swap the blessings in slot 1 and slot 2. */
    public void swapSlots(Player p) {
        Blessing a = data.get(p, 1);
        Blessing b = data.get(p, 2);
        if (a == null && b == null) {
            Msg.bad(p, "You have no blessings to swap.");
            return;
        }
        data.set(p, 1, b);
        data.set(p, 2, a);
        Msg.good(p, "Swapped your blessing slots.");
    }

    /** Right-clicking a blessing item: fill an empty slot, or open the swap menu when full. */
    public void redeem(Player p, EquipmentSlot hand) {
        Blessing b = items.read(p.getInventory().getItem(hand));
        if (b == null) return;

        if (!canHold(p, b)) {
            Msg.bad(p, "The Recklessness curse stops you from holding " + b.displayName + ".");
            return;
        }
        if (data.has(p, b)) {
            Msg.bad(p, "You already hold " + b.displayName + ".");
            return;
        }
        int empty = data.firstEmptySlot(p);
        if (empty != 0) {
            consumeOne(p, hand);
            data.set(p, empty, b);
            effects.refresh(p);
            Msg.good(p, "You redeemed " + b.label() + " into slot " + empty + ". " + b.description);
            return;
        }
        SwapMenu.open(p, hand, b, data, items);
    }

    /** Called from the swap menu: replace the blessing in a slot with the held blessing item. */
    public void swapIn(Player p, EquipmentSlot hand, Blessing incoming, int slot) {
        Blessing inHand = items.read(p.getInventory().getItem(hand));
        if (inHand != incoming) {
            Msg.bad(p, "That blessing item is no longer in your hand.");
            return;
        }
        if (!canHold(p, incoming)) {
            Msg.bad(p, "The Recklessness curse stops you from holding " + incoming.displayName + ".");
            return;
        }
        if (data.has(p, incoming)) {
            Msg.bad(p, "You already hold " + incoming.displayName + ".");
            return;
        }
        Blessing old = data.get(p, slot);
        consumeOne(p, hand);
        data.set(p, slot, incoming);
        if (old != null) giveItem(p, items.create(old));
        effects.refresh(p);
        Msg.good(p, "Swapped in " + incoming.label() + (old == null ? "." : " (" + old.displayName
                + " was returned to you as an item)."));
    }

    // ------------------------------------------------------------------ reroll

    /**
     * Reroll: replaces one blessing with a new random one, lifts any curse, then has a
     * (default 3%) chance of giving a curse. No cooldown.
     *
     * @param slotArg slot to reroll (1 or 2), or 0 to choose automatically
     * @param viaItem true when a Reroll Totem pays for it (skips the optional item cost)
     * @return true if a reroll actually happened
     */
    public boolean reroll(Player p, int slotArg, boolean viaItem) {
        FileConfiguration cfg = plugin.getConfig();

        int slot;
        if (slotArg != 0) {
            if (!data.held(p).isEmpty() && data.get(p, slotArg) == null) {
                Msg.bad(p, "Slot " + slotArg + " is empty - reroll a slot that holds a blessing.");
                return false;
            }
            slot = slotArg;
        } else if (data.get(p, 1) != null) {
            slot = 1;
        } else if (data.get(p, 2) != null) {
            slot = 2;
        } else {
            slot = 1;
        }

        // Optional item cost (off by default).
        int cost = cfg.getInt("reroll.cost.amount", 0);
        Material costMat = Material.matchMaterial(cfg.getString("reroll.cost.material", "DIAMOND"));
        if (!viaItem && cost > 0 && costMat != null && !p.hasPermission("blessings.reroll.bypass")) {
            if (!p.getInventory().containsAtLeast(new ItemStack(costMat), cost)) {
                Msg.bad(p, "A reroll costs " + cost + " " + costMat.name().toLowerCase().replace('_', ' ') + ".");
                return false;
            }
            p.getInventory().removeItem(new ItemStack(costMat, cost));
        }

        // 1) Rerolling lifts an existing curse (the only way to remove one).
        Curse old = data.getCurse(p);
        if (old != null) {
            setCurse(p, null);
            Msg.good(p, "The " + old.label() + " curse was lifted.");
        }

        // 2) New blessing in the chosen slot (never one you already hold).
        Blessing nb = randomBlessing(Set.copyOf(data.held(p)));
        data.set(p, slot, nb);
        Msg.good(p, "Slot " + slot + " rerolled: " + nb.label() + " - " + nb.description);

        // 3) Chance of a curse.
        double chance = cfg.getDouble("reroll.curse-chance", 0.03);
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            Curse c = Curse.values()[ThreadLocalRandom.current().nextInt(Curse.values().length)];
            setCurse(p, c);
            Msg.bad(p, "The reroll backfired! You are cursed with " + c.label() + ": " + c.description);
        }
        effects.refresh(p);
        return true;
    }

    /** Right-clicking a Reroll Totem: reroll directly, or ask which slot when holding two blessings. */
    public void useRerollItem(Player p, EquipmentSlot hand) {
        if (!items.isReroll(p.getInventory().getItem(hand))) return;
        if (data.held(p).size() >= 2) {
            RerollMenu.open(p, hand, data, items);
            return;
        }
        if (reroll(p, 0, true)) consumeOne(p, hand);
    }

    /** Called from the reroll menu once a slot was picked. */
    public void rerollWithItem(Player p, EquipmentSlot hand, int slot) {
        if (!items.isReroll(p.getInventory().getItem(hand))) {
            Msg.bad(p, "That Reroll Totem is no longer in your hand.");
            return;
        }
        if (reroll(p, slot, true)) consumeOne(p, hand);
    }

    public void reloadConfig() { plugin.reloadConfig(); }

    public BlessingsPlugin plugin() { return plugin; }

    public PlayerData data() { return data; }
    public BlessingItems items() { return items; }
    public EffectManager effects() { return effects; }
    public InvisibilityManager invis() { return invis; }
}
