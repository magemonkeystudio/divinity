# Fabled set attributes

Example fragment of a set configuration (replace `strength` with a registered Fabled attribute ID):

```yaml
bonuses:
  by-elements-amount:
    '2':
      fabled-attributes:
        strength: 20
    '4':
      fabled-attributes:
        strength: '50%'
```

Flat bonuses use Fabled ADD_NUMBER. Each active percentage bonus uses Fabled MULTIPLY_PERCENTAGE (50% = 1.5, -50% = 0.5). Fabled applies flat bonuses before multiplying the percentage modifiers. Two active +50% bonuses multiply to 2.25, not 2.0. Fabled 1.1.0 rounds the final value to an integer and clamps it to zero or above. Avoid lore lines that Fabled independently interprets as attribute grants, otherwise the same bonus may be counted twice.

A lore line such as `Strength: +10` in Fabled's configured attribute format can grant the attribute from every worn piece even when the set bonus is inactive. Use a distinct lore format for set descriptions. A fractional bonus of +0.4 on an integer base does not change the rounded total by itself.

## Manual verification of the final review patch

The final review patch compiled successfully and passed all 14 manual server checks, as reported by the tester. The test attribute was `attr-strength-main-total`, with a baseline of 5.

- [x] Flat +20 and percentage +50% bonuses (25 and 38 at the two set thresholds).
- [x] Compatibility with equipment attribute bonuses (+10 per piece).
- [x] Multiple active +50% bonuses (multiplicative stacking).
- [x] Negative flat and percentage bonuses.
- [x] Zero lower bound and recovery with an additional positive bonus.
- [x] Standalone fractional bonus +0.4 (rounded total 5).
- [x] Standalone fractional bonus +0.5 (rounded total 6).
- [x] Zero bonus.
- [x] Death and respawn with loss of equipment.
- [x] Item break and repair.
- [x] Reconnect.
- [x] Full server restart.
- [x] Repeated equip/unequip without accumulation.
- [x] Complete removal of the set (baseline restored).

These are manual gameplay checks, not automated test results. Separate runtime checks of unchanged modifier UUIDs, unrelated modifiers, NPCs, startup without Fabled and plugin shutdown have not been reported. Compatibility with #416 remains to be verified when merging (retain both bonus-loading calls in SetManager).
