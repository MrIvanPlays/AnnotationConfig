/*
 * Copyright (c) 2020-2027 Ivan Pekov and Contributors
 *
 * This file is part of AnnotationConfig.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.annotationconfig.examples;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.RejectNull;
import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.Rule;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;

/// An example config, written to `examples/application-config.(file format)`.
///
/// The comments hold placeholders, which [ExampleLoadConfig] registers: `%version%`, and `{min}`,
/// `{max}`, `{one_of}` and `{matches}`, which take their values from the annotations next to the
/// comment.
@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "unused"})
@Comment("Generated using AnnotationConfig v%version%")
@NullMarked
public class ExampleConfig {

    @Comment("A boolean value, whether to allow stuff")
    private boolean allowOption = true;

    @Comment("This value can only be between {min} and {max} ({min} and {max} included)")
    @Min(minInt = 1)
    @Max(maxInt = 3)
    private int foo = 2;

    @Comment("This string cannot be longer than {max} characters (spaces are included)")
    @Max(maxInt = 20)
    private String bar = "This is some string";

    @Comment("This can only be one of: {one_of}")
    @Comment("An enum field works too; @OneOf keeps the option a plain String")
    @OneOf({"survival", "creative", "adventure"})
    private String gamemode = "survival";

    @Comment("@OneOf on an element type restricts every element of a list, map or array")
    private List<@OneOf({"read", "write", "execute"}) String> permissions = List.of("read", "write");

    @Comment("@Matches checks the whole value against a regular expression: {matches}")
    @Matches(value = "#[0-9a-f]{6}", message = "a colour such as #ff00aa")
    private String color = "#ffaa00";

    @Comment("@Min and @Max on a list, set, map or array bound its number of elements:")
    @Comment("between {min} and {max} admins")
    @Min(minInt = 1)
    @Max(maxInt = 5)
    private List<String> admins = List.of("Ivan");

    @Comment("@RejectNull fails loading when this is read as no value (an empty value, '')")
    @Comment("instead of setting it to null or keeping its default; a missing one keeps its default")
    @RejectNull
    private Integer maxPlayers = 20;

    // replaced by maxPlayers: still read, with a warning, but left out of dumps. No file has -1, so it
    // tells that the file didn't have the option
    @DeprecatedOption(since = "2.0", message = "use 'maxPlayers'")
    @Key("max-players")
    private int oldMaxPlayers = -1;

    @Comment("An annotation of your own can check values too: @Port names its rule with @Rule")
    private List<@Port Integer> ports = List.of(25565, 25575);

    @ConfigObject
    private MessagesSection messages = new MessagesSection();

    @Ignore
    private String importantClass = "com.mrivanplays.something.Important"; // this is ignored

    @Comment("This is also going to be serialized as a config object,")
    @Comment("but it is much more controllable than @ConfigObject")
    private SomethingToSerialize serialize = new SomethingToSerialize("foo", 1, (byte) 0x2);

    @Comment("This cannot have a negative value")
    @Min(minDouble = 0)
    @Key("barxtwo") // you can also apply @Key to regular fields, not just in config objects
    private double baz = 0.2;

    @Comment("AnnotationConfig can also read & write lists")
    @Key("foo-list")
    private List<String> fooList = List.of("This is", "a lore", "as an example", "for list");

    @Comment("Lists can be of all primitive types")
    @Key("bar-list")
    private List<Integer> barList = List.of(1, 2, 3, 4);

    @Comment("And of non-primitive types, which also include records")
    private List<Foo> foosList = List.of(new Foo("baz", 1), new Foo("lorem", 3));

    @Comment("Same for maps, but a map can only be Map<String, Object>")
    @Comment("otherwise you will need another object")
    @Key("foo-map")
    private Map<String, Object> fooMap = defaultFooMap();

    @Comment("This doesn't have a serializer registered")
    @Comment("so it gets serialized by the default serializer")
    @Key("default-serializer-example")
    private DefaultSerializationExample defaultSerExample = new DefaultSerializationExample("bar", 1, 5.6);

    @Comment("You can create sections like this too")
    @Key("inside.section.foo")
    private String fooInsideSection = "foo";

    @Comment("@Key.Naming makes the key from the field's name: chatMaxLength is chat.max.length")
    @Comment("On a class, it does so for all of its fields, as in the messages section")
    @Key.Naming(Key.Naming.Style.DOTTED)
    private int chatMaxLength = 256;

    @ConfigObject
    @Key("section-inside-section")
    private SectionInsideSection insideSection = new SectionInsideSection();

    @Comment("The 'type' key chooses the implementation of this section")
    @Polymorphic({
        @Polymorphic.Subtype(name = "sqlite", type = SqliteStorage.class),
        @Polymorphic.Subtype(name = "mysql", type = MysqlStorage.class)
    })
    private Storage storage = new SqliteStorage();

    @Comment("@Polymorphic on a sealed type applies wherever the type is used, lists included")
    private List<Reward> rewards = List.of(new MoneyReward(100), new ItemReward("diamond", 3));

    // everything the config was read from, also the options no field is for. It is no option itself, so
    // it is never written
    @RawConfig
    private DataObject raw = new DataObject();

    /// Copies what the file had for the deprecated option into the one that replaces it; call it after
    /// loading.
    void useDeprecatedOptions() {
        if (this.oldMaxPlayers != -1) {
            this.maxPlayers = this.oldMaxPlayers;
            this.oldMaxPlayers = -1;
        }
    }

    /// Checks options together, once they are loaded: what it throws fails the load with its message.
    @Validate
    private void adminsFitOnTheServer() {
        if (this.admins.size() > this.maxPlayers) {
            throw new IllegalArgumentException("there are more admins than maxPlayers allows");
        }
    }

    private static Map<String, Object> defaultFooMap() {
        // a LinkedHashMap keeps the order of the entries in the file
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("foo", 1);
        map.put("bar", "This is a section value");
        map.put("baz", 3);
        return map;
    }

    /// A port. With `TYPE_USE` in the targets, it can be put on the elements of a list, map or array too.
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE_USE})
    @Rule(PortRule.class)
    public @interface Port {}

    /// Checks the values of [Port]. One instance serves every load, so it must be thread-safe.
    static final class PortRule implements AnnotationRule<Port> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Port> context) {
            return context.value() instanceof Integer port && port >= 1 && port <= 65535
                    ? ValidationResult.valid()
                    : ValidationResult.invalid(context.value() + " is not a port");
        }

        /// Optional: describes what is allowed in the JSON Schema of the config, see [ExampleSchema].
        @Override
        public void populateSchema(Port annotation, AnnotatedType annotatedType, Map<String, Object> schema) {
            schema.put("minimum", 1);
            schema.put("maximum", 65535);
        }
    }

    /// Where the application stores its data; the config chooses the implementation.
    public interface Storage {}

    /// A reward. Its permitted subclasses are its implementations, so [Polymorphic] doesn't list
    /// them; the 'kind' key names them.
    @Polymorphic(discriminator = "kind")
    public sealed interface Reward permits MoneyReward, ItemReward {}

    /// A config object: its fields are options of their own, in a section. [Key.Naming] makes their
    /// keys from their names, so they don't need a [Key] each; a [Key] on a field would win over it.
    @Comment("All configurable messages")
    @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    public static final class MessagesSection {

        @Comment("The no permission message")
        private String noPermission = "You don't have permission to perform this command";

        @Comment("The no spamming message")
        private String noSpamming = "You can't spam this";

        // getters would go here
    }

    /// Records are supported too, since 3.1.0.
    public record SomethingToSerialize(String foo, int bar, byte baz) {}

    /// This should be registered before calling the dump method for this annotated config using the
    /// SerializerRegistry. This is purely optional to implement, records are by default supported,
    /// only implement if you have custom logic.
    public static final class SomethingToSerializeSerializer implements FieldTypeSerializer<SomethingToSerialize> {

        private static DataObject value(DataObject data, String key) {
            DataObject value = data.get(key);
            if (value == null) {
                throw new IllegalArgumentException("Missing '" + key + "' in " + data);
            }
            return value;
        }

        @Override
        public SomethingToSerialize deserialize(
                DataObject data, SerializationContext<SomethingToSerialize> context, AnnotationAccessor annotations) {
            return new SomethingToSerialize(
                    value(data, "foo").getAsString(),
                    value(data, "bar").getAsInt(),
                    value(data, "baz").getAsByte());
        }

        @Override
        public DataObject serialize(
                SomethingToSerialize value,
                SerializationContext<SomethingToSerialize> context,
                AnnotationAccessor annotations) {
            DataObject ret = new DataObject();
            ret.put("foo", value.foo());
            ret.put("bar", value.bar());
            ret.put("baz", value.baz());
            return ret;
        }

        /// Optional: describes what is written in the JSON Schema of the config, see [ExampleSchema].
        @Override
        public void populateSchema(Map<String, Object> schema) {
            schema.put("type", "object");
            Map<String, Object> properties = new LinkedHashMap<>();
            properties.put("foo", Map.of("type", "string"));
            properties.put("bar", Map.of("type", "integer"));
            properties.put("baz", Map.of("type", "integer"));
            schema.put("properties", properties);
            schema.put("required", List.of("foo", "bar", "baz"));
        }
    }

    record Foo(String bar, int baz) {}

    /// A class without a serializer of its own, read and written by the default serializer. It needs
    /// an empty constructor.
    public static final class DefaultSerializationExample {

        private String foo = "";
        private int bar;
        private double baz;

        public DefaultSerializationExample() {}

        /// Creates the default value of the option.
        public DefaultSerializationExample(String foo, int bar, double baz) {
            this.foo = foo;
            this.bar = bar;
            this.baz = baz;
        }

        // getters would go here
    }

    /// A config object whose dotted keys make sections inside its section.
    @Comment("This is a section inside a section example")
    public static class SectionInsideSection {

        @Comment("Comments are supported here too!")
        @Key("pp.baz")
        private int baz = 69420;

        @Comment("And here!")
        @Key("pp.foo")
        private double foo = 3.3;

        // getters would go here
    }

    /// An element of the section object list; see [ExampleLoadConfig] for its serializer.
    public record SectionObject(int aabb, String ccdd) {}

    /// A storage in a file.
    public static final class SqliteStorage implements Storage {

        @Comment("The database file")
        private String file = "data.db";

        // getters would go here
    }

    /// A storage on a database server.
    public static final class MysqlStorage implements Storage {

        private String host = "localhost";
        private int port = 3306;

        // getters would go here
    }

    /// Named "MoneyReward" in the config, after its simple class name.
    public record MoneyReward(int amount) implements Reward {}

    /// Named "item" in the config: the name stays the same if the class is renamed or obfuscated.
    @Polymorphic.Name("item")
    public record ItemReward(String item, int count) implements Reward {}

    // getters would go here
}
