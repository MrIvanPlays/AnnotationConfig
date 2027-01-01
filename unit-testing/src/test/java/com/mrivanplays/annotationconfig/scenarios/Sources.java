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

package com.mrivanplays.annotationconfig.scenarios;

/// The `@MethodSource`s of the scenario classes: the formats with what a topic needs.
public final class Sources {

    private static final String FORMAT = "com.mrivanplays.annotationconfig.scenarios.Format#";

    /// [Format#all()].
    public static final String ALL = FORMAT + "all";

    /// [Format#withSections()].
    public static final String WITH_SECTIONS = FORMAT + "withSections";

    /// [Format#withCommentedSections()].
    public static final String WITH_COMMENTED_SECTIONS = FORMAT + "withCommentedSections";

    /// [Format#withNulls()].
    public static final String WITH_NULLS = FORMAT + "withNulls";

    private Sources() {}
}
