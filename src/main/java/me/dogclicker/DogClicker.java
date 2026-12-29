package me.dogclicker;

import io.papermc.paper.entity.LookAnchor;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public final class DogClicker extends JavaPlugin implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("dogclicker-pack".getBytes());

    private final Map<UUID, UUID> victims = new HashMap<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private NamespacedKey key;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        key = new NamespacedKey(this, "clicker");
        getServer().getPluginManager().registerEvents(this, this);
    }

    private ItemStack clicker() {
        ItemStack item = new ItemStack(Material.IRON_NUGGET);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.WHITE + "Dog Clicker");
        meta.setLore(List.of(
                ChatColor.GRAY + "Shift + right-click a player to pick them",
                ChatColor.GRAY + "Right-click to make them look at you"));
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isClicker(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** Stops one physical click from firing twice. */
    private boolean tooSoon(Player p) {
        long now = System.currentTimeMillis();
        if (now - lastUse.getOrDefault(p.getUniqueId(), 0L) < 180) return true;
        lastUse.put(p.getUniqueId(), now);
        return false;
    }

    @EventHandler
    public void onClickEntity(PlayerInteractEntityEvent e) {
        Player owner = e.getPlayer();
        if (!isClicker(owner.getInventory().getItem(e.getHand()))) return;
        e.setCancelled(true);
        if (tooSoon(owner)) return;

        if (owner.isSneaking() && e.getRightClicked() instanceof Player victim) {
            victims.put(owner.getUniqueId(), victim.getUniqueId());
            owner.sendActionBar(net.kyori.adventure.text.Component.text("Victim set: " + victim.getName()));
        } else {
            click(owner);
        }
    }

    @EventHandler
    public void onClickAirOrBlock(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() == null || !isClicker(e.getItem())) return;
        e.setCancelled(true);
        if (!tooSoon(e.getPlayer())) click(e.getPlayer());
    }

    private void click(Player owner) {
        UUID id = victims.get(owner.getUniqueId());
        Player victim = id == null ? null : Bukkit.getPlayer(id);
        if (victim == null || !victim.getWorld().equals(owner.getWorld())) {
            owner.sendActionBar(net.kyori.adventure.text.Component.text(id == null
                    ? "Shift + right-click a player first" : "Your victim isn't in this world"));
            return;
        }
        // Same as: /rotate <victim> facing entity <owner> eyes
        victim.lookAt(owner, LookAnchor.EYES, LookAnchor.EYES);
        play(owner);
        if (!victim.equals(owner)) play(victim);
    }

    private void play(Player p) {
        p.playSound(p.getLocation(), "dogclicker:click", SoundCategory.PLAYERS, 1f, 1f);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        String url = getConfig().getString("pack-url", "");
        if (url.isEmpty()) return;
        String sha = getConfig().getString("pack-sha1", "");
        byte[] hash = sha.length() == 40 ? HexFormat.of().parseHex(sha) : null;
        e.getPlayer().addResourcePack(PACK_ID, url, hash, "Needed for the dog clicker sound", false);
    }

    // Keeps the clicker from being crafted into an ingot
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack item : e.getInventory().getMatrix()) {
            if (isClicker(item)) e.getInventory().setResult(null);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(ChatColor.RED + "Only operators can use this.");
            return true;
        }
        if (args.length != 2 || !args[0].equalsIgnoreCase("give")) return false;
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "That player isn't online.");
            return true;
        }
        target.getInventory().addItem(clicker()).values()
                .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
        sender.sendMessage(ChatColor.GREEN + "Gave a dog clicker to " + target.getName());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.isOp()) return List.of();
        if (args.length == 1) return List.of("give");
        return null; // player names
    }
}
