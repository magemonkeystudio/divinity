package studio.magemonkey.divinity.manager.effects.main;

import studio.magemonkey.codex.api.damage.DamageOrigin;
import studio.magemonkey.codex.api.damage.WeaponStatsMode;
import studio.magemonkey.codex.api.damage.DamageRequest;
import studio.magemonkey.divinity.manager.damage.DamageManager;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import studio.magemonkey.codex.util.EffectUT;
import studio.magemonkey.divinity.manager.effects.IEffectType;
import studio.magemonkey.divinity.manager.effects.IPeriodicEffect;

import java.util.function.Function;

public class BleedEffect extends IPeriodicEffect {

    protected Function<LivingEntity, Double> damageFunction;
    protected String                         blood;
    protected String                         damageType;

    private BleedEffect(@NotNull Builder builder) {
        super(builder);
        this.damageFunction = builder.damageFunction;
        this.damageType = builder.damageType;

        this.blood = builder.blood.name();
        if (builder.bloodColor != null) {
            this.blood += ":" + builder.bloodColor;
        }
    }

    @Override
    public boolean onTrigger(boolean force) {
        double damage = this.damageFunction.apply(this.target);
        DamageRequest.Builder request = DamageRequest.builder().origin(DamageOrigin.EFFECT);
        if (this.damageType != null) {
            // Without this the hit has no type of its own and takes the one attached to its cause
            request.amount("DIVINITY_" + this.damageType, Double.isNaN(damage) ? 0D : Math.max(0D, damage))
                    .weaponStats(WeaponStatsMode.REPLACE);
        }
        DamageManager.deal(this.target, damage, null, request.build());
        EffectUT.playEffect(this.target.getEyeLocation(), this.blood, 0.2f, 0.2f, 0.2f, 0.1f, 20);

        return true;
    }

    @Override
    public void onClear() {

    }

    @Override
    public boolean resetOnDeath() {
        return true;
    }

    @Override
    @NotNull
    public IEffectType getType() {
        return IEffectType.HARM_BLEED;
    }

    public static class Builder extends IPeriodicEffect.Builder<Builder> {

        private Function<LivingEntity, Double> damageFunction;
        private Particle                       blood;
        private String                         bloodColor;
        private String                         damageType;

        public Builder(double lifeTime, double interval, @NotNull Function<LivingEntity, Double> damageFunction) {
            super(lifeTime, interval);
            this.withFunction(damageFunction);
            Particle particle;
            try {
                particle = Particle.BLOCK;
            } catch (NoSuchFieldError e) {
                particle = Particle.valueOf("BLOCK_CRACK");
            }
            this.withBlood(particle);
            this.withColor(Material.REDSTONE_BLOCK.name());
        }

        public Builder withFunction(@NotNull Function<LivingEntity, Double> damageFunction) {
            this.damageFunction = damageFunction;
            return this.self();
        }

        @NotNull
        public Builder withDamageType(@Nullable String damageType) {
            this.damageType = damageType;
            return this.self();
        }

        @NotNull
        public Builder withBlood(@NotNull Particle blood) {
            this.blood = blood;
            return this.self();
        }

        @NotNull
        public Builder withColor(@NotNull String color) {
            this.bloodColor = color;
            return this.self();
        }

        @Override
        @NotNull
        public BleedEffect build() {
            return new BleedEffect(this);
        }

        @Override
        @NotNull
        protected Builder self() {
            return this;
        }
    }
}
