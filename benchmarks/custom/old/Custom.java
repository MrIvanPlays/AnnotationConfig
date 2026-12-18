import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationValidator;
import com.mrivanplays.annotationconfig.core.annotations.custom.CustomAnnotationRegistry;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResponse;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/// Options checked by custom annotations, with 3.1.2's `CustomAnnotationRegistry` and its
/// validators. `custom/cur/Custom.java` is the same config with the annotation rules of 3.2.0, and
/// writes the same text. Compiled only for the baseline.
public class Custom {

    @Positive
    public int maxPlayers = 100;

    @Positive
    public int viewDistance = 10;

    @Positive
    public int simulationDistance = 8;

    @Positive
    public long saveInterval = 300;

    @Port
    public int port = 25565;

    @Port
    public int queryPort = 25566;

    @Port
    public int rconPort = 25575;

    @Lowercase
    public String world = "world";

    @Lowercase
    public String difficulty = "normal";

    @Lowercase
    public String gamemode = "survival";

    @NotBlank
    public String motd = "A Minecraft Server";

    @NotBlank
    public String serverName = "lobby";

    @AllNotNegative
    public List<Integer> scores = Bench.scores(100);

    @AllLowercase
    public List<String> names = Bench.names(20);

    /// Creates the config for `Bench`, which can't refer to this class, and registers the validators.
    public static final class Factory implements Supplier<Object> {
        static {
            CustomAnnotationRegistry registry = CustomAnnotationRegistry.INSTANCE;
            registry.register(Positive.class, validator(v -> ((Number) v).longValue() > 0));
            registry.register(
                    Port.class, validator(v -> ((Number) v).intValue() >= 1 && ((Number) v).intValue() <= 65535));
            registry.register(Lowercase.class, validator(v -> isLowercase((String) v)));
            registry.register(NotBlank.class, validator(v -> !((String) v).isBlank()));
            registry.register(AllNotNegative.class, validator(v -> {
                for (Object element : (List<?>) v) {
                    if (((Number) element).longValue() < 0) {
                        return false;
                    }
                }
                return true;
            }));
            registry.register(AllLowercase.class, validator(v -> {
                for (Object element : (List<?>) v) {
                    if (!isLowercase((String) element)) {
                        return false;
                    }
                }
                return true;
            }));
        }

        @Override
        public Object get() {
            return new Custom();
        }
    }

    static boolean isLowercase(String text) {
        return text.equals(text.toLowerCase(Locale.ROOT));
    }

    /// A validator that fails with an error when `check` rejects the value.
    static <T extends Annotation> AnnotationValidator<T> validator(Predicate<Object> check) {
        return new AnnotationValidator<>() {
            @Override
            public ValidationResponse validate(T annotation, Object value, Settings settings, Field field) {
                return check.test(value)
                        ? ValidationResponse.success()
                        : ValidationResponse.fail(new IllegalArgumentException("invalid " + field.getName()));
            }
        };
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Positive {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Port {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Lowercase {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface NotBlank {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface AllNotNegative {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface AllLowercase {}
}
