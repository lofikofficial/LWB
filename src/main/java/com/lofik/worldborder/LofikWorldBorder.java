package com.lofik.worldborder;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LofikWorldBorder extends JavaPlugin implements CommandExecutor, TabCompleter {

    private File messagesFile;
    private FileConfiguration messagesConfig;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        createMessagesFile();

        if (getCommand("lwb") != null) {
            getCommand("lwb").setExecutor(this);
            getCommand("lwb").setTabCompleter(this);
        }

        loadSavedBorders();
        getLogger().info("LofikWorldBorder успешно запущен!");
    }

    @Override
    public void onDisable() {
        getLogger().info("LofikWorldBorder выключен.");
    }

    private void createMessagesFile() {
        messagesFile = new File(getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            messagesFile.getParentFile().mkdirs();
            saveResource("messages.yml", false);
        }
        messagesConfig = YamlConfiguration.loadConfiguration(messagesFile);
    }

    private String getMsg(String path) {
        return messagesConfig.getString(path, "&6&l[LWB] &cMissing message: " + path);
    }

    private void reloadAllConfigs() {
        reloadConfig();
        createMessagesFile();
    }

    private void saveBorderToConfig(String worldName, double size) {
        getConfig().set("saved-borders." + worldName, size);
        saveConfig();
    }

    private void loadSavedBorders() {
        if (getConfig().isConfigurationSection("saved-borders")) {
            for (String worldName : getConfig().getConfigurationSection("saved-borders").getKeys(false)) {
                double size = getConfig().getDouble("saved-borders." + worldName);
                World world = Bukkit.getWorld(worldName);
                if (world != null) {
                    applyBorderSilently(world, size);
                }
            }
        }
    }

    private void applyBorderSilently(World world, double radius) {
        org.bukkit.WorldBorder border = world.getWorldBorder();
        border.setCenter(0.0, 0.0);
        // Диаметр границы в Minecraft равен радиусу * 2, чтобы граница стояла ровно по координате
        border.setSize(radius * 2.0, 0L);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            sender.sendMessage(parseMessage(getMsg("usage-main")));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("lofikworldborder.reload")) {
                sender.sendMessage(parseMessage(getMsg("no-permission")));
                return true;
            }
            reloadAllConfigs();
            loadSavedBorders();
            sender.sendMessage(parseMessage(getMsg("reload")));
            return true;
        }

        if (args[0].equalsIgnoreCase("worldborder")) {
            if (args.length < 2) {
                sender.sendMessage(parseMessage(getMsg("usage-main")));
                return true;
            }

            if (args[1].equalsIgnoreCase("set")) {
                if (!sender.hasPermission("lofikworldborder.set")) {
                    sender.sendMessage(parseMessage(getMsg("no-permission")));
                    return true;
                }
                if (args.length < 5) {
                    sender.sendMessage(parseMessage(getMsg("usage-set")));
                    return true;
                }

                try {
                    double sizeX = Double.parseDouble(args[2]);
                    double sizeZ = Double.parseDouble(args[3]);
                    String targetWorldName = args[4];
                    double maxRadius = Math.max(sizeX, sizeZ);

                    if (targetWorldName.equals("**")) {
                        for (World world : Bukkit.getWorlds()) {
                            applyBorderSilently(world, maxRadius);
                            saveBorderToConfig(world.getName(), maxRadius);
                        }
                        String msg = getMsg("border-set-all")
                                .replace("%size_x%", String.valueOf(sizeX))
                                .replace("%size_z%", String.valueOf(sizeZ));
                        sender.sendMessage(parseMessage(msg));
                    } else if (targetWorldName.equals("*")) {
                        List<String> defaultWorlds = List.of("world", "world_nether", "world_the_end");
                        for (World world : Bukkit.getWorlds()) {
                            if (defaultWorlds.contains(world.getName())) {
                                applyBorderSilently(world, maxRadius);
                                saveBorderToConfig(world.getName(), maxRadius);
                            }
                        }
                        String msg = getMsg("border-set-all")
                                .replace("%size_x%", String.valueOf(sizeX))
                                .replace("%size_z%", String.valueOf(sizeZ));
                        sender.sendMessage(parseMessage(msg));
                    } else {
                        World world = Bukkit.getWorld(targetWorldName);
                        if (world == null) {
                            String msg = getMsg("world-not-found").replace("%world%", targetWorldName);
                            sender.sendMessage(parseMessage(msg));
                            return true;
                        }
                        applyBorderSilently(world, maxRadius);
                        saveBorderToConfig(world.getName(), maxRadius);
                        String msg = getMsg("border-set-one")
                                .replace("%world%", world.getName())
                                .replace("%size_x%", String.valueOf(sizeX))
                                .replace("%size_z%", String.valueOf(sizeZ));
                        sender.sendMessage(parseMessage(msg));
                    }
                } catch (NumberFormatException e) {
                    sender.sendMessage(parseMessage(getMsg("number-error")));
                }
                return true;
            }

            if (args[1].equalsIgnoreCase("reset")) {
                if (!sender.hasPermission("lofikworldborder.reset")) {
                    sender.sendMessage(parseMessage(getMsg("no-permission")));
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(parseMessage(getMsg("usage-reset")));
                    return true;
                }

                String targetWorldName = args[2];
                double defaultRadius = 15_000_000.0; // 30кк диаметр по умолчанию

                if (targetWorldName.equals("**")) {
                    for (World world : Bukkit.getWorlds()) {
                        applyBorderSilently(world, defaultRadius);
                        if (getConfig().isSet("saved-borders." + world.getName())) {
                            getConfig().set("saved-borders." + world.getName(), null);
                        }
                    }
                    saveConfig();
                    sender.sendMessage(parseMessage(getMsg("border-reset-all")));
                } else if (targetWorldName.equals("*")) {
                    List<String> defaultWorlds = List.of("world", "world_nether", "world_the_end");
                    for (World world : Bukkit.getWorlds()) {
                        if (defaultWorlds.contains(world.getName())) {
                            applyBorderSilently(world, defaultRadius);
                            if (getConfig().isSet("saved-borders." + world.getName())) {
                                getConfig().set("saved-borders." + world.getName(), null);
                            }
                        }
                    }
                    saveConfig();
                    sender.sendMessage(parseMessage(getMsg("border-reset-all")));
                } else {
                    World world = Bukkit.getWorld(targetWorldName);
                    if (world == null) {
                        String msg = getMsg("world-not-found").replace("%world%", targetWorldName);
                        sender.sendMessage(parseMessage(msg));
                        return true;
                    }
                    applyBorderSilently(world, defaultRadius);
                    if (getConfig().isSet("saved-borders." + world.getName())) {
                        getConfig().set("saved-borders." + world.getName(), null);
                        saveConfig();
                    }
                    String msg = getMsg("border-reset-one").replace("%world%", world.getName());
                    sender.sendMessage(parseMessage(msg));
                }
                return true;
            }
        }

        sender.sendMessage(parseMessage(getMsg("usage-main")));
        return true;
    }

    private Component parseMessage(String message) {
        if (message == null) return Component.empty();

        Pattern hexPattern = Pattern.compile("&#([A-Fa-f0-9]{6})");
        Matcher matcher = hexPattern.matcher(message);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(sb, "<reset><#" + matcher.group(1) + ">");
        }
        matcher.appendTail(sb);
        message = sb.toString();

        message = message.replace("&0", "<reset><black>")
                .replace("&1", "<reset><dark_blue>")
                .replace("&2", "<reset><dark_green>")
                .replace("&3", "<reset><dark_aqua>")
                .replace("&4", "<reset><dark_red>")
                .replace("&5", "<reset><dark_purple>")
                .replace("&6", "<reset><gold>")
                .replace("&7", "<reset><gray>")
                .replace("&8", "<reset><dark_gray>")
                .replace("&9", "<reset><blue>")
                .replace("&a", "<reset><green>")
                .replace("&b", "<reset><aqua>")
                .replace("&c", "<reset><red>")
                .replace("&d", "<reset><light_purple>")
                .replace("&e", "<reset><yellow>")
                .replace("&f", "<reset><white>")
                .replace("&l", "<bold>")
                .replace("&m", "<strikethrough>")
                .replace("&n", "<underlined>")
                .replace("&o", "<italic>")
                .replace("&r", "<reset>");

        try {
            return MiniMessage.miniMessage().deserialize(message);
        } catch (Exception e) {
            return LegacyComponentSerializer.legacy('&').deserialize(ChatColor.translateAlternateColorCodes('&', message));
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            if (sender.hasPermission("lofikworldborder.reload")) completions.add("reload");
            if (sender.hasPermission("lofikworldborder.set") || sender.hasPermission("lofikworldborder.reset")) {
                completions.add("worldborder");
            }
            return filter(completions, args[0]);
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("worldborder")) {
            if (sender.hasPermission("lofikworldborder.set")) completions.add("set");
            if (sender.hasPermission("lofikworldborder.reset")) completions.add("reset");
            return filter(completions, args[1]);
        }

        if (args[0].equalsIgnoreCase("worldborder") && args[1].equalsIgnoreCase("set")) {
            if (args.length == 3) {
                completions.add("<size_x>");
                return filter(completions, args[2]);
            }
            if (args.length == 4) {
                completions.add("<size_z>");
                return filter(completions, args[3]);
            }
            if (args.length == 5) {
                completions.add("*");
                completions.add("**");
                for (World world : Bukkit.getWorlds()) {
                    completions.add(world.getName());
                }
                return filter(completions, args[4]);
            }
        }

        if (args[0].equalsIgnoreCase("worldborder") && args[1].equalsIgnoreCase("reset")) {
            if (args.length == 3) {
                completions.add("*");
                completions.add("**");
                for (World world : Bukkit.getWorlds()) {
                    completions.add(world.getName());
                }
                return filter(completions, args[2]);
            }
        }

        return Collections.emptyList();
    }

    private List<String> filter(List<String> list, String token) {
        List<String> result = new ArrayList<>();
        String lowerToken = token.toLowerCase();
        for (String s : list) {
            if (s.toLowerCase().startsWith(lowerToken)) {
                result.add(s);
            }
        }
        return result;
    }
}