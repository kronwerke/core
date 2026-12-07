package de.kronwerke.core.perf;

import net.minecraft.world.level.GameRules;

/**
 * The water and lava source conversion game rules, read from the rule's value object instead
 * of looking the rule up by its key every time. Every flowing water block asks for the rule
 * for each side it might flow to; in the load test those lookups took a twentieth of the
 * server tick. The value object is the one /gamerule changes, so the answer is always current.
 */
public final class FluidRules {

    private record Held(GameRules rules, GameRules.BooleanValue value) {
    }

    private static volatile Held water;
    private static volatile Held lava;

    private FluidRules() {
    }

    public static boolean water(GameRules rules) {
        Held h = water;
        if (h == null || h.rules != rules) water = h = new Held(rules, rules.getRule(GameRules.RULE_WATER_SOURCE_CONVERSION));
        return h.value.get();
    }

    public static boolean lava(GameRules rules) {
        Held h = lava;
        if (h == null || h.rules != rules) lava = h = new Held(rules, rules.getRule(GameRules.RULE_LAVA_SOURCE_CONVERSION));
        return h.value.get();
    }
}
