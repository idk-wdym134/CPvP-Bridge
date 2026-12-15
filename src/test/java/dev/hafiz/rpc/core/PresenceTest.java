package dev.hafiz.rpc.core;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class PresenceTest {
    @Test void createsActivity(){
        var p=new Presence("Playing Singleplayer","1.19.2 | Overworld",1234);
        assertEquals("Playing Singleplayer",p.activity().get("details").getAsString());
        assertEquals(1234,p.activity().getAsJsonObject("timestamps").get("start").getAsLong());
    }
    @Test void sanitizesAndBoundsUtf8(){
        String text=Presence.clean("x\n"+"🚀".repeat(100));
        assertFalse(text.contains("\n"));
        assertTrue(text.getBytes(StandardCharsets.UTF_8).length<=128);
        assertFalse(text.endsWith("\uFFFD"));
    }
}
