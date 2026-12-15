package dev.hafiz.rpc.core;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;

public record Presence(String details, String state, long startedAt) {
    public Presence {
        details = clean(details);
        state = clean(state);
    }
    public JsonObject activity() {
        JsonObject a = new JsonObject();
        a.addProperty("type", 0);
        if (!details.isBlank()) a.addProperty("details", details);
        if (!state.isBlank()) a.addProperty("state", state);
        if (startedAt > 0) {
            JsonObject t = new JsonObject();
            t.addProperty("start", startedAt);
            a.add("timestamps", t);
        }
        return a;
    }
    public static String clean(String input) {
        if (input == null) return "";
        String text = input.replaceAll("\\p{Cntrl}", " ").strip();
        StringBuilder out = new StringBuilder();
        int bytes = 0;
        for (int offset = 0; offset < text.length();) {
            int cp = text.codePointAt(offset);
            String ch = new String(Character.toChars(cp));
            int len = ch.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + len > 128) break;
            out.append(ch);
            bytes += len;
            offset += Character.charCount(cp);
        }
        return out.toString();
    }
}
