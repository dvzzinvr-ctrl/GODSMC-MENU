
package br.godsmc.menu;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class GodsmcMenu extends JavaPlugin implements Listener {

    private final Map<UUID, Location> homes = new HashMap<>();
    private final Map<UUID, UUID> requests = new HashMap<>();
    private Location lobby;
    private Location arena;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadLocations();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("GODSMC Menu ativado!");
    }

    private void loadLocations() {
        lobby = getConfig().getLocation("lobby");
        arena = getConfig().getLocation("arena");
    }

    private ItemStack item(Material material, String name) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(ChatColor.GREEN + name);
        stack.setItemMeta(meta);
        return stack;
    }

    private void openMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27,
                ChatColor.DARK_GREEN + "GODSMC");

        inv.setItem(10, item(Material.DIAMOND_SWORD, "Arena PvP"));
        inv.setItem(12, item(Material.RED_BED, "Marcar Home"));
        inv.setItem(13, item(Material.COMPASS, "Ir para Home"));
        inv.setItem(14, item(Material.PLAYER_HEAD, "Jogadores"));
        inv.setItem(16, item(Material.NETHER_STAR, "Voltar ao Lobby"));

        player.openInventory(inv);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        ItemStack hand = event.getItem();

        if (hand != null && hand.getType() == Material.COMPASS) {
            event.setCancelled(true);
            openMenu(event.getPlayer());
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().contains("GODSMC")) return;

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player)) return;

        Player player = (Player) event.getWhoClicked();
        ItemStack clicked = event.getCurrentItem();

        if (clicked == null || !clicked.hasItemMeta()) return;

        String name = ChatColor.stripColor(
                clicked.getItemMeta().getDisplayName());

        switch (name) {
            case "Arena PvP":
                if (arena != null) player.teleport(arena);
                else player.sendMessage("§cArena ainda não configurada.");
                break;

            case "Marcar Home":
                homes.put(player.getUniqueId(), player.getLocation());
                player.sendMessage("§aHome marcada!");
                break;

            case "Ir para Home":
                Location home = homes.get(player.getUniqueId());
                if (home != null) player.teleport(home);
                else player.sendMessage("§cVocê não tem uma home.");
                break;

            case "Jogadores":
                Inventory players = Bukkit.createInventory(null, 54,
                        "§8Jogadores");

                for (Player target : Bukkit.getOnlinePlayers()) {
                    if (!target.equals(player)) {
                        players.addItem(item(Material.PLAYER_HEAD,
                                target.getName()));
                    }
                }

                player.openInventory(players);
                break;

            case "Voltar ao Lobby":
                if (lobby != null) player.teleport(lobby);
                else player.sendMessage("§cLobby ainda não configurado.");
                break;

            default:
                Player target = Bukkit.getPlayerExact(name);
                if (target != null) {
                    requests.put(target.getUniqueId(),
                            player.getUniqueId());
                    target.sendMessage("§e" + player.getName()
                            + " quer teleportar até você. Use /tpaccept ou /tpdeny.");
                    player.sendMessage("§aPedido enviado!");
                }
                break;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {
        if (!(sender instanceof Player)) return true;

        Player player = (Player) sender;

        switch (command.getName().toLowerCase()) {
            case "godsmc":
                if (args.length == 1) {
                    if (args[0].equalsIgnoreCase("setlobby")) {
                        lobby = player.getLocation();
                        getConfig().set("lobby", lobby);
                        saveConfig();
                        player.sendMessage("§aLobby configurado!");
                    } else if (args[0].equalsIgnoreCase("setpvp")) {
                        arena = player.getLocation();
                        getConfig().set("arena", arena);
                        saveConfig();
                        player.sendMessage("§aArena configurada!");
                    }
                }
                return true;

            case "tpaccept":
                UUID requester = requests.remove(player.getUniqueId());
                if (requester != null) {
                    Player p = Bukkit.getPlayer(requester);
                    if (p != null) {
                        p.teleport(player.getLocation());
                        player.sendMessage("§aTeleporte aceito!");
                    }
                } else {
                    player.sendMessage("§cNenhum pedido pendente.");
                }
                return true;

            case "tpdeny":
                requests.remove(player.getUniqueId());
                player.sendMessage("§cPedido recusado.");
                return true;
        }

        return true;
    }
}
