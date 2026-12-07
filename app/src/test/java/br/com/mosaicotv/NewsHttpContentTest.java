package br.com.mosaicotv;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Unit tests for the content-type gate: raw.githubusercontent.com serves
 * published JSON as text/plain, so the body itself must prove it is JSON. */
public class NewsHttpContentTest {

    private static final String BODY = "{\"schema_version\":1}";

    @Test
    public void acceptsJsonContentType() {
        assertTrue(NewsHttpContent.isJsonPayload("application/json; charset=utf-8", BODY));
    }

    @Test
    public void acceptsTextPlainWithValidJsonObject() {
        assertTrue(NewsHttpContent.isJsonPayload("text/plain; charset=utf-8", "  " + BODY + "\n"));
    }

    @Test
    public void rejectsTextPlainHtmlErrorPage() {
        assertFalse(NewsHttpContent.isJsonPayload("text/plain; charset=utf-8",
                "<html><body>Not Found</body></html>"));
    }

    @Test
    public void rejectsTextPlainMalformedJson() {
        assertFalse(NewsHttpContent.isJsonPayload("text/plain", "{not json"));
    }

    @Test
    public void rejectsTextPlainJsonArray() {
        assertFalse(NewsHttpContent.isJsonPayload("text/plain", "[1, 2, 3]"));
    }

    @Test
    public void rejectsHtmlContentTypeEvenWithJsonBody() {
        assertFalse(NewsHttpContent.isJsonPayload("text/html; charset=utf-8", BODY));
    }

    @Test
    public void rejectsMissingContentType() {
        assertFalse(NewsHttpContent.isJsonPayload(null, BODY));
    }

    @Test
    public void rejectsNullBody() {
        assertFalse(NewsHttpContent.isJsonPayload("text/plain", null));
    }
}
