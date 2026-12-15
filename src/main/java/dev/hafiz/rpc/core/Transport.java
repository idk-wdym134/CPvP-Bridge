package dev.hafiz.rpc.core;

import java.io.IOException;

public interface Transport extends AutoCloseable {
    void update(Presence presence) throws IOException;
    void clear() throws IOException;
    @Override void close() throws IOException;
}
