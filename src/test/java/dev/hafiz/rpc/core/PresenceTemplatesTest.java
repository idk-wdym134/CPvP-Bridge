package dev.hafiz.rpc.core;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class PresenceTemplatesTest {
    @Test void defaultPreservesAlpha2(){
        var p=PresenceTemplates.create(new PresenceTemplates.Profile(),
            Map.of("activity","Playing Singleplayer","context","1.19.2 | Overworld"),true,1234);
        assertEquals(new Presence("Playing Singleplayer","1.19.2 | Overworld",1234),p);
    }
    @Test void customTextAndTimer(){
        var p=PresenceTemplates.create(new PresenceTemplates.Profile("Training in {dimension}","{version} | {mode}"),
            Map.of("dimension","Nether","version","1.19.2","mode","Singleplayer"),false,1234);
        assertEquals("Training in Nether",p.details());
        assertEquals("1.19.2 | Singleplayer",p.state());
        assertEquals(0,p.startedAt());
    }
    @Test void expansionIsSinglePassAndLiteral(){
        assertEquals("{mode} $5 {unknown}",PresenceTemplates.expand("{player} {unknown}",Map.of("player","{mode} $5","mode","Private")));
    }
    @Test void copyMigratesNullsButAllowsEmpty(){
        var p=new PresenceTemplates.Profile(null,"");
        assertEquals("{activity}",p.copy().details);
        assertEquals("",p.copy().state);
    }
    @Test void outputBounded(){
        assertTrue(PresenceTemplates.expand("{player}",Map.of("player","\uD83D\uDE80".repeat(100))).getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=128);
    }
}
