package nl.neblo09.halfhp;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class HalfHPPlugin extends JavaPlugin implements Listener {
    private final Set<UUID> protectedPlayers = new HashSet<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cAlleen een speler kan dit gebruiken.");
            return true;
        }
        if (protectedPlayers.remove(player.getUniqueId())) {
            player.sendMessage("§cJe bent niet langer beschermd!");
        } else {
            protectedPlayers.add(player.getUniqueId());
            player.sendMessage("§aJe kunt niet onder een half hart komen!");
        }
        return true;
    }

    /** Je wordt wel geraakt, maar je leven stopt op 1 (= een half hartje). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !protectedPlayers.contains(player.getUniqueId())) return;
        // getFinalDamage = wat overblijft nadat de gouden hartjes hun deel hebben opgevangen
        if (event.getFinalDamage() > 0 && player.getHealth() - event.getFinalDamage() < 1.0) {
            event.setDamage(0);
            player.setAbsorptionAmount(0); // de klap was groter dan je gouden hartjes, dus die zijn op
            player.setHealth(Math.min(player.getHealth(), 1.0));
        }
    }

    /** Vangnet: mocht iets je toch doden zonder gewone schade. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (!protectedPlayers.contains(event.getEntity().getUniqueId())) return;
        event.setReviveHealth(1.0);
        event.setCancelled(true);
    }
}
