# CLAUDE.md

AnnotationConfig: a Java library that maps annotated Java objects to config files and back.
Java 25, Maven multi-module build.

## Project state

- The version is `3.2.0-SNAPSHOT` and not released yet. The last release is 3.1.2 (on Maven
  Central, tag `3.1.2`). 3.2.0 may make breaking changes that the maintainer decided on; propose
  any other one rather than making it. They are listed under a `### Breaking changes` heading of
  the version's `CHANGELOG.md` section, as 3.1.0 did, and their commits are marked with `!` and a
  `BREAKING CHANGE:` footer. Every user-visible change goes into a section of `CHANGELOG.md` for
  the next version (add it with the first one). Changes are compared with 3.1.2
  (`git show 3.1.2:<path>`), not with earlier commits since then: what something new in the next
  version does is described in its own section, not as a change or a fix.
- Decisions made on purpose, don't change them without asking:
  - An empty string in a config is read as `""`, not as no value; empty numbers are no value.
    Read into a list, set, array or map field it is no elements or entries, in every format
    (`DefaultSerializer#asList`, `#readValue`), so `.properties` reads back the empty list it writes
    as `names=`. An empty element stays one (`- ''` is `[""]`), and so does blank text. Until 3.1.2
    only `.properties` did this, through an identity-checked marker string; 3.2.0 made it general
    (a breaking change) and removed the marker.
  - Static fields are skipped unless `ACDefaultSettings.FIND_STATIC_FIELDS` is set.
  - TOML keeps `GENERATE_NEW_OPTIONS` off. Dotted `@Key`s are nested in every format except
    `.properties`: YAML and JSON use `DottedResolver`, TOML a key resolver in `TomlConfig` that
    first reads the key as one quoted key (`'a.b' = 1`, how 3.0.x wrote it) so existing TOML files
    keep loading, and otherwise uses `DottedResolver`.
  - `@Min` / `@Max` members default to the bound that never rejects (`MIN_VALUE` / `MAX_VALUE`,
    infinities), so `-1` is a usable bound.
  - Every module `pom.xml` repeats `url`, `developers`, `licenses` and `scm`: Maven Central requires
    them in each published POM. Don't remove them as duplicates of the parent's.
  - Settings passed to `load` / `dump` are filled with the resolver's settings
    (`ConfigResolverImpl#passSettings` calls `combine` on them), which is why they must be mutable.
  - A decimal read into a whole-number field (`int`, `long`, `BigInteger`, ...) is cut at its
    decimal point (`8080.9` is `8080`), not rejected.
  - Booleans: `true`, `yes` and `on` (any case) are `true`, anything else is `false`, never an
    error (`DataObject#parseBoolean`, used by `getAsBoolean` and the default serializer). Making
    unknown values fail would be a breaking change.
  - `@RejectNull` and `NullReadHandleOption.FAIL` (`FieldValidation#checkNullRead`) reject an
    option read as no value (an empty number, a serializer returning `null`), in config fields,
    sections, data-type fields and record components. A missing option is never read, so never
    rejected, and an explicit `null` (`port: ~`) counts as missing; a missing record component
    with `@RejectNull` keeps its value even with `SET_NULL`. Adding `FAIL` breaks exhaustive
    `switch`es over the enum, which the maintainer accepted.
  - YAML is read as YAML 1.1, SnakeYAML's default: `yes`, `no`, `on` and `off` are booleans there.
  - `-0.0` reads back as `0.0` in JSON, JSON5 and TOML (their parsers read decimals as
    `BigDecimal`): zero has no sign, so it isn't fixed. Neither is SnakeYAML reading NEL (U+0085)
    in a map key back as a space: no workarounds for SnakeYAML in the writer.
  - `TomlConfig` registers the `java.time` serializers in the shared `SerializerRegistry` on first
    use; they write native TOML date-times when the settings hold `MAPPER_KEY`, strings otherwise.
  - Kept as they are: the name `SHOULD_REVERSE_FIELDS` (`true` means declaration order),
    `DefaultSerializer`'s `LOGGER` warning and the `LOGGER` error that replaced its
    `printStackTrace()` (in `currentValue`), `DataObject#putAll` and `@author claude, Ivan Pekov`.
  - `ConfigResolver` is not meant to be implemented (its Javadoc and the README say so): resolvers
    are created with its builder. Adding abstract methods to it is not a breaking change, also in
    a patch release; `ValueWriter` and `ValueReader`, which users do implement, get default
    methods.
  - `.properties` files have only the `.properties` extension: `.conf` usually means HOCON, so
    `resolveMultiple` would read other `.conf` files as `.properties`. 3.0.3 didn't register it
    either.

## Modules

- `core`: annotations (`@Key`, `@Comment`, `@ConfigObject`, `@Min`, `@Max`, ...), the resolver,
  serialization, settings and the `.properties` format (`PropertyConfig`)
- `yaml`, `json`, `toml`: one module per format, each depending on `core`
- `examples`: usage examples, compiled as part of the build
- `unit-testing`: the tests of every module, see [Tests](#tests)
- Reflection is read once per class: `core.internal.ClassInfo` (a `ClassValue`) holds each class's
  `FieldInfo`s (key, annotations, generic type, raw comments) and its `ConfigLayout` (the commented
  classes and the fields to write and read, in order) per combination of the three settings that
  shape it, and `AnnotatedConfigResolver`, `SchemaGenerator` and `DefaultSerializer` use it. Its
  `elementTypes`, `bound` (a wildcard's lower bound, else its upper bound) and `innermostElement`
  are the one place that walks annotated types for the rules, element serializers and the schema.
  Comment placeholders are applied on every dump, and serializers are looked up on every use, as
  both registries can change at runtime.
- `core.internal.FieldValidation` applies the `AnnotationRule`s of `annotations.custom.AnnotationRules`
  (the public registry) to a read value. They replaced `CustomAnnotationRegistry` and its
  validators, removed in 3.2.0 (a breaking change; `writeValue`'s job is `@Serializer`'s). Every
  path that sets a value uses it: config fields and `@ConfigObject` sections
  (`AnnotatedConfigResolver#setFields`, `#passesRules`; a section is checked as one value with its
  field's rules once it is read: one filled field by field, `#fill`, records how to set back every
  field `setField` sets and does so when a rule rejects it or keeps the default), the fields of
  custom data types (also of a type with one
  field, read from the bare value) and record components (`DefaultSerializer`). `@Min`, `@Max`,
  `@OneOf` and `@Matches` are rules too, the package-private enum `core.internal.BuiltInRule`,
  which `AnnotationRules` holds from its initialization (`FieldValidation#builtInRules`). None of
  AnnotationConfig's own annotations (`AnnotationType`) can be registered or unregistered. Rules
  apply to the field and to element types (`TYPE_USE`: `List<@Max(...) Integer>`, map keys and
  values, nested types, wildcard bounds, `? super` ones too). `FieldInfo#checks()` holds a tree of
  `FieldValidation.Node`s (each type with the `Check`s of its annotations' rules; at the root the
  field's annotations, `FieldValidation#fieldAnnotations`), built from the field again only when
  `AnnotationRules` changed (`FieldValidation#rulesChanged` bumps a version), so a rule registered
  after a class was read applies. On an array field Java puts `@Max(...) int[]` on the element type,
  so there it bounds the elements; an annotation that is on the field only gets the array. One walk
  over the value checks every rule of each node: built-ins first in a fixed order, then the others
  in annotation order. Built-in rules return a message without the location and cache what they
  compute from the annotation (bound, allowed values, expression) in their `Check` on first use,
  so an invalid annotation fails only when a value is checked; other rules get an
  `AnnotationRuleContext`, built only for them. The error is `<where> ; <message>`; `useDefault()`
  logs a warning and keeps the field's value. `MinMaxValidator` holds the bound checks (a String
  by its length in code points, as JSON Schema's `minLength` counts);
  `FieldValidation#pattern` caches compiled expressions by text and flag. `SchemaGenerator` calls
  every rule's `populateSchema` (the built-ins' too, `BuiltInRule#bound` and so on) in annotation
  order, after `default` (key order isn't kept on purpose), except for a value a serializer writes
  (`writtenBySerializer`): it gets only its default. `SchemaGenerator#isNumber` tells the rules
  which types are JSON numbers.
- `@Polymorphic` is handled in two places: `AnnotatedConfigResolver` for config fields and
  sections (`FieldInfo#polymorphic()`, the annotation on the field or its type's declaration), and
  `DefaultSerializer` for everything else (list and array elements, fields of custom data types,
  record components). `core.internal.PolymorphicInfo` checks an annotation on first use, not when
  `ClassInfo` reads the class, so an invalid one on an ignored field breaks nothing. On a `List`
  or array field, the annotation applies to the elements: reading passes the elements only the
  field's `@Polymorphic` (writing already passed them all its annotations).
- `@Serializer` is found in three places, and `core.internal.Serializers` picks the serializer:
  where the type is used (`FieldInfo#serializer()`, an element type's `SerializerNode`), else the
  type's declaration (`Serializers#declared`, a `ClassValue`), else the registry. Every serializer
  lookup of `AnnotatedConfigResolver` and `DefaultSerializer` goes through it. A serializer is
  created on first use (`Serializers.Lazy`), like `@Polymorphic` is checked, so an invalid one on an
  ignored field breaks nothing. A field with a `@Serializer` of its own or on its type's declaration
  is one value: `FieldInfo` clears `configObject`. On a `@ConfigObject`
  (`FieldInfo#serializedSection`) the serializer writes the whole section, which still takes its
  type's class comments when the field has none (`FieldInfo#comments()`).
- With `@Polymorphic`, a `@Serializer` writes the section below the discriminator:
  `PolymorphicSerializer` wraps the serializer of a polymorphic value (a field's, an element type's,
  the base type's declaration; `Serializers#polymorphic`), and an implementation whose declaration
  has `@Serializer` is written by it where the default serializer (`serialize`,
  `deserializePolymorphic`) or the resolver (`writeField`, `setPolymorphic`) handles the
  `@Polymorphic`, and so is one registered for it (`Serializers#implementation`; until 3.1.2 it
  was written field by field). A record implementation without one is read by the default
  serializer through `PolymorphicSerializer#read` too.
- Registered serializers also write map values and polymorphic implementations since 3.2.0: these
  are features, not breaking changes (the maintainer's call).
- `SerializerRegistry` rejects a serializer for a type that can hold a scalar
  (`DefaultSerializer#holdsScalars`: `String`, primitives, their boxed types, `BigDecimal`,
  `BigInteger` and their supertypes, `Number`, `CharSequence`, `Object`, ...; also parameterized)
  in every `register...` method, before registering anything (a breaking change, the maintainer's
  call): only the default serializer reads and writes them, so that no registered serializer takes
  over plain values. A scalar value gets a serializer only through `@Serializer`. Elements and map
  values use their serializer (`DefaultSerializer#elementSerializer`: their own, else a registered
  one, else the default) for every value; only the default serializer takes the scalar shortcuts.
- `@Serializer` on element types (`TYPE_USE`) is a `SerializerNode` tree that `FieldInfo` builds
  only for a field that has one. `AnnotationAccessor` is sealed, so the tree rides in
  `AnnotationAccessorImpl` (`withElements`, reached from `core.internal` through
  `SerializationAccess`), and `DefaultSerializer` passes each element type's subtree on with the
  elements' annotations: lists, sets, arrays (`elementReader`, `serializeElements`) and map values
  (`convertMapValues`, `serializeMap`), which also use registered serializers. An element type
  with a serializer of its own or a registered one skips the scalar shortcuts (`Kind.NONE`,
  `writesAsIs`; `castArray` only for its own, as scalars have no registered one).
  `SchemaGenerator` gives such values only their default.
- `Set`s are read like lists and then put in a set of the field's type (`DefaultSerializer#toSet`),
  and written as lists. The elements of lists, sets and arrays are read by one
  `DefaultSerializer.ElementReader` and written by one `serializeElements`, so they behave the
  same (`null` kept, scalars and maps as they are); only arrays of scalars read from an array are
  converted as a whole (`castArray`). Where a `List` field is special (`@Polymorphic` on the elements in
  `FieldInfo`, `SchemaGenerator` and `DefaultSerializer#isListOrArray`), a `Set` field is too.
- Records are created with their canonical constructor, found by and filled in the order of
  `Class#getRecordComponents()`; constructor parameter names are not used, as tools like
  obfuscators strip them.
- `@ConfigVersion` (on the config class, inherited) is handled by `core.internal.ConfigMigrator`:
  `ConfigResolverImpl` passes the values every `load` read through it before `setFields`, and
  `AnnotatedConfigResolver` writes the version as the first key. Strategies are in the global
  `MigrationStrategies` registry, keyed by the class that declares the annotation
  (`ClassInfo#versionClass()`). A migrated file loaded from a path is copied to
  `<name>.v<version>.bak` (unless `ACDefaultSettings.BACKUP_MIGRATED_FILES` is off, default on)
  and rewritten; loads from a reader or map don't write.
- `ACDefaultSettings.REPORT_ALL_ERRORS`: `AnnotatedConfigResolver#setFields` hands each option's
  failure (deserializing, validating, an unknown `@Polymorphic` type) to `core.internal.LoadErrors`
  with the option's dotted path, which rethrows it when the setting is off. `ConfigResolverImpl`
  throws the collected `ConfigLoadException` right after `setFields`, before a migrated or
  incomplete file would be written. Only what reading and validating a value throws is collected;
  `setFields`' own checks (an uninitialized section, an invalid `@Polymorphic`) throw as before.
- `ConfigResolver#schema` (JSON Schema draft-07) is built by `core.internal.SchemaGenerator`
  from the layout and settings a dump uses: config fields and sections as
  `AnnotatedConfigResolver` writes them (dotted keys placed where the key resolver boxes them),
  values as `DefaultSerializer` writes them (records, custom data types, a one-field type as its
  field's value, `@Polymorphic` as `anyOf` with a `const` discriminator). The defaults are what a
  dump writes (`AnnotatedConfigResolver#values`, which leaves `@RawConfig` alone). `ConfigSchema`
  writes the JSON by hand: `core` has no JSON library. Keep the generator in step with what the
  writers and `DefaultSerializer` write.
- `ACDefaultSettings.SCHEMA_REFERENCE` has no default on purpose: a dump writes a reference only
  when it is set. `AnnotatedConfigResolver#write` asks the `ValueWriter`: `schemaComment`
  (YAML's `yaml-language-server` modeline, Taplo's `#:schema`) is written as the first line,
  `writesSchemaKey` (JSON, JSON5) puts `"$schema"` first in the values. `.properties` writes none.
- `AnnotatedConfigResolver#dump(Path)` creates missing directories and follows symbolic links to
  the file they point to. A new file is written in place; an existing one is replaced by a
  temporary file (owner-only on POSIX) that first gets the old file's POSIX permissions.
- An immutable `DataObject` made from a map wraps it lazily, and `DataObject#mapView()`
  (package-private) gives `DefaultSerializer` the map without `getAsMap()`'s deep copy. Loading
  used to wrap and copy each value once per level of nesting.
- Scalars (text, booleans, characters, numbers) are one table, `DefaultSerializer.Scalars`: each
  boxed type with its primitive and its `Kind`, an enum. Their values go to the writers as they are
  (`writesAsIs`), and every place that reads one (fields, array and list elements, map values,
  `DataObject`'s number getters) converts it with `readScalar`, which picks the reader, a static
  method, with a `switch` on the kind: readers as lambdas behind one `Function#apply` were a
  virtual call per value that the JIT couldn't inline. A field of a supertype of a scalar
  (`Object`, `Number`, ...) counts as scalar (`Kind.AS_READ`) and gets the value as read. Fields
  without a registered serializer (`setFields`, `DefaultSerializer#readField`) are first read
  with `readScalarField`, which skips the `DataObject` and `SerializationContext` of
  `deserialize`; it must give what `deserialize` gives (`TestScalarFields` compares them), and
  `core.internal` reaches it through `SerializationAccess`. Only add a type there
  that every writer writes itself; others, such as `UUID` and `Duration`, get a serializer in
  `serialization.helpers` (`UuidToStringSerializer`, `DurationSerializer`) that users register.
- `DefaultSerializer`'s private `deserialize(DataObject, SerializationContext, AnnotationAccessor,
  boolean)` must stay under 325 bytes of bytecode (HotSpot's `FreqInlineSize`; it is 230). Only
  then does the JIT inline it into `setFields` and the loops over fields and elements, and leave out
  the `DataObject` and `SerializationContext` they create for every value: at 330 bytes every load
  allocated 72 bytes more per field. Nothing checks it: after changing the method, read its size
  with `javap -c -p` on `core/target/classes` (the offset of its last instruction), and put new
  branches in methods of their own, as `readValue` is.

## Formats

- YAML is read by SnakeYAML with `YamlHandler`'s default `Yaml`, whose constructor reads a decimal
  that a `double` can't hold exactly as a `BigDecimal` (`ExactDecimalConstructor`); other decimals
  stay `Double`. A `Yaml` passed through `YAML_INSTANCE` reads every decimal as a `double`.
- With the default `Yaml`, `YamlHandler.EventReader` reads the values straight from SnakeYAML's
  parser events, without its `Composer` and `Constructor` (12-26% faster loads). Scalars still get
  their tag from SnakeYAML's `Resolver` and their value from the instance's constructor, and it
  does what the two do with anchors, aliases (the same object, the alias limit), standard scalar
  tags, duplicate keys (the last one wins and moves the key to its place) and merge keys of aliased
  maps. What it doesn't handle (an invalid document, a non-map root, a list or map as a key, a tag
  on a list or map, a custom tag, a recursive alias, an inline map as a merge value, the nesting
  limit) it leaves to `Yaml#loadAs`, which reads the text again; the reader is read whole into a
  `String` for that. This is decided from the events, not by searching the text for `&`, `*` or
  `!`: those are common in messages (`"&aHello"`, `people & mobs`, `Welcome!`) and a text check
  sent such files down the slow path. `TestYamlEventReader` compares it with `loadAs` (value
  types, key order, shared objects, errors), also for what it leaves to SnakeYAML.
- Reading goes through each format's library: `java.util.Properties`, SnakeYAML, Gson (numbers
  read as `BigDecimal`), Jackson's `TomlMapper` (floats read as `BigDecimal`, also in 2.15.2, the
  version 3.0.x used). `DataObject#getAsMap()` hands numbers on as read, so these `BigDecimal`s
  reach `Map<String, Object>` fields; in 3.0.x they were turned into `Double`. A `BigDecimal` for a
  `double` / `float` field is converted with `doubleValue()` / `floatValue()`, which are correctly
  rounded since Java 21 and were checked to equal parsing the text; other numbers go through their
  text (so `3.11f` stays `3.11` in a `double` field).
- `.properties` lists are in brackets since 3.2.0: `PropertiesDumper` writes lists, sets and
  arrays as `[a, b]` (`[]` when empty), and `PropertyConfig#parseValue` reads only a value in
  brackets as a list (a `List` of strings), so text with a comma reads back. Until 3.1.2 every
  value with a comma was split, as 3.0.x did, and lists had no brackets; such files now read a
  list as one element (a breaking change). Telling lists and text apart by the field's type isn't
  possible: the reader doesn't have it, and a setting for the default serializer was tried and
  dropped. Inside the brackets a backslash escapes `,`, `]`, `\` and whitespace at either end of an
  element; text that starts with backslashes and `[` gets one more backslash, which reading drops.
  These escapes are below `.properties`' own, so the file holds each of their backslashes twice.
  A list of one empty element is written as `[]` and reads back as no elements. Nested lists,
  arrays and maps fail to write.
- Writing: `.properties` by `PropertiesDumper`, YAML by `YamlHandler` (a SnakeYAML node tree; for
  the default `Yaml` instance numbers and booleans are built by hand exactly as SnakeYAML's
  representer would, and `NodeEmitter` gives the tree's events straight to SnakeYAML's `Emitter`
  as its `Serializer` would, without its anchor pass, resolving tags only where the output can
  differ, and giving strings without the tag the emitter would only measure; both guarded by
  `TestYamlScalars`, which compares with a configured instance that goes through the representer
  and `Yaml#serialize`), JSON by Gson, TOML by `TomlValueWriter`
  (written by hand to the TOML 1.0 spec; Jackson only reads TOML). Jackson's TOML writer (checked
  with 2.23.0) can't write comments or `java.time` values, writes `null` as `''` and integers
  beyond 64 bits as bare integers, and was slower than `TomlValueWriter`.
- JSON5 (JSON with comments) is written by `Json5ValueWriter` in the `json` module, by hand like
  TOML. It only uses JSON5 features that Gson's lenient reader understands (`//` comments,
  unquoted identifier keys, `NaN` / `Infinity`), so JSON5 is read with the same Gson settings as
  JSON; keep it that way, or reading needs a JSON5 parser. No JSON5 validator is available
  offline, so the scenarios check the exact JSON5 output and read it back with Gson, and
  `TestJson5ValueWriter` checks the syntax only JSON5 has.
- Gson's lenient reader (2.15) does not read all of JSON5: a trailing comma fails in an object and
  adds a `null` element in an array; hex numbers, a leading `+` and a leading or trailing decimal
  point are read as strings (number fields parse all but hex); the `\x`, `\v` and `\0` escapes fail;
  a line continuation (backslash before a line break) keeps the line break, which JSON5 drops. So
  `@Multiline` strings are written on one line with `\n` escapes. The CHANGELOG and the Javadoc of
  `JsonConfig#getJson5ConfigResolver()` list these limits; keep them in sync.
- `PropertiesDumper` and `Json5ValueWriter` build the whole output in a `StringBuilder` and write
  it to the `PrintWriter` once, and JSON is written by one `Gson#toJson` call: many small writes
  through the `PrintWriter` (each takes its lock) measured ~35% slower. `YamlHandler` gives
  SnakeYAML's emitter, and the JSON writer gives Gson, a `utils.StringBuilderWriter` (an unlocked
  `Writer` over a `StringBuilder`; public API) for the same reason. Gson must get a `Writer`:
  `toJson(Object)` and other `Appendable`s go through its `AppendableWriter`, which made the
  builder copy the text one character at a time. The JSON writer sizes the builder to its previous
  output (a plain `int` field; a race only gives a worse guess), and its line break goes into the
  builder, not to the `PrintWriter` as a second write. `TomlValueWriter` builds the whole file in
  one `StringBuilder` too. Buffering centrally in
  `AnnotatedConfigResolver` instead was benchmarked and was slower (an extra copy of the output,
  and SnakeYAML's writes still go through a `PrintWriter`), so each writer buffers on its own.
- TOML, JSON5 and YAML split comments with `core.utils.LinesHelper` (public API; a regex only when a
  comment has a line break), and build the dotted paths of keys only in maps that hold a commented
  key (`MapUtils#parentPaths`). YAML still looks up a key that holds a map by its plain key everywhere
  (the `commentpaths` scenarios). `.properties` splits only at `\r` and `\n`, in `PropertiesDumper`.
- Map helpers go in `MapUtils` (public, in `utils`), not as private copies in the classes that
  use them.
- Every writer ends lines with `'\n'`, never `println()` or `System.lineSeparator()`, and so does
  the class comment written by `AnnotatedConfigResolver`. Every format's file ends with a line
  break, JSON and JSON5 included. Mixing them gave files with CRLF and LF
  on Windows. The `lineendings` scenarios compare the output of every format without normalizing
  line endings; they can only catch a regression when run on Windows.
- Field order: `.properties` writes fields in reverse declaration order; YAML, JSON and TOML set
  `SHOULD_REVERSE_FIELDS`, so they write them in declaration order.
- Jackson's TOML parser before 2.23 misreads 19-digit integers (drops the first 9 digits);
  `TestValues#numbersAreReadExactly` (the `values` scenarios) catches a regression.

## Build and test

- Full build with tests: `mvn -o install`
- `.mvn/maven.config` builds modules in parallel (`-T 1C`, so output of different modules
  interleaves), and `.mvn/jvm.config` plus the `argLine` property in `pom.xml` run Maven and the
  test JVMs with C1 only (`-XX:TieredStopAtLevel=1`). Together they made `install` ~35% faster and
  `clean install` ~40% faster. `-T 2C` and `-XX:+UseSerialGC` were measured and gave nothing more.
- SpotBugs' forked JVM runs with C1 only too (`jvmArgs` in `pom.xml`): it took SpotBugs from
  ~17.5 s to ~9 s of `verify`. `fork` false (Maven's JVM), a CDS archive and `-XX:+UseSerialGC`
  were measured and gave nothing more.
- Every test is in the `unit-testing` module. One test:
  `mvn -o test -pl unit-testing -am -Dtest=TestPolymorphic -Dsurefire.failIfNoSpecifiedTests=false`
  (`-am` builds the changed sources of the other modules; the flag stops it from failing in them,
  as they have no tests). Without `-am`, `unit-testing` uses the installed jars of the other
  modules, so run `mvn -o install -DskipTests` after changing them.
- Checkstyle (Google style with open-java-format's layout, `checkstyle.xml`; its `Indentation`
  check is left out, as Spotless checks the layout) runs during `process-classes` on main and test
  sources, and any violation fails the build: `checkstyle.xml` reports them as warnings, and
  `violationSeverity` in `pom.xml` makes warnings fail. It caches the files that passed in
  `target/checkstyle-cachefile`, so after changing `checkstyle.xml` run `clean` to check every
  file. The `deployment` profile skips it (`checkstyle.skip`); add `-Dcheckstyle.skip=false` to
  run it there.
- `checkstyle.xml` deviates from Google style on purpose: `_` is allowed as a variable name, `AC`
  as an abbreviation (`ACDefaultSettings`), Unicode escapes are not checked (sources are ASCII),
  and test sources are exempt from the naming checks for methods, fields and abbreviations
  (`aMissingOptionKeepsItsValue`, fields `a`, `b`, `TestYAML`). `@Deprecated` code is exempt
  from `LocalVariableName`.
- Doc comments are Markdown (`///`, JEP 467), which Checkstyle (14.5) can't read, so `checkstyle.xml`
  has no Javadoc checks. They are verified only when the javadoc jar is built, in the `deployment`
  profile: doclint without `missing`, and warnings fail, so a broken reference (`[Foo]`) fails the
  release. It checks the API that javadoc shows (not `@hidden` or private code); to check it
  without releasing: `mvn -o -P deployment package -DskipTests -Dgpg.skip`. Missing docs aren't
  checked: doclint ignores `@hidden` and deprecation, so it would want docs on all of
  `core.internal` and on deprecated code. javac's `-Xdoclint` in the normal build was tried and
  dropped: in process it drops "reference not found" for Markdown links, and forking it cost time.
- In Markdown doc comments a backslash in a code span is literal: write `` `\n` ``, not `` `\\n` ``.
  A fully qualified link that doesn't fit in 120 columns goes without a label (`[a.b.Foo]`
  renders as `Foo`).
- A type that only `///` doc comments use is linked fully qualified, not imported:
  open-java-format (Spotless, the IntelliJ plugin) doesn't see Markdown links as uses and deletes
  such imports, which the normal build accepts but the javadoc check of a release fails on
  ("reference not found"). The reformat to open-java-format deleted five that way.
- Java sources are formatted with open-java-format (a fork of palantir-java-format: 120 columns,
  4-space indents, 8 for a continued line; its IntelliJ plugin is enabled in `.idea`, and the
  project uses the matching global IDE code style `open-java-format` for the IDE's formatter).
  It keeps doc comments as written, so wrap `///` lines at 120 columns by hand. Write references
  without spaces anyway, `[#load(Object,Path)]`, not `[#load(Object, Path)]` (it renders as
  `load(Object,Path)`): IntelliJ's formatter breaks lines at any space, also inside a link, and
  javadoc then shows a broken reference as raw text.
- Spotless checks the format and the license header of every Java source during `verify`, and
  `mvn -o spotless:apply` fixes both. It runs open-java-format 21.1.4 through its
  `palantirJavaFormat` step (`groupArtifact` `dev.openjavaformat:open-java-format`), the version of
  the IntelliJ plugin; keep the two in step. Unlike open-java-format's own Maven plugin, Spotless
  doesn't reflow long strings. The header is `license-header.txt`, followed by a blank line before
  `package`. Its years are written out: Spotless allows only one `$YEAR` token, and the header has
  two copyright lines.
- `.git-blame-ignore-revs` lists commits that only reformat (the switch to open-java-format). GitHub
  reads it; locally run `git config blame.ignoreRevsFile .git-blame-ignore-revs` once. A future
  reformat-only commit goes there too, committed on its own.
- SpotBugs (`effort` Max, `threshold` Low) checks the main classes during `verify` and fails on any
  finding. `spotbugs-exclude.xml` leaves out what the code does on purpose (each with the reason)
  and deprecated API; add a deprecated method there when deprecating it. `examples` is skipped
  (`spotbugs.skip`): its configs' fields are only dumped and loaded, so they look unread. CI runs
  `mvn -B verify` so that both checks run there. The `deployment` profile skips both, like
  Checkstyle.
- A release is `mvn deploy -P deployment`. To check it without publishing, add `-DskipUpload=true`:
  it signs and builds the Central bundle (`target/central-publishing/central-bundle.zip`) but
  doesn't upload it. It must be run online; offline the publish goal skips itself and checks
  nothing. `unit-testing` builds an empty jar on purpose: `gpg:sign` and the Central plugin fail
  on a module without one (`excludeArtifacts` applies only after the artifacts are collected).
- Building an older commit for comparison: `git archive <commit> | tar -x -C <dir>` and
  `mvn -o package -Dmaven.test.skip=true` there. `package` leaves `~/.m2` alone, and `git archive`
  leaves the repository untouched.

## Benchmarks

- `BENCHMARKS.md` holds measured dump and load times, measured with the harness in `benchmarks/`
  (its `README.md` lists the steps; JMH is not available offline). It is outside the Maven build,
  and its jars, builds and `results.txt` are gitignored. `Bench` is a standalone class compiled
  against the module jars of each version, with only API the baseline has too; one JVM per
  benchmark, 3 s warm-up, 10 measured rounds, median per operation, allocation per thread. It
  dumps and loads eight configs (flat, nested, large, dotted, validated, custom, serialized,
  annotated; `.properties` only flat) per format, plus the format's parser alone (one reused instance, as the
  handlers reuse theirs; a `new Yaml()` per operation measures its constructor). Every benchmark runs in two passes; one
  whose passes differ by more than 10% runs twice more, and the median of all runs counts.
- `serialized` has registered serializers (`Bench#register`), as most applications do;
  `annotated` is the same config with `@Serializer` and writes the same text. It is in
  `Annotated.java`, compiled and measured only for the current version, as the baseline lacks the
  annotation. `custom` checks its options with custom annotations, through each version's API: it is
  in `custom/old/Custom.java` (3.1.2's `CustomAnnotationRegistry`) and `custom/cur/Custom.java`
  (`AnnotationRules`), each compiled only for its version. Check that both versions write the same
  text with `java Bench <format> <config> print`.
- When a change can affect a writer's or reader's speed, measure the affected benchmarks the same
  way against the previous commit before calling it an improvement. Differences below ~10% are
  noise.
- Then update `BENCHMARKS.md` by re-measuring the current version and replacing the numbers in the
  result tables and notes. Don't add a note about the change on top of old numbers.
- The comparison is with the last release (3.1.2), built from its tag and measured with the same
  copy of the harness on the same machine: numbers from another copy of the harness are not
  comparable (the first harness was lost, and its rebuilt configs differ). `results.txt` holds
  3.1.2 as `old`, measured from its tag (`benchmarks/setup.sh 3.1.2`) in the run of `c3271a6` with
  `@Serializer`, and its custom config after `63d7a00`, when that config was added: don't measure it
  again for each change. Re-measure only the current version's affected benchmarks: delete their
  `cur` lines from `results.txt`, run them with `ONLY=cur benchmarks/run.sh` twice, and twice more
  if the passes differ by more than 10%, and note in `BENCHMARKS.md` which ones were measured later.
  `benchmarks/tables.sh` prints the result and comparison tables from `results.txt`; the
  comparison shows each version's spread (the range of its runs), `summary.sh` also the widest
  range of rounds within a run. `Bench` reads the clock once per ~1 ms batch of operations.
- A change in percent is relative to the old value (`new / old - 1`, so 3.18 -> 3.56 is +12%),
  computed from the rounded numbers the tables show; from 2x on it is written as "4.4x slower".

## Conventions

- Every text file is stored and checked out with LF line endings: `.gitattributes` sets
  `* text=auto eol=lf`, which overrides `core.autocrlf`. Git turns CRLF into LF when a file is
  added, but write new files with LF anyway. Perl halves backslashes in replacement text, so make edits that
  contain backslashes with an editor, not a regex.
- Java sources are plain ASCII: write non-ASCII characters as `\uXXXX` escapes. Tools that write
  files can turn such escapes into the raw characters (in docs too), so check new files with
  `grep -nP '[^\x00-\x7F]'` and look at every `\u` escape after writing it.
- Commit messages follow Conventional Commits (`feat(core):`, `fix(core):`, ...); mark breaking
  changes with `!` and a `BREAKING CHANGE:` footer. Commits that only change documentation end
  their subject with `[ci skip]`.
- Commit only when asked, and as one commit unless asked otherwise. Don't push.
- `// <editor-fold ...>` / `// </editor-fold>` comments are the IDE layout the maintainer uses: keep
  them, and keep code added next to a fold inside or outside it as fits. Test classes put their
  tests first and their subject classes after them (the IDE's rearrange order, enums first); a
  topic has a fold around its tests and a `"<topic>: subjects"` fold around its subject classes.
- `CHANGELOG.md` has one section per version; user-visible and breaking changes go there.
- Public API: `annotations`, `resolver`, `serialization`, `settings` and `utils` in `core`, plus the
  format entry points (`YamlConfig`, `JsonConfig`, ...). The `core.internal` package and classes
  marked `@hidden` (for example `DefaultSerializer`) are not API and may change freely.
  `resolver` includes `WritableObject` and `MultilineString`, which `ValueWriter`s use.
- `utils` is in between: helpers the library uses, exposed on purpose for users who find them
  useful. Keep them while the library uses them; deprecate one only once it no longer does
  (as was done with `ReflectionUtils` and `MapUtils#getLastCommonMap`, deprecated for removal in
  3.1.0 and removed in 3.2.0). `TypeToken` is the
  exception: it is API proper that lives in `utils`.

## Tests

- Every test is in the `unit-testing` module, which is never installed or published (excluded from
  the Central bundle like `examples`). Tests keep the package of the module they test (`core`,
  `yaml`, `json`, `toml`), so they reach its package-private classes; there are no JPMS modules.
- What the formats share is tested once, by the scenarios in `scenarios`: one package per topic
  (`sections`, `collections`, `values`, `objects`, `comments`, `validation`, `fields`,
  `files`, `fullconfig`, `polymorphic`, `resolver`, `lineendings`, `commentpaths`,
  `threadsafety`, `migration`, `schema`, `serializer`, `roundtrip`). Every test that loads or dumps a config goes there, also when it tests `core`
  logic: each parser hands values on as types of its own, which a test through `.properties` alone
  doesn't see. A scenario class is a
  `@ParameterizedClass` that extends `Scenario` and runs once per format that has the features it
  needs: its `@MethodSource` is one of `Sources` (`ALL`, `WITH_SECTIONS`, ...). A check that only
  some formats can pass goes in a class with a narrower source (`TestNulls`, `TestSpecialFloats`,
  `TestUntypedNumbers`), or branches on `format.has(...)` when it differs in one assertion.
- `scenarios.Format` is the list of formats: each constant has its resolver, file extension, entry
  point and `Feature`s (sections, comments, generating new options, nulls, integers beyond 64 bits,
  NaN and infinities), and `Format` has its commenting writer and parser. A new
  format is a constant there plus its scenario texts; no scenario changes.
- The texts of a topic in one format are one resource, `scenarios/<topic>.<extension>`: the inputs
  its scenarios load and the exact outputs they expect (`Scenario#load`, `Scenario#assertDump`).
  Each text is a section that starts with a `# --- <name>` line (`// --- <name>` in JSON and
  JSON5) and ends with a blank line, which is not part of it; `Format#parseSections` reads them.
  A JSON5 scenario without a section in `.json5` reads the `.json` one, as JSON5 reads JSON;
  outputs have their own section. Inputs are written by hand. Outputs are recorded:
  `mvn -o test -pl unit-testing -Dscenarios.record=<directory>` writes each resource with its
  recorded outputs replaced or added to that directory instead of comparing them; review every
  file there before copying it to the resources.
- Scenarios compare values whose number type depends on the parser with
  `Scenario#numbersAsDecimals`. Where they work around a limit of a format, a comment says so.
- `scenarios.roundtrip.TestRoundTrip` is the exception to `@ParameterizedClass`: jqwik properties
  (`@Property`, run by jqwik's own JUnit engine) that dump generated values in every format, load
  them back and dump again. The format is a generated parameter (`@ForAll`, a `@Provide` method
  for a narrower set). What a format can't hold by design is skipped with `Assume` in the
  "Format limits" fold, each with the reason. Seeds are random per run; a failure prints the seed and the
  shrunk sample, and jqwik retries it first next run (database in `target/jqwik-database`, set in
  `src/test/resources/junit-platform.properties`). jqwik depends on JUnit Platform 1.x, so
  `unit-testing` imports `junit-bom` to keep every JUnit artifact at `junit.version`.
- Tests of one format's own syntax stay in its package (`TestYamlScalars`, `TestTomlStructure`,
  `TestJson5ValueWriter`, `TestProperties`, ...). The `core` tests are of logic no file reaches:
  registries, `DataObject`, the default serializer called with Java maps, annotation checks, the
  file system (`TestConfigFiles`).
- `dump` requires every non-ignored field to have a value; a `null` field fails with
  "No default value for field".
- Non-default behaviour is enabled per call with a `Settings` passthrough, e.g.
  `new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true)`. Don't change the settings of
  the shared resolvers returned by `getConfigResolver()`: that leaks into other tests.
- `SerializerRegistry`, `AnnotationRules` and `CommentPlaceholderRegistry` are global;
  tests that register something unregister it in `@AfterEach` / `@AfterAll`.
- Surefire only runs classes named `Test*`, `*Test`, `*Tests` or `*TestCase`; other names are
  silently skipped.
- Use `@TempDir` for files, never the working directory.
- `TestConfigFiles` (core) checks POSIX permissions and symbolic links; those tests skip where the
  file system has no POSIX view or links can't be created, as on Windows without developer mode.
  They run on CI (Ubuntu).
- Expected output of a writer ends with a line break: in a text block, the closing `"""` goes on
  its own line, not after a `\` that would drop the final line break.
- Test classes run in parallel (JUnit configuration parameters in the surefire config of
  `pom.xml`), all in one JVM; the methods of one class run one after another. A class may change
  global state (registries, static fields) only under keys and types no other class uses, or it
  must be annotated `@Isolated`. The formats of a scenario class run in parallel and share its
  subjects, so a scenario that changes a static field or a registry locks it with `@ResourceLock`
  (`TestFields`, `TestCollections`, `TestValidation`).
- The shared resolvers are created in holder classes (`ResolverHolder`, ...): the JVM initializes a
  class once, so concurrent first calls get one instance. The `threadsafety` scenarios load each
  entry point in a fresh class loader to check that.
- Writer tests compare the exact output (Java text blocks, or the resource files of scenarios;
  both use `\n`) without normalizing line endings, and also read it back. A test for a fixed bug
  should fail on the old code: check that by running it against the previous commit's version of
  the class.
