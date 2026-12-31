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

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// Config files on the file system: what dumping does to directories, permissions and links, empty
/// files, directories and file extensions.
class TestConfigFiles {

    private static final ConfigResolver RESOLVER = PropertyConfig.getConfigResolver();

    private static boolean posix() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    @Test
    void missingDirectoriesAreCreated(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("plugins").resolve("example").resolve("config.properties");
        // failed with a NoSuchFileException before
        RESOLVER.dump(new Subject(), file);
        Assertions.assertEquals("value=1\n", Files.readString(file));
    }

    @Test
    void aDumpThatFailsLeavesTheOldFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.properties");
        Files.writeString(file, "value=7\n");
        Assertions.assertThrows(RuntimeException.class, () -> RESOLVER.dump(new Broken(), file));
        Assertions.assertEquals("value=7\n", Files.readString(file));
        try (var files = Files.list(dir)) {
            Assertions.assertEquals(1, files.count(), "no temporary file is left");
        }
    }

    @Test
    void aDumpThatFailsCreatesNoFile(@TempDir Path dir) {
        Path file = dir.resolve("config.properties");
        Assertions.assertThrows(RuntimeException.class, () -> RESOLVER.dump(new Broken(), file));
        Assertions.assertTrue(Files.notExists(file));
    }

    @Test
    void aDumpToAWritableObjectThatFailsLeavesTheFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.properties");
        WritableObject target = WritableObject.createFromPath(file);
        // left an empty file, which the next call loaded as a config
        Assertions.assertThrows(RuntimeException.class, () -> RESOLVER.resolveMultiple(dir, Broken::new, target));
        Assertions.assertTrue(Files.notExists(file));

        Files.writeString(file, "value=7\n");
        Assertions.assertThrows(RuntimeException.class, () -> RESOLVER.dump(new Broken(), target));
        Assertions.assertEquals("value=7\n", Files.readString(file));
    }

    @Test
    void aDumpThatFailsHasTheExceptionOfTheWriterAsItsCause() {
        IOException full = new IOException("disk full");
        Assertions.assertSame(full, dumpFailure(new FailingWriter(full, false)).getCause());
        // also when only closing fails, as a buffer is written then
        Assertions.assertSame(full, dumpFailure(new FailingWriter(full, true)).getCause());

        OutputStream out = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw full;
            }
        };
        Assertions.assertSame(
                full,
                Assertions.assertThrows(UncheckedIOException.class, () -> RESOLVER.dump(new Subject(), out))
                        .getCause());
    }

    @Test
    void aPrintWriterThatFailsFailsTheDump() {
        // it swallows the exception, so there is no cause to pass on
        dumpFailure(new PrintWriter(new FailingWriter(new IOException("disk full"), false)));
    }

    private static UncheckedIOException dumpFailure(Writer writer) {
        return Assertions.assertThrows(UncheckedIOException.class, () -> RESOLVER.dump(new Subject(), writer));
    }

    /// Fails with `failure` when it is written to, or only when it is closed.
    private static final class FailingWriter extends Writer {

        private final IOException failure;
        private final boolean onClose;

        FailingWriter(IOException failure, boolean onClose) {
            this.failure = failure;
            this.onClose = onClose;
        }

        @Override
        public void write(char[] text, int from, int length) throws IOException {
            if (!this.onClose) {
                throw this.failure;
            }
        }

        @Override
        public void flush() {}

        @Override
        public void close() throws IOException {
            if (this.onClose) {
                throw this.failure;
            }
        }
    }

    @Test
    void anExistingFileKeepsItsPermissions(@TempDir Path dir) throws IOException {
        Assumptions.assumeTrue(posix(), "POSIX permissions");
        Path file = dir.resolve("config.properties");
        Files.writeString(file, "value=7\n");
        Set<PosixFilePermission> permissions = PosixFilePermissions.fromString("rw-rw-r--");
        Files.setPosixFilePermissions(file, permissions);
        RESOLVER.dump(new Subject(), file);
        // the file was replaced by a temporary file, readable by its owner only, before
        Assertions.assertEquals(permissions, Files.getPosixFilePermissions(file));
    }

    @Test
    void aNewFileGetsThePermissionsOfANewFile(@TempDir Path dir) throws IOException {
        Assumptions.assumeTrue(posix(), "POSIX permissions");
        Path plain = Files.createFile(dir.resolve("plain"));
        Path file = dir.resolve("config.properties");
        RESOLVER.dump(new Subject(), file);
        Assertions.assertEquals(Files.getPosixFilePermissions(plain), Files.getPosixFilePermissions(file));
    }

    @Test
    void aSymbolicLinkStaysALink(@TempDir Path dir) throws IOException {
        Path target = dir.resolve("real.properties");
        Files.writeString(target, "value=7\n");
        Path link = dir.resolve("config.properties");
        try {
            Files.createSymbolicLink(link, target.getFileName());
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("symbolic links can't be created here: " + e);
        }
        RESOLVER.dump(new Subject(), link);
        // the link was replaced by a regular file before
        Assertions.assertTrue(Files.isSymbolicLink(link));
        Assertions.assertEquals("value=1\n", Files.readString(target));
    }

    @Test
    void aLinkIsRelativeToTheRealDirectoryItIsIn(@TempDir Path dir) throws IOException {
        Path conf = Files.createDirectories(dir.resolve("app").resolve("conf"));
        Path shared = Files.createDirectories(dir.resolve("app").resolve("shared"));
        Path target = Files.writeString(shared.resolve("config.properties"), "value=7\n");
        Path linkedDir = dir.resolve("linked");
        try {
            Files.createSymbolicLink(linkedDir, conf);
            Files.createSymbolicLink(conf.resolve("config.properties"), Path.of("..", "shared", "config.properties"));
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("symbolic links can't be created here: " + e);
        }
        RESOLVER.dump(new Subject(), linkedDir.resolve("config.properties"));
        // was written to dir/shared
        Assertions.assertEquals("value=1\n", Files.readString(target));
        Assertions.assertTrue(Files.notExists(dir.resolve("shared")));
    }

    @Test
    void loadingADirectoryFails(@TempDir Path dir) {
        // returned without loading anything before, while dump rejected a directory
        Assertions.assertThrows(IllegalArgumentException.class, () -> RESOLVER.load(new Subject(), dir));
    }

    @Test
    void aByteOrderMarkIsSkipped(@TempDir Path dir) throws IOException {
        // UTF-8 with a byte order mark, as Windows Notepad can save it: it was read as part of the first
        // key, which was then missing and rewritten with its default
        String text = (char) 0xFEFF + "value=7\n";
        Path file = Files.writeString(dir.resolve("config.properties"), text);
        Subject config = new Subject();
        RESOLVER.load(config, file);
        Assertions.assertEquals(7, config.value);
        Assertions.assertEquals(text, Files.readString(file), "the file was rewritten");

        Subject read = new Subject();
        RESOLVER.loadFromString(read, text);
        Assertions.assertEquals(7, read.value);
    }

    @Test
    void aSerializerThatFailsWhileAFileIsWrittenBackFailsTheLoad(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("config.properties"), "value=7\n");
        // was taken for a file that can't be written, which is only logged
        Assertions.assertThrows(UncheckedIOException.class, () -> RESOLVER.load(new WithUnwritable(), file));
        Assertions.assertEquals("value=7\n", Files.readString(file));
    }

    static class Subject {

        int value = 1;
    }

    static class WithUnwritable {

        int value = 1;

        @Serializer(Unwritable.class)
        StringBuilder other = new StringBuilder();
    }

    static final class Unwritable implements ContextFreeFieldTypeSerializer<StringBuilder> {

        @Override
        public StringBuilder deserializeSimple(DataObject data) {
            return new StringBuilder(data.getAsString());
        }

        @Override
        public DataObject serializeSimple(StringBuilder value) {
            throw new UncheckedIOException(new NoSuchFileException("other"));
        }
    }

    @SuppressWarnings("unused")
    static class Broken {

        // dump requires every field to have a value
        String value = null;
    }
}
