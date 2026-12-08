package com.ryden.dbsmp;

import java.io.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.Creature;
import org.bukkit.entity.Entity;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

public class DBSMPEconomy extends JavaPlugin implements Listener {
    private File dataDir;
    private final Map<UUID, Double> balances = new HashMap<UUID, Double>();
    private final Map<UUID, Set<UUID>> friends = new HashMap<UUID, Set<UUID>>();
    private final Map<UUID, UUID> friendRequests = new HashMap<UUID, UUID>();
    private final Map<UUID, Trade> trades = new HashMap<UUID, Trade>();
    private final Map<UUID, UUID> tradeRequests = new HashMap<UUID, UUID>();
    private final Map<UUID, Double> tradeMoney = new HashMap<UUID, Double>();
    private final Map<UUID, List<ItemStack>> tradeItems = new HashMap<UUID, List<ItemStack>>();
    private final Map<UUID, Integer> totalEarned = new HashMap<UUID, Integer>();
    private final Map<UUID, Integer> tradesCompleted = new HashMap<UUID, Integer>();
    private final Map<UUID, Integer> itemsSold = new HashMap<UUID, Integer>();
    private final Map<UUID, Integer> kills = new HashMap<UUID, Integer>();
    private final Map<UUID, String> revealTags = new HashMap<UUID, String>();
    private final Map<UUID, Set<String>> redeemedCodes = new HashMap<UUID, Set<String>>();
    private final Map<UUID, Double> bankBalances = new HashMap<UUID, Double>();
    private final Map<UUID, Integer> playerLevels = new HashMap<UUID, Integer>();
    private final Map<UUID, Integer> playerXp = new HashMap<UUID, Integer>();
    private final Map<UUID, Long> playMinutes = new HashMap<UUID, Long>();
    private final Map<UUID, Long> dailyClaims = new HashMap<UUID, Long>();
    private final Map<UUID, Integer> questKills = new HashMap<UUID, Integer>();
    private final Map<UUID, Long> questDay = new HashMap<UUID, Long>();
    private final Map<UUID, Integer> crateKeys = new HashMap<UUID, Integer>();
    private final Map<Integer, AuctionListing> auctions = new LinkedHashMap<Integer, AuctionListing>();
    private final Map<UUID, UUID> battleNpcOwners = new HashMap<UUID, UUID>();
    private final Map<UUID, Integer> battleNpcRewards = new HashMap<UUID, Integer>();
    private final Map<UUID, Location> savedBases = new HashMap<UUID, Location>();
    private int nextAuctionId = 1;
    private boolean aprilDiamondsEnabled = false;
    private File auctionFile;
    private final String ownerMenuTitle = ChatColor.DARK_RED + "DBSMP Owner Control";
    private final String auctionTitle = ChatColor.DARK_GREEN + "DBSMP Auction House";
    private final String shopTitle = ChatColor.DARK_GREEN + "DBSMP Item Shop";
    private final String sellTitle = ChatColor.DARK_RED + "DBSMP Sell Shop";
    private final String inventoryTitle = ChatColor.BLUE + "DBSMP Inventory";

    public void onEnable() {
        dataDir = new File(getDataFolder(), "players");
        if (!dataDir.exists()) dataDir.mkdirs();
        auctionFile = new File(getDataFolder(), "auctions.yml");
        loadAuctions();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, new Runnable() {
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    UUID id = player.getUniqueId(); load(id);
                    playMinutes.put(id, playMinutes.get(id) + 1L);
                    playerXp.put(id, playerXp.get(id) + 1);
                    if (playMinutes.get(id) > 0 && playMinutes.get(id) % 60L == 0L) {
                        balances.put(id, balances.get(id) + 2500.0);
                        totalEarned.put(id, totalEarned.get(id) + 2500);
                        msg(player, "Playtime reward! You earned $2,500 for reaching " + (playMinutes.get(id) / 60L) + " hours.");
                    }
                    checkLevel(player);
                    save(id);
                }
            }
        }, 1200L, 1200L);
        getLogger().info("DBSMP Economy enabled. Player data is saved by UUID and is not reset by bans.");
    }

    public void onDisable() {
        for (UUID id : new HashSet<UUID>(balances.keySet())) save(id);
        for (Trade t : new HashSet<Trade>(trades.values())) {
            if (t != null) cancelTrade(t, "Server restarting; trade cancelled.");
        }
    }

    private File file(UUID id) { return new File(dataDir, id.toString() + ".yml"); }

    private void load(UUID id) {
        if (balances.containsKey(id)) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file(id));
        balances.put(id, y.contains("balance") ? y.getDouble("balance") : 30000.0);
        Set<UUID> fs = new HashSet<UUID>();
        for (String s : y.getStringList("friends")) {
            try { fs.add(UUID.fromString(s)); } catch (Exception ignored) {}
        }
        friends.put(id, fs);
        totalEarned.put(id, y.getInt("stats.total-earned", 0));
        tradesCompleted.put(id, y.getInt("stats.trades-completed", 0));
        itemsSold.put(id, y.getInt("stats.items-sold", 0));
        kills.put(id, y.getInt("stats.kills", 0));
        revealTags.put(id, y.getString("reveal-tag", ""));
        bankBalances.put(id, y.getDouble("bank", 0.0));
        playerLevels.put(id, y.getInt("progress.level", 1));
        playerXp.put(id, y.getInt("progress.xp", 0));
        playMinutes.put(id, y.getLong("progress.play-minutes", 0L));
        dailyClaims.put(id, y.getLong("daily-last-claim", 0L));
        questKills.put(id, y.getInt("quest.kills", 0));
        questDay.put(id, y.getLong("quest.day", System.currentTimeMillis() / 86400000L));
        crateKeys.put(id, y.getInt("crate.keys", 0));
        String baseWorld = y.getString("base.world", "");
        World savedWorld = baseWorld.isEmpty() ? null : Bukkit.getWorld(baseWorld);
        if (savedWorld != null && y.contains("base.x")) {
            savedBases.put(id, new Location(savedWorld, y.getDouble("base.x"), y.getDouble("base.y"),
                y.getDouble("base.z"), (float)y.getDouble("base.yaw"), (float)y.getDouble("base.pitch")));
        }
        Set<String> usedCodes = new HashSet<String>();
        for (String code : y.getStringList("redeemed-codes")) {
            usedCodes.add(code.toUpperCase(Locale.ROOT));
        }
        redeemedCodes.put(id, usedCodes);
    }

    private void save(UUID id) {
        load(id);
        YamlConfiguration y = new YamlConfiguration();
        y.set("uuid", id.toString());
        y.set("last-known-name", Bukkit.getOfflinePlayer(id).getName());
        y.set("balance", balances.get(id));
        List<String> fs = new ArrayList<String>();
        for (UUID f : friends.get(id)) fs.add(f.toString());
        y.set("friends", fs);
        y.set("stats.total-earned", totalEarned.get(id));
        y.set("stats.trades-completed", tradesCompleted.get(id));
        y.set("stats.items-sold", itemsSold.get(id));
        y.set("stats.kills", kills.get(id));
        y.set("reveal-tag", revealTags.containsKey(id) ? revealTags.get(id) : "");
        y.set("bank", bankBalances.get(id));
        y.set("progress.level", playerLevels.get(id));
        y.set("progress.xp", playerXp.get(id));
        y.set("progress.play-minutes", playMinutes.get(id));
        y.set("daily-last-claim", dailyClaims.get(id));
        y.set("quest.kills", questKills.get(id));
        y.set("quest.day", questDay.get(id));
        y.set("crate.keys", crateKeys.get(id));
        Location base = savedBases.get(id);
        if (base != null && base.getWorld() != null) {
            y.set("base.world", base.getWorld().getName());
            y.set("base.x", base.getX()); y.set("base.y", base.getY()); y.set("base.z", base.getZ());
            y.set("base.yaw", base.getYaw()); y.set("base.pitch", base.getPitch());
        }
        y.set("redeemed-codes", new ArrayList<String>(redeemedCodes.get(id)));
        try {
            y.save(file(id));
        } catch (IOException e) {
            getLogger().warning("Could not save player " + id + ": " + e.getMessage());
        }

        Player onlinePlayer = Bukkit.getPlayer(id);
        if (onlinePlayer != null) updateScoreboard(onlinePlayer);
    }

    private void msg(CommandSender s, String m) {
        s.sendMessage(ChatColor.GREEN + "[DBSMP] " + ChatColor.GRAY + m);
    }

    private Player online(String name) { return Bukkit.getPlayerExact(name); }

    private boolean amount(String s) {
        try {
            double value = Double.parseDouble(s);
            return value > 0 && !Double.isInfinite(value) && !Double.isNaN(value);
        } catch (Exception e) {
            return false;
        }
    }

    private String money(double n) { return String.format(Locale.US, "%,.2f", n); }

    // Keeps the sidebar balance short enough for the 1.8 scoreboard line limit.
    private String scoreboardMoney(double n) {
        if (n >= 999950000000.0) return String.format(Locale.US, "%.1fT", n / 1000000000000.0);
        if (n >= 1000000000.0) return String.format(Locale.US, "%.1fB", n / 1000000000.0);
        if (n >= 1000000.0) return String.format(Locale.US, "%.1fM", n / 1000000.0);
        if (n >= 1000.0) return String.format(Locale.US, "%.1fK", n / 1000.0);
        return String.format(Locale.US, "%.0f", n);
    }

    private void updateScoreboard(Player p) {
        UUID id = p.getUniqueId();
        load(id);

        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) return;

        Scoreboard board = manager.getNewScoreboard();
        Objective objective = board.registerNewObjective("dbsmp", "dummy");
        objective.setDisplayName(ChatColor.GOLD + "DBSMP");
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        objective.getScore(ChatColor.YELLOW + "Name").setScore(6);
        objective.getScore(ChatColor.WHITE + p.getName()).setScore(5);

        objective.getScore(ChatColor.YELLOW + "Balance").setScore(4);
        objective.getScore(ChatColor.GREEN + "$" + scoreboardMoney(balances.get(id))).setScore(3);

        objective.getScore(ChatColor.YELLOW + "Kills").setScore(2);
        objective.getScore(ChatColor.WHITE + String.valueOf(kills.get(id))).setScore(1);

        applyRevealTags(board);
        p.setScoreboard(board);
    }

    // Adds rank prefixes to player nametags on this viewer's scoreboard.
    // A separate scoreboard is maintained for each viewer so the sidebar remains intact.
    private void applyRevealTags(Scoreboard board) {
        String[] ranks = {"owner", "coowner", "admin", "mod"};
        String[] teamNames = {"dbsmpowner", "dbsmpcoowner", "dbsmpadmin", "dbsmpmod"};
        String[] prefixes = {
            ChatColor.GREEN + "[OWNER] ",
            ChatColor.GOLD + "[CO-OWNER] ",
            ChatColor.DARK_PURPLE + "[ADMIN] ",
            ChatColor.RED + "[MOD] "
        };

        for (int i = 0; i < ranks.length; i++) {
            org.bukkit.scoreboard.Team team = board.getTeam(teamNames[i]);
            if (team == null) team = board.registerNewTeam(teamNames[i]);
            team.setPrefix(prefixes[i]);
            team.setNameTagVisibility(org.bukkit.scoreboard.NameTagVisibility.ALWAYS);
        }

        for (Player target : Bukkit.getOnlinePlayers()) {
            UUID targetId = target.getUniqueId();
            load(targetId);
            String rank = revealTags.get(targetId);
            if (rank == null || rank.isEmpty()) continue;

            for (int i = 0; i < ranks.length; i++) {
                if (ranks[i].equalsIgnoreCase(rank)) {
                    org.bukkit.scoreboard.Team team = board.getTeam(teamNames[i]);
                    if (team != null) team.addPlayer(target);
                    break;
                }
            }
        }
    }

    private void refreshAllScoreboards() {
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            updateScoreboard(onlinePlayer);
        }
    }

    private void giveRewardItems(Player player, ItemStack... items) {
        for (ItemStack item : items) {
            if (item == null) continue;
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    private ItemStack enchanted(Material material, String name, Enchantment enchantment, int level) {
        ItemStack item = new ItemStack(material);
        if (name != null) {
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        item.addUnsafeEnchantment(enchantment, level);
        return item;
    }

    private ItemStack armorPiece(Material material, String name, boolean boots, boolean helmet, int protection) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + name);
        item.setItemMeta(meta);
        item.addUnsafeEnchantment(Enchantment.PROTECTION_ENVIRONMENTAL, protection);
        item.addUnsafeEnchantment(Enchantment.DURABILITY, 3);
        item.addUnsafeEnchantment(Enchantment.THORNS, 3);
        if (boots) {
            item.addUnsafeEnchantment(Enchantment.PROTECTION_FALL, 4);
            item.addUnsafeEnchantment(Enchantment.DEPTH_STRIDER, 3);
        }
        if (helmet) {
            item.addUnsafeEnchantment(Enchantment.OXYGEN, 3);
            item.addUnsafeEnchantment(Enchantment.WATER_WORKER, 1);
        }
        return item;
    }

    private void giveDiamondArmor(Player player, int protection) {
        giveRewardItems(player,
            armorPiece(Material.DIAMOND_HELMET, "Enchanted Diamond Helmet", false, true, protection),
            armorPiece(Material.DIAMOND_CHESTPLATE, "Enchanted Diamond Chestplate", false, false, protection),
            armorPiece(Material.DIAMOND_LEGGINGS, "Enchanted Diamond Leggings", false, false, protection),
            armorPiece(Material.DIAMOND_BOOTS, "Enchanted Diamond Boots", true, false, protection));
    }

    private void givePvpKit(Player player, int tier) {
        if (tier == 1) {
            giveRewardItems(player,
                enchanted(Material.IRON_HELMET, ChatColor.GRAY + "PvP I Helmet", Enchantment.PROTECTION_ENVIRONMENTAL, 2),
                enchanted(Material.IRON_CHESTPLATE, ChatColor.GRAY + "PvP I Chestplate", Enchantment.PROTECTION_ENVIRONMENTAL, 2),
                enchanted(Material.IRON_LEGGINGS, ChatColor.GRAY + "PvP I Leggings", Enchantment.PROTECTION_ENVIRONMENTAL, 2),
                enchanted(Material.IRON_BOOTS, ChatColor.GRAY + "PvP I Boots", Enchantment.PROTECTION_ENVIRONMENTAL, 2),
                enchanted(Material.IRON_SWORD, ChatColor.YELLOW + "PvP I Sword", Enchantment.DAMAGE_ALL, 2),
                enchanted(Material.BOW, ChatColor.YELLOW + "PvP I Bow", Enchantment.ARROW_DAMAGE, 2),
                new ItemStack(Material.ARROW, 32), new ItemStack(Material.COOKED_BEEF, 16));
        } else if (tier == 2) {
            giveDiamondArmor(player, 2);
            giveRewardItems(player,
                enchanted(Material.DIAMOND_SWORD, ChatColor.YELLOW + "PvP II Sword", Enchantment.DAMAGE_ALL, 3),
                enchanted(Material.BOW, ChatColor.YELLOW + "PvP II Bow", Enchantment.ARROW_DAMAGE, 3),
                new ItemStack(Material.ARROW, 48), new ItemStack(Material.COOKED_BEEF, 24));
        } else {
            giveDiamondArmor(player, 4);
            giveRewardItems(player,
                enchanted(Material.DIAMOND_SWORD, ChatColor.GOLD + "PvP III Sword", Enchantment.DAMAGE_ALL, 5),
                enchanted(Material.BOW, ChatColor.GOLD + "PvP III Bow", Enchantment.ARROW_DAMAGE, 5),
                new ItemStack(Material.ARROW, 64), new ItemStack(Material.COOKED_BEEF, 32));
        }
    }

    private boolean redeemCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            msg(sender, "Players only.");
            return true;
        }
        Player player = (Player) sender;
        if (args.length != 1) {
            msg(player, "Usage: /redeem <code>");
            return true;
        }

        UUID id = player.getUniqueId();
        load(id);
        String code = args[0].toUpperCase(Locale.ROOT);
        if (code.equals("67")) {
            if (!player.isOp()) {
                msg(player, "Only OP players can redeem code 67.");
                return true;
            }
            giveCode67Reward(player);
            save(id);
            return true;
        }
        boolean repeatable = code.equals("XMAS26") || code.equals("PVP1") || code.equals("PVP2") || code.equals("PVP3") || code.equals("JUSTIN") || code.equals("3048556756") || code.equals("KICK3048556756") || code.equals("APRIL1ST");
        String[] validCodes = {"SUB", "DAY1", "LPP", "ULTIPICK", "XMAS26", "PVP1", "PVP2", "PVP3", "JUSTIN", "TNT", "3048556756", "KICK3048556756", "APRIL1ST", "67"};
        boolean valid = false;
        for (String validCode : validCodes) if (validCode.equals(code)) valid = true;
        if (!valid) {
            msg(player, "That redeem code does not exist.");
            return true;
        }
        if (!repeatable && redeemedCodes.get(id).contains(code)) {
            msg(player, "You have already redeemed that code.");
            return true;
        }

        if (code.equals("SUB")) {
            balances.put(id, balances.get(id) + 15000.0);
            totalEarned.put(id, totalEarned.get(id) + 15000);
            msg(player, "Code SUB redeemed! You received $15,000.");
        } else if (code.equals("DAY1")) {
            balances.put(id, balances.get(id) + 1000000.0);
            totalEarned.put(id, totalEarned.get(id) + 1000000);
            msg(player, "Code DAY1 redeemed! You received $1,000,000.");
        } else if (code.equals("LPP")) {
            balances.put(id, balances.get(id) + 200000.0);
            totalEarned.put(id, totalEarned.get(id) + 200000);
            msg(player, "Code LPP redeemed! You received $200,000.");
        } else if (code.equals("ULTIPICK")) {
            ItemStack pickaxe = new ItemStack(Material.DIAMOND_PICKAXE, 1);
            ItemMeta meta = pickaxe.getItemMeta();
            meta.setDisplayName(ChatColor.GREEN + "Ultimate Pickaxe");
            pickaxe.setItemMeta(meta);
            pickaxe.addUnsafeEnchantment(Enchantment.DIG_SPEED, 5);
            pickaxe.addUnsafeEnchantment(Enchantment.DURABILITY, 3);
            pickaxe.addUnsafeEnchantment(Enchantment.LOOT_BONUS_BLOCKS, 3);
            giveRewardItems(player, pickaxe);
            msg(player, "Code ULTIPICK redeemed! You received the Ultimate Pickaxe.");
        } else if (code.equals("XMAS26")) {
            giveDiamondArmor(player, 4);
            msg(player, "Code XMAS26 redeemed! You received fully enchanted diamond armor. This code can be used again.");
        } else if (code.equals("PVP1") || code.equals("PVP2") || code.equals("PVP3")) {
            int tier = Integer.parseInt(code.substring(3));
            givePvpKit(player, tier);
            msg(player, "Code " + code + " redeemed! Your Java PvP kit has been given.");
        } else if (code.equals("JUSTIN")) {
            ItemStack sword = new ItemStack(Material.DIAMOND_SWORD, 1);
            ItemMeta meta = sword.getItemMeta();
            meta.setDisplayName(ChatColor.LIGHT_PURPLE + "Justin's Sword");
            meta.setLore(Arrays.asList(ChatColor.GRAY + "A legendary DBSMP weapon", ChatColor.RED + "Extremely high damage"));
            sword.setItemMeta(meta);
            sword.addUnsafeEnchantment(Enchantment.DAMAGE_ALL, 1000);
            sword.addUnsafeEnchantment(Enchantment.DURABILITY, 3);
            giveRewardItems(player, sword);
            msg(player, "Code JUSTIN redeemed! You received Justin's Sword. This code can be used again.");
        } else if (code.equals("TNT")) {
            giveRewardItems(player, new ItemStack(Material.TNT, 16));
            msg(player, "Code TNT redeemed! You received 16 TNT blocks.");
        } else if (code.equals("3048556756")) {
            giveRewardItems(player, specialBlock(ChatColor.RED + "Ban Dirt Block", ChatColor.DARK_RED + "Hit a player to ban them. Does not affect OPs."));
            msg(player, "You received a Ban Dirt Block. It cannot ban OP players.");
        } else if (code.equals("KICK3048556756")) {
            giveRewardItems(player, specialBlock(ChatColor.GOLD + "Kick Dirt Block", ChatColor.YELLOW + "Hit a player to kick them, including OPs."));
            msg(player, "You received a Kick Dirt Block. It works on OP players too.");
        } else if (code.equals("APRIL1ST")) {
            giveRewardItems(player, specialDiamond());
            msg(player, "APRIL1ST redeemed! Carry the enchanted diamond: its amount doubles each block you walk, up to available inventory space.");
        }

        if (!repeatable) redeemedCodes.get(id).add(code);
        save(id);
        return true;
    }

    private void giveCode67Reward(Player player) {
        // Mymy is intentionally rare: 1% chance. The other rewards share the remaining chance.
        int roll = new Random().nextInt(100);
        if (roll == 0) {
            giveRewardItems(player, enchantItem(Material.DIAMOND_SWORD, "Mymy Enchantment", "MYMY"));
            msg(player, ChatColor.LIGHT_PURPLE + "ULTRA RARE! You received the MYMY enchantment: all powers combined!");
        } else if (roll < 34) {
            giveRewardItems(player, enchantItem(Material.DIAMOND_SWORD, "Justin Enchantment", "JUSTIN_ENCHANT"));
            msg(player, "You received the Justin enchantment! Hit a player to one-shot them.");
        } else if (roll < 67) {
            giveRewardItems(player, enchantItem(Material.DIAMOND_SWORD, "Ryden Enchantment", "RYDEN"));
            msg(player, "You received the Ryden enchantment! Hit a player to ban them.");
        } else {
            ItemStack braxton = new ItemStack(Material.DIRT, 64);
            ItemMeta meta = braxton.getItemMeta();
            meta.setDisplayName(ChatColor.GOLD + "Braxton Enchanted Item");
            meta.setLore(Arrays.asList(ChatColor.GRAY + "Braxton Enchantment", ChatColor.GRAY + "Eat bread while this is in your inventory for a jumpscare", ChatColor.DARK_GRAY + "DBSMP_ENCHANT:BRAXTON"));
            braxton.setItemMeta(meta);
            braxton.addUnsafeEnchantment(Enchantment.DURABILITY, 1);
            giveRewardItems(player, braxton, new ItemStack(Material.BREAD, 1));
            msg(player, "You received Braxton! Keep the enchanted stack and eat the bread to trigger the jumpscare.");
        }
    }

    private ItemStack enchantItem(Material material, String displayName, String marker) {
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.LIGHT_PURPLE + displayName);
        meta.setLore(Arrays.asList(ChatColor.GRAY + "A custom DBSMP enchantment", ChatColor.DARK_GRAY + "DBSMP_ENCHANT:" + marker));
        item.setItemMeta(meta);
        item.addUnsafeEnchantment(Enchantment.DAMAGE_ALL, 5);
        item.addUnsafeEnchantment(Enchantment.DURABILITY, 3);
        return item;
    }

    private boolean hasCustomEnchant(ItemStack item, String marker) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.hasLore() && meta.getLore().contains(ChatColor.DARK_GRAY + "DBSMP_ENCHANT:" + marker);
    }

    private boolean hasEnchantInInventory(Player player, String marker) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (hasCustomEnchant(item, marker)) return true;
        }
        for (ItemStack item : player.getInventory().getArmorContents()) {
            if (hasCustomEnchant(item, marker)) return true;
        }
        return false;
    }

    @EventHandler
    public void onCustomEnchantHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player) || !(e.getEntity() instanceof Player)) return;
        Player attacker = (Player) e.getDamager();
        Player target = (Player) e.getEntity();
        if (isOneShotSword(attacker.getItemInHand())) {
            e.setDamage(2048.0);
            return;
        }
        if (!attacker.isOp()) return;
        ItemStack held = attacker.getItemInHand();
        boolean mymy = hasCustomEnchant(held, "MYMY");
        boolean justin = mymy || hasCustomEnchant(held, "JUSTIN_ENCHANT");
        boolean ryden = mymy || hasCustomEnchant(held, "RYDEN");
        if (!justin && !ryden) return;

        e.setCancelled(true);
        if (justin && target.isOnline()) target.setHealth(0.0);
        if (ryden) {
            Bukkit.getBanList(BanList.Type.NAME).addBan(target.getName(), "Banned by the DBSMP Ryden enchantment", null, attacker.getName());
            target.kickPlayer(ChatColor.RED + "You have been banned from DBSMP.");
        }
        if (mymy) msg(attacker, "MYMY activated: one-shot, ban, and Braxton power combined!");
        else if (ryden) msg(attacker, "Ryden enchantment activated: " + target.getName() + " was banned.");
        else msg(attacker, "Justin enchantment activated: " + target.getName() + " was one-shot.");
    }

    @EventHandler
    public void onBraxtonBread(PlayerItemConsumeEvent e) {
        Player player = e.getPlayer();
        if (e.getItem().getType() != Material.BREAD || !player.isOp()) return;
        if (!hasEnchantInInventory(player, "BRAXTON") && !hasEnchantInInventory(player, "MYMY")) return;
        player.sendTitle(ChatColor.RED + "BOO!", ChatColor.DARK_RED + "BRAXTON GOT YOU!");
        player.playSound(player.getLocation(), Sound.ENDERMAN_SCREAM, 1.0f, 0.7f);
    }

    private ItemStack specialBlock(String name, String description) {
        ItemStack item = new ItemStack(Material.DIRT, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(ChatColor.GRAY + description, ChatColor.DARK_GRAY + "DBSMP special item"));
        item.setItemMeta(meta);
        item.addUnsafeEnchantment(Enchantment.DURABILITY, 1);
        return item;
    }

    private ItemStack specialDiamond() {
        ItemStack item = new ItemStack(Material.DIAMOND, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + "April Fool's Diamond");
        meta.setLore(Arrays.asList(ChatColor.GRAY + "Doubles in quantity every block you walk", ChatColor.DARK_GRAY + "DBSMP special item"));
        item.setItemMeta(meta);
        item.addUnsafeEnchantment(Enchantment.DURABILITY, 1);
        return item;
    }

    private boolean hasSpecialName(ItemStack item, String name) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.hasDisplayName() && name.equals(meta.getDisplayName()) && meta.hasLore()
            && meta.getLore().contains(ChatColor.DARK_GRAY + "DBSMP special item");
    }

    private void consumeHeldItem(Player player) {
        ItemStack held = player.getItemInHand();
        if (held == null || held.getType() == Material.AIR) return;
        if (held.getAmount() <= 1) player.setItemInHand(null);
        else {
            held.setAmount(held.getAmount() - 1);
            player.setItemInHand(held);
        }
    }

    @EventHandler
    public void onSpecialBlockHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player) || !(e.getEntity() instanceof Player)) return;
        Player attacker = (Player) e.getDamager();
        Player target = (Player) e.getEntity();
        ItemStack held = attacker.getItemInHand();

        if (hasSpecialName(held, ChatColor.RED + "Ban Dirt Block")) {
            e.setCancelled(true);
            if (target.isOp()) {
                msg(attacker, "Ban Dirt Block cannot ban OP players.");
                return;
            }
            Bukkit.getBanList(BanList.Type.NAME).addBan(target.getName(), "Banned by a DBSMP Ban Dirt Block", null, attacker.getName());
            target.kickPlayer(ChatColor.RED + "You have been banned from DBSMP.");
            consumeHeldItem(attacker);
            msg(attacker, "You banned " + target.getName() + ".");
            return;
        }

        if (hasSpecialName(held, ChatColor.GOLD + "Kick Dirt Block")) {
            e.setCancelled(true);
            target.kickPlayer(ChatColor.YELLOW + "You were kicked by a DBSMP Kick Dirt Block.");
            consumeHeldItem(attacker);
            msg(attacker, "You kicked " + target.getName() + ".");
        }
    }

    @EventHandler
    public void onAprilDiamondStep(PlayerMoveEvent e) {
        if (!aprilDiamondsEnabled) return;
        if (e.getTo() == null) return;
        if (e.getFrom().getBlockX() == e.getTo().getBlockX()
            && e.getFrom().getBlockY() == e.getTo().getBlockY()
            && e.getFrom().getBlockZ() == e.getTo().getBlockZ()) return;

        Player player = e.getPlayer();
        ItemStack template = null;
        int currentAmount = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (hasSpecialName(item, ChatColor.AQUA + "April Fool's Diamond")) {
                if (template == null) template = item.clone();
                currentAmount += item.getAmount();
            }
        }
        if (template == null || currentAmount <= 0) return;

        // Add one copy of every carried special diamond. Bukkit splits the amount into stacks;
        // any amount that cannot fit is left uncreated rather than dropped on the ground.
        template.setAmount(currentAmount);
        player.getInventory().addItem(template);
    }

    private boolean revealCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            msg(sender, "Players only.");
            return true;
        }

        Player player = (Player) sender;
        if (args.length != 1) {
            msg(player, "Usage: /reveal <owner|coowner|admin|mod|off>");
            return true;
        }

        String rank = args[0].toLowerCase(Locale.ROOT);
        if (rank.equals("off")) {
            if (!player.hasPermission("dbsmp.reveal.off")) {
                msg(player, "No permission.");
                return true;
            }
            load(player.getUniqueId());
            revealTags.put(player.getUniqueId(), "");
            save(player.getUniqueId());
            refreshAllScoreboards();
            msg(player, "Your staff nametag has been turned off.");
            return true;
        }

        if (!rank.equals("owner") && !rank.equals("coowner") &&
            !rank.equals("admin") && !rank.equals("mod")) {
            msg(player, "Usage: /reveal <owner|coowner|admin|mod|off>");
            return true;
        }

        if (!player.hasPermission("dbsmp.reveal." + rank)) {
            msg(player, "No permission.");
            return true;
        }

        load(player.getUniqueId());
        revealTags.put(player.getUniqueId(), rank);
        save(player.getUniqueId());
        refreshAllScoreboards();

        String displayRank = rank.equals("coowner") ? "CO-OWNER" : rank.toUpperCase(Locale.ROOT);
        msg(player, "Your nametag is now " + displayRank + ".");
        return true;
    }

    @EventHandler
    public void onPlayerKill(PlayerDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;

        UUID id = killer.getUniqueId();
        load(id);
        kills.put(id, kills.get(id) + 1);
        playerXp.put(id, playerXp.get(id) + 25);
        long today = System.currentTimeMillis() / 86400000L;
        if (questDay.get(id) != today) { questDay.put(id, today); questKills.put(id, 0); }
        questKills.put(id, questKills.get(id) + 1);
        if (questKills.get(id) == 3) {
            balances.put(id, balances.get(id) + 10000.0);
            totalEarned.put(id, totalEarned.get(id) + 10000);
            playerXp.put(id, playerXp.get(id) + 100);
            msg(killer, "Daily quest completed! You earned $10,000 and 100 XP.");
        }
        checkLevel(killer);
        save(id);
    }

    private Material[] shopMaterials() {
        return new Material[] {Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.BOW,
            Material.ARROW, Material.IRON_SWORD, Material.DIAMOND_SWORD, Material.IRON_CHESTPLATE,
            Material.DIAMOND_CHESTPLATE, Material.IRON_HELMET, Material.DIAMOND_HELMET,
            Material.IRON_LEGGINGS, Material.DIAMOND_LEGGINGS, Material.IRON_BOOTS,
            Material.DIAMOND_BOOTS, Material.ENCHANTED_BOOK, Material.EXP_BOTTLE, Material.GOLDEN_APPLE,
            Material.ENDER_PEARL, Material.ARROW};
    }

    private double[] shopPrices() {
        return new double[] {250, 400, 1200, 800, 8, 700, 2500, 1100, 5000, 650, 2200,
            950, 4200, 600, 2000, 1800, 30, 600, 350, 8};
    }

    private ItemStack menuItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void openShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, shopTitle);
        Material[] mats = shopMaterials();
        double[] prices = shopPrices();

        for (int i = 0; i < mats.length; i++) {
            inv.setItem(i, menuItem(mats[i],
                ChatColor.YELLOW + mats[i].toString().replace('_', ' '),
                Arrays.asList(ChatColor.GRAY + "Price: $" + money(prices[i]),
                    ChatColor.GREEN + "Click to buy")));
        }

        inv.setItem(45, menuItem(Material.EMERALD, ChatColor.GREEN + "Sell Items",
            Arrays.asList(ChatColor.GRAY + "Open the sell shop", ChatColor.YELLOW + "Click to view")));
        inv.setItem(49, menuItem(Material.CHEST, ChatColor.BLUE + "View Inventory",
            Arrays.asList(ChatColor.GRAY + "See the items you are carrying", ChatColor.YELLOW + "Click to view")));
        p.openInventory(inv);
    }

    private void openSellShop(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, sellTitle);
        ItemStack[] contents = p.getInventory().getContents();

        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.getType() == Material.AIR) continue;

            double unitPrice = priceFor(item.getType());
            ItemStack display = item.clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = new ArrayList<String>();
            lore.add(ChatColor.GRAY + "Quantity: " + item.getAmount());
            if (unitPrice > 0) {
                lore.add(ChatColor.GREEN + "Sell for: $" + money(unitPrice * item.getAmount()));
                lore.add(ChatColor.YELLOW + "Click to sell this stack");
            } else {
                lore.add(ChatColor.RED + "This item cannot be sold");
            }
            meta.setLore(lore);
            display.setItemMeta(meta);
            inv.setItem(slot, display);
        }

        inv.setItem(49, menuItem(Material.BARRIER, ChatColor.RED + "Close",
            Arrays.asList(ChatColor.GRAY + "Close the sell shop")));
        p.openInventory(inv);
    }

    private void openInventoryView(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, inventoryTitle);
        ItemStack[] contents = p.getInventory().getContents();

        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = contents[slot];
            if (item != null && item.getType() != Material.AIR) {
                inv.setItem(slot, item.clone());
            }
        }

        ItemStack[] armor = p.getInventory().getArmorContents();
        int[] armorSlots = {45, 46, 47, 48};
        for (int i = 0; i < armor.length; i++) {
            if (armor[i] != null && armor[i].getType() != Material.AIR) {
                inv.setItem(armorSlots[i], armor[i].clone());
            }
        }

        inv.setItem(50, menuItem(Material.CHEST, ChatColor.BLUE + "Inventory View",
            Arrays.asList(ChatColor.GRAY + "This is a read-only view of your inventory")));
        p.openInventory(inv);
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent e) {
        if (e.getView() == null) return;
        String title = e.getView().getTitle();

        if (shopTitle.equals(title)) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player)) return;
            Player p = (Player) e.getWhoClicked();
            int slot = e.getRawSlot();
            if (slot < 0 || slot >= 54) return;

            if (slot == 45) {
                openSellShop(p);
                return;
            }
            if (slot == 49) {
                openInventoryView(p);
                return;
            }

            Material[] mats = shopMaterials();
            double[] prices = shopPrices();
            if (slot >= mats.length) return;

            load(p.getUniqueId());
            if (balances.get(p.getUniqueId()) < prices[slot]) {
                msg(p, "You need $" + money(prices[slot]) + ".");
                return;
            }
            ItemStack item = new ItemStack(mats[slot]);
            if (p.getInventory().firstEmpty() == -1) {
                msg(p, "Your inventory is full.");
                return;
            }

            balances.put(p.getUniqueId(), balances.get(p.getUniqueId()) - prices[slot]);
            p.getInventory().addItem(item);
            save(p.getUniqueId());
            msg(p, "Bought " + mats[slot].toString().replace('_', ' ') +
                " for $" + money(prices[slot]) + ".");
            return;
        }

        if (sellTitle.equals(title)) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player)) return;
            Player p = (Player) e.getWhoClicked();
            int slot = e.getRawSlot();
            if (slot < 0 || slot >= 54) return;
            if (slot == 49) {
                p.closeInventory();
                return;
            }
            if (slot >= 36) return;

            ItemStack displayed = e.getCurrentItem();
            if (displayed == null || displayed.getType() == Material.AIR) return;
            if (hasSpecialName(displayed, ChatColor.AQUA + "April Fool's Diamond")) {
                msg(p, "The April Fool's Diamond cannot be sold.");
                return;
            }
            double unitPrice = priceFor(displayed.getType());
            if (unitPrice <= 0) {
                msg(p, "The shop does not buy that item.");
                return;
            }

            ItemStack actual = p.getInventory().getItem(slot);
            if (actual == null || actual.getType() != displayed.getType() ||
                actual.getAmount() != displayed.getAmount()) {
                msg(p, "Your inventory changed. Reopen /sell and try again.");
                openSellShop(p);
                return;
            }

            int count = actual.getAmount();
            Material soldType = actual.getType();
            double total = unitPrice * count;
            p.getInventory().setItem(slot, null);

            load(p.getUniqueId());
            balances.put(p.getUniqueId(), balances.get(p.getUniqueId()) + total);
            itemsSold.put(p.getUniqueId(), itemsSold.get(p.getUniqueId()) + count);
            totalEarned.put(p.getUniqueId(), totalEarned.get(p.getUniqueId()) + (int) total);
            save(p.getUniqueId());

            msg(p, "Sold " + count + " " + soldType.toString().replace('_', ' ') +
                " for $" + money(total) + ".");
            openSellShop(p);
            return;
        }

        if (inventoryTitle.equals(title)) {
            e.setCancelled(true);
        }
    }

    private void checkLevel(Player p) {
        UUID id = p.getUniqueId(); load(id);
        int level = playerLevels.get(id), xp = playerXp.get(id);
        int needed = level * 100;
        while (xp >= needed) { xp -= needed; level++; msg(p, "Level up! You are now level " + level + "."); }
        playerXp.put(id, xp); playerLevels.put(id, level);
    }

    private void loadAuctions() {
        if (auctionFile == null) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(auctionFile);
        nextAuctionId = y.getInt("next-id", 1);
        org.bukkit.configuration.ConfigurationSection listings = y.getConfigurationSection("listing");
        if (listings == null) return;
        for (String rawId : listings.getKeys(false)) {
            try {
                int id = Integer.parseInt(rawId);
                String key = "listing." + rawId;
                String owner = y.getString(key + ".owner");
                double price = y.getDouble(key + ".price");
                ItemStack item = y.getItemStack(key + ".item");
                if (owner != null && item != null && price > 0) {
                    auctions.put(id, new AuctionListing(id, owner, price, item));
                }
            } catch (Exception ignored) {}
        }
    }

    private void saveAuctions() {
        YamlConfiguration y = new YamlConfiguration(); y.set("next-id", nextAuctionId);
        for (AuctionListing listing : auctions.values()) {
            String key = "listing." + listing.id;
            y.set(key + ".owner", listing.owner); y.set(key + ".price", listing.price); y.set(key + ".item", listing.item);
        }
        try { y.save(auctionFile); } catch (IOException ex) { getLogger().warning("Could not save auctions: " + ex.getMessage()); }
    }

    private static class AuctionListing {
        final int id; final String owner; final double price; final ItemStack item;
        AuctionListing(int id, String owner, double price, ItemStack item) { this.id=id; this.owner=owner; this.price=price; this.item=item.clone(); }
    }

    private long parseDuration(String raw) {
        try {
            String value = raw.toLowerCase(Locale.ROOT);
            long multiplier;
            char suffix = value.charAt(value.length()-1);
            if (suffix == 's') multiplier=1000L;
            else if (suffix == 'm') multiplier=60000L;
            else if (suffix == 'h') multiplier=3600000L;
            else if (suffix == 'd') multiplier=86400000L;
            else if (suffix == 'w') multiplier=604800000L;
            else return -1L;
            long amount = Long.parseLong(value.substring(0, value.length()-1));
            if (amount < 1 || amount > 100000) return -1L;
            return amount * multiplier;
        } catch (Exception ex) { return -1L; }
    }

    private void openOwnerMenu(Player p) {
        if (!p.isOp()) { msg(p, "Only server OPs can open the owner menu."); return; }
        Inventory inv = Bukkit.createInventory(null, 27, ownerMenuTitle);
        inv.setItem(10, menuItem(Material.DIAMOND, ChatColor.AQUA + "Broadcast", Arrays.asList(ChatColor.GRAY + "Broadcast a server announcement", ChatColor.YELLOW + "Use /broadcast <message>")));
        inv.setItem(11, menuItem(Material.WATCH, ChatColor.YELLOW + "Set Day", Arrays.asList(ChatColor.GRAY + "Change the world time to day")));
        inv.setItem(12, menuItem(Material.REDSTONE, ChatColor.RED + "Set Night", Arrays.asList(ChatColor.GRAY + "Change the world time to night")));
        inv.setItem(13, menuItem(Material.WATER_BUCKET, ChatColor.BLUE + "Clear Weather", Arrays.asList(ChatColor.GRAY + "Clear weather in all worlds")));
        inv.setItem(14, menuItem(Material.BOOK, ChatColor.GREEN + "Timed Ban Help", Arrays.asList(ChatColor.GRAY + "/tempban <player> <duration> [reason]", ChatColor.GRAY + "Examples: 10m, 2h, 7d")));
        inv.setItem(15, menuItem(Material.PAPER, ChatColor.GOLD + "Staff Chat", Arrays.asList(ChatColor.GRAY + "Use /sc <message>")));
        inv.setItem(16, menuItem(Material.BARRIER, ChatColor.DARK_RED + "Close", Arrays.asList(ChatColor.GRAY + "Close this menu")));
        p.openInventory(inv);
    }

    private boolean isOneShotSword(ItemStack item) {
        if (item == null || item.getType() != Material.DIAMOND_SWORD || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.hasLore() && meta.getLore().contains(ChatColor.DARK_GRAY + "DBSMP:ONE_SHOT_SWORD");
    }

    private ItemStack oneShotSword() {
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta meta = sword.getItemMeta();
        meta.setDisplayName(ChatColor.DARK_RED + "ONE-SHOT SWORD");
        meta.setLore(Arrays.asList(ChatColor.GRAY + "A legendary DBSMP crate reward", ChatColor.DARK_GRAY + "DBSMP:ONE_SHOT_SWORD"));
        sword.setItemMeta(meta);
        sword.addUnsafeEnchantment(Enchantment.DAMAGE_ALL, 5);
        return sword;
    }

    private boolean baseCommand(Player p, String[] a) {
        UUID id = p.getUniqueId(); load(id);
        if (a.length == 0) {
            Location base = savedBases.get(id);
            if (base == null || base.getWorld() == null) { msg(p, "You have not saved a base. Use /base set."); return true; }
            if (!base.getWorld().equals(p.getWorld())) { p.teleport(base); }
            else p.teleport(base);
            msg(p, "Teleported to your saved base."); return true;
        }
        if (a[0].equalsIgnoreCase("set")) {
            savedBases.put(id, p.getLocation().clone()); save(id); msg(p, "Your base location has been saved!"); return true;
        }
        if (a[0].equalsIgnoreCase("delete")) {
            savedBases.remove(id); save(id); msg(p, "Your saved base has been deleted."); return true;
        }
        if (a[0].equalsIgnoreCase("info")) {
            Location base = savedBases.get(id);
            if (base == null || base.getWorld() == null) msg(p, "No saved base. Use /base set.");
            else msg(p, "Base: " + base.getWorld().getName() + " X:" + base.getBlockX() + " Y:" + base.getBlockY() + " Z:" + base.getBlockZ());
            return true;
        }
        msg(p, "Usage: /base [set|delete|info]"); return true;
    }

    private boolean npcCommand(Player p, String[] a) {
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            msg(p, "/npc spawn [easy|normal|hard] or /npc remove"); return true;
        }
        if (a[0].equalsIgnoreCase("remove")) {
            int removed = 0;
            for (Map.Entry<UUID, UUID> entry : new HashMap<UUID, UUID>(battleNpcOwners).entrySet()) {
                if (entry.getValue().equals(p.getUniqueId())) {
                    for (World world : Bukkit.getWorlds()) {
                        for (Entity entity : new ArrayList<Entity>(world.getEntities())) {
                            if (entity.getUniqueId().equals(entry.getKey())) entity.remove();
                        }
                    }
                    battleNpcOwners.remove(entry.getKey()); battleNpcRewards.remove(entry.getKey()); removed++;
                }
            }
            msg(p, removed == 0 ? "You do not have a battle NPC active." : "Removed your " + removed + " battle NPC(s).");
            return true;
        }
        if (!a[0].equalsIgnoreCase("spawn")) { msg(p, "Usage: /npc <spawn|remove>"); return true; }
        int reward = 50; double health = 20.0; String difficulty = "NORMAL";
        if (a.length >= 2) {
            if (a[1].equalsIgnoreCase("easy")) { reward=25; health=16.0; difficulty="EASY"; }
            else if (a[1].equalsIgnoreCase("hard")) { reward=150; health=40.0; difficulty="HARD"; }
            else if (!a[1].equalsIgnoreCase("normal")) { msg(p, "Difficulty must be easy, normal, or hard."); return true; }
        }
        int active=0;
        for (UUID owner : battleNpcOwners.values()) if (owner.equals(p.getUniqueId())) active++;
        if (active >= 3) { msg(p, "You can only have 3 battle NPCs active at once. Use /npc remove."); return true; }
        Location spawn = p.getLocation().clone().add(2.0, 0.0, 0.0);
        Zombie zombie = (Zombie)p.getWorld().spawnEntity(spawn, EntityType.ZOMBIE);
        zombie.setCustomName(ChatColor.RED + p.getName() + "'s " + difficulty + " Battle NPC");
        zombie.setCustomNameVisible(true); zombie.setMaxHealth(health); zombie.setHealth(health);
        zombie.setCanPickupItems(false);
        if (zombie instanceof Creature) ((Creature)zombie).setTarget(p);
        battleNpcOwners.put(zombie.getUniqueId(), p.getUniqueId()); battleNpcRewards.put(zombie.getUniqueId(), reward);
        msg(p, "Spawned a " + difficulty.toLowerCase(Locale.ROOT) + " battle NPC. Defeat it for " + reward + " XP!");
        return true;
    }

    @EventHandler
    public void onBattleNpcDeath(EntityDeathEvent e) {
        UUID npcId = e.getEntity().getUniqueId();
        UUID ownerId = battleNpcOwners.remove(npcId);
        Integer reward = battleNpcRewards.remove(npcId);
        if (ownerId == null || reward == null) return;
        e.getDrops().clear(); e.setDroppedExp(0);
        Player killer = e.getEntity().getKiller();
        if (killer != null) {
            UUID winnerId = killer.getUniqueId();
            load(winnerId); playerXp.put(winnerId, playerXp.get(winnerId) + reward); checkLevel(killer);
            msg(killer, "Battle NPC defeated! You earned " + reward + " XP."); save(winnerId);
        }
    }

    private boolean featureCommand(CommandSender sender, String cmd, String[] a) {
        if (cmd.equals("april")) {
            if (!sender.isOp()) { msg(sender, "Only OPs can toggle April Fool's Diamonds."); return true; }
            if (a.length != 1 || !(a[0].equalsIgnoreCase("on") || a[0].equalsIgnoreCase("off"))) { msg(sender, "Usage: /april <on|off>"); return true; }
            aprilDiamondsEnabled = a[0].equalsIgnoreCase("on");
            msg(sender, "April Fool's Diamond duplication is now " + (aprilDiamondsEnabled ? "ON" : "OFF") + "."); return true;
        }
        if (cmd.equals("base")) { if (!(sender instanceof Player)) { msg(sender, "Players only."); return true; } return baseCommand((Player)sender, a); }
        if (cmd.equals("npc")) { if (!(sender instanceof Player)) { msg(sender, "Players only."); return true; } return npcCommand((Player)sender, a); }
        if (cmd.equals("keyshop")) {
            if (!(sender instanceof Player)) { msg(sender, "Players only."); return true; }
            Player p=(Player)sender; UUID id=p.getUniqueId(); load(id);
            final double keyPrice=25000.0;
            if (a.length==0 || a[0].equalsIgnoreCase("info")) { msg(p, "Crate Key Shop: 1 key = $25,000. Use /keyshop buy [amount]. You have "+crateKeys.get(id)+" keys."); return true; }
            if (a[0].equalsIgnoreCase("buy")) {
                int count=1; if(a.length>=2) { try { count=Integer.parseInt(a[1]); } catch(Exception ex) { msg(p,"Enter a whole number of keys."); return true; } }
                if(count<1 || count>64) { msg(p,"You can buy 1-64 keys at a time."); return true; }
                double cost=keyPrice*count; if(balances.get(id)<cost) { msg(p,"You need $"+money(cost)+" to buy "+count+" keys."); return true; }
                balances.put(id,balances.get(id)-cost); crateKeys.put(id,crateKeys.get(id)+count); save(id);
                msg(p,"Purchased "+count+" crate key(s) for $"+money(cost)+". Use /crate open."); return true;
            }
            msg(p,"Usage: /keyshop [info|buy [amount]]"); return true;
        }
        if (cmd.equals("owner")) { if (sender instanceof Player) openOwnerMenu((Player)sender); else msg(sender,"Players only."); return true; }
        if (cmd.equals("daily")) {
            if (!(sender instanceof Player)) return true; Player p=(Player)sender; UUID id=p.getUniqueId(); load(id);
            long now=System.currentTimeMillis(), last=dailyClaims.get(id);
            if (now-last < 86400000L) { long left=86400000L-(now-last); msg(p,"Daily reward available in " + (left/3600000L) + "h " + ((left/60000L)%60) + "m."); return true; }
            balances.put(id,balances.get(id)+5000.0); totalEarned.put(id,totalEarned.get(id)+5000); dailyClaims.put(id,now); save(id); msg(p,"Daily reward claimed: $5,000!"); return true;
        }
        if (cmd.equals("bank")) {
            if (!(sender instanceof Player)) return true; Player p=(Player)sender; UUID id=p.getUniqueId(); load(id);
            if (a.length==0 || a[0].equalsIgnoreCase("balance")) { msg(p,"Bank balance: $"+money(bankBalances.get(id))+" | Wallet: $"+money(balances.get(id))); return true; }
            if (a.length!=2 || !amount(a[1]) || !(a[0].equalsIgnoreCase("deposit")||a[0].equalsIgnoreCase("withdraw"))) { msg(p,"Usage: /bank <balance|deposit|withdraw> [amount]"); return true; }
            double v=Double.parseDouble(a[1]);
            if (a[0].equalsIgnoreCase("deposit")) { if(balances.get(id)<v){msg(p,"Not enough wallet money.");return true;} balances.put(id,balances.get(id)-v); bankBalances.put(id,bankBalances.get(id)+v); }
            else { if(bankBalances.get(id)<v){msg(p,"Not enough money in your bank.");return true;} bankBalances.put(id,bankBalances.get(id)-v); balances.put(id,balances.get(id)+v); }
            save(id); msg(p,"Wallet: $"+money(balances.get(id))+" | Bank: $"+money(bankBalances.get(id))); return true;
        }
        if (cmd.equals("auction")) {
            if (!(sender instanceof Player)) return true; Player p=(Player)sender;
            if(a.length==2 && a[0].equalsIgnoreCase("sell") && amount(a[1])) { ItemStack hand=p.getItemInHand(); if(hand==null||hand.getType()==Material.AIR){msg(p,"Hold the item to auction.");return true;} double price=Double.parseDouble(a[1]); int id=nextAuctionId++; auctions.put(id,new AuctionListing(id,p.getName(),price,hand)); p.setItemInHand(null); saveAuctions(); msg(p,"Listed item as auction #"+id+" for $"+money(price)+"."); return true; }
            if(a.length==1 && a[0].equalsIgnoreCase("list")) { msg(p,"Auction listings:"); if(auctions.isEmpty()) msg(p,"No active listings."); for(AuctionListing l:auctions.values()) msg(p,"#"+l.id+" "+l.item.getAmount()+"x "+l.item.getType()+" - $"+money(l.price)+" by "+l.owner+" | /auction buy "+l.id); return true; }
            if(a.length==2 && a[0].equalsIgnoreCase("buy")) { int id; try{id=Integer.parseInt(a[1]);}catch(Exception ex){msg(p,"Invalid auction ID.");return true;} AuctionListing l=auctions.get(id); if(l==null){msg(p,"That listing no longer exists.");return true;} UUID buyer=p.getUniqueId(); load(buyer); if(balances.get(buyer)<l.price){msg(p,"Not enough money.");return true;} if(p.getInventory().firstEmpty()==-1){msg(p,"Your inventory is full.");return true;} balances.put(buyer,balances.get(buyer)-l.price); OfflinePlayer ownerRecord=Bukkit.getOfflinePlayer(l.owner); UUID ownerId=ownerRecord.getUniqueId(); load(ownerId); balances.put(ownerId,balances.get(ownerId)+l.price); save(ownerId); Player owner=online(l.owner); if(owner!=null)msg(owner,"Your auction #"+id+" sold."); p.getInventory().addItem(l.item.clone()); auctions.remove(id);saveAuctions();save(buyer);msg(p,"Purchased auction #"+id+".");return true; }
            msg(p,"Usage: /auction <list|sell <price>|buy <id>>"); return true;
        }
        if (cmd.equals("level") || cmd.equals("playtime")) { if(!(sender instanceof Player))return true; Player p=(Player)sender;load(p.getUniqueId()); if(cmd.equals("level"))msg(p,"Level "+playerLevels.get(p.getUniqueId())+" | XP "+playerXp.get(p.getUniqueId())+"/"+(playerLevels.get(p.getUniqueId())*100)); else msg(p,"Playtime: "+(playMinutes.get(p.getUniqueId())/60)+"h "+(playMinutes.get(p.getUniqueId())%60)+"m"); return true; }
        if (cmd.equals("quest")) { if(!(sender instanceof Player))return true; Player p=(Player)sender;load(p.getUniqueId()); int k=questKills.get(p.getUniqueId()); msg(p,"Daily quest: Get 3 player kills. Progress: "+Math.min(k,3)+"/3. Reward: $10,000 and 100 XP."); if(k>=3){msg(p,"Quest already completed today or awaiting reset.");} return true; }
        if (cmd.equals("crate")) { if(!(sender instanceof Player))return true; Player p=(Player)sender;UUID id=p.getUniqueId();load(id); if(a.length==1&&a[0].equalsIgnoreCase("key")){if(!p.isOp()){msg(p,"Use /keyshop to buy keys.");return true;}crateKeys.put(id,crateKeys.get(id)+1);save(id);msg(p,"Staff granted you 1 crate key.");return true;} if(a.length==0||a[0].equalsIgnoreCase("open")){if(crateKeys.get(id)<=0){msg(p,"You need a crate key. Visit /keyshop.");return true;}crateKeys.put(id,crateKeys.get(id)-1);Random random=new Random();if(random.nextInt(1000000000)==0){giveRewardItems(p,oneShotSword());msg(p,ChatColor.LIGHT_PURPLE+"ULTRA RARE! You pulled the ONE-SHOT SWORD! (1 in 1,000,000,000)");Bukkit.broadcastMessage(ChatColor.GOLD+p.getName()+" pulled the legendary ONE-SHOT SWORD!");}else{int roll=random.nextInt(4);if(roll==0){balances.put(id,balances.get(id)+10000);msg(p,"Crate reward: $10,000!");}else if(roll==1){giveRewardItems(p,new ItemStack(Material.DIAMOND,8));msg(p,"Crate reward: 8 diamonds!");}else if(roll==2){playerXp.put(id,playerXp.get(id)+100);checkLevel(p);msg(p,"Crate reward: 100 XP!");}else{giveRewardItems(p,new ItemStack(Material.GOLDEN_APPLE,3));msg(p,"Crate reward: 3 golden apples!");}}save(id);return true;}msg(p,"Usage: /crate [open|key]");return true; }
        if (cmd.equals("sc")) { if(!(sender instanceof Player)||!sender.isOp()){msg(sender,"Only OP staff can use staff chat.");return true;} if(a.length==0){msg(sender,"Usage: /sc <message>");return true;} String message=ChatColor.DARK_RED+"[STAFF] "+ChatColor.RED+sender.getName()+ChatColor.GRAY+": "+String.join(" ",a);for(Player pl:Bukkit.getOnlinePlayers())if(pl.isOp())pl.sendMessage(message);return true; }
        if (cmd.equals("broadcast")) { if(!sender.isOp()){msg(sender,"Only OPs can broadcast.");return true;} if(a.length==0){msg(sender,"Usage: /broadcast <message>");return true;} Bukkit.broadcastMessage(ChatColor.GOLD+"[DBSMP] "+ChatColor.YELLOW+String.join(" ",a));return true; }
        if (cmd.equals("tempban")) { if(!sender.isOp()){msg(sender,"Only OPs can use timed bans.");return true;} if(a.length<2){msg(sender,"Usage: /tempban <player> <duration> [reason]");return true;} long duration=parseDuration(a[1]); if(duration<0){msg(sender,"Invalid duration. Use 10m, 2h, 7d, or 1w.");return true;} OfflinePlayer target=Bukkit.getOfflinePlayer(a[0]); Date expiry=new Date(System.currentTimeMillis()+duration); String reason=a.length>2?String.join(" ",Arrays.copyOfRange(a,2,a.length)):"Temporary DBSMP ban"; Bukkit.getBanList(BanList.Type.NAME).addBan(a[0],reason,expiry,sender.getName()); Player onlineTarget=online(a[0]); if(onlineTarget!=null)onlineTarget.kickPlayer(ChatColor.RED+"Temporarily banned from DBSMP.\nReason: "+reason+"\nExpires: "+expiry.toString()); msg(sender,a[0]+" banned until "+expiry.toString()+".");return true; }
        if (cmd.equals("customenchant")) { if(!(sender instanceof Player)||!sender.isOp()){msg(sender,"Only OPs can apply custom enchantments.");return true;} Player p=(Player)sender; if(a.length!=1){msg(p,"Usage: /customenchant <justin|ryden|braxton|mymy>");return true;} ItemStack item=p.getItemInHand();if(item==null||item.getType()==Material.AIR){msg(p,"Hold any item first.");return true;}String type=a[0].toUpperCase(Locale.ROOT);if(!Arrays.asList("JUSTIN","RYDEN","BRAXTON","MYMY").contains(type)){msg(p,"Unknown enchantment.");return true;}ItemMeta meta=item.getItemMeta();List<String> lore=meta.hasLore()?new ArrayList<String>(meta.getLore()):new ArrayList<String>();lore.add(ChatColor.DARK_GRAY+"DBSMP_ENCHANT:"+(type.equals("JUSTIN")?"JUSTIN_ENCHANT":type));meta.setLore(lore);meta.setDisplayName(ChatColor.LIGHT_PURPLE+type+" Enchanted "+item.getType().toString());item.setItemMeta(meta);item.addUnsafeEnchantment(Enchantment.DURABILITY,1);p.setItemInHand(item);msg(p,type+" enchantment applied.");return true; }
        return false;
    }

    @EventHandler
    public void onOwnerMenuClick(InventoryClickEvent e) {
        if (e.getView()==null || !ownerMenuTitle.equals(e.getView().getTitle())) return;
        e.setCancelled(true); if(!(e.getWhoClicked() instanceof Player))return; Player p=(Player)e.getWhoClicked(); if(!p.isOp()) {p.closeInventory();return;}
        int slot=e.getRawSlot();
        if(slot==10){msg(p,"Use /broadcast <message> to announce to the server.");}
        else if(slot==11){for(World w:Bukkit.getWorlds())w.setTime(1000L);msg(p,"Set daytime in all worlds.");}
        else if(slot==12){for(World w:Bukkit.getWorlds())w.setTime(13000L);msg(p,"Set nighttime in all worlds.");}
        else if(slot==13){for(World w:Bukkit.getWorlds()){w.setStorm(false);w.setThundering(false);}msg(p,"Cleared weather in all worlds.");}
        else if(slot==14){msg(p,"Use /tempban <player> <duration> [reason]. Durations: 10m, 2h, 7d, 1w.");}
        else if(slot==15){msg(p,"Use /sc <message> for private staff chat.");}
        else if(slot==16)p.closeInventory();
    }

    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String cmd = c.getName().toLowerCase();
        if (featureCommand(s, cmd, a)) return true;

        if (cmd.equals("baltop")) {
            int page = 1;
            if (a.length > 0) {
                try {
                    page = Integer.parseInt(a[0]);
                    if (page < 1) {
                        msg(s, "Page must be 1 or higher.");
                        return true;
                    }
                } catch (NumberFormatException e) {
                    msg(s, "Usage: /baltop [page]");
                    return true;
                }
            }
            showBaltop(s, page);
            return true;
        }

        if (cmd.equals("stats")) {
            if (!(s instanceof Player)) {
                msg(s, "Players only.");
                return true;
            }
            Player p = (Player) s;
            UUID id = p.getUniqueId();
            load(id);
            msg(p, "===== YOUR DBSMP STATS =====");
            msg(p, "Balance: $" + money(balances.get(id)));
            msg(p, "Total earned: $" + totalEarned.get(id));
            msg(p, "Items sold: " + itemsSold.get(id));
            msg(p, "Trades completed: " + tradesCompleted.get(id));
            msg(p, "Kills: " + kills.get(id));
            return true;
        }

        if (cmd.equals("eco")) {
            if (!s.hasPermission("dbsmp.admin")) { msg(s, "No permission."); return true; }
            if (a.length != 3 || !(a[0].equalsIgnoreCase("give") || a[0].equalsIgnoreCase("take") || a[0].equalsIgnoreCase("set")) || !amount(a[2])) {
                msg(s, "Usage: /eco <give|take|set> <player> <amount>");
                return true;
            }
            OfflinePlayer op = Bukkit.getOfflinePlayer(a[1]);
            UUID id = op.getUniqueId();
            load(id);
            double v = Double.parseDouble(a[2]), b = balances.get(id);
            balances.put(id, a[0].equalsIgnoreCase("give") ? b + v : a[0].equalsIgnoreCase("take") ? Math.max(0, b - v) : v);
            save(id);
            msg(s, "Balance for " + a[1] + " is now $" + money(balances.get(id)));
            return true;
        }

        if (cmd.equals("bal")) {
            if (a.length > 0 && s.hasPermission("dbsmp.admin")) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(a[0]);
                load(op.getUniqueId());
                msg(s, a[0] + " has $" + money(balances.get(op.getUniqueId())));
                return true;
            }
            if (!(s instanceof Player)) { msg(s, "Players only."); return true; }
            Player p = (Player) s;
            load(p.getUniqueId());
            msg(p, "Balance: $" + money(balances.get(p.getUniqueId())));
            return true;
        }

        if (cmd.equals("pay")) {
            if (!(s instanceof Player) || a.length != 2 || !amount(a[1])) {
                msg(s, "Usage: /pay <player> <amount>");
                return true;
            }
            Player p = (Player) s, t = online(a[0]);
            if (t == null || t.equals(p)) { msg(p, "That player must be online and cannot be you."); return true; }
            double v = Double.parseDouble(a[1]);
            load(p.getUniqueId());
            load(t.getUniqueId());
            if (balances.get(p.getUniqueId()) < v) { msg(p, "Not enough money."); return true; }
            balances.put(p.getUniqueId(), balances.get(p.getUniqueId()) - v);
            balances.put(t.getUniqueId(), balances.get(t.getUniqueId()) + v);
            save(p.getUniqueId());
            save(t.getUniqueId());
            msg(p, "Sent $" + money(v) + " to " + t.getName() + ".");
            msg(t, "You received $" + money(v) + " from " + p.getName() + ".");
            return true;
        }

        if (cmd.equals("shop")) {
            if (s instanceof Player) openShop((Player) s);
            else msg(s, "Players only.");
            return true;
        }

        if (cmd.equals("sell")) {
            if (s instanceof Player) openSellShop((Player) s);
            else msg(s, "Players only.");
            return true;
        }

        if (cmd.equals("inv") || cmd.equals("inventory")) {
            if (s instanceof Player) openInventoryView((Player) s);
            else msg(s, "Players only.");
            return true;
        }

        if (cmd.equals("reveal")) return revealCommand(s, a);
        if (cmd.equals("redeem")) return redeemCommand(s, a);
        if (cmd.equals("friend") || cmd.equals("friends")) return friendCommand(s, a);
        if (cmd.equals("trade")) return tradeCommand(s, a);
        return false;
    }

    private void showBaltop(CommandSender sender, int page) {
        File[] files = dataDir.listFiles();
        if (files == null) {
            msg(sender, "Could not read player data.");
            return;
        }

        List<LeaderEntry> entries = new ArrayList<LeaderEntry>();
        for (File f : files) {
            if (!f.isFile() || !f.getName().toLowerCase().endsWith(".yml")) continue;
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            String rawId = y.getString("uuid");
            String name = y.getString("last-known-name");
            if (name == null || name.trim().isEmpty()) name = "Unknown";

            // Include only valid player data files with a stored UUID.
            if (rawId == null) continue;
            try {
                UUID.fromString(rawId);
            } catch (IllegalArgumentException ex) {
                continue;
            }

            entries.add(new LeaderEntry(name, y.getDouble("balance", 30000.0)));
        }

        Collections.sort(entries, new Comparator<LeaderEntry>() {
            public int compare(LeaderEntry first, LeaderEntry second) {
                return Double.compare(second.balance, first.balance);
            }
        });

        int perPage = 10;
        int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) perPage));
        if (page > totalPages) {
            msg(sender, "There are only " + totalPages + " leaderboard page(s).");
            page = totalPages;
        }

        int start = (page - 1) * perPage;
        int end = Math.min(start + perPage, entries.size());

        msg(sender, "===== DBSMP RICHEST PLAYERS =====");
        msg(sender, "Page " + page + " of " + totalPages);

        if (entries.isEmpty()) {
            msg(sender, "No player data found yet.");
            return;
        }

        for (int i = start; i < end; i++) {
            LeaderEntry entry = entries.get(i);
            sender.sendMessage(ChatColor.GOLD + "#" + (i + 1) + " " +
                ChatColor.YELLOW + entry.name + ChatColor.GRAY + " - " +
                ChatColor.GREEN + "$" + money(entry.balance));
        }

        if (page < totalPages) msg(sender, "Next page: /baltop " + (page + 1));
        if (page > 1) msg(sender, "Previous page: /baltop " + (page - 1));
    }

    private class LeaderEntry {
        private final String name;
        private final double balance;

        private LeaderEntry(String name, double balance) {
            this.name = name;
            this.balance = balance;
        }
    }

    private double priceFor(Material m) {
        switch (m) {
            case IRON_INGOT: return 100;
            case GOLD_INGOT: return 160;
            case DIAMOND: return 1000;
            case BOW: return 250;
            case ARROW: return 3;
            case IRON_SWORD: return 200;
            case DIAMOND_SWORD: return 900;
            case IRON_CHESTPLATE: return 350;
            case DIAMOND_CHESTPLATE: return 1800;
            case IRON_HELMET: return 200;
            case DIAMOND_HELMET: return 800;
            case IRON_LEGGINGS: return 300;
            case DIAMOND_LEGGINGS: return 1500;
            case IRON_BOOTS: return 180;
            case DIAMOND_BOOTS: return 700;
            case ENCHANTED_BOOK: return 600;
            case EXP_BOTTLE: return 5;
            case GOLDEN_APPLE: return 200;
            case ENDER_PEARL: return 100;
            default: return 0;
        }
    }

    private boolean friendCommand(CommandSender s, String[] a) {
        if (!(s instanceof Player)) { msg(s, "Players only."); return true; }
        Player p = (Player) s;
        UUID id = p.getUniqueId();
        load(id);
        if (a.length == 0 || a[0].equalsIgnoreCase("list")) {
            msg(p, "Friends: " + (friends.get(id).isEmpty() ? "none" : names(friends.get(id))));
            return true;
        }
        if (a[0].equalsIgnoreCase("accept")) {
            UUID from = friendRequests.remove(id);
            if (from == null) { msg(p, "No pending friend request."); return true; }
            load(from);
            friends.get(id).add(from);
            friends.get(from).add(id);
            save(id);
            save(from);
            Player other = Bukkit.getPlayer(from);
            msg(p, "You are now friends with " + (other == null ? Bukkit.getOfflinePlayer(from).getName() : other.getName()) + ".");
            if (other != null) msg(other, p.getName() + " accepted your friend request.");
            return true;
        }
        Player t = online(a[0]);
        if (t == null || t.equals(p)) { msg(p, "That player must be online and cannot be you."); return true; }
        load(t.getUniqueId());
        if (friends.get(id).contains(t.getUniqueId())) { msg(p, "You are already friends."); return true; }
        friendRequests.put(t.getUniqueId(), id);
        msg(p, "Friend request sent to " + t.getName() + ".");
        msg(t, p.getName() + " sent you a friend request. Use /friend accept.");
        return true;
    }

    private String names(Set<UUID> ids) {
        List<String> out = new ArrayList<String>();
        for (UUID id : ids) {
            String n = Bukkit.getOfflinePlayer(id).getName();
            out.add(n == null ? id.toString().substring(0, 8) : n);
        }
        return out.toString();
    }

    private boolean tradeCommand(CommandSender s, String[] a) {
        if (!(s instanceof Player)) { msg(s, "Players only."); return true; }
        Player p = (Player) s;
        UUID id = p.getUniqueId();
        load(id);
        if (a.length == 0) {
            msg(p, "/trade <player>, /trade accept, /trade item, /trade money <amount>, /trade confirm, /trade cancel");
            return true;
        }
        if (a[0].equalsIgnoreCase("accept")) {
            UUID from = tradeRequests.remove(id);
            if (from == null) { msg(p, "No pending trade request."); return true; }
            Player other = Bukkit.getPlayer(from);
            if (other == null) { msg(p, "That player is offline."); return true; }
            load(from);
            Trade t = new Trade(from, id);
            trades.put(from, t);
            trades.put(id, t);
            tradeItems.put(from, new ArrayList<ItemStack>());
            tradeItems.put(id, new ArrayList<ItemStack>());
            tradeMoney.put(from, 0.0);
            tradeMoney.put(id, 0.0);
            msg(p, "Trade started with " + other.getName() + ". Use /trade item while holding an item, /trade money <amount>, then both use /trade confirm.");
            msg(other, "Trade started with " + p.getName() + ". Use /trade item while holding an item, /trade money <amount>, then both use /trade confirm.");
            return true;
        }

        Trade t = trades.get(id);
        if (a[0].equalsIgnoreCase("cancel")) {
            if (t != null) cancelTrade(t, "Trade cancelled.");
            else msg(p, "No active trade.");
            return true;
        }
        if (t == null) {
            if (a[0].equalsIgnoreCase("confirm") || a[0].equalsIgnoreCase("item") || a[0].equalsIgnoreCase("money")) {
                msg(p, "You have no active trade.");
                return true;
            }
            Player target = online(a[0]);
            if (target == null || target.equals(p)) { msg(p, "That player must be online and cannot be you."); return true; }
            tradeRequests.put(target.getUniqueId(), id);
            msg(p, "Trade request sent to " + target.getName() + ".");
            msg(target, p.getName() + " wants to trade. Use /trade accept.");
            return true;
        }

        if (a[0].equalsIgnoreCase("item")) {
            ItemStack hand = p.getItemInHand();
            if (hand == null || hand.getType() == Material.AIR) { msg(p, "Hold the item you want to offer."); return true; }
            tradeItems.get(id).add(hand.clone());
            p.setItemInHand(null);
            t.confirmed.clear();
            tellTrade(t, "Item added to " + p.getName() + "'s offer. Both players must confirm again.");
            return true;
        }

        if (a[0].equalsIgnoreCase("money")) {
            if (a.length != 2 || !amount(a[1])) { msg(p, "Usage: /trade money <amount>"); return true; }
            double v = Double.parseDouble(a[1]);
            if (balances.get(id) < v) { msg(p, "Not enough money."); return true; }
            tradeMoney.put(id, v);
            t.confirmed.clear();
            tellTrade(t, p.getName() + " offered $" + money(v) + ". Both players must confirm again.");
            return true;
        }

        if (a[0].equalsIgnoreCase("confirm")) {
            t.confirmed.add(id);
            UUID other = t.other(id);
            Player op = Bukkit.getPlayer(other);
            msg(p, "Trade confirmed. Waiting for the other player.");
            if (t.confirmed.size() == 2) {
                if (op == null) { cancelTrade(t, "Trade cancelled because a player went offline."); return true; }
                if (balances.get(id) < tradeMoney.get(id) || balances.get(other) < tradeMoney.get(other)) {
                    cancelTrade(t, "Trade cancelled: one player no longer has enough money.");
                    return true;
                }
                for (UUID who : Arrays.asList(id, other)) {
                    Player recipient = Bukkit.getPlayer(who);
                    UUID from = who.equals(id) ? other : id;
                    for (ItemStack item : tradeItems.get(from)) {
                        Map<Integer, ItemStack> leftover = recipient.getInventory().addItem(item.clone());
                        for (ItemStack rem : leftover.values()) recipient.getWorld().dropItemNaturally(recipient.getLocation(), rem);
                    }
                    balances.put(who, balances.get(who) - tradeMoney.get(who) + tradeMoney.get(from));
                    tradesCompleted.put(who, tradesCompleted.get(who) + 1);
                    save(who);
                }
                tellTrade(t, "Trade completed successfully.");
                clearTrade(t);
            }
            return true;
        }

        msg(p, "Unknown trade option.");
        return true;
    }

    private void tellTrade(Trade t, String m) {
        Player a = Bukkit.getPlayer(t.a), b = Bukkit.getPlayer(t.b);
        if (a != null) msg(a, m);
        if (b != null) msg(b, m);
    }

    private void clearTrade(Trade t) {
        trades.remove(t.a);
        trades.remove(t.b);
        tradeItems.remove(t.a);
        tradeItems.remove(t.b);
        tradeMoney.remove(t.a);
        tradeMoney.remove(t.b);
        t.confirmed.clear();
    }

    private void cancelTrade(Trade t, String reason) {
        for (UUID id : Arrays.asList(t.a, t.b)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                List<ItemStack> its = tradeItems.get(id);
                if (its != null) {
                    for (ItemStack it : its) {
                        Map<Integer, ItemStack> left = p.getInventory().addItem(it);
                        for (ItemStack rem : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rem);
                    }
                }
            }
        }
        tellTrade(t, reason);
        clearTrade(t);
    }

    private class Trade {
        UUID a, b;
        Set<UUID> confirmed = new HashSet<UUID>();
        Trade(UUID x, UUID y) { a = x; b = y; }
        UUID other(UUID id) { return id.equals(a) ? b : a; }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        Trade activeTrade = trades.get(id);
        if (activeTrade != null) {
            cancelTrade(activeTrade, "Trade cancelled because a player disconnected. Your offered items were returned where possible.");
        }
        tradeRequests.remove(id);
        for (Map.Entry<UUID, UUID> request : new HashMap<UUID, UUID>(tradeRequests).entrySet()) {
            if (id.equals(request.getValue())) tradeRequests.remove(request.getKey());
        }
        save(id);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        load(p.getUniqueId());
        save(p.getUniqueId());
        refreshAllScoreboards();
    }
}
