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

package com.mrivanplays.annotationconfig.toml;

import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import com.fasterxml.jackson.dataformat.toml.TomlReadFeature;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.key.DottedResolver;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Setting;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents configuration, utilising TOML.
///
/// @since 1.0.0
/// @author Ivan Pekov
@NullMarked
public final class TomlConfig {

    /// The [Setting] with which the [TomlMapper] used for reading is referenced.
    public static final Setting<TomlMapper> MAPPER_KEY = Setting.of("mapper", TomlMapper.class);

    private static final TomlMapper DEFAULT_TOML_MAPPER = TomlMapper.builder()
            .configure(TomlReadFeature.PARSE_JAVA_TIME, true)
            .build();

    private static final ValueWriter TOML_VALUE_WRITER = new TomlValueWriter();

    /// Dotted keys (`@Key("server.ip")`) are written as tables, as in YAML and JSON. Before 3.1.0
    /// they were written as one quoted key (`'server.ip' = ...`), so the key is first looked up as it
    /// is, as one key; if it isn't there, [DottedResolver] looks it up in the tables.
    private static final KeyResolver TOML_KEY_RESOLVER = new KeyResolver() {
        @Override
        public @Nullable Object unbox(String key, Map<String, @Nullable Object> values) {
            // todo: remove this in a future release!
            // when we're sure that old quoted keys are all rewritten as tables
            Object value = values.get(key);
            if (value != null || !key.contains(".")) {
                return value;
            }
            return DottedResolver.getInstance().unbox(key, values);
        }

        @Override
        public void boxTo(String key, @Nullable Object value, Map<String, @Nullable Object> values) {
            DottedResolver.getInstance().boxTo(key, value, values);
        }
    };

    private TomlConfig() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Returns the [ConfigResolver] instance for toml config.
    ///
    /// @return config resolver
    public static ConfigResolver getConfigResolver() {
        return ResolverHolder.RESOLVER;
    }

    // <editor-fold desc="Internal Implementation" defaultstate="collapsed">
    @SuppressWarnings("unchecked")
    private static ConfigResolver createConfigResolver() {
        registerDateTimeSerializer(OffsetDateTime.class, OffsetDateTime::parse);
        registerDateTimeSerializer(LocalDateTime.class, LocalDateTime::parse);
        registerDateTimeSerializer(LocalDate.class, LocalDate::parse);
        registerDateTimeSerializer(LocalTime.class, LocalTime::parse);
        return ConfigResolver.newBuilder()
                .withSetting(MAPPER_KEY, DEFAULT_TOML_MAPPER)
                .withSetting(ACDefaultSettings.GENERATE_NEW_OPTIONS, false)
                .withSetting(ACDefaultSettings.KEY_RESOLVER, TOML_KEY_RESOLVER)
                .withSetting(ACDefaultSettings.SHOULD_REVERSE_FIELDS, true)
                .withValueWriter(TOML_VALUE_WRITER)
                .withCommentPrefix("# ")
                .withFileExtension(".toml")
                .withValueReader((reader, settings) -> (Map<String, @Nullable Object>) settings.get(MAPPER_KEY)
                        .orElse(DEFAULT_TOML_MAPPER)
                        .reader()
                        .readValue(reader, LinkedHashMap.class))
                .build();
    }

    /// Registers a serializer for a date or time type, unless one is registered already.
    ///
    /// The registry is shared by all formats. In TOML, whose resolver carries [#MAPPER_KEY], the
    /// value is written as a native TOML date-time; every other format gets the ISO string, as
    /// before. Reading accepts both the native value (TOML) and a string.
    private static <T> void registerDateTimeSerializer(Class<T> type, Function<String, T> parse) {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        if (registry.hasSerializer(type)) {
            return;
        }
        try {
            registry.registerSerializer(
                    type,
                    FieldTypeSerializer.functional(
                            (data, _, _) -> {
                                Object raw = data.getAsObject();
                                return type.isInstance(raw) ? type.cast(raw) : parse.apply(data.getAsString());
                            },
                            (value, context, _) ->
                                    new DataObject(context.getSettings().has(MAPPER_KEY) ? value : value.toString())));
        } catch (IllegalArgumentException alreadyRegistered) {
            // another thread registered one in the meantime, which is fine
        }
    }

    /// Builds the resolver on first use; class initialisation makes that happen exactly once.
    private static final class ResolverHolder {

        static final ConfigResolver RESOLVER = createConfigResolver();
    }
    // </editor-fold>
}
