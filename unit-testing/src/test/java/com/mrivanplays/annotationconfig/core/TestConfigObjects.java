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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// `@ConfigObject` sections: missing options, names, the comments of parent classes and the fields
/// the compiler adds.
class TestConfigObjects extends YamlTesting {

    private static Settings findParents() {
        return new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true);
    }

    private static int occurrences(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }

    // <editor-fold desc="Config objects">

    @Test
    void missingOptionsOfASectionAreAdded(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.yml");
        RESOLVER.dump(new OlderSection(), file);
        NewerSection config = new NewerSection();
        RESOLVER.load(config, file, generateNewOptions());
        // the value in the file wins over the changed default, the missing option gets its default
        Assertions.assertEquals("foo", config.test.foo);
        Assertions.assertEquals("bar", config.test.bar);
        Assertions.assertEquals("""
            # Comments should also be kept!

            # This is test subject comment
            test:
              foo: "foo"
              bar: "bar"
            """, Files.readString(file));
    }

    @Test
    void aNullSectionIsNamedInTheError() {
        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.dumpToString(new NullSection()));
        Assertions.assertTrue(e.getMessage().contains("'section'"), e.getMessage());
    }

    @Test
    void aSingleValueIsNotReadAsASection() {
        // it was ignored, so the mistake in the file went unnoticed
        assertRejected(new ValuesForSections(), "limits: 5\n", "'limits': Can't read 5 as a ", "it needs a section");
        assertRejected(new ValuesForSections(), "limits: [1]\n", "'limits': Can't read [1] as a ");
        assertRejected(new ValuesForSections(), "limits: ''\n", "'limits': Can't read ");
        assertRejected(new ValuesForSections(), "size: 5\n", "'size': Can't read 5 as a ");
        assertRejected(new ValuesForSections(), "outer: {limits: 5}\n", "'outer.limits': Can't read 5 as a ");
        assertRejected(new ValuesForSections(), "area: {size: 5}\n", "'size': Can't read 5 as a ");
    }

    @Test
    void everySingleValueForASectionIsReported() {
        String message = Assertions.assertThrows(
                        IllegalArgumentException.class,
                        () -> load(
                                new ValuesForSections(),
                                "limits: 5\nsize: 6\n",
                                new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true)))
                .getMessage();
        Assertions.assertTrue(message.contains("Can't read 5 as a "), message);
        Assertions.assertTrue(message.contains("Can't read 6 as a "), message);
    }

    @Test
    void aSectionWithoutAValueKeepsItsValues() {
        ValuesForSections config = load(new ValuesForSections(), "limits:\nsize: ~\nouter: {}\n");
        Assertions.assertEquals(20, config.limits.players);
        Assertions.assertEquals(new Size(1), config.size);
        Assertions.assertEquals(20, config.outer.limits.players);
    }

    // </editor-fold>

    // <editor-fold desc="Config objects: subjects">

    public static class Limits {

        @Comment("players comment")
        public int players = 20;
    }

    @Comment("Comments should also be kept!")
    @SuppressWarnings({"unused", "FieldMayBeFinal"})
    static class OlderSection {

        @Comment("This is test subject comment")
        @ConfigObject
        private Test1 test = new Test1();

        static class Test1 {

            private String foo = "foo";
        }
    }

    // a newer version of OlderSection: the default of foo changed and the option bar was added
    @Comment("Comments should also be kept!")
    static class NewerSection {

        @Comment("This is test subject comment")
        @ConfigObject
        private Test2 test = new Test2();

        @SuppressWarnings("FieldMayBeFinal")
        static class Test2 {

            private String foo = "baz";
            private String bar = "bar";
        }
    }

    public static class NullSection {

        @ConfigObject
        public Limits section = null;
    }

    record Size(int width) {}

    record Area(@ConfigObject Size size) {}

    static class Outer {

        @ConfigObject
        Limits limits = new Limits();
    }

    static class ValuesForSections {

        @ConfigObject
        Limits limits = new Limits();

        @ConfigObject
        Size size = new Size(1);

        @ConfigObject
        Outer outer = new Outer();

        @ConfigObject
        Area area = new Area(new Size(2));
    }

    // </editor-fold>

    // <editor-fold desc="Naming">

    @Test
    void sectionsAndRecordsNameTheirOwnOptions() {
        NamedSections config = new NamedSections();
        String written = dump(config);
        Assertions.assertEquals(dump(new ExplicitSections()), written);
        config.gameServer.maxPlayers = 0;
        config.plainSection.maxPlayers = 0;
        config.spawnPoint = new NamedPoint(0, 0);
        config.homePoint = new NamedPoint(0, 0);
        load(config, written);
        Assertions.assertEquals(1, config.gameServer.maxPlayers);
        Assertions.assertEquals(2, config.plainSection.maxPlayers);
        Assertions.assertEquals(new NamedPoint(3, 4), config.spawnPoint);
        Assertions.assertEquals(new NamedPoint(5, 6), config.homePoint);
    }

    // </editor-fold>

    // <editor-fold desc="Naming: subjects">

    @Key.Naming(Key.Naming.Style.SNAKE_CASE)
    static class NamedSection {

        int maxPlayers = 1;
    }

    static class UnnamedSection {

        int maxPlayers = 2;
    }

    @Key.Naming(Key.Naming.Style.SNAKE_CASE)
    record NamedPoint(int blockX, int blockZ) {}

    @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    static class NamedSections {

        @ConfigObject
        NamedSection gameServer = new NamedSection();

        @ConfigObject
        UnnamedSection plainSection = new UnnamedSection();

        @ConfigObject
        NamedPoint spawnPoint = new NamedPoint(3, 4);

        // a value, not a section
        NamedPoint homePoint = new NamedPoint(5, 6);
    }

    @SuppressWarnings("unused")
    static class ExplicitSection {

        @Key("max_players")
        int players = 1;
    }

    record ExplicitPoint(
            @Key("block_x") int x, @Key("block_z") int z) {}

    @SuppressWarnings("unused")
    static class ExplicitSections {

        @ConfigObject
        @Key("game-server")
        ExplicitSection server = new ExplicitSection();

        @ConfigObject
        @Key("plain-section")
        UnnamedSection plain = new UnnamedSection();

        @ConfigObject
        @Key("spawn-point")
        ExplicitPoint spawn = new ExplicitPoint(3, 4);

        @Key("home-point")
        ExplicitPoint home = new ExplicitPoint(5, 6);
    }

    // </editor-fold>

    // <editor-fold desc="Parent classes">

    @Test
    void aSectionKeepsTheCommentsOfItsParentClass() {
        final String written = dump(new WithSection(), findParents());
        Assertions.assertEquals("""
            # parent comment
            # child comment
            section:
              childValue: 2
              parentValue: 1
            """, written);
        // the parent's comment used to be replaced by a second copy of the child's
        Assertions.assertEquals(1, occurrences(written, "child comment"), written);
        Assertions.assertEquals(1, occurrences(written, "parent comment"), written);
        WithSection read = new WithSection();
        read.section.parentValue = 0;
        load(read, written, findParents());
        Assertions.assertEquals(1, read.section.parentValue);
    }

    @Test
    void localClassesWithParentFields() {
        class LocalBase {

            public int a = 1;
        }

        class Local extends LocalBase {

            public int b = 2;
        }

        // local classes have no canonical name, which used to throw a NullPointerException
        String written = dump(new Local(), findParents());
        Local read = new Local();
        read.a = 0;
        read.b = 0;
        load(read, written, findParents());
        Assertions.assertEquals(1, read.a);
        Assertions.assertEquals(2, read.b);
    }

    // </editor-fold>

    // <editor-fold desc="Parent classes: subjects">

    @Comment("parent comment")
    public static class SectionParent {

        public int parentValue = 1;
    }

    @Comment("child comment")
    @SuppressWarnings("unused")
    public static class ChildOfParent extends SectionParent {

        public int childValue = 2;
    }

    public static class WithSection {

        @ConfigObject
        public ChildOfParent section = new ChildOfParent();
    }

    // </editor-fold>

    // <editor-fold desc="Synthetic fields">

    @Test
    void theOuterInstanceOfAnInnerSectionIsNoOption() {
        assertDump("""
            a: "y"

            inner:
              b: "x"
            """, new InnerSectionConfig());
        InnerSectionConfig config = new InnerSectionConfig();
        InnerSectionConfig.Inner inner = config.inner;
        load(config, """
            a: "read"
            inner:
              b: "read too"
            """);
        Assertions.assertSame(inner, config.inner);
        Assertions.assertEquals("read too", config.inner.b);
        Assertions.assertEquals("read", config.inner.outer());
    }

    @Test
    void theAssertionFlagIsNoOptionWithStaticFields() {
        Assertions.assertEquals(
                "c: \"z\"\n", dump(new AssertConfig(), new Settings().put(ACDefaultSettings.FIND_STATIC_FIELDS, true)));
    }

    // </editor-fold>

    // <editor-fold desc="Synthetic fields: subjects">

    static class InnerSectionConfig {

        String a = "y";

        @ConfigObject
        Inner inner = new Inner();

        // an inner class that uses its outer instance has the synthetic field this$0
        class Inner {

            String b = "x";

            String outer() {
                return a;
            }
        }
    }

    static class AssertConfig {

        String c = "z";

        // an assert statement adds the synthetic field $assertionsDisabled
        @SuppressWarnings("unused")
        void check() {
            assert c != null;
        }
    }

    // </editor-fold>
}
