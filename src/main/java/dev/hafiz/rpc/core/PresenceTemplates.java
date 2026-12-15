package dev.hafiz.rpc.core;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Single-pass, bounded text templates. No scripting or external requests. */
public final class PresenceTemplates {
    private static final Pattern TOKEN = Pattern.compile("\\{([a-z]+)\\}");
    public static final int MAX_TEMPLATE = 256;
    private PresenceTemplates() {}

    public static final class Profile {
        public String details = "{activity}";
        public String state = "{context}";
        public Profile() {}
        public Profile(String details, String state) {
            this.details = normalize(details, "{activity}");
            this.state = normalize(state, "{context}");
        }
        public Profile copy() { return new Profile(details, state); }
    }
    private static String normalize(String s, String fallback) {
        if (s == null) return fallback;
        if (s.length() <= MAX_TEMPLATE) return s;
        int end = MAX_TEMPLATE;
        if (Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }
    public static String expand(String template, Map<String,String> values) {
        Matcher matcher = TOKEN.matcher(normalize(template, ""));
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            matcher.appendReplacement(result, Matcher.quoteReplacement(value == null ? matcher.group() : value));
        }
        matcher.appendTail(result);
        return Presence.clean(result.toString());
    }
    public static Presence create(Profile profile, Map<String,String> values, boolean timer, long started) {
        return new Presence(expand(profile.details, values), expand(profile.state, values), timer ? started : 0);
    }
}
