/// The annotations a config class is written with.
///
/// - [Key] gives a field's option a key other than the field's name, and [Ignore] leaves a field
///   out of the config.
/// - [ConfigObject] makes a field a section, read and written from the fields of its object.
/// - [Comment] writes a comment, and [Multiline] writes a string over several lines.
/// - [Min], [Max], [OneOf] and [Matches] check the values that are read. Annotations of your own
///   are checked by the rules registered for them, see
///   [com.mrivanplays.annotationconfig.core.annotations.custom].
/// - [Validate] marks a method that checks the options of a class together.
/// - [Polymorphic] reads and writes one of several implementations of a type, chosen by the value
///   of a key.
/// - [ConfigVersion] gives a config a version, and its older files are migrated when they are
///   loaded.
/// - [RawConfig] receives the whole config, or section, as it was read.
package com.mrivanplays.annotationconfig.core.annotations;

import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
