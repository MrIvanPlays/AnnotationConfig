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

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholder;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// The comments a config has before a format writes them: of a section's class, and with the values of
/// annotations.
@SuppressWarnings("unused")
class TestConfigComments extends YamlTesting {

    // <editor-fold desc="Comments">

    @Test
    void aSectionWithoutCommentGetsItsClassComment() {
        assertDump("""
            # Section without its own comment
            section:
              value: 1
            """, new SectionCommentHolder());
    }

    @Test
    void placeholdersTakeTheValuesOfAnnotations() {
        // only this class registers these texts
        List<CommentPlaceholder> placeholders =
                Stream.of(AnnotationType.MIN, AnnotationType.MAX, AnnotationType.ONE_OF, AnnotationType.MATCHES)
                        .map(CommentPlaceholder::forAnnotation)
                        .toList();
        placeholders.forEach(CommentPlaceholderRegistry.INSTANCE::registerPlaceholder);
        try {
            Assertions.assertEquals(dump(new Literal()), dump(new Constrained()));
            Assertions.assertEquals(
                    RESOLVER.schema(new Literal()).toJson(),
                    RESOLVER.schema(new Constrained()).toJson());
        } finally {
            placeholders.forEach(CommentPlaceholderRegistry.INSTANCE::unregisterPlaceholder);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Comments: subjects">

    @ConfigVersion(value = 1, comments = "version {min}")
    @Comment("a class has no {min}")
    static class Constrained {

        @Comment("from {min} to {max}")
        @Comment("not {one_of}")
        @Min(minInt = 1)
        @Max(maxInt = 5)
        public int amount = 2;

        @Comment("at least {min}")
        @Min(minDouble = 0.5)
        public double factor = 1.5;

        @Comment("one of {one_of}")
        @OneOf({"easy", "hard"})
        public String mode = "easy";

        @Comment("each one of {one_of}")
        public List<@OneOf({"a", "b"}) String> elements = List.of("a");

        @ConfigObject
        public ConstrainedSection section = new ConstrainedSection();
    }

    static class ConstrainedSection {

        @Comment("like {matches}")
        @Matches("#[0-9a-f]{6}")
        public String color = "#ffaa00";
    }

    @ConfigVersion(value = 1, comments = "version {min}")
    @Comment("a class has no {min}")
    static class Literal {

        @Comment("from 1 to 5")
        @Comment("not {one_of}")
        @Min(minInt = 1)
        @Max(maxInt = 5)
        public int amount = 2;

        @Comment("at least 0.5")
        @Min(minDouble = 0.5)
        public double factor = 1.5;

        @Comment("one of easy, hard")
        @OneOf({"easy", "hard"})
        public String mode = "easy";

        @Comment("each one of {one_of}")
        public List<@OneOf({"a", "b"}) String> elements = List.of("a");

        @ConfigObject
        public LiteralSection section = new LiteralSection();
    }

    static class LiteralSection {

        @Comment("like #[0-9a-f]{6}")
        @Matches("#[0-9a-f]{6}")
        public String color = "#ffaa00";
    }

    static class SectionCommentHolder {

        @ConfigObject
        public CommentedSection section = new CommentedSection();
    }

    @Comment("Section without its own comment")
    public static class CommentedSection {

        public int value = 1;
    }

    // </editor-fold>
}
