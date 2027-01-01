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
