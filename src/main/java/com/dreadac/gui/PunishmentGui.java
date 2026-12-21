package com.dreadac.gui;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import com.dreadac.checks.CheckTrigger;
import com.dreadac.checks.Checks;
import com.dreadac.punish.Punishment;
import com.dreadac.punish.Punishments;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Full 6-row menu that edits the flag threshold and punishment rules of one check. */
public final class PunishmentGui implements Listener {

    public static final class Holder implements InventoryHolder {
        private final Checks.Def def;
        private final int page;
        private Inventory inventory;

        Holder(Checks.Def def, int page) {
            this.def = def;
            this.page = page;
        }

        public Checks.Def getDef() {
            return def;
        }

        public int getPage() {
            return page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class Session {
        final Checks.Def def;
        final int page;
        /** -2 = flag threshold, -1 = add rule, 0+ = edit that rule. */
        final int editIndex;

        Session(Checks.Def def, int page, int editIndex) {
            this.def = def;
            this.page = page;
            this.editIndex = editIndex;
        }
    }

    private static final int SIZE = 54;
    private static final int MAX_RULES = 45;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_MIN_FLAGS = 47;
    private static final int SLOT_ADD = 49;
    private static final int SLOT_INFO = 50;
    private static final int SLOT_CLOSE = 53;

    private static DreadAC plugin;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private PunishmentGui() {
    }

    public static void register(DreadAC instance) {
        plugin = instance;
        Bukkit.getPluginManager().registerEvents(new PunishmentGui(), instance);
    }

    public static void open(Player player, Checks.Def def, int page) {
        Holder holder = new Holder(def, page);
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                color("&8DreadAC &c" + def.getName() + " &8Flags & Punishments"));
        holder.inventory = inventory;

        ItemStack pane = namedPane(Compat.item("BLACK_STAINED_GLASS_PANE", "STAINED_GLASS_PANE", 15), " ");
        for (int slot = 0; slot < SIZE; slot++) {
            inventory.setItem(slot, pane);
        }

        List<Punishment> rules = Punishments.load(plugin, def.getId());
        for (int i = 0; i < rules.size() && i < MAX_RULES; i++) {
            inventory.setItem(i, ruleItem(rules.get(i)));
        }

        int minFlags = CheckTrigger.minViolations(plugin, def.getId());
        inventory.setItem(SLOT_BACK, namedPane(Material.ARROW, color("&cBack")));
        inventory.setItem(SLOT_MIN_FLAGS, minFlagsItem(minFlags));
        inventory.setItem(SLOT_ADD, namedPane(Material.EMERALD, color("&aAdd Punishment")));
        inventory.setItem(SLOT_CLOSE, namedPane(Material.BARRIER, color("&cClose")));

        ItemStack info = new ItemStack(Material.PAPER);
        ItemMeta meta = info.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&c" + def.getName() + " &7flags and punishments"));
            List<String> lore = new ArrayList<>();
            lore.add(color("&7Detections before flag: &f" + minFlags));
            lore.add(color("&7Rules: &f" + rules.size()));
            lore.add(color("&7Left click a rule to edit it."));
            lore.add(color("&7Right click a rule to delete it."));
            lore.add(color("&7Click the comparator to change how many"));
            lore.add(color("&7detections are needed before a flag."));
            lore.add(color("&7Changes are saved to &fconfig.yml&7."));
            meta.setLore(lore);
            info.setItemMeta(meta);
        }
        inventory.setItem(SLOT_INFO, info);

        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        Holder holder = (Holder) event.getInventory().getHolder();
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!ConfigGui.allowed(player)) {
            return;
        }
        if (event.getClickedInventory() != event.getInventory()) {
            return;
        }

        int slot = event.getRawSlot();
        Checks.Def def = holder.getDef();
        if (slot == SLOT_BACK) {
            click(player);
            ConfigGui.open(player, holder.getPage());
            return;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return;
        }
        if (slot == SLOT_MIN_FLAGS) {
            click(player);
            promptMinFlags(player, def, holder.getPage());
            return;
        }
        if (slot == SLOT_ADD) {
            click(player);
            if (Punishments.load(plugin, def.getId()).size() >= MAX_RULES) {
                player.sendMessage(color("&8[&cDreadAC&8] &cThis check already has " + MAX_RULES + " rules."));
                return;
            }
            prompt(player, def, holder.getPage(), -1);
            return;
        }
        if (slot < 0 || slot >= MAX_RULES) {
            return;
        }

        List<Punishment> rules = Punishments.load(plugin, def.getId());
        if (slot >= rules.size()) {
            return;
        }
        click(player);
        if (event.isRightClick()) {
            rules.remove(slot);
            Punishments.save(plugin, def.getId(), rules);
            open(player, def, holder.getPage());
            return;
        }
        prompt(player, def, holder.getPage(), slot);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player) {
            ConfigGui.allowed((Player) event.getWhoClicked());
        }
    }

    private static void promptMinFlags(Player player, Checks.Def def, int page) {
        SESSIONS.put(player.getUniqueId(), new Session(def, page, -2));
        player.closeInventory();
        player.sendMessage(color("&8[&cDreadAC&8] &7Type the number of detections before &c"
                + def.getName() + " &7flags (1-100)."));
        player.sendMessage(color("&8[&cDreadAC&8] &7Current: &f"
                + CheckTrigger.minViolations(plugin, def.getId()) + "&7. Type &fcancel &7to stop."));
    }

    private static void prompt(Player player, Checks.Def def, int page, int editIndex) {
        String example = "2 kick Unfair reach";
        if (editIndex >= 0) {
            List<Punishment> rules = Punishments.load(plugin, def.getId());
            if (editIndex < rules.size()) {
                Punishment old = rules.get(editIndex);
                example = old.getViolations() + " " + old.getAction()
                        + (old.getDuration().isEmpty() ? "" : " " + old.getDuration())
                        + (old.getReason().isEmpty() ? "" : " " + old.getReason());
            }
        }
        SESSIONS.put(player.getUniqueId(), new Session(def, page, editIndex));
        player.closeInventory();
        player.sendMessage(color("&8[&cDreadAC&8] &7Type the rule in chat: &f<violations> <kick|ban> [duration] [reason]"));
        player.sendMessage(color("&8[&cDreadAC&8] &7Example: &f" + example));
        player.sendMessage(color("&8[&cDreadAC&8] &7Duration for bans: &f30d&7, &f12h&7, &f5m&7, or &fperm&7. Type &fcancel &7to stop."));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        Session session = SESSIONS.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        event.setCancelled(true);
        if (!player.hasPermission("dreadac.gui")) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    ConfigGui.allowed(player);
                }
            });
            return;
        }
        String input = event.getMessage().trim();

        if (input.equalsIgnoreCase("cancel")) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(color("&8[&cDreadAC&8] &7Cancelled."));
                    open(player, session.def, session.page);
                }
            });
            return;
        }

        if (session.editIndex == -2) {
            int value;
            try {
                value = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                value = -1;
            }
            if (value < 1 || value > 100) {
                SESSIONS.put(player.getUniqueId(), session);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        player.sendMessage(color("&8[&cDreadAC&8] &cUse a number from 1 to 100. Type &fcancel &7to stop."));
                    }
                });
                return;
            }
            final int chosen = value;
            Bukkit.getScheduler().runTask(plugin, () -> {
                CheckTrigger.setMinViolations(plugin, session.def.getId(), chosen);
                if (player.isOnline()) {
                    player.sendMessage(color("&8[&cDreadAC&8] &a" + session.def.getName()
                            + " &7will now flag after &f" + chosen + " &7detections."));
                    open(player, session.def, session.page);
                }
            });
            return;
        }

        Punishment rule = Punishments.parseRule(input);
        if (rule == null) {
            // Keep the session open so the player can try again.
            SESSIONS.put(player.getUniqueId(), session);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(color("&8[&cDreadAC&8] &cBad format. Use: &f<violations> <kick|ban> [duration] [reason]"));
                    player.sendMessage(color("&8[&cDreadAC&8] &7Example: &f5 ban 30d Killaura &7(Type &fcancel &7to stop.)"));
                }
            });
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            List<Punishment> rules = Punishments.load(plugin, session.def.getId());
            if (session.editIndex >= 0 && session.editIndex < rules.size()) {
                rules.set(session.editIndex, rule);
            } else if (rules.size() < MAX_RULES) {
                rules.add(rule);
            } else {
                if (player.isOnline()) {
                    player.sendMessage(color("&8[&cDreadAC&8] &cThis check already has " + MAX_RULES + " rules."));
                }
                return;
            }
            Punishments.save(plugin, session.def.getId(), rules);
            if (player.isOnline()) {
                player.sendMessage(color("&8[&cDreadAC&8] &aSaved &c" + session.def.getName()
                        + " &7rule: &fVL " + rule.getViolations() + " &7-> &f" + describe(rule)));
                open(player, session.def, session.page);
            }
        });
    }

    private static ItemStack minFlagsItem(int minFlags) {
        ItemStack item = new ItemStack(Compat.materialOr(Material.STONE, "COMPARATOR", "REDSTONE_COMPARATOR"));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&cDetections before flag &8- &f" + minFlags));
            List<String> lore = new ArrayList<>();
            lore.add(color("&7How many detections this module needs"));
            lore.add(color("&7before it raises a flag and runs a rule."));
            lore.add(color("&7Left click to &achange&7."));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack ruleItem(Punishment rule) {
        Material material = "ban".equals(rule.getAction())
                ? Compat.materialOr(Material.STONE, "IRON_BARS", "IRON_FENCE")
                : Material.LEATHER_BOOTS;
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&cVL " + rule.getViolations() + " &8- &f" + describe(rule)));
            List<String> lore = new ArrayList<>();
            lore.add(color("&7Action: &f" + (rule.getAction().equals("ban") ? "Ban" : "Kick")));
            if (rule.getAction().equals("ban")) {
                lore.add(color("&7Duration: &f"
                        + (rule.getDuration().isEmpty() ? "Permanent" : rule.getDuration())));
            }
            lore.add(color("&7Reason: &f"
                    + (rule.getReason().isEmpty() ? "Default" : rule.getReason())));
            lore.add(color("&7Left click to &aedit&7."));
            lore.add(color("&7Right click to &cdelete&7."));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static String describe(Punishment rule) {
        if ("ban".equals(rule.getAction())) {
            return "Ban for " + (rule.getDuration().isEmpty() ? "permanent" : rule.getDuration());
        }
        return "Kick";
    }

    private static void click(Player player) {
        Compat.playClick(player);
    }

    private static ItemStack namedPane(ItemStack item, String name) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack namedPane(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
