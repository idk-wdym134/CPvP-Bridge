package net.fabricmc.loader.api;
import java.util.Optional;
public interface FabricLoader {
    static FabricLoader getInstance() { throw new UnsupportedOperationException("Compile-only signature"); }
    boolean isModLoaded(String id);
    Optional<ModContainer> getModContainer(String id);
}
