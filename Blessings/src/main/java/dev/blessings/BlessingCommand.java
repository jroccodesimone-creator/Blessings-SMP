package dev.blessings;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BlessingCommand implements TabExecutor {
    private final BlessingManager manager;
    private final PlayerData data;
    private final BlessingItems items;

    public BlessingCommand(BlessingManager manager) {
        this.manager = manager;
        this.data = manager.data();
        this.items = manager.items();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        // Bare /blessings opens the menu for players, and prints text for the console.
        String sub = args.length == 0 ? (sender instanceof Player ? "menu" : "info") : args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "menu" -> {
                Player p = playerOnly(sender);
                if (p != null) InfoMenu.open(p, data, items);
            }
            case "info" -> info(sender, args);
            case "list" -> list(sender);
            case "withdraw" -> {
                Player p = playerOnly(sender);
                if (p == null) return true;
                if (args.length < 2) { Msg.bad(sender, "Usage: /" + label + " withdraw <1|2>"); return true; }
                int slot = parseSlot(args[1]);
                if (slot == 0) { Msg.bad(sender, "Slot must be 1 or 2."); return true; }
                manager.withdraw(p, slot);
            }
            case "swap" -> {
                Player p = playerOnly(sender);
                if (p != null) manager.swapSlots(p);
            }
            case "reroll" -> {
                Player p = playerOnly(sender);
                if (p == null) return true;
                int slot = 0;
                if (args.length >= 2) {
                    slot = parseSlot(args[1]);
                    if (slot == 0) { Msg.bad(sender, "Slot must be 1 or 2."); return true; }
                }
                if (!manager.plugin().getConfig().getBoolean("reroll.command-enabled", true)) {
                    Msg.bad(sender, "Rerolling by command is disabled - craft a Reroll Totem instead.");
                    return true;
                }
                manager.reroll(p, slot, false);
            }
            case "admin" -> admin(sender, label, args);
            default -> Msg.info(sender, "Usage: /" + label + " [info|list|withdraw <slot>|swap|reroll [slot]]");
        }
        return true;
    }

    // ------------------------------------------------------------------ player subcommands

    private void info(CommandSender sender, String[] args) {
        Player target;
        if (args.length >= 2 && sender.hasPermission("blessings.admin")) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { Msg.bad(sender, "Player not found."); return; }
        } else {
            target = playerOnly(sender);
            if (target == null) return;
        }

        sender.sendMessage(Component.text("=== " + target.getName() + "'s Blessings ===", NamedTextColor.GOLD));
        for (int slot = 1; slot <= 2; slot++) {
            Blessing b = data.get(target, slot);
            Component line = Component.text("Slot " + slot + ": ", NamedTextColor.WHITE);
            if (b == null) {
                line = line.append(Component.text("(empty)", NamedTextColor.DARK_GRAY));
            } else {
                line = line.append(Component.text(b.label(), b.color))
                        .append(Component.text(" - " + b.description, NamedTextColor.GRAY));
            }
            sender.sendMessage(line);
        }
        Curse c = data.getCurse(target);
        Component curseLine = Component.text("Curse: ", NamedTextColor.WHITE);
        if (c == null) {
            curseLine = curseLine.append(Component.text("none", NamedTextColor.GREEN));
        } else {
            curseLine = curseLine.append(Component.text(c.label(), c.color))
                    .append(Component.text(" - " + c.description, NamedTextColor.GRAY));
        }
        sender.sendMessage(curseLine);
    }

    private void list(CommandSender sender) {
        sender.sendMessage(Component.text("=== Blessings ===", NamedTextColor.GOLD));
        for (Blessing b : Blessing.values()) {
            sender.sendMessage(Component.text(b.label(), b.color)
                    .append(Component.text(" - " + b.description, NamedTextColor.GRAY)));
        }
        sender.sendMessage(Component.text("=== Curses ===", NamedTextColor.DARK_RED));
        for (Curse c : Curse.values()) {
            sender.sendMessage(Component.text(c.label(), c.color)
                    .append(Component.text(" - " + c.description, NamedTextColor.GRAY)));
        }
    }

    // ------------------------------------------------------------------ admin

    private void admin(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("blessings.admin")) {
            Msg.bad(sender, "You don't have permission.");
            return;
        }
        if (args.length < 2) {
            Msg.info(sender, "/" + label + " admin give <player> <blessing> [slot]");
            Msg.info(sender, "/" + label + " admin item <player> <blessing>");
            Msg.info(sender, "/" + label + " admin curse <player> <curse|none>");
            Msg.info(sender, "/" + label + " admin clear <player>");
            Msg.info(sender, "/" + label + " admin reload");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);

        if (action.equals("reload")) {
            manager.reloadConfig();
            Msg.good(sender, "Config reloaded.");
            return;
        }
        if (args.length < 3) { Msg.bad(sender, "Missing player."); return; }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) { Msg.bad(sender, "Player not found."); return; }

        switch (action) {
            case "give" -> {
                Blessing b = args.length >= 4 ? Blessing.fromId(args[3]) : null;
                if (b == null) { Msg.bad(sender, "Unknown blessing. Use /" + label + " list."); return; }
                if (!manager.canHold(target, b)) {
                    Msg.bad(sender, target.getName() + " has the Recklessness curse and can't hold " + b.displayName + ".");
                    return;
                }
                int slot = data.firstEmptySlot(target);
                if (args.length >= 5) slot = parseSlot(args[4]);
                if (slot == 0) slot = 1;
                // keep blessings unique across the two slots
                int other = slot == 1 ? 2 : 1;
                if (data.get(target, other) == b) data.set(target, other, null);
                data.set(target, slot, b);
                manager.effects().refresh(target);
                Msg.good(sender, "Gave " + b.displayName + " to " + target.getName() + " (slot " + slot + ").");
            }
            case "item" -> {
                Blessing b = args.length >= 4 ? Blessing.fromId(args[3]) : null;
                if (b == null) { Msg.bad(sender, "Unknown blessing."); return; }
                manager.giveItem(target, items.create(b));
                Msg.good(sender, "Gave a " + b.displayName + " blessing item to " + target.getName() + ".");
            }
            case "curse" -> {
                if (args.length < 4) { Msg.bad(sender, "Specify a curse or 'none'."); return; }
                if (args[3].equalsIgnoreCase("none")) {
                    manager.setCurse(target, null);
                } else {
                    Curse c = Curse.fromId(args[3]);
                    if (c == null) { Msg.bad(sender, "Unknown curse."); return; }
                    manager.setCurse(target, c);
                }
                Msg.good(sender, "Updated curse for " + target.getName() + ".");
            }
            case "clear" -> {
                data.clearBlessings(target);
                manager.setCurse(target, null);
                manager.invis().end(target, false);
                Msg.good(sender, "Cleared all blessings and curses for " + target.getName() + ".");
            }
            default -> Msg.bad(sender, "Unknown admin action.");
        }
    }

    // ------------------------------------------------------------------ helpers

    private Player playerOnly(CommandSender sender) {
        if (sender instanceof Player p) return p;
        Msg.bad(sender, "This command can only be used by a player.");
        return null;
    }

    private int parseSlot(String s) {
        return switch (s) {
            case "1" -> 1;
            case "2" -> 2;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("info", "list", "withdraw", "swap", "reroll"));
            if (sender.hasPermission("blessings.admin")) out.add("admin");
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("withdraw") || args[0].equalsIgnoreCase("reroll"))) {
            out.addAll(List.of("1", "2"));
        } else if (args[0].equalsIgnoreCase("admin") && sender.hasPermission("blessings.admin")) {
            if (args.length == 2) {
                out.addAll(List.of("give", "item", "curse", "clear", "reload"));
            } else if (args.length == 3) {
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            } else if (args.length == 4 && (args[1].equalsIgnoreCase("give") || args[1].equalsIgnoreCase("item"))) {
                for (Blessing b : Blessing.values()) out.add(b.id);
            } else if (args.length == 4 && args[1].equalsIgnoreCase("curse")) {
                out.add("none");
                for (Curse c : Curse.values()) out.add(c.id);
            } else if (args.length == 5 && args[1].equalsIgnoreCase("give")) {
                out.addAll(List.of("1", "2"));
            }
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
