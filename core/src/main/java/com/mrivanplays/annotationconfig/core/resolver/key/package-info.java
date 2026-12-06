/// How keys are boxed into the maps a format writes and unboxed from those it reads. A
/// [KeyResolver] does it for a format: [KeyResolver#DEFAULT] keeps every key as it is, and
/// [DottedResolver] nests dotted keys (`a.b`) in maps.
package com.mrivanplays.annotationconfig.core.resolver.key;
