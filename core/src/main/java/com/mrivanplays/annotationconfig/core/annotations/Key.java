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

package com.mrivanplays.annotationconfig.core.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/// Sets the key of a field. Without an explicit key, [ToDotted] takes precedence over the
/// declaring class's [Naming]. Without either, the key is the field name.
///
/// @author Ivan Pekov
/// @since 1.0.0
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Key {

    /// Key value.
    ///
    /// @return key
    String value();

    /// Annotation, which, if put on a field, uses the field's name turned from camel case into a
    /// dotted key as the field's key: `maxPlayers` becomes `max.players`.
    ///
    /// A new part starts at every upper case letter that follows a lower case letter or a digit, and
    /// at the last upper case letter of a run that a lower case letter follows, and every letter is
    /// written in lower case. So `maxHTTPConnections` becomes `max.http.connections`, `useHTTP`
    /// becomes `use.http`, `server2Port` becomes `server2.port`, and `URL` and `MAX_SIZE` become
    /// `url` and `max_size`.
    ///
    /// The key is then used as a dotted [Key] would be. On an option or a section ([ConfigObject]) of
    /// the config or of a section, it is nested in YAML, JSON and TOML (`max.players` is the option
    /// `players` in the section `max`) and written as it is in `.properties`. On a field of a record
    /// or another data type (on a record component it goes to the component's field), it is one key
    /// that holds a dot. If the field also has a [Key], the [Key]'s value is used and this annotation
    /// has no effect.
    ///
    /// @since 3.1.2
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface ToDotted {}

    /// Sets how the names of fields declared by this class become keys. A field's [Key] or
    /// [ToDotted] takes precedence.
    ///
    /// ```java
    /// @Key.Naming(Key.Naming.Style.KEBAB_CASE)
    /// class ServerConfig {
    ///     int maxPlayers = 100; // max-players
    ///
    ///     @Key("motd")
    ///     String messageOfTheDay = "Hello!";
    /// }
    /// ```
    ///
    /// Each class chooses its own style. A section's field in the enclosing config follows the
    /// enclosing class's style, while the options inside follow the section class's style. Fields
    /// inherited from a parent keep the parent's style, and a subclass doesn't inherit the style:
    /// annotate it too. This also applies to record components through their fields. Map entries keep
    /// their keys.
    ///
    /// @since 3.2.0
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    @interface Naming {

        /// @return the style for fields declared by this class
        Style value();

        /// The styles for [Naming]. Except for [#IDENTITY], they split and lowercase the field name
        /// as [ToDotted] does, changing only the separator. Existing underscores are preserved, except
        /// by [#KEBAB_CASE].
        ///
        /// @since 3.2.0
        enum Style {
            /// Keeps the field name, as without [Naming].
            IDENTITY,
            /// `maxHTTPConnections` becomes `max-http-connections`, and `MAX_SIZE` becomes `max-size`.
            KEBAB_CASE,
            /// `maxHTTPConnections` becomes `max_http_connections`.
            SNAKE_CASE,
            /// `maxHTTPConnections` becomes `max.http.connections`, with the same nesting as [ToDotted].
            DOTTED
        }
    }
}
