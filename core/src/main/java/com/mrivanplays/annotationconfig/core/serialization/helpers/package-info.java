/// Serializers for types that AnnotationConfig doesn't read and write itself:
/// [UuidToStringSerializer], [UriToStringSerializer] and [DurationSerializer]. None is registered
/// by default: register the ones you use in
/// [com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry].
package com.mrivanplays.annotationconfig.core.serialization.helpers;
