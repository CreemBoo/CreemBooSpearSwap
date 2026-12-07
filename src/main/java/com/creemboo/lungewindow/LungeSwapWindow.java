package com.creemboo.lungewindow;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side only. When the allowed player swaps to a spear, their attack
 * cooldown is bypassed for WINDOW_TICKS ticks (vanilla effectively gives ~1),
 * so the Lunge jab is available for the whole window.
 */
public class LungeSwapWindow implements ModInitializer {

    /** Only this username gets the extended window. */
    public static final String ALLOWED_NAME = ".CreemBoo";

    /** Window length in ticks (20 ticks = 1 second). */
    public static final int WINDOW_TICKS = 40;

    /** Big attack-speed bonus so the spear cooldown is always "ready". */
    private static final double ATTACK_SPEED_BOOST = 1000.0;

    private static final Identifier MODIFIER_ID =
            Identifier.fromNamespaceAndPath("lungeswapwindow", "swap_window_boost");

    private static final class State {
        int lastSlot = -1;
        long expiresAtTick = -1;
    }

    private final Map<UUID, State> states = new HashMap<>();

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = server.getTickCount();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!ALLOWED_NAME.equals(player.getName().getString())) {
                    continue;
                }
                tickPlayer(player, now);
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            states.remove(handler.getPlayer().getUUID());
            removeBoost(handler.getPlayer());
        });
    }

    private void tickPlayer(ServerPlayer player, long now) {
        State state = states.computeIfAbsent(player.getUUID(), id -> new State());

        int slot = player.getInventory().getSelectedSlot();
        ItemStack held = player.getMainHandItem();
        boolean holdingSpear = held.is(ItemTags.SPEARS);

        if (slot != state.lastSlot) {
            state.lastSlot = slot;
            if (holdingSpear) {
                // Swapped onto a spear: open the window.
                state.expiresAtTick = now + WINDOW_TICKS;
                applyBoost(player);
            } else {
                // Swapped onto something else: close the window.
                state.expiresAtTick = -1;
                removeBoost(player);
            }
        }

        if (state.expiresAtTick != -1 && now >= state.expiresAtTick) {
            state.expiresAtTick = -1;
            removeBoost(player);
        }
    }

    private static void applyBoost(ServerPlayer player) {
        AttributeInstance attr = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attr == null) return;
        attr.removeModifier(MODIFIER_ID);
        attr.addTransientModifier(new AttributeModifier(
                MODIFIER_ID, ATTACK_SPEED_BOOST, AttributeModifier.Operation.ADD_VALUE));
    }

    private static void removeBoost(ServerPlayer player) {
        AttributeInstance attr = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attr != null) {
            attr.removeModifier(MODIFIER_ID);
        }
    }
}
