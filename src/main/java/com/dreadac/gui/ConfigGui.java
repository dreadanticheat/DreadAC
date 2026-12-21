package com.dreadac.gui;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import com.dreadac.checks.CheckTrigger;
import com.dreadac.checks.Checks;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Full 6-row vanilla chest menu that lists every check with an on/off toggle. */
public final class ConfigGui implements Listener {

    public static final class Holder implements InventoryHolder {
        private final int page;
        private Inventory inventory;

        Holder(int page) {
            this.page = page;
        }

        public int getPage() {
            return page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int SIZE = 54;
    private static final int PER_PAGE = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_INFO = 49;
    private static final int SLOT_NEXT = 50;
    private static final int SLOT_CLOSE = 53;

    private static DreadAC plugin;

    private ConfigGui() {
    }

    public static void register(DreadAC instance) {
        plugin = instance;
        Bukkit.getPluginManager().registerEvents(new ConfigGui(), instance);
        PunishmentGui.register(instance);
    }

    private static int pageCount() {
        return Math.max(1, (Checks.ALL.size() + PER_PAGE - 1) / PER_PAGE);
    }

    public static void open(Player player) {
        open(player, 0);
    }

    public static void open(Player player, int requestedPage) {
        int pages = pageCount();
        int page = Math.max(0, Math.min(pages - 1, requestedPage));
        Holder holder = new Holder(page);
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                color("&8DreadAC &cConfig &8(" + (page + 1) + "/" + pages + ")"));
        holder.inventory = inventory;

        ItemStack pane = namedPane(Compat.item("BLACK_STAINED_GLASS_PANE", "STAINED_GLASS_PANE", 15), " ");
        for (int slot = 0; slot < SIZE; slot++) {
            inventory.setItem(slot, pane);
        }

        int start = page * PER_PAGE;
        int end = Math.min(Checks.ALL.size(), start + PER_PAGE);
        for (int i = start; i < end; i++) {
            inventory.setItem(i - start, checkItem(plugin, Checks.ALL.get(i)));
        }

        inventory.setItem(SLOT_PREV, namedPane(Material.ARROW, color("&cPrevious Page")));
        inventory.setItem(SLOT_NEXT, namedPane(Material.ARROW, color("&aNext Page")));

        ItemStack info = new ItemStack(Material.PAPER);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.setDisplayName(color("&cDreadAC &7v" + plugin.getDescription().getVersion()));
            infoMeta.setLore(Arrays.asList(
                    color("&7Page &f" + (page + 1) + " &7of &f" + pages),
                    color("&7Checks: &f" + Checks.ALL.size()),
                    color("&7Left click a check to enable or disable it."),
                    color("&7Right click a check to edit detection limits and punishments."),
                    color("&7Changes are saved to &fconfig.yml&7.")));
            info.setItemMeta(infoMeta);
        }
        inventory.setItem(SLOT_INFO, info);
        inventory.setItem(SLOT_CLOSE, namedPane(Material.BARRIER, color("&cClose")));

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
        if (!allowed(player)) {
            return;
        }
        if (event.getClickedInventory() != event.getInventory()) {
            return;
        }

        int slot = event.getRawSlot();
        if (slot == SLOT_PREV) {
            click(player);
            open(player, holder.getPage() - 1);
            return;
        }
        if (slot == SLOT_NEXT) {
            click(player);
            open(player, holder.getPage() + 1);
            return;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return;
        }
        if (slot < 0 || slot >= PER_PAGE) {
            return;
        }

        int index = holder.getPage() * PER_PAGE + slot;
        if (index >= Checks.ALL.size()) {
            return;
        }
        Checks.Def def = Checks.ALL.get(index);
        click(player);
        if (event.isRightClick()) {
            // Right click opens the flag and punishment rules of this check.
            PunishmentGui.open(player, def, holder.getPage());
            return;
        }
        boolean current = plugin.getConfig().getBoolean(def.getConfigPath(), true);
        plugin.getConfig().set(def.getConfigPath(), !current);
        plugin.saveConfig();
        open(player, holder.getPage());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player
                && !allowed((Player) event.getWhoClicked())) {
            return;
        }
    }

    /** Every click runs this check. Players without dreadac.gui lose the menu. */
    static boolean allowed(Player player) {
        if (player.hasPermission("dreadac.gui")) {
            return true;
        }
        player.closeInventory();
        player.sendMessage(color("&8[&cDreadAC&8] &cYou do not have permission to use the DreadAC GUI."));
        return false;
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

    private static ItemStack checkItem(DreadAC plugin, Checks.Def def) {
        boolean enabled = plugin.getConfig().getBoolean(def.getConfigPath(), true);
        int minFlags = CheckTrigger.minViolations(plugin, def.getId());
        ItemStack item = new ItemStack(def.getMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&c" + def.getName() + " &8- "
                    + (enabled ? "&aEnabled" : "&cDisabled")));
            List<String> lore = new ArrayList<>();
            lore.add(color("&7" + def.getDescription()));
            lore.add(color("&8Category: &f" + def.getCategory()));
            lore.add(color("&8Detection: &aActive"));
            lore.add(color("&8Detections before flag: &f" + minFlags));
            lore.add(color("&8Config: &f" + def.getConfigPath()));
            lore.add(color("&8Punishments: &f" + com.dreadac.punish.Punishments.load(plugin, def.getId()).size()));
            lore.add(color(enabled ? "&7Left click to &cdisable&7." : "&7Left click to &aenable&7."));
            lore.add(color("&7Right click to edit &eflags and punishments&7."));
            meta.setLore(lore);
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

    static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
