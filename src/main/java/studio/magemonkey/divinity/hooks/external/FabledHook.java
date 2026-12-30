package studio.magemonkey.divinity.hooks.external;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import studio.magemonkey.codex.hooks.HookState;
import studio.magemonkey.codex.hooks.Hooks;
import studio.magemonkey.codex.hooks.NHook;
import studio.magemonkey.codex.util.StringUT;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.api.event.EntityStatsBonusUpdateEvent;
import studio.magemonkey.divinity.modules.list.sets.SetManager;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.hooks.HookClass;
import studio.magemonkey.divinity.hooks.HookLevel;
import studio.magemonkey.divinity.modules.list.itemgenerator.generators.AbilityGenerator;
import studio.magemonkey.divinity.stats.bonus.BonusMap;
import studio.magemonkey.divinity.stats.bonus.BonusCalculator;
import studio.magemonkey.divinity.stats.items.attributes.api.CustomStat;
import studio.magemonkey.divinity.stats.EntityStats;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.AttributeBindings;
import studio.magemonkey.divinity.stats.items.attributes.FabledAttribute;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;
import studio.magemonkey.divinity.stats.items.attributes.stats.DurabilityStat;
import studio.magemonkey.fabled.Fabled;
import studio.magemonkey.divinity.stats.items.requirements.ItemRequirements;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassRequirement;
import studio.magemonkey.fabled.api.classes.FabledClass;
import studio.magemonkey.fabled.api.event.PlayerAccountChangeEvent;
import studio.magemonkey.fabled.api.event.PlayerClassChangeEvent;
import studio.magemonkey.fabled.api.event.PlayerLevelDownEvent;
import studio.magemonkey.fabled.api.event.PlayerLevelUpEvent;
import studio.magemonkey.fabled.api.player.PlayerClass;
import studio.magemonkey.fabled.api.DefaultCombatProtection;
import studio.magemonkey.fabled.api.enums.ExpSource;
import studio.magemonkey.fabled.api.event.DynamicTriggerEvent;
import studio.magemonkey.fabled.api.event.PlayerManaGainEvent;
import studio.magemonkey.fabled.api.event.SkillDamageEvent;
import studio.magemonkey.fabled.api.player.PlayerData;
import studio.magemonkey.fabled.api.player.PlayerAttributeModifier;
import studio.magemonkey.fabled.api.enums.Operation;
import studio.magemonkey.divinity.stats.items.api.ItemLoreStat;
import java.util.function.BiFunction;
import studio.magemonkey.fabled.api.player.PlayerSkill;
import studio.magemonkey.fabled.api.skills.Skill;

import java.util.*;

public class FabledHook extends NHook<Divinity> implements HookLevel, HookClass {

    public FabledHook(@NotNull Divinity plugin) {
        super(plugin);
    }

    private static final String SET_BONUS_PREFIX = "divinity:set-bonus:";

    public void updateSetAttributes(Player player,
                                    Map<ItemLoreStat<?>, List<BiFunction<Boolean, Double, Double>>> bonuses) {
        updateSetAttributes(player, bonuses, Collections.emptyList());
    }

    public void updateSetAttributes(Player player,
                                    Map<ItemLoreStat<?>, List<BiFunction<Boolean, Double, Double>>> bonuses,
                                    Collection<ItemStack> equipment) {
        if (!Fabled.isLoaded() || Hooks.isNPC(player)) return;
        PlayerData data = Fabled.getData(player);
        if (data == null) return;

        Map<String, List<BiFunction<Boolean, Double, Double>>> combined = new LinkedHashMap<>();
        for (var entry : bonuses.entrySet()) {
            if (entry.getKey() instanceof FabledAttribute)
                combined.computeIfAbsent(entry.getKey().getId(), k -> new ArrayList<>()).addAll(entry.getValue());
        }
        for (String id : Fabled.getAttributesManager().getAttributes().keySet()) {
            String target = "fabled:" + id.toLowerCase(Locale.ROOT);
            if (!AttributeBindings.has(target)) continue;
            String key = id.toLowerCase(Locale.ROOT);
            List<BiFunction<Boolean, Double, Double>> functions =
                    combined.computeIfAbsent(key, k -> new ArrayList<>());
            for (CustomStat source : AttributeBindings.sources(target))
                functions.addAll(bonuses.getOrDefault(source, Collections.emptyList()));
            List<BiFunction<Boolean, Double, Double>> gear = new ArrayList<>();
            for (ItemStack item : equipment) {
                if (item != null && !item.getType().isAir())
                    gear.addAll(AttributeBindings.itemBonuses(target, item, player));
            }
            double amount = BonusCalculator.SIMPLE_FULL.apply(0D, gear);
            if (amount != 0D && Double.isFinite(amount))
                functions.add((percent, input) -> percent ? input : input + amount);
        }

        Set<String> active = new HashSet<>();
        boolean changed = false;
        for (Map.Entry<String, List<BiFunction<Boolean, Double, Double>>> entry : combined.entrySet()) {
            String id = entry.getKey();
            active.add(id);
            List<PlayerAttributeModifier> remaining = new ArrayList<>();
            for (PlayerAttributeModifier modifier : data.getAttributeModifiers(id)) {
                if (modifier.getName().startsWith(SET_BONUS_PREFIX)) remaining.add(modifier);
            }
            double flat = 0D;
            for (BiFunction<Boolean, Double, Double> function : entry.getValue()) {
                flat = function.apply(false, flat);
                double multiplier = 1D + function.apply(true, 0D) / 100D;
                if (Double.isFinite(multiplier) && multiplier != 1D) {
                    changed |= ensureSetModifier(data, id, remaining, Operation.MULTIPLY_PERCENTAGE, multiplier);
                }
            }
            if (Double.isFinite(flat) && flat != 0D) {
                changed |= ensureSetModifier(data, id, remaining, Operation.ADD_NUMBER, flat);
            }
            for (PlayerAttributeModifier modifier : remaining) {
                data.removeAttributeModifier(modifier.getUUID(), false);
                changed = true;
            }
        }
        // Fabled exposes live lists; copy before removing obsolete modifiers through its API.
        for (String id : new ArrayList<>(data.getAttributesModifiers().keySet())) {
            if (active.contains(id)) continue;
            for (PlayerAttributeModifier modifier : new ArrayList<>(data.getAttributeModifiers(id))) {
                if (!modifier.getName().startsWith(SET_BONUS_PREFIX)) continue;
                data.removeAttributeModifier(modifier.getUUID(), false);
                changed = true;
            }
        }
        if (changed) data.updatePlayerStat(player);
    }

    private boolean ensureSetModifier(PlayerData data, String id, List<PlayerAttributeModifier> remaining,
                                      Operation operation, double amount) {
        String name = SET_BONUS_PREFIX + id;
        Iterator<PlayerAttributeModifier> iterator = remaining.iterator();
        while (iterator.hasNext()) {
            PlayerAttributeModifier modifier = iterator.next();
            if (modifier.getName().equals(name) && modifier.getOperation() == operation
                    && Double.compare(modifier.getAmount(), amount) == 0) {
                iterator.remove();
                return false;
            }
        }
        data.addAttributeModifier(id, new PlayerAttributeModifier(name, amount, operation, false), false);
        return true;
    }

    public boolean isFabledLoaded() {
        return Fabled.isLoaded();
    }

    @Override
    @NotNull
    public HookState setup() {
        this.registerListeners();
        return HookState.SUCCESS;
    }

    @Override
    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) updateSetAttributes(player, Collections.emptyMap());
        this.unregisterListeners();
    }

    @Override
    public int getLevel(@NotNull Player player) {
        PlayerData playerData = Fabled.getData(player);
        return playerData.hasClass() ? playerData.getMainClass().getLevel() : 0;
    }

    @Override
    public void giveExp(@NotNull Player player, int amount) {
        PlayerData playerData = Fabled.getData(player);
        playerData.giveExp(amount, ExpSource.SPECIAL);
    }

    @Override
    @NotNull
    public String getClass(@NotNull Player player) {
        PlayerData data = Fabled.getData(player);
        if (data.hasClass()) {
            return StringUT.colorOff(data.getMainClass().getData().getName());
        } else {
            return "";
        }
    }

    /** Level of the player in the given class, or -1 if the player does not have it. */
    public int getClassLevel(@NotNull Player player, @NotNull String name, boolean subclasses) {
        FabledClass fabledClass = Fabled.getClass(name);
        if (fabledClass == null || !Fabled.hasPlayerData(player)) return -1;

        PlayerData data = Fabled.getData(player);
        if (data == null || (subclasses ? !data.isClass(fabledClass) : !data.isExactClass(fabledClass))) return -1;

        PlayerClass playerClass = data.getClass(fabledClass.getGroup());
        return playerClass == null ? -1 : playerClass.getLevel();
    }

    /** The configured display text is never used as the class identifier. */
    public String getClassDisplayName(String name) {
        FabledClass fabledClass = Fabled.getClass(name);
        if (fabledClass == null) return name;
        String display = StringUT.colorOff(fabledClass.getPrefix());
        return display.isBlank() ? fabledClass.getName() : display;
    }

    /** Class names mapped to their icons, for the item generator editor. */
    @NotNull
    public Map<String, ItemStack> getClassIcons() {
        Map<String, ItemStack> classes = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Fabled.getClasses().values().forEach(c -> classes.put(c.getName(), c.getIcon()));
        return classes;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRequirementClassChange(PlayerClassChangeEvent event) {
        refreshClassRequirements(event.getPlayerData().getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRequirementLevelUp(PlayerLevelUpEvent event) {
        refreshClassRequirements(event.getPlayerData().getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRequirementLevelDown(PlayerLevelDownEvent event) {
        refreshClassRequirements(event.getPlayerData().getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRequirementAccountChange(PlayerAccountChangeEvent event) {
        refreshClassRequirements(event.getAccountData().getPlayer());
    }

    /** Applies or removes what items with an extended class requirement give to the player. */
    private void refreshClassRequirements(Player player) {
        if (player == null || EngineCfg.VANILLA_ONLY_ENTITY_STATS) return;
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            ClassRequirement requirement = ItemRequirements.getUserRequirement(ClassRequirement.class);
            if (requirement == null || !player.isOnline()) return;

            boolean         found     = false;
            PlayerInventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                ItemStack item = inventory.getItem(slot);
                if (!ClassRequirement.isExtended(item)) continue;

                ItemStack updated = item.clone();
                ItemStats.updateVanillaAttributes(updated, player);
                requirement.updateItem(player, updated);
                if (!updated.equals(item)) inventory.setItem(slot, updated);
                found = true;
            }
            studio.magemonkey.divinity.manager.EntityManager.refreshBoundEquipment(player);
            if (found || !AttributeBindings.targets().isEmpty()) EntityStats.get(player).updateAll();
        });
    }

    @EventHandler
    public void onSkillCast(DynamicTriggerEvent e) {
        if (!EngineCfg.ATTRIBUTES_DURABILITY_REDUCE_FOR_SKILL_API.contains(e.getTrigger().toLowerCase())) return;

        LivingEntity caster = e.getCaster();
        if (!(caster instanceof Player)) return;
        Player     p          = (Player) caster;
        PlayerData playerData = Fabled.getData(p);
        if (playerData == null) return;

        String      skillKey    = e.getSkill().getKey();
        PlayerSkill playerSkill = playerData.getSkill(skillKey);
        if (playerSkill == null || !playerSkill.isExternal()) return;

        ItemStack item = p.getInventory().getItemInMainHand();

        if (AbilityGenerator.getAbilities(item).keySet().stream().anyMatch(s -> s.equalsIgnoreCase(skillKey))) {
            DurabilityStat duraStat = ItemStats.getStat(DurabilityStat.class);
            if (duraStat != null) {
                duraStat.reduceDurability(p, item, 1);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRegen(PlayerManaGainEvent e) {
        if (e.getPlayerData() == null) return;
        Player player = e.getPlayerData().getPlayer();
        if (player == null) return;

        double regen = 1D + EntityStats.get(player).getItemStat(TypedStat.Type.MANA_REGEN, false) / 100D;
        if (regen > 0) {
            e.setAmount(e.getAmount() * regen);
        }
    }

    @Override
    public void takeMana(@NotNull Player player, double amount, boolean ofMax) {
        PlayerData data = Fabled.getData(player);
        if (data == null) return;

        double cur = data.getMana();

        if (ofMax) {
            double max = data.getMaxMana();
            amount = max / 100D * amount;
        }

        data.setMana(Math.max(0, cur - amount));
    }

    private final Set<UUID> divinityIgnored = new HashSet<>();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void skillDamage(SkillDamageEvent event) {
        LivingEntity player = event.getDamager();

        if (event.isIgnoreDivinity())
            divinityIgnored.add(player.getUniqueId());
    }

    // Cancelled hits are handled too: the mark is for one hit only, and must not carry over to the
    // damager's next attack when the hit it was meant for never lands.
    @EventHandler(priority = EventPriority.MONITOR)
    public void damage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof LivingEntity))
            return;
        // Fabled fires throwaway events to ask other plugins whether an attack is allowed, and can do so
        // from inside the real hit. Those are not the hit the mark is waiting for.
        if (isFakeDamage(event)) return;

        divinityIgnored.remove(event.getDamager().getUniqueId());
    }

    public void ignoreDivinity(LivingEntity player, boolean ignore) {
        if (ignore) {
            divinityIgnored.add(player.getUniqueId());
        } else {
            divinityIgnored.remove(player.getUniqueId());
        }
    }

    public boolean ignoreDivinity(LivingEntity player) {
        return divinityIgnored.contains(player.getUniqueId());
    }

    public boolean isSkillDamage() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Fabled")) {
            return false;
        }

        return Skill.isSkillDamage();
    }

    public void addSkill(Player player, String skillId, int level) {
        PlayerData playerData = Fabled.getData(player);
        Skill      skill      = Fabled.getSkill(skillId);
        if (skill == null) {
            plugin.warn("Could not find skill \"" + skillId + "\" to add to the item");
            return;
        }
        playerData.addSkillExternally(skill, playerData.getMainClass(), AbilityGenerator.ABILITY_KEY, level);
    }

    public void removeSkill(Player player, String skillId) {
        PlayerData playerData = Fabled.getData(player);
        Skill      skill      = Fabled.getSkill(skillId);
        if (skill == null) {
            return;
        }
        playerData.removeSkillExternally(skill, AbilityGenerator.ABILITY_KEY);
    }

    public Set<String> getSkills() {
        Set<String> skills = new HashSet<>();
        for (Skill skill : Fabled.getSkills().values()) {
            skills.add(skill.getName());
        }
        return skills;
    }

    public ItemStack getSkillIndicator(String skillId) {
        Skill skill = Fabled.getSkill(skillId);
        if (skill == null) {
            return new ItemStack(Material.JACK_O_LANTERN);
        }
        return skill.getIndicator();
    }

    public Collection<FabledAttribute> getAttributes() {
        List<FabledAttribute> list = new ArrayList<>();
        String                format;
        {
            String baseFormat = Fabled.getSettings().getAttrGiveText("{attr}");
            int    index      = baseFormat.indexOf('{');
            String attrPre    = baseFormat.substring(0, index);
            String attrPost   = baseFormat.substring(index + "{attr}".length());
            format = EngineCfg.LORE_STYLE_FABLED_ATTRIBUTE_FORMAT
                    .replace("%attrPre%", attrPre)
                    .replace("%attrPost%", attrPost)
                    + "%value%";
        }
        for (Map.Entry<String, studio.magemonkey.fabled.manager.FabledAttribute> entry : Fabled.getAttributesManager()
                .getAttributes()
                .entrySet()) {
            list.add(new FabledAttribute(entry.getKey(), entry.getValue().getName(), format));
        }
        return list;
    }

    public ItemStack getAttributeIndicator(String attributeId) {
        studio.magemonkey.fabled.manager.FabledAttribute proAttribute =
                Fabled.getAttributesManager().getAttribute(attributeId);
        if (proAttribute != null) return proAttribute.getToolIcon();

        ItemStack itemStack = new ItemStack(Material.DIRT);
        ItemMeta  meta      = itemStack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(attributeId);
            itemStack.setItemMeta(meta);
        }
        return itemStack;
    }

    @EventHandler
    public void onStatsBonusUpdate(EntityStatsBonusUpdateEvent event) {
        if (event.getEntity() instanceof Player) {
            updateSkills((Player) event.getEntity());
        }
    }

    public void updateSkills(Player player) {
        new BukkitRunnable() {
            @Override
            public void run() {
                // While Fabled's text casting mode (ACTION_BAR, TITLE, ...) is active, the held slot is
                // moved to the cast slot and no longer points at the item that grants the skills.
                // Skip the update so those skills stay castable, they are re-synced when casting ends.
                PlayerData playerData = Fabled.getData(player);
                if (!player.isOnline() || playerData == null || playerData.getTextCastingData().isCasting()) return;

                Map<String, Integer> skills    = new HashMap<>();
                PlayerInventory      inventory = player.getInventory();
                for (int i : new int[]{inventory.getHeldItemSlot(), 36, 37, 38, 39, 40}) {
                    ItemStack item = inventory.getItem(i);
                    if (item == null || !ClassRequirement.allowsExtended(player, item)) continue;

                    AbilityGenerator.updateNamespace(item);
                    for (Map.Entry<String, AbilityGenerator.AbilityInfo> entry : AbilityGenerator.getAbilities(item).entrySet()) {
                        String id    = entry.getKey();
                        int    level = entry.getValue().getLevel();
                        if (!skills.containsKey(id) || level > skills.get(id)) {
                            skills.put(id, level);
                        }
                    }
                }
                SetManager sets = plugin.getModuleCache().getSetManager();
                if (sets != null && !player.isDead()) {
                    for (BonusMap bonus : sets.getActiveSetBonuses(player)) {
                        bonus.getSkills().forEach((id, level) -> skills.merge(id, level, Math::max));
                    }
                }
                Set<PlayerData.ExternallyAddedSkill> prevSkills =
                        new HashSet<>(playerData.getExternallyAddedSkills());
                for (PlayerData.ExternallyAddedSkill prevSkill : prevSkills) {
                    if (!prevSkill.getKey().equals(AbilityGenerator.ABILITY_KEY)) {
                        continue;
                    }
                    String  id    = prevSkill.getId();
                    Integer level = skills.get(id);
                    if (level == null) { // Removed skill
                        removeSkill(player, id);
                    } else if (level != prevSkill.getLevel()) { // Update changed level
                        addSkill(player, id, level);
                    }
                }
                for (Map.Entry<String, Integer> entry : skills.entrySet()) {
                    String id = entry.getKey();
                    if (prevSkills.stream()
                            .noneMatch(extSkill -> extSkill.getKey().equals(AbilityGenerator.ABILITY_KEY)
                                    && extSkill.getId().equals(id))) {
                        addSkill(player, id, entry.getValue());
                    }
                }
            }
        }.runTaskLater(plugin, 1L);
    }

    public boolean isFakeDamage(EntityDamageByEntityEvent event) {
        return DefaultCombatProtection.isFakeDamageEvent(event);
    }
}
