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

import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.util.Objects;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// Which fields are options: the fields of parent classes, static fields, ignored fields, the raw
/// config, and data types with one field and a constant.
@SuppressWarnings("unused")
class TestFields extends YamlTesting {

    // passed per call: changing the shared resolver's settings would leak into other tests
    private static Settings findParentFields() {
        return new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true);
    }

    private static Settings findStaticFields() {
        return new Settings().put(ACDefaultSettings.FIND_STATIC_FIELDS, true);
    }

    // <editor-fold desc="Parent classes">

    @Test
    void parentFieldsAreOptionsOnlyWithFindParentFields() {
        Assertions.assertEquals("bar: \"baz\"\n", dump(new Extended()));
        Assertions.assertEquals("""
            # Test comment foo

            bar: "baz"

            foo: 1
            """, dump(new Extended(), findParentFields()));
        Extended read = load(new Extended(), """
            foo: 2
            bar: "aaa"
            """, findParentFields());
        Assertions.assertEquals(2, read.foo);
        Assertions.assertEquals("aaa", read.bar);
    }

    @Test
    void aHiddenParentFieldIsNotAnOption() {
        // the hidden foo of Parent was written too, which failed with "Duplicate key 'foo'"
        Assertions.assertEquals("""
            # Test comment foo

            foo: "child"
            """, dump(new Hiding(), findParentFields()));
        Hiding read = load(new Hiding(), "foo: \"changed\"\n", findParentFields());
        Assertions.assertEquals("changed", read.foo);
        Assertions.assertEquals(1, ((Parent) read).foo);
    }

    // </editor-fold>

    // <editor-fold desc="Parent classes: subjects">

    @Comment("Test comment foo")
    static class Parent {

        int foo = 1;
    }

    static class Extended extends Parent {

        String bar = "baz";
    }

    static class Hiding extends Parent {

        String foo = "child";
    }

    // </editor-fold>

    // <editor-fold desc="Static fields">

    @Test
    void staticFieldsAreOptionsOnlyWithFindStaticFields() {
        Assertions.assertEquals("own: \"own\"\n", dump(new WithStatic()));
        Assertions.assertEquals("""
            counter: 5

            own: "own"
            """, dump(new WithStatic(), findStaticFields()));
        try {
            load(new WithStatic(), """
                counter: 9
                own: "x"
                """);
            Assertions.assertEquals(5, WithStatic.counter, "loaded without FIND_STATIC_FIELDS");
            load(new WithStatic(), """
                counter: 9
                own: "x"
                """, findStaticFields());
            Assertions.assertEquals(9, WithStatic.counter);
        } finally {
            WithStatic.counter = 5;
        }
    }

    @Test
    void aDataTypeWithOnlyAStaticFieldIsNotRead() {
        try {
            Assertions.assertThrows(IllegalArgumentException.class, () -> load(new WithOnlyStatic(), "holder: 9\n"));
            // the static field was set to 9 before
            Assertions.assertEquals(5, OnlyStatic.counter);
        } finally {
            OnlyStatic.counter = 5;
        }
    }

    @Test
    void aConstantDoesNotStopTheSingleFieldShortcut() {
        // written as a section before
        assertDump("port: 25565\n", new WithPort());
        // failed with "does not have exactly 1 field" before
        WithPort read = load(new WithPort(), "port: 8080\n");
        Assertions.assertEquals(8080, read.port.value);
    }

    @Test
    void anEmptyValueKeepsThePrimitiveFieldOfAOneFieldType() {
        // as a primitive field of an object does: setting it to null failed
        Assertions.assertEquals(Port.DEFAULT, load(new WithPort(), "port: ''\n").port.value);
    }

    // </editor-fold>

    // <editor-fold desc="Static fields: subjects">

    static class WithStatic {

        public static int counter = 5;
        public String own = "own";
    }

    /// Only a static field, so nothing to read or write without FIND_STATIC_FIELDS.
    static class OnlyStatic {

        static int counter = 5;

        public OnlyStatic() {}
    }

    static class WithOnlyStatic {

        OnlyStatic holder = new OnlyStatic();
    }

    /// One field and a constant: written and read as the field's value alone.
    static class Port {

        static final int DEFAULT = 25565;

        int value = DEFAULT;

        public Port() {}
    }

    static class WithPort {

        Port port = new Port();
    }

    // </editor-fold>

    // <editor-fold desc="Ignored fields and the raw config">

    @Test
    void ignoredFieldsAreNotOptions() {
        String written = assertDump("""
            # This is on the top

            # Hello my name is Ivan
            name: "Ivan"
            """, new WithIgnored());
        WithIgnored read = new WithIgnored();
        read.ignored = true;
        read.name = null;
        load(read, written);
        Assertions.assertEquals("Ivan", read.name);
        Assertions.assertTrue(read.ignored);
    }

    @Test
    void theRawConfigHoldsTheValuesRead() {
        WithRawConfig config = load(new WithRawConfig(), """
            foo: "bar"
            baz: 2.5
            """);
        Assertions.assertTrue(config.raw.has("foo"));
        Assertions.assertTrue(config.raw.has("baz"));
        Assertions.assertEquals(
                "bar", Objects.requireNonNull(config.raw.get("foo")).getAsString());
        Assertions.assertEquals("bar", config.foo);
        Assertions.assertEquals(2.5, config.baz);
    }

    @Test
    void theRawConfigHoldsTheValuesWritten() {
        WithRawConfig config = new WithRawConfig();
        dump(config);
        Assertions.assertNotNull(config.raw);
        Assertions.assertEquals(
                "asd", Objects.requireNonNull(config.raw.get("foo")).getAsString());
        Assertions.assertEquals(
                2.3, Objects.requireNonNull(config.raw.get("baz")).getAsDouble());
    }

    // </editor-fold>

    // <editor-fold desc="Ignored fields and the raw config: subjects">

    @Comment("This is on the top")
    static class WithIgnored {

        @Ignore
        private boolean ignored = false;

        @Comment("Hello my name is Ivan")
        private String name = "Ivan";
    }

    @SuppressWarnings("FieldMayBeFinal")
    static class WithRawConfig {

        private String foo = "asd";
        private double baz = 2.3;

        @RawConfig
        private DataObject raw;
    }

    // </editor-fold>

    // <editor-fold desc="Field names">

    @Test
    void classesAndFieldsChooseTheirNames() {
        Settings settings = findParentFields();
        String written = dump(new Named(), settings);
        Assertions.assertEquals(dump(new Explicit(), settings), written);
        Named read = new Named();
        read.server2Port = 0;
        read.maxHTTPConnections = 0;
        read.customKey = 0;
        read.chatLimit = 0;
        load(read, written, settings);
        Assertions.assertEquals(1, read.server2Port);
        Assertions.assertEquals(2, read.maxHTTPConnections);
        Assertions.assertEquals(3, read.customKey);
        Assertions.assertEquals(4, read.chatLimit);
    }

    // </editor-fold>

    // <editor-fold desc="Field names: subjects">

    @Key.Naming(Key.Naming.Style.SNAKE_CASE)
    static class NamedParent {

        int server2Port = 1;
    }

    @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    static class Named extends NamedParent {

        int maxHTTPConnections = 2;

        @Key("customName")
        int customKey = 3;

        @Key.Naming(Key.Naming.Style.DOTTED)
        int chatLimit = 4;
    }

    static class Explicit {

        @Key("max-http-connections")
        int connections = 2;

        @Key("customName")
        int key = 3;

        @Key("chat.limit")
        int limit = 4;

        @Key("server2_port")
        int port = 1;
    }

    // </editor-fold>
}
