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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Generates the JSON Schema (draft-07) of the files a config is written to, from the same layout
/// and settings a dump uses. The defaults are the values a dump writes.
///
/// Config fields and sections are described from their layout, as `ConfigDumper` writes
/// them (dotted keys boxed by the key resolver); the values of fields, list elements, records and
/// custom data types from their types, as `DefaultSerializer` writes them.
///
/// @hidden
@NullMarked
final class SchemaGenerator {

    static final String DRAFT = "http://json-schema.org/draft-07/schema#";

    // what a key resolver boxes in place of a schema, to find where it puts the key
    private static final Object SLOT = new Object();

    // the types written as JSON Schema integers and numbers
    private static final Set<Class<?>> INTEGERS = Set.of(
            int.class,
            Integer.class,
            long.class,
            Long.class,
            short.class,
            Short.class,
            byte.class,
            Byte.class,
            BigInteger.class);

    /// The least and the greatest value of a whole-number type: a load rejects any other.
    private record Bounds(long min, long max) {}

    private static final Map<Class<?>, Bounds> BOUNDS = Map.of(
            byte.class, new Bounds(Byte.MIN_VALUE, Byte.MAX_VALUE),
            Byte.class, new Bounds(Byte.MIN_VALUE, Byte.MAX_VALUE),
            short.class, new Bounds(Short.MIN_VALUE, Short.MAX_VALUE),
            Short.class, new Bounds(Short.MIN_VALUE, Short.MAX_VALUE),
            int.class, new Bounds(Integer.MIN_VALUE, Integer.MAX_VALUE),
            Integer.class, new Bounds(Integer.MIN_VALUE, Integer.MAX_VALUE),
            long.class, new Bounds(Long.MIN_VALUE, Long.MAX_VALUE),
            Long.class, new Bounds(Long.MIN_VALUE, Long.MAX_VALUE));

    private static final Set<Class<?>> NUMBERS =
            Set.of(double.class, Double.class, float.class, Float.class, BigDecimal.class, Number.class);

    private final Settings settings;
    private final KeyResolver keyResolver;
    private final boolean findStaticFields;
    // the custom data types being described, so that a type that holds itself ends
    private final Set<Class<?>> describing = new HashSet<>();
    // whether a field with @SkipSchemaDefault was described
    private boolean foundSkipped;

    private SchemaGenerator(Settings settings) {
        this.settings = settings;
        this.keyResolver = settings.getOrThrow(ACDefaultSettings.KEY_RESOLVER);
        this.findStaticFields = settings.getOrThrow(ACDefaultSettings.FIND_STATIC_FIELDS);
    }

    /// The schema of `config`, written with `settings`.
    static Map<String, Object> generate(Object config, Settings settings) {
        ConfigLayout layout = ClassInfo.of(config.getClass()).layout(settings);
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("$schema", DRAFT);
        describe(schema, layout.classComments());
        schema.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        ConfigVersion version = ConfigMigrator.versionOf(config.getClass());
        if (version != null) {
            Map<String, Object> node = new LinkedHashMap<>();
            describe(node, ClassInfo.of(config.getClass()).commentsOf(version));
            node.put("type", "integer");
            node.put("default", version.value());
            properties.put(version.key(), node);
        }
        Map<String, @Nullable Object> values = ConfigDumper.values(config, layout, settings);
        new SchemaGenerator(settings).putFields(config, layout, values, properties);
        schema.put("properties", properties);
        return schema;
    }

    /// Whether a value of `raw` is written as a JSON Schema integer or number.
    static boolean isNumber(Class<?> raw) {
        return INTEGERS.contains(raw) || NUMBERS.contains(raw);
    }

    // <editor-fold desc="Config fields and sections" defaultstate="collapsed">

    /// Puts the schemas of the fields of a config or section, laid out as `layout`, into
    /// `properties`.
    ///
    /// @param instance the config or section, if there is one: it tells the classes of sections
    /// @param values what a dump writes for it, for the defaults
    private void putFields(
            @Nullable Object instance,
            ConfigLayout layout,
            @Nullable Map<String, @Nullable Object> values,
            Map<String, Object> properties) {
        for (FieldInfo info : layout.fields()) {
            String key = info.key();
            Object written = this.defaultOf(info, values == null ? null : this.keyResolver.unbox(key, values));
            Map<String, Object> node = new LinkedHashMap<>();
            if (!info.configObject()) {
                describe(node, info.comments());
                // a serializer's description doesn't replace the comments
                this.fieldSchema(info, written).forEach(node::putIfAbsent);
            } else {
                Object section = instance == null ? null : info.get(instance);
                Class<?> sectionType = section != null ? section.getClass() : info.type();
                PolymorphicInfo polymorphic = info.polymorphic();
                List<String> comments = info.comments();
                if (polymorphic != null) {
                    describe(node, comments);
                    node.putAll(
                            this.polymorphicSchema(polymorphic, sectionType, ConfigLoader.asSection(written), true));
                } else {
                    ClassInfo.of(sectionType).checkSection();
                    ConfigLayout sectionLayout = this.layout(sectionType);
                    describe(node, comments.isEmpty() ? sectionLayout.classComments() : comments);
                    node.putAll(this.sectionSchema(section, sectionLayout, ConfigLoader.asSection(written)));
                }
            }
            DeprecatedOption deprecation = info.deprecation();
            if (deprecation != null) {
                // `deprecated` is a keyword since draft 2019-09, which editors read in draft-07 schemas
                // too; VS Code shows `deprecationMessage`
                node.put("deprecated", true);
                if (!deprecation.message().isEmpty()) {
                    node.put("deprecationMessage", deprecation.message());
                }
            }
            // a section is boxed by the key resolver too, as a dump does
            this.box(properties, key, node);
        }
    }

    /// The layout of `type` with the generator's settings.
    private ConfigLayout layout(Class<?> type) {
        return ClassInfo.of(type).layout(this.settings);
    }

    /// The schema of a section laid out as `layout`, as a dump writes it.
    private Map<String, Object> sectionSchema(
            @Nullable Object instance, ConfigLayout layout, @Nullable Map<String, @Nullable Object> values) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        this.putFields(instance, layout, values, properties);
        node.put("properties", properties);
        return node;
    }

    /// Puts `node` where the key resolver puts the value of `key`.
    private void box(Map<String, Object> properties, String key, Map<String, Object> node) {
        Map<String, Object> boxed = new LinkedHashMap<>();
        this.keyResolver.boxTo(key, SLOT, boxed);
        place(properties, boxed, node);
    }

    @SuppressWarnings("unchecked")
    private static void place(Map<String, Object> properties, Map<String, Object> boxed, Map<String, Object> node) {
        for (Map.Entry<String, Object> entry : boxed.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> nested) {
                // a dotted key: the parts before the last are sections
                Map<String, Object> section = new LinkedHashMap<>();
                section.put("type", "object");
                section.put("properties", new LinkedHashMap<String, Object>());
                section = merge(properties, entry.getKey(), section);
                place((Map<String, Object>) section.get("properties"), (Map<String, Object>) nested, node);
            } else {
                merge(properties, entry.getKey(), node);
            }
        }
    }

    /// Puts `node` under `key`; when both it and the schema there have properties, as a section and a
    /// dotted key into it do, they are merged into the one there, at any depth, with what else `node` says
    /// about the section.
    ///
    /// @return the schema under `key`
    @SuppressWarnings("unchecked")
    private static Map<String, Object> merge(Map<String, Object> properties, String key, Map<String, Object> node) {
        Object existing = properties.get(key);
        if (existing instanceof Map<?, ?> map
                && map.get("properties") instanceof Map<?, ?> existingProperties
                && node.get("properties") instanceof Map<?, ?> nodeProperties) {
            ((Map<String, Object>) nodeProperties)
                    .forEach((name, property) ->
                            merge((Map<String, Object>) existingProperties, name, (Map<String, Object>) property));
            node.forEach(((Map<String, Object>) map)::putIfAbsent);
            return (Map<String, Object>) map;
        }
        properties.put(key, node);
        return node;
    }

    // </editor-fold>

    // <editor-fold desc="Values" defaultstate="collapsed">

    /// The schema of the value of a field that isn't a section, with its default.
    private Map<String, Object> fieldSchema(FieldInfo info, @Nullable Object written) {
        AnnotatedType type = info.field().getAnnotatedType();
        FieldTypeSerializer<Object> own = info.serializer();
        FieldTypeSerializer<Object> serializer = own != null ? own : registered(type);
        if (serializer != null) {
            return withDefault(serializedSchema(serializer), written);
        }
        Class<?> raw = info.type();
        boolean container = raw.isArray() || Collection.class.isAssignableFrom(raw) || Map.class.isAssignableFrom(raw);
        Object value = container && this.holdsSkipped(info, written) ? null : written;
        return rules(this.typeSchema(type, value, info.accessor()), type, TypeUtils.fieldAnnotations(info.field()));
    }

    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    private static @Nullable FieldTypeSerializer<Object> registered(AnnotatedType annotated) {
        Type type = annotated.getType();
        Class<?> raw = TypeUtils.rawClass(type);
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        return (FieldTypeSerializer<Object>) registry.getSerializer(type)
                .or(() -> registry.getSerializer(raw))
                .orElse(null);
    }

    /// What `serializer` adds to the schema of its values: nothing unless it describes them.
    private static Map<String, Object> serializedSchema(FieldTypeSerializer<Object> serializer) {
        Map<String, Object> node = new LinkedHashMap<>();
        serializer.populateSchema(node);
        return node;
    }

    /// The schema of a value the default serializer writes, before applying its rules.
    ///
    /// @param annotations those of the value, which hold those of its elements
    private Map<String, Object> typeSchema(
            AnnotatedType annotated, @Nullable Object written, AnnotationAccessor annotations) {
        if (annotated instanceof AnnotatedWildcardType wildcard) {
            AnnotatedType bound = TypeUtils.bound(wildcard);
            if (wildcard.getAnnotatedLowerBounds().length > 0) {
                // ? super T: a value can be of any supertype of T, and is read as it is, so only the
                // rules on T describe it
                return rules(withDefault(new LinkedHashMap<>(), written), bound, Arrays.asList(bound.getAnnotations()));
            }
            return this.elementSchema(bound, annotations);
        }
        Class<?> raw = TypeUtils.rawClass(annotated.getType());
        Map<String, Object> node = new LinkedHashMap<>();
        String scalar = scalarType(raw);
        if (scalar != null) {
            node.put("type", scalar);
            Bounds bounds = BOUNDS.get(raw);
            if (bounds != null) {
                // before the rules, whose bounds replace these
                node.put("minimum", bounds.min());
                node.put("maximum", bounds.max());
            }
            return withDefault(node, written);
        }
        if (DefaultSerializer.isDate(raw)) {
            node.put("type", "string");
            return withDefault(node, written);
        }
        if (raw.isEnum()) {
            node.put("type", "string");
            // as they are written; they are read ignoring case
            node.put("enum", new ArrayList<Object>(DefaultSerializer.writtenNames(raw)));
            return withDefault(node, written);
        }
        if (annotated instanceof AnnotatedArrayType array) {
            node.put("type", "array");
            AnnotatedType component = array.getAnnotatedGenericComponentType();
            node.put("items", this.elementSchema(component, annotations.element(0)));
            return withDefault(node, written);
        }
        if (Collection.class.isAssignableFrom(raw)) {
            node.put("type", "array");
            node.put(
                    "items",
                    annotated instanceof AnnotatedParameterizedType parameterized
                            ? this.elementSchema(
                                    parameterized.getAnnotatedActualTypeArguments()[0], annotations.element(0))
                            : new LinkedHashMap<>());
            if (Set.class.isAssignableFrom(raw)) {
                // written without repeated elements, and a repeated one is read once
                node.put("uniqueItems", true);
            }
            return withDefault(node, written);
        }
        if (Map.class.isAssignableFrom(raw)) {
            node.put("type", "object");
            if (annotated instanceof AnnotatedParameterizedType parameterized) {
                AnnotatedType[] arguments = parameterized.getAnnotatedActualTypeArguments();
                Map<String, Object> keys = this.keySchema(arguments[0], annotations.element(0));
                if ("string".equals(keys.get("type")) && keys.size() > 1) {
                    // an enum or a String with @OneOf, @Matches or a length; a key is always a text, so a
                    // schema of numbers doesn't describe it
                    node.put("propertyNames", keys);
                }
                node.put("additionalProperties", this.elementSchema(arguments[1], annotations.element(1)));
            }
            return withDefault(node, written);
        }
        PolymorphicInfo polymorphic = DefaultSerializer.polymorphic(raw, annotations);
        if (polymorphic != null) {
            return this.polymorphicSchema(polymorphic, null, ConfigLoader.asSection(written), false);
        }
        if (raw == Object.class
                || raw == DataObject.class
                || raw.isInterface()
                || Modifier.isAbstract(raw.getModifiers())) {
            // anything
            return withDefault(node, written);
        }
        return this.dataSchema(raw, written, annotations.hasAnnotation(ConfigObject.class));
    }

    /// The JSON Schema type of the scalar type `raw`; `null` if it is no scalar type, or an enum.
    private static @Nullable String scalarType(Class<?> raw) {
        if (raw == String.class || raw == char.class || raw == Character.class) {
            return "string";
        }
        if (raw == boolean.class || raw == Boolean.class) {
            return "boolean";
        }
        if (INTEGERS.contains(raw)) {
            return "integer";
        }
        return NUMBERS.contains(raw) ? "number" : null;
    }

    /// The schema of the keys of the type `key` of a map.
    private Map<String, Object> keySchema(AnnotatedType key, AnnotationAccessor annotations) {
        Map<String, Object> keys = this.elementSchema(key, annotations);
        Class<?> raw = TypeUtils.rawClass(key.getType());
        if (raw.isEnum() && Serializers.ofElement(raw, annotations) == null && registered(key) == null) {
            // as they are written, not in lower case as values; they are read ignoring case
            List<Object> names = new ArrayList<>();
            for (Object constant : raw.getEnumConstants()) {
                names.add(((Enum<?>) constant).name());
            }
            keys.put("enum", names);
        }
        return keys;
    }

    /// The schema of the elements of the type `element`, whose serializer is found as the default
    /// serializer finds it.
    ///
    /// @param annotations those of the elements
    private Map<String, Object> elementSchema(AnnotatedType element, AnnotationAccessor annotations) {
        Class<?> raw = TypeUtils.rawClass(element.getType());
        // on a list of lists, it applies to the elements of the inner lists
        Polymorphic polymorphic = FieldInfo.holdsElements(raw)
                ? null
                : annotations.getAnnotation(Polymorphic.class).orElse(null);
        FieldTypeSerializer<Object> serializer = Serializers.ofElement(raw, annotations);
        if (serializer != null) {
            PolymorphicInfo info =
                    polymorphic != null ? PolymorphicInfo.of(polymorphic, raw) : PolymorphicInfo.ofType(raw);
            return serializedSchema(Serializers.polymorphic(info, serializer));
        }
        serializer = registered(element);
        if (serializer != null) {
            return serializedSchema(serializer);
        }
        if (polymorphic != null) {
            return this.polymorphicSchema(PolymorphicInfo.of(polymorphic, raw), null, null, false);
        }
        return rules(this.typeSchema(element, null, annotations), element, Arrays.asList(element.getAnnotations()));
    }

    /// The schema of a record or custom data type, as the default serializer writes it.
    ///
    /// @param withKey whether a type with one field has that field's key too, as a `@ConfigObject` does
    private Map<String, Object> dataSchema(Class<?> type, @Nullable Object written, boolean withKey) {
        if (!this.describing.add(type)) {
            // a type that holds itself; described once
            return new LinkedHashMap<>();
        }
        try {
            List<FieldInfo> fields = this.dataFields(type);
            if (fields.size() == 1 && !withKey) {
                FieldInfo field = fields.getFirst();
                Object value = this.defaultOf(field, written);
                Map<String, Object> bare =
                        DefaultSerializer.writtenAsSection(field.type()) ? this.fieldSchema(field, null) : Map.of();
                if (mayHaveKey(bare, field.key())) {
                    // a section with the field's key, and an empty map, is written below that key
                    Map<String, Object> section = new LinkedHashMap<>();
                    section.put("type", "object");
                    section.put("properties", Map.of(field.key(), bare));
                    section.put("required", List.of(field.key()));
                    section.put("additionalProperties", false);
                    Map<String, Object> node = new LinkedHashMap<>();
                    node.put("anyOf", List.of(bare, section));
                    return withDefault(node, this.holdsSkipped(field, value) ? null : value);
                }
                return this.fieldSchema(field, value);
            }
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("type", "object");
            node.put("properties", this.dataProperties(fields, ConfigLoader.asSection(written)));
            return node;
        } finally {
            this.describing.remove(type);
        }
    }

    /// Whether a section `schema` describes can have the key `key`, also one of any name, as a map's.
    private static boolean mayHaveKey(Map<?, ?> schema, String key) {
        return schema.get("additionalProperties") instanceof Map
                || (schema.get("properties") instanceof Map<?, ?> properties && properties.containsKey(key))
                || (schema.get("anyOf") instanceof List<?> choices
                        && choices.stream()
                                .anyMatch(choice -> choice instanceof Map<?, ?> map && mayHaveKey(map, key)));
    }

    private List<FieldInfo> dataFields(Class<?> type) {
        // record components are never static
        return type.isRecord()
                ? ClassInfo.of(type).record().components()
                : ClassInfo.of(type).dataFields(this.findStaticFields);
    }

    /// The schemas of `fields` of a record or custom data type, by their keys.
    private Map<String, Object> dataProperties(List<FieldInfo> fields, @Nullable Map<String, @Nullable Object> values) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (FieldInfo info : fields) {
            if (info.ignored() || info.rawConfig()) {
                continue;
            }
            Map<String, Object> node = new LinkedHashMap<>();
            describe(node, info.comments());
            Object written = this.defaultOf(info, values == null ? null : values.get(info.key()));
            this.fieldSchema(info, written).forEach(node::putIfAbsent);
            properties.put(info.key(), node);
        }
        return properties;
    }

    /// The schema of a `@Polymorphic` value: any of its implementations, chosen by the discriminator.
    /// Only the implementation `values` names (or `current`) gets the defaults.
    ///
    /// @param current the class of the value a section holds, if any
    /// @param section whether it is a config section, written as sections are, or a value written by
    ///   the default serializer
    private Map<String, Object> polymorphicSchema(
            PolymorphicInfo polymorphic,
            @Nullable Class<?> current,
            @Nullable Map<String, @Nullable Object> values,
            boolean section) {
        polymorphic.checkStaticFields(this.findStaticFields);
        String discriminator = polymorphic.discriminator();
        Map<String, Class<?>> types = polymorphic.types();
        Class<?> chosen = current;
        if (values != null && values.get(discriminator) != null) {
            chosen = types.get(String.valueOf(values.get(discriminator)));
        }
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "object");
        Map<String, Object> names = new LinkedHashMap<>();
        names.put("type", "string");
        names.put("enum", new ArrayList<Object>(types.keySet()));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(discriminator, names);
        node.put("properties", properties);
        // anyOf and not oneOf: without the discriminator, which a section can leave out, every
        // implementation matches
        List<Object> anyOf = new ArrayList<>();
        for (Map.Entry<String, Class<?>> entry : types.entrySet()) {
            Class<?> type = entry.getValue();
            Map<String, @Nullable Object> branchValues = type == chosen ? values : null;
            Map<String, Object> branch = new LinkedHashMap<>();
            Map<String, Object> branchProperties = new LinkedHashMap<>();
            Map<String, Object> name = new LinkedHashMap<>();
            name.put("const", entry.getKey());
            branchProperties.put(discriminator, name);
            FieldTypeSerializer<Object> serializer = Serializers.implementation(type);
            if (serializer != null) {
                // written by the serializer its declaration names or registered for it, below the
                // discriminator
                describe(branch, ClassInfo.of(type).comments());
                Map<String, Object> serialized = serializedSchema(serializer);
                Map<String, @Nullable Object> written = ConfigLoader.asSection(serialized.remove("properties"));
                if (written != null) {
                    //noinspection DataFlowIssue: intellij issue
                    written.forEach(branchProperties::putIfAbsent);
                }
                serialized.forEach(branch::putIfAbsent);
            } else if (this.describing.add(type)) {
                try {
                    if (section) {
                        ConfigLayout layout = this.layout(type);
                        describe(branch, layout.classComments());
                        this.putFields(null, layout, branchValues, branchProperties);
                    } else {
                        describe(branch, ClassInfo.of(type).comments());
                        branchProperties.putAll(this.dataProperties(this.dataFields(type), branchValues));
                    }
                } finally {
                    this.describing.remove(type);
                }
            }
            branch.put("properties", branchProperties);
            anyOf.add(branch);
        }
        node.put("anyOf", anyOf);
        return node;
    }

    // </editor-fold>

    // <editor-fold desc="Annotations" defaultstate="collapsed">

    /// Puts the comments into `node` as its description.
    private static void describe(Map<String, Object> node, List<String> comments) {
        StringBuilder description = new StringBuilder();
        for (String comment : comments) {
            if (!description.isEmpty()) {
                description.append('\n');
            }
            description.append(comment.strip());
        }
        String text = description.toString().strip();
        if (!text.isEmpty()) {
            node.put("description", text);
        }
    }

    /// Lets the rules of `annotations`, on `type`, describe what they allow in `node`.
    private static Map<String, Object> rules(
            Map<String, Object> node, AnnotatedType type, List<Annotation> annotations) {
        for (Annotation annotation : annotations) {
            AnnotationRule<Annotation> rule = FieldValidation.ruleOf(annotation);
            if (rule != null) {
                rule.populateSchema(annotation, type, node);
            }
        }
        return node;
    }

    // </editor-fold>

    // <editor-fold desc="Defaults" defaultstate="collapsed">

    /// `written`, or `null` if the field has `@SkipSchemaDefault`: neither it nor what it holds gets a
    /// default then.
    private @Nullable Object defaultOf(FieldInfo info, @Nullable Object written) {
        if (info.skipSchemaDefault()) {
            this.foundSkipped = true;
            return null;
        }
        return written;
    }

    /// Whether `written`, the value of the field `info`, can hold the value of a field with
    /// `@SkipSchemaDefault`, such as a list of records with one: as a whole it can't be the default then.
    private boolean holdsSkipped(FieldInfo info, @Nullable Object written) {
        if (written == null) {
            return false;
        }
        // describes the type anew, without values, so that no type is left out as being described already
        SchemaGenerator generator = new SchemaGenerator(this.settings);
        generator.fieldSchema(info, null);
        return generator.foundSkipped;
    }

    private static Map<String, Object> withDefault(Map<String, Object> node, @Nullable Object written) {
        Object value = json(written);
        if (value != null) {
            node.put("default", value);
        }
        return node;
    }

    /// `written` as a JSON value; `null` for what JSON can't hold.
    private static @Nullable Object json(@Nullable Object written) {
        return switch (written) {
            case null -> null;
            case String string -> string;
            case Boolean bool -> bool;
            case MultilineString multiline -> multiline.getString();
            case Character character -> character.toString();
            case Double d when !Double.isFinite(d) -> null;
            case Float f when !Float.isFinite(f) -> null;
            case Number number -> number;
            case Map<?, ?> map -> {
                Map<String, @Nullable Object> converted = new LinkedHashMap<>();
                map.forEach((key, value) -> converted.put(String.valueOf(key), json(value)));
                yield converted;
            }
            case Collection<?> collection -> {
                List<@Nullable Object> converted = new ArrayList<>(collection.size());
                collection.forEach(element -> converted.add(json(element)));
                yield converted;
            }
            default -> {
                if (written.getClass().isArray()) {
                    int length = Array.getLength(written);
                    List<@Nullable Object> converted = new ArrayList<>(length);
                    for (int i = 0; i < length; i++) {
                        converted.add(json(Array.get(written, i)));
                    }
                    yield converted;
                }
                // such as a java.time value, native in TOML
                yield written.toString();
            }
        };
    }

    // </editor-fold>
}
