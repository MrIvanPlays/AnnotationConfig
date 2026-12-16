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

package com.mrivanplays.annotationconfig.examples;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import com.mrivanplays.annotationconfig.yaml.YamlConfig;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.NonNull;

/// Values written by the serializers that [Serializer] names, without registering them: on a
/// field, on an element type, on a type's declaration, on a [ConfigObject] section, and with
/// [Polymorphic]. Run it to write the defaults to `examples/serializer-config.yaml`, or load that
/// file if it exists.
///
/// A serializer named by `@Serializer` is created with its empty constructor; one that takes
/// parameters, such as `DurationSerializer`, is registered in the `SerializerRegistry` instead.
public class ExampleSerializerConfig {

    static void main() {
        ExampleSerializerConfig config = new ExampleSerializerConfig();
        YamlConfig.getConfigResolver().loadOrDump(config, new File("examples/serializer-config.yaml"));

        // do stuff with config ...
    }

    // on the field: only this field's value is written by it
    @Comment("The player who owns the server")
    @Serializer(UuidToStringSerializer.class)
    public UUID owner = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");

    // on the element type: each element is written by it
    @Comment("The players who may build")
    public List<@Serializer(UuidToStringSerializer.class) UUID> builders = List.of(
            UUID.fromString("61699b2e-d327-4a01-9f1e-0ea8c3f06bc6"),
            UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6"));

    // Location's declaration names its serializer: every Location is written by it, wherever it is
    @Comment("Where players appear")
    public Location spawn = new Location("world", 0, 64, 0);

    @Comment("Places players can go to, by name")
    public Map<String, Location> warps = warps();

    // on a section: the serializer writes and reads the whole section, not each of its fields
    @Comment("The database the server keeps its data in")
    @ConfigObject
    @Serializer(Database.Url.class)
    public Database database = new Database("localhost", 3306, "server");

    // with @Polymorphic, the discriminator still names the implementation; MoneyReward's declaration
    // names a serializer, which writes the rest of its section
    @Comment("What players get for voting")
    public List<Reward> rewards = List.of(new ItemReward("diamond", 3), new MoneyReward(250));

    private static Map<String, Location> warps() {
        Map<String, Location> warps = new LinkedHashMap<>();
        warps.put("market", new Location("world", 120, 70, -45));
        warps.put("arena", new Location("world_nether", -30, 40, 88));
        return warps;
    }

    /// A position in a world, written as one line: `world, x, y, z`.
    @Serializer(Location.Line.class)
    public record Location(String world, int x, int y, int z) {

        static final class Line implements ContextFreeFieldTypeSerializer<Location> {

            // the empty constructor may be private
            private Line() {}

            @Override
            public Location deserializeSimple(@NonNull DataObject data) {
                String[] parts = data.getAsString().split(",\\s*");
                return new Location(
                        parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            }

            @Override
            public DataObject serializeSimple(@NonNull Location value) {
                return new DataObject(value.world() + ", " + value.x() + ", " + value.y() + ", " + value.z());
            }
        }
    }

    /// Where the database is: written as a section with its URL, instead of a key for each field.
    public static final class Database {

        final String host;
        final int port;
        final String name;

        Database(String host, int port, String name) {
            this.host = host;
            this.port = port;
            this.name = name;
        }

        static final class Url implements ContextFreeFieldTypeSerializer<Database> {

            @Override
            public Database deserializeSimple(@NonNull DataObject data) {
                // mysql://host:port/name
                String url = Objects.requireNonNull(data.get("url")).getAsString();
                String address = url.substring("mysql://".length());
                int colon = address.indexOf(':');
                int slash = address.indexOf('/');
                return new Database(
                        address.substring(0, colon),
                        Integer.parseInt(address.substring(colon + 1, slash)),
                        address.substring(slash + 1));
            }

            @Override
            public DataObject serializeSimple(@NonNull Database value) {
                DataObject data = new DataObject();
                data.put("url", "mysql://" + value.host + ":" + value.port + "/" + value.name);
                return data;
            }
        }
    }

    /// Written as a section whose `type` key names the implementation.
    @Polymorphic
    public sealed interface Reward permits ItemReward, MoneyReward {}

    /// Written field by field, by the default serializer.
    public record ItemReward(String item, int amount) implements Reward {}

    /// Written by its serializer, below the `type` key: `amount: 250 coins`.
    @Serializer(MoneyReward.Coins.class)
    public record MoneyReward(int coins) implements Reward {

        static final class Coins implements ContextFreeFieldTypeSerializer<MoneyReward> {

            @Override
            public MoneyReward deserializeSimple(@NonNull DataObject data) {
                String amount = Objects.requireNonNull(data.get("amount")).getAsString();
                return new MoneyReward(Integer.parseInt(amount.substring(0, amount.indexOf(' '))));
            }

            @Override
            public DataObject serializeSimple(@NonNull MoneyReward value) {
                DataObject data = new DataObject();
                data.put("amount", value.coins() + " coins");
                return data;
            }
        }
    }
}
