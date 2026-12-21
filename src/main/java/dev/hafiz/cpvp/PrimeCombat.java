package dev.hafiz.cpvp;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import java.lang.reflect.Method;
import java.util.logging.Logger;
import java.util.logging.Level;

/** Native Elysium Ghastly callback; no fabricated client packets. */
final class PrimeCombat {
    private static final Logger LOG = Logger.getLogger("CPvP Prime Combat");
    private static final String READY = "cp7_cheiro_ready", FIRE = "cp7_ghastly";
    private static Item cheiro;
    private static Object ghastly;
    private static Method overheated, airblast;
    private static Class<?> fake;
    private static boolean failed;

    static void init() {
        try {
            Class<?> elysium = Class.forName("com.williambl.elysium.Elysium");
            cheiro = (Item) elysium.getField("CHEIROSIPHON").get(null);
            ghastly = elysium.getField("GHASTLY_ENCHANTMENT").get(null);
            overheated = cheiro.getClass().getMethod("isOverheated", PlayerEntity.class);
            airblast = ghastly.getClass().getMethod("handleAirblast", LivingEntity.class, ItemStack.class);
            fake = Class.forName("carpet.patches.EntityPlayerMPFake");
            ServerTickEvents.END_SERVER_TICK.register(PrimeCombat::tick);
            LOG.info("Native Cheirosiphon/Ghastly hook registered.");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.log(Level.WARNING, "Cheirosiphon integration unavailable; other abilities are unaffected.", e);
        }
    }

    private static void tick(MinecraftServer server) {
        // Iterate the existing player list: avoid building a stream/list on every server tick.
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!Training.owned(p) || !fake.isInstance(p) || !p.getScoreboardTags().contains("cp6_prime_bot")) continue;
            boolean active = p.isAlive() && p.getScoreboardTags().contains("cp6_form")
                && p.getScoreboardTags().contains("cp6_abilities")
                && !p.getScoreboardTags().contains("cp6_remove")
                && !p.getScoreboardTags().contains("cp6_error");
            boolean requested = p.getScoreboardTags().contains(FIRE);
            if (requested) p.removeScoreboardTag(FIRE);
            if (failed || !active) {p.removeScoreboardTag(READY);continue;}
            try {
                ItemStack slot = p.getInventory().getStack(1);
                boolean ready = slot.isOf(cheiro) && !p.getItemCooldownManager().isCoolingDown(cheiro)
                    && !Boolean.TRUE.equals(overheated.invoke(cheiro, p));
                if (ready) p.addScoreboardTag(READY); else p.removeScoreboardTag(READY);
                if (!requested || !ready || !p.getMainHandStack().isOf(cheiro) || p.isUsingItem()) continue;
                airblast.invoke(ghastly, p, p.getMainHandStack());
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                p.removeScoreboardTag(READY);
                failed = true;
                LOG.log(Level.WARNING, "Disabling Cheirosiphon hook after runtime failure.", e);
            }
        }
    }
}
