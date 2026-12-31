/// How values are read from and written to a config.
///
/// AnnotationConfig reads and writes scalars, lists, sets, arrays, maps, enums, records and objects
/// of custom data types itself. A [FieldTypeSerializer] (or a [ContextFreeFieldTypeSerializer],
/// which needs only the value) registered in [SerializerRegistry] does it for a type instead.
/// Values reach it as a [DataObject] (built with a [DataObjectBuilder]), with a
/// [SerializationContext] and an [AnnotationAccessor] for what is known about the field, and
/// [SimpleValueSerializer] hands values back to the default serializer. [AdvancedEnumSerializer]
/// writes enum constants as words (`accept only true`) and reads them in any word order.
///
/// A [NestedReadException] says which value in a list, map or object could not be read.
///
/// Serializers for some common types are in
/// [com.mrivanplays.annotationconfig.core.serialization.helpers].
package com.mrivanplays.annotationconfig.core.serialization;
