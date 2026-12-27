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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.ConfigCharset;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Writes config files, and opens the readers and writers of files and streams, in the `CONFIG_CHARSET` of the
/// settings.
///
/// @hidden
@NullMarked
public final class ConfigStreams {

    private static final ConfigCharset DEFAULT = new ConfigCharset(StandardCharsets.UTF_8, false);

    private ConfigStreams() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    private static ConfigCharset charset(Settings settings) {
        // settings a user passes to WritableObject#writer(Settings) need not hold the defaults
        return settings.get(ACDefaultSettings.CONFIG_CHARSET).orElse(DEFAULT);
    }

    /// Given a charset, a reader replaces malformed bytes; given a decoder, it fails on them.
    static Reader reader(InputStream in, Settings settings) {
        ConfigCharset charset = charset(settings);
        return charset.strict()
                ? new InputStreamReader(in, charset.charset().newDecoder())
                : new InputStreamReader(in, charset.charset());
    }

    /// Given a charset, a writer replaces text the charset can't hold; given an encoder, it fails.
    public static PrintWriter writer(OutputStream out, Settings settings) {
        ConfigCharset charset = charset(settings);
        return new FailureWriter(
                charset.strict()
                        ? new OutputStreamWriter(out, charset.charset().newEncoder())
                        : new OutputStreamWriter(out, charset.charset()));
    }

    /// A writer to `path`, which is created or replaced. It always fails on text the charset can't
    /// hold, also when the charset isn't strict: a replaced character would be lost from the file.
    public static PrintWriter fileWriter(Path path, Settings settings) throws IOException {
        return new FailureWriter(Files.newBufferedWriter(path, charset(settings).charset()));
    }

    /// The error for `writer`, which failed: with why it did, if it is one of this class.
    static IOException failure(PrintWriter writer, Settings settings) {
        IOException cause = writer instanceof FailureWriter failed ? failed.failure() : null;
        String reason = cause instanceof CharacterCodingException
                ? ": its CONFIG_CHARSET, " + charset(settings).charset() + ", can't hold all of its text"
                : "";
        return new IOException("Failed to write configuration" + reason, cause);
    }

    /// Writes the file `path` with `content`. An existing file is replaced only once the new one is
    /// complete, and a file that couldn't be written is removed.
    ///
    /// @param beforeReplace run once the new content is complete, before it replaces an existing
    ///   file; not run if writing it failed. `null` for nothing
    static void writeFile(Path path, Settings settings, Content content, @Nullable Runnable beforeReplace) {
        Path unfinished = null;
        try {
            // a symbolic link stays a link: the file it points to is written
            Path target = followLinks(path.toAbsolutePath());
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (Files.notExists(target)) {
                // nothing to keep if writing fails, so the file is written in place, and gets the
                // permissions a new file gets; a temporary file is only readable by its owner
                unfinished = target;
                writeTo(target, settings, content);
                unfinished = null;
                return;
            }
            // only a root has no name, and the callers reject a directory or write a loaded file
            Path name = Objects.requireNonNull(target.getFileName(), "file name");
            // a path with a file name has a parent, as it is absolute; null would be the temp directory
            Path tmp = Files.createTempFile(Objects.requireNonNull(parent, "parent"), name + ".", ".tmp");
            unfinished = tmp;
            writeTo(tmp, settings, content);
            // the temporary file is only readable by its owner; the config keeps its permissions
            //noinspection ConstantValue: null where the file system has no POSIX permissions
            if (Files.getFileAttributeView(target, PosixFileAttributeView.class) != null) {
                Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(target));
            }
            if (beforeReplace != null) {
                beforeReplace.run();
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            unfinished = null;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to dump configuration to " + path, e);
        } finally {
            if (unfinished != null) {
                try {
                    Files.deleteIfExists(unfinished);
                } catch (IOException e) {
                    // best effort
                }
            }
        }
    }

    private static void writeTo(Path file, Settings settings, Content content) throws IOException {
        try (PrintWriter writer = fileWriter(file, settings)) {
            content.write(writer);
        }
    }

    /// The file `path` points to, following symbolic links, also to a file that is missing.
    private static Path followLinks(Path path) throws IOException {
        Path current = path;
        // a cycle of links is not followed forever
        for (int i = 0; i < 40 && Files.isSymbolicLink(current); i++) {
            Path link = Files.readSymbolicLink(current);
            Path parent = current.getParent();
            current = (parent == null ? link : parent.resolve(link)).normalize();
        }
        return current;
    }

    /// A `PrintWriter` that knows why writing failed: `PrintWriter` itself only knows that it did.
    private static final class FailureWriter extends PrintWriter {

        FailureWriter(Writer out) {
            super(new Remembering(out));
        }

        @Nullable
        IOException failure() {
            return ((Remembering) this.out).failure;
        }
    }

    /// Writes to `out` and keeps the exception that failed with.
    private static final class Remembering extends Writer {

        private final Writer out;
        private @Nullable IOException failure;

        Remembering(Writer out) {
            this.out = out;
        }

        @Override
        public void write(char[] text, int from, int length) throws IOException {
            try {
                this.out.write(text, from, length);
            } catch (IOException e) {
                this.failure = e;
                throw e;
            }
        }

        @Override
        public void flush() throws IOException {
            try {
                this.out.flush();
            } catch (IOException e) {
                this.failure = e;
                throw e;
            }
        }

        @Override
        public void close() throws IOException {
            this.out.close();
        }
    }

    /// Writes the content of a file.
    interface Content {

        void write(PrintWriter writer) throws IOException;
    }
}
