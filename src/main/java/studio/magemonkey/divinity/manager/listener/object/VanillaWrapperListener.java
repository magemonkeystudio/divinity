package studio.magemonkey.divinity.manager.listener.object;

import org.bukkit.Material;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import studio.magemonkey.codex.compat.VersionManager;
import studio.magemonkey.codex.core.Version;
import studio.magemonkey.codex.hooks.Hooks;
import studio.magemonkey.codex.manager.IListener;
import studio.magemonkey.codex.registry.AttributeRegistry;
import studio.magemonkey.codex.registry.BuffRegistry;
import studio.magemonkey.codex.util.ItemUT;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.api.event.DivinityDamageEvent;
import studio.magemonkey.divinity.api.event.DivinityHitEvent;
import studio.magemonkey.divinity.api.event.DivinityProjectileLaunchEvent;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.hooks.EHook;
import studio.magemonkey.divinity.hooks.external.FabledHook;
import studio.magemonkey.codex.api.damage.DamageContexts;
import studio.magemonkey.codex.api.damage.DamageRequest;
import studio.magemonkey.codex.api.damage.DamageSources;
import studio.magemonkey.codex.api.damage.WeaponStatsMode;
import studio.magemonkey.codex.api.items.PrefixHelper;
import studio.magemonkey.divinity.manager.damage.DamageMeta;
import studio.magemonkey.divinity.manager.damage.TypedDeals;
import studio.magemonkey.divinity.manager.damage.VanillaDamageBridge;
import studio.magemonkey.divinity.modules.list.arrows.ArrowManager;
import studio.magemonkey.divinity.modules.list.arrows.ArrowManager.QArrow;
import studio.magemonkey.divinity.modules.list.itemgenerator.ItemGeneratorManager;
import studio.magemonkey.divinity.stats.EntityStats;
import studio.magemonkey.divinity.stats.ProjectileStats;
import studio.magemonkey.divinity.stats.StatSnapshot;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.attributes.AmmoAttribute;
import studio.magemonkey.divinity.stats.items.attributes.DamageAttribute;
import studio.magemonkey.divinity.stats.items.attributes.DefenseAttribute;
import studio.magemonkey.divinity.stats.items.attributes.api.SimpleStat;
import studio.magemonkey.divinity.utils.ItemUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@SuppressWarnings("deprecation")
public class VanillaWrapperListener extends IListener<Divinity> {

    private static final String META_PROJECTILE_EVENT_FIXER = "QRPG_EVENT_FIX";

    public VanillaWrapperListener(@NotNull Divinity plugin) {
        super(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVanillaShootBow(EntityShootBowEvent e) {
        ItemStack bow = e.getBow();

        LivingEntity shooter = e.getEntity();
        Projectile   pj      = (Projectile) e.getProjectile();
        Vector       orig    = pj.getVelocity();
        double       power   = e.getForce();

        if (Version.CURRENT.isAtLeast(Version.V1_20_R4) && Version.CURRENT.isLower(Version.V1_21_R4)) {
            power /= 3;
        }

        // Quick fix for "high" skeleton damage
        if (shooter instanceof Skeleton) {
            power = 0.35D;
        }

        if (bow != null) {
            AmmoAttribute ammo = ItemStats.getAmmo(bow);
            if (ammo != null && ammo.getType() != AmmoAttribute.Type.ARROW) {
                boolean bounce = pj.doesBounce(), glow = pj.isGlowing(), gravity = pj.hasGravity();
                pj = ammo.getProjectile(shooter);
                pj.setVelocity(orig);
                pj.setBounce(bounce);
                pj.setGlowing(glow);
                pj.setGravity(gravity);
                e.setProjectile(pj);
            }
        }
        // Prevent duplicated event call
        pj.setMetadata(META_PROJECTILE_EVENT_FIXER, new FixedMetadataValue(plugin, "true"));

        DivinityProjectileLaunchEvent eve =
                new DivinityProjectileLaunchEvent(pj, pj.getLocation(), shooter, bow, power, true);
        plugin.getPluginManager().callEvent(eve);
        if (eve.isCancelled()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVanillaProjectLaunch(ProjectileLaunchEvent e) {
        Entity e1 = e.getEntity();
        if (e1.hasMetadata(META_PROJECTILE_EVENT_FIXER)) {
            e1.removeMetadata(META_PROJECTILE_EVENT_FIXER, plugin);
            return;
        }

        LivingEntity shooter;
        ItemStack    bow   = null;
        double       power = 1D;

        if (!(e1 instanceof Projectile)) return;

        Projectile       pp = (Projectile) e1;
        ProjectileSource ps = pp.getShooter();
        if (!(ps instanceof LivingEntity)) return;

        shooter = (LivingEntity) ps;

        String          pjType = pp.getType().name();
        EntityEquipment eq     = shooter.getEquipment();
        if (eq != null) {
            // Fix main hand damage when launched from off-hand
            ItemStack off = eq.getItemInOffHand();
            if (ItemUT.isAir(off) || !off.getType().name().equalsIgnoreCase(pjType)) {
                bow = eq.getItemInMainHand();
            }
        }

        DivinityProjectileLaunchEvent eve =
                new DivinityProjectileLaunchEvent(e1, e1.getLocation(), shooter, bow, power, false);
        plugin.getPluginManager().callEvent(eve);
        if (eve.isCancelled()) {
            e.setCancelled(true);
        }
    }

    /**
     * Records what the shooter's stats are at the moment a projectile leaves, so the hit is worked out from
     * those and not from whatever the shooter wears when it lands. This runs last of all the launch handlers,
     * so the weapon, the power and the custom arrow have been put on the projectile by then.
     * <p>
     * A projectile that is not launched through {@link DivinityProjectileLaunchEvent} gets no snapshot and
     * is worked out at impact, as it always was.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunchSnapshot(DivinityProjectileLaunchEvent e) {
        if (EngineCfg.VANILLA_ONLY_DAMAGE_HANDLING) return;
        if (!(e.getProjectile() instanceof Projectile)) return;

        Projectile pj = (Projectile) e.getProjectile();
        // A pearl, a snowball or a fishing hook is not fired for its damage: leave it to be read as it always was
        if (!ProjectileStats.canDealDamage(pj)) return;

        QArrow       arrow = null;
        int          level = 0;
        ArrowManager arr   = plugin.getModuleCache().getArrowManager();
        if (arr != null) {
            arrow = arr.getArrow(pj);
            level = arr.getArrowLevel(pj);
        }

        StatSnapshot snapshot = EntityStats.get(e.getShooter())
                .snapshotForLaunch(ProjectileStats.getSrcWeapon(pj), arrow, level);
        if (snapshot != null) {
            ProjectileStats.setSnapshot(pj, snapshot);
        }
    }

    /**
     * Applies a request's scale and bonus to the damage of the attacker's weapon. A type that ends at 0 or
     * below is dropped, as a weapon damage type of 0 always is.
     */
    private static void adjustWeaponDamage(Map<DamageAttribute, Double> damages, DamageRequest request) {
        damages.replaceAll((dmgAtt, value) -> request.adjustWeaponDamage(dmgAtt.getId(), value));
        damages.values().removeIf(value -> !(value > 0D));
    }

    /**
     * Makes the damage of the hit exactly what the request names. An amount whose type is not one of
     * Divinity's damage types (a plain classification such as Fabled's {@code default}) is dealt as
     * {@code unnamedType}, or left out if that is null.
     */
    private void replaceDamage(Map<DamageAttribute, Double> damages,
                               Map<DefenseAttribute, Double> defenses,
                               Map<String, Double> amounts,
                               @Nullable DamageAttribute unnamedType) {
        damages.clear();
        amounts.forEach((type, amount) -> {
            DamageAttribute dmgAtt = toDamageType(type);
            if (dmgAtt == null) dmgAtt = unnamedType;
            if (dmgAtt == null) return;
            damages.merge(dmgAtt, amount, Double::sum);

            DefenseAttribute defAtt = dmgAtt.getAttachedDefense();
            if (defAtt != null) defenses.putIfAbsent(defAtt, 0D);
        });
    }

    /**
     * @param type a damage type as a dealer named it, with or without Divinity's namespace
     * @return Divinity's damage type of that id, or null if it is not one
     */
    @Nullable
    private DamageAttribute toDamageType(@NotNull String type) {
        return ItemStats.getDamageById(PrefixHelper.stripPrefix(plugin.getName().toUpperCase(Locale.US), type));
    }

    /**
     * @return whether any damage type the config defines lists vanilla damage types it is attached to
     */
    private static boolean attachesVanillaTypes() {
        return ItemStats.getDamages().stream().anyMatch(dmg -> !dmg.getAttachedDamageTypes().isEmpty());
    }

    /**
     * The damage type a hit with no typed damage is dealt as: the one its vanilla damage type is attached to,
     * where the server has vanilla damage types (1.20.4 and newer) and the config attaches them, then the one
     * its cause is attached to, then the default.
     *
     * @param vanillaType the hit's vanilla damage type, already read if {@link #attachesVanillaTypes()}
     */
    @NotNull
    private static DamageAttribute damageTypeOf(@NotNull DamageCause cause, @Nullable String vanillaType) {
        DamageAttribute dmgAtt = null;
        if (vanillaType != null && attachesVanillaTypes()) dmgAtt = ItemStats.getDamageByVanillaType(vanillaType);
        if (dmgAtt == null) dmgAtt = ItemStats.getDamageByCause(cause);
        if (dmgAtt == null) dmgAtt = ItemStats.getDamageByDefault();
        return dmgAtt;
    }

    /**
     * Cancels a vanilla sweep attack when {@code disable-vanilla-sweep-attack} is on, before any other plugin's
     * listener that skips cancelled events sees it. Codex's {@code FinalDamageFallback} is one: if the sweep reached
     * it uncancelled, it would fire {@code FinalDamageEvent} for a hit that never lands, and consumers such as
     * Fabled's triggers would act on it.
     * <p>
     * It skips the same hits {@link #onVanillaDamage} leaves before reaching its own sweep check (vanilla-only
     * handling, Fabled's throwaway events, a target that is not living, a {@code RAW} request), so the set of
     * cancelled sweeps is unchanged. It claims the request and the typed deal as {@code onVanillaDamage} would, so
     * a cancelled sweep cannot leave them for the next hit on the target. {@code onVanillaDamage} keeps its own
     * sweep check for a sweep another plugin uncancels.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onVanillaSweep(EntityDamageEvent e) {
        if (!isDisabledSweep(e)) return;
        if (EngineCfg.VANILLA_ONLY_DAMAGE_HANDLING) return;

        EntityDamageByEntityEvent ede = (EntityDamageByEntityEvent) e;
        if (plugin.getPluginManager().isPluginEnabled("Fabled")) {
            FabledHook fabledHook = (FabledHook) this.plugin.getHook(EHook.SKILL_API);
            if (Objects.requireNonNull(fabledHook).isFakeDamage(ede)) return;
        }
        if (!(e.getEntity() instanceof LivingEntity)) return;

        DamageRequest request = DamageContexts.peek(e);
        if (request != null && request.getWeaponStats() == WeaponStatsMode.RAW) return;

        DamageContexts.claim(e);
        TypedDeals.claim(e);
        e.setCancelled(true);
    }

    /** A vanilla sweep attack by a living entity while {@code disable-vanilla-sweep-attack} is on. */
    private static boolean isDisabledSweep(EntityDamageEvent e) {
        return EngineCfg.COMBAT_DISABLE_VANILLA_SWEEP
                && e.getCause() == DamageCause.ENTITY_SWEEP_ATTACK
                && e instanceof EntityDamageByEntityEvent
                && ((EntityDamageByEntityEvent) e).getDamager() instanceof LivingEntity;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVanillaDamage(EntityDamageEvent e) {
        if (EngineCfg.VANILLA_ONLY_DAMAGE_HANDLING) return;

        boolean isEde = e instanceof EntityDamageByEntityEvent;
        if (isEde && plugin.getPluginManager().isPluginEnabled("Fabled")) {
            EntityDamageByEntityEvent ede        = (EntityDamageByEntityEvent) e;
            FabledHook                fabledHook = (FabledHook) this.plugin.getHook(EHook.SKILL_API);
            if (Objects.requireNonNull(fabledHook).isFakeDamage(ede)) return;
        }
//        long l1 = System.currentTimeMillis();

        Entity eVictim = e.getEntity();
        if (!(eVictim instanceof LivingEntity)) return;

        // How the dealer described this hit, if it did. Fabled's throwaway events never get this far, so
        // they cannot take a request away from the real hit.
        DamageRequest request = DamageContexts.claim(e);
        // A DIVINITY_<type> hit dealt through DamageRegistry inside the dealer's own request: the request says
        // how to treat the weapon, the deal says what the damage is. Claimed before any early return, so a
        // nested hit on the same target cannot pick it up.
        TypedDeals.Deal typed = TypedDeals.claim(e);
        if (request != null && request.getWeaponStats() == WeaponStatsMode.RAW) return;

        // Disable vanilla armor effect.
        VanillaDamageBridge vanilla = new VanillaDamageBridge(e);
        vanilla.disableVanillaArmor();

        double damageStart = e.getDamage();

        ItemStack    weapon     = null;
        Projectile   projectile = null;
        StatSnapshot launched   = null;

        LivingEntity damager = null;
        LivingEntity victim  = (LivingEntity) eVictim;
        DamageCause  cause   = e.getCause();

        EntityStats statsDamager = null;
        EntityStats statsVictim  = EntityStats.get(victim);

        DamageMeta meta = new DamageMeta(victim, damager, weapon, cause);
        meta.setRequest(request);
        statsVictim.setLastDamageMeta(meta);

        boolean isFullDamage = false;
        boolean thornsHit    = false;

        // The vanilla damage type, read at most once per event. It is read for the Thorns check on a hit with
        // no request, and reused by the attached-damage-types fallback below.
        String  vanillaType      = null;
        boolean vanillaTypeKnown = false;

        FabledHook skillApi = (FabledHook) Divinity.getInstance().getHook(EHook.SKILL_API);
        // Here only check for damager
        // to be sure to use his stats or not.
        labelFullDamage:
        if (isEde) {
            EntityDamageByEntityEvent ede = (EntityDamageByEntityEvent) e;

            // Check if damager can fight victim
            Entity edeDamager = ede.getDamager();
            if (!Hooks.canFights(edeDamager, victim)) {
                ede.setCancelled(true);
                return;
            }

            // Vanilla Thorns reports its wearer as the damager, but it is not a swing: it takes the path
            // environmental damage takes, with no weapon damage, crit or on-hit effects from the wearer. A hit
            // that has a request is left to its origin, as every request-carrying hit is.
            if (request == null) {
                // The cause decides on every version, so the damage type is only read where it is still needed
                if (cause != DamageCause.THORNS) {
                    vanillaType = DamageSources.get().getDamageType(e);
                    vanillaTypeKnown = true;
                }
                if (isThornsHit(cause, vanillaType)) {
                    thornsHit = true;
                    break labelFullDamage;
                }
            }

            if (edeDamager instanceof LivingEntity) {
                // onVanillaSweep cancels these at LOWEST; this only catches one another plugin uncancelled
                if (cause == DamageCause.ENTITY_SWEEP_ATTACK && EngineCfg.COMBAT_DISABLE_VANILLA_SWEEP) {
                    ede.setCancelled(true);
                    return;
                }

                damager = (LivingEntity) edeDamager;

                meta.setDamager(damager);
                statsDamager = EntityStats.get(damager);
                statsDamager.setLastDamageMeta(meta);
                weapon = statsDamager.getItemInMainHand();

                if (ItemUtils.isBow(weapon) && !EngineCfg.COMBAT_BOWS_DO_FULL_MELEE_DAMAGE) {
                    break labelFullDamage;
                }
            } else if (edeDamager instanceof Projectile) {
                projectile = (Projectile) edeDamager;
                ProjectileSource shooter = projectile.getShooter();

                if (!(shooter instanceof LivingEntity)) {
                    break labelFullDamage;
                }

                // Fix extra damage from ender pearls
                if (projectile instanceof EnderPearl && shooter.equals(victim)) {
                    break labelFullDamage;
                }

                damager = (LivingEntity) shooter;
                meta.setDamager(damager);
                statsDamager = EntityStats.get(damager);
                statsDamager.setLastDamageMeta(meta);
                weapon = ProjectileStats.getSrcWeapon(projectile);
                launched = ProjectileStats.getSnapshot(projectile);
                // A projectile that has changed hands since it was launched is not the shooter's snapshot's
                if (launched != null && !launched.isShooter(damager.getUniqueId())) {
                    launched = null;
                }

                // Applying custom arrow object to damage meta,
                // if it's present, to use additional stats from it.
                ArrowManager arr = plugin.getModuleCache().getArrowManager();
                if (arr != null) {
                    QArrow arrow = arr.getArrow(projectile);
                    int    level = arr.getArrowLevel(projectile);
                    meta.setArrow(arrow, level);
                    if (arrow != null) {
                        statsDamager.setArrowBonus(arrow, level);
                        statsVictim.setArrowBonus(arrow, level);
                    }
                }

                // Applying attack power multiplier depends on
                // projectile launch power for proper damage values.
                double power = ProjectileStats.getPower(projectile);
                statsDamager.setAttackPower(power);


            }
            // If label not broken, then we have to use all damager damage attributes
            isFullDamage = statsDamager != null;
        }
        meta.setWeapon(weapon);

        boolean skillShouldIgnore = skillApi != null && damager != null && skillApi.ignoreDivinity(damager);
        if (request != null && request.getWeaponStats() == WeaponStatsMode.IGNORE && damager != null) {
            skillShouldIgnore = true;
        }
        describe(meta, request, typed, projectile, damager, thornsHit, skillShouldIgnore);

        // +----------------------------------------------------+
        // | Get all DamageAttribute values of the damager.     |
        // | For projectiles we're use the meta with saved data.|
        // | For melee damage we're use damager's stats for full|
        // | damage, or a default attribute with event damage.  |
        // +----------------------------------------------------+
        final Map<DamageAttribute, Double>  damages  = new HashMap<>();
        final Map<SimpleStat.Type, Double>  stats    = new HashMap<>();
        final Map<DefenseAttribute, Double> defenses = new HashMap<>();

        // Pre-cache damager damage types.
        if (statsDamager != null && !skillShouldIgnore && isFullDamage) {
            ItemStack statWeapon = projectile != null ? weapon : null;
            damages.putAll(launched != null
                    ? launched.rollDamage()
                    : statsDamager.getDamageTypes(false, statWeapon));
            if (request != null && request.adjustsWeaponDamage()) {
                adjustWeaponDamage(damages, request);
            }
        }
        if (damages.isEmpty()) {
            // The vanilla damage type is finer than the cause, where the server has one (1.20.4 and newer)
            // and the config attaches it to a damage type
            if (!vanillaTypeKnown && attachesVanillaTypes()) {
                vanillaType = DamageSources.get().getDamageType(e);
                vanillaTypeKnown = true;
            }
            damages.put(damageTypeOf(cause, vanillaType), damageStart);
            damageStart = 0;
        }

        if (statsDamager != null) {
            ItemStack statWeapon = projectile != null ? weapon : null;
            stats.putAll(launched != null ? launched.itemStats() : statsDamager.getItemStats(false, statWeapon));
        }

        defenses.putAll(statsVictim.getDefenseTypes(false));
        damages.keySet().stream()
                .map(DamageAttribute::getAttachedDefense)
                .filter(Objects::nonNull)
                .forEach((def) -> defenses.putIfAbsent(def, 0D));

        // +----------------------------------------------------+
        // | Make 'damageStart' to be only additional damage,   |
        // | that is added to the default hand/weapon damage by |
        // | AttributeModifiers and such other things.          |
        // +----------------------------------------------------+
        if (statsDamager != null && !skillShouldIgnore) {
            // Deduct vanilla weapon or hand damage value.
            if (weapon != null && !ItemUT.isAir(weapon)) {
                // If the weapon is a true divinity item, then we need to factor in the damager's attack damage attribute.
                // If it's not (it's vanilla), then we'll just use the vanilla damage minus one for the damage.
                double damagerAttackDamage = 0;

                if (Divinity.getInstance().getModuleCache().getTierManager() != null && Divinity.getInstance()
                        .getModuleCache()
                        .getTierManager()
                        .isItemOfThisModule(weapon)) {
                    AttributeInstance attackDamageAttribute =
                            damager.getAttribute(VersionManager.getNms().getAttribute("ATTACK_DAMAGE"));
                    damagerAttackDamage = attackDamageAttribute != null ? attackDamageAttribute.getBaseValue() : 1;
                }

                double defaultDamage = DamageAttribute.getVanillaDamage(weapon) + damagerAttackDamage;
                long countCustomDamage = damages.keySet().stream().filter(att -> {
                    DamageAttribute def = ItemStats.getDamageByDefault();
                    // Heh... well. If we have a damage type that's doing more than 1 damage and is not the
                    // default damage type and is doing more than 1 damage (since 1 is sort of our hard-coded
                    // default), then we can assume that this damage is intended to override the vanilla damage.
                    return !att.equals(def) || (att.equals(def) && damages.get(att) != 1);
                }).count();
                if (projectile != null && countCustomDamage > 0) {
                    // If it's a projectile, the NMS for default damage doesn't work. so we'll just assume that the
                    // event damage is the default.
                    defaultDamage = e.getDamage();
                }

//                Divinity.getInstance().getLogger().info("Default damage is " + defaultDamage);
                damageStart = Math.max(0D, damageStart - defaultDamage);
//            } else {
//                damageStart = damageStart - 1D; // Reduce the damage by 1 for non-weapon item/hand.
            }
            // Probably can't be lower than 1, but anyway xD
            damageStart /= Math.max(1D, damages.size());
        } else {
            damageStart = 0D;
        }

        // +----------------------------------------------------+
        // | Add additional damage to all damager's attributes. |
        // +----------------------------------------------------+
        final double damageStart2 = damageStart;
        damages.keySet()
                .forEach((dmgAtt) -> damages.compute(dmgAtt,
                        (dmgKey, dmgVal) -> (dmgVal != null ? dmgVal : 0) + damageStart2));

        if (typed != null) {
            // DamageManager#dealDamage only opens a deal for one of Divinity's own types
            replaceDamage(damages, defenses, Collections.singletonMap(typed.getType(), typed.getAmount()), null);
        } else if (request != null && request.getWeaponStats() == WeaponStatsMode.REPLACE) {
            // An amount under a plain classification (a Fabled skill's "default") is still the hit's damage. It
            // gets the type a hit with no typed damage gets, rather than being dropped.
            DamageAttribute unnamedType = null;
            if (request.getAmounts().keySet().stream().anyMatch(type -> toDamageType(type) == null)) {
                if (!vanillaTypeKnown && attachesVanillaTypes()) {
                    vanillaType = DamageSources.get().getDamageType(e);
                    vanillaTypeKnown = true;
                }
                unnamedType = damageTypeOf(cause, vanillaType);
            }
            replaceDamage(damages, defenses, request.getAmounts(), unnamedType);
        }

        DivinityDamageEvent.BeforeScale beforeScale = new DivinityDamageEvent.BeforeScale(victim,
                damager,
                projectile,
                damages,
                defenses,
                stats,
                e,
                meta,
                skillShouldIgnore);
        plugin.getPluginManager().callEvent(beforeScale);
        if (beforeScale.isCancelled()) {
            clearArrowBonus(statsDamager, statsVictim);
            return;
        }

        scaleValuesWithCore(damager, projectile, damages, defenses, victim);

        DivinityHitEvent.Prepare prepare =
                new DivinityHitEvent.Prepare(victim, damager, projectile, e, meta, damages, defenses);
        plugin.getPluginManager().callEvent(prepare);
        if (prepare.isCancelled()) {
            clearArrowBonus(statsDamager, statsVictim);
            return;
        }

        DivinityDamageEvent.Start eventStart = new DivinityDamageEvent.Start(victim,
                damager,
                projectile,
                damages,
                defenses,
                stats,
                e,
                meta,
                skillShouldIgnore);
        plugin.getPluginManager().callEvent(eventStart);
        if (eventStart.isCancelled()) {
//            Divinity.getInstance().info("Damage event was cancelled.");
            clearArrowBonus(statsDamager, statsVictim);
            return;
        }

        // Remove arrow bonus added above after we got all the stats.
        // We're doing it here to allow arrow bonus affect victim's stats.
        clearArrowBonus(statsDamager, statsVictim);

        // +----------------------------------------------------+
        // | Fix final damage value of the vanilla damage event.|
        // +----------------------------------------------------+
//        Divinity.getInstance().info("Damage Final Check: " + e.getFinalDamage() + "/" + e.getDamage());
        vanilla.settleFinalDamage(victim);

//        Divinity.getInstance().info("event took: " + (System.currentTimeMillis() - l1) + " millis");
    }

    /**
     * Records on the damage meta what {@link DivinityHitEvent} reports about the hit: its origin, how the
     * weapon was treated, and the typed amounts it was described with.
     */
    private static void describe(@NotNull DamageMeta meta,
                                 @Nullable DamageRequest request,
                                 @Nullable TypedDeals.Deal typed,
                                 @Nullable Projectile projectile,
                                 @Nullable LivingEntity damager,
                                 boolean thornsHit,
                                 boolean ignored) {
        meta.setOrigin(request != null
                ? request.getOrigin()
                : DivinityHitEvent.inferOrigin(projectile, damager, thornsHit));

        WeaponStatsMode asked = request != null ? request.getWeaponStats() : null;
        WeaponStatsMode handled;
        if (ignored) handled = WeaponStatsMode.IGNORE;
        else if (typed != null) handled = asked == WeaponStatsMode.IGNORE ? WeaponStatsMode.IGNORE : WeaponStatsMode.REPLACE;
        else if (asked != null) handled = asked;
        else handled = WeaponStatsMode.ADD;
        meta.setWeaponStatsMode(handled);

        if (typed != null) {
            meta.setRequestedAmounts(Collections.singletonMap(typed.getType(), typed.getAmount()));
        } else if (request != null) {
            meta.setRequestedAmounts(request.getAmounts());
        }
    }

    /**
     * Whether this is the damage vanilla Thorns deals back to an attacker: cause {@code THORNS} on every
     * version, or, where the server has vanilla damage types (1.20.4 and newer), the type
     * {@code minecraft:thorns}.
     */
    private static boolean isThornsHit(@NotNull DamageCause cause, @Nullable String vanillaType) {
        if (cause == DamageCause.THORNS) return true;

        return vanillaType != null && ("minecraft:thorns".equalsIgnoreCase(vanillaType)
                || "thorns".equalsIgnoreCase(vanillaType));
    }

    /**
     * Removes the custom arrow bonus applied for the duration of one hit. This has to happen on every
     * way out of the damage handler, including a cancelled hit such as a dodge, or the bonus would keep
     * affecting the shooter's and the victim's stats until another custom arrow lands.
     */
    private static void clearArrowBonus(@Nullable EntityStats statsDamager, @NotNull EntityStats statsVictim) {
        if (statsDamager != null) statsDamager.setArrowBonus(null, 0);
        statsVictim.setArrowBonus(null, 0);
    }

    /**
     * <p>Scale damage and defense values with Codex attributes.</p>
     *
     * <p>Without external plugins, this will do nothing, but does allow for other plugins
     * to influence any of the Divinity attributes as well as the basic
     * physical, projectile, or melee attributes.</p>
     *
     * <p>It should be noted that projectile and melee adjustments will be made regardless of
     * the Divinity stat or if it's a 'physical-defense' or 'physical-damage'. This means that
     * if the stat to be adjusted is 'physical-damage', the any 'physical-damage' modifiers
     * will be applied, followed by either 'melee-damage' or 'projectile-damage'.</p>
     *
     * @param damager    The damager in the scenario, used for damage scaling
     * @param projectile The projectile in the scenario, or null if it's a melee attack
     * @param damages    The damage map to scale
     * @param defenses   The defense map to scale
     * @param victim     The victim in the scenario, used for defense scaling
     */
    private static void scaleValuesWithCore(LivingEntity damager,
                                            Projectile projectile,
                                            Map<DamageAttribute, Double> damages,
                                            Map<DefenseAttribute, Double> defenses,
                                            LivingEntity victim) {
        // If they're a player, but not a CitizensNPC, then we'll
        // apply attributes registered with Codex
        if (damager instanceof Player && !Hooks.isNPC(damager)) {
            // Scale damages
            damages.forEach((dmgAtt, value) -> {
                if (dmgAtt == null) return;

                String type = dmgAtt.getId();
                String id   = type;
                if (id.equals("physical")) id = AttributeRegistry.PHYSICAL_DAMAGE;
                else id = "rpgdamage-" + id;

                double damage = value;

                // The documented buff key is DIVINITY_damage_<type>. For physical damage the key built here
                // has always been "DIVINITY_damage_physical-damage" instead, so that one is kept and the
                // documented one is asked for as well.
                String buffKey = "DIVINITY_damage_" + id.replace("rpgdamage-", "");
                damage = BuffRegistry.scaleValue(buffKey, damager, damage);
                String documentedBuffKey = "DIVINITY_damage_" + type;
                if (!documentedBuffKey.equals(buffKey)) {
                    damage = BuffRegistry.scaleValue(documentedBuffKey, damager, damage);
                }

                damage = AttributeRegistry.scaleAttribute(id, damager, damage);

                if (projectile != null) {
                    damage = BuffRegistry.scaleValue("DIVINITY_damage_" + AttributeRegistry.PROJECTILE_DAMAGE,
                            damager,
                            damage);

                    damage = AttributeRegistry.scaleAttribute(AttributeRegistry.PROJECTILE_DAMAGE, damager, damage);
                } else {
                    damage = BuffRegistry.scaleValue("DIVINITY_damage_" + AttributeRegistry.MELEE_DAMAGE,
                            damager,
                            damage);

                    damage = AttributeRegistry.scaleAttribute(AttributeRegistry.MELEE_DAMAGE, damager, damage);
                }

                damages.put(dmgAtt, damage);
            });
        }

        // Allow Fabled's ShieldMechanic to reduce damage done directly without applying it to defenses.
        // This applies whoever the attacker is, so a shield absorbs a mob's hit as well as a player's.
        if (damager != null) {
            damages.forEach((dmgAtt, value) -> {
                if (dmgAtt == null) return;

                String type = dmgAtt.getId();

                // A shield has one classifier, so each name is asked for and a shield answers to only one of
                // them. The Divinity names come first, so those shields absorb before the older ones.
                double damage = BuffRegistry.scaleDamageForDefense("DIVINITY_defense_" + type, victim, value);
                damage = BuffRegistry.scaleDamageForDefense("DIVINITY_" + type, victim, damage);
                if (type.equals("physical")) {
                    damage = BuffRegistry.scaleDamageForDefense(AttributeRegistry.PHYSICAL_DEFENSE, victim, damage);
                    damage = BuffRegistry.scaleDamageForDefense(AttributeRegistry.PHYSICAL_DAMAGE, victim, damage);
                } else {
                    damage = BuffRegistry.scaleDamageForDefense("rpgdefense-" + type, victim, damage);
                }

                damages.put(dmgAtt, damage);
            });
        }

        if (victim instanceof Player && !Hooks.isNPC(victim)) {
            // Scale defenses
            defenses.forEach((defAtt, value) -> {
                if (defAtt == null) return;

                String type = defAtt.getId();
                String id   = type;
                if (id.equals("physical")) id = AttributeRegistry.PHYSICAL_DEFENSE;
                else id = "rpgdefense-" + id;

                double defense = value;

                // Both the bare id (rpgdefense-<type>, physical-defense) and DIVINITY_defense_<type> buffs apply
                defense = BuffRegistry.scaleValue(id, victim, defense);
                defense = BuffRegistry.scaleValue("DIVINITY_defense_" + type, victim, defense);

                defense = scaleDefenseAttribute(type, victim, defense);

                if (projectile != null) {
                    defense = BuffRegistry.scaleValue("DIVINITY_defense_" + AttributeRegistry.PROJECTILE_DEFENSE,
                            victim,
                            defense);

                    defense = AttributeRegistry.scaleAttribute(AttributeRegistry.PROJECTILE_DEFENSE, victim, defense);
                } else {
                    defense = BuffRegistry.scaleValue("DIVINITY_defense_" + AttributeRegistry.MELEE_DEFENSE,
                            victim,
                            defense);

                    defense = AttributeRegistry.scaleAttribute(AttributeRegistry.MELEE_DEFENSE, victim, defense);
                }

                defenses.put(defAtt, defense);
            });
        }
    }

    /**
     * Applies the Fabled attribute for a defense type. {@code DIVINITY_defense_<type>} is preferred: the older
     * name is only asked for when that one left the value as it was, so an attribute that lists both is not
     * applied twice.
     * <p>
     * Physical has no {@code physical-defense} fallback here, because Fabled applies that attribute to the
     * damage itself.
     */
    private static double scaleDefenseAttribute(String type, LivingEntity victim, double defense) {
        double scaled = AttributeRegistry.scaleAttribute("DIVINITY_defense_" + type, victim, defense);
        if (scaled != defense) return scaled;

        String olderName = type.equals("physical")
                ? "DIVINITY_defense_" + AttributeRegistry.PHYSICAL_DEFENSE
                : "rpgdefense-" + type;
        return AttributeRegistry.scaleAttribute(olderName, victim, defense);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAnvilUse(PrepareAnvilEvent e) {
        ItemStack result = e.getResult();
        if (result == null) return;
        ItemGeneratorManager.updateGeneratorItemLore(result);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnchantingTable(PrepareItemEnchantEvent e) {
        ItemStack result = e.getItem();
        ItemGeneratorManager.updateGeneratorItemLore(result);
    }
}
