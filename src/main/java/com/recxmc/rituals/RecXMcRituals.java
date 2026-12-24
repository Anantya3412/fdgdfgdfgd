package com.recxmc.rituals;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.Location;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.io.File;

public final class RecXMcRituals extends JavaPlugin implements Listener, TabExecutor {
    private final Map<String, String> weapons = new LinkedHashMap<>();
    private final Map<String, ItemStack[]> recipes = new HashMap<>();
    private final Map<UUID, Ritual> rituals = new HashMap<>();
    private final Map<UUID, String> editorWeapon = new HashMap<>();
    private final Map<UUID, Bounty> bounties = new HashMap<>();
    private final Map<UUID, Inventory> editorInventories = new HashMap<>();
    private final Map<UUID, String> recipeViewWeapon = new HashMap<>();
    private final Map<String, ItemStack> weaponIcons = new HashMap<>();
    private NamespacedKey recipeKey;
    private File ritualTimesFile;
    private FileConfiguration ritualTimes;

    @Override public void onEnable() {
        saveDefaultConfig(); recipeKey = new NamespacedKey(this, "ritual_recipe");
        loadWeapons(); loadRitualTimes(); loadWeaponIcons(); loadRecipes();
        Objects.requireNonNull(getCommand("recxmc")).setExecutor(this);
        Objects.requireNonNull(getCommand("recxmc")).setTabCompleter(this);
        startBountyTicker();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("RecXMcRituals enabled. Original Altar weapon plugins are not modified.");
    }
    @Override public void onDisable() { for (Ritual r : new ArrayList<>(rituals.values())) r.finish(false); saveRecipes(); }

    private void loadWeapons() {
        weapons.clear(); ConfigurationSection s = getConfig().getConfigurationSection("weapons");
        if (s != null) for (String key : s.getKeys(false)) weapons.put(key.toLowerCase(Locale.ROOT), s.getString(key, key));
    }
    private void loadRitualTimes() {
        ritualTimesFile = new File(getDataFolder(), "ritual-times.yml");
        if (!ritualTimesFile.exists()) {
            getDataFolder().mkdirs();
            saveResource("ritual-times.yml", false);
        }
        ritualTimes = YamlConfiguration.loadConfiguration(ritualTimesFile);
    }

    private void loadWeaponIcons() {
        weaponIcons.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("saved-weapon-icons");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            Object value = section.get(id);
            if (value instanceof ItemStack item && item.getType() != Material.AIR) {
                weaponIcons.put(id, item.clone());
            }
        }
    }

    private int ritualDurationSeconds(String weaponId) {
        // The dedicated ritual-times.yml is the only source for ritual duration.
        // Per-weapon values override the shared default; all values are minutes.
        int minutes = ritualTimes.getInt("weapons." + weaponId,
                ritualTimes.getInt("default-duration-minutes", 30));
        return Math.max(1, minutes) * 60;
    }

    private void loadRecipes() {
        recipes.clear();
        ConfigurationSection root = getConfig().getConfigurationSection("saved-recipes");
        if (root != null) for (String id : root.getKeys(false)) {
            List<?> raw = root.getList(id);
            if (raw == null || raw.size() != 9) continue;
            ItemStack[] matrix = new ItemStack[9];
            for (int i = 0; i < 9; i++) matrix[i] = raw.get(i) instanceof ItemStack item ? item : null;
            recipes.put(id, matrix);
        }
        String[][] patterns = {
            {"DIAMOND","AMETHYST_SHARD","DIAMOND","BLAZE_ROD","NETHER_STAR","BLAZE_ROD","DIAMOND","AMETHYST_SHARD","DIAMOND"},
            {"BONE","IRON_INGOT","BONE","IRON_INGOT","DIAMOND","IRON_INGOT","BONE","IRON_INGOT","BONE"},
            {"PRISMARINE_SHARD","PRISMARINE_CRYSTALS","PRISMARINE_SHARD","DIAMOND","TRIDENT","DIAMOND","PRISMARINE_SHARD","PRISMARINE_CRYSTALS","PRISMARINE_SHARD"},
            {"OBSIDIAN","ENDER_EYE","OBSIDIAN","GOLD_INGOT","NETHER_STAR","GOLD_INGOT","OBSIDIAN","ENDER_EYE","OBSIDIAN"},
            {"PHANTOM_MEMBRANE","FEATHER","PHANTOM_MEMBRANE","ENDER_PEARL","DIAMOND","ENDER_PEARL","PHANTOM_MEMBRANE","FEATHER","PHANTOM_MEMBRANE"},
            {"SCULK_CATALYST","ECHO_SHARD","SCULK_CATALYST","AMETHYST_SHARD","NETHERITE_INGOT","AMETHYST_SHARD","SCULK_CATALYST","ECHO_SHARD","SCULK_CATALYST"},
            {"BREEZE_ROD","FEATHER","BREEZE_ROD","IRON_INGOT","DIAMOND","IRON_INGOT","BREEZE_ROD","FEATHER","BREEZE_ROD"},
            {"IRON_BLOCK","GOLD_INGOT","IRON_BLOCK","GOLD_INGOT","NETHERITE_INGOT","GOLD_INGOT","IRON_BLOCK","GOLD_INGOT","IRON_BLOCK"},
            {"AMETHYST_SHARD","ECHO_SHARD","AMETHYST_SHARD","ENDER_PEARL","DIAMOND","ENDER_PEARL","AMETHYST_SHARD","ECHO_SHARD","AMETHYST_SHARD"},
            {"WITHER_SKELETON_SKULL","BONE","WITHER_SKELETON_SKULL","SOUL_SAND","NETHER_STAR","SOUL_SAND","WITHER_SKELETON_SKULL","BONE","WITHER_SKELETON_SKULL"},
            {"GOLD_INGOT","GOLD_INGOT","GOLD_INGOT","GOLD_INGOT","TOTEM_OF_UNDYING","GOLD_INGOT","GOLD_INGOT","GOLD_INGOT","GOLD_INGOT"},
            {"HEART_OF_THE_SEA","PRISMARINE_SHARD","HEART_OF_THE_SEA","TRIDENT","DIAMOND","TRIDENT","HEART_OF_THE_SEA","PRISMARINE_SHARD","HEART_OF_THE_SEA"},
            {"NETHERITE_INGOT","AMETHYST_SHARD","NETHERITE_INGOT","DIAMOND","NETHER_STAR","DIAMOND","NETHERITE_INGOT","AMETHYST_SHARD","NETHERITE_INGOT"}
        };
        int n = 0;
        for (String id : weapons.keySet()) {
            if (!recipes.containsKey(id)) {
                ItemStack[] matrix = new ItemStack[9];
                String[] pattern = patterns[n % patterns.length];
                for (int i = 0; i < 9; i++) matrix[i] = new ItemStack(Material.valueOf(pattern[i]));
                recipes.put(id, matrix);
            }
            n++;
        }
        saveRecipes();
    }
    private void saveRecipes() {
        getConfig().set("saved-recipes", null);
        for (var e : recipes.entrySet()) getConfig().set("saved-recipes." + e.getKey(), Arrays.asList(e.getValue()));
        saveConfig();
    }
    private String color(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    private String blueGradient(String text) {
        StringBuilder out = new StringBuilder();
        int len = Math.max(1, text.length() - 1);
        for (int i = 0; i < text.length(); i++) {
            double t = i / (double) len;
            int r = (int)Math.round(75 + (55 - 75) * t);
            int g = (int)Math.round(245 + (125 - 245) * t);
            int b = (int)Math.round(245 + (255 - 245) * t);
            String hex = String.format(Locale.ROOT, "%02X%02X%02X", r, g, b);
            out.append("§x");
            for (char c : hex.toCharArray()) out.append('§').append(c);
            out.append(text.charAt(i));
        }
        return out.toString();
    }

    private String keyFor(String input) {
        String q = input.toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (weapons.containsKey(q)) return q;
        for (var e : weapons.entrySet()) if (e.getValue().equalsIgnoreCase(input)) return e.getKey();
        return null;
    }
    private ItemStack icon(String name, Material material) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&b&l" + name)); item.setItemMeta(meta); return item;
    }
    private String weaponName(String id) {
        return weapons.getOrDefault(id, id);
    }

    private boolean isWeaponEnabled(String id) {
        return !getConfig().getStringList("ritual.disabled-weapons").contains(id);
    }

    private boolean ritualNear(Player player, Ritual ritual) {
        if (!player.getWorld().equals(ritual.location.getWorld())) return false;
        double radius = Math.max(1.0, getConfig().getDouble("ritual.bossbar-view-distance", 100.0));
        return player.getLocation().distanceSquared(ritual.location) <= radius * radius;
    }

    private String weaponColor(String id) {
        return color(getConfig().getString("weapon-name-colors." + id, "&b&l"));
    }

    private Material fallbackWeaponMaterial(String id) {
        String configured = getConfig().getString("weapon-icon-materials." + id, "NETHERITE_SWORD");
        try {
            return Material.valueOf(configured.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Material.NETHERITE_SWORD;
        }
    }

    private ItemStack weaponIcon(String id) {
        ItemStack cached = weaponIcons.get(id);
        ItemStack display = cached == null
                ? new ItemStack(fallbackWeaponMaterial(id))
                : cached.clone();
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(weaponColor(id) + weaponName(id));
            display.setItemMeta(meta);
        }
        return display;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player) && args.length < 2) { sender.sendMessage("Use /recxmc ritual list from console."); return true; }
        if (!(args.length > 0 && (args[0].equalsIgnoreCase("recipes") || args[0].equalsIgnoreCase("recipe"))) && !sender.hasPermission("recxmc.admin")) { sender.sendMessage(color("&cNo permission.")); return true; }
        if (args.length == 0) { help(sender); return true; }
        if (args[0].equalsIgnoreCase("bounty")) {
            if (!sender.isOp()) { sender.sendMessage(color("&cOnly server operators can manage bounties.")); return true; }
            if (args.length >= 2 && args[1].equalsIgnoreCase("add")) {
                if (args.length < 4) { sender.sendMessage(color("&cUsage: /recxmc bounty add <player> <weapon name>")); return true; }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null) { sender.sendMessage(color("&cThat player must be online.")); return true; }
                String weaponId = keyFor(String.join(" ", Arrays.copyOfRange(args, 3, args.length)));
                if (weaponId == null) { sender.sendMessage(color("&cUnknown weapon. Use tab suggestions.")); return true; }
                Bounty old = bounties.remove(target.getUniqueId());
                if (old != null) old.bar.removeAll();
                int seconds = Math.max(1, getConfig().getInt("bounty.duration-seconds", 1800));
                Bounty bounty = new Bounty(target.getUniqueId(), weaponId, seconds);
                bounties.put(target.getUniqueId(), bounty);
                sender.sendMessage(color("&aBounty placed on &f" + target.getName() + " &afor &b" + weapons.get(weaponId) + "&a."));
                Bukkit.broadcastMessage(color("&c&lBOUNTY! &f" + target.getName() + " &chas a bounty: &b" + weapons.get(weaponId) + "&c!"));
                return true;
            }
            if (args.length >= 3 && args[1].equalsIgnoreCase("remove")) {
                Player target = Bukkit.getPlayerExact(args[2]);
                UUID targetId = target != null ? target.getUniqueId() : Bukkit.getOfflinePlayer(args[2]).getUniqueId();
                Bounty removed = bounties.remove(targetId);
                if (removed == null) sender.sendMessage(color("&cThat player has no active bounty."));
                else { removed.bar.removeAll(); sender.sendMessage(color("&aBounty removed.")); }
                return true;
            }
            if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
                sender.sendMessage(color("&bActive bounties: &f" + bounties.size()));
                for (Bounty b : bounties.values()) { Player target = Bukkit.getPlayer(b.target); sender.sendMessage(color("&7- &f" + (target == null ? b.target : target.getName()) + " &7| &b" + weapons.get(b.weapon) + " &7| &f" + formatTime(b.remaining))); }
                return true;
            }
            sender.sendMessage(color("&b/recxmc bounty add <player> <weapon>"));
            sender.sendMessage(color("&b/recxmc bounty remove <player>"));
            sender.sendMessage(color("&b/recxmc bounty list"));
            return true;
        }
        if (args[0].equalsIgnoreCase("recipes") || args[0].equalsIgnoreCase("recipe")) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
            openRecipeBook(p); return true;
        }
        if (args[0].equalsIgnoreCase("set") && args.length >= 2 && args[1].equalsIgnoreCase("recipy")) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
            openWeaponSelector(p); return true;
        }
        if (args[0].equalsIgnoreCase("rituals")) {
            if (args.length >= 2 && args[1].equalsIgnoreCase("stop")) {
                if (args.length == 2) {
                    if (rituals.isEmpty()) { sender.sendMessage(color("&7There are no active weapon rituals.")); return true; }
                    sender.sendMessage(color("&b&lActive weapon rituals &7(choose one to stop):"));
                    for (Ritual active : rituals.values()) {
                        sender.sendMessage(color("&7- " + weaponColor(active.weapon) + weaponName(active.weapon)
                            + " &8| &f" + coords(active.location) + " &8| &e" + formatTime(Math.max(0, active.duration - active.elapsed)) + " left"
                            + " &7- &f/recxmc rituals stop " + active.weapon));
                    }
                    sender.sendMessage(color("&7Use &f/recxmc rituals stop all &7to stop every ritual."));
                    return true;
                }
                if (args[2].equalsIgnoreCase("all")) {
                    List<Ritual> activeRituals = new ArrayList<>(rituals.values());
                    int count = activeRituals.size();
                    for (Ritual active : activeRituals) active.finish(false);
                    sender.sendMessage(color("&aStopped &f" + count + " &aactive ritual(s)."));
                    return true;
                }
                String requested = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                String id = keyFor(requested);
                if (id == null) { sender.sendMessage(color("&cUnknown weapon: &f" + requested)); return true; }
                List<Ritual> matches = new ArrayList<>();
                for (Ritual active : rituals.values()) if (active.weapon.equalsIgnoreCase(id)) matches.add(active);
                if (matches.isEmpty()) {
                    sender.sendMessage(color("&cNo active " + weaponName(id) + " ritual."));
                } else {
                    for (Ritual active : matches) active.finish(false);
                    sender.sendMessage(color("&aStopped &f" + matches.size() + " &a" + weaponName(id) + " ritual(s)."));
                }
                return true;
            }
            sender.sendMessage(color("&b/recxmc rituals stop [weapon|all]"));
            return true;
        }
        if (args[0].equalsIgnoreCase("ritual")) {
            if (args.length >= 2 && args[1].equalsIgnoreCase("start")) {
                if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
                if (args.length >= 3) { String id=keyFor(String.join(" ", Arrays.copyOfRange(args,2,args.length))); if(id==null){p.sendMessage(color("&cUnknown weapon. Use tab suggestions."));return true;} startRitual(p.getLocation(), id, p); }
                else openWeaponSelector(p);
                return true;
            }
            if (args.length >= 2 && args[1].equalsIgnoreCase("cancel")) {
                if (args.length >= 3) { String id=keyFor(String.join(" ", Arrays.copyOfRange(args,2,args.length))); Ritual found=null; for(Ritual r:rituals.values()) if(r.weapon.equals(id)){found=r;break;} if(found==null)sender.sendMessage("No matching ritual."); else {found.finish(false);sender.sendMessage("Ritual cancelled.");} }
                else if(sender instanceof Player p) { Ritual owned=null; for(Ritual r:rituals.values()) if(r.owner.equals(p.getUniqueId())) { owned=r; break; } if(owned!=null){owned.finish(false);p.sendMessage("Ritual cancelled.");} else p.sendMessage("You do not own an active ritual. Use /recxmc ritual cancel <weapon>.");}
                else sender.sendMessage("Use /recxmc ritual cancel <weapon>."); return true;
            }
            if (args.length >= 2 && args[1].equalsIgnoreCase("stop") && args.length >= 3 && args[2].equalsIgnoreCase("all")) { for(Ritual r:new ArrayList<>(rituals.values()))r.finish(false); sender.sendMessage("All rituals stopped.");return true; }
            if (args.length >= 2 && args[1].equalsIgnoreCase("list")) { sender.sendMessage(color("&bActive rituals: &f"+rituals.size())); for(Ritual r:rituals.values()) sender.sendMessage(color("&7- &b"+weapons.get(r.weapon)+" &7at &f"+coords(r.location))); return true; }
        }
        help(sender); return true;
    }
    private void help(CommandSender s) { s.sendMessage(color("&b/recxmc bounty add <player> <weapon>"));s.sendMessage(color("&b/recxmc ritual start [weapon]"));s.sendMessage(color("&b/recxmc ritual list|cancel [weapon]|stop all"));s.sendMessage(color("&b/recxmc set recipy"));s.sendMessage(color("&b/recxmc recipes")); }
    private String coords(Location l) { return l.getWorld().getName()+" "+l.getBlockX()+" "+l.getBlockY()+" "+l.getBlockZ(); }

    private void openWeaponSelector(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, color("&8CustomRecipes &7| &fSelect Weapon"));
        int slot = 0;
        for (String id : weapons.keySet()) {
            if (slot >= 45) break;
            ItemStack display = weaponIcon(id);
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                meta.setLore(List.of(color(!isWeaponEnabled(id) ? "&cRitual crafting disabled in config" : (recipes.containsKey(id) ? "&aRecipe saved &7| &eClick to edit" : "&7Click to create recipe"))));
                display.setItemMeta(meta);
            }
            inv.setItem(slot, display);
            slot++;
        }
        inv.setItem(49, icon("&cClose", Material.BARRIER));
        editorInventories.put(p.getUniqueId(), inv);
        // Open immediately. Never execute /giveweapon while populating a GUI:
        // Altar's command may notify the player and can grant items.
        p.openInventory(inv);
    }

    private void openRecipeBook(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, color("&8Altar Weapon Recipes"));
        int slot = 0;
        for (String id : weapons.keySet()) {
            if (slot >= 45) break;
            ItemStack display = weaponIcon(id);
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                meta.setLore(List.of(color(!isWeaponEnabled(id) ? "&cRitual crafting disabled in config" : (recipes.containsKey(id) ? "&aClick to view recipe" : "&cRecipe not configured yet"))));
                display.setItemMeta(meta);
            }
            inv.setItem(slot, display);
            slot++;
        }
        inv.setItem(49, icon("&cClose", Material.BARRIER));
        editorInventories.put(p.getUniqueId(), inv);
        // Open immediately. Never execute /giveweapon while populating a GUI:
        // Altar's command may notify the player and can grant items.
        p.openInventory(inv);
    }

    private void openRecipeViewer(Player p, String id) {
        Inventory inv = Bukkit.createInventory(null, 54, color("&8Recipe: ") + weaponColor(id) + weaponName(id));
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) { fillerMeta.setDisplayName(" "); filler.setItemMeta(fillerMeta); }
        for (int slot = 0; slot < 54; slot++) inv.setItem(slot, filler);
        int[] recipeSlots = {10, 11, 12, 19, 20, 21, 28, 29, 30};
        ItemStack[] recipe = recipes.get(id);
        if (recipe != null) for (int i = 0; i < 9; i++) inv.setItem(recipeSlots[i], recipe[i] == null ? null : recipe[i].clone());
        inv.setItem(49, icon("&eBack to weapons", Material.ARROW));
        editorInventories.put(p.getUniqueId(), inv);
        recipeViewWeapon.put(p.getUniqueId(), id);
        p.openInventory(inv);
    }

    private void openRecipeEditor(Player p, String id) {
        Inventory inv = Bukkit.createInventory(null, 54, color("&8CustomRecipes &7| ") + weaponColor(id) + weaponName(id));
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) { fillerMeta.setDisplayName(" "); filler.setItemMeta(fillerMeta); }
        for (int slot = 0; slot < 54; slot++) inv.setItem(slot, filler);
        int[] recipeSlots = {10, 11, 12, 19, 20, 21, 28, 29, 30};
        for (int slot : recipeSlots) inv.setItem(slot, null);
        inv.setItem(4, icon("&b3x3 Recipe Grid", Material.CRAFTING_TABLE));
        ItemStack[] saved = recipes.get(id);
        if (saved != null) {
            for (int i = 0; i < 9; i++) if (saved[i] != null) inv.setItem(recipeSlots[i], saved[i].clone());
        }
        inv.setItem(45, icon("&aSave Recipe", Material.LIME_DYE));
        inv.setItem(48, icon("&cClear Grid", Material.RED_DYE));
        inv.setItem(50, icon("&cCancel", Material.BARRIER));
        inv.setItem(53, icon("&bSave & Close", Material.EMERALD));
        editorWeapon.put(p.getUniqueId(), id);
        editorInventories.put(p.getUniqueId(), inv);
        p.openInventory(inv);
    }
    @EventHandler public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (editorInventories.get(p.getUniqueId()) != top) return;
        String title = ChatColor.stripColor(e.getView().getTitle());
        int raw = e.getRawSlot();

        if (title.startsWith("Altar Weapon Recipes")) {
            e.setCancelled(true);
            if (raw == 49) { p.closeInventory(); return; }
            if (raw < 0 || raw >= 45 || raw >= weapons.size()) return;
            String id = new ArrayList<>(weapons.keySet()).get(raw);
            openRecipeViewer(p, id);
            return;
        }
        if (title.startsWith("Recipe:") && recipeViewWeapon.containsKey(p.getUniqueId())) {
            e.setCancelled(true);
            if (raw == 49) openRecipeBook(p);
            return;
        }
        if (title.startsWith("CustomRecipes") && !editorWeapon.containsKey(p.getUniqueId())) {
            e.setCancelled(true);
            if (raw == 49) { p.closeInventory(); return; }
            if (raw < 0 || raw >= 45 || raw >= weapons.size()) return;
            String id = new ArrayList<>(weapons.keySet()).get(raw);
            openRecipeEditor(p, id);
            return;
        }
        if (title.startsWith("CustomRecipes") && editorWeapon.containsKey(p.getUniqueId())) {
            String id = editorWeapon.get(p.getUniqueId());
            int[] recipeSlots = {10, 11, 12, 19, 20, 21, 28, 29, 30};
            if (raw >= top.getSize()) {
                if (e.isShiftClick() && e.getCurrentItem() != null && e.getCurrentItem().getType() != Material.AIR) {
                    e.setCancelled(true);
                    for (int slot : recipeSlots) if (top.getItem(slot) == null || top.getItem(slot).getType() == Material.AIR) {
                        top.setItem(slot, e.getCurrentItem().clone());
                        e.setCurrentItem(null);
                        return;
                    }
                    p.sendMessage(color("&cThe 3x3 recipe grid is full."));
                }
                return;
            }
            for (int slot : recipeSlots) if (slot == raw) return;
            e.setCancelled(true);
            if (raw == 45 || raw == 53) {
                ItemStack[] matrix = new ItemStack[9];
                for (int i = 0; i < 9; i++) {
                    ItemStack it = top.getItem(recipeSlots[i]);
                    matrix[i] = it == null || it.getType() == Material.AIR ? null : it.clone();
                }
                if (Arrays.stream(matrix).noneMatch(it -> it != null && it.getType() != Material.AIR)) {
                    p.sendMessage(color("&cPlace at least one ingredient in the 3x3 grid first."));
                    return;
                }
                recipes.put(id, matrix);
                saveRecipes();
                p.sendMessage(color("&aRecipe saved for &b" + weapons.get(id)));
                if (raw == 53) p.closeInventory();
            } else if (raw == 50) p.closeInventory();
            else if (raw == 48) for (int slot : recipeSlots) top.setItem(slot, null);
        }
    }
    @EventHandler public void onRecipeDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (editorInventories.get(p.getUniqueId()) != top || !editorWeapon.containsKey(p.getUniqueId())) return;
        int[] allowed = {10, 11, 12, 19, 20, 21, 28, 29, 30};
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                boolean valid = false;
                for (int slot : allowed) if (slot == raw) valid = true;
                if (!valid) { e.setCancelled(true); return; }
            }
        }
    }

    @EventHandler public void onClose(InventoryCloseEvent e) { UUID id=e.getPlayer().getUniqueId(); if(editorInventories.get(id)==e.getInventory()){editorInventories.remove(id);editorWeapon.remove(id);recipeViewWeapon.remove(id);} }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        // A custom ritual recipe must be allowed to create a preview even when
        // vanilla Minecraft has no recipe for the current 3x3 ingredient layout.
        ItemStack[] matrix = e.getInventory().getMatrix();
        for (var entry : recipes.entrySet()) {
            if (isWeaponEnabled(entry.getKey()) && matches(matrix, entry.getValue())) {
                ItemStack preview = weaponIcon(entry.getKey());
                ItemMeta meta = preview.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(weaponColor(entry.getKey()) + "Ritual: " + weaponName(entry.getKey()));
                    meta.setLore(List.of(color("&7Crafting this pattern starts the altar ritual.")));
                    preview.setItemMeta(meta);
                }
                e.getInventory().setResult(preview);
                return;
            }
        }
        // Do not leave a stale custom result after the ingredients change.
        ItemStack previousResult = e.getInventory().getResult();
        if (previousResult != null && previousResult.hasItemMeta()
                && previousResult.getItemMeta() != null) {
            String previousName = previousResult.getItemMeta().getDisplayName();
            if (previousName != null && ChatColor.stripColor(previousName).startsWith("Ritual:")) {
                e.getInventory().setResult(null);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraftingResultClick(InventoryClickEvent e) {
        // Paper/Bukkit only fires CraftItemEvent for registered vanilla recipes.
        // These ritual recipes are dynamic, so handle the result-slot click directly.
        if (e.getRawSlot() != 0) return;
        if (!(e.getView().getTopInventory() instanceof CraftingInventory crafting)) return;
        if (!(e.getWhoClicked() instanceof Player player)) return;

        ItemStack[] matrix = crafting.getMatrix();
        String found = null;
        for (var entry : recipes.entrySet()) {
            if (isWeaponEnabled(entry.getKey()) && matches(matrix, entry.getValue())) {
                found = entry.getKey();
                break;
            }
        }
        if (found == null) return;

        // Do not allow the preview to be picked up or shift-clicked as a normal item.
        e.setCancelled(true);

        // Check ritual limits before consuming anything.
        if (getConfig().getBoolean("ritual.one-active-ritual-per-world")) {
            for (Ritual active : rituals.values()) {
                if (active.location.getWorld().equals(player.getWorld())) {
                    player.sendMessage(color("&cA ritual is already active in this world."));
                    return;
                }
            }
        }

        ItemStack[] updated = new ItemStack[9];
        ItemStack[] required = recipes.get(found);
        for (int i = 0; i < 9; i++) {
            ItemStack have = matrix[i] == null ? null : matrix[i].clone();
            ItemStack need = required[i];
            if (have != null && need != null && have.getType() != Material.AIR) {
                int left = have.getAmount() - need.getAmount();
                if (left <= 0) have = null;
                else have.setAmount(left);
            }
            updated[i] = have;
        }

        crafting.setMatrix(updated);
        crafting.setResult(null);
        player.updateInventory();

        Location at = crafting.getLocation();
        if (at == null) at = player.getLocation();
        startRitual(at.clone().add(0.5, 1.0, 0.5), found, player);
        player.sendMessage(color("&bRitual started: &f" + weapons.get(found)));
    }

    private boolean matches(ItemStack[] have,ItemStack[] need) {
        if(have==null||need==null||have.length!=9)return false;
        for(int i=0;i<9;i++){ItemStack a=have[i],b=need[i]; if(b==null||b.getType()==Material.AIR){if(a!=null&&a.getType()!=Material.AIR)return false;} else if(a==null||!a.isSimilar(b)||a.getAmount()<b.getAmount())return false;}
        return true;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Reattach active bars explicitly after reconnect; do not rely only on the 20-tick ticker.
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline()) return;
            for (Ritual ritual : rituals.values()) {
                if (!ritual.finished) {
                    ritual.bar.setVisible(true);
                    if (!ritual.bar.getPlayers().contains(player)) ritual.bar.addPlayer(player);
                }
            }
            for (Bounty bounty : bounties.values()) {
                Player target = Bukkit.getPlayer(bounty.target);
                if (target != null && target.isOnline()) {
                    bounty.bar.setVisible(true);
                    if (!bounty.bar.getPlayers().contains(player)) bounty.bar.addPlayer(player);
                }
            }
        });
    }

    @EventHandler
    public void onRitualChunkLoad(ChunkLoadEvent event) {
        // Remove stale displays left by previous plugin versions or cancelled rituals.
        // Active tags are retained, so multiple live rituals remain safe if enabled.
        cleanupOrphanRitualDisplays(event.getChunk());
        for (Ritual ritual : rituals.values()) {
            if (ritual.location.getWorld().equals(event.getWorld())
                    && ritual.location.getChunk().getX() == event.getChunk().getX()
                    && ritual.location.getChunk().getZ() == event.getChunk().getZ()
                    && !ritual.finished) {
                Bukkit.getScheduler().runTask(this, ritual::refreshDisplayEntities);
            }
        }
    }

    private void cleanupOrphanRitualDisplays(org.bukkit.Chunk chunk) {
        Set<String> activeTags = new HashSet<>();
        for (Ritual ritual : rituals.values()) {
            if (!ritual.finished) {
                activeTags.add(ritual.displayTag);
                activeTags.add(ritual.nameTag);
            }
        }
        for (org.bukkit.entity.Entity entity : chunk.getEntities()) {
            for (String tag : entity.getScoreboardTags()) {
                if ((tag.startsWith("recxmc_ritual_display_") || tag.startsWith("recxmc_ritual_name_"))
                        && !activeTags.contains(tag)) {
                    entity.remove();
                    break;
                }
            }
        }
    }

    private void startRitual(Location loc,String id,Player owner) {
        if (!isWeaponEnabled(id)) { owner.sendMessage(color("&cRitual crafting is disabled for &f" + weaponName(id) + "&c.")); return; }
        if(getConfig().getBoolean("ritual.one-active-ritual-per-world")) for(Ritual r:rituals.values()) if(r.location.getWorld().equals(loc.getWorld())){owner.sendMessage(color("&cA ritual is already active in this world."));return;}
        Ritual r=new Ritual(loc,id,owner.getUniqueId()); rituals.put(UUID.randomUUID(),r); r.begin();
    }
    private final class Ritual {
        final Location location; final String weapon; final UUID owner; final int duration; int elapsed=0; final BossBar bar;
        final String displayTag = "recxmc_ritual_display_" + UUID.randomUUID().toString().replace("-", "");
        final String nameTag = "recxmc_ritual_name_" + UUID.randomUUID().toString().replace("-", "");
        BukkitRunnable task; BukkitRunnable spinTask; ItemDisplay displayWeapon; ArmorStand floatingName; ItemStack rewardItem;
        Ritual(Location l,String w,UUID o){location=l.clone();weapon=w;owner=o;duration=ritualDurationSeconds(w);bar=Bukkit.createBossBar("",BarColor.BLUE,BarStyle.SEGMENTED_20);}
        void begin(){bar.setVisible(true);for(Player p:Bukkit.getOnlinePlayers())bar.addPlayer(p); spawnRitualWeapon(this);
            spinTask = new BukkitRunnable() {
                private float yaw = 0.0f;
                private double phase = 0.0;
                @Override public void run() {
                    if (finished) { cancel(); return; }
                    if (!location.getChunk().isLoaded()) return;
                    refreshDisplayEntities();
                    if (displayWeapon != null && displayWeapon.isValid()) {
                        // Faster spin around the vertical axis, with a small dropped-item-like tilt.
                        yaw = (yaw + 2.4f) % 360.0f;
                        phase += 0.18;
                        float bob = (float) (0.06 + Math.sin(phase) * 0.055);
                        Quaternionf gentleTilt = new Quaternionf().rotateZ((float) Math.toRadians(7.0));
                        displayWeapon.setRotation(yaw, 0.0f);
                        displayWeapon.setTransformation(new Transformation(
                            new Vector3f(0.0f, bob, 0.0f),
                            gentleTilt,
                            new Vector3f(0.90f, 0.90f, 0.90f),
                            new Quaternionf()
                        ));
                        if (floatingName != null && floatingName.isValid()) {
                            floatingName.teleport(displayLocation().add(0.0, 0.48 + bob, 0.0));
                        }
                    }
                }
            };
            spinTask.runTaskTimer(RecXMcRituals.this, 1L, 2L);
            task=new BukkitRunnable(){public void run(){elapsed++; double remain=Math.max(0,duration-elapsed);bar.setProgress(Math.max(0,remain/duration));bar.setTitle(color(getConfig().getString("ritual.bossbar-title","&b{weapon} &7| &f{time} &7| &f{world} {x} {y} {z}").replace("{weapon}",weapons.get(weapon)).replace("{time}",formatTime((int)remain)).replace("{world}",location.getWorld().getName()).replace("{x}",String.valueOf(location.getBlockX())).replace("{y}",String.valueOf(location.getBlockY())).replace("{z}",String.valueOf(location.getBlockZ()))));
                 // Ritual bossbars are global: every online player sees them, in every world/dimension.
                 for(Player p:Bukkit.getOnlinePlayers()) if(!bar.getPlayers().contains(p)) bar.addPlayer(p);
                 // Do not force-load the ritual chunk. Persistent display entities return naturally
                 // when players load the chunk again; particles are emitted only while it is loaded.
                 if (location.getChunk().isLoaded()) {
                     Particle particle;
                     try {
                         particle = Particle.valueOf(getConfig().getString("ritual.particle", "END_ROD").toUpperCase(Locale.ROOT));
                         if (particle.getDataType() != Void.class) particle = Particle.END_ROD;
                     } catch (Exception ex) { particle = Particle.END_ROD; }
                     try { location.getWorld().spawnParticle(particle, location.clone().add(0, .4, 0),
                         getConfig().getInt("ritual.particle-count", 18),
                         getConfig().getDouble("ritual.particle-radius", 1.5), .5,
                         getConfig().getDouble("ritual.particle-radius", 1.5), .02);
                     } catch (IllegalArgumentException ignored) { }
                 }
                 if(elapsed>=duration){finish(true);cancel();}
            }};task.runTaskTimer(RecXMcRituals.this,0,20);
            location.getWorld().playSound(location,Sound.BLOCK_BEACON_POWER_SELECT,1,1);
        }
        private boolean finished = false;
        void refreshDisplayEntities() {
            if (rewardItem == null || finished || !location.getChunk().isLoaded()) return;
            displayWeapon = null;
            floatingName = null;
            // Keep exactly ONE display and ONE name per ritual. Older builds could leave
            // duplicate tagged entities behind, which looked like several weapons at once.
            cleanupOrphanRitualDisplays(location.getChunk());
            for (org.bukkit.entity.Entity entity : location.getChunk().getEntities()) {
                if (entity.getScoreboardTags().contains(displayTag) && entity instanceof ItemDisplay itemDisplay) {
                    if (displayWeapon == null) displayWeapon = itemDisplay;
                    else itemDisplay.remove();
                }
                if (entity.getScoreboardTags().contains(nameTag) && entity instanceof ArmorStand stand) {
                    if (floatingName == null) floatingName = stand;
                    else stand.remove();
                }
            }
            if (displayWeapon == null) spawnWeaponDisplay();
            if (floatingName == null) spawnWeaponName();
        }
        private Location displayLocation() { return location.clone().add(0.5, 0.32, 0.5); }
        private void spawnWeaponDisplay() {
            if (rewardItem == null || !location.getChunk().isLoaded()) return;
            Location at = displayLocation();
            // Purge orphaned displays in this chunk before creating this ritual's single display.
        cleanupOrphanRitualDisplays(location.getChunk());
        displayWeapon = location.getWorld().spawn(at, ItemDisplay.class, display -> {
                display.setItemStack(rewardItem.clone());
                // NONE keeps the sword model upright (handle down, blade up), like
                // the user's planted-sword reference. GROUND lays swords flat.
                // Entity yaw supplies a vertical-axis spin; only a tiny local tilt is added.
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                display.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf().rotateZ((float) Math.toRadians(4.0)),
                    new Vector3f(0.90f, 0.90f, 0.90f),
                    new Quaternionf()
                ));
                display.setGravity(false); display.setInvulnerable(true); display.setPersistent(true);
                display.setGlowing(true); display.addScoreboardTag(displayTag);
            });
        }
        private void spawnWeaponName() {
            if (rewardItem == null || !location.getChunk().isLoaded()) return;
            floatingName = location.getWorld().spawn(displayLocation().add(0.0, 0.48, 0.0), ArmorStand.class, stand -> {
                stand.setInvisible(true); stand.setMarker(true); stand.setGravity(false); stand.setInvulnerable(true);
                stand.setCustomName(weaponColor(weapon) + weaponName(weapon)); stand.setCustomNameVisible(true);
                stand.setPersistent(true); stand.setSilent(true); stand.addScoreboardTag(nameTag);
            });
        }
        void finish(boolean reward) {
            if (finished) return;
            finished = true;
            if (task != null) task.cancel();
            if (spinTask != null) spinTask.cancel();
            bar.removeAll(); bar.setVisible(false);
            rituals.entrySet().removeIf(entry -> entry.getValue() == this);
            // Remove every tagged display, not just the most recently cached reference.
            // If the chunk is unloaded, the ChunkLoadEvent handler removes these persistent
            // entities as soon as the chunk is loaded again.
            if (location.getChunk().isLoaded()) {
                for (org.bukkit.entity.Entity entity : location.getChunk().getEntities()) {
                    if (entity.getScoreboardTags().contains(displayTag) || entity.getScoreboardTags().contains(nameTag)) {
                        entity.remove();
                    }
                }
            }
            if (displayWeapon != null && displayWeapon.isValid()) displayWeapon.remove();
            if (floatingName != null && floatingName.isValid()) floatingName.remove();
            if (reward && rewardItem != null) {
                Item rewardDrop = location.getWorld().dropItem(location.clone().add(0.5, 0.15, 0.5), rewardItem.clone());
                rewardDrop.setPickupDelay(20); rewardDrop.setInvulnerable(true);
            } else if (reward) getLogger().warning("Ritual ended without a captured original weapon item: " + weaponName(weapon));
        }
    }
    private void spawnRitualWeapon(Ritual ritual) {
        Player receiver = Bukkit.getPlayer(ritual.owner);
        if (receiver == null) return;

        // Altar's /giveweapon command is the authoritative source for the item.
        // Snapshot first, then remove every item it adds so crafting never grants
        // the weapon directly to the player's inventory before the ritual ends.
        ItemStack[] before = receiver.getInventory().getContents();
        boolean dispatched = Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "giveweapon " + receiver.getName() + " " + ritual.weapon);
        if (!dispatched) {
            receiver.sendMessage(color("&cOriginal Altar giveweapon command was unavailable."));
            return;
        }

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!rituals.containsValue(ritual)) return;
            ItemStack original = extractNewItem(receiver, before);
            if (original == null) {
                receiver.sendMessage(color("&cCould not capture the original Altar weapon. Check the /giveweapon command."));
                return;
            }

            weaponIcons.put(ritual.weapon, original.clone());
            getConfig().set("saved-weapon-icons." + ritual.weapon, original.clone());
            saveConfig();
            ritual.rewardItem = original.clone();

            // Spawn compact, upright display entities. They are persistent so they survive chunk unloads.
            ritual.refreshDisplayEntities();
        }, 2L);
    }

    private ItemStack extractNewItem(Player receiver, ItemStack[] before) {
        ItemStack[] after = receiver.getInventory().getContents();
        ItemStack captured = null;

        for (int i = 0; i < after.length; i++) {
            ItemStack current = after[i];
            ItemStack previous = i < before.length ? before[i] : null;
            if (current == null || current.getType() == Material.AIR) continue;

            if (previous == null || previous.getType() == Material.AIR) {
                if (captured == null) captured = current.clone();
                receiver.getInventory().setItem(i, null);
            } else if (current.isSimilar(previous) && current.getAmount() > previous.getAmount()) {
                int added = current.getAmount() - previous.getAmount();
                if (captured == null) {
                    captured = current.clone();
                    captured.setAmount(added);
                }
                current.setAmount(previous.getAmount());
                receiver.getInventory().setItem(i, current);
            } else if (!current.isSimilar(previous)) {
                if (captured == null) captured = current.clone();
                receiver.getInventory().setItem(i, previous.clone());
            }
        }
        receiver.updateInventory();
        return captured;
    }

    private String formatTime(int seconds) { return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60); }
    private void startBountyTicker() {
        new BukkitRunnable() { @Override public void run() {
            for (Bounty bounty : new ArrayList<>(bounties.values())) {
                Player target = Bukkit.getPlayer(bounty.target);
                if (target == null || !target.isOnline()) {
                    bounty.bar.removeAll();
                } else {
                    bounty.bar.setTitle(color(getConfig().getString("bounty.bossbar-title", "&cBOUNTY: &f{player} &8| &b{weapon} &8| &f{time} &8| &e{x} {y} {z}")
                            .replace("{player}", target.getName()).replace("{weapon}", weapons.get(bounty.weapon))
                            .replace("{time}", formatTime(bounty.remaining)).replace("{world}", target.getWorld().getName())
                            .replace("{x}", String.valueOf(target.getLocation().getBlockX())).replace("{y}", String.valueOf(target.getLocation().getBlockY())).replace("{z}", String.valueOf(target.getLocation().getBlockZ()))));
                    for (Player viewer : Bukkit.getOnlinePlayers()) if (!bounty.bar.getPlayers().contains(viewer)) bounty.bar.addPlayer(viewer);
                    bounty.bar.setProgress(Math.max(0.0, Math.min(1.0, bounty.remaining / (double) bounty.initialDuration)));
                }
                bounty.remaining--;
                if (bounty.remaining <= 0) {
                    bounties.remove(bounty.target); bounty.bar.removeAll();
                    if (target != null) target.sendMessage(color("&cYour bounty has expired."));
                    Bukkit.broadcastMessage(color("&7The bounty on &f" + (target == null ? "a player" : target.getName()) + " &7has expired."));
                }
            }
        }}.runTaskTimer(this, 20L, 20L);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBountyDeath(PlayerDeathEvent event) {
        Player target = event.getEntity(); Bounty bounty = bounties.remove(target.getUniqueId());
        if (bounty == null) return;
        bounty.bar.removeAll(); Player killer = target.getKiller();
        if (killer == null) { Bukkit.broadcastMessage(color("&cThe bounty on " + target.getName() + " ended, but there was no player killer.")); return; }
        giveOriginalWeaponToPlayer(killer, bounty.weapon);
        Bukkit.broadcastMessage(color("&6&lBOUNTY CLAIMED! &f" + killer.getName() + " &7killed &f" + target.getName() + " &7and claimed &b" + weapons.get(bounty.weapon) + "&7!"));
    }
    private void giveOriginalWeaponToPlayer(Player receiver, String weaponId) {
        // Use Altar's exact internal weapon ID, not the display name.
        boolean dispatched = Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "giveweapon " + receiver.getName() + " " + weaponId);
        if (!dispatched) receiver.sendMessage(color("&cThe original Altar weapon command was unavailable. No substitute item was given."));
    }
    private final class Bounty {
        final UUID target; final String weapon; final int initialDuration; int remaining; final BossBar bar;
        Bounty(UUID target, String weapon, int seconds) { this.target=target; this.weapon=weapon; this.initialDuration=seconds; this.remaining=seconds; this.bar=Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID); this.bar.setVisible(true); }
    }

    @Override public List<String> onTabComplete(CommandSender s,Command c,String a,String[] args) {
        if(args.length==1)return List.of("ritual","set","bounty","recipes").stream().filter(x->x.startsWith(args[0].toLowerCase())).toList();
        if(args.length==2&&(args[0].equalsIgnoreCase("ritual")||args[0].equalsIgnoreCase("rituals")))return (args[0].equalsIgnoreCase("rituals")?List.of("stop"):List.of("start","list","cancel","stop")).stream().filter(x->x.startsWith(args[1].toLowerCase())).toList();
        if(args.length>=3&&args[0].equalsIgnoreCase("rituals")&&args[1].equalsIgnoreCase("stop")) {
            List<String> choices=new ArrayList<>(); choices.add("all"); for(Ritual active:rituals.values()) choices.add(active.weapon);
            return choices.stream().filter(x->x.startsWith(args[args.length-1].toLowerCase())).toList();
        }
        if(args.length==3&&args[0].equalsIgnoreCase("ritual")&&(args[1].equalsIgnoreCase("start")||args[1].equalsIgnoreCase("cancel")))return weapons.values().stream().filter(x->x.toLowerCase().startsWith(args[2].toLowerCase())).toList();
        if(args.length==2&&args[0].equalsIgnoreCase("set"))return List.of("recipy");
        if(args.length==2&&args[0].equalsIgnoreCase("bounty"))return List.of("add","remove","list");
        if(args.length==3&&args[0].equalsIgnoreCase("bounty")&&(args[1].equalsIgnoreCase("add")||args[1].equalsIgnoreCase("remove")))return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x->x.toLowerCase().startsWith(args[2].toLowerCase())).toList();
        if(args.length>=4&&args[0].equalsIgnoreCase("bounty")&&args[1].equalsIgnoreCase("add"))return weapons.values().stream().filter(x->x.toLowerCase().startsWith(args[args.length-1].toLowerCase())).toList();
        return Collections.emptyList();
    }
}
