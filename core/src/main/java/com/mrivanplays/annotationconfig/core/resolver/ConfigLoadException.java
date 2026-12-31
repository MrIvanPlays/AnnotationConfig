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

package com.mrivanplays.annotationconfig.core.resolver;

import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import java.io.Serial;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Thrown by a load when an option could not be read: it names the option and what was loaded. With
/// [ACDefaultSettings#REPORT_ALL_ERRORS] on it lists every option that could not be read, in the order they were read;
/// otherwise only the first, as loading stops there. Each failure is also a suppressed exception of this one.
///
/// ```java
/// try {
///   resolver.load(config, path, new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true));
/// } catch (ConfigLoadException e) {
///   for (ConfigLoadException.Problem problem : e.problems()) {
///     logger.warn(problem.key() + ": " + problem.cause().getMessage());
///   }
/// }
/// ```
///
/// @author Ivan Pekov
/// @since 3.1.1
@NullMarked
public final class ConfigLoadException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    // not serialized: a problem's value can be of any type. Null once deserialized
    private final transient @Nullable List<Problem> problems;

    /// Creates a new exception for `problems`.
    ///
    /// @param source what was loaded, for the message, such as `"the configuration config.yml"`
    /// @param problems the options that could not be read; at least one
    public ConfigLoadException(String source, List<Problem> problems) {
        super(message(Objects.requireNonNull(source, "source"), problems));
        List<Problem> copy = List.copyOf(problems);
        this.problems = copy;
        for (Problem problem : copy) {
            this.addSuppressed(problem.cause());
        }
    }

    private static String message(String source, List<Problem> problems) {
        if (problems.isEmpty()) {
            throw new IllegalArgumentException("No problems");
        }
        StringBuilder message = new StringBuilder();
        message.append(problems.size())
                .append(problems.size() == 1 ? " option" : " options")
                .append(" of ")
                .append(source)
                .append(" could not be read:");
        for (Problem problem : problems) {
            message.append("\n- ");
            // empty for a @Validate method of the config itself
            if (!problem.key().isEmpty()) {
                message.append('\'').append(problem.key()).append("': ");
            }
            message.append(problem.cause().getMessage());
        }
        return message.toString();
    }

    /// The options that could not be read, in the order they were read.
    ///
    /// The problems are not serialized, as their values can be of any type: an exception that was
    /// deserialized has none. Its message and suppressed exceptions still list them.
    ///
    /// @return the problems, which can't be modified; never empty, unless this exception was
    ///   deserialized
    public List<Problem> problems() {
        return this.problems != null ? this.problems : List.of();
    }

    /// An option that could not be read, or a config or section that a [Validate] method rejected.
    ///
    /// @param key the option's key, with the keys of the sections it is in, joined by dots (
    ///   `server.port`); empty for the config itself. Since 3.2.1, for a value in the option's value that could
    ///   not be read, where it is: `servers[1].port`
    /// @param value the value read from the file, as it is. Can be null
    /// @param cause why it could not be read: what the serializer, rule or [Validate] method failed with
    /// @since 3.1.1
    public record Problem(String key, @Nullable Object value, RuntimeException cause) {

        /// Creates a new problem.
        ///
        /// @param key the option's key
        /// @param value the value read from the file, as it is. Can be null
        /// @param cause why it could not be read
        public Problem {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(cause, "cause");
        }
    }
}
