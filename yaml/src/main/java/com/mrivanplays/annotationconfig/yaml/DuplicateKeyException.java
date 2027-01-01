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

package com.mrivanplays.annotationconfig.yaml;

import java.io.Serial;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.YAMLException;

/// An explicit key occurs twice in one YAML mapping with [YamlConfig#REJECT_DUPLICATE_KEYS] on.
///
/// @since 3.2.0
@NullMarked
public final class DuplicateKeyException extends YAMLException {

    @Serial
    private static final long serialVersionUID = 1L;

    DuplicateKeyException(@Nullable Object key, Mark mark) {
        super("Duplicate key '" + key + "' at line " + (mark.getLine() + 1) + ", column " + (mark.getColumn() + 1));
    }

    DuplicateKeyException(org.yaml.snakeyaml.constructor.DuplicateKeyException cause) {
        super(cause.getMessage(), cause);
    }
}
