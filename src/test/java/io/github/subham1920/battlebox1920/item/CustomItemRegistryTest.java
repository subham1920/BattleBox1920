package io.github.subham1920.battlebox1920.item;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomItemRegistryTest {

    @Test
    void builtInSparksOrbsAndTimedOrbsHaveValidDefinitions() {
        CustomItemRegistry registry = new CustomItemRegistry();

        // Sparks (8 total)
        for (String sparkId : new String[]{
                "SPARK_SPEED", "SPARK_REGEN", "SPARK_INVISIBILITY",
                "SPARK_HEAL", "SPARK_SLOWNESS", "SPARK_WEAKNESS",
                "SPARK_LEVITATION", "SPARK_ABSORPTION"
        }) {
            CustomItemDefinition def = registry.find(sparkId).orElse(null);
            assertNotNull(def, "Missing spark: " + sparkId);
            assertEquals(CustomItemType.SPARK, def.type());
            assertTrue(def.isInstant());
            assertEquals(0, def.fuseTicks());
        }
        assertTrue(registry.find("SPARK_SLOWNESS").orElseThrow().offensiveLeftClick());
        assertTrue(registry.find("SPARK_LEVITATION").orElseThrow().offensiveLeftClick());
        assertFalse(registry.find("SPARK_SPEED").orElseThrow().offensiveLeftClick());
        assertFalse(registry.find("SPARK_ABSORPTION").orElseThrow().offensiveLeftClick());
        assertEquals("absorption", registry.find("spark_of_absorption").orElseThrow().effectKey());

        // Instant Orbs (10 total, plus friendly aliases)
        for (String orbId : new String[]{
                "ORB_SPEED", "ORB_HARMING", "ORB_HEALING", "ORB_REGEN",
                "ORB_GLOWING", "ORB_CLEANSING", "ORB_HOVERING",
                "ORB_POISON", "ORB_BLINDNESS", "ORB_SLOWNESS"
        }) {
            CustomItemDefinition def = registry.find(orbId).orElse(null);
            assertNotNull(def, "Missing orb: " + orbId);
            assertEquals(CustomItemType.ORB, def.type());
            assertTrue(def.isProjectile());
            assertTrue(def.radius() > 0.0, "Orb must have positive radius: " + orbId);
            assertEquals(0, def.fuseTicks());
        }
        assertEquals("ORB_SPEED", registry.find("orb_of_speed").orElseThrow().id());
        assertEquals("ORB_HOVERING", registry.find("orb_of_levitation").orElseThrow().id());
        assertEquals("ORB_HOVERING", registry.find("orb_of_hovering").orElseThrow().id());
        assertEquals("ORB_HARMING", registry.find("orb_of_harming").orElseThrow().id());
        assertEquals("ORB_POISON", registry.find("orb_of_poison").orElseThrow().id());
        assertEquals("ORB_BLINDNESS", registry.find("orb_of_blindness").orElseThrow().id());
        assertEquals("ORB_SLOWNESS", registry.find("orb_of_slowness").orElseThrow().id());
        assertEquals(TargetFilter.ALLIES_ONLY, registry.find("ORB_SPEED").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ALLIES_ONLY, registry.find("ORB_REGEN").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ALLIES_ONLY, registry.find("ORB_CLEANSING").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ALL, registry.find("ORB_HOVERING").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ENEMIES_ONLY, registry.find("ORB_GLOWING").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ENEMIES_ONLY, registry.find("ORB_POISON").orElseThrow().targetFilter());

        // Timed Orbs & Explosives (9 total)
        CustomItemDefinition timedHarming = registry.find("TIMED_ORB_HARMING").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedHarming.type());
        assertEquals(44, timedHarming.fuseTicks());
        assertEquals(3.5, timedHarming.radius());
        assertEquals(8.0, timedHarming.directAmount());

        CustomItemDefinition quickBlind = registry.find("QUICK_TIMED_ORB_BLINDNESS").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, quickBlind.type());
        assertEquals(20, quickBlind.fuseTicks());
        assertEquals(60, quickBlind.durationTicks());
        assertEquals("blindness", quickBlind.effectKey());
        assertEquals("QUICK_TIMED_ORB_BLINDNESS", registry.find("quick_blindness_orb").orElseThrow().id());

        CustomItemDefinition timedBlind = registry.find("TIMED_ORB_BLINDNESS").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedBlind.type());
        assertEquals(44, timedBlind.fuseTicks());
        assertEquals(80, timedBlind.durationTicks());
        assertEquals("blindness", timedBlind.effectKey());
        assertEquals("TIMED_ORB_BLINDNESS", registry.find("timed_orb_of_blindness").orElseThrow().id());

        CustomItemDefinition timedPoison = registry.find("TIMED_ORB_POISON").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedPoison.type());
        assertEquals(44, timedPoison.fuseTicks());
        assertEquals("poison", timedPoison.effectKey());

        CustomItemDefinition timedHover = registry.find("TIMED_ORB_HOVERING").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedHover.type());
        assertEquals(36, timedHover.fuseTicks());
        assertEquals("levitation", timedHover.effectKey());
        assertEquals(TargetFilter.ALL, timedHover.targetFilter());

        CustomItemDefinition timedHealing = registry.find("TIMED_ORB_HEALING").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedHealing.type());
        assertEquals(44, timedHealing.fuseTicks());
        assertEquals(TargetFilter.ALLIES_ONLY, timedHealing.targetFilter());
        assertEquals(ItemEffectKind.INSTANT_HEAL, timedHealing.effectKind());

        CustomItemDefinition timedRegen = registry.find("TIMED_ORB_REGEN").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedRegen.type());
        assertEquals(44, timedRegen.fuseTicks());
        assertEquals("regeneration", timedRegen.effectKey());
        assertEquals(TargetFilter.ALLIES_ONLY, timedRegen.targetFilter());

        CustomItemDefinition timedGlowing = registry.find("TIMED_ORB_GLOWING").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedGlowing.type());
        assertEquals(30, timedGlowing.fuseTicks());
        assertEquals("glowing", timedGlowing.effectKey());

        CustomItemDefinition tntBomb = registry.find("TNT_BOMB").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, tntBomb.type());
        assertEquals(Material.TNT, tntBomb.material());
        assertEquals(ItemEffectKind.EXPLOSIVE_BLAST, tntBomb.effectKind());
        assertEquals(7.0, tntBomb.directAmount());
        assertEquals(4.0, tntBomb.radius());
        assertEquals(36, tntBomb.fuseTicks());
        assertEquals(TargetFilter.ENEMIES_ONLY, tntBomb.targetFilter());
        assertEquals("TNT_BOMB", registry.find("throwable_tnt").orElseThrow().id());
    }

    @Test
    void everyBuiltInCustomItemUsesADistinctVanillaMaterial() {
        CustomItemRegistry registry = new CustomItemRegistry();
        Set<Material> seen = new HashSet<>();
        for (CustomItemDefinition def : registry.all()) {
            assertTrue(seen.add(def.material()),
                    () -> "Duplicate vanilla Material " + def.material() + " shared with " + def.id());
        }
        assertEquals(27, seen.size());
    }

    @Test
    void explosiveKnockbackPushesOutwardFromEpicenterAndHandlesZeroDistance() {
        Location center = new Location(null, 10.0, 64.0, 10.0);
        Vector pushEast = ItemEffectExecutor.computeKnockbackVector(center, new Location(null, 13.0, 64.0, 10.0));
        assertTrue(pushEast.getX() > 0.8);
        assertEquals(0.0, pushEast.getZ(), 1e-6);
        assertEquals(0.45, pushEast.getY(), 1e-6);

        Vector sameSpot = ItemEffectExecutor.computeKnockbackVector(center, new Location(null, 10.0, 66.0, 10.0));
        assertEquals(0.0, sameSpot.getX(), 1e-6);
        assertEquals(0.0, sameSpot.getZ(), 1e-6);
        assertEquals(0.45, sameSpot.getY(), 1e-6);
    }

    @Test
    void timedOrbAnchorOffsetsAlongHitBlockFace() {
        Location impact = new Location(null, 10.0, 64.0, 10.0);
        Location upOffset = TimedOrbManager.computeAnchoredLocation(impact, BlockFace.UP);
        assertEquals(10.0, upOffset.getX(), 1e-6);
        assertEquals(64.25, upOffset.getY(), 1e-6);
        assertEquals(10.0, upOffset.getZ(), 1e-6);

        Location northOffset = TimedOrbManager.computeAnchoredLocation(impact, BlockFace.NORTH);
        assertEquals(9.75, northOffset.getZ(), 1e-6);

        Location entityHit = TimedOrbManager.computeAnchoredLocation(impact, null);
        assertEquals(impact, entityHit);
    }

    @Test
    void combatContextEvaluatesTargetFiltersProperly() {
        UUID thrower = UUID.randomUUID();
        UUID teammate = UUID.randomUUID();
        UUID enemy = UUID.randomUUID();

        CombatContext context = new CombatContext() {
            @Override
            public boolean areTeammates(UUID first, UUID second) {
                return (first.equals(thrower) && second.equals(teammate))
                        || (first.equals(teammate) && second.equals(thrower));
            }

            @Override
            public String activeArenaId(org.bukkit.Location location) {
                return "test_arena";
            }
        };

        assertTrue(CombatContext.evaluateTargetFilter(thrower, thrower, true, TargetFilter.ALLIES_ONLY, context));
        assertTrue(CombatContext.evaluateTargetFilter(thrower, teammate, true, TargetFilter.ALLIES_ONLY, context));
        assertFalse(CombatContext.evaluateTargetFilter(thrower, enemy, true, TargetFilter.ALLIES_ONLY, context));

        assertFalse(CombatContext.evaluateTargetFilter(thrower, thrower, true, TargetFilter.ENEMIES_ONLY, context));
        assertFalse(CombatContext.evaluateTargetFilter(thrower, teammate, true, TargetFilter.ENEMIES_ONLY, context));
        assertTrue(CombatContext.evaluateTargetFilter(thrower, enemy, true, TargetFilter.ENEMIES_ONLY, context));

        assertTrue(CombatContext.evaluateTargetFilter(thrower, enemy, true, TargetFilter.ALL, context));
    }
}
