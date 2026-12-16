package io.github.subham1920.battlebox1920.item;

import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Shared runtime executor applying Spark, Orb, and Timed Orb effects with vanilla particles/sounds.
 */
public final class ItemEffectExecutor {

    private ItemEffectExecutor() {
    }

    public static void applySingleTarget(
            @NotNull CustomItemDefinition def,
            @NotNull LivingEntity target,
            @Nullable UUID sourceUuid,
            @Nullable Entity directCausingEntity
    ) {
        applySingleTarget(def, target, sourceUuid, directCausingEntity, CombatContext.DEFAULT);
    }

    public static void applySingleTarget(
            @NotNull CustomItemDefinition def,
            @NotNull LivingEntity target,
            @Nullable UUID sourceUuid,
            @Nullable Entity directCausingEntity,
            @NotNull CombatContext combatContext
    ) {
        applySingleTargetWithCenter(def, target, null, sourceUuid, directCausingEntity, combatContext);
    }

    private static void applySingleTargetWithCenter(
            @NotNull CustomItemDefinition def,
            @NotNull LivingEntity target,
            @Nullable Location epicenter,
            @Nullable UUID sourceUuid,
            @Nullable Entity directCausingEntity,
            @NotNull CombatContext combatContext
    ) {
        Objects.requireNonNull(def, "def");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(combatContext, "combatContext");

        switch (def.effectKind()) {
            case POTION_EFFECT -> {
                PotionEffectType effectType = resolvePotionEffectType(def.effectKey());
                if (effectType != null) {
                    target.addPotionEffect(new PotionEffect(effectType, Math.max(1, def.durationTicks()), Math.max(0, def.amplifier())));
                }
                if (def.targetFilter() == TargetFilter.ENEMIES_ONLY && sourceUuid != null) {
                    combatContext.recordDamage(target.getUniqueId(), sourceUuid);
                }
            }
            case INSTANT_DAMAGE -> {
                if (sourceUuid != null) {
                    combatContext.recordDamage(target.getUniqueId(), sourceUuid);
                }
                Entity causer = sourceUuid != null ? Bukkit.getEntity(sourceUuid) : directCausingEntity;
                target.damage(def.directAmount(), buildMagicDamageSource(directCausingEntity, causer));
            }
            case INSTANT_HEAL -> {
                AttributeInstance maxAttr = target.getAttribute(Attribute.MAX_HEALTH);
                double maxHealth = maxAttr != null ? maxAttr.getValue() : 20.0;
                double nextHealth = Math.min(maxHealth, target.getHealth() + def.directAmount());
                target.setHealth(nextHealth);
            }
            case CLEANSE_NEGATIVE -> {
                for (PotionEffect active : ListCopyHelper.copy(target.getActivePotionEffects())) {
                    if (active.getType().getCategory() == PotionEffectTypeCategory.HARMFUL) {
                        target.removePotionEffect(active.getType());
                    }
                }
            }
            case EXPLOSIVE_BLAST -> {
                if (sourceUuid != null) {
                    combatContext.recordDamage(target.getUniqueId(), sourceUuid);
                }
                Entity causer = sourceUuid != null ? Bukkit.getEntity(sourceUuid) : directCausingEntity;
                if (def.directAmount() > 0.0) {
                    target.damage(def.directAmount(), buildMagicDamageSource(directCausingEntity, causer));
                }
                Location origin = epicenter != null
                        ? epicenter
                        : (directCausingEntity != null ? directCausingEntity.getLocation() : target.getLocation());
                target.setVelocity(target.getVelocity().add(computeKnockbackVector(origin, target.getLocation())));
            }
        }
    }

    /**
     * Computes outward knockback away from an explosion epicenter without breaking arena blocks.
     */
    public static @NotNull Vector computeKnockbackVector(@NotNull Location epicenter, @NotNull Location targetLocation) {
        Objects.requireNonNull(epicenter, "epicenter");
        Objects.requireNonNull(targetLocation, "targetLocation");
        Vector delta = targetLocation.toVector().subtract(epicenter.toVector());
        delta.setY(0.0);
        Vector knockback = delta.lengthSquared() > 1.0e-4
                ? delta.normalize().multiply(0.85)
                : new Vector(0.0, 0.0, 0.0);
        knockback.setY(0.45);
        return knockback;
    }

    public static int triggerAreaOfEffect(
            @NotNull CustomItemDefinition def,
            @NotNull Location center,
            @Nullable UUID sourceUuid,
            @Nullable Entity directSource,
            @NotNull CombatContext combatContext
    ) {
        World world = center.getWorld();
        if (world == null) {
            return 0;
        }
        double radius = Math.max(0.5, def.radius());
        int hitCount = 0;
        for (Entity nearby : world.getNearbyEntities(center, radius, radius, radius)) {
            if (!(nearby instanceof LivingEntity living) || living instanceof ArmorStand) {
                continue;
            }
            if (living.getLocation().distanceSquared(center) > radius * radius) {
                continue;
            }
            if (!combatContext.canAffect(sourceUuid, living, def.targetFilter())) {
                continue;
            }
            applySingleTargetWithCenter(def, living, center, sourceUuid, directSource, combatContext);
            hitCount++;
        }

        spawnBurstVisuals(def, center);

        // Solo/sandbox testing feedback outside any active match
        if (sourceUuid != null && combatContext.activeArenaId(center) == null) {
            Player thrower = Bukkit.getPlayer(sourceUuid);
            if (thrower != null && thrower.isOnline()) {
                thrower.sendActionBar(SetupMessages.parse(
                        "<gray>[<aqua><item></aqua>] Hit <yellow><count></yellow> entity(ies)</gray>",
                        Placeholder.unparsed("item", def.id()),
                        Placeholder.unparsed("count", String.valueOf(hitCount))
                ));
            }
        }
        return hitCount;
    }

    public static void spawnBurstVisuals(@NotNull CustomItemDefinition def, @NotNull Location center) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        if (def.effectKind() == ItemEffectKind.EXPLOSIVE_BLAST) {
            world.spawnParticle(Particle.EXPLOSION_EMITTER, center.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.FLAME, center.clone().add(0, 0.4, 0), 24, 0.9, 0.4, 0.9, 0.08);
            world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 1.0f);
            return;
        }
        Particle.DustOptions dust = new Particle.DustOptions(def.particleColor(), 1.3f);
        double spread = def.radius() > 0 ? Math.max(0.6, def.radius() * 0.45) : 0.45;
        int count = def.radius() > 0 ? 36 : 18;
        world.spawnParticle(Particle.DUST, center.clone().add(0, 0.4, 0), count, spread, 0.35, spread, 0, dust);

        if (def.type() == CustomItemType.SPARK) {
            Sound sound = def.offensiveLeftClick() ? Sound.ENTITY_PHANTOM_BITE : Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
            world.playSound(center, sound, 1.0f, 1.35f);
        } else if (def.type() == CustomItemType.ORB) {
            world.playSound(center, Sound.ENTITY_SPLASH_POTION_BREAK, 1.0f, 1.05f);
        } else {
            world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.85f, 1.4f);
        }
    }

    /**
     * Builds a Paper {@link DamageSource} ensuring {@code directEntity} is always populated
     * whenever {@code causingEntity} is present (Paper rejects causing without direct).
     */
    public static @NotNull DamageSource buildMagicDamageSource(
            @Nullable Entity directCausingEntity,
            @Nullable Entity causer
    ) {
        Entity effectiveDirect = directCausingEntity != null ? directCausingEntity : causer;
        DamageSource.Builder builder = DamageSource.builder(DamageType.MAGIC);
        if (effectiveDirect != null) {
            builder.withDirectEntity(effectiveDirect);
        }
        if (causer != null && effectiveDirect != null) {
            builder.withCausingEntity(causer);
        }
        return builder.build();
    }

    private static @Nullable PotionEffectType resolvePotionEffectType(@Nullable String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        return RegistryAccess.registryAccess()
                .getRegistry(RegistryKey.MOB_EFFECT)
                .get(NamespacedKey.minecraft(key));
    }

    private static final class ListCopyHelper {
        private static java.util.List<PotionEffect> copy(java.util.Collection<PotionEffect> effects) {
            return java.util.List.copyOf(effects);
        }
    }
}
