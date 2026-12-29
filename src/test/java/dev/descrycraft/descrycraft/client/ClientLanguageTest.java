package dev.descrycraft.descrycraft.client;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Check the packaged translations without booting a game or requiring Mojang's font downloads. */
class ClientLanguageTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?([%s])");

    @Test
    void englishAndChineseHaveMatchingKeysAndArguments() throws IOException {
        var en = load("en_us");
        var zh = load("zh_cn");
        assertFalse(en.isEmpty());
        assertEquals(en.keySet(), zh.keySet());
        en.forEach((key, text) -> assertEquals(arguments(text), arguments(zh.get(key)), key));
    }

    private static Map<Integer, Integer> arguments(String text) {
        var args = new TreeMap<Integer, Integer>();
        int next = 1;
        var matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            if (matcher.group(2).equals("%")) continue;
            int index = matcher.group(1) == null ? next++ : Integer.parseInt(matcher.group(1));
            args.merge(index, 1, Integer::sum);
        }
        return args;
    }

    private static Map<String, String> load(String locale) throws IOException {
        var stream = ClientLanguageTest.class.getResourceAsStream("/assets/descrycraft/lang/" + locale + ".json");
        assertNotNull(stream, locale);
        try (var json = new JsonReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            var values = new TreeMap<String, String>();
            json.beginObject();
            while (json.hasNext()) {
                String key = json.nextName();
                assertEquals(JsonToken.STRING, json.peek(), key);
                String value = json.nextString();
                assertFalse(value.isBlank(), key);
                assertNull(values.put(key, value), "Duplicate translation in " + locale + " for " + key);
            }
            json.endObject();
            assertEquals(JsonToken.END_DOCUMENT, json.peek(), locale);
            return values;
        }
    }
}
