package br.godsmc.menu;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class GodsmcMenu extends JavaPlugin implements Listener {

    private final String prefix = "§8[§bGODSMC§8] §7";
    private final Map<UUID, UUID> tpRequests = new HashMap<>();
    private final Map<UUID, Location> teleportStarts = new HashMap<>();
    private final Map<UUID, String> chatActions = new HashMap<>();
    private final Map<UUID, String> clanInvites = new HashMap<>();

    private final Set<UUID> rtpWaiting = new HashSet<>();
    private final Random random = new Random();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);

        getLogger().info("GODSMC Menu ativado!");

        for (String command : Arrays.asList(
                "menu", "rtp", "tpaccept", "tpdeny",
                "clanaccept", "clandeny", "godsmc"
        )) {
            if (getCommand(command) == null) {
                getLogger().warning("Comando não encontrado no plugin.yml: " + command);
            }
        }
    }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();

        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(Arrays.asList(lore));
            stack.setItemMeta(meta);
        }

        return stack;
    }

    private void openMain(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§8GODSMC §7| §bMenu");

        inv.setItem(10, item(Material.PLAYER_HEAD, "§bJogadores",
                "§7Interaja com outros jogadores"));

        inv.setItem(12, item(Material.BOOK, "§aHomes",
                "§7Gerencie suas casas"));

        inv.setItem(14, item(Material.ENDER_PEARL, "§dTeleportes",
                "§7Escolha um destino"));

        inv.setItem(16, item(Material.WHITE_BANNER, "§6Clãs",
                "§7Crie e administre seu clã"));

        inv.setItem(22, item(Material.COMPASS, "§eTeleporte aleatório",
                "§7Encontre um lugar pelo mapa"));

        p.openInventory(inv);
    }

    private void openPlayers(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§8GODSMC §7| §bJogadores");

        int slot = 0;

        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(p) || slot >= 27) continue;

            inv.setItem(slot++, item(Material.PLAYER_HEAD,
                    "§b" + target.getName(),
                    "§7Clique para ver opções"));
        }

        p.openInventory(inv);
    }

    private void openPlayerOptions(Player p, String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            p.sendMessage(prefix + "Jogador não encontrado.");
            return;
        }

        Inventory inv = Bukkit.createInventory(null, 27,
                "§8Jogador §7| §b" + target.getName());

        inv.setItem(11, item(Material.ENDER_PEARL, "§aIr até ele",
                "§7Solicitar teleporte até o jogador"));

        inv.setItem(15, item(Material.LEAD, "§cPuxar jogador",
                "§7Solicitar que ele venha até você"));

        p.openInventory(inv);
    }

    private void openHomes(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§8GODSMC §7| §aHomes");

        inv.setItem(10, item(Material.EMERALD, "§aCriar home",
                "§7Escolha um nome pelo chat"));

        inv.setItem(13, item(Material.CHEST, "§eMinhas homes",
                "§7Ver suas casas"));

        inv.setItem(16, item(Material.BARRIER, "§cApagar home",
                "§7Escolha uma casa pelo chat"));

        p.openInventory(inv);
    }

    private void openTeleports(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§8GODSMC §7| §dTeleportes");

        inv.setItem(11, item(Material.NETHER_STAR, "§bLobby",
                "§7Ir para o lobby"));

        inv.setItem(13, item(Material.IRON_SWORD, "§cArena PvP",
                "§7Ir para a arena"));

        inv.setItem(15, item(Material.COMPASS, "§eRTP",
                "§7Teleporte aleatório"));

        p.openInventory(inv);
    }

    private void openClans(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§8GODSMC §7| §6Clãs");

        inv.setItem(10, item(Material.GREEN_BANNER, "§aCriar clã",
                "§7Digite o nome pelo chat"));

        inv.setItem(12, item(Material.BOOK, "§eMeu clã",
                "§7Ver informações do clã"));

        inv.setItem(14, item(Material.PLAYER_HEAD, "§bConvidar jogador",
                "§7Digite o nome pelo chat"));

        inv.setItem(16, item(Material.RED_BANNER, "§cExcluir clã",
                "§7Excluir seu próprio clã"));

        inv.setItem(22, item(Material.GOLDEN_HELMET, "§6Transferir liderança",
                "§7Digite o nome do novo líder"));

        p.openInventory(inv);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();

        if (!p.hasPlayedBefore()) {
            p.getInventory().addItem(item(
                    Material.COMPASS,
                    "§bGODSMC §7| §fMenu",
                    "§7Clique para abrir o menu"
            ));
        }
    }

    @EventHandler
    public void onCompass(PlayerInteractEvent event) {
        Player p = event.getPlayer();

        if (event.getItem() == null) return;
        if (event.getItem().getType() != Material.COMPASS) return;

        if (event.getItem().hasItemMeta()
                && event.getItem().getItemMeta().hasDisplayName()
                && event.getItem().getItemMeta().getDisplayName().contains("GODSMC")) {

            if (event.getAction() == Action.RIGHT_CLICK_AIR
                    || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                openMain(p);
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (event.getView().getTitle().startsWith("§8GODSMC")
                || event.getView().getTitle().startsWith("§8Jogador")) {
            event.setCancelled(true);
        } else {
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        String name = ChatColor.stripColor(
                clicked.getItemMeta().getDisplayName());

        String title = event.getView().getTitle();

        if (title.equals("§8GODSMC §7| §bMenu")) {
            switch (event.getSlot()) {
                case 10 -> openPlayers(p);
                case 12 -> openHomes(p);
                case 14 -> openTeleports(p);
                case 16 -> openClans(p);
                case 22 -> startRtp(p);
            }
            return;
        }

        if (title.equals("§8GODSMC §7| §bJogadores")) {
            String targetName = ChatColor.stripColor(
                    clicked.getItemMeta().getDisplayName());

            openPlayerOptions(p, targetName);
            return;
        }

        if (title.startsWith("§8Jogador §7| §b")) {
            String targetName = title.substring(
                    "§8Jogador §7| §b".length());

            if (event.getSlot() == 11) {
                requestTeleport(p, targetName, false);
            } else if (event.getSlot() == 15) {
                requestTeleport(p, targetName, true);
            }
            p.closeInventory();
            return;
        }

        if (title.equals("§8GODSMC §7| §aHomes")) {
            switch (event.getSlot()) {
                case 10 -> askChat(p, "home_create");
                case 13 -> listHomes(p);
                case 16 -> askChat(p, "home_delete");
            }
            return;
        }

        if (title.equals("§8GODSMC §7| §dTeleportes")) {
            switch (event.getSlot()) {
                case 11 -> teleportToSaved(p, "lobby");
                case 13 -> teleportToSaved(p, "pvp");
                case 15 -> startRtp(p);
            }
            p.closeInventory();
            return;
        }

        if (title.equals("§8GODSMC §7| §6Clãs")) {
            switch (event.getSlot()) {
                case 10 -> askChat(p, "clan_create");
                case 12 -> showClan(p);
                case 14 -> askChat(p, "clan_invite");
                case 16 -> deleteClan(p);
                case 22 -> askChat(p, "clan_transfer");
            }
        }
    }

    private void askChat(Player p, String action) {
        p.closeInventory();
        chatActions.put(p.getUniqueId(), action);
        p.sendMessage(prefix + "Digite a informação no chat.");
        p.sendMessage("§7Digite §ccancelar §7para cancelar.");
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player p = event.getPlayer();
        String action = chatActions.remove(p.getUniqueId());

        if (action == null) return;

        event.setCancelled(true);

        String message = event.getMessage().trim();

        Bukkit.getScheduler().runTask(this, () -> {
            if (message.equalsIgnoreCase("cancelar")) {
                p.sendMessage(prefix + "Operação cancelada.");
                return;
            }

            switch (action) {
                case "home_create" -> createHome(p, message);
                case "home_delete" -> deleteHome(p, message);
                case "clan_create" -> createClan(p, message);
                case "clan_invite" -> inviteClan(p, message);
                case "clan_transfer" -> transferClan(p, message);
            }
        });
    }

    private void createHome(Player p, String name) {
        if (name.length() > 16) {
            p.sendMessage(prefix + "O nome pode ter no máximo 16 caracteres.");
            return;
        }

        String path = "homes." + p.getUniqueId() + "." + name;

        if (getConfig().contains(path)) {
            p.sendMessage(prefix + "Você já tem uma home com esse nome.");
            return;
        }

        getConfig().set(path, p.getLocation());
        saveConfig();

        p.sendMessage(prefix + "Home §a" + name + " §7criada!");
    }

    private void listHomes(Player p) {
        String path = "homes." + p.getUniqueId();
        ConfigurationSection section = getConfig().getConfigurationSection(path);

        if (section == null || section.getKeys(false).isEmpty()) {
            p.sendMessage(prefix + "Você não possui homes.");
            return;
        }

        p.sendMessage("§bSuas homes:");

        for (String home : section.getKeys(false)) {
            p.sendMessage("§7- §f" + home);
        }

        p.sendMessage("§7Use §b/home <nome> §7para ir até uma home.");
    }

    private void deleteHome(Player p, String name) {
        String path = "homes." + p.getUniqueId() + "." + name;

        if (!getConfig().contains(path)) {
            p.sendMessage(prefix + "Home não encontrada.");
            return;
        }

        getConfig().set(path, null);
        saveConfig();

        p.sendMessage(prefix + "Home apagada.");
    }

    private void createClan(Player p, String name) {
        if (name.length() > 16 || name.contains(" ")) {
            p.sendMessage(prefix + "Nome inválido. Use até 16 caracteres sem espaços.");
            return;
        }

        String path = "clans." + name;

        if (getConfig().contains(path)) {
            p.sendMessage(prefix + "Esse clã já existe.");
            return;
        }

        if (getPlayerClan(p) != null) {
            p.sendMessage(prefix + "Você já está em um clã.");
            return;
        }

        getConfig().set(path + ".leader", p.getUniqueId().toString());
        getConfig().set(path + ".members", Collections.singletonList(
                p.getUniqueId().toString()));
        saveConfig();

        p.sendMessage(prefix + "Clã §6" + name + " §7criado!");
    }

    private String getPlayerClan(Player p) {
        ConfigurationSection clans = getConfig().getConfigurationSection("clans");

        if (clans == null) return null;

        for (String clan : clans.getKeys(false)) {
            List<String> members = getConfig().getStringList(
                    "clans." + clan + ".members");

            if (members.contains(p.getUniqueId().toString())) {
                return clan;
            }
        }

        return null;
    }

    private void showClan(Player p) {
        String clan = getPlayerClan(p);

        if (clan == null) {
            p.sendMessage(prefix + "Você não está em um clã.");
            return;
        }

        String path = "clans." + clan;

        p.sendMessage("§6Clã: §f" + clan);
        p.sendMessage("§eLíder: §f" +
                Bukkit.getOfflinePlayer(UUID.fromString(
                        getConfig().getString(path + ".leader"))).getName());

        p.sendMessage("§eMembros:");

        for (String member : getConfig().getStringList(path + ".members")) {
            p.sendMessage("§7- §f" +
                    Bukkit.getOfflinePlayer(UUID.fromString(member)).getName());
        }
    }

    private void inviteClan(Player p, String targetName) {
        String clan = getPlayerClan(p);

        if (clan == null) {
            p.sendMessage(prefix + "Você não está em um clã.");
            return;
        }

        String leader = getConfig().getString("clans." + clan + ".leader");

        if (!p.getUniqueId().toString().equals(leader)) {
            p.sendMessage(prefix + "Somente o líder pode convidar.");
            return;
        }

        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            p.sendMessage(prefix + "Jogador não encontrado.");
            return;
        }

        if (getPlayerClan(target) != null) {
            p.sendMessage(prefix + "Esse jogador já está em um clã.");
            return;
        }

        clanInvites.put(target.getUniqueId(), clan);

        target.sendMessage(prefix + "Você foi convidado para o clã §6" + clan);
        target.sendMessage("§7Use §a/clanaccept §7ou §c/clandeny§7.");
        p.sendMessage(prefix + "Convite enviado!");
    }

    private void deleteClan(Player p) {
        String clan = getPlayerClan(p);

        if (clan == null) {
            p.sendMessage(prefix + "Você não está em um clã.");
            return;
        }

        String leader = getConfig().getString("clans." + clan + ".leader");

        if (!p.getUniqueId().toString().equals(leader)) {
            p.sendMessage(prefix + "Somente o líder pode excluir o clã.");
            return;
        }

        getConfig().set("clans." + clan, null);
        saveConfig();

        p.sendMessage(prefix + "Clã excluído.");
    }

    private void transferClan(Player p, String targetName) {
        String clan = getPlayerClan(p);

        if (clan == null) {
            p.sendMessage(prefix + "Você não está em um clã.");
            return;
        }

        String path = "clans." + clan;
        String leader = getConfig().getString(path + ".leader");

        if (!p.getUniqueId().toString().equals(leader)) {
            p.sendMessage(prefix + "Somente o líder pode transferir a liderança.");
            return;
        }

        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null || !getConfig().getStringList(path + ".members")
                .contains(target.getUniqueId().toString())) {
            p.sendMessage(prefix + "Esse jogador não é um membro online do clã.");
            return;
        }

        getConfig().set(path + ".leader", target.getUniqueId().toString());
        saveConfig();

        p.sendMessage(prefix + "Liderança transferida!");
        target.sendMessage(prefix + "Agora você é o líder do clã!");
    }

    private void requestTeleport(Player p, String targetName, boolean pull) {
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            p.sendMessage(prefix + "Jogador não encontrado.");
            return;
        }

        if (target.equals(p)) return;

        tpRequests.put(target.getUniqueId(), p.getUniqueId());

        if (pull) {
            target.sendMessage(prefix + p.getName() +
                    " quer te puxar até ele. Use /tpaccept ou /tpdeny.");
        } else {
            target.sendMessage(prefix + p.getName() +
                    " quer se teleportar até você. Use /tpaccept ou /tpdeny.");
        }

        p.sendMessage(prefix + "Pedido enviado para " + target.getName() + ".");
    }

    private void acceptTeleport(Player target) {
        UUID requesterId = tpRequests.remove(target.getUniqueId());

        if (requesterId == null) {
            target.sendMessage(prefix + "Você não possui pedidos pendentes.");
            return;
        }

        Player requester = Bukkit.getPlayer(requesterId);

        if (requester == null) {
            target.sendMessage(prefix + "O jogador saiu do servidor.");
            return;
        }

        startDelayedTeleport(requester, target.getLocation());
        requester.sendMessage(prefix + "Pedido aceito!");
        target.sendMessage(prefix + "Pedido aceito!");
    }

    private void denyTeleport(Player target) {
        UUID requesterId = tpRequests.remove(target.getUniqueId());

        if (requesterId == null) {
            target.sendMessage(prefix + "Você não possui pedidos pendentes.");
            return;
        }

        Player requester = Bukkit.getPlayer(requesterId);

        if (requester != null) {
            requester.sendMessage(prefix + "Seu pedido foi recusado.");
        }

        target.sendMessage(prefix + "Pedido recusado.");
    }

    private void startDelayedTeleport(Player p, Location destination) {
        UUID id = p.getUniqueId();
        Location start = p.getLocation().clone();

        teleportStarts.put(id, start);

        p.sendMessage(prefix + "Teleportando em 3 segundos. Não se mova!");

        new BukkitRunnable() {
            int seconds = 3;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }

                Location current = p.getLocation();

                if (current.getWorld() != start.getWorld()
                        || current.distanceSquared(start) > 0.01) {
                    teleportStarts.remove(id);
                    p.sendMessage(prefix + "Teleporte cancelado: você se moveu.");
                    cancel();
                    return;
                }

                if (seconds <= 0) {
                    teleportStarts.remove(id);
                    p.teleport(destination);
                    p.sendMessage(prefix + "Teleporte concluído!");
                    cancel();
                    return;
                }

                seconds--;
            }
        }.runTaskTimer(this, 0L, 20L);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (!teleportStarts.containsKey(event.getPlayer().getUniqueId())) return;

        Location from = event.getFrom();
        Location to = event.getTo();

        if (to == null) return;

        if (from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()) {
            teleportStarts.remove(event.getPlayer().getUniqueId());
            event.getPlayer().sendMessage(prefix + "Teleporte cancelado: você se moveu.");
        }
    }

    private void startRtp(Player p) {
        if (rtpWaiting.contains(p.getUniqueId())) {
            p.sendMessage(prefix + "Você já está aguardando um RTP.");
            return;
        }

        rtpWaiting.add(p.getUniqueId());
        p.sendMessage(prefix + "Procurando um local seguro...");

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline()) {
                    rtpWaiting.remove(p.getUniqueId());
                    cancel();
                    return;
                }

                World world = p.getWorld();
                WorldBorder border = world.getWorldBorder();
                Location center = border.getCenter();

                for (int i = 0; i < 30; i++) {
                    int x = center.getBlockX() + random.nextInt(4001) - 2000;
                    int z = center.getBlockZ() + random.nextInt(4001) - 2000;

                    int y = world.getHighestBlockYAt(x, z);
                    Material ground = world.getBlockAt(x, y, z).getType();
                    Material above = world.getBlockAt(x, y + 1, z).getType();
                    Material above2 = world.getBlockAt(x, y + 2, z).getType();

                    if (!ground.isSolid()) continue;
                    if (ground.name().endsWith("_LEAVES")) continue;
                    if (!above.isAir() || !above2.isAir()) continue;

                    Location destination = new Location(world,
                            x + 0.5, y + 1, z + 0.5);

                    if (!border.isInside(destination)) continue;

                    rtpWaiting.remove(p.getUniqueId());
                    p.teleport(destination);
                    p.sendMessage(prefix + "Você foi teleportado!");
                    cancel();
                    return;
                }

                rtpWaiting.remove(p.getUniqueId());
                p.sendMessage(prefix + "Não foi possível encontrar um local seguro. Tente novamente.");
                cancel();
            }
        }.runTaskLater(this, 60L);
    }

    private void teleportToSaved(Player p, String destination) {
        Location location = getConfig().getLocation("destinations." + destination);

        if (location == null) {
            p.sendMessage(prefix + "Esse destino ainda não foi configurado.");
            return;
        }

        startDelayedTeleport(p, location);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();

        teleportStarts.remove(id);
        rtpWaiting.remove(id);
        chatActions.remove(id);
        tpRequests.remove(id);
        clanInvites.remove(id);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {

        String cmd = command.getName().toLowerCase();

        if (cmd.equals("menu")) {
            if (sender instanceof Player p) {
                openMain(p);
            } else {
                sender.sendMessage("Este comando só pode ser usado por jogadores.");
            }
            return true;
        }

        if (cmd.equals("rtp")) {
            if (sender instanceof Player p) startRtp(p);
            return true;
        }

        if (cmd.equals("tpaccept")) {
            if (sender instanceof Player p) acceptTeleport(p);
            return true;
        }

        if (cmd.equals("tpdeny")) {
            if (sender instanceof Player p) denyTeleport(p);
            return true;
        }

        if (cmd.equals("clanaccept")) {
            if (sender instanceof Player p) {
                String clan = clanInvites.remove(p.getUniqueId());

                if (clan == null) {
                    p.sendMessage(prefix + "Você não possui convites.");
                    return true;
                }

                if (getPlayerClan(p) != null) {
                    p.sendMessage(prefix + "Você já está em um clã.");
                    return true;
                }

                List<String> members = getConfig().getStringList(
                        "clans." + clan + ".members");

                members.add(p.getUniqueId().toString());

                getConfig().set("clans." + clan + ".members", members);
                saveConfig();

                p.sendMessage(prefix + "Você entrou no clã §6" + clan + "§7!");
            }
            return true;
        }

        if (cmd.equals("clandeny")) {
            if (sender instanceof Player p) {
                clanInvites.remove(p.getUniqueId());
                p.sendMessage(prefix + "Convite recusado.");
            }
            return true;
        }

        if (cmd.equals("godsmc")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Comando apenas para jogadores.");
                return true;
            }

            if (!p.hasPermission("godsmc.admin")) {
                p.sendMessage(prefix + "Você não tem permissão.");
                return true;
            }

            if (args.length != 1) {
                p.sendMessage("§e/godsmc setlobby");
                p.sendMessage("§e/godsmc setpvp");
                return true;
            }

            if (args[0].equalsIgnoreCase("setlobby")) {
                getConfig().set("destinations.lobby", p.getLocation());
                saveConfig();
                p.sendMessage(prefix + "Lobby configurado!");
                return true;
            }

            if (args[0].equalsIgnoreCase("setpvp")) {
                getConfig().set("destinations.pvp", p.getLocation());
                saveConfig();
                p.sendMessage(prefix + "Arena PvP configurada!");
                return true;
            }

            return true;
        }

        return false;
    }
}
