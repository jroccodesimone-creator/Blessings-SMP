package dev.blessings;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** The main /blessings menu: shows both slots and your curse with their custom icons. */
public final class InfoMenu implements InventoryHolder {
    public static final int SLOT_ONE = 11;
    public static final int SLOT_TWO = 13;
    public static final int SLOT_CURSE = 15;
    public static final int SWAP = 22;

    private Inventory inventory;

    public static void open(Player p, PlayerData data, BlessingItems items) {
        InfoMenu menu = new InfoMenu();
        Inventory inv = Bukkit.createInventory(menu, 27,
                Component.text("Your Blessings", NamedTextColor.GOLD));
        menu.inventory = inv;
        for (int i = 0; i < 27; i++) inv.setItem(i, items.filler());

        Blessing a = data.get(p, 1);
        Blessing b = data.get(p, 2);
        inv.setItem(SLOT_ONE, items.display(a, "Blessing slot 1", a == null ? null : "Click to withdraw as an item"));
        inv.setItem(SLOT_TWO, items.display(b, "Blessing slot 2", b == null ? null : "Click to withdraw as an item"));
        inv.setItem(SLOT_CURSE, items.displayCurse(data.getCurse(p), "Curse"));
        inv.setItem(SWAP, items.button(Material.ENDER_EYE, "Swap slots",
                "Swap slot 1 and slot 2.", "Use /blessings reroll to reroll."));
        p.openInventory(inv);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
