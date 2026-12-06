/// AnnotationConfig maps the fields of annotated Java objects to config files and back. This
/// package holds the `.properties` format, [PropertyConfig]; the other formats have modules of
/// their own (`YamlConfig`, `JsonConfig` and `TomlConfig`).
///
/// - [com.mrivanplays.annotationconfig.core.annotations]: the annotations a config class is written
///   with
/// - [com.mrivanplays.annotationconfig.core.resolver]: loading and dumping configs, and what a
///   format implements
/// - [com.mrivanplays.annotationconfig.core.serialization]: how values are read from and written to
///   a config, and custom serializers
/// - [com.mrivanplays.annotationconfig.core.utils]: helpers AnnotationConfig uses, exposed for
///   users who find them useful
package com.mrivanplays.annotationconfig.core;
