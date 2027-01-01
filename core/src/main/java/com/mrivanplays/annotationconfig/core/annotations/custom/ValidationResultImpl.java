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

package com.mrivanplays.annotationconfig.core.annotations.custom;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/// @hidden
record ValidationResultImpl(
        @NonNull Result enumValue, @Nullable String invalidMessage) implements ValidationResult {

    static final ValidationResult VALID = new ValidationResultImpl(Result.SUCCESS);
    static final ValidationResult USE_DEFAULT = new ValidationResultImpl(Result.USE_DEFAULT);

    ValidationResultImpl(Result enumValue) {
        this(enumValue, null);
    }
}
