package org.eckelsoft.levelGleichBorder;

import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class LevelGleichBorder extends JavaPlugin implements Listener {

    private int maxReachedLevel = 0;
    private boolean isRunning = false;
    private int secondsPlayed = 0;
    private boolean showTimer = true;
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
                            .build(),
                    "Challenge Steuerung",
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
        maxReachedLevel = config.getInt("progress.level", 0);
        secondsPlayed = config.getInt("progress.seconds", 0);
        isRunning = config.getBoolean("progress.isRunning", false);
        showTimer = config.getBoolean("settings.showTimer", true);
        overworldCenter = config.getLocation("locations.overworld");
        netherCenter = config.getLocation("locations.nether");
    }

    private void saveData() {
        FileConfiguration config = getConfig();
        config.set("progress.level", maxReachedLevel);
        config.set("progress.seconds", secondsPlayed);
        config.set("progress.isRunning", isRunning);
        config.set("settings.showTimer", showTimer);
        config.set("locations.overworld", overworldCenter);
        config.set("locations.nether", netherCenter);
        saveConfig();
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
                Bukkit.broadcast(Component.text("Challenge gestartet!", NamedTextColor.GOLD));
            }
            case "pause" -> {
                isRunning = false;
                saveData();
            }
            case "stop" -> {
                isRunning = false;
                saveData();
            }
            case "reset" -> {
                isRunning = false;
                maxReachedLevel = 0;
                secondsPlayed = 0;
                overworldCenter = null;
                netherCenter = null;
                saveData();
                Bukkit.broadcast(Component.text("Challenge komplett zurückgesetzt!", NamedTextColor.RED));
            }
            case "timer" -> {
                showTimer = !showTimer;
                saveData();
            }
            case "info" -> player.sendMessage(Component.text("Max Level: " + maxReachedLevel + " | Zeit: " + formatTime(secondsPlayed), NamedTextColor.GREEN));
        }
        return 1;
    }

    private void spawnBorderParticles() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            World world = player.getWorld();
            if (world.getEnvironment() == World.Environment.THE_END) continue;
            Location center = (world.getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
            if (center == null) continue;

            double radius = initialRadius + maxReachedLevel;
            double minX = center.getX() - radius, maxX = center.getX() + radius;
            double minZ = center.getZ() - radius, maxZ = center.getZ() + radius;

            for (double y = player.getLocation().getY() - 1; y < player.getLocation().getY() + 3; y++) {
                for (double x = minX; x <= maxX; x += 0.5) {
                    player.spawnParticle(Particle.DUST, x, y, minZ, 1, new Particle.DustOptions(Color.RED, 1));
                    player.spawnParticle(Particle.DUST, x, y, maxZ, 1, new Particle.DustOptions(Color.RED, 1));
                }
                for (double z = minZ; z <= maxZ; z += 0.5) {
                    player.spawnParticle(Particle.DUST, minX, y, z, 1, new Particle.DustOptions(Color.RED, 1));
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

        double radius = initialRadius + maxReachedLevel;
        if (Math.abs(event.getTo().getX() - center.getX()) > radius || Math.abs(event.getTo().getZ() - center.getZ()) > radius) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (overworldCenter != null) event.setRespawnLocation(overworldCenter);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (isRunning && isOutside(event.getBlock().getLocation())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (isRunning && isOutside(event.getBlock().getLocation())) event.setCancelled(true);
    }

    private boolean isOutside(Location loc) {
        if (loc.getWorld().getEnvironment() == World.Environment.THE_END) return false;
        Location center = (loc.getWorld().getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
        if (center == null) return false;
        double radius = initialRadius + maxReachedLevel;
        return Math.abs(loc.getX() - center.getX()) > radius || Math.abs(loc.getZ() - center.getZ()) > radius;
    }

    private void checkAndTeleportPlayer(Player player) {
        Location center = (player.getWorld().getEnvironment() == World.Environment.NETHER) ? netherCenter : overworldCenter;
        if (center != null && isOutside(player.getLocation())) player.teleport(center.clone().add(0, 0.5, 0));
    }

    private void sendActionbar() {
        Component message = Component.text("Zeit: " + formatTime(secondsPlayed) + " | Level-Ziel: " + (maxReachedLevel + 1), NamedTextColor.GOLD);
        for (Player p : Bukkit.getOnlinePlayers()) p.sendActionBar(message);
    }

    private String formatTime(int seconds) {
        return String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }

    @EventHandler
    public void onLevel(PlayerLevelChangeEvent event) {
        if (isRunning && event.getNewLevel() > maxReachedLevel) {
            maxReachedLevel = event.getNewLevel();
            saveData();
            event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1, 1);
        }
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        if (event.getPlayer().getWorld().getEnvironment() == World.Environment.NETHER && netherCenter == null) {
            netherCenter = event.getPlayer().getLocation();
            saveData();
        }
    }
}