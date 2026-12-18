import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.ToNumberPolicy;
import com.google.gson.stream.JsonReader;
import com.mrivanplays.annotationconfig.core.PropertyConfig;
import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.serialization.helpers.DurationSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import com.mrivanplays.annotationconfig.json.JsonConfig;
import com.mrivanplays.annotationconfig.toml.TomlConfig;
import com.mrivanplays.annotationconfig.yaml.YamlConfig;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Supplier;
import org.yaml.snakeyaml.Yaml;

/// Benchmark harness: `java Bench <format> <config> <dump|load|parser>` runs one benchmark (3 s
/// warm-up, 10 rounds of at least 100 ms) and prints `median-ns-per-op allocated-bytes-per-op
/// output-chars fastest-round-ns slowest-round-ns`. Compiled against the module jars of the
/// version measured; only API that 3.1.2 has too is used. The `annotated` config, which uses
/// `@Serializer` (3.2.0), is in `Annotated.java`, compiled only for the current version. The `custom`
/// config is in `custom/old/Custom.java` and `custom/cur/Custom.java`, one per custom annotation API.
public class Bench {

    static volatile Object sink;

    // <editor-fold desc="Configs">

    public static class Flat {
        @Comment("The server's name")
        public String name = "My server";

        public String motd = "Welcome to the server";
        public String host = "localhost";

        @Comment("The port to listen on")
        public int port = 25565;

        public int maxPlayers = 100;
        public int viewDistance = 10;
        public long seed = 1234567890123L;
        public double spawnX = 12.5;
        public double spawnZ = -40.25;
        public boolean pvp = true;
        public boolean whitelist = false;
        public String difficulty = "normal";
    }

    public static class Item {
        public String name = "item";
        public int amount = 1;
        public double price = 9.99;
        public boolean enabled = true;

        public Item() {}

        Item(int i) {
            this.name = "item-" + i;
            this.amount = i;
            this.price = i * 1.5;
            this.enabled = i % 2 == 0;
        }
    }

    public static class Nested {
        @Comment("The server's name")
        public String name = "My server";

        @Comment("Network settings")
        @ConfigObject
        public Network network = new Network();

        @Comment("World settings")
        @ConfigObject
        public World world = new World();

        public List<String> admins = List.of("alice", "bob", "carol", "dave");
        public List<Item> items = items(5);
        public Map<String, Integer> limits = map(10);

        public static class Network {
            @Comment("The port to listen on")
            public int port = 25565;

            public String host = "0.0.0.0";
            public int timeout = 30;
        }

        public static class World {
            public String name = "world";
            public long seed = 42L;

            @Comment("Spawn position")
            @ConfigObject
            public Spawn spawn = new Spawn();

            public static class Spawn {
                public double x = 0.5;
                public double y = 64.0;
                public double z = -0.5;
            }
        }
    }

    public static class Large {
        public List<Item> items = items(1000);
        public Map<String, Integer> counts = map(200);
        public int[] numbers = numbers(1000);
    }

    public static class Dotted {
        @Comment("The server's name")
        public String name = "My server";

        @Key("server.ip")
        public String ip = "127.0.0.1";

        @Comment("The port to listen on")
        @Key("server.port")
        public int port = 25565;

        @Key("server.motd")
        public String motd = "Welcome";

        @Key("limits.players.max")
        public int maxPlayers = 100;

        @Key("limits.players.min")
        public int minPlayers = 1;

        @Key("limits.view-distance")
        public int viewDistance = 10;

        @Key("world.name")
        public String world = "world";

        @Key("world.seed")
        public long seed = 1234567890123L;

        @Key("world.spawn.x")
        public double spawnX = 12.5;

        @Key("world.spawn.z")
        public double spawnZ = -40.25;

        @Key("world.pvp")
        public boolean pvp = true;
    }

    public enum Mode {
        SURVIVAL,
        CREATIVE,
        ADVENTURE,
        SPECTATOR
    }

    public record Spawn(String world, double x, double z, int radius) {}

    /// Validated values, enums and records, which the other configs don't have.
    public static class Validated {
        @Max(maxInt = 1000)
        public int maxPlayers = 100;

        public Mode mode = Mode.SURVIVAL;
        public List<Mode> modes = modes(20);
        public List<@Min(minInt = 0) @Max(maxInt = 1000) Integer> scores = scores(100);
        public Map<String, @OneOf({"low", "medium", "high"}) String> levels = levels(20);
        public List<@Matches("[a-z][a-z0-9_]*") String> names = names(20);
        public List<Spawn> spawns = spawns(20);
    }

    /// Written as `x,z` by [PointSerializer].
    public static final class Point {
        final int x;
        final int z;

        public Point(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    public static final class PointSerializer implements ContextFreeFieldTypeSerializer<Point> {
        @Override
        public Point deserializeSimple(DataObject data) {
            String text = data.getAsString();
            int comma = text.indexOf(',');
            return new Point(Integer.parseInt(text.substring(0, comma)), Integer.parseInt(text.substring(comma + 1)));
        }

        @Override
        public DataObject serializeSimple(Point value) {
            return new DataObject(value.x + "," + value.z);
        }
    }

    /// Written as a section of its world and two corners by [RegionSerializer].
    public static final class Region {
        final String world;
        final Point from;
        final Point to;

        public Region(String world, Point from, Point to) {
            this.world = world;
            this.from = from;
            this.to = to;
        }
    }

    public static final class RegionSerializer implements ContextFreeFieldTypeSerializer<Region> {
        private static final PointSerializer POINTS = new PointSerializer();

        @Override
        public Region deserializeSimple(DataObject data) {
            return new Region(
                    Objects.requireNonNull(data.get("world")).getAsString(),
                    POINTS.deserializeSimple(Objects.requireNonNull(data.get("from"))),
                    POINTS.deserializeSimple(Objects.requireNonNull(data.get("to"))));
        }

        @Override
        public DataObject serializeSimple(Region value) {
            DataObject data = new DataObject();
            data.put("world", value.world);
            data.put("from", POINTS.serializeSimple(value.from).getAsString());
            data.put("to", POINTS.serializeSimple(value.to).getAsString());
            return data;
        }
    }

    @Polymorphic
    public sealed interface Shape permits Circle {}

    public record Circle(int radius) implements Shape {}

    /// Values written by serializers registered in the `SerializerRegistry` (see [#register]), as
    /// most applications have them: text (`UUID`, `Point`), numbers (`Duration`), sections
    /// (`Region`), alone and in lists, plus polymorphic values and a map of text. `Annotated` is the
    /// same config with `@Serializer` instead, and writes the same text.
    public static class Serialized {
        @Comment("The owner of the server")
        public UUID owner = uuid(0);

        public Duration timeout = Duration.ofSeconds(30);
        public Duration cooldown = Duration.ofSeconds(300);
        public List<UUID> members = uuids(20);
        public List<Point> waypoints = points(20);

        @Comment("The protected area")
        public Region spawn = region(0);

        public List<Region> regions = regions(5);
        public List<Shape> shapes = shapes(10);
        public Map<String, String> markers = markers(20);
    }

    static void register() {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        registry.registerSerializer(UUID.class, new UuidToStringSerializer());
        registry.registerSerializer(Duration.class, new DurationSerializer(ChronoUnit.SECONDS));
        registry.registerSerializer(Point.class, new PointSerializer());
        registry.registerSerializer(Region.class, new RegionSerializer());
    }

    public static UUID uuid(int i) {
        return new UUID(0x1234_5678_9abc_def0L + i, 0x0fed_cba9_8765_4321L * (i + 1));
    }

    static List<UUID> uuids(int n) {
        List<UUID> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(uuid(i));
        }
        return list;
    }

    static List<Point> points(int n) {
        List<Point> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new Point(i * 16, -i * 8));
        }
        return list;
    }

    public static Region region(int i) {
        return new Region("world-" + i, new Point(-i * 100, -i * 50), new Point(i * 100 + 64, i * 50 + 64));
    }

    static List<Region> regions(int n) {
        List<Region> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(region(i));
        }
        return list;
    }

    static List<Shape> shapes(int n) {
        List<Shape> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new Circle(i + 1));
        }
        return list;
    }

    static Map<String, String> markers(int n) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            map.put("marker-" + i, i * 16 + "," + -i * 8);
        }
        return map;
    }

    static List<Item> items(int n) {
        List<Item> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new Item(i));
        }
        return list;
    }

    static Map<String, Integer> map(int n) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            map.put("key-" + i, i * 7);
        }
        return map;
    }

    static List<Mode> modes(int n) {
        List<Mode> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(Mode.values()[i % 4]);
        }
        return list;
    }

    static List<Integer> scores(int n) {
        List<Integer> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(i * 37 % 1000);
        }
        return list;
    }

    static Map<String, String> levels(int n) {
        String[] levels = {"low", "medium", "high"};
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            map.put("zone-" + i, levels[i % 3]);
        }
        return map;
    }

    static List<String> names(int n) {
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add("player_" + i);
        }
        return list;
    }

    static List<Spawn> spawns(int n) {
        List<Spawn> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new Spawn("world-" + i, i * 1.5, -i * 2.25, i % 8));
        }
        return list;
    }

    static int[] numbers(int n) {
        int[] numbers = new int[n];
        for (int i = 0; i < n; i++) {
            numbers[i] = i * 31 % 1000;
        }
        return numbers;
    }

    // </editor-fold>

    static ConfigResolver resolver(String format) {
        return switch (format) {
            case "properties" -> PropertyConfig.getConfigResolver();
            case "yaml" -> YamlConfig.getConfigResolver();
            case "json" -> JsonConfig.getConfigResolver();
            case "json5" -> JsonConfig.getJson5ConfigResolver();
            case "toml" -> TomlConfig.getConfigResolver();
            default -> throw new IllegalArgumentException(format);
        };
    }

    static Supplier<Object> config(String config) {
        return switch (config) {
            case "flat" -> Flat::new;
            case "nested" -> Nested::new;
            case "large" -> Large::new;
            case "dotted" -> Dotted::new;
            case "validated" -> Validated::new;
            case "serialized" -> Serialized::new;
            case "annotated" -> annotated();
            case "custom" -> custom();
            default -> throw new IllegalArgumentException(config);
        };
    }

    /// The `annotated` config, from `Annotated.java`: compiled only for the current version, so this
    /// class doesn't refer to it.
    @SuppressWarnings("unchecked")
    static Supplier<Object> annotated() {
        try {
            return (Supplier<Object>)
                    Class.forName("Annotated$Factory").getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The annotated config is only compiled for the current version", e);
        }
    }

    /// The `custom` config, from `custom/<version>/Custom.java`: each version has its own, with its
    /// own custom annotation API, so this class doesn't refer to it.
    @SuppressWarnings("unchecked")
    static Supplier<Object> custom() {
        try {
            return (Supplier<Object>)
                    Class.forName("Custom$Factory").getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The custom config is compiled by setup.sh", e);
        }
    }

    static String dump(ConfigResolver resolver, Object config) {
        StringWriter writer = new StringWriter();
        resolver.dump(config, writer);
        return writer.toString();
    }

    static Runnable parser(String format, String text) {
        Gson gson = new GsonBuilder()
                .setObjectToNumberStrategy(ToNumberPolicy.BIG_DECIMAL)
                .create();
        TomlMapper toml = new TomlMapper();
        // reused, as YamlHandler reuses its own: creating one is not parsing
        Yaml yaml = new Yaml();
        return switch (format) {
            case "properties" ->
                () -> {
                    Properties properties = new Properties();
                    try {
                        properties.load(new StringReader(text));
                    } catch (java.io.IOException e) {
                        throw new RuntimeException(e);
                    }
                    sink = properties;
                };
            case "yaml" -> () -> sink = yaml.load(text);
            case "json" -> () -> sink = gson.fromJson(text, Map.class);
            case "json5" ->
                () -> {
                    JsonReader reader = new JsonReader(new StringReader(text));
                    reader.setStrictness(Strictness.LENIENT);
                    sink = gson.fromJson(reader, Map.class);
                };
            case "toml" ->
                () -> {
                    try {
                        sink = toml.readValue(text, Map.class);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                };
            default -> throw new IllegalArgumentException(format);
        };
    }

    public static void main(String[] args) {
        String format = args[0];
        String configName = args[1];
        String operation = args[2];
        if (configName.equals("serialized")) {
            register();
        }
        ConfigResolver resolver = resolver(format);
        Supplier<Object> config = config(configName);
        Object defaults = config.get();
        String text = dump(resolver, defaults);
        if (operation.equals("print")) {
            // the text a benchmark reads, to compare the versions
            System.out.print(text);
            return;
        }
        Runnable op = switch (operation) {
            case "dump" -> () -> sink = dump(resolver, defaults);
            case "load" ->
                () -> {
                    Object read = config.get();
                    resolver.load(read, new StringReader(text));
                    sink = read;
                };
            case "parser" -> parser(format, text);
            default -> throw new IllegalArgumentException(operation);
        };

        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long warmupStart = System.nanoTime();
        long warmupEnd = warmupStart + 3_000_000_000L;
        long warmupOps = 0;
        long now;
        do {
            op.run();
            warmupOps++;
            now = System.nanoTime();
        } while (now < warmupEnd);
        // the clock is read once per batch of about 1 ms: reading it after every operation cost ~1% of
        // the fastest ones
        long batch = Math.max(1, warmupOps * 1_000_000L / (now - warmupStart));

        double[] rounds = new double[10];
        long allocated = 0;
        long ops = 0;
        for (int r = 0; r < rounds.length; r++) {
            long allocatedBefore = threads.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            long end = start + 100_000_000L;
            long n = 0;
            do {
                for (long i = 0; i < batch; i++) {
                    op.run();
                }
                n += batch;
                now = System.nanoTime();
            } while (now < end);
            allocated += threads.getCurrentThreadAllocatedBytes() - allocatedBefore;
            ops += n;
            rounds[r] = (double) (now - start) / n;
        }
        Arrays.sort(rounds);
        double median = (rounds[4] + rounds[5]) / 2;
        // median, allocation and output first: summary.sh reads them by position
        System.out.printf(
                java.util.Locale.ROOT,
                "%.1f %.0f %d %.1f %.1f%n",
                median,
                (double) allocated / ops,
                text.length(),
                rounds[0],
                rounds[rounds.length - 1]);
    }
}
