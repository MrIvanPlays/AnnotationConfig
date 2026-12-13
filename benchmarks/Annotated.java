import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.helpers.DurationSerializer;
import com.mrivanplays.annotationconfig.core.serialization.helpers.UuidToStringSerializer;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/// `Bench.Serialized` with `@Serializer` (3.2.0) where its values' types are used and declared,
/// instead of registered serializers: it writes the same text. Its markers are `Point`s, written
/// by the serializer their declaration names, where `Bench.Serialized` holds them as text; its
/// circles are written by the serializer their declaration names, below the discriminator, where
/// `Bench.Serialized`'s are written field by field. Compiled only for the current version.
public class Annotated {

    @Comment("The owner of the server")
    @Serializer(UuidToStringSerializer.class)
    public UUID owner = Bench.uuid(0);

    @Serializer(Seconds.class)
    public Duration timeout = Duration.ofSeconds(30);

    @Serializer(Seconds.class)
    public Duration cooldown = Duration.ofSeconds(300);

    public List<@Serializer(UuidToStringSerializer.class) UUID> members = uuids(20);
    public List<Point> waypoints = points(20);

    @Comment("The protected area")
    @Serializer(Bench.RegionSerializer.class)
    public Bench.Region spawn = Bench.region(0);

    public List<Bench.@Serializer(Bench.RegionSerializer.class) Region> regions = regions(5);
    public List<Shape> shapes = shapes(10);
    public Map<String, Point> markers = markers(20);

    /// Creates the config for `Bench`, which can't refer to this class.
    public static final class Factory implements Supplier<Object> {
        @Override
        public Object get() {
            return new Annotated();
        }
    }

    /// `DurationSerializer` takes its unit, so it can't be named by `@Serializer`.
    public static final class Seconds implements ContextFreeFieldTypeSerializer<Duration> {
        private static final DurationSerializer SECONDS = new DurationSerializer(ChronoUnit.SECONDS);

        @Override
        public Duration deserializeSimple(DataObject data) {
            return SECONDS.deserializeSimple(data);
        }

        @Override
        public DataObject serializeSimple(Duration value) {
            return SECONDS.serializeSimple(value);
        }
    }

    /// `Bench.Point`, with its serializer on its declaration.
    @Serializer(Point.Text.class)
    public static final class Point {
        final int x;
        final int z;

        Point(int x, int z) {
            this.x = x;
            this.z = z;
        }

        public static final class Text implements ContextFreeFieldTypeSerializer<Point> {
            @Override
            public Point deserializeSimple(DataObject data) {
                String text = data.getAsString();
                int comma = text.indexOf(',');
                return new Point(
                        Integer.parseInt(text.substring(0, comma)), Integer.parseInt(text.substring(comma + 1)));
            }

            @Override
            public DataObject serializeSimple(Point value) {
                return new DataObject(value.x + "," + value.z);
            }
        }
    }

    @Polymorphic
    public sealed interface Shape permits Circle {}

    /// `Bench.Circle`, with its serializer on its declaration: it writes what the default serializer
    /// writes for `Bench.Circle`.
    @Serializer(Circle.Radius.class)
    public record Circle(int radius) implements Shape {

        public static final class Radius implements ContextFreeFieldTypeSerializer<Circle> {
            @Override
            public Circle deserializeSimple(DataObject data) {
                return new Circle(Objects.requireNonNull(data.get("radius")).getAsInt());
            }

            @Override
            public DataObject serializeSimple(Circle value) {
                DataObject data = new DataObject();
                data.put("radius", value.radius());
                return data;
            }
        }
    }

    static List<UUID> uuids(int n) {
        List<UUID> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(Bench.uuid(i));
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

    static List<Bench.Region> regions(int n) {
        List<Bench.Region> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(Bench.region(i));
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

    static Map<String, Point> markers(int n) {
        Map<String, Point> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            map.put("marker-" + i, new Point(i * 16, -i * 8));
        }
        return map;
    }
}
