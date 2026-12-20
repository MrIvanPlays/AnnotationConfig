/// Serializers for types that AnnotationConfig doesn't read and write itself:
/// [UuidToStringSerializer], [UriToStringSerializer], [DurationSerializer] and
/// [LocaleToStringSerializer]. None is registered by default: register the ones you use in [SerializerRegistry].
package com.mrivanplays.annotationconfig.core.serialization.helpers;

import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
