import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/// Options checked by custom annotations, with the annotation rules of 3.2.0. `custom/old/Custom.java`
/// is the same config with 3.1.2's `CustomAnnotationRegistry` and its validators, and writes the
/// same text. Compiled only for the current version.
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

    /// Creates the config for `Bench`, which can't refer to this class, and registers the rules.
    public static final class Factory implements Supplier<Object> {
        static {
            AnnotationRules rules = AnnotationRules.INSTANCE;
            rules.register(Positive.class, rule(v -> ((Number) v).longValue() > 0));
            rules.register(Port.class, rule(v -> ((Number) v).intValue() >= 1 && ((Number) v).intValue() <= 65535));
            rules.register(Lowercase.class, rule(v -> isLowercase((String) v)));
            rules.register(NotBlank.class, rule(v -> !((String) v).isBlank()));
            rules.register(AllNotNegative.class, rule(v -> {
                for (Object element : (List<?>) v) {
                    if (((Number) element).longValue() < 0) {
                        return false;
                    }
                }
                return true;
            }));
            rules.register(AllLowercase.class, rule(v -> {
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

    /// A rule that rejects the value with a message when `check` does.
    static <T extends Annotation> AnnotationRule<T> rule(Predicate<Object> check) {
        return new AnnotationRule<>() {
            @Override
            public ValidationResult check(AnnotationRuleContext<T> context) {
                return check.test(context.value())
                        ? ValidationResult.valid()
                        : ValidationResult.invalid("invalid " + context.fieldName());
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
