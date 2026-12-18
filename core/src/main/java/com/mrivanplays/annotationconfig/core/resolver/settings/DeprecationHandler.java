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

import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import org.jspecify.annotations.NullMarked;

/// Handles each [DeprecatedOption] a load finds in the file, such as to log it with the
/// application's own logger, to count it or to fail the load. The value of
/// [ACDefaultSettings#DEPRECATION_HANDLER].
///
/// ```java
/// DeprecationHandler handler = (path, deprecation) ->
///     logger.warn("'{}' is deprecated since {}", path, deprecation.since());
/// Settings settings = new Settings().put(ACDefaultSettings.DEPRECATION_HANDLER, handler);
/// ```
///
/// One handler serves every load with its settings, also from several threads at once, so it must be
/// thread-safe.
///
/// @since 3.2.0
/// @author Ivan Pekov
@NullMarked
@FunctionalInterface
public interface DeprecationHandler {

    /// The default handler: logs a warning with the option's path, [DeprecatedOption#since()] and
    /// [DeprecatedOption#message()] (logger `com.mrivanplays.annotationconfig.deprecation`). A
    /// handler that only adds to the warning can call it.
    DeprecationHandler DEFAULT = new DeprecationHandler() {
        private final System.Logger logger = System.getLogger("com.mrivanplays.annotationconfig.deprecation");

        @Override
        public void handle(String path, DeprecatedOption deprecation) {
            String message = deprecation.message();
            this.logger.log(
                    System.Logger.Level.WARNING,
                    "The option ''{0}'' is deprecated since {1}{2}",
                    path,
                    deprecation.since(),
                    message.isEmpty() ? "" : ": " + message);
        }
    };

    /// Called once for each deprecated option a load finds in the file, after the option is read. It
    /// is not called for an option that is missing, or written as an explicit `null`, which counts as
    /// missing.
    ///
    /// What it throws stops the load and is thrown as it is, also with
    /// [ACDefaultSettings#REPORT_ALL_ERRORS]. The options read before it keep their new values.
    ///
    /// @param path the dotted path of the option in the file, such as `limits.max-players`
    /// @param deprecation the annotation on the option's field
    void handle(String path, DeprecatedOption deprecation);
}
