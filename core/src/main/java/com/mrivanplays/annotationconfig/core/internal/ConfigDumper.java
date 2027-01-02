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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.utils.LinesHelper;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Writes one config: turns its fields into the values and comments a [ValueWriter] gets.
///
/// @hidden
@NullMarked
final class ConfigDumper {

    private static final String SCHEMA_KEY = "$schema";

    // bound while the values of a schema are collected, also in the default serializer, which writes
    // custom data types and doesn't know the dumper
    private static final ScopedValue<Boolean> FOR_SCHEMA = ScopedValue.newInstance();

    private final Settings settings;
    private final KeyResolver keyResolver;
    private final boolean validate;
    private final boolean findStaticFields;
    // the comments of all options, under their dotted path from the root; null when the writer doesn't
    // write comments, so they aren't collected
    private final @Nullable Map<String, List<String>> comments;
    // reused for every KeyResolver#boxTo call, instead of a new map per option
    private final Map<String, @Nullable Object> boxed = new LinkedHashMap<>(4);

    private ConfigDumper(Settings settings, @Nullable Map<String, List<String>> comments) {
        this.settings = settings;
        this.keyResolver = settings.getOrThrow(ACDefaultSettings.KEY_RESOLVER);
        this.validate = settings.get(ACDefaultSettings.VALIDATE_BEFORE_DUMP).orElse(false);
        this.findStaticFields = settings.getOrThrow(ACDefaultSettings.FIND_STATIC_FIELDS);
        this.comments = comments;
    }

    /// Writes `config` to `writer`.
    ///
    /// @param read the values the file was read from when a load writes it back, so that the
    ///   deprecated options it has are kept; `null` for a dump, which leaves them out
    /// @throws IOException if writing failed
    static void write(
            Object config,
            Writer writer,
            Settings settings,
            @Nullable String commentPrefix,
            ValueWriter valueWriter,
            @Nullable Map<String, @Nullable Object> read)
            throws IOException {
        Map<String, List<String>> comments = new LinkedHashMap<>();
        ConfigDumper dumper = new ConfigDumper(settings, valueWriter.writesComments() ? comments : null);
        ConfigLayout layout = ClassInfo.of(config.getClass()).layout(settings);
        Map<String, @Nullable Object> values = dumper.collect(config, layout, read);
        // after the raw config is set, as on a load: a method can read it
        if (dumper.validate) {
            ValidateMethods.run(config, "", null);
        }
        // first, as editors look for it at the start of the file
        String schema = settings.get(ACDefaultSettings.SCHEMA_REFERENCE).orElse(null);
        if (schema != null) {
            values = writeSchemaReference(schema, values, writer, valueWriter);
        }
        // the blank line separates the comments from the values; without comments (e.g. JSON, which
        // has none) it would be a stray leading line
        if (commentPrefix != null) {
            for (Class<?> commented : layout.commentedClasses()) {
                for (String comment : ClassInfo.of(commented).comments()) {
                    for (String line : LinesHelper.split(comment)) {
                        writer.append(commentPrefix)
                                .append(LinesHelper.escapeControls(line))
                                .append('\n');
                    }
                }
                writer.append('\n');
            }
        }
        valueWriter.write(values, comments, writer, settings);
    }

    /// Writes the comment that refers to `schema`, for a format that has one.
    ///
    /// @return the values to write: for a format that refers to it with a key, `values` after that key
    private static Map<String, @Nullable Object> writeSchemaReference(
            String schema, Map<String, @Nullable Object> values, Writer writer, ValueWriter valueWriter)
            throws IOException {
        if (schema.indexOf('\n') != -1 || schema.indexOf('\r') != -1) {
            throw new IllegalArgumentException("The schema reference must not hold a line break: '" + schema + "'");
        }
        String comment = valueWriter.schemaComment(schema);
        if (comment != null) {
            writer.append(comment);
            writer.append('\n');
        }
        if (!valueWriter.writesSchemaKey()) {
            return values;
        }
        if (values.containsKey(SCHEMA_KEY)) {
            // as for any duplicate key; a config field may not take the key the reference needs
            throw new IllegalArgumentException("Duplicate key '" + SCHEMA_KEY + "': it holds the schema reference");
        }
        Map<String, @Nullable Object> withKey = LinkedHashMap.newLinkedHashMap(values.size() + 1);
        withKey.put(SCHEMA_KEY, schema);
        withKey.putAll(values);
        return withKey;
    }

    /// The values a dump of `config` with `settings` writes, for a user: a copy that shares no map or list
    /// with the config, and holds only maps, lists and single values.
    static Map<String, @Nullable Object> toMap(Object config, Settings settings) {
        ConfigDumper dumper = new ConfigDumper(settings, null);
        ConfigLayout layout = ClassInfo.of(config.getClass()).layout(settings);
        Map<String, @Nullable Object> values = dumper.collect(config, layout, null);
        if (dumper.validate) {
            ValidateMethods.run(config, "", null);
        }
        return MapUtils.copyWithStringKeys(values, ConfigDumper::copyOf);
    }

    private static @Nullable Object copyOf(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            return MapUtils.copyWithStringKeys(map, ConfigDumper::copyOf);
        }
        if (value instanceof List<?> || (value != null && value.getClass().isArray())) {
            List<@Nullable Object> copy = new ArrayList<>();
            for (Object element : DefaultSerializer.asList(value)) {
                copy.add(copyOf(element));
            }
            return copy;
        }
        return value instanceof MultilineString multiline ? multiline.getString() : value;
    }

    /// The values a dump of `config` with `settings` writes, as the map the [ValueWriter] gets, for a
    /// schema: the config is neither validated nor changed.
    static Map<String, @Nullable Object> values(Object config, ConfigLayout layout, Settings settings) {
        // the default serializer also checks the fields of custom data types when dumping
        if (settings.get(ACDefaultSettings.VALIDATE_BEFORE_DUMP).orElse(false)) {
            settings = settings.copy().put(ACDefaultSettings.VALIDATE_BEFORE_DUMP, false);
        }
        ConfigDumper dumper = new ConfigDumper(settings, null);
        return ScopedValue.where(FOR_SCHEMA, true).call(() -> dumper.collect(config, layout, null));
    }

    /// Whether this thread collects the values of a schema, which must not change the config.
    static boolean forSchema() {
        return FOR_SCHEMA.isBound();
    }

    private Map<String, @Nullable Object> collect(
            Object config, ConfigLayout layout, @Nullable Map<String, @Nullable Object> read) {
        Map<String, @Nullable Object> values =
                LinkedHashMap.newLinkedHashMap(layout.fields().size());
        // the version first, so that a reader sees it before the options; a field with the same key
        // fails as a duplicate key
        ConfigVersion version = ConfigMigrator.versionOf(config.getClass());
        if (version != null) {
            values.put(version.key(), version.value());
            this.comment(version.key(), ClassInfo.of(config.getClass()).commentsOf(version));
        }
        this.writeFields(config, layout, values, "", read);
        return values;
    }

    /// Writes the options of a config or section, then sets its `@RawConfig` field from the
    /// completed map before validation.
    private void writeFields(
            Object config,
            ConfigLayout layout,
            Map<String, @Nullable Object> values,
            String path,
            @Nullable Map<String, @Nullable Object> read) {
        for (FieldInfo field : layout.fields()) {
            this.writeField(config, field, values, path, read);
        }
        FieldInfo rawConfig = layout.rawConfig();
        if (rawConfig != null) {
            rawConfig.setWrittenRawConfig(config, values);
        }
    }

    /// `value`, the value of `info` in `config`, as `serializer` writes it.
    ///
    /// @throws NullPointerException if the serializer returns `null`
    private DataObject serialize(Object config, FieldInfo info, Object value, FieldTypeSerializer<Object> serializer) {
        DataObject serialized;
        try {
            serialized = serializer.serialize(
                    value,
                    SerializationAccess.get().contextForField(info.field(), value, config, this.settings),
                    info.accessor());
        } catch (StackOverflowError e) {
            throw new IllegalArgumentException(
                    "'" + info.key() + "': the value is nested too deeply; does it contain itself?", e);
        }
        //noinspection ConstantValue: a serializer written in Java can still return null
        if (serialized == null) {
            throw new NullPointerException("Expected DataObject, but got null ; Field: " + info.name()
                    + " ; Field type: " + info.type().getName());
        }
        return serialized;
    }

    /// Serializes `info` of `config` into `values`, the values of the section it is in, and its comments
    /// under `path` + its key.
    ///
    /// @param path the dotted path of the section followed by a dot, "" at the top level
    /// @param read the values read for the section when a load writes the file back, `null` for a
    ///   dump: a deprecated option is written only if they have it
    private void writeField(
            Object config,
            FieldInfo info,
            Map<String, @Nullable Object> values,
            String path,
            @Nullable Map<String, @Nullable Object> read) {
        if (info.deprecation() != null && (read == null || this.keyResolver.unbox(info.key(), read) == null)) {
            // left out, but an invalid one fails as it does when it is written
            UnreadValues.check(info, config, this.settings);
            return;
        }
        if (info.configObject()) {
            this.writeSection(config, info, values, path, read);
            return;
        }
        Object value = info.get(config);
        if (value == null) {
            throw new IllegalArgumentException("No default value for field '" + info.name() + "'");
        }
        if (this.validate) {
            FieldValidation.validateForDump(info, path + info.key(), value, this.settings);
        }
        FieldTypeSerializer<Object> serializer = Serializers.of(info);
        Object written;
        if (DefaultSerializer.writesAsIs(info, serializer)) {
            written = value;
        } else {
            DataObject serialized = this.serialize(config, info, value, serializer);
            // a serializer that writes nothing leaves the option out, but an empty map or list is a value
            if (serialized.isEmpty()
                    && !(value instanceof Map)
                    && !DefaultSerializer.isEmptyIterable(value, serializer)) {
                return;
            }
            written = DefaultSerializer.written(serialized, serializer);
        }
        Multiline multiline = info.multiline();
        if (multiline != null) {
            if (!(written instanceof String string)) {
                throw new IllegalArgumentException("@Multiline put on a value which is not a String!");
            }
            written = new MultilineString(string, multiline.value());
        }
        this.put(values, info.key(), written);
        if (this.comments != null) {
            this.comments.put(path + info.key(), withDeprecation(info, info.comments()));
        }
    }

    /// Writes the section of the `@ConfigObject` or `@Polymorphic` field `info`: field by field, or
    /// by the serializer of a `@Polymorphic` implementation, below the discriminator.
    private void writeSection(
            Object config,
            FieldInfo info,
            Map<String, @Nullable Object> values,
            String parentPath,
            @Nullable Map<String, @Nullable Object> read) {
        Object section = info.sectionOf(config);
        String path = parentPath + info.key();
        ConfigLayout layout = ClassInfo.of(section.getClass()).layout(this.settings);
        Map<String, @Nullable Object> sectionValues = new LinkedHashMap<>();
        PolymorphicInfo polymorphic = info.polymorphic();
        FieldTypeSerializer<Object> own = null;
        if (polymorphic != null) {
            polymorphic.checkStaticFields(this.findStaticFields);
            own = Serializers.implementation(section.getClass());
            if (own == null) {
                // first, so that it is the first key of the section
                sectionValues.put(
                        polymorphic.discriminator(),
                        polymorphic.nameOf(section.getClass(), () -> info.describeSection(config)));
            } else {
                sectionValues.putAll(Serializers.polymorphic(polymorphic, own)
                        .serialize(
                                section,
                                SerializationAccess.get().contextForField(info.field(), section, config, this.settings),
                                info.accessor())
                        .getAsMap());
            }
        }
        if (own == null) {
            ClassInfo.of(section.getClass()).checkSection();
            Map<String, @Nullable Object> sectionRead =
                    read == null ? null : ConfigLoader.asSection(this.keyResolver.unbox(info.key(), read));
            this.writeFields(section, layout, sectionValues, path + ".", sectionRead);
        }
        if (this.validate) {
            if (own == null) {
                ValidateMethods.run(section, path, null);
            }
            FieldValidation.validateForDump(info, path, section, this.settings);
        }
        // boxed as an option is, so that a dotted key is nested as loading reads it
        this.put(values, info.key(), sectionValues);
        if (this.comments != null) {
            // without comments of its own, the section takes the comments of its classes: those of
            // the layout, as with FIND_PARENT_FIELDS they include the classes its class extends
            List<String> comments = info.comments();
            this.comment(path, withDeprecation(info, comments.isEmpty() ? layout.classComments() : comments));
        }
    }

    /// Adds `comments`, if there are any and the writer writes them, under `path`.
    private void comment(String path, List<String> comments) {
        if (this.comments != null && !comments.isEmpty()) {
            this.comments.put(path, comments);
        }
    }

    /// `comments` of `info`, followed by the message of its `@DeprecatedOption`, if it has one.
    private static List<String> withDeprecation(FieldInfo info, List<String> comments) {
        DeprecatedOption deprecation = info.deprecation();
        if (deprecation == null || deprecation.message().isEmpty()) {
            return comments;
        }
        List<String> withMessage = new ArrayList<>(comments);
        withMessage.add(deprecation.message());
        return withMessage;
    }

    /// Puts `value` into `values` where the key resolver puts `key`.
    private void put(Map<String, @Nullable Object> values, String key, @Nullable Object value) {
        this.boxed.clear();
        this.keyResolver.boxTo(key, value, this.boxed);
        if (this.boxed.size() != 1) {
            throw new IllegalArgumentException("Invalid key resolver.");
        }
        Map.Entry<String, @Nullable Object> entry =
                this.boxed.entrySet().iterator().next();
        String name = entry.getKey();
        Object stored = values.get(name);
        if (stored == null && !values.containsKey(name)) {
            values.put(name, entry.getValue());
            return;
        }
        Map<String, @Nullable Object> added = ConfigLoader.asSection(entry.getValue());
        if (added == null) {
            throw new IllegalArgumentException("Duplicate key '" + name + "'");
        }
        Map<String, @Nullable Object> section = ConfigLoader.asSection(stored);
        if (section == null) {
            throw new IllegalArgumentException(
                    "Key '" + name + "' is both a value and a section ; check your annotated config.");
        }
        // merges into the stored map in place
        MapUtils.populateFirst(section, added);
    }
}
