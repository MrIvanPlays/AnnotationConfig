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

package com.mrivanplays.annotationconfig.examples;

import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.yaml.SectionObjectList;
import org.jspecify.annotations.NullMarked;

/// An example config, written to `examples/application-config.yaml`.
@SuppressWarnings("unused")
@NullMarked
public class ExampleConfigYaml extends ExampleConfig {

    @Comment("This is a section object list")
    private SectionObjectList<SectionObject> sectionObjectList =
            SectionObjectList.newBuilderForType(SectionObject.class)
                    .defaultValue("asdfp", new SectionObject(1, "lorem"))
                    .defaultValue("pepepepepe", new SectionObject(2, "ipsum"))
                    .build();

    // getters would go here
}
