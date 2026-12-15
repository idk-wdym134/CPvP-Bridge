package dev.hafiz.cpvp;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import java.util.logging.Logger;
import java.util.logging.Level;

/** Production-only bridge loader for Minecraft 1.19.2 intermediary names. */
public final class CPvPBridge implements ModInitializer {
    private static final Logger LOG = Logger.getLogger("CPvP Bridge");

    @Override public void onInitialize() {
        FabricLoader loader = FabricLoader.getInstance();
        Training.init();
        if (loader.isModLoaded("cpvp_amarite_bridge") || loader.isModLoaded("cpvp_invictus_bridge")) {
            throw new IllegalStateException("Remove both legacy CPvP Bridge JARs before installing CPvP Bridge.");
        }
        if (matches(loader, "amarite", "1.6.5-public+1.19.2")) {
            enable("Amarite", "dev.hafiz.cpvp.AmariteBridge");
        } else {
            LOG.info("Amarite integration skipped: expected Amarite 1.6.5-public+1.19.2.");
        }
        if (matches(loader, "diansu_prime", "1.0.1+1.19.2") && matches(loader, "elysium", "1.0.23+1.19.2")) {
            if (enable("Invictus", "dev.hafiz.cpvp.InvictusBridge")) PrimeCombat.init();
        } else {
            LOG.info("Invictus integration skipped: expected Diansu Prime 1.0.1+1.19.2 and Elysium 1.0.23+1.19.2.");
        }
    }

    private static boolean matches(FabricLoader loader, String id, String version) {
        return loader.getModContainer(id).map(mod -> version.equals(mod.getMetadata().getVersion().getFriendlyString())).orElse(false);
    }

    private static boolean enable(String name, String className) {
        try {
            ModInitializer module = Class.forName(className, true, CPvPBridge.class.getClassLoader())
                .asSubclass(ModInitializer.class).getDeclaredConstructor().newInstance();
            module.onInitialize();
            LOG.info(name + " integration registered.");
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LOG.log(Level.SEVERE, name + " integration initialization failed; check the mod versions and latest.log.", e);
            return false;
        }
    }
}
