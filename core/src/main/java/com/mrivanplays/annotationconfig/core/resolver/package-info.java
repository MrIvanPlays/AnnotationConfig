/// Loading and dumping configs.
///
/// A [ConfigResolver] loads the fields of a config object from a file, reader or map, and dumps
/// them. Each format's entry point (`PropertyConfig`, `YamlConfig`, ...) hands out its resolver; a
/// new format is a resolver created with [ConfigResolver#newBuilder()] from the format's
/// [ValueWriter] and [ValueReader], which get [WritableObject]s and [MultilineString]s.
///
/// - [ConfigSchema]: the JSON Schema of a config's files, for editors to complete and check them
/// - [ConfigLoadException]: every option a load couldn't read, with
///   [ACDefaultSettings#REPORT_ALL_ERRORS]; [ValidateException] is the cause of what a `@Validate` method
///   rejected
/// - [NoOptionsException]: a file that is a list or text
/// - [FileNotWrittenException]: a dump whose file can't be written
/// - [CommentPlaceholderRegistry]: placeholders replaced in comments when they are written
///
/// Key resolvers, settings and migrations are in the packages below this one.
package com.mrivanplays.annotationconfig.core.resolver;

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
