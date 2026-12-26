package it.cronosmc.auctionhouse;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AuctionHousePlugin extends JavaPlugin implements Listener, TabCompleter {
    private final Map<UUID, Integer> guiPages = new ConcurrentHashMap<>();
    private final List<AuctionListing> listings = new ArrayList<>();
    private final NamespacedKey listingKey = new NamespacedKey(this, "listing");
    private DecimalFormat priceFormat = new DecimalFormat("0.##");
    private double minimumPrice = 1.0;
    private int durationHours = 48;
    private int listingLimit = 10;
    private String guiTitle = "&8Casa d'Aste";
    private BukkitTask cleanupTask;

    private Object economy;
    private Method economyBalance;
    private Method economyHas;
    private Method economyWithdraw;
    private Method economyDeposit;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        setupEconomy();
        loadListings();
        getServer().getPluginManager().registerEvents(this, this);

        registerCommand("auctionhouse");
        registerCommand("ah");
        cleanupTask = getServer().getScheduler().runTaskTimer(this, this::removeExpiredListings, 20L * 60L, 20L * 60L);
    }

    @Override
    public void onDisable() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
        }
        saveListings();
    }

    private void registerCommand(String name) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(this::onCommand);
            command.setTabCompleter(this);
        }
    }

    private void loadSettings() {
        reloadConfig();
        minimumPrice = Math.max(0.01, getConfig().getDouble("auction.minimum-price", 1.0));
        durationHours = Math.max(1, getConfig().getInt("auction.duration-hours", 48));
        listingLimit = Math.max(1, getConfig().getInt("auction.maximum-listings-per-player", 10));
        guiTitle = getConfig().getString("gui.title", "&8Casa d'Aste");
    }

    private void setupEconomy() {
        economy = null;
        try {
            RegisteredServiceProvider<?> provider =
                    getServer().getServicesManager().getRegistration(Class.forName("net.milkbowl.vault.economy.Economy"));
            if (provider != null) {
                economy = provider.getProvider();
                Class<?> economyClass = economy.getClass();
                for (Method method : economyClass.getMethods()) {
                    if (method.getName().equals("getBalance")) economyBalance = method;
                    if (method.getName().equals("has")) economyHas = method;
                    if (method.getName().equals("withdrawPlayer")) economyWithdraw = method;
                    if (method.getName().equals("depositPlayer")) economyDeposit = method;
                }
            }
        } catch (ReflectiveOperationException exception) {
            economy = null;
        }
    }

    private boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(message("players-only"));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!player.hasPermission("auctionhouse.admin")) {
                player.sendMessage(message("no-permission"));
                return true;
            }
            loadSettings();
            setupEconomy();
            player.sendMessage(message("reload"));
            return true;
        }
        if (!player.hasPermission("auctionhouse.use")) {
            player.sendMessage(message("no-permission"));
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("sell")) {
            if (!player.hasPermission("auctionhouse.sell")) {
                player.sendMessage(message("no-permission"));
                return true;
            }
            createListing(player, args[1]);
            return true;
        }
        openAuctionHouse(player, 0);
        return true;
    }

    private void createListing(Player player, String priceText) {
        double price;
        try {
            price = Double.parseDouble(priceText.replace(',', '.'));
        } catch (NumberFormatException exception) {
            player.sendMessage(message("invalid-price"));
            return;
        }
        if (!Double.isFinite(price) || price < minimumPrice) {
            player.sendMessage(message("invalid-price"));
            return;
        }
        long count = listings.stream().filter(listing ->
                listing.sellerUuid().equals(player.getUniqueId())).count();
        if (count >= listingLimit) {
            player.sendMessage(message("listing-limit"));
            return;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir()) {
            player.sendMessage(message("no-item"));
            return;
        }

        ItemStack item = held.clone();
        held.setAmount(0);
        listings.add(new AuctionListing(
                UUID.randomUUID(),
                player.getUniqueId(),
                player.getName(),
                item,
                price,
                System.currentTimeMillis() + (durationHours * 60L * 60L * 1000L)
        ));
        saveListings();
        player.sendMessage(message("listing-created").replace("{price}", priceFormat.format(price)));
    }

    private void openAuctionHouse(Player player, int page) {
        removeExpiredListings();
        synchronized (listings) {
            int size = 54;
            Inventory gui = Bukkit.createInventory(new AuctionHouseHolder(page), size, color(guiTitle));
            int start = page * 45;
            int end = Math.min(start + 45, listings.size());
            for (int slot = 0; slot < end - start; slot++) {
                AuctionListing listing = listings.get(start + slot);
                ItemStack display = listing.item().clone();
                ItemMeta meta = display.getItemMeta();
                if (meta != null) {
                    List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                    lore.add("");
                    lore.add(ChatColor.GRAY + "Venditore: " + ChatColor.YELLOW + listing.sellerName());
                    lore.add(ChatColor.GRAY + "Prezzo: " + ChatColor.GREEN + priceFormat.format(listing.price()));
                    lore.add(ChatColor.GRAY + "Scadenza: " + ChatColor.AQUA +
                            formatRemaining(listing.expiresAt()));
                    lore.add("");
                    lore.add(ChatColor.YELLOW + "Click sinistro: acquista");
                    if (listing.sellerUuid().equals(player.getUniqueId())) {
                        lore.add(ChatColor.RED + "Click destro: annulla");
                    }
                    meta.setLore(lore);
                    meta.getPersistentDataContainer().set(listingKey, PersistentDataType.STRING,
                            listing.id().toString());
                    display.setItemMeta(meta);
                }
                gui.setItem(slot, display);
            }
            if (page > 0) {
                gui.setItem(48, navigationItem("§aPagina precedente"));
            }
            if (end < listings.size()) {
                gui.setItem(50, navigationItem("§aPagina successiva"));
            }
            guiPages.put(player.getUniqueId(), page);
            player.openInventory(gui);
        }
    }

    private ItemStack navigationItem(String name) {
        ItemStack item = new ItemStack(org.bukkit.Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getInventory().getHolder() instanceof AuctionHouseHolder holder)) return;
        event.setCancelled(true);
        if (event.getCurrentItem() == null) return;

        if (event.getSlot() == 48 && guiPages.getOrDefault(player.getUniqueId(), 0) > 0) {
            openAuctionHouse(player, guiPages.get(player.getUniqueId()) - 1);
            return;
        }
        if (event.getSlot() == 50) {
            openAuctionHouse(player, guiPages.getOrDefault(player.getUniqueId(), 0) + 1);
            return;
        }

        ItemMeta meta = event.getCurrentItem().getItemMeta();
        if (meta == null) return;
        String listingId = meta.getPersistentDataContainer().get(listingKey, PersistentDataType.STRING);
        if (listingId == null) return;

        AuctionListing listing = listings.stream()
                .filter(item -> item.id().toString().equals(listingId))
                .findFirst()
                .orElse(null);
        if (listing == null) {
            openAuctionHouse(player, guiPages.getOrDefault(player.getUniqueId(), 0));
            return;
        }

        if (event.isRightClick()) {
            if (listing.sellerUuid().equals(player.getUniqueId())) {
                cancelListing(player, listing);
            }
            return;
        }
        buyListing(player, listing);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof AuctionHouseHolder) {
            guiPages.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        java.io.File file = getExpiredFile(event.getPlayer().getUniqueId());
        if (!file.exists()) return;

        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        List<String> items = data.getStringList("items");
        if (items.isEmpty()) return;

        for (String encoded : items) {
            ItemStack item = decodeItem(encoded);
            if (item != null) {
                event.getPlayer().getInventory().addItem(item);
            }
        }
        if (!file.delete()) {
            getLogger().warning("Unable to delete expired items file: " + file.getName());
        }
    }

    private void buyListing(Player buyer, AuctionListing listing) {
        if (listing.sellerUuid().equals(buyer.getUniqueId())) {
            buyer.sendMessage(message("cannot-buy-own"));
            return;
        }
        if (economy == null) {
            buyer.sendMessage(message("economy-missing"));
            return;
        }
        if (!hasBalance(buyer, listing.price())) {
            buyer.sendMessage(message("cannot-afford"));
            return;
        }
        if (!hasSpace(buyer, listing.item())) {
            buyer.sendMessage(message("not-enough-space"));
            return;
        }

        boolean withdrawn = withdraw(buyer, listing.price());
        if (!withdrawn) {
            buyer.sendMessage(message("cannot-afford"));
            return;
        }
        Player seller = Bukkit.getPlayer(listing.sellerUuid());
        if (seller != null) {
            deposit(seller, listing.price());
            seller.sendMessage(message("sold").replace("{price}", priceFormat.format(listing.price())));
        } else {
            offlineDeposit(listing.sellerUuid(), listing.price());
        }
        buyer.getInventory().addItem(listing.item().clone());
        listings.remove(listing);
        saveListings();
        buyer.sendMessage(message("purchased").replace("{price}", priceFormat.format(listing.price())));
        openAuctionHouse(buyer, guiPages.getOrDefault(buyer.getUniqueId(), 0));
    }

    private void cancelListing(Player seller, AuctionListing listing) {
        if (!hasSpace(seller, listing.item())) {
            seller.sendMessage(message("not-enough-space"));
            return;
        }
        seller.getInventory().addItem(listing.item().clone());
        listings.remove(listing);
        saveListings();
        seller.sendMessage(message("cancelled"));
        openAuctionHouse(seller, guiPages.getOrDefault(seller.getUniqueId(), 0));
    }

    private boolean hasSpace(Player player, ItemStack item) {
        Inventory copy = Bukkit.createInventory(null, 36);
        copy.setContents(player.getInventory().getStorageContents());
        return copy.addItem(item.clone()).isEmpty();
    }

    private boolean hasBalance(Player player, double amount) {
        try {
            return (boolean) economyHas.invoke(economy, player, amount);
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }

    private boolean withdraw(Player player, double amount) {
        try {
            Object result = economyWithdraw.invoke(economy, player, amount);
            return result == null || (boolean) result.getClass().getMethod("transactionSuccess").invoke(result);
        } catch (ReflectiveOperationException | ClassCastException exception) {
            return false;
        }
    }

    private void deposit(Player player, double amount) {
        try {
            economyDeposit.invoke(economy, player, amount);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private void offlineDeposit(UUID uuid, double amount) {
        try {
            Object offlinePlayer = Bukkit.getOfflinePlayer(uuid);
            economyDeposit.invoke(economy, offlinePlayer, amount);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private void removeExpiredListings() {
        long now = System.currentTimeMillis();
        synchronized (listings) {
            List<AuctionListing> expired = listings.stream()
                    .filter(listing -> listing.expiresAt() <= now)
                    .toList();
            if (!expired.isEmpty()) {
                for (AuctionListing listing : expired) {
                    Player seller = Bukkit.getPlayer(listing.sellerUuid());
                    if (seller != null) {
                        seller.getInventory().addItem(listing.item().clone());
                    } else {
                        saveExpiredItem(listing);
                    }
                    listings.remove(listing);
                }
                saveListings();
            }
        }
    }

    private void saveExpiredItem(AuctionListing listing) {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(getExpiredFile(listing.sellerUuid()));
        List<String> items = data.getStringList("items");
        items.add(encodeItem(listing.item()));
        data.set("items", items);
        try {
            data.save(getExpiredFile(listing.sellerUuid()));
        } catch (IOException exception) {
            getLogger().warning("Unable to save expired item: " + exception.getMessage());
        }
    }

    private java.io.File getExpiredFile(UUID uuid) {
        java.io.File directory = new java.io.File(getDataFolder(), "expired");
        if (!directory.exists()) directory.mkdirs();
        return new java.io.File(directory, uuid + ".yml");
    }

    private String formatRemaining(long expiresAt) {
        long remaining = Math.max(0L, expiresAt - System.currentTimeMillis());
        long hours = remaining / (60L * 60L * 1000L);
        if (hours >= 24) return (hours / 24) + "d";
        if (hours > 0) return hours + "h";
        return (remaining / (60L * 1000L)) + "m";
    }

    private void saveListings() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(new java.io.File(getDataFolder(), "auctions.yml"));
        data.set("auctions", null);
        List<Map<String, Object>> serialized = new ArrayList<>();
        synchronized (listings) {
            for (AuctionListing listing : listings) {
                serialized.add(Map.of(
                        "id", listing.id().toString(),
                        "seller", listing.sellerUuid().toString(),
                        "seller-name", listing.sellerName(),
                        "price", listing.price(),
                        "expires", listing.expiresAt(),
                        "item", encodeItem(listing.item())
                ));
            }
        }
        data.set("auctions", serialized);
        try {
            data.save(new java.io.File(getDataFolder(), "auctions.yml"));
        } catch (IOException exception) {
            getLogger().warning("Unable to save auctions: " + exception.getMessage());
        }
    }

    private void loadListings() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(new java.io.File(getDataFolder(), "auctions.yml"));
        List<Map<?, ?>> serialized = data.getMapList("auctions");
        for (Map<?, ?> map : serialized) {
            try {
                UUID id = UUID.fromString(map.get("id").toString());
                UUID seller = UUID.fromString(map.get("seller").toString());
                String name = map.get("seller-name").toString();
                double price = ((Number) map.get("price")).doubleValue();
                long expires = ((Number) map.get("expires")).longValue();
                ItemStack item = decodeItem(map.get("item").toString());
                if (item != null) listings.add(new AuctionListing(id, seller, name, item, price, expires));
            } catch (RuntimeException exception) {
                getLogger().warning("Unable to load an auction listing: " + exception.getMessage());
            }
        }
    }

    private String encodeItem(ItemStack item) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             BukkitObjectOutputStream output = new BukkitObjectOutputStream(bytes)) {
            output.writeObject(item);
            output.flush();
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (IOException exception) {
            getLogger().warning("Unable to serialize auction item: " + exception.getMessage());
            return "";
        }
    }

    private ItemStack decodeItem(String encoded) {
        if (encoded == null || encoded.isBlank()) return null;
        try (BukkitObjectInputStream input =
                     new BukkitObjectInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))) {
            return (ItemStack) input.readObject();
        } catch (IOException | ClassNotFoundException | IllegalArgumentException exception) {
            getLogger().warning("Unable to deserialize auction item: " + exception.getMessage());
            return null;
        }
    }

    private String message(String key) {
        return color(getConfig().getString("messages." + key, ""));
    }

    private String color(String value) {
        return ChatColor.translateAlternateColorCodes('&', value);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return Collections.emptyList();
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>();
        if ("sell".startsWith(prefix)) options.add("sell");
        if (sender.hasPermission("auctionhouse.admin") && "reload".startsWith(prefix)) options.add("reload");
        return options;
    }

    public record AuctionHouseHolder(int page) implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
