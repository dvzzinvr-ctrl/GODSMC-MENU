package br.godsmc.menu;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public final class GodsmcMenu extends JavaPlugin implements Listener, CommandExecutor {
    private final Map<UUID, Location> homes = new HashMap<>();
    private final Map<UUID, UUID> pending = new HashMap<>();
    private final Map<UUID, Long> requestCooldown = new HashMap<>();
    private static final String MENU_TITLE = ChatColor.DARK_PURPLE + "GODSMC • Menu";
    private static final String PLAYERS_TITLE = ChatColor.DARK_AQUA + "GODSMC • Jogadores";
    private static final String REQUEST_PREFIX = ChatColor.GOLD + "[GODSMC] ";

    @Override public void onEnable() {
        saveDefaultConfig();
        Objects.requireNonNull(getCommand("godsmc")).setExecutor(this);
        Objects.requireNonNull(getCommand("tpaccept")).setExecutor(this);
        Objects.requireNonNull(getCommand("tpdeny")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        loadHomes();
        getLogger().info("GODSMC Menu ativado.");
    }

    @Override public void onDisable() {
        saveHomes();
    }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(ChatColor.RESET + name);
        List<String> lines = new ArrayList<>();
        for (String line : lore) lines.add(ChatColor.GRAY + line);
        meta.setLore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    private void giveCompass(Player player) {
        for (ItemStack it : player.getInventory().getContents()) {
            if (it != null && it.getType() == Material.COMPASS &&
                ChatColor.stripColor(Objects.toString(it.getItemMeta().getDisplayName(), "")).equalsIgnoreCase("Menu GODSMC")) return;
        }
        player.getInventory().setItem(0, item(Material.COMPASS, ChatColor.LIGHT_PURPLE + "Menu GODSMC", "Clique para abrir o menu"));
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        new BukkitRunnable() { public void run() { if (event.getPlayer().isOnline()) giveCompass(event.getPlayer()); } }.runTaskLater(this, 10L);
    }

    @EventHandler public void onRespawn(PlayerRespawnEvent event) {
        new BukkitRunnable() { public void run() { if (event.getPlayer().isOnline()) giveCompass(event.getPlayer()); } }.runTaskLater(this, 2L);
    }

    @EventHandler public void onCompass(PlayerInteractEvent event) {
        if (event.getItem() == null || event.getItem().getType() != Material.COMPASS) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!ChatColor.stripColor(Objects.toString(event.getItem().getItemMeta().getDisplayName(), "")).equalsIgnoreCase("Menu GODSMC")) return;
        event.setCancelled(true);
        openMenu(event.getPlayer());
    }

    private void openMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, MENU_TITLE);
        inv.setItem(10, item(Material.IRON_SWORD, ChatColor.RED + "Arena PvP", "Clique para ir à arena"));
        inv.setItem(12, item(Material.RED_BED, ChatColor.GREEN + "Marcar home", "Salva sua localização atual"));
        inv.setItem(14, item(Material.LIME_BED, ChatColor.GREEN + "Ir para home", "Teleporta para sua home"));
        inv.setItem(16, item(Material.PLAYER_HEAD, ChatColor.AQUA + "Jogadores", "Ver jogadores online e pedir teleporte"));
        inv.setItem(22, item(Material.COMPASS, ChatColor.YELLOW + "Voltar ao lobby", "Retorna ao lobby do servidor"));
        p.openInventory(inv);
    }

    private void openPlayers(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, PLAYERS_TITLE);
        int slot = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(p) || slot >= 45) continue;
            ItemStack head = item(Material.PLAYER_HEAD, ChatColor.AQUA + target.getName(), "Clique para pedir teleporte até este jogador");
            inv.setItem(slot++, head);
        }
        if (slot == 0) inv.setItem(22, item(Material.BARRIER, ChatColor.RED + "Ninguém disponível", "Não há outros jogadores online"));
        p.openInventory(inv);
    }

    @EventHandler public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        String title = event.getView().getTitle();
        if (!title.equals(MENU_TITLE) && !title.equals(PLAYERS_TITLE)) return;
        event.setCancelled(true);
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String name = ChatColor.stripColor(Objects.toString(clicked.getItemMeta().getDisplayName(), ""));
        if (title.equals(MENU_TITLE)) {
            switch (name) {
                case "Arena PvP" -> teleportTo(p, "pvp", "A arena PvP ainda não foi configurada. Use /godsmc setpvp.");
                case "Marcar home" -> {
                    homes.put(p.getUniqueId(), p.getLocation());
                    saveHomes();
                    p.sendMessage(REQUEST_PREFIX + ChatColor.GREEN + "Sua home foi marcada!");
                    p.closeInventory();
                }
                case "Ir para home" -> {
                    Location home = homes.get(p.getUniqueId());
                    if (home == null) p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "Você ainda não marcou uma home.");
                    else { p.closeInventory(); p.teleport(home); p.sendMessage(REQUEST_PREFIX + "Você voltou para sua home."); }
                }
                case "Jogadores" -> openPlayers(p);
                case "Voltar ao lobby" -> teleportTo(p, "lobby", "O lobby ainda não foi configurado. Use /godsmc setlobby.");
            }
        } else {
            Player target = Bukkit.getPlayerExact(name);
            if (target != null && target.isOnline()) {
                if (requestCooldown.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) {
                    p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "Espere um pouco antes de enviar outro pedido.");
                    return;
                }
                pending.put(target.getUniqueId(), p.getUniqueId());
                requestCooldown.put(p.getUniqueId(), System.currentTimeMillis() + 10000);
                target.sendMessage(REQUEST_PREFIX + ChatColor.YELLOW + p.getName() + " quer teleportar até você.");
                target.sendMessage(ChatColor.GREEN + "Digite /tpaccept para aceitar ou /tpdeny para recusar.");
                p.sendMessage(REQUEST_PREFIX + "Pedido enviado para " + target.getName() + ".");
                p.closeInventory();
            } else p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "Esse jogador não está mais online.");
        }
    }

    private void teleportTo(Player p, String key, String error) {
        String path = key + ".";
        if (!getConfig().contains(path + "world")) { p.sendMessage(REQUEST_PREFIX + ChatColor.RED + error); return; }
        World world = Bukkit.getWorld(getConfig().getString(path + "world", ""));
        if (world == null) { p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "O mundo configurado não está disponível."); return; }
        Location loc = new Location(world, getConfig().getDouble(path + "x"), getConfig().getDouble(path + "y"),
            getConfig().getDouble(path + "z"), (float)getConfig().getDouble(path + "yaw"), (float)getConfig().getDouble(path + "pitch"));
        p.closeInventory(); p.teleport(loc); p.sendMessage(REQUEST_PREFIX + "Teleporte realizado.");
    }

    private void saveHomes() {
        for (Map.Entry<UUID, Location> e : homes.entrySet()) {
            Location l = e.getValue();
            String b = "homes." + e.getKey() + ".";
            getConfig().set(b + "world", l.getWorld().getName());
            getConfig().set(b + "x", l.getX()); getConfig().set(b + "y", l.getY()); getConfig().set(b + "z", l.getZ());
            getConfig().set(b + "yaw", l.getYaw()); getConfig().set(b + "pitch", l.getPitch());
        }
        saveConfig();
    }

    private void loadHomes() {
        if (!getConfig().isConfigurationSection("homes")) return;
        for (String id : Objects.requireNonNull(getConfig().getConfigurationSection("homes")).getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(id); String b = "homes." + id + ".";
                World w = Bukkit.getWorld(getConfig().getString(b + "world", ""));
                if (w != null) homes.put(uuid, new Location(w, getConfig().getDouble(b+"x"), getConfig().getDouble(b+"y"),
                    getConfig().getDouble(b+"z"), (float)getConfig().getDouble(b+"yaw"), (float)getConfig().getDouble(b+"pitch")));
            } catch (IllegalArgumentException ignored) {}
        }
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("godsmc")) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Use este comando dentro do jogo."); return true; }
            if (!p.hasPermission("godsmc.admin")) { p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "Sem permissão."); return true; }
            if (args.length != 1 || (!args[0].equalsIgnoreCase("setlobby") && !args[0].equalsIgnoreCase("setpvp"))) {
                p.sendMessage(ChatColor.YELLOW + "Use /godsmc setlobby ou /godsmc setpvp"); return true;
            }
            String key = args[0].equalsIgnoreCase("setlobby") ? "lobby" : "pvp";
            Location l = p.getLocation();
            getConfig().set(key + ".world", l.getWorld().getName());
            getConfig().set(key + ".x", l.getX()); getConfig().set(key + ".y", l.getY()); getConfig().set(key + ".z", l.getZ());
            getConfig().set(key + ".yaw", l.getYaw()); getConfig().set(key + ".pitch", l.getPitch());
            saveConfig(); p.sendMessage(REQUEST_PREFIX + ChatColor.GREEN + key + " configurado!");
            return true;
        }
        if (!(sender instanceof Player p)) { sender.sendMessage("Comando apenas para jogadores."); return true; }
        UUID requester = pending.remove(p.getUniqueId());
        if (requester == null) { p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "Você não tem pedidos pendentes."); return true; }
        Player target = Bukkit.getPlayer(requester);
        if (target == null || !target.isOnline()) { p.sendMessage(REQUEST_PREFIX + ChatColor.RED + "O jogador saiu do servidor."); return true; }
        if (command.getName().equalsIgnoreCase("tpaccept")) {
            target.teleport(p.getLocation());
            p.sendMessage(REQUEST_PREFIX + ChatColor.GREEN + "Pedido aceito.");
            target.sendMessage(REQUEST_PREFIX + "Você foi teleportado até " + p.getName() + ".");
        } else {
            target.sendMessage(REQUEST_PREFIX + ChatColor.RED + p.getName() + " recusou seu pedido.");
            p.sendMessage(REQUEST_PREFIX + "Pedido recusado.");
        }
        return true;
    }
}
