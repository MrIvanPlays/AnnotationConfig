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

import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.internal.MinMaxValidator;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.lang.annotation.Annotation;
import java.lang.annotation.RetentionPolicy;
import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;

/// Represents a placeholder for comments.
///
/// @author Ivan Pekov
/// @since 3.1.0
@NullMarked
public interface CommentPlaceholder extends Function<String, String> {

    /// Create a simple comment placeholder.
    ///
    /// @param toReplace placeholder to replace
    /// @param replacement replacement
    /// @return comment placeholder instance
    static CommentPlaceholder simple(String toReplace, String replacement) {
        Objects.requireNonNull(toReplace, "toReplace");
        Objects.requireNonNull(replacement, "replacement");
        return new CommentPlaceholder() {
            @Override
            public String replaces() {
                return toReplace;
            }

            @Override
            public String apply(String s) {
                return s.replace(toReplace, replacement);
            }
        };
    }

    /// Creates a placeholder for what a built-in annotation of the commented option allows, so that a
    /// comment doesn't repeat it:
    ///
    /// ```java
    /// registry.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MIN));
    /// registry.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MAX));
    ///
    /// @Comment("Between {min} and {max} players") // Between 1 and 100 players
    /// @Min(minInt = 1)
    /// @Max(maxInt = 100)
    /// private int players = 20;
    /// ```
    ///
    /// | Type                     | Replaces    | With                                                 |
    /// |--------------------------|-------------|------------------------------------------------------|
    /// | [AnnotationType#MIN]     | `{min}`     | the bound of [Min] (`0.0` for `@Min(minDouble = 0)`) |
    /// | [AnnotationType#MAX]     | `{max}`     | the bound of [Max]                                   |
    /// | [AnnotationType#ONE_OF]  | `{one_of}`  | the values of [OneOf], such as `easy, hard`          |
    /// | [AnnotationType#MATCHES] | `{matches}` | the regular expression of [Matches]                  |
    ///
    /// For another text, or an annotation of your own, use [#forAnnotation(String,Class,Function)],
    /// which also describes where the placeholder is replaced.
    ///
    /// @param type one of the types above
    /// @return comment placeholder instance
    /// @throws IllegalArgumentException if `type` is another type
    /// @since 3.2.0
    static CommentPlaceholder forAnnotation(AnnotationType type) {
        Objects.requireNonNull(type, "type");
        return switch (type) {
            case MIN ->
                forAnnotation(
                        "{min}",
                        Min.class,
                        min -> MinMaxValidator.minBound(null, min).toString());
            case MAX ->
                forAnnotation(
                        "{max}",
                        Max.class,
                        max -> MinMaxValidator.maxBound(null, max).toString());
            case ONE_OF -> forAnnotation("{one_of}", OneOf.class, oneOf -> String.join(", ", oneOf.value()));
            case MATCHES -> forAnnotation("{matches}", Matches.class, Matches::value);
            default ->
                throw new IllegalArgumentException("No comment placeholder for " + type.name()
                        + ": expected MIN, MAX, ONE_OF or MATCHES; for another annotation, pass its class");
        };
    }

    /// Creates a placeholder for a value of an annotation on the commented option, such as one of your
    /// own:
    ///
    /// ```java
    /// CommentPlaceholder.forAnnotation("{port}", Port.class, port -> port.min() + "-" + port.max())
    /// ```
    ///
    /// It is replaced in the comments of a field that has the annotation, and in those of a class that
    /// has it. Elsewhere the comment keeps `toReplace`, also where only an element type has the
    /// annotation: `List<@OneOf(...) String>`, or `@Max(...) int[]`, where `int @Max(...) []` is on the
    /// array itself.
    ///
    /// @param toReplace placeholder to replace
    /// @param annotation the class of the annotation, which needs [RetentionPolicy#RUNTIME]
    /// @param replacement gives the replacement for the annotation
    /// @param <A> the annotation
    /// @return comment placeholder instance
    /// @since 3.2.0
    static <A extends Annotation> CommentPlaceholder forAnnotation(
            String toReplace, Class<A> annotation, Function<? super A, String> replacement) {
        Objects.requireNonNull(toReplace, "toReplace");
        Objects.requireNonNull(annotation, "annotation");
        Objects.requireNonNull(replacement, "replacement");
        return new CommentPlaceholder() {
            @Override
            public String replaces() {
                return toReplace;
            }

            @Override
            public String apply(String s) {
                // without annotations there is nothing to replace it with
                return s;
            }

            @Override
            public String apply(String comment, AnnotationAccessor annotations) {
                if (annotations.isEmpty() || !comment.contains(toReplace)) {
                    return comment;
                }
                return annotations
                        .getAnnotation(annotation)
                        .map(found -> comment.replace(toReplace, replacement.apply(found)))
                        .orElse(comment);
            }
        };
    }

    /// Shall get what this `CommentPlaceholder` instance replaces (e.g. the placeholder).
    ///
    /// @return replaces what
    String replaces();

    /// Applies this placeholder to a comment of something with the given annotations. AnnotationConfig
    /// calls this method; by default it calls [#apply(Object)], which doesn't get the annotations.
    ///
    /// @param comment the comment
    /// @param annotations the annotations next to the comment: those of the field or the class it is on
    /// @return the comment with this placeholder replaced
    /// @see #forAnnotation(String,Class,Function)
    /// @since 3.2.0
    default String apply(String comment, AnnotationAccessor annotations) {
        return this.apply(comment);
    }

    /// Check whether the passed `CommentPlaceholder` instance matches/equals this instance.
    ///
    /// AnnotationConfig uses this method for unregistering placeholder objects in the
    /// [CommentPlaceholderRegistry]. If you do not intend to unregister placeholders, or the default
    /// implementation works for you, you don't need to override this method.
    ///
    /// @param other to check
    /// @return true if matches, false otherwise
    default boolean matches(CommentPlaceholder other) {
        return other.replaces().equals(this.replaces());
    }
}
