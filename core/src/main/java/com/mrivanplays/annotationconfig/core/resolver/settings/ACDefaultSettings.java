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

package com.mrivanplays.annotationconfig.core.resolver.settings;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import org.jspecify.annotations.NullMarked;

/// Represents a holder of the default [Settings] for AnnotationConfig.
///
/// @since 3.0.0
/// @author Ivan Pekov
@NullMarked
public final class ACDefaultSettings {

    /// Whether the fields of a config class are written in declaration order. Without it, they are
    /// written in reverse declaration order, as `.properties` does; YAML, JSON and TOML set it.
    /// Defaults to `false`.
    public static final Setting<Boolean> SHOULD_REVERSE_FIELDS = Setting.of("should_reverse_fields", Boolean.class);

    /// How a value that is read as `null` is handled: whether the field is set to `null`, keeps its
    /// default value or fails to load. A missing option, and an explicit `null` (`port: ~`), which
    /// counts as one, always keep their value. Defaults to [NullReadHandleOption#SET_NULL].
    public static final Setting<NullReadHandleOption> NULL_READ_HANDLER =
            Setting.of("null_read_handler", NullReadHandleOption.class);

    /// Whether loading a file that misses options of the config writes the file again with them.
    /// Defaults to `true`.
    ///
    /// If the file can't be replaced, such as a read-only one, the config is loaded all the same, and a
    /// warning is logged through [System.Logger] (`com.mrivanplays.annotationconfig.load`).
    public static final Setting<Boolean> GENERATE_NEW_OPTIONS = Setting.of("generate_new_options", Boolean.class);

    /// The [KeyResolver] that puts the values of the options into the written map and gets them out
    /// of the read one. Defaults to [KeyResolver#DEFAULT].
    ///
    /// @since 3.1.0
    public static final Setting<KeyResolver> KEY_RESOLVER = Setting.of("key_resolver", KeyResolver.class);

    /// A setting indicating whether to find [`fields`][Field] of classes which have been inherited
    /// by the given config class. Defaults to `false`.
    ///
    /// Consider this example:
    ///
    /// ```
    /// public class BaseConfig {
    ///   int foo = 1;
    /// }
    /// public class SpecificConfig extends BaseConfig {
    ///   String bar = "baz";
    /// }
    /// ```
    ///
    /// This setting indicates whether the field `foo` will also be an option in the dumped config or
    /// not.
    public static final Setting<Boolean> FIND_PARENT_FIELDS = Setting.of("find_parent_fields", Boolean.class);

    /// A setting indicating whether `static` [`fields`][Field] of the config class (and, with
    /// [#FIND_PARENT_FIELDS], of its parents) are options of the config. Defaults to `false`.
    ///
    /// Consider this example:
    ///
    /// ```
    /// public class Config {
    ///   static int counter = 0;
    ///   String foo = "bar";
    /// }
    /// ```
    ///
    /// With this setting off only `foo` is dumped and loaded. With it on, `counter` is dumped too,
    /// and loading sets it, which changes it for every instance of the class.
    ///
    /// @since 3.1.0
    public static final Setting<Boolean> FIND_STATIC_FIELDS = Setting.of("find_static_fields", Boolean.class);

    /// Whether loading reads every option before it reports the options that could not be read. With
    /// it on, a load that finds a value it can't read (out of the bounds of `@Min` or `@Max`, not one
    /// of `@OneOf`, not matching `@Matches`, an unknown enum constant, a number that isn't one, ...)
    /// reads the other options and then throws one [ConfigLoadException] that lists them all. With
    /// it off, loading stops at the first one, which the [ConfigLoadException] names. Defaults to `false`.
    ///
    /// With it on, every option that could be read gets its value and the ones that failed keep
    /// theirs; with it off, so do the options read before the failure, and the ones after it are not
    /// read. Either way a file that misses options is not written again.
    ///
    /// With it on, `ConfigResolver#resolveMultiple` reads every file too, and throws the error of the first one
    /// that failed, with those of the others as [suppressed][Throwable#getSuppressed()].
    ///
    /// @since 3.1.1
    public static final Setting<Boolean> REPORT_ALL_ERRORS = Setting.of("report_all_errors", Boolean.class);

    /// Whether a dump checks field and element rules and runs `@Validate` methods before writing
    /// any output. Defaults to `false`. Also applies to files created by `loadOrDump` and files
    /// rewritten on load, so a check may run both on load and on dump. Schema generation is unaffected.
    ///
    /// The first rejection fails the dump with an [IllegalArgumentException], even with
    /// [#REPORT_ALL_ERRORS]. A rule asking to keep the default also rejects the dump: the value being
    /// written is itself the default in a new file.
    ///
    /// @since 3.2.0
    public static final Setting<Boolean> VALIDATE_BEFORE_DUMP = Setting.of("validate_before_dump", Boolean.class);

    /// The JSON Schema a dumped file references, so that an editor completes and checks the file with
    /// it: a path, relative to the file, or a URL, such as `config.schema.json`. The schema itself
    /// comes from [ConfigResolver#schema(Object)].
    ///
    /// Not set by default: a dump references no schema. When it is set, each format references it the
    /// way its editors read it (see [ValueWriter#schemaComment(String)]):
    ///
    /// - JSON and JSON5: a `"$schema"` key, the first key of the file
    /// - YAML: a `# yaml-language-server: $schema=...` comment, the first line
    /// - TOML: a `#:schema ...` comment, the first line
    /// - `.properties`: nothing, as no editor checks it against a schema
    ///
    /// Loading ignores the reference. It must not hold a line break.
    ///
    /// @since 3.1.1
    public static final Setting<String> SCHEMA_REFERENCE = Setting.of("schema_reference", String.class);

    /// Whether a file that a load migrates to the current [ConfigVersion] is first copied to
    /// `<name>.v<version>.bak` next to it, before it is rewritten. Defaults to `true`.
    ///
    /// Turn it off only for files that can be lost or rebuilt, such as many small data files whose
    /// backups would pile up. **Without a backup, the file as it was before the migration is gone**:
    /// if a migration strategy has a bug, drops or changes a value it shouldn't, or the new version
    /// of the config class is rolled back, the old values can't be recovered, and a file the older
    /// code can no longer read stays that way. Loading from a reader or a map never writes, so this
    /// setting only matters for loads from a path.
    ///
    /// @since 3.1.1
    public static final Setting<Boolean> BACKUP_MIGRATED_FILES = Setting.of("backup_migrated_files", Boolean.class);

    /// What a load does with each [DeprecatedOption] it finds in the file. Defaults to
    /// [DeprecationHandler#DEFAULT], which logs a warning.
    ///
    /// @since 3.2.0
    public static final Setting<DeprecationHandler> DEPRECATION_HANDLER =
            Setting.of("deprecation_handler", DeprecationHandler.class);

    /// The charset files and streams are read and written in, and whether a load fails on bytes that
    /// aren't valid in it. Defaults to UTF-8, not strict: such bytes are replaced with U+FFFD. See
    /// [ConfigCharset].
    ///
    /// A reader, a writer or a string holds text already, so this setting doesn't apply to it.
    ///
    /// @since 3.2.0
    public static final Setting<ConfigCharset> CONFIG_CHARSET = Setting.of("config_charset", ConfigCharset.class);

    /// Whether the [ValueWriter] gets an [OffsetDateTime], [LocalDateTime], [LocalDate] or [LocalTime] as it
    /// is, for a format that has dates of its own, instead of as ISO text (`2026-01-02`). Defaults to `false`;
    /// TOML sets it.
    ///
    /// @since 3.2.0
    public static final Setting<Boolean> NATIVE_DATES = Setting.of("native_dates", Boolean.class);

    private ACDefaultSettings() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Get the default [`settings`][Settings].
    ///
    /// @return defaults
    public static Settings getDefault() {
        return Holder.SETTINGS;
    }

    // <editor-fold desc="Holder impl" defaultstate="collapsed">
    private static Settings generateSettings() {
        return new Settings()
                .put(SHOULD_REVERSE_FIELDS, false)
                .put(NULL_READ_HANDLER, NullReadHandleOption.SET_NULL)
                .put(GENERATE_NEW_OPTIONS, true)
                .put(FIND_PARENT_FIELDS, false)
                .put(FIND_STATIC_FIELDS, false)
                .put(REPORT_ALL_ERRORS, false)
                .put(VALIDATE_BEFORE_DUMP, false)
                .put(BACKUP_MIGRATED_FILES, true)
                .put(KEY_RESOLVER, KeyResolver.DEFAULT)
                .put(DEPRECATION_HANDLER, DeprecationHandler.DEFAULT)
                .put(NATIVE_DATES, false)
                .put(CONFIG_CHARSET, new ConfigCharset(StandardCharsets.UTF_8, false))
                .copy(true);
    }

    private static final class Holder {
        static final Settings SETTINGS = generateSettings();
    }
    // </editor-fold>
}
