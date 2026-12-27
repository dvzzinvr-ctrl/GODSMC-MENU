package br.godsmc.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class GodsmcMenu extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey playerKey;
    private NamespacedKey compassKey;

    private final Map<UUID, BukkitTask> teleports = new HashMap<>();
    private final Map<UUID, PendingRequest> requests = new HashMap<>();
    private final Map<UUID, String> clanInvites = new HashMap<>();
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    private enum Menu {
        MAIN, PLAYERS, PLAYER_ACTIONS, HOMES, HOME_LIST,
        HOME_DELETE, TELEPORTS, CLANS, CLAN_MANAGE,
        CLAN_INVITE, CLAN_TRANSFER, CLAN_COLORS
    }

    private enum Prompt {
        HOME, CLAN
    }

    private record PendingRequest(UUID requester, boolean pull) {}

    private static class MenuHolder implements InventoryHolder {
        final Menu menu;
        final UUID target;
        private Inventory inventory;

        MenuHolder(Menu menu) {
            this(menu, null);
        }

        MenuHolder(Menu menu, UUID target) {
            this.menu = menu;
            this.target = target;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();

        playerKey = new NamespacedKey(this, "target_player");
        compassKey = new NamespacedKey(this, "godsmc_compass");

        getServer().getPluginManager().registerEvents(this, this);

        String[] commands = {
                "godsmc", "menu", "rtp",
                "tpaccept", "tpdeny",
                "clanaccept", "clandeny"
        };

        for (String name : commands) {
            PluginCommand command = getCommand(name);

            if (command != null) {
                command.setExecutor(this);
            } else {
                getLogger().warning("Comando não registrado: " + name);
            }
        }

        getLogger().info("GODSMC Menu iniciado!");
    }

    @Override
    public void onDisable() {
        for (BukkitTask task : teleports.values()) {
            task.cancel();
        }

        teleports.clear();
    }

    // =====================================
    // CORES E ITENS
    // =====================================

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private Component component(String text) {
        return LegacyComponentSerializer.legacySection()
                .deserialize(color(text));
    }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();

        meta.displayName(component(name));

        List<Component> lines = new ArrayList<>();

        for (String line : lore) {
            lines.add(component(line));
        }

        meta.lore(lines);
        stack.setItemMeta(meta);

        return stack;
    }

    private ItemStack createCompass() {
        ItemStack compass = item(
                Material.COMPASS,
                "&bGODSMC &7• &fMenu",
                "&7Clique para abrir o menu"
        );

        ItemMeta meta = compass.getItemMeta();
        meta.getPersistentDataContainer().set(
                compassKey,
                PersistentDataType.BYTE,
                (byte) 1
        );
        compass.setItemMeta(meta);

        return compass;
    }

    private boolean isGodsmcCompass(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return false;

        Byte value = stack.getItemMeta()
                .getPersistentDataContainer()
                .get(compassKey, PersistentDataType.BYTE);

        return value != null && value == (byte) 1;
    }

    private Inventory createMenu(Menu menu, String title) {
        MenuHolder holder = new MenuHolder(menu);

        Inventory inv = Bukkit.createInventory(
                holder, 27, component(title)
        );

        holder.setInventory(inv);

        ItemStack pane = item(
                Material.BLACK_STAINED_GLASS_PANE, " "
        );

        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, pane);
        }

        if (menu != Menu.MAIN) {
            inv.setItem(22, item(Material.ARROW, "&cVoltar"));
        }

        return inv;
    }

    private void fill(Inventory inv) {
        ItemStack pane = item(
                Material.BLACK_STAINED_GLASS_PANE, " "
        );

        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, pane);
        }
    }

    // =====================================
    // MENU PRINCIPAL
    // =====================================

    private void openMain(Player p) {
        Inventory inv = createMenu(
                Menu.MAIN, "&8GODSMC &7• &fMenu"
        );

        inv.setItem(10, item(
                Material.PLAYER_HEAD,
                "&cJogadores",
                "&7Interaja com outros jogadores"
        ));

        inv.setItem(12, item(
                Material.ENDER_CHEST,
                "&6Homes",
                "&7Gerencie suas localizações"
        ));

        inv.setItem(14, item(
                Material.COMPASS,
                "&bTeleportes",
                "&7Arena, lobby e RTP"
        ));

        inv.setItem(16, item(
                Material.SHIELD,
                "&eClãs",
                "&7Gerencie seu clã"
        ));

        p.openInventory(inv);
    }

    // =====================================
    // JOGADORES
    // =====================================

    private ItemStack playerHead(Player target) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();

        meta.setOwningPlayer(target);
        meta.displayName(component("&e" + target.getName()));

        meta.lore(List.of(component("&7Clique para selecionar")));

        meta.getPersistentDataContainer().set(
                playerKey,
                PersistentDataType.STRING,
                target.getUniqueId().toString()
        );

        head.setItemMeta(meta);
        return head;
    }

    private UUID readPlayer(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;

        String value = stack.getItemMeta()
                .getPersistentDataContainer()
                .get(playerKey, PersistentDataType.STRING);

        if (value == null) return null;

        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String getItemName(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return "";

        Component name = stack.getItemMeta().displayName();
        if (name == null) return "";

        return PlainTextComponentSerializer.plainText()
                .serialize(name).trim();
    }

    private void openPlayers(Player p) {
        Inventory inv = createMenu(
                Menu.PLAYERS, "&8Jogadores online"
        );

        int slot = 10;

        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(p)) continue;

            inv.setItem(slot, playerHead(target));

            slot++;
            if (slot % 9 == 8) slot += 2;
            if (slot >= 22) break;
        }

        p.openInventory(inv);
    }

    private void openPlayerActions(Player p, UUID targetId) {
        Player target = Bukkit.getPlayer(targetId);

        if (target == null) {
            p.sendMessage(color("&cJogador não encontrado."));
            openPlayers(p);
            return;
        }

        MenuHolder holder = new MenuHolder(Menu.PLAYER_ACTIONS, targetId);

        Inventory inv = Bukkit.createInventory(
                holder, 27, component("&8" + target.getName())
        );

        holder.setInventory(inv);
        fill(inv);

        inv.setItem(11, item(
                Material.ENDER_PEARL,
                "&aIr até jogador",
                "&7Pedir autorização para teleportar"
        ));

        inv.setItem(15, item(
                Material.LEAD,
                "&ePuxar jogador",
                "&7Pedir autorização para trazê-lo"
        ));

        inv.setItem(22, item(Material.ARROW, "&cVoltar"));

        p.openInventory(inv);
    }

    // =====================================
    // HOMES
    // =====================================

    private void openHomes(Player p) {
        Inventory inv = createMenu(Menu.HOMES, "&8Suas Homes");

        inv.setItem(11, item(
                Material.LIME_BED,
                "&aCriar home",
                "&7Salvar sua localização"
        ));

        inv.setItem(13, item(
                Material.OAK_DOOR,
                "&eAcessar homes",
                "&7Ver suas homes salvas"
        ));

        inv.setItem(15, item(
                Material.BARRIER,
                "&cApagar home",
                "&7Remover uma home"
        ));

        p.openInventory(inv);
    }

    private void openHomeList(Player p, boolean deleting) {
        Menu menu = deleting ? Menu.HOME_DELETE : Menu.HOME_LIST;

        Inventory inv = createMenu(
                menu,
                deleting ? "&8Apagar Home" : "&8Suas Homes"
        );

        String path = "homes." + p.getUniqueId();
        ConfigurationSection section =
                getConfig().getConfigurationSection(path);

        if (section == null || section.getKeys(false).isEmpty()) {
            inv.setItem(13, item(
                    Material.BARRIER,
                    "&cNenhuma home encontrada"
            ));
        } else {
            int slot = 10;

            for (String home : section.getKeys(false)) {
                inv.setItem(slot, item(
                        deleting ? Material.BARRIER : Material.LIME_BED,
                        (deleting ? "&c" : "&a") + home,
                        deleting ? "&7Clique para apagar" : "&7Clique para teleportar"
                ));

                slot++;
                if (slot % 9 == 8) slot += 2;
                if (slot >= 22) break;
            }
        }

        p.openInventory(inv);
    }

    // =====================================
    // TELEPORTES E RTP
    // =====================================

    private void openTeleports(Player p) {
        Inventory inv = createMenu(Menu.TELEPORTS, "&8Teleportes");

        inv.setItem(11, item(
                Material.IRON_SWORD,
                "&cArena PvP",
                "&7Ir para a arena"
        ));

        inv.setItem(13, item(
                Material.ENDER_PEARL,
                "&dRTP",
                "&7Teleportar para um local aleatório"
        ));

        inv.setItem(15, item(
                Material.BEACON,
                "&bLobby",
                "&7Voltar ao lobby"
        ));

        p.openInventory(inv);
    }

    private void teleportToConfig(Player p, String path, String label) {
        Location destination = getConfig().getLocation(path);

        if (destination == null || destination.getWorld() == null) {
            p.sendMessage(color("&cEsse destino ainda não foi configurado."));
            return;
        }

        startTeleport(p, destination, label);
    }

    private boolean isDangerous(Material material) {
        return material == Material.LAVA
                || material == Material.WATER
                || material == Material.MAGMA_BLOCK
                || material == Material.CAMPFIRE
                || material == Material.SOUL_CAMPFIRE
                || material == Material.FIRE
                || material == Material.SOUL_FIRE
                || material == Material.CACTUS
                || material == Material.SWEET_BERRY_BUSH
                || material == Material.POWDER_SNOW
                || material == Material.POINTED_DRIPSTONE
                || material == Material.WITHER_ROSE
                || material == Material.SWEET_BERRY_BUSH;
    }

    private Location findSafeRtpLocation(Player p) {
        World world = p.getWorld();
        WorldBorder border = world.getWorldBorder();

        double centerX = border.getCenter().getX();
        double centerZ = border.getCenter().getZ();
        double halfSize = border.getSize() / 2.0 - 16;

        if (halfSize <= 0) return null;

        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int attempt = 0; attempt < 250; attempt++) {
            int x = (int) Math.floor(
                    centerX + random.nextDouble(-halfSize, halfSize)
            );

            int z = (int) Math.floor(
                    centerZ + random.nextDouble(-halfSize, halfSize)
            );

            int y = world.getHighestBlockYAt(x, z);

            if (y <= world.getMinHeight()
                    || y + 2 >= world.getMaxHeight()) {
                continue;
            }

            Block ground = world.getBlockAt(x, y, z);
            Block feet = world.getBlockAt(x, y + 1, z);
            Block head = world.getBlockAt(x, y + 2, z);

            Material groundType = ground.getType();

            if (!groundType.isSolid() || isDangerous(groundType)) continue;
            if (isDangerous(feet.getType()) || isDangerous(head.getType())) continue;
            if (!feet.isPassable() || !head.isPassable()) continue;

            if (groundType == Material.LEAVES
                    || groundType == Material.OAK_LEAVES
                    || groundType == Material.SPRUCE_LEAVES
                    || groundType == Material.BIRCH_LEAVES
                    || groundType == Material.JUNGLE_LEAVES
                    || groundType == Material.ACACIA_LEAVES
                    || groundType == Material.DARK_OAK_LEAVES
                    || groundType == Material.MANGROVE_LEAVES
                    || groundType == Material.CHERRY_LEAVES) {
                continue;
            }

            Location location = new Location(
                    world, x + 0.5, y + 1, z + 0.5,
                    p.getLocation().getYaw(),
                    p.getLocation().getPitch()
            );

            if (!border.isInside(location)) continue;

            return location;
        }

        return null;
    }

    private void startRtp(Player p) {
        if (teleports.containsKey(p.getUniqueId())) {
            p.sendMessage(color("&cVocê já tem um teleporte em andamento."));
            return;
        }

        p.sendMessage(color("&eProcurando um local seguro..."));

        Location destination = findSafeRtpLocation(p);

        if (destination == null) {
            p.sendMessage(color("&cNão foi possível encontrar um local seguro. Tente novamente."));
            return;
        }

        startTeleport(p, destination, "RTP");
    }

    private void startTeleport(Player p, Location destination, String label) {
        UUID id = p.getUniqueId();

        if (teleports.containsKey(id)) {
            p.sendMessage(color("&cVocê já tem um teleporte em andamento."));
            return;
        }

        if (destination == null || destination.getWorld() == null) {
            p.sendMessage(color("&cDestino inválido."));
            return;
        }

        Location start = p.getLocation().clone();

        p.sendMessage(color("&eTeleporte em 3 segundos. Não se mova!"));

        BukkitTask task = new BukkitRunnable() {
            int seconds = 3;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancelTeleport(id);
                    cancel();
                    return;
                }

                if (seconds > 0) {
                    p.sendActionBar(component(
                            "&eTeleportando em &f" + seconds + "&e..."
                    ));
                    seconds--;
                    return;
                }

                p.teleport(destination);
                p.sendActionBar(component("&aTeleporte concluído!"));
                p.sendMessage(color("&aTeleporte concluído: " + label + "!"));

                cancelTeleport(id);
                cancel();
            }
        }.runTaskTimer(this, 0L, 20L);

        teleports.put(id, task);
    }

    private void cancelTeleport(UUID id) {
        BukkitTask task = teleports.remove(id);

        if (task != null) task.cancel();
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        UUID id = e.getPlayer().getUniqueId();

        if (!teleports.containsKey(id)) return;

        Location from = e.getFrom();
        Location to = e.getTo();

        if (to == null) return;

        boolean moved = from.getWorld() != to.getWorld()
                || from.getX() != to.getX()
                || from.getY() != to.getY()
                || from.getZ() != to.getZ();

        if (moved) {
            e.getPlayer().sendMessage(
                    color("&cTeleporte cancelado: você se moveu.")
            );
            cancelTeleport(id);
        }
    }

    // =====================================
    // PEDIDOS DE TELEPORTE ENTRE JOGADORES
    // =====================================

    private void requestTeleport(Player requester, UUID targetId, boolean pull) {
        Player target = Bukkit.getPlayer(targetId);

        if (target == null || target.equals(requester)) {
            requester.sendMessage(color("&cJogador indisponível."));
            return;
        }

        if (requests.containsKey(targetId)) {
            requester.sendMessage(color("&cEsse jogador já tem um pedido pendente."));
            return;
        }

        requests.put(
                targetId,
                new PendingRequest(requester.getUniqueId(), pull)
        );

        if (pull) {
            target.sendMessage(color(
                    "&e" + requester.getName()
                    + " quer te puxar até ele. Use &a/tpaccept &eou &c/tpdeny&e."
            ));
        } else {
            target.sendMessage(color(
                    "&e" + requester.getName()
                    + " quer teleportar até você. Use &a/tpaccept &eou &c/tpdeny&e."
            ));
        }

        requester.sendMessage(color("&aPedido enviado."));
    }

    private void acceptTeleport(Player target) {
        PendingRequest request = requests.remove(target.getUniqueId());

        if (request == null) {
            target.sendMessage(color("&cVocê não tem pedidos pendentes."));
            return;
        }

        Player requester = Bukkit.getPlayer(request.requester());

        if (requester == null) {
            target.sendMessage(color("&cO jogador não está mais online."));
            return;
        }

        if (request.pull()) {
            startTeleport(target, requester.getLocation(), "jogador");
        } else {
            startTeleport(requester, target.getLocation(), "jogador");
        }

        target.sendMessage(color("&aPedido aceito."));
        requester.sendMessage(color("&aSeu pedido foi aceito."));
    }

    private void denyTeleport(Player target) {
        PendingRequest request = requests.remove(target.getUniqueId());

        if (request == null) {
            target.sendMessage(color("&cVocê não tem pedidos pendentes."));
            return;
        }

        Player requester = Bukkit.getPlayer(request.requester());

        if (requester != null) {
            requester.sendMessage(color("&cSeu pedido foi recusado."));
        }

        target.sendMessage(color("&ePedido recusado."));
    }

    // =====================================
    // CLÃS
    // =====================================

    private String getClan(Player p) {
        return getConfig().getString("player-clans." + p.getUniqueId());
    }

    private boolean isClanLeader(Player p, String clan) {
        return p.getUniqueId().toString().equals(
                getConfig().getString("clans." + clan + ".leader")
        );
    }

    private void openClans(Player p) {
        Inventory inv = createMenu(Menu.CLANS, "&8Clãs");
        String clan = getClan(p);

        if (clan == null) {
            inv.setItem(13, item(
                    Material.EMERALD,
                    "&aCriar clã",
                    "&7Fundar seu próprio clã"
            ));
        } else {
            inv.setItem(11, item(
                    Material.SHIELD,
                    "&eGerenciar clã",
                    "&7Clã: " + clan
            ));

            inv.setItem(15, item(
                    Material.NAME_TAG,
                    "&bCor do clã",
                    "&7Escolher a cor do nome"
            ));
        }

        p.openInventory(inv);
    }

    private void openClanManage(Player p) {
        Inventory inv = createMenu(Menu.CLAN_MANAGE, "&8Gerenciar Clã");

        inv.setItem(10, item(
                Material.PLAYER_HEAD,
                "&aConvidar jogador",
                "&7Enviar convite"
        ));

        inv.setItem(12, item(
                Material.GOLDEN_HELMET,
                "&eTransferir liderança",
                "&7Escolher outro líder"
        ));

        inv.setItem(14, item(
                Material.NAME_TAG,
                "&bMudar cor",
                "&7Personalizar o clã"
        ));

        inv.setItem(16, item(
                Material.BARRIER,
                "&cExcluir clã",
                "&7Excluir permanentemente"
        ));

        p.openInventory(inv);
    }

    private void openClanPlayers(Player p, boolean transfer) {
        Menu menu = transfer ? Menu.CLAN_TRANSFER : Menu.CLAN_INVITE;

        Inventory inv = createMenu(
                menu,
                transfer ? "&8Transferir liderança" : "&8Convidar jogador"
        );

        String clan = getClan(p);

        if (clan == null) {
            openClans(p);
            return;
        }

        List<String> members = getConfig().getStringList(
                "clans." + clan + ".members"
        );

        int slot = 10;

        if (transfer) {
            for (String id : members) {
                Player target;

                try {
                    target = Bukkit.getPlayer(UUID.fromString(id));
                } catch (IllegalArgumentException ex) {
                    continue;
                }

                if (target == null || target.equals(p)) continue;

                inv.setItem(slot, playerHead(target));

                slot++;
                if (slot % 9 == 8) slot += 2;
                if (slot >= 22) break;
            }
        } else {
            for (Player target : Bukkit.getOnlinePlayers()) {
                if (target.equals(p) || getClan(target) != null) continue;

                inv.setItem(slot, playerHead(target));

                slot++;
                if (slot % 9 == 8) slot += 2;
                if (slot >= 22) break;
            }
        }

        p.openInventory(inv);
    }

    private void openClanColors(Player p) {
        Inventory inv = createMenu(Menu.CLAN_COLORS, "&8Cor do Clã");

        Material[] icons = {
                Material.RED_WOOL, Material.ORANGE_WOOL,
                Material.YELLOW_WOOL, Material.LIME_WOOL,
                Material.GREEN_WOOL, Material.LIGHT_BLUE_WOOL,
                Material.BLUE_WOOL, Material.PINK_WOOL,
                Material.PURPLE_WOOL, Material.WHITE_WOOL
        };

        String[] names = {
                "RED", "GOLD", "YELLOW", "GREEN", "DARK_GREEN",
                "AQUA", "BLUE", "LIGHT_PURPLE", "DARK_PURPLE", "WHITE"
        };

        for (int i = 0; i < icons.length; i++) {
            inv.setItem(9 + i, item(
                    icons[i],
                    "&f" + names[i],
                    "&7Clique para escolher"
            ));
        }

        p.openInventory(inv);
    }

    private void createClan(Player p, String name) {
        if (getClan(p) != null) {
            p.sendMessage(color("&cVocê já pertence a um clã."));
            return;
        }

        if (getConfig().contains("clans." + name)) {
            p.sendMessage(color("&cEsse nome já está sendo usado."));
            return;
        }

        getConfig().set("clans." + name + ".leader",
                p.getUniqueId().toString());

        getConfig().set("clans." + name + ".members",
                List.of(p.getUniqueId().toString()));

        getConfig().set("clans." + name + ".color", "GOLD");
        getConfig().set("player-clans." + p.getUniqueId(), name);

        saveConfig();

        p.sendMessage(color("&aClã &f" + name + " &acriado!"));
        openClanColors(p);
    }

    private void inviteToClan(Player leader, UUID targetId) {
        String clan = getClan(leader);

        if (clan == null || !isClanLeader(leader, clan)) {
            leader.sendMessage(color("&cSomente o líder pode convidar."));
            return;
        }

        Player target = Bukkit.getPlayer(targetId);

        if (target == null) {
            leader.sendMessage(color("&cJogador offline."));
            return;
        }

        if (getClan(target) != null) {
            leader.sendMessage(color("&cEsse jogador já pertence a um clã."));
            return;
        }

        clanInvites.put(targetId, clan);

        target.sendMessage(color(
                "&eVocê foi convidado para o clã &f" + clan
                + "&e. Use &a/clanaccept &eou &c/clandeny&e."
        ));

        leader.sendMessage(color("&aConvite enviado."));
    }

    private void acceptClan(Player p) {
        String clan = clanInvites.remove(p.getUniqueId());

        if (clan == null || !getConfig().contains("clans." + clan)) {
            p.sendMessage(color("&cVocê não tem convite válido."));
            return;
        }

        if (getClan(p) != null) {
            p.sendMessage(color("&cVocê já pertence a um clã."));
            return;
        }

        List<String> members = getConfig().getStringList(
                "clans." + clan + ".members"
        );

        if (!members.contains(p.getUniqueId().toString())) {
            members.add(p.getUniqueId().toString());
        }

        getConfig().set("clans." + clan + ".members", members);
        getConfig().set("player-clans." + p.getUniqueId(), clan);

        saveConfig();

        p.sendMessage(color("&aVocê entrou no clã &f" + clan + "&a!"));
    }

    private void denyClan(Player p) {
        if (clanInvites.remove(p.getUniqueId()) == null) {
            p.sendMessage(color("&cVocê não tem convite pendente."));
            return;
        }

        p.sendMessage(color("&eConvite recusado."));
    }

    private void transferClan(Player leader, UUID targetId) {
        String clan = getClan(leader);

        if (clan == null || !isClanLeader(leader, clan)) {
            leader.sendMessage(color("&cSomente o líder pode transferir."));
            return;
        }

        if (!clan.equals(getConfig().getString(
                "player-clans." + targetId
        ))) {
            leader.sendMessage(color("&cEsse jogador não pertence ao clã."));
            return;
        }

        getConfig().set("clans." + clan + ".leader", targetId.toString());
        saveConfig();

        leader.sendMessage(color("&aLiderança transferida!"));

        Player target = Bukkit.getPlayer(targetId);

        if (target != null) {
            target.sendMessage(color("&aVocê agora é o líder do clã " + clan + "!"));
        }
    }

    private void deleteClan(Player p) {
        String clan = getClan(p);

        if (clan == null || !isClanLeader(p, clan)) {
            p.sendMessage(color("&cSomente o líder pode excluir o clã."));
            return;
        }

        List<String> members = getConfig().getStringList(
                "clans." + clan + ".members"
        );

        for (String member : members) {
            getConfig().set("player-clans." + member, null);
        }

        getConfig().set("clans." + clan, null);
        saveConfig();

        p.sendMessage(color("&cClã excluído."));
        openClans(p);
    }

    // =====================================
    // CLIQUES NOS MENUS
    // =====================================

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;

        if (!(e.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }

        e.setCancelled(true);

        if (e.getClickedInventory() != e.getView().getTopInventory()) return;

        ItemStack clicked = e.getCurrentItem();

        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = e.getSlot();

        if (slot == 22 && holder.menu != Menu.MAIN) {
            openMain(p);
            return;
        }

        switch (holder.menu) {
            case MAIN -> {
                if (slot == 10) openPlayers(p);
                if (slot == 12) openHomes(p);
                if (slot == 14) openTeleports(p);
                if (slot == 16) openClans(p);
            }

            case PLAYERS -> {
                UUID target = readPlayer(clicked);
                if (target != null) openPlayerActions(p, target);
            }

            case PLAYER_ACTIONS -> {
                if (slot == 11) {
                    requestTeleport(p, holder.target, false);
                    p.closeInventory();
                }

                if (slot == 15) {
                    requestTeleport(p, holder.target, true);
                    p.closeInventory();
                }
            }

            case HOMES -> {
                if (slot == 11) {
                    p.closeInventory();
                    prompts.put(p.getUniqueId(), Prompt.HOME);
                    p.sendMessage(color("&eDigite no chat o nome da sua home:"));
                }

                if (slot == 13) openHomeList(p, false);
                if (slot == 15) openHomeList(p, true);
            }

            case HOME_LIST -> {
                String home = getItemName(clicked);
                Location loc = getConfig().getLocation(
                        "homes." + p.getUniqueId() + "." + home
                );

                if (loc != null) {
                    p.closeInventory();
                    startTeleport(p, loc, "home " + home);
                } else {
                    p.sendMessage(color("&cHome não encontrada."));
                }
            }

            case HOME_DELETE -> {
                String home = getItemName(clicked);
                String path = "homes." + p.getUniqueId() + "." + home;

                if (getConfig().contains(path)) {
                    getConfig().set(path, null);
                    saveConfig();
                    p.sendMessage(color("&aHome apagada."));
                    openHomeList(p, true);
                }
            }

            case TELEPORTS -> {
                if (slot == 11) {
                    p.closeInventory();
                    teleportToConfig(p, "locations.pvp", "arena");
                }

                if (slot == 13) {
                    p.closeInventory();
                    startRtp(p);
                }

                if (slot == 15) {
                    p.closeInventory();
                    teleportToConfig(p, "locations.lobby", "lobby");
                }
            }

            case CLANS -> {
                if (slot == 13 && getClan(p) == null) {
                    p.closeInventory();
                    prompts.put(p.getUniqueId(), Prompt.CLAN);
                    p.sendMessage(color("&eDigite no chat o nome do seu clã:"));
                }

                if (slot == 11) openClanManage(p);
                if (slot == 15) openClanColors(p);
            }

            case CLAN_MANAGE -> {
                if (slot == 10) openClanPlayers(p, false);
                if (slot == 12) openClanPlayers(p, true);
                if (slot == 14) openClanColors(p);
                if (slot == 16) deleteClan(p);
            }

            case CLAN_INVITE -> {
                UUID target = readPlayer(clicked);
                if (target != null) {
                    inviteToClan(p, target);
                    p.closeInventory();
                }
            }

            case CLAN_TRANSFER -> {
                UUID target = readPlayer(clicked);
                if (target != null) {
                    transferClan(p, target);
                    p.closeInventory();
                }
            }

            case CLAN_COLORS -> {
                if (slot >= 9 && slot <= 18) {
                    String clan = getClan(p);

                    if (clan == null) {
                        p.sendMessage(color("&cVocê não pertence a um clã."));
                        return;
                    }

                    String[] colors = {
                            "RED", "GOLD", "YELLOW", "GREEN",
                            "DARK_GREEN", "AQUA", "BLUE",
                            "LIGHT_PURPLE", "DARK_PURPLE", "WHITE"
                    };

                    getConfig().set(
                            "clans." + clan + ".color",
                            colors[slot - 9]
                    );

                    saveConfig();

                    p.sendMessage(color("&aCor do clã atualizada!"));
                    openClans(p);
                }
            }
        }
    }

    // =====================================
    // BÚSSOLA E MORTE
    // =====================================

    @EventHandler
    public void onFirstJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String path = "compass-issued." + p.getUniqueId();

        // Entrega uma única vez. Não devolve a bússola após a morte.
        if (getConfig().getBoolean(path, false)) return;

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;

            HashMap<Integer, ItemStack> leftover =
                    p.getInventory().addItem(createCompass());

            for (ItemStack stack : leftover.values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), stack);
            }

            getConfig().set(path, true);
            saveConfig();
        }, 20L);
    }

    @EventHandler
    public void onCompassUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR
                && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        if (!isGodsmcCompass(e.getItem())) return;

        e.setCancelled(true);
        openMain(e.getPlayer());
    }

    // Não existe evento devolvendo a bússola na morte ou no renascimento.
    // O Minecraft mantém o comportamento normal de dropar os itens.

    // =====================================
    // HOMES E CLÃS PELO CHAT
    // =====================================

    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        Prompt prompt = prompts.remove(p.getUniqueId());

        if (prompt == null) return;

        e.setCancelled(true);
        String value = e.getMessage().trim();

        Bukkit.getScheduler().runTask(this, () -> {
            if (!p.isOnline()) return;

            if (value.length() < 1 || value.length() > 16
                    || !value.matches("[a-zA-Z0-9_-]+")) {
                p.sendMessage(color(
                        "&cUse de 1 a 16 caracteres: letras, números, _ ou -."
                ));
                return;
            }

            if (prompt == Prompt.HOME) {
                String path = "homes." + p.getUniqueId() + "." + value;

                if (getConfig().contains(path)) {
                    p.sendMessage(color("&cVocê já tem uma home com esse nome."));
                    return;
                }

                getConfig().set(path, p.getLocation());
                saveConfig();

                p.sendMessage(color("&aHome &f" + value + " &acriada!"));
            }

            if (prompt == Prompt.CLAN) {
                createClan(p, value);
            }
        });
    }

    // =====================================
    // SAÍDA DO JOGADOR
    // =====================================

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();

        cancelTeleport(id);
        prompts.remove(id);
        clanInvites.remove(id);

        requests.remove(id);
        requests.values().removeIf(
                request -> request.requester().equals(id)
        );
    }

    // =====================================
    // COMANDOS
    // =====================================

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        String cmd = command.getName().toLowerCase();

        if (cmd.equals("menu")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Use este comando dentro do jogo.");
                return true;
            }

            openMain(p);
            return true;
        }

        if (cmd.equals("rtp")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Use este comando dentro do jogo.");
                return true;
            }

            startRtp(p);
            return true;
        }

        if (cmd.equals("godsmc")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Use este comando dentro do jogo.");
                return true;
            }

            if (args.length == 0 || args[0].equalsIgnoreCase("menu")) {
                openMain(p);
                return true;
            }

            if (!p.hasPermission("godsmc.admin")) {
                p.sendMessage(color("&cVocê não tem permissão."));
                return true;
            }

            if (args[0].equalsIgnoreCase("setlobby")) {
                getConfig().set("locations.lobby", p.getLocation());
                saveConfig();
                p.sendMessage(color("&aLobby configurado!"));
                return true;
            }

            if (args[0].equalsIgnoreCase("setpvp")) {
                getConfig().set("locations.pvp", p.getLocation());
                saveConfig();
                p.sendMessage(color("&aArena configurada!"));
                return true;
            }

            p.sendMessage(color("&e/godsmc"));
            p.sendMessage(color("&e/godsmc setlobby"));
            p.sendMessage(color("&e/godsmc setpvp"));
            return true;
        }

        if (!(sender instanceof Player p)) {
            sender.sendMessage("Este comando só pode ser usado por jogadores.");
            return true;
        }

        switch (cmd) {
            case "tpaccept" -> acceptTeleport(p);
            case "tpdeny" -> denyTeleport(p);
            case "clanaccept" -> acceptClan(p);
            case "clandeny" -> denyClan(p);
        }

        return true;
    }
}
