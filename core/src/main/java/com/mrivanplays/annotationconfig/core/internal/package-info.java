/// AnnotationConfig's implementation: the resolver (`ConfigResolverImpl`,
/// `ConfigDumper`, `ConfigLoader`), what is read once per class (`ClassInfo`, `FieldInfo`), checking
/// values (`FieldValidation` and the validators), `@Polymorphic`, migrations, JSON Schemas and
/// collecting the errors of a load.
///
/// Not API: anything here may change in any release, a patch release included. Use the other
/// packages instead. Every class is `@hidden`, and the javadoc build leaves out the package, as
/// javadoc doesn't allow `@hidden` on a package.
package com.mrivanplays.annotationconfig.core.internal;
