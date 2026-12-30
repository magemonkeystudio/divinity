package studio.magemonkey.divinity.manager;

import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import studio.magemonkey.codex.manager.IListener;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.api.event.DivinityDamageEvent;
import studio.magemonkey.divinity.api.event.EntityDivinityItemPickupEvent;
import studio.magemonkey.divinity.api.event.EntityEquipmentChangeEvent;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.modules.api.QModuleDrop;
import studio.magemonkey.divinity.stats.EntityStats;
import studio.magemonkey.divinity.stats.EntityStatsTask;
import studio.magemonkey.divinity.stats.ProjectileStats;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.AttributeBindings;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassRequirement;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class EntityManager extends IListener<Divinity> {

    private static final String                     PACKET_DUPLICATOR_FIXER = "PACKET_DUPLICATOR_FIXER";
    private static final Map<UUID, EntityEquipment> previousEquipment       = new HashMap<>();
    private              EntityStatsTask            entityStatsTask;

    public EntityManager(@NotNull Divinity plugin) {
        super(plugin);
    }

    public static boolean isPacketDuplicatorFixed(@NotNull Entity entity) {
        if (entity.hasMetadata(PACKET_DUPLICATOR_FIXER)) {
            entity.removeMetadata(PACKET_DUPLICATOR_FIXER, Divinity.getInstance());
            return true;
        }
        return false;
    }

    public static boolean isEquipmentNew(LivingEntity entity) {
        EntityEquipment previous = previousEquipment.get(entity.getUniqueId());
        if (previous == null) return true;
        EntityEquipment current = entity.getEquipment();
        if (current == null) return false;

        ItemStack[] previousContents = previous.getArmorContents();
        ItemStack[] armorContents    = current.getArmorContents();
        for (int i = 0; i < previousContents.length; i++) {
            if (previousContents[i] == null && armorContents[i] == null) continue;
            if (previousContents[i] == null || armorContents[i] == null) return true;
            if (!previousContents[i].isSimilar(armorContents[i])) return true;
        }

        ItemStack previousHand = previous.getItemInMainHand();
        ItemStack hand         = current.getItemInMainHand();
        boolean   handMatch    = previousHand.isSimilar(hand);

        ItemStack previousOffhand = previous.getItemInOffHand();
        ItemStack offhand         = current.getItemInOffHand();
        boolean   offhandMatch    = previousOffhand.isSimilar(offhand);

        return !handMatch || !offhandMatch;
    }

    public void setup() {
        this.entityStatsTask = new EntityStatsTask(plugin);
        this.entityStatsTask.start();

        this.registerListeners();
    }

    public void shutdown() {
        this.unregisterListeners();
        if (this.entityStatsTask != null) {
            this.entityStatsTask.stop();
            this.entityStatsTask = null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStatsDeath(EntityDeathEvent e) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        LivingEntity entity = e.getEntity();
        previousEquipment.remove(e.getEntity().getUniqueId());
        EntityStats.get(entity).handleDeath();
    }

    // Clear stats on player exit
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onStatsQuit(PlayerQuitEvent e) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        EntityStats.purge(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onStatsJoin(PlayerJoinEvent e) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        EntityStats.get(e.getPlayer());
        this.pushToUpdate(e.getPlayer(), 1D);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        previousEquipment.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onStatsRegen(EntityRegainHealthEvent e) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        Entity e1 = e.getEntity();
        if (!(e1 instanceof LivingEntity)) return;

        LivingEntity entity = (LivingEntity) e1;
        double       regen  = 1D + EntityStats.get(entity).getItemStat(TypedStat.Type.HEALTH_REGEN, false) / 100D;
        e.setAmount(e.getAmount() * regen);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        if (!ProjectileStats.isPickable(e.getItem())) {
            e.setCancelled(true);
        }

        ItemStack      item       = e.getItem().getItemStack();
        QModuleDrop<?> moduleDrop = ItemStats.getModule(item);
        if (moduleDrop == null) return;

        EntityDivinityItemPickupEvent ev = new EntityDivinityItemPickupEvent(item, e.getEntity(), moduleDrop);
        plugin.getPluginManager().callEvent(ev);
        e.setCancelled(ev.isCancelled());
    }

    private final void pushToUpdate(@NotNull LivingEntity entity, double time) {
        this.pushToUpdate(entity, time, true);
    }

    /**
     * @param changed whether something is known to have changed, as it has when equipment or the held item
     *                did. After a hit nothing is known: the entity's stats are read again and its snapshot is
     *                kept unless the equipment turns out to be different.
     */
    private final void pushToUpdate(@NotNull LivingEntity entity, double time, boolean changed) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        EntityEquipment equip = new EntityEquipmentSnapshot(entity);
        previousEquipment.put(entity.getUniqueId(), equip);
        Runnable refresh = () -> {
            EntityStats stats = EntityStats.get(entity);
            if (changed) {
                if (entity instanceof Player) refreshBoundEquipment((Player) entity);
                stats.updateAll();
            } else {
                stats.refreshAfterHit();
            }
        };
        if (time <= 0D) {
            plugin.getServer().getScheduler().runTask(plugin, refresh);
            return;
        }
        new BukkitRunnable() {
            @Override
            public void run() {
                refresh.run();
            }
        }.runTask(Divinity.getInstance());
    }

    /** Refresh equipment that has the new requirement, without changing ordinary items. */
    public static void refreshBoundEquipment(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot : new int[]{inventory.getHeldItemSlot(), 36, 37, 38, 39, 40}) {
            ItemStack item = inventory.getItem(slot);
            if (!ClassRequirement.isExtended(item) && !AttributeBindings.needsRefresh(item)) continue;
            ItemStack updated = item.clone();
            ItemStats.updateVanillaAttributes(updated, player);
            if (!updated.equals(item)) inventory.setItem(slot, updated);
        }
    }

    private void updateVanillaItemAttributes(@NotNull LivingEntity entity) {
        if (EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;

        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return;

        Player player = entity instanceof Player ? (Player) entity : null;

        for (ItemStack item : equipment.getArmorContents()) {
            if (item != null && item.getType() != Material.AIR) ItemStats.updateVanillaAttributes(item, player);
        }

        ItemStack main = equipment.getItemInMainHand();
        if (main.getType() != Material.AIR) ItemStats.updateVanillaAttributes(main, player);

        ItemStack off = equipment.getItemInOffHand();
        if (off.getType() != Material.AIR) ItemStats.updateVanillaAttributes(off, player);
    }

    private final void addDuplicatorFixer(@NotNull Entity entity) {
        if(EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        entity.setMetadata(PACKET_DUPLICATOR_FIXER, new FixedMetadataValue(plugin, "fixed"));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStatsSprintPacketDuplicator(PlayerToggleSprintEvent e) {
        this.addDuplicatorFixer(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onStatsDamagePacketDuplicator(DivinityDamageEvent.Exit e) {
        LivingEntity victim = e.getVictim();
        this.addDuplicatorFixer(victim);
        this.pushToUpdate(victim, 1.5D, false);

        LivingEntity damager = e.getDamager();
        if (damager != null) {
            this.addDuplicatorFixer(damager);
            this.pushToUpdate(damager, 1.5D, false);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStatsRegenPacketDuplicator(EntityRegainHealthEvent e) {
        this.addDuplicatorFixer(e.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStatsUpdateMobSpawn(CreatureSpawnEvent e) {
        this.pushToUpdate(e.getEntity(), 1D);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStatsUpdatePlayerRespawn(PlayerRespawnEvent e) {
        this.pushToUpdate(e.getPlayer(), 1D);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStatsUpdatePlayerHeld(PlayerItemHeldEvent e) {
        this.addDuplicatorFixer(e.getPlayer());
        this.pushToUpdate(e.getPlayer(), 0D);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onEntityUpdateEquipmentChange(EntityEquipmentChangeEvent e) {
        this.updateVanillaItemAttributes(e.getEntity());
        this.pushToUpdate(e.getEntity(), 0.5D);
    }
}
