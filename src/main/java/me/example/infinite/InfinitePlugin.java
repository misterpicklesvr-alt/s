package me.example.infinite;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;

public final class InfinitePlugin extends JavaPlugin implements Listener {

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
    }

    private Registry<PotionEffectType> effects() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this.");
            return true;
        }
        if (args.length < 1 || args.length > 2) return false;

        if (args[0].equalsIgnoreCase("clear")) {
            clear(player, true);
            player.sendMessage("Infinite effects cleared.");
            return true;
        }

        NamespacedKey id = NamespacedKey.fromString(args[0].toLowerCase());
        PotionEffectType type = id == null ? null : effects().get(id);
        if (type == null || type.isInstant()) {
            player.sendMessage("Unknown or instant effect.");
            return true;
        }

        int level = 1;
        if (args.length == 2) {
            try {
                level = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (level < 1 || level > 255) {
            player.sendMessage("Level must be 1 to 255.");
            return true;
        }

        NamespacedKey saved = new NamespacedKey(this, type.getKey().getKey());
        player.getPersistentDataContainer().set(saved, PersistentDataType.INTEGER, level - 1);
        player.removePotionEffect(type);
        apply(player, type, level - 1);
        player.sendMessage("You now have " + type.getKey().getKey() + " " + level + " until you die.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) return List.of();
        List<String> names = new ArrayList<>();
        effects().forEach(type -> names.add(type.getKey().getKey()));
        names.add("clear");
        names.removeIf(name -> !name.startsWith(args[0].toLowerCase()));
        return names;
    }

    private void apply(Player player, PotionEffectType type, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, PotionEffect.INFINITE_DURATION, amplifier));
    }

    private void restore(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        for (NamespacedKey key : data.getKeys()) {
            if (!key.getNamespace().equals("infinite")) continue;
            PotionEffectType type = effects().get(NamespacedKey.minecraft(key.getKey()));
            Integer amplifier = data.get(key, PersistentDataType.INTEGER);
            if (type != null && amplifier != null) apply(player, type, amplifier);
        }
    }

    private void clear(Player player, boolean removeEffects) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        for (NamespacedKey key : List.copyOf(data.getKeys())) {
            if (!key.getNamespace().equals("infinite")) continue;
            data.remove(key);
            PotionEffectType type = effects().get(NamespacedKey.minecraft(key.getKey()));
            if (removeEffects && type != null) player.removePotionEffect(type);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEffectRemoved(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() == EntityPotionEffectEvent.Cause.DEATH) return;
        if (event.getAction() != EntityPotionEffectEvent.Action.REMOVED
                && event.getAction() != EntityPotionEffectEvent.Action.CLEARED) return;

        // Wait a tick so the totem or milk finishes first
        getServer().getScheduler().runTask(this, () -> {
            if (player.isOnline() && !player.isDead()) restore(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        clear(event.getPlayer(), false);
    }
}
