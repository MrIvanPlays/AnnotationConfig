/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UriToStringSerializer;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/// The serializer called directly, with and without a predicate for the scheme, and registered by this
/// class for [URI], which no other test class uses, without one.
class TestUriToStringSerializer extends YamlTesting {

    private static final UriToStringSerializer WEB = new UriToStringSerializer(Set.of("http", "https")::contains);

    private static final URI SITE = URI.create("https://example.com/path?query=1#top");

    private static final URI RELATIVE = URI.create("docs/index.html");

    private static final URI MAIL = URI.create("mailto:admin@example.com");

    @BeforeAll
    static void registerSerializer() {
        SerializerRegistry.INSTANCE.registerSerializer(URI.class, new UriToStringSerializer());
    }

    @AfterAll
    static void unregisterSerializer() {
        SerializerRegistry.INSTANCE.unregisterSerializer(URI.class);
    }

    private static String rejection(UriToStringSerializer serializer, String text) {
        return Assertions.assertThrows(
                        IllegalArgumentException.class, () -> serializer.deserializeSimple(new DataObject(text)))
                .getMessage();
    }

    @Test
    void surroundingSpacesAreIgnored() {
        Assertions.assertEquals(
                URI.create("https://example.com"),
                new UriToStringSerializer().deserializeSimple(new DataObject("  https://example.com ")));
    }

    @Test
    void withoutAPredicateRelativeUrisAreRead() {
        Assertions.assertEquals(
                URI.create("docs/index.html"),
                new UriToStringSerializer().deserializeSimple(new DataObject("docs/index.html")));
    }

    @Test
    void anAllowedSchemeIsReadIgnoringCase() {
        Assertions.assertEquals(
                URI.create("HTTPS://example.com"), WEB.deserializeSimple(new DataObject("HTTPS://example.com")));
    }

    @Test
    void aSchemeThePredicateRejectsFails() {
        String message = rejection(WEB, "ftp://example.com");
        Assertions.assertTrue(message.contains("'ftp://example.com'"), message);
        Assertions.assertTrue(message.contains("'ftp' is not allowed"), message);
    }

    @Test
    void withAPredicateAUriWithoutASchemeFails() {
        // Set#contains throws on null, so the predicate must not get one
        String message = rejection(WEB, "example.com/path");
        Assertions.assertTrue(message.contains("expected a scheme, such as https://"), message);
    }

    @Test
    void withoutExamplesARejectedSchemeNamesNoOther() {
        // an example could name a scheme the predicate rejects too
        String message = rejection(new UriToStringSerializer("mailto"::equals), "https://example.com");
        Assertions.assertTrue(message.endsWith("the scheme 'https' is not allowed"), message);
    }

    @Test
    void theExamplesAreNamedInTheErrors() {
        UriToStringSerializer mail = new UriToStringSerializer("mailto"::equals, "mailto:");
        Assertions.assertTrue(
                rejection(mail, "https://example.com").endsWith("is not allowed; expected mailto:"),
                rejection(mail, "https://example.com"));
        Assertions.assertTrue(
                rejection(mail, "example.com").endsWith("expected a scheme, such as mailto:"),
                rejection(mail, "example.com"));
        Assertions.assertEquals(
                URI.create("mailto:admin@example.com"),
                mail.deserializeSimple(new DataObject("mailto:admin@example.com")));
    }

    @Test
    void textThatIsNotAUriFails() {
        String message = rejection(new UriToStringSerializer(), "http://exa mple.com");
        Assertions.assertTrue(message.startsWith("Invalid URI 'http://exa mple.com': "), message);
    }

    @Test
    void anEmptyValueIsNoValue() {
        Assertions.assertNull(WEB.deserializeSimple(new DataObject("  ")));
    }

    // <editor-fold desc="In a config">

    @Test
    void urisAreWrittenAsTextAndReadBack() {
        final String written = assertDump("uri: \"https://example.com/path?query=1#top\"\n", new Uris());
        Uris read = new Uris();
        read.uri = null;
        load(read, written);
        Assertions.assertEquals(SITE, read.uri);
    }

    @Test
    void urisInListsAndRecordsAreWrittenAsTextAndReadBack() {
        final String written = assertDump("""
            list:
              - "https://example.com/path?query=1#top"
              - "docs/index.html"

            link:
              name: "contact"
              uri: "mailto:admin@example.com"
            """, new Elements());
        Elements read = new Elements();
        read.list = null;
        read.link = null;
        load(read, written);
        Assertions.assertEquals(List.of(SITE, RELATIVE), read.list);
        Assertions.assertEquals(new Link("contact", MAIL), read.link);
    }

    // </editor-fold>

    // <editor-fold desc="In a config: subjects">

    static class Uris {

        public URI uri = SITE;
    }

    record Link(String name, URI uri) {}

    static class Elements {

        public List<URI> list = List.of(SITE, RELATIVE);
        public Link link = new Link("contact", MAIL);
    }

    // </editor-fold>
}
