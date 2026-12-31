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

package com.mrivanplays.annotationconfig.scenarios.sections;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// Sections in every format that has them: config objects, sections in sections and dotted keys, which
/// are nested in every format.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_SECTIONS)
class TestSections extends Scenario {

    TestSections(Format format) {
        super(format, "sections");
    }

    // <editor-fold desc="Config objects">

    @Test
    void configObjectsAreNestedSections() {
        final String written = assertDump("config-objects", new Sections());
        Sections read = new Sections();
        read.name = null;
        read.second.host = null;
        read.second.limits.players = 0;
        loadText(read, written);
        Assertions.assertEquals("Ivan", read.name);
        Assertions.assertEquals("localhost", read.second.host);
        Assertions.assertEquals(20, read.second.limits.players);
    }

    // </editor-fold>

    // <editor-fold desc="Dotted keys">

    @Test
    void dottedKeysSharingTheirParentsShareTheirSection() {
        // only "y" was written before
        final String written = assertDump("deep-dotted-keys", new DeepDottedKeys());
        DeepDottedKeys read = new DeepDottedKeys();
        read.x = 0;
        read.y = 0;
        loadText(read, written);
        Assertions.assertEquals(1, read.x);
        Assertions.assertEquals(2, read.y);
        DeepDottedKeys config = load(new DeepDottedKeys(), "deep-dotted-keys-read");
        Assertions.assertEquals(10, config.x);
        Assertions.assertEquals(20, config.y);
    }

    @Test
    void aDottedKeyJoinsTheConfigObjectWithItsFirstPart() {
        final String written = assertDump("dotted-key-joins-section", new JoiningDottedKeys());
        JoiningDottedKeys read = new JoiningDottedKeys();
        read.ip = null;
        read.port = 0;
        read.max = 0;
        read.server.players = 0;
        loadText(read, written);
        Assertions.assertEquals("localhost", read.ip);
        Assertions.assertEquals(25565, read.port);
        Assertions.assertEquals(100, read.max);
        Assertions.assertEquals(20, read.server.players);
    }

    @Test
    void dottedNamesInSectionsAreNestedAndInRecordsNot() {
        // a record component's dotted key is written as one key, as with a dotted @Key
        final String written = assertDump("dotted-names", new DottedNames());
        DottedNames read = new DottedNames();
        read.chatLimits.maxLength = 0;
        read.spawnPoint = new Spawn(0, 0);
        loadText(read, written);
        Assertions.assertEquals(256, read.chatLimits.maxLength);
        Assertions.assertEquals(new Spawn(1, 2), read.spawnPoint);
        DottedNames config = load(new DottedNames(), "dotted-names-read");
        Assertions.assertEquals(100, config.chatLimits.maxLength);
        Assertions.assertEquals(new Spawn(-5, 7), config.spawnPoint);
    }

    @Test
    void dottedKeysInRecordSectionsAreNested() {
        // they were written nested, but read as one key, so the values in the file were ignored
        final String written = assertDump("dotted-keys-in-records", new RecordSections());
        RecordSections read = new RecordSections();
        read.spawn = new Area(0, new Inner(0), new InnerObject(0));
        read.shape = new Circle(0, new Dot(0));
        loadText(read, written);
        Assertions.assertEquals(1, read.spawn.maxPlayers);
        Assertions.assertEquals(new Inner(2), read.spawn.inner);
        Assertions.assertEquals(3, read.spawn.object.depth);
        Assertions.assertEquals(new Circle(4, new Dot(5)), read.shape);
    }

    @Test
    void theSchemaNestsDottedKeysOfRecordSections() {
        Map<?, ?> properties = (Map<?, ?>) Objects.requireNonNull(
                this.resolver.schema(new RecordSections()).asMap().get("properties"));
        Map<?, ?> spawn = (Map<?, ?>) ((Map<?, ?>) properties.get("spawn")).get("properties");
        Assertions.assertEquals(Set.of("max", "inner", "object"), spawn.keySet());
        List<?> shapes = (List<?>) ((Map<?, ?>) properties.get("shape")).get("anyOf");
        Map<?, ?> circle = (Map<?, ?>) ((Map<?, ?>) shapes.getFirst()).get("properties");
        Assertions.assertEquals(Set.of("type", "size", "center"), circle.keySet());
    }

    @Test
    void aSectionWithADottedKeyIsNested() {
        // written as one key "server.limits" before, which only TOML read back
        final String written = assertDump("dotted-section", new DottedSection());
        DottedSection read = new DottedSection();
        read.limits.maxLength = 0;
        read.name = null;
        loadText(read, written);
        Assertions.assertEquals(256, read.limits.maxLength);
        Assertions.assertEquals("lobby", read.name);
        DottedSection config = load(new DottedSection(), "dotted-section-read");
        Assertions.assertEquals(64, config.limits.maxLength);
        Assertions.assertEquals("hub", config.name);
    }

    // </editor-fold>

    // <editor-fold desc="Config objects: subjects">

    @Comment("Class comment")
    static class Sections {

        @Comment("Section comment")
        @ConfigObject
        public Server server = new Server();

        @ConfigObject
        public Server second = new Server();

        @Comment("Plain field comment")
        public String name = "Ivan";
    }

    @Comment("Server class comment")
    public static class Server {

        @Comment("ip comment")
        @Key("ip")
        public String host = "localhost";

        public int port = 25565;

        @ConfigObject
        public Limits limits = new Limits();
    }

    public static class Limits {

        @Comment("players comment")
        public int players = 20;
    }

    // </editor-fold>

    // <editor-fold desc="Dotted keys: subjects">

    static class DeepDottedKeys {

        @Key("a.b.c.d.x")
        int x = 1;

        @Key("a.b.c.d.y")
        int y = 2;
    }

    static class JoiningDottedKeys {

        public String name = "Ivan";

        @Comment("ip comment")
        @Key("server.ip")
        public String ip = "localhost";

        @ConfigObject
        public Limits server = new Limits();

        @Key("other.port")
        public int port = 25565;

        @Key("limits.players.max")
        public int max = 100;
    }

    @Key.Naming(Key.Naming.Style.DOTTED)
    record Spawn(int posX, @Key("posZ") int posZ) {}

    @Key.Naming(Key.Naming.Style.DOTTED)
    static class DottedNames {

        @ConfigObject
        public ChatLimits chatLimits = new ChatLimits();

        public Spawn spawnPoint = new Spawn(1, 2);
    }

    @Key.Naming(Key.Naming.Style.DOTTED)
    static class ChatLimits {

        @Comment("Length comment")
        public int maxLength = 256;
    }

    static class DottedSection {

        @Comment("Limits comment")
        @Key("server.limits")
        @ConfigObject
        public ChatLimits limits = new ChatLimits();

        @Key("server.name")
        public String name = "lobby";
    }

    record Area(
            @Key("max.players") int maxPlayers,
            @ConfigObject Inner inner,
            @ConfigObject InnerObject object) {}

    record Inner(@Key("a.b") int value) {}

    static class InnerObject {

        @Key("c.d")
        int depth;

        @SuppressWarnings("unused") // creates the object when the record holds none
        InnerObject() {}

        InnerObject(int depth) {
            this.depth = depth;
        }
    }

    @Polymorphic
    sealed interface Shape permits Circle, Dot {}

    record Circle(@Key("size.radius") int radius, Shape center) implements Shape {}

    record Dot(@Key("size.width") int width) implements Shape {}

    static class RecordSections {

        @ConfigObject
        Area spawn = new Area(1, new Inner(2), new InnerObject(3));

        Shape shape = new Circle(4, new Dot(5));
    }

    // </editor-fold>
}
