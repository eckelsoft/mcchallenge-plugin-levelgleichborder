package org.eckelsoft.levelGleichBorder;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.LootTables;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public final class LevelGleichBorder extends JavaPlugin implements Listener {

    private final Map<UUID, Integer> playerLevelContributions = new HashMap<>();
    private final NamespacedKey wandKey = new NamespacedKey(this, "challenge_wand");

    private boolean isRunning = false;
    private int secondsPlayed = 0;
    private boolean showTimer = false;
    private int messageLevel = 1;

    private final double initialRadius = 1.0;
    private Location overworldCenter = null;
    private Location netherCenter = null;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadData();

        Bukkit.getPluginManager().registerEvents(this, this);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            final Commands commands = event.registrar();
            commands.register(
                    Commands.literal("challenge")
                            .then(Commands.literal("start").executes(ctx -> handleCommand(ctx.getSource().getSender(), "start")))
                            .then(Commands.literal("pause").executes(ctx -> handleCommand(ctx.getSource().getSender(), "pause")))
                            .then(Commands.literal("stop").executes(ctx -> handleCommand(ctx.getSource().getSender(), "stop")))
                            .then(Commands.literal("reset").executes(ctx -> handleCommand(ctx.getSource().getSender(), "reset")))
                            .then(Commands.literal("timer").executes(ctx -> handleCommand(ctx.getSource().getSender(), "timer")))
                            .then(Commands.literal("info").executes(ctx -> handleCommand(ctx.getSource().getSender(), "info")))
                            .then(Commands.literal("tpstart").executes(ctx -> handleCommand(ctx.getSource().getSender(), "tpstart")))
                            .then(Commands.literal("wand").executes(ctx -> handleCommand(ctx.getSource().getSender(), "wand")))
                            .then(Commands.literal("debug")
                                    .then(Commands.argument("level", IntegerArgumentType.integer(0, 2))
                                            .executes(ctx -> {
                                                int lvl = IntegerArgumentType.getInteger(ctx, "level");
                                                return setDebugLevel(ctx.getSource().getSender(), lvl);
                                            })
                                    )
                            )
                            .build(),
                    "Challenge Control",
                    List.of("lg")
            );
        });

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (isRunning) {
                secondsPlayed++;
                if (showTimer) sendActionbar();
                spawnBorderParticles();
                if (secondsPlayed % 60 == 0) saveData();
            }
        }, 20L, 20L);
    }

    @Override
    public void onDisable() {
        saveData();
    }

    private void loadData() {
        FileConfiguration config = getConfig();
        secondsPlayed = config.getInt("progress.seconds", 0);
        isRunning = config.getBoolean("progress.isRunning", false);
        showTimer = config.getBoolean("settings.showTimer", false);
        messageLevel = config.getInt("settings.messageLevel", 1);
        overworldCenter = config.getLocation("locations.overworld");
        netherCenter = config.getLocation("locations.nether");

        playerLevelContributions.clear();
        ConfigurationSection playersSection = config.getConfigurationSection("players");
        if (playersSection != null) {
            for (String uuidString : playersSection.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(uuidString);
                    int levels = config.getInt("players." + uuidString + ".levels");
                    playerLevelContributions.put(uuid, levels);
                } catch (IllegalArgumentException ignored) { }
            }
        }
    }

    private void saveData() {
        FileConfiguration config = getConfig();
        config.set("progress.seconds", secondsPlayed);
        config.set("progress.isRunning", isRunning);
        config.set("settings.showTimer", showTimer);
        config.set("settings.messageLevel", messageLevel);
        config.set("locations.overworld", overworldCenter);
        config.set("locations.nether", netherCenter);

        for (Map.Entry<UUID, Integer> entry : playerLevelContributions.entrySet()) {
            config.set("players." + entry.getKey().toString() + ".levels", entry.getValue());
        }
        saveConfig();
    }

    private double getCurrentTotalRadius() {
        int totalLevels = playerLevelContributions.values().stream().mapToInt(Integer::intValue).sum();
        return initialRadius + totalLevels;
    }

    private int setDebugLevel(CommandSender sender, int level) {
        this.messageLevel = level;
        saveData();
        String desc = switch (level) {
            case 0 -> "Silent (Cinematic)";
            case 1 -> "Events Only (No Warnings)";
            default -> "All Messages (Default)";
        };
        sender.sendMessage(Component.text("Debug Level set to: " + level + " | " + desc, NamedTextColor.AQUA));
        return 1;
    }

    private ItemStack createChallengeWand() {
        ItemStack stick = new ItemStack(Material.STICK);
        ItemMeta meta = stick.getItemMeta();
        meta.displayName(Component.text("Challenge Wand", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD));
        meta.lore(List.of(
                Component.text("Left-Click: Teleport to Start", NamedTextColor.GRAY),
                Component.text("Right-Click: Show Info", NamedTextColor.GRAY)
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BOOLEAN, true);
        stick.setItemMeta(meta);
        return stick;
    }

    private int handleCommand(CommandSender sender, String action) {
        if (!(sender instanceof Player player)) return 1;
        switch (action) {
            case "start" -> {
                isRunning = true;
                if (overworldCenter == null) overworldCenter = player.getLocation();
                for (World w : Bukkit.getWorlds()) w.getWorldBorder().reset();

                checkAndTeleportPlayer(player);
                saveData();

                // Give Wand to everyone who doesn't have one
                //ItemStack wand = createChallengeWand();
                //for (Player p : Bukkit.getOnlinePlayers()) {
                //    if (!p.getInventory().contains(Material.STICK)) {
                //        p.getInventory().addItem(wand);
                //    }
                //}

                if (messageLevel >= 1) Bukkit.broadcast(Component.text("Challenge started!", NamedTextColor.GREEN));
            }
            case "pause" -> {
                isRunning = false;
                saveData();
                if (messageLevel >= 1) Bukkit.broadcast(Component.text("Challenge paused.", NamedTextColor.YELLOW));
            }
            case "stop" -> {
                isRunning = false;
                saveData();
                if (messageLevel >= 1) Bukkit.broadcast(Component.text("Challenge stopped.", NamedTextColor.RED));
            }
            case "reset" -> {
                isRunning = false;
                playerLevelContributions.clear();
                secondsPlayed = 0;
                overworldCenter = null;
                netherCenter = null;
                saveData();
                if (messageLevel >= 1) Bukkit.broadcast(Component.text("Challenge completely reset!", NamedTextColor.DARK_RED));
            }
            case "timer" -> {
                showTimer = !showTimer;
                saveData();
                player.sendMessage(Component.text("Timer visibility toggled.", NamedTextColor.GRAY));
            }
            case "tpstart" -> {
                Location target = (player.getWorld().getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
                if (target != null) {
                    player.teleport(target.clone().add(0, 1, 0));
                    player.sendMessage(Component.text("Teleported to center.", NamedTextColor.GREEN));
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1, 1);
                } else {
                    player.sendMessage(Component.text("Center not set for this world yet.", NamedTextColor.RED));
                }
            }
            case "wand" -> {
                player.getInventory().addItem(createChallengeWand());
                player.sendMessage(Component.text("You received the Challenge Wand.", NamedTextColor.LIGHT_PURPLE));
            }
            case "info" -> {
                double radius = getCurrentTotalRadius();
                player.sendMessage(Component.text("--- Challenge Info ---", NamedTextColor.GOLD));
                player.sendMessage(Component.text("Total Time: ", NamedTextColor.GRAY).append(Component.text(formatTime(secondsPlayed), NamedTextColor.WHITE)));
                player.sendMessage(Component.text("Border Radius: ", NamedTextColor.GRAY).append(Component.text((int)radius + " blocks", NamedTextColor.WHITE)));
                player.sendMessage(Component.text("Contributions:", NamedTextColor.GRAY));

                playerLevelContributions.forEach((uuid, levels) -> {
                    String name = Bukkit.getOfflinePlayer(uuid).getName();
                    if (name == null) name = "Unknown";
                    player.sendMessage(Component.text("- " + name + ": ", NamedTextColor.GRAY)
                            .append(Component.text(levels + " levels", NamedTextColor.GREEN)));
                });
            }
        }
        return 1;
    }

    // --- Events ---

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getItem() == null || event.getItem().getType() != Material.STICK) return;
        ItemMeta meta = event.getItem().getItemMeta();
        if (meta == null || !meta.getPersistentDataContainer().has(wandKey, PersistentDataType.BOOLEAN)) return;

        Player player = event.getPlayer();
        if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            handleCommand(player, "tpstart");
        } else if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            handleCommand(player, "info");
        }
    }

    @EventHandler
    public void onLevel(PlayerLevelChangeEvent event) {
        if (!isRunning) return;

        if (event.getNewLevel() > event.getOldLevel()) {
            int levelsGained = event.getNewLevel() - event.getOldLevel();
            UUID uuid = event.getPlayer().getUniqueId();

            int oldTotal = playerLevelContributions.getOrDefault(uuid, 0);
            int newTotal = oldTotal + levelsGained;
            playerLevelContributions.put(uuid, newTotal);

            saveData();

            event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1, 2);

            if (messageLevel >= 1) {
                Component msg = Component.text("Border grew by " + levelsGained + " blocks!", NamedTextColor.GREEN);
                for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(msg);
            }

            // REWARD SYSTEM: Every 10 levels accumulated by THIS player
            for (int i = oldTotal + 1; i <= newTotal; i++) {
                if (i % 10 == 0) {
                    giveEndCityLoot(event.getPlayer(), i);
                }
            }
        }
    }

    private void giveEndCityLoot(Player player, int milestone) {
        LootTable lootTable = Bukkit.getLootTable(LootTables.END_CITY_TREASURE.getKey());
        LootContext context = new LootContext.Builder(player.getLocation()).build();
        Collection<ItemStack> items = lootTable.populateLoot(new Random(), context);

        if (!items.isEmpty()) {
            HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(items.toArray(new ItemStack[0]));

            // Drop leftovers on ground
            for (ItemStack drop : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }

            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
            if (messageLevel >= 1) {
                player.sendMessage(Component.text("Reward! ", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.text("You did " + milestone + " border levels. Check your inventory!", NamedTextColor.YELLOW)));
            }
        }
    }

    // --- Existing Helper Methods ---

    private void spawnBorderParticles() {
        double radius = getCurrentTotalRadius();

        for (Player player : Bukkit.getOnlinePlayers()) {
            World world = player.getWorld();
            if (world.getEnvironment() == World.Environment.THE_END) continue;

            Location center = (world.getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
            if (center == null) continue;

            double minX = center.getX() - radius;
            double maxX = center.getX() + radius;
            double minZ = center.getZ() - radius;
            double maxZ = center.getZ() + radius;

            double pY = player.getLocation().getY();

            for (double y = pY - 1; y < pY + 4; y += 1.0) {
                for (double x = minX; x <= maxX; x += 1.0) {
                    if (player.getLocation().distanceSquared(new Location(world, x, y, minZ)) < 1600)
                        player.spawnParticle(Particle.DUST, x, y, minZ, 1, new Particle.DustOptions(Color.RED, 1));

                    if (player.getLocation().distanceSquared(new Location(world, x, y, maxZ)) < 1600)
                        player.spawnParticle(Particle.DUST, x, y, maxZ, 1, new Particle.DustOptions(Color.RED, 1));
                }
                for (double z = minZ; z <= maxZ; z += 1.0) {
                    if (player.getLocation().distanceSquared(new Location(world, minX, y, z)) < 1600)
                        player.spawnParticle(Particle.DUST, minX, y, z, 1, new Particle.DustOptions(Color.RED, 1));

                    if (player.getLocation().distanceSquared(new Location(world, maxX, y, z)) < 1600)
                        player.spawnParticle(Particle.DUST, maxX, y, z, 1, new Particle.DustOptions(Color.RED, 1));
                }
            }
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (!isRunning) return;
        Player player = event.getPlayer();
        if (player.getWorld().getEnvironment() == World.Environment.THE_END) return;

        Location center = (player.getWorld().getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
        if (center == null) return;

        double radius = getCurrentTotalRadius();
        double xDiff = Math.abs(event.getTo().getX() - center.getX());
        double zDiff = Math.abs(event.getTo().getZ() - center.getZ());

        if (xDiff > radius || zDiff > radius) {
            event.setCancelled(true);
            if (messageLevel >= 2) {
                player.sendMessage(Component.text("You reached the border!", NamedTextColor.RED));
            }
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (overworldCenter != null && isRunning) {
            if (isOutside(event.getRespawnLocation())) {
                event.setRespawnLocation(overworldCenter);
            }
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (isRunning && isOutside(event.getBlock().getLocation())) {
            event.setCancelled(true);
            if (messageLevel >= 2) {
                event.getPlayer().sendMessage(Component.text("You cannot break blocks outside the border!", NamedTextColor.RED));
            }
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (isRunning && isOutside(event.getBlock().getLocation())) {
            event.setCancelled(true);
            if (messageLevel >= 2) {
                event.getPlayer().sendMessage(Component.text("You cannot place blocks outside the border!", NamedTextColor.RED));
            }
        }
    }

    private boolean isOutside(Location loc) {
        if (loc.getWorld().getEnvironment() == World.Environment.THE_END) return false;
        Location center = (loc.getWorld().getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
        if (center == null) return false;

        double radius = getCurrentTotalRadius();
        return Math.abs(loc.getX() - center.getX()) > radius || Math.abs(loc.getZ() - center.getZ()) > radius;
    }

    private void checkAndTeleportPlayer(Player player) {
        Location center = (player.getWorld().getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
        if (center != null && isOutside(player.getLocation())) {
            player.teleport(center.clone().add(0, 1, 0));
        }
    }

    private void sendActionbar() {
        int totalLevels = playerLevelContributions.values().stream().mapToInt(Integer::intValue).sum();
        double radius = (initialRadius + totalLevels);

        Component message = Component.text("Time: ", NamedTextColor.GOLD)
                .append(Component.text(formatTime(secondsPlayed), NamedTextColor.YELLOW))
                .append(Component.text(" | Border Radius: ", NamedTextColor.GOLD))
                .append(Component.text((int)radius, NamedTextColor.GREEN));

        for (Player p : Bukkit.getOnlinePlayers()) p.sendActionBar(message);
    }

    private String formatTime(int seconds) {
        return String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        if (event.getPlayer().getWorld().getEnvironment() == World.Environment.NETHER && netherCenter == null) {
            netherCenter = event.getPlayer().getLocation();
            saveData();
            if (messageLevel >= 1) {
                Bukkit.broadcast(Component.text("Nether Center set!", NamedTextColor.RED));
            }
        }
    }
}