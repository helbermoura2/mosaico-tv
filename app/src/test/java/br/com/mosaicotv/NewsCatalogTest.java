package br.com.mosaicotv;

import org.json.JSONException;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Unit tests for the native news catalog parser (schema v1). */
public class NewsCatalogTest {

    private static final String CHANNEL =
            "{\"id\":\"AR:TN\",\"name\":\"TN\",\"country\":\"AR\",\"live_only\":true,"
            + "\"youtube_channel_id\":\"UC1234567890123456789012\","
            + "\"logo_url\":\"https://example.com/logo.png\","
            + "\"fallbacks\":[\"https://example.com/tn.m3u8\"]}";

    private static String catalog(String channels) {
        return "{\"schema_version\":1,\"channels\":[" + channels + "]}";
    }

    @Test
    public void parsesValidCatalogWithStableIdentity() throws JSONException {
        List<NewsCatalog.Entry> entries = NewsCatalog.parse(catalog(CHANNEL));
        assertEquals(1, entries.size());
        NewsCatalog.Entry entry = entries.get(0);
        assertEquals("AR:TN", entry.id);
        assertEquals("news:AR:TN", entry.stableKey());
        assertEquals("UC1234567890123456789012", entry.youtubeChannelId);
        assertEquals(Collections.singletonList("https://example.com/tn.m3u8"), entry.fallbacks);
    }

    @Test
    public void missingYouTubeIdentityBecomesEmpty() throws JSONException {
        String channel = "{\"id\":\"CL:CHV\",\"name\":\"CHV\",\"country\":\"CL\",\"live_only\":true,"
                + "\"logo_url\":\"https://example.com/logo.png\",\"fallbacks\":[]}";
        List<NewsCatalog.Entry> entries = NewsCatalog.parse(catalog(channel));
        assertEquals("", entries.get(0).youtubeChannelId);
        assertTrue(entries.get(0).fallbacks.isEmpty());
    }

    @Test(expected = JSONException.class)
    public void rejectsUnsupportedSchema() throws JSONException {
        NewsCatalog.parse("{\"schema_version\":2,\"channels\":[" + CHANNEL + "]}");
    }

    @Test(expected = JSONException.class)
    public void rejectsDuplicateId() throws JSONException {
        NewsCatalog.parse(catalog(CHANNEL + "," + CHANNEL));
    }

    @Test(expected = JSONException.class)
    public void rejectsNonLiveChannel() throws JSONException {
        NewsCatalog.parse(catalog(CHANNEL.replace("\"live_only\":true", "\"live_only\":false")));
    }

    @Test(expected = JSONException.class)
    public void rejectsIdOutsideItsCountry() throws JSONException {
        NewsCatalog.parse(catalog(CHANNEL.replace("\"AR:TN\"", "\"CL:TN\"")));
    }

    @Test(expected = JSONException.class)
    public void rejectsTooManyFallbacks() throws JSONException {
        StringBuilder fallbacks = new StringBuilder("\"fallbacks\":[");
        for (int i = 0; i < 9; i++) {
            if (i > 0) fallbacks.append(',');
            fallbacks.append("\"https://example.com/").append(i).append(".m3u8\"");
        }
        fallbacks.append(']');
        String channel = CHANNEL.replaceAll("\"fallbacks\":\\[[^]]*\\]", fallbacks.toString());
        NewsCatalog.parse(catalog(channel));
    }

    @Test
    public void dropsNonHttpsFallback() throws JSONException {
        String channel = CHANNEL.replace("https://example.com/tn.m3u8", "http://example.com/tn.m3u8");
        assertTrue(NewsCatalog.parse(catalog(channel)).get(0).fallbacks.isEmpty());
    }

    @Test(expected = JSONException.class)
    public void rejectsMalformedJson() throws JSONException {
        NewsCatalog.parse("{not json");
    }
}
