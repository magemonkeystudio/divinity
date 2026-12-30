# Custom stat attribute bindings
## Installation
This is a source patch for the tested combined `custom/all-features` branch (custom groups, set attributes/skills, configurable signs and the extended class requirements). Back up your branch first. Copy the supplied `src/` tree over the matching repository root. Do not copy it onto the upstream dev branch or the independent class-requirements PR. The upstream PR for these bindings should be prepared separately after the preceding addons are integrated and after successful compilation and game tests.

## Configuration
The new global field in each custom stat definition in `item_stats_custom/<group>.yml` is optional and defaults to an empty string.
```yaml
health:
  enabled: true
  name: 'Health'
  format: '&f%name% %value%'
  capacity: -1
  percent: false
  attribute: ''
  can-be-negative: true
```
Examples (one target per custom stat):
- `minecraft:max_health`: native Minecraft maximum health modifier.
- `minecraft:luck`: native Minecraft luck modifier (when the running API has it).
- `divinity:critical_rate`: existing Divinity critical chance.
- `divinity:damage:fire`: existing Divinity damage type with ID fire.
- `divinity:defense:fire`: existing Divinity defense type with ID fire.
- `fabled:strength`: registered Fabled attribute with ID strength.
- `divinity:durability`: maximum durability of the particular item, when it already has Divinity durability.
- `divinity:sale_price`: the existing per-item sale price adjustment.

Actual damage/defense and Fabled IDs depend on the server's configuration. The picker uses the existing game editor's menus. Open a custom stat's generator options: left click Attribute to choose a category and a real attribute, right click to clear the binding. The setting applies globally to that custom stat, not merely to the current generator.

Minecraft entries come from the live registry and the original Codex NBTAttribute entries: the seven existing attributes retain Divinity/Codex semantics (including the movement/attack speed conversions and the original slot rules). Others use the existing item/entity attribute-modifier installation path with stable owned IDs. A Minecraft attribute that does not exist on the entity cannot be applied to it. Minecraft damage and Divinity damage are distinct targets; Divinity combat still follows its own original combat rules. Older servers without the Bukkit attribute registry fall back to the original Codex list.

Fabled must be loaded to display its attributes in the editor and apply Fabled bindings. API modifiers use the existing Fabled set modifier update/removal path. Configure Fabled's lore recognition (e.g. a distinct Items.attribute-text prefix, keeping {attr}) to avoid reading the same custom lore as a separate native Fabled attribute. This does not disable original Fabled item attributes automatically.

## Original mechanics and limits
- Original custom stat IDs, stored values, lore formats, gem and Refine formulas, class requirement system, and BonusCalculator are not replaced. Empty bindings remain inactive.
- Raw flat and percentage bonuses are forwarded to the original calculator. The original Refine example 10 + gem 100 with 50% is (10 + 100) * 1.5 = 165. Item and entity/set paths retain their own original calculator semantics; this does not fix existing formula bugs.
- Divinity damage targets use the original damage-range roll logic. Equal bounds store one number. Other targets retain single values; Fabled generation uses whole-number rolls as its original generator does.
- Known limitation: changing from a Divinity damage target to a non-damage target on items with stored unequal damage ranges is not supported; the range remains on the item and its incompatible scalar binding contributes nothing. No averaging, min/max conversion or automatic reroll.
- Old items otherwise keep their original stat IDs/values. Bindings are resolved from the current definition. Existing item-update/equipment paths reconcile stale owned Minecraft modifiers; check inventory, equip or reconnect after editing configs. The editor refreshes equipped items on online players.
- Maximum durability only: preserve base max separately from the effective max, do not increase current durability automatically, clamp current only when it exceeds the effective maximum. A non-positive effective maximum is clamped to zero. Unbreakable items and items without the Divinity durability stat retain their existing durability behavior. Durability and sale price are item-local, not player-wide set modifiers.
- Original permissions (including OP bypass), engine switches, equipment slot restrictions and native Fabled lore behavior remain relevant. Test requirements without OP.

## Verification status
The entire Java tree was parsed using Java 11 source mode. The original BonusCalculator was compiled and eight arithmetic assertions passed; BonusCalculator, BonusMap, RefineManager and class requirement classes were not changed. Four JUnit binding regression tests are included (not executed here). Full Maven dependency resolution, compilation and server testing remain to be performed: the working environment did not have Maven/dependencies. This is a test candidate, not a verified production build.

## Build and tests
```bat
mvn clean package -DskipTests
mvn -Dtest=AttributeBindingsTest test
```
After the targeted tests, also run the full suite and compare its results against the unchanged branch baseline; the original branch previously had seven failing combat/config tests on the user's environment.

### Game checklist (test server; use a non-OP character)
- [ ] 1. Existing configs receive `attribute: ''`; old unbound items show unchanged lore and grant no new real bonus.
- [ ] 2. The Attribute button appears only for custom parameters and displays the current binding.
- [ ] 3. The editor lists Minecraft, Divinity damage, defense, stats, and installed Fabled attributes; scroll/page selection works.
- [ ] 4. Selecting a real attribute saves the global definition; right click clears it; reopen confirms.
- [ ] 5. Minecraft max health: base custom +10 gives +10 once when equipped; unequip removes it.
- [ ] 6. Native max health +20 plus custom +10 gives +30, not twice; add another source to the same target.
- [ ] 7. Test newly supported registry attributes (luck, scale, etc. supported by the server).
- [ ] 8. Switch health to luck on an already generated item; old health is removed and luck is granted.
- [ ] 9. Remove the binding, reconnect, open inventory and re-equip; no stale modifier remains.
- [ ] 10. Refine +50% gives +15 from +10; lore displays the existing Refine annotation.
- [ ] 11. Gem +100 and Refine +50% reproduce original 165 result for a +10 source; remove gem and downgrade.
- [ ] 12. Divinity critical rate or defense uses the existing effect; compare a native parameter with the same value.
- [ ] 13. Divinity damage with equal min/max displays a scalar and produces the original scalar damage.
- [ ] 14. Damage flat-range true preserves min/max, false rolls original boundaries; test actual hits.
- [ ] 15. Damage range with Refine and a gem follows the original range calculator; compare against native damage.
- [ ] 16. Change damage range binding to a scalar target; raw range is kept and not converted.
- [ ] 17. Fabled attribute granted via API once, then removed when unequipped; use distinct lore recognition.
- [ ] 18. Set custom stat grants Minecraft health and nonlegacy Minecraft attribute at activation; inactive set removes them.
- [ ] 19. Set custom stat grants Divinity damage/defense and Fabled attributes; test flat and percentage using original formulas.
- [ ] 20. Extended class, subclass, level requirements and original level requirement prevent bonuses when invalid; test changing level/class while equipped.
- [ ] 21. Broken items and death remove active bonuses; reconnect/re-equip does not duplicate them.
- [ ] 22. Durability 40/100 +50 becomes 40/150; loss reduces current only; repair to 150/150.
- [ ] 23. Remove durability binding after repair: max 100, current clamped to 100; repeat with partially worn item and gem/Refine changes.
- [ ] 24. Unbreakable and unbound durability unchanged; sale price binding affects only the item.
- [ ] 25. Existing set skills, original Fabled set attributes, signs, custom groups and the 18 class-requirement tests remain functional.
