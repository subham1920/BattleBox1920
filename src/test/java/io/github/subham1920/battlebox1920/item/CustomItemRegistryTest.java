package io.github.subham1920.battlebox1920.item;

import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomItemRegistryTest {

    @Test
    void builtInSparksOrbsAndTimedOrbsHaveValidDefinitions() {
        CustomItemRegistry registry = new CustomItemRegistry();

        // Sparks
        for (String sparkId : new String[]{
                "SPARK_SPEED", "SPARK_REGEN", "SPARK_INVISIBILITY",
                "SPARK_HEAL", "SPARK_SLOWNESS", "SPARK_WEAKNESS", "SPARK_LEVITATION"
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

        // Orbs (plus friendly aliases)
        for (String orbId : new String[]{
                "ORB_SPEED", "ORB_HARMING", "ORB_HEALING", "ORB_REGEN",
                "ORB_GLOWING", "ORB_CLEANSING", "ORB_HOVERING"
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
        assertEquals("ORB_HARMING", registry.find("orb_of_harming").orElseThrow().id());
        assertEquals(TargetFilter.ALLIES_ONLY, registry.find("ORB_SPEED").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ALLIES_ONLY, registry.find("ORB_REGEN").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ALLIES_ONLY, registry.find("ORB_CLEANSING").orElseThrow().targetFilter());
        assertEquals(TargetFilter.ENEMIES_ONLY, registry.find("ORB_GLOWING").orElseThrow().targetFilter());

        // Timed Orbs
        CustomItemDefinition timedHarming = registry.find("TIMED_ORB_HARMING").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedHarming.type());
        assertEquals(44, timedHarming.fuseTicks());
        assertEquals(3.5, timedHarming.radius());
        assertEquals(12.0, timedHarming.directAmount());

        CustomItemDefinition quickBlind = registry.find("QUICK_TIMED_ORB_BLINDNESS").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, quickBlind.type());
        assertEquals(20, quickBlind.fuseTicks());
        assertEquals(60, quickBlind.durationTicks());
        assertEquals("blindness", quickBlind.effectKey());

        CustomItemDefinition timedPoison = registry.find("TIMED_ORB_POISON").orElseThrow();
        assertEquals(CustomItemType.TIMED_ORB, timedPoison.type());
        assertEquals(44, timedPoison.fuseTicks());
        assertEquals("poison", timedPoison.effectKey());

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
