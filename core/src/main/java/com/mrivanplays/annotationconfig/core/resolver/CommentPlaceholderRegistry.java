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

import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comments;
import com.mrivanplays.annotationconfig.core.internal.SerializationAccess;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.jspecify.annotations.NullMarked;

/// Represents a registry for placeholders for [`comments`][Comment] content. These are applied
/// before the comments are pushed to the [ValueWriter].
///
/// Placeholders are applied in the order they were registered, and there is at most one placeholder
/// per replaced text: registering a placeholder that
/// [`matches`][CommentPlaceholder#matches(CommentPlaceholder)] a registered one replaces it.
///
/// The registry is safe to use from several threads.
///
/// @since 3.0.1
/// @author Ivan Pekov
@NullMarked
public enum CommentPlaceholderRegistry {
    INSTANCE;

    // Applying placeholders is frequent and changing them rare, so the list is copy-on-write:
    // applying iterates a snapshot without locking. Changes lock on the list, so that finding an
    // entry and changing it is one step.
    private final List<CommentPlaceholder> placeholders = new CopyOnWriteArrayList<>();

    /// Register a placeholder.
    ///
    /// Since this is a very limiting API, newer AnnotationConfig versions provide a [`comment
    /// placeholder`][CommentPlaceholder] object with an appropriate method [`to
    /// register`][#registerPlaceholder(CommentPlaceholder)]. Migration to using that is **strongly**
    /// encouraged.
    ///
    /// @param toReplace value to replace
    /// @param replacement replacement value
    /// @deprecated use [#registerPlaceholder(CommentPlaceholder)]
    @Deprecated(since = "3.1.0")
    public void registerPlaceholder(String toReplace, String replacement) {
        this.registerPlaceholder(CommentPlaceholder.simple(toReplace, replacement));
    }

    /// Register a new [`comment placeholder`][CommentPlaceholder]. If a registered placeholder
    /// [`matches`][CommentPlaceholder#matches(CommentPlaceholder)] it, that placeholder is replaced
    /// and the new one takes its place in the order placeholders are applied in.
    ///
    /// @param placeholder placeholder to register
    /// @since 3.1.0
    public void registerPlaceholder(CommentPlaceholder placeholder) {
        Objects.requireNonNull(placeholder, "placeholder");
        synchronized (this.placeholders) {
            for (int i = 0; i < this.placeholders.size(); i++) {
                if (this.placeholders.get(i).matches(placeholder)) {
                    this.placeholders.set(i, placeholder);
                    return;
                }
            }
            this.placeholders.add(placeholder);
        }
    }

    /// Unregister a placeholder.
    ///
    /// @param placeholder placeholder to unregister
    /// @since 3.1.0
    public void unregisterPlaceholder(CommentPlaceholder placeholder) {
        Objects.requireNonNull(placeholder, "placeholder");
        synchronized (this.placeholders) {
            this.placeholders.removeIf(registered -> registered.matches(placeholder));
        }
    }

    /// Check whether a placeholder has already been registered.
    ///
    /// @param placeholder placeholder to check
    /// @return true if registered, false otherwise
    /// @since 3.1.0
    public boolean hasPlaceholder(CommentPlaceholder placeholder) {
        Objects.requireNonNull(placeholder, "placeholder");
        for (CommentPlaceholder registered : this.placeholders) {
            if (registered.equals(placeholder) || registered.matches(placeholder)) {
                return true;
            }
        }
        return false;
    }

    /// Check whether this placeholder registry has any placeholders to apply.
    ///
    /// @return false if empty, true otherwise
    /// @since 3.1.0
    public boolean hasPlaceholders() {
        return !this.placeholders.isEmpty();
    }

    /// Returns a new mutable list with the inputted `comments`, with all the registered placeholders
    /// applied.
    ///
    /// @param comments comments to apply placeholders to
    /// @return comments with applied placeholders
    public List<String> applyPlaceholders(List<String> comments) {
        return this.applyPlaceholders(comments, AnnotationAccessor.EMPTY);
    }

    /// The same as [#applyPlaceholders(List)], with the annotations that
    /// [`annotation placeholders`][CommentPlaceholder#forAnnotation(String, Class, Function)] take their values from.
    ///
    /// @param comments comments to apply placeholders to
    /// @param accessor the annotations of the field or the class the comments are on
    /// @return comments with applied placeholders
    /// @since 3.2.0
    public List<String> applyPlaceholders(List<String> comments, AnnotationAccessor accessor) {
        Objects.requireNonNull(comments, "comments");
        Objects.requireNonNull(accessor, "accessor");
        // always a copy, also when there is nothing to replace, so the input is never handed back
        List<String> ret = new ArrayList<>(comments.size());
        for (String comment : comments) {
            ret.add(this.applyPlaceholders(comment, accessor));
        }
        return ret;
    }

    /// Applies (if there are any) placeholders to the specified [`comments`][Comments] and maps to a
    /// new mutable [List] of the comment values.
    ///
    /// @param annotation bulk representation of the [`comment`][Comment] annotation
    /// @return list of parsed comments
    /// @since 3.1.0
    public List<String> applyPlaceholders(Comments annotation) {
        return this.applyPlaceholders(annotation, AnnotationAccessor.EMPTY);
    }

    /// The same as [#applyPlaceholders(Comments)], with the annotations that
    /// [`annotation placeholders`][CommentPlaceholder#forAnnotation(String,Class,Function)] take their values from.
    ///
    /// @param annotation bulk representation of the [`comment`][Comment] annotation
    /// @param accessor the annotations of the field or the class the comments are on
    /// @return list of parsed comments
    /// @since 3.2.0
    public List<String> applyPlaceholders(Comments annotation, AnnotationAccessor accessor) {
        Objects.requireNonNull(annotation, "annotation");
        Objects.requireNonNull(accessor, "accessor");
        List<String> ret = new ArrayList<>(annotation.value().length);
        for (Comment comment : annotation.value()) {
            ret.add(this.applyPlaceholders(comment.value(), accessor));
        }
        return ret;
    }

    /// Helper method, accepting the [`comment`][Comment] annotation, to parse placeholders on a
    /// single comment.
    ///
    /// @param annotation the comment annotation
    /// @return comment with parsed placeholders
    /// @since 3.1.0
    public String applyPlaceholders(Comment annotation) {
        return this.applyPlaceholders(annotation, AnnotationAccessor.EMPTY);
    }

    /// The same as [#applyPlaceholders(Comment)], with the annotations that
    /// [`annotation placeholders`][CommentPlaceholder#forAnnotation(String,Class,Function)] take their values from.
    ///
    /// @param annotation the comment annotation
    /// @param accessor the annotations of the field or the class the comments are on
    /// @return comment with parsed placeholders
    /// @since 3.2.0
    public String applyPlaceholders(Comment annotation, AnnotationAccessor accessor) {
        Objects.requireNonNull(annotation, "annotation");
        Objects.requireNonNull(accessor, "accessor");
        return this.applyPlaceholders(annotation.value(), accessor);
    }

    /// Applies (if there are any) placeholders to the specified comment, in the order they were
    /// registered.
    ///
    /// @param comment comment to apply placeholders to
    /// @return comment with parsed placeholders
    /// @since 3.1.0
    public String applyPlaceholders(String comment) {
        return this.applyPlaceholders(comment, AnnotationAccessor.EMPTY);
    }

    /// The same as [#applyPlaceholders(String)], with the annotations that
    /// [`annotation placeholders`][CommentPlaceholder#forAnnotation(String,Class,Function)] take their values from.
    ///
    /// @param comment comment to apply placeholders to
    /// @param accessor the annotations of the field or the class the comments are on
    /// @return comment with parsed placeholders
    /// @since 3.2.0
    public String applyPlaceholders(String comment, AnnotationAccessor accessor) {
        Objects.requireNonNull(comment, "comment");
        Objects.requireNonNull(accessor, "accessor");
        AnnotationAccessor own = SerializationAccess.get().own(accessor);
        String ret = comment;
        for (CommentPlaceholder placeholder : this.placeholders) {
            ret = placeholder.apply(ret, own);
        }
        return ret;
    }
}
