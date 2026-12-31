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

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.resolver.ValueReader;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationResult;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
public final class ConfigResolverImpl implements ConfigResolver {

    private static final System.Logger LOGGER = System.getLogger("com.mrivanplays.annotationconfig.load");

    private static final int BYTE_ORDER_MARK = 0xFEFF;

    @Nullable
    private final String commentPrefix;

    private final ValueWriter valueWriter;
    private final ValueReader valueReader;
    private final Settings settings;
    private final List<String> fileExtensions;

    public ConfigResolverImpl(
            @Nullable String commentPrefix,
            ValueWriter valueWriter,
            ValueReader valueReader,
            @Nullable Settings settings,
            List<String> fileExtensions) {
        this.commentPrefix = commentPrefix;
        this.valueWriter = valueWriter;
        this.valueReader = valueReader;
        this.fileExtensions = List.copyOf(fileExtensions);
        if (settings == null) {
            this.settings = ACDefaultSettings.getDefault().copy();
        } else {
            this.settings = ACDefaultSettings.getDefault().copyWithOverrides(settings);
        }
    }

    private static void checkNotDirectory(Path path) {
        if (Files.isDirectory(path)) {
            throw new IllegalArgumentException("Not a config file but a directory: " + path);
        }
    }

    /// Reads `values`, migrated, into `annotatedConfig`; nothing is written back, as there is no file.
    private static void setMigrated(Object annotatedConfig, Map<String, @Nullable Object> values, Settings passed) {
        String source = "the configuration";
        ConfigLoader.load(
                annotatedConfig,
                ConfigMigrator.migrate(annotatedConfig, values, passed, source).values(),
                passed,
                source);
    }

    @Override
    public ValueReader valueReader() {
        return this.valueReader;
    }

    @Override
    public ValueWriter valueWriter() {
        return this.valueWriter;
    }

    @Override
    public @Nullable String commentPrefix() {
        return this.commentPrefix;
    }

    @Override
    public List<String> fileExtensions() {
        return this.fileExtensions;
    }

    @Override
    public Settings settings() {
        return this.settings;
    }

    @Override
    public void dump(Object annotatedConfig, Path path, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(settings, "settings");
        checkNotDirectory(path);
        this.dumpWithPassedSettings(annotatedConfig, path, this.passSettings(settings), null, null);
    }

    @Override
    public void dump(Object annotatedConfig, OutputStream os, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(os, "os");
        Objects.requireNonNull(settings, "settings");
        Settings passed = this.passSettings(settings);
        this.dumpWithPassedSettings(annotatedConfig, ConfigStreams.writer(os, passed), passed);
    }

    @Override
    public void dump(Object annotatedConfig, WritableObject writableObject, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(writableObject, "writableObject");
        Objects.requireNonNull(settings, "settings");
        this.dumpWithPassedSettings(annotatedConfig, writableObject, this.passSettings(settings));
    }

    @Override
    public void dump(Object annotatedConfig, Writer writer, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(writer, "writer");
        Objects.requireNonNull(settings, "settings");
        this.dumpWithPassedSettings(annotatedConfig, writer, this.passSettings(settings));
    }

    /// Dumps with settings combined already, so they aren't passed through passSettings again.
    ///
    /// @param read the values a load read from `path` when it writes the file back, which keeps the
    ///   deprecated options they have; `null` for a dump
    /// @param beforeReplace run before the new file replaces an existing one; `null` for nothing
    private void dumpWithPassedSettings(
            Object annotatedConfig,
            Path path,
            Settings passed,
            @Nullable Map<String, @Nullable Object> read,
            @Nullable Runnable beforeReplace) {
        ConfigMigrator.checkRequired(annotatedConfig.getClass());
        ConfigStreams.writeFile(
                path,
                passed,
                writer ->
                        ConfigDumper.write(annotatedConfig, writer, passed, this.commentPrefix, this.valueWriter, read),
                beforeReplace);
    }

    private void dumpWithPassedSettings(Object annotatedConfig, WritableObject target, Settings passed) {
        if (target instanceof WritableFile(Path path)) {
            checkNotDirectory(path);
            this.dumpWithPassedSettings(annotatedConfig, path, passed, null, null);
            return;
        }
        // before the writer is opened, which nothing would close
        ConfigMigrator.checkRequired(annotatedConfig.getClass());
        this.dumpWithPassedSettings(annotatedConfig, target.writer(passed), passed);
    }

    private void dumpWithPassedSettings(Object annotatedConfig, Writer writer, Settings passed) {
        ConfigMigrator.checkRequired(annotatedConfig.getClass());
        try (writer) {
            ConfigDumper.write(annotatedConfig, writer, passed, this.commentPrefix, this.valueWriter, null);
            // one a user passes doesn't throw when it fails
            if (writer instanceof PrintWriter printWriter && printWriter.checkError()) {
                throw new IOException("The PrintWriter failed");
            }
        } catch (IOException e) {
            throw ConfigStreams.dumpFailure("writer", passed, e);
        }
    }

    @Override
    public String dumpToString(Object annotatedConfig, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(settings, "settings");
        StringWriter writer = new StringWriter();
        this.dumpWithPassedSettings(annotatedConfig, writer, this.passSettings(settings));
        return writer.toString();
    }

    @Override
    public void load(Object annotatedConfig, Path path, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(settings, "settings");
        // as dump does: a directory is never a config file
        checkNotDirectory(path);
        if (Files.notExists(path)) {
            // nothing to load, but a migration that isn't registered is reported all the same
            ConfigMigrator.checkRequired(annotatedConfig.getClass());
            return;
        }
        this.handlePathLoad(annotatedConfig, path, this.passSettings(settings));
    }

    @Override
    public void load(Object annotatedConfig, Map<String, @Nullable Object> values, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(settings, "settings");
        // empty values are read as every option missing, as from a file or a reader
        setMigrated(annotatedConfig, values, this.passSettings(settings));
    }

    @Override
    public void load(Object annotatedConfig, InputStream in, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(in, "in");
        Objects.requireNonNull(settings, "settings");
        Settings passed = this.passSettings(settings);
        this.loadWithPassedSettings(annotatedConfig, ConfigStreams.reader(in, passed), passed);
    }

    @Override
    public void load(Object annotatedConfig, Reader reader, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(reader, "reader");
        Objects.requireNonNull(settings, "settings");
        this.loadWithPassedSettings(annotatedConfig, reader, this.passSettings(settings));
    }

    /// Loads with settings combined already, so they aren't passed through passSettings again.
    private void loadWithPassedSettings(Object annotatedConfig, Reader reader, Settings passed) {
        setMigrated(annotatedConfig, this.read(reader, passed, "the configuration"), passed);
    }

    /// The values `reader` holds, which is closed afterwards.
    ///
    /// @param source what is read, for error messages
    /// @throws IllegalArgumentException if the text is not valid in the format
    private Map<String, @Nullable Object> read(Reader reader, Settings settings, String source) {
        try (reader) {
            return this.valueReader.read(withoutByteOrderMark(reader), settings);
        } catch (IOException e) {
            // Jackson's syntax errors are IOExceptions; the message of a charset's is just "Input length = 1"
            String reason =
                    e instanceof CharacterCodingException || e.getMessage() == null ? "" : ": " + e.getMessage();
            throw new UncheckedIOException("Could not read " + source + reason, e);
        } catch (UncheckedIOException e) {
            throw e;
        } catch (RuntimeException e) {
            // what the parsers throw for a syntax error doesn't name the file
            throw new IllegalArgumentException("Could not read " + source + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void loadFromString(Object annotatedConfig, String text, Settings settings) {
        Objects.requireNonNull(text, "text");
        this.load(annotatedConfig, new StringReader(text), settings);
    }

    @Override
    public void loadOrDump(Object annotatedConfig, Path path, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(settings, "settings");
        checkNotDirectory(path);
        Settings passed = this.passSettings(settings);
        if (Files.notExists(path)) {
            this.dumpWithPassedSettings(annotatedConfig, path, passed, null, null);
        } else {
            this.handlePathLoad(annotatedConfig, path, passed);
        }
    }

    @Override
    public <T> Map<String, T> resolveMultiple(
            Path dir, Supplier<T> configToResolveTo, WritableObject dumpFile, Settings settings) {
        Objects.requireNonNull(dir, "dir");
        Objects.requireNonNull(configToResolveTo, "configToResolveTo");
        Objects.requireNonNull(dumpFile, "dumpFile");
        Objects.requireNonNull(settings, "settings");
        // a missing directory is created below; only an existing non-directory is an error
        if (Files.exists(dir) && !Files.isDirectory(dir)) {
            throw new IllegalArgumentException(dir + " is not a directory!");
        }
        Settings passed = this.passSettings(settings);
        List<Path> configFiles;
        try {
            Files.createDirectories(dir);
            try (Stream<Path> paths = Files.list(dir)) {
                // sorted, so that the returned map has the same order on every file system
                configFiles = paths.filter(Files::isRegularFile)
                        .filter(this::hasConfigExtension)
                        .sorted()
                        .toList();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the configurations in " + dir, e);
        }
        if (configFiles.isEmpty()) {
            // the settings are combined already: they aren't passed through passSettings again
            this.dumpWithPassedSettings(configToResolveTo.get(), dumpFile, passed);
            return Collections.emptyMap();
        }
        boolean reportAll = passed.getOrThrow(ACDefaultSettings.REPORT_ALL_ERRORS);
        RuntimeException failure = null;
        Map<String, T> ret = new LinkedHashMap<>();
        for (Path path : configFiles) {
            T config = configToResolveTo.get();
            try {
                this.handlePathLoad(config, path, passed);
            } catch (IllegalArgumentException | UncheckedIOException e) {
                if (!reportAll) {
                    throw e;
                }
                // each names its file
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
            ret.put(fileName(path), config);
        }
        if (failure != null) {
            throw failure;
        }
        return ret;
    }

    /// The name of an entry of a directory, which always has one; only a root has none.
    private static String fileName(Path entry) {
        return Objects.requireNonNull(entry.getFileName(), "file name").toString();
    }

    /// Whether the name of `path` ends with one of the file extensions, ignoring case, so that
    /// `CONFIG.YML` is found too. An extension given without its dot (`"yml"`) gets one, so it
    /// doesn't match the end of any name (`"html"`).
    private boolean hasConfigExtension(Path path) {
        String fileName = fileName(path).toLowerCase(Locale.ROOT);
        for (String extension : this.fileExtensions) {
            String suffix = extension.toLowerCase(Locale.ROOT);
            if (fileName.endsWith(suffix.startsWith(".") ? suffix : "." + suffix)) {
                return true;
            }
        }
        return false;
    }

    /// The values the file at `path` holds.
    ///
    /// @param source what is read, for error messages
    private Map<String, @Nullable Object> readFile(Path path, Settings settings, String source) {
        Reader reader;
        try {
            // not Files.newBufferedReader: it always rejects malformed input, which this replaces by default
            reader = ConfigStreams.reader(Files.newInputStream(path), settings);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + source, e);
        }
        return this.read(reader, settings, source);
    }

    private void handlePathLoad(Object annotatedConfig, Path path, Settings settings) {
        String source = "the configuration " + path;
        Map<String, @Nullable Object> values = this.readFile(path, settings, source);
        MigrationResult migration = ConfigMigrator.migrate(annotatedConfig, values, settings, source);
        // whether the file is current and lacks only its version. An older one that was not migrated must
        // not get the new version
        boolean versionMissing = migration.isConfigVersionMissing()
                && migration.fromVersion() == migration.toVersion()
                && !values.isEmpty();
        // an empty file misses every option, so with GENERATE_NEW_OPTIONS it gets them written. A file
        // with options that can't be read is not written: load throws first
        boolean missingOptions =
                ConfigLoader.load(annotatedConfig, migration.values(), settings, source) || versionMissing;
        // a migrated file is always rewritten in the current version, also in formats that keep
        // GENERATE_NEW_OPTIONS off, once the old one is copied (unless BACKUP_MIGRATED_FILES is off).
        // It is copied only when the new one is complete: a dump that fails leaves the old version in
        // place, so each load would add another copy
        Runnable backup = migration.hasMigrated() && settings.getOrThrow(ACDefaultSettings.BACKUP_MIGRATED_FILES)
                ? () -> ConfigMigrator.backup(path, migration.fromVersion())
                : null;
        if (migration.hasMigrated()
                || (missingOptions && settings.getOrThrow(ACDefaultSettings.GENERATE_NEW_OPTIONS))) {
            // the deprecated options the file has stay in it
            try {
                this.dumpWithPassedSettings(annotatedConfig, path, settings, migration.values(), backup);
            } catch (UncheckedIOException e) {
                // the file can't be replaced, such as a read-only one; the config is loaded all the same. Any
                // other failure, such as text the charset can't hold, is one of the config or the disk
                if (!(e.getCause() instanceof FileSystemException)) {
                    throw e;
                }
                LOGGER.log(
                        System.Logger.Level.WARNING,
                        "{0} is loaded, but could not be written back with its {1}: {2}",
                        source,
                        migration.hasMigrated() ? "migrated options" : "missing options",
                        e.getCause());
            }
        }
    }

    /// `reader` past a leading byte order mark (U+FEFF), which editors such as Windows Notepad can
    /// write in UTF-8. Read as text, `.properties` made it part of the first key, so that option was
    /// missing and the file rewritten with its default, and TOML failed.
    private static Reader withoutByteOrderMark(Reader reader) throws IOException {
        if (reader.markSupported()) {
            reader.mark(1);
            if (reader.read() != BYTE_ORDER_MARK) {
                reader.reset();
            }
            return reader;
        }
        PushbackReader pushback = new PushbackReader(reader, 1);
        int first = pushback.read();
        if (first != -1 && first != BYTE_ORDER_MARK) {
            pushback.unread(first);
        }
        return pushback;
    }

    @Override
    public ConfigSchema schema(Object annotatedConfig, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(settings, "settings");
        return new ConfigSchema(SchemaGenerator.generate(annotatedConfig, this.passSettings(settings)));
    }

    @Override
    public MigrationResult dryMigrate(Object annotatedConfig, Path path, Settings settings) {
        Objects.requireNonNull(annotatedConfig, "annotatedConfig");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(settings, "settings");
        if (ConfigMigrator.versionOf(annotatedConfig.getClass()) == null) {
            throw new IllegalArgumentException(
                    annotatedConfig.getClass().getName() + " has no @ConfigVersion to migrate to");
        }
        checkNotDirectory(path);
        Settings passed = this.passSettings(settings);
        String source = "the configuration " + path;
        Map<String, @Nullable Object> values =
                Files.notExists(path) ? new LinkedHashMap<>() : this.readFile(path, passed, source);
        return ConfigMigrator.migrate(annotatedConfig, values, passed, source);
    }

    private Settings passSettings(Settings passed) {
        if (passed.equals(this.settings)) {
            return this.settings;
        }
        if (passed.immutable()) {
            throw new IllegalArgumentException("Settings passed to a ConfigResolver must be mutable");
        }
        return passed.combine(this.settings);
    }
}
