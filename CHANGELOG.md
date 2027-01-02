# Change log

This file summarises the notable changes of each version.

## Version 3.2.2

### New features

#### Reading booleans from text

`ACDefaultSettings.STRING_TO_BOOLEAN_PARSER` accepts a `StringToBooleanParser`. The default still reads
`true`, `yes` and `on` in any case as `true` and everything else as `false`. With `StringToBooleanParser.STRICT`,
only `false`, `no` and `off` count as `false`. Other text, such as `ture`, fails the load.

A parser of your own can accept additional spellings. For example, to accept `1` and `0` too:

```java
Settings settings = new Settings().put(ACDefaultSettings.STRING_TO_BOOLEAN_PARSER, value -> switch (value) {
    case "1" -> true;
    case "0" -> false;
    default -> StringToBooleanParser.STRICT.parse(value);
});
```

The default serializer passes trimmed text to the parser, including for elements and map keys.
Blank text is still no value. A boolean the format already read, such as an unquoted `yes` in YAML,
bypasses the parser. `DataObject#getAsBoolean()` ignores the setting, and writing booleans is unchanged.

#### Dumping to a map

`ConfigResolver#dumpToMap(config)` returns the values a dump would write, as maps, lists and single values. It also
takes `Settings`. Use it to look an option up by its key, or to find what a reload changed:

```java
Map<String, Object> before = resolver.dumpToMap(config);
resolver.load(config, file);
if (!before.equals(resolver.dumpToMap(config))) {
  System.out.println("The config has changed");
}
```

- The map is a copy, without the comments, and `load(config, map)` reads it back.
- Values are as the resolver's format gets them: enum constants are text, and dotted keys are nested, except in
  `.properties`.

## Version 3.2.1

### New features

#### Dry runs of migrations

`ConfigResolver#dryMigrate(config, path)` returns what loading a file would migrate, without changing
the file or the config. It also takes a `File`, and `Settings`:

```java
MigrationResult result = YamlConfig.getConfigResolver().dryMigrate(config, path);
if (result.hasMigrated()) {
  System.out.println("Steps: " + result.steps().keySet() + ", values: " + result.values());
}
```

- The registered strategies are run on a copy of the values, and a missing or failing one fails the dry
  run as it fails a load. The file is neither rewritten nor backed up.
- `fromVersion()` is the version the file is of, 1 if it holds none (`isConfigVersionMissing()`), and
  `toVersion()` the version of the class. If the file is older but `hasMigrated()` is `false`, no strategy
  is registered for the class.
- The values are not read into the fields, so an option that a load would reject afterwards isn't noticed.
- An empty file, or one that doesn't exist, counts as current. A class without `@ConfigVersion` is an error.

#### The serializer of the values in a container

`SerializerRegistry#getSerializerForValues(Type)` returns the serializer the library uses for the values in a
list or map: the one a `@Serializer` on the declaration of their class names, else the registered one, else the
default serializer. Use it in the serializer of a container type of your own.

#### `@Rule`

An annotation of your own can name its `AnnotationRule` with `@Rule`, instead of the rule being registered in
`AnnotationRules`:

```java
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE_USE})
@Rule(PortRule.class)
@interface Port {}
```

- A rule registered for the annotation is used instead of the named one. `AnnotationRules#hasRule` and `ruleFor`
  tell only of registered rules.
- The rule is created with its empty constructor, which may be private, on first use. One instance serves every
  load and dump, so it must be thread-safe.
- `AnnotationType.RULE` represents `@Rule`.

#### `DataObject#removeDottedKey`

`values.removeDottedKey("chat.formatting", keyResolver)` removes the option a migration's key resolver
reads and returns its value as a `DataObject`. Use it when an old value would block a new section at
the same key. As with `renameDottedKey`, sections left empty are removed. A missing or null value, or
a path blocked by a single value, returns `null` without changing anything.

#### Rejecting duplicate keys in `.properties`

With `PropertyConfig.REJECT_DUPLICATE_KEYS` on (off by default), a `.properties` file with a key twice fails to
load with an `IllegalArgumentException` that names the key, before any option is set. Otherwise the last value
wins, as before.

#### Where a value in a list, map or object could not be read

The error for a value in the value of an option says where it is, and `ConfigLoadException.Problem#key()` and
`value()` are those of that value. Only the option was named:

```
- 'servers[1].port': expected a whole number from -2147483648 to 2147483647, got 'oops'
```

The serializer of a container of your own does the same by throwing a `NestedReadException`:
`throw NestedReadException.at("[" + index + "]", raw, failure)`.

A failure in a list, map or object now reaches a serializer that calls the default one as a
`NestedReadException`, an `IllegalArgumentException` whose cause is the failure. One that catches a
`NumberFormatException` for a `List<Integer>` has to catch it instead.

#### `DataObject#getSingleText()`

Returns the text a serializer reads its value from, without surrounding spaces, and `null` for an empty one. It
rejects a section or a list, which `getAsString()` returns the text of.

#### `Containers`

A utility class that creates the lists, sets and maps AnnotationConfig reads into fields, by the type a field is
declared with, for a serializer that reads one itself: `newCollection` and `newMap`.

#### `LinesHelper#escapeControls(String)`

Escapes the control characters of a comment line, for a `ValueWriter` that writes comments itself.

#### `NoOptionsException`

A YAML or JSON file that is a list or text, and not options, fails with an `IllegalArgumentException` that says so
and has a `NoOptionsException` as its cause. A `ValueReader` of your own can throw it too.

#### `FileNotWrittenException` and `ValidateException`

- A dump whose file can't be written, such as a read-only one, throws a `FileNotWrittenException`. It is an
  `UncheckedIOException`, which was thrown before.
- What a `@Validate` method rejected is a `ValidateException`, also as the cause of a `ConfigLoadException.Problem`.
  It is an `IllegalArgumentException`, as before.

### Changes

- A load whose file can't be written back, such as a read-only one, no longer fails when options are missing from
  the file or it was migrated: the config is loaded, and a warning is logged through `System.Logger`
  (`com.mrivanplays.annotationconfig.load`). A dump still fails, and so does a load when the text can't be written
  in the charset or a serializer fails.
- Text that is no number is rejected for a whole number: `192.168.0.1` was read as `192`, and `8080.abc` as `8080`.
  A decimal is still cut at its point.
- Spaces around a boolean, number, enum constant or date are ignored. `.properties` keeps those at the end of a
  line, so `enabled=true` with a space after it was read as `false`, and a number or enum constant failed.
- An empty enum constant or date is no value, as an empty number is, so `NULL_READ_HANDLER` and `@RejectNull` apply
  to it. It failed the load.
- The JSON Schema has the range of `byte`, `short`, `int` and `long` values.
- `AdvancedEnumSerializer` writes constants that read alike, such as `Vip` and `VIP`, with their names. Both were
  written as `vip`, which is read as `VIP`.
  - `red` and `RED` in one enum are both read as themselves; `red` was read as `RED`. A file in which 3.2.0 wrote
    `RED` as `red` is now read as `red`.
- `.properties` never supported `@ConfigObject`, and the error of a dump now says so. One in a type with only that
  field, whose type has one field too, was written as the bare value and now fails as any other.
- What a `KeyResolver` of your own throws in a load is the `ConfigLoadException.Problem#cause()` of a
  `ConfigLoadException`. It was thrown as it is.
- A migration doesn't copy the old file again if a backup of the same version holds the same.
- `DataObject#getAsObject(boolean)` is deprecated: with `true` it turns a `BigDecimal` into a `double`, which can
  lose digits, and fails for a `BigInteger` that doesn't fit in an `int`. Use `getAsObject()`, which returns the
  value as it is, or a getter of the type you need, such as `getAsInt()` or `getAsDouble()`.

### Fixes

- An option with a serializer that is missing from the file keeps its value, as any other. The serializer was
  called with no value, whose text is `null`: a missing `Duration`, `UUID` or `Locale` failed the load, so a
  config couldn't get such an option in a new version, and a `URI`, `Path` or a type of your own could lose its
  default and be written to the file as `"null"`.
  - A serializer is no longer called for a missing option, so one that made up a value for it no longer does:
    give the field that value instead.
  - A `SectionObjectList` missing from the file keeps its default entries; it was emptied.
- An empty `SectionObjectList` is written (`kits: {}`), so that it stays empty. It was left out of the file. So is
  any other empty list, set or `Iterable` whose serializer writes an empty section for it; a serializer that
  writes one for another value still leaves the option out.
- An option with a dotted key whose section is a value (`server: 5` for `@Key("server.port")`) fails with a
  `ConfigLoadException`, which `REPORT_ALL_ERRORS` collects with the others. The error no longer lists every
  value of the file. A section without a value (`server:`, `"server": null`) counts as missing; it failed the
  load.
- A dump to a file through `WritableObject#createFromPath` or `createFromFile`, also the defaults of
  `resolveMultiple`, writes it as a dump to a `Path` does. One that failed left the file empty, and the next
  `resolveMultiple` read it as a config. Missing directories are created too.
- `AdvancedEnumSerializer` compares the words with the constant when only one has as many of them. It was
  returned for any words: `reject everything` was read as `ACCEPT_TRUE`. A constant of one word whose name isn't
  in upper case, such as `Vip`, is read back. With `Red_Blue` and `Blue_Red`, `blue red` is read as `Blue_Red`; it
  was read as the first of them. A constant with two underscores in a row, such as `A__B`, is read back too.
- A whole number with a huge exponent, such as `1e1000000000`, fails to load. It took all the memory.
- A control character in a comment is written as its escape (`\u0007`): a YAML or TOML file with one couldn't be
  loaded.
- The error for a date or time that can't be read says what is expected, such as `expected a date, such as
  2026-01-02, got '01.02.2026'`.
- `PathToStringSerializer` rejects a list, which it read as a path named `[a, b]`. The errors of the serializers of
  this library for a section or a list say what they got, such as `expected a single value, got the list [a, b]`.
- An unquoted YAML date for a `String`, or as the key of a map, is read as its text in the file (`2026-01-02`). It
  was read as `Fri Jan 02 02:00:00 EET 2026`. A `YAML_INSTANCE` of your own still reads it so. In an `Object` field
  or a `Map<String, Object>` it is written as that text too; it failed the dump, or was written as the other.
- The error for a value that can't be read names its option once, and shows the value as it is in the file. It
  said `'limits': 'limits': Can't read 5`, or `Can't read DataObject{value=5, immutable=true}`.
- The JSON Schema of a field of a parameterized type (`Foo<String>`) isn't described by the serializer registered
  for its class (`Foo`), which doesn't write the field.
- `DataObject#getAsBigDecimal()` fails for no value as the other getters of numbers do.
- A dump through a relative symbolic link in a directory that is reached through a link itself writes the file
  the link points to. A `..` in the link could lead to another directory.
- A value in a map that can't be read as the type of the map's values fails the load, as an element of a list does.
  `oops` in a `Map<String, Integer>`, or in a list in a `Map<String, List<Integer>>`, was kept as text, so
  using it failed with a `ClassCastException`. A list for a `String` or `Boolean` is read as in a field of that
  type, as its text (`[a, b]`) or `false`; it was kept as a list.
- A section in a `List<Serializable>` is read as a map, as in a `Map<String, Serializable>`. It failed the load.
- A `@ConfigObject` in a custom data type or record whose type has one field is written with the key of that
  field, which a load expects. It was left out, so the values of a map or an object were ignored. Files without
  the key still load.
- An empty section (`{}`) for a `@ConfigObject` in a custom data type or record keeps the values, as the fields in
  it are missing options. If its type had one field, that field was set to `null`, or rejected by the `FAIL` null
  read handler; with more fields, the load failed.
- A `SectionObjectList` of a type with one field can be loaded; what was written for it was rejected. The
  `@Serializer` or `@Polymorphic` on the declaration of the type of the objects applies, as in a `List`.
- `resolveMultiple` reads every file with `REPORT_ALL_ERRORS`, and throws the error of the first one that failed
  with those of the others as suppressed exceptions. It stopped at the first.
- A number that can't be read fails with a message that says what is expected, such as `expected a whole number
  from -2147483648 to 2147483647, got 'abc'`. It said `For input string: "abc"`. A YAML file that is a list or
  text and not options fails with one that says so, also with a `YAML_INSTANCE` of your own, for which a list was
  taken for an empty file; and so does a JSON file, whose message was one of Gson's internals. The message for a TOML file with a syntax error says what is wrong and where.
- The JSON Schema describes a field with `@Polymorphic` in a custom data type or record. It allowed anything.
- `Deque`, `Queue` and `Collection` fields that hold another collection than a list or set, such as an
  `ArrayDeque`, are dumped. They failed.
- TOML writes an enum constant in a `Map<String, Object>`, as the other formats do. It failed. So did an unquoted
  date read from YAML, which is written as its text.
- TOML writes a `BigDecimal` without decimals that doesn't fit in 64 bits as a string, as a `BigInteger`: TOML
  doesn't allow such an integer. A `BigDecimal` or `BigInteger` field reads it back, but an `Object` field holds the
  text, and a `Number` field fails to load, as they did for such a number from YAML or TOML. JSON reads whole
  numbers in such fields as a `BigDecimal`, so those that were loaded from JSON are affected now.
- Loading a directory fails with a message that says so. It said that a config can't be written to one.
- A dump of a value that contains itself, such as a list that holds itself, fails with an error that names the
  option. It was a `StackOverflowError`.
- The error for a value of a class that only inherits fields says that inherited fields are not used. It said
  that the class has no fields.

## Version 3.2.0

This version contains breaking changes. Read [Breaking changes](#breaking-changes) before
upgrading.

### Breaking changes

#### Removed deprecated API

The API that was deprecated for removal is removed. Code that still uses it no longer compiles:

| Removed                                           | Use instead                                                       |
|---------------------------------------------------|-------------------------------------------------------------------|
| `ConfigResolver.Builder#withKeyResolver(...)`     | `withSetting(ACDefaultSettings.KEY_RESOLVER, resolver)`           |
| `ConfigResolver.Builder#shouldReverseFields(...)` | `withSetting(ACDefaultSettings.SHOULD_REVERSE_FIELDS, value)`     |
| `MapUtils#getLastCommonMap`                       | nothing: AnnotationConfig no longer used it                       |
| `ReflectionUtils`, with `PrimitiveNameTypes`      | nothing: AnnotationConfig no longer used it                       |
| `TomlValueWriter(TomlMapper)`                     | `new TomlValueWriter()`: the mapper was not used                  |
| `YamlValueWriter`                                 | `YamlHandler`, the reader and writer `YamlConfig`'s resolver uses |

The API that is deprecated without being marked for removal stays:
`CommentPlaceholderRegistry#registerPlaceholder(String, String)` and
`AnnotationUtils#getComments(Field)`.

#### Custom annotation validators are replaced by annotation rules

`CustomAnnotationRegistry`, `AnnotationValidator` and `ValidationResponse` are removed. A validator
becomes an `AnnotationRule`, registered in `AnnotationRules` (see
[Annotation rules](#annotation-rules)):

| Removed                                                   | Use instead                                                |
|-----------------------------------------------------------|------------------------------------------------------------|
| `CustomAnnotationRegistry.INSTANCE.register(A, v)`        | `AnnotationRules.INSTANCE.register(A, rule)`               |
| `AnnotationValidator#validate(...)`                       | `AnnotationRule#check(context)`                            |
| `ValidationResponse.success()`                            | `ValidationResult.valid()`                                 |
| `ValidationResponse.fail(error)`, `fromBooleanValue(...)` | `ValidationResult.invalid(message)`                        |
| `ValidationResponse.failSilently()`                       | `ValidationResult.useDefault()`, which also logs a warning |
| `ValidationResponse.success(onSuccess)`                   | run it in `check` before returning `valid()`               |
| `AnnotationValidator#writeValue(value)`                   | `@Serializer` on the field                                 |

- A rule gets the field's name and annotations instead of its `Field`, and reads settings with
  `context.setting(...)`: it can't change them, as a validator could.
- A rule is not called for `null`: a validator got `null` when a value was read as null and the
  null read handler was `SET_NULL`.
- An invalid value fails with an `IllegalArgumentException` that names the option and holds the
  rule's message. A validator's error was thrown wrapped in a `RuntimeException`.
- A rule also checks the annotation on element types, when its `@Target` has `TYPE_USE`.

#### An empty string is an empty list, set, array or map

An empty string read into a list, set, array or map field is no elements or entries, in every
format:

```yaml
names: ''     # an empty list; it was a list of one empty string
limits: ''    # an empty map; it failed to load
```

- Until now only `.properties` read its empty value (`names=`) this way, as it wrote an empty
  list, set or array like that (it now writes `names=[]`, see below, and still reads `names=`). In
  YAML, JSON, JSON5 and TOML, an empty string was read into a list, set or array as one empty
  element, and failed to load into a map.
- The same applies inside a map. In a `Map<String, int[]>`, `a: ''` gives an empty array and
  `b: 7` gives an array containing just `7`. A single value could stay a string or number and cause
  a `ClassCastException` when the array was used.
- An empty element is still one: `names: ['']` is a list of one empty string. So is blank text:
  `names: ' '` is a list of one space.
- Into any other field, an empty string is still `""` (or no value for a number). Migrations and
  `DataObject` still see the empty string itself.

#### `.properties` lists are in brackets

`.properties` writes a list, set or array in brackets, and reads only a value in brackets as one,
so text with a comma is read back as it was written:

```properties
names=[a, b]
empty=[]
greeting=Hello, world
```

- **Files written by 3.1.x and earlier** hold lists without brackets (`names=a, b`). They are now
  read as text: into a list, set or array field, as one element (`["a, b"]`); into a list of
  numbers or enums, they fail to load. Put the brackets around them by hand, or let a
  `@ConfigVersion` migration split such a value at its commas and put the list in its place; the
  migrated file is then written with brackets. A strategy gets the value as read, so adding the
  brackets to the text there doesn't make it a list.
- Text with a comma was read as a list until now, and so failed to load back into a `String`
  field. It is now text, and a list's elements can hold a comma too.
- Inside the brackets, whitespace around an element is dropped, and a backslash keeps the next
  character as part of the element: `\,`, `\]`, `\\`, and whitespace at the start or end of an
  element. `.properties` itself reads a backslash as an escape, so the file holds two:
  `names=[a\\, b, c]` is the list `["a, b", "c"]`. The writer escapes elements this way, so every
  element is read back as written; until now elements were trimmed, and an element with a comma
  was read as two.
- Text that starts with `[` is written with a backslash before it (`greeting=\\[hi]`), so that it
  isn't read as a list, and so is text that starts with backslashes and then `[`. Reading drops
  that one backslash. Other text is written as before.
- A value in brackets read into a `String` field is the list's text (`[a, b]`), as a file written
  by 3.1.x may hold text in brackets.
- An empty value (`names=`) is still no elements, and `[]` is too. A list of one empty element
  is written as `[]`, so it is read back as no elements.
- A value read into a `Map<String, Object>` field, a migration or a `DataObject` is a `List` of
  strings for a value in brackets, and the text for any other value; it was an array of strings
  for a value with a comma.

#### No registered serializers for text, characters, booleans and numbers

`SerializerRegistry` rejects a serializer for a type whose values can be text, characters, booleans
or numbers: `String`, the primitive types and their boxed types (`int` and `Integer`, `boolean` and
`Boolean`, `char` and `Character`, ...), `BigDecimal`, `BigInteger`, and their supertypes
(`Number`, `CharSequence`, `Comparable`, `Serializable`, `Object`, ...), also parameterized
(`Comparable<String>`). Only the default serializer reads and writes these. Each `register...`
method throws an `IllegalArgumentException` before it registers anything.

- Such a serializer applied unevenly: to fields, record components and map values, but not to the
  elements of lists, sets and arrays, which were read and written as they were. One for a
  supertype took over every field of that type, also those that hold plain text or numbers.
- Put `@Serializer` where the value is instead: on the field (`@Serializer(PortAsText.class) int
  port`) or on an element type (`List<@Serializer(PortAsText.class) Integer>`). For a value that
  needs its own type anyway, register the serializer for that type.
- The elements of lists, sets and arrays and the values of maps are written and read by the
  serializer of their type, as fields are: the one `@Serializer` names, else a registered one,
  else the default serializer.
- A serializer registered for a type variable or wildcard is not rejected, even when its raw class is
  `Object`, and applies to that exact type. One for `? super Point` now also reads and writes the
  elements of a `List<? super Point>`; until now they were read and written without it.

#### Map values that their serializer can't read fail the load

A value of a map that a serializer reads, at any depth, now fails the load when the serializer throws,
as a field or a list element does:

```yaml
points:          # Map<String, List<Point>>, with a serializer registered for Point
  spawn: [oops]  # the load now fails with the serializer's error
```

- Until now the serializer's error was ignored and the list kept as it was read, so a
  `Map<String, List<Point>>` held text, and using it failed later with a `ClassCastException`. Files
  with such a value must be corrected.
- The same goes for a `Map<String, Point>`. Until now its values were never read by a registered
  serializer, see [Registered serializers write map values and polymorphic
  implementations](#registered-serializers-write-map-values-and-polymorphic-implementations).
- Values that no serializer reads are still kept as they were read when they can't be converted, such as
  text in a `Map<String, Integer>`.

#### The keys of a map are read as their type

The keys of a `Map<K, V>` are read as a `K`. Until now they were always text, whatever `K` was, so
`limits.get(Rank.VIP)` found nothing and a loop over the keys failed with a `ClassCastException`:

```java
Map<Rank, Integer> limits = Map.of(Rank.VIP, 10);
```

- A key that can't be read as a `K` fails the load, such as `oops` for a number or an unknown enum
  constant. So do two keys that are read as the same one (`vip` and `VIP`).
- A key must be a single value. A dump or load of a map fails if it has a key of a type that can't be
  written as one, such as a list, a custom data type with several fields, or a `UUID` without a
  serializer. Until now the dump wrote its `toString()`.
- An enum key is written with its name. Until now it was written with its `toString()`, so a file with the
  keys of an enum that overrides `toString()` must be corrected.

See [Maps with other keys and of other types](#maps-with-other-keys-and-of-other-types) for the keys
that can be used.

#### The enum values of a map are read as their type

The values of a `Map<String, Rank>` are read as `Rank`s. Until now they were text, so using one failed
with a `ClassCastException`.

- An unknown constant fails the load, also in a list, set, array or map that is a value of the map
  (`Map<String, List<Rank>>`). Until now it was kept as text.
- They are written in lower case (`vip`), as enum values are everywhere else and as
  `ConfigResolver#schema` describes them. Until now they were written as `VIP`, or as what `toString()`
  returns. Files with `VIP` still load; one with the text of an overridden `toString()` must be corrected.
- TOML can now write them. It failed with "cannot write a value of type".

#### The records and custom data types in a map are read as their type

The values of a `Map<String, Location>` are read as `Location`s and written as a list's elements are, with
their rules, `@Validate` methods and, if the type declares it, `@Polymorphic`. So are those in a list, set,
array or map that is a value of the map. Until now they were handed to the writer as they were, so YAML wrote
their `toString()`, TOML failed, and what was read was text or a map.

- A value that can't be read as its type fails the load. Until now it was kept as it was read, also in a
  list (`Map<String, List<Location>>`).
- A type of the JDK, such as `UUID` or `Path`, needs a serializer, as everywhere else. Until now YAML and
  JSON wrote its `toString()`, which was read as text.
- The values of a `Map<String, Object>` are still written and read as they are.

#### Enum constants that differ only by case

The constants of an enum whose names differ only by case, such as `VIP` and `vip`, are written with their
name. Until now both were written as `vip`, which was read as the first of them. A name that matches exactly is
now preferred, so a file with `vip` for `VIP` must be corrected. Other constants are written in lower case and
read ignoring case, as before.

#### Maps of unsupported types fail the load

A field of a map type other than `Map`, such as a `HashMap` or `TreeMap`, kept its value on a load: what
the file had for it was ignored. The common ones are [now
read](#maps-with-other-keys-and-of-other-types). A load fails if the file has a value for a field of any
other map type, such as `Properties` or a map class of your own, with a message that names the supported
ones. Declare the field as one of these, or give it a serializer.

#### A section where single values are expected fails the load

A section in the file where a text, number, boolean or enum constant, or a list, set or array of them,
is expected, now fails the load:

```yaml
port: {a: 1}   # int
ports: {a: 1}  # List<Integer>
```

Until now such a section was ignored and the field kept its value, so the mistake in the file went
unnoticed. The error names the section and the type that needs a single value.

#### A single value where a section is expected fails the load

A single value or a list in the file where a section is expected (a `@ConfigObject` or `@Polymorphic`
field of a config) now fails the load, also an empty text (`''`):

```yaml
server: 5  # @ConfigObject Server server
```

Until now such a value was ignored and the section kept its values, so the mistake in the file went
unnoticed. The error names the section's path and the value. A section that is missing or has no value
(`server:`) still keeps its values.

#### A load fails with an error that names the option and the file

A load that finds an option it can't read now always throws a `ConfigLoadException`, not only with
`REPORT_ALL_ERRORS`. A wrong number used to fail with just `For input string: "oops"`:

```
1 option of the configuration plugins/example/config.yml could not be read:
- 'server.port': For input string: "oops"
```

- Without `REPORT_ALL_ERRORS`, loading still stops at the first such option.
- It is an `IllegalArgumentException`, so code that catches that still works. Code that catches what a
  serializer throws, such as a `NumberFormatException`, finds it in
  `ConfigLoadException#problems()`, as the `cause()` of a problem.
- A syntax error in YAML, JSON, JSON5 or `.properties` now fails with an `IllegalArgumentException` that
  names the file and has the parser's exception (`YAMLException`, `JsonSyntaxException`) as its cause.
  Code that catches the parser's exception has to catch this one. TOML already named the file, and still
  fails with an `UncheckedIOException`.
- The error of a `.properties` file with a single backslash before a `u` (`dir=C:\users`) says to write
  two.

#### A repeated key in JSON fails the load

A JSON or JSON5 file with a key twice in the same object now fails to load, with an error that names the
key and its path:

```json
{"server": {"port": 8080, "port": 9090}}
```

Until now that was so only at the top level of a file. In an object inside it the last value was read, so
the other one was lost unnoticed. It also applies with a `JsonConfig.GSON_INSTANCE` of your own.

#### `ValueWriter` and `WritableObject` use a `Writer`

`ValueWriter#write` gets a `Writer` instead of a `PrintWriter`, and `WritableObject#writer()` returns one.
A `PrintWriter` hides why writing failed.

- In a `ValueWriter`, change the type of the parameter, and use `write` or `append` instead of `print`,
  `println` and `printf`. These throw an `IOException`, which `write` may throw too. A lambda
  inside it can't, so write the options in a loop, not with `values.forEach(...)`.
- A `WritableObject` that returns a `PrintWriter` still compiles. Code that calls `writer()` gets a `Writer`.

#### A single value for a `SectionObjectList` fails the load

A single value or a list where a `SectionObjectList` is expected (`homes: oops`) now fails the
load, as it does for a map. Until now it was read as an empty list, so the objects were lost unnoticed.
An empty text (`''`) is still an empty list.

#### `NullReadHandleOption` has a new constant

`NullReadHandleOption` has a third constant, `FAIL` (see
[Rejecting options read as no value](#rejecting-options-read-as-no-value)). A `switch` expression
over the enum without a `default` branch no longer compiles; add one, as more constants may follow.

#### A missing record component keeps its value

A record component missing from the file, or written as `null` (`world-name: ~`), keeps its value
from the record the field held, with every null read handler, as a missing option of a config and
a missing field of a custom data type do. With `SET_NULL`, the default, it used to be `null`. A
record without one to take it from still gets `null` (`0` / `false` for a primitive component).
An empty value (`world-name=`) still follows the null read handler.

#### One `@RawConfig` field per class

A config, section, record or custom data type can have one `@RawConfig` field. A second one fails
when the class is dumped or loaded, with an error that names both fields. Until now a load set all of
them to the same values, and a dump only the last, so remove all but one.

- With `FIND_PARENT_FIELDS`, the fields of parent classes count too. Fields with `@Ignore` don't.
- A section, record or custom data type inside another has its own.
- In records and custom data types, `@RawConfig` now works, see
  [`@RawConfig` in records and custom data types](#rawconfig-in-records-and-custom-data-types). It
  did nothing there, so such a field was an option: it is no longer written, and its key in a file is
  no longer read into it. One that isn't a `DataObject` now fails, as in a config.

#### A class needs a field to dump or load

A class whose every field has `@Ignore` or `@RawConfig` now fails when it is dumped or loaded, as a
config, section, record or custom data type, also when the file doesn't have its key: there is nothing
to dump or load. Until now a record or custom data type whose only field has `@Ignore` failed when it
was dumped, but loaded. A config or section with only such fields was dumped empty, and loaded.

- A class without any fields still works, e.g. an implementation of a `@Polymorphic` type.
- Static fields count only with `FIND_STATIC_FIELDS`, and the fields of parent classes of configs and
  sections only with `FIND_PARENT_FIELDS`.

### New features

#### `@RawConfig` in records and custom data types

A `@RawConfig` record component, or a `@RawConfig` field of a custom data type, holds the values of
its own section of the file, as one in a config does, also those that nothing else reads:

```java
record Server(int port, @RawConfig DataObject raw) {}

@ConfigObject
Server server = new Server(25565, null);
```

- The field is never written, isn't in the JSON Schema, and may be `null` in a dump.
- A dump sets the field of a custom data type to the values it writes, before its `@Validate` methods
  run with `VALIDATE_BEFORE_DUMP`. A record can't be changed, so its component keeps the values the
  record was created with.
- A type with a `@RawConfig` field and one other field is written as a section, not as the bare value
  of the other field.
- In an implementation of a `@Polymorphic` type, the values include the discriminator.

#### `@Key.Naming`

Choose a key style for the fields declared by a class or record, or for a single field:

```java
@Key.Naming(Key.Naming.Style.KEBAB_CASE)
class ServerConfig {
    int maxHTTPConnections = 20; // max-http-connections

    @Key.Naming(Key.Naming.Style.DOTTED)
    int chatMaxLength = 256; // chat.max.length, like @Key("chat.max.length")

    @Key("motd")
    String messageOfTheDay = "Hello!";
}
```

- `SNAKE_CASE` gives `max_http_connections`, `DOTTED` gives `max.http.connections`, and
  `IDENTITY` keeps `maxHTTPConnections`, as without the annotation.
- `KEBAB_CASE` also turns underscores into hyphens (`MAX_SIZE` is `max-size`); the other styles keep
  them.
- An explicit `@Key` wins over a style, and a field's own style over its class's: `IDENTITY` on a
  field keeps its name in a class with another style.
- Parent classes and sections each use their own style, and a subclass doesn't inherit its
  parent's. Map keys are unchanged.
- `AnnotationType.NAMING` represents `@Key.Naming`.
- `@Key.ToDotted` is deprecated: use `@Key.Naming(Key.Naming.Style.DOTTED)` on the field or its
  class, or write the dotted key out (`@Key("max.players")`). `AnnotationType.TO_DOTTED`
  is deprecated with it. Both keep working and aren't marked for removal.

#### Maps with other keys and of other types

```java
Map<Rank, Integer> limits = Map.of(Rank.VIP, 10);
EnumMap<Rank, String> titles = new EnumMap<>(Map.of(Rank.VIP, "VIP"));
SortedMap<Integer, String> levels = new TreeMap<>(Map.of(1, "Novice"));
```

The keys of a map can be:

- numbers, booleans and characters.
- enum constants, written with their name and read as [enum values](#enum-constants-that-differ-only-by-case)
  are, so `VIP` and `vip` can be distinct keys.
- any type with a serializer that writes a single value: a registered one, such as
  `UuidToStringSerializer` for a `Map<UUID, String>`, or one named with `@Serializer`
  (`Map<@Serializer(UuidToStringSerializer.class) UUID, String>`). It reads the key from its text.
- records and custom data types with one field of such a type. A list, set, array or map inside
  the key still needs a serializer that writes it as a single value.

Keys of the type `String`, or a supertype of it such as `Object`, stay text, and so do those of a raw map.
This applies to maps at any depth: in lists, arrays and other maps, and in the bounds of wildcards and type
variables. Rules such as `@Min` check the key that was read (`Map<@Min(minInt = 1) Integer, String>`).
`ConfigResolver#schema` lists the constants of an enum key.

A map field, or a map in a list, array or other map, can be a:

- `Map`, `HashMap`, `LinkedHashMap` or `SequencedMap`, read as a `LinkedHashMap`, which keeps the order of
  the file.
- `SortedMap`, `NavigableMap` or `TreeMap`, read as a `TreeMap` in the natural order of its keys.
- `EnumMap`.
- `ConcurrentMap` or `ConcurrentHashMap`, read as a `ConcurrentHashMap`. A `null` value in it fails the
  load.

#### `Scalars`

`utils.Scalars` reads text, booleans, characters and numbers as config fields read them. Use it in a
serializer that reads a part of its value itself:

```java
Integer port = Scalars.readInt(text); // "8080.9" is 8080, "" is no value: null
```

- `readInt`, `readBoolean`, `readString` and the others read one type. `read(value, type)` converts a
  value to any of them; for a type that isn't a scalar type, it returns the value as it is.
- `kind(type)` is the `Scalars.Kind` of a type: one per scalar type, `AS_READ` for the supertypes of
  those, such as `Number` and `Object`, and `NONE` for any other type. Find it once and pass it to
  `read(value, kind)` to convert many values. `holdsScalars(type)` is `kind(type).scalar()`.

#### `AnnotationUtils#getBound`

`AnnotationUtils.getBound(min)` and `getBound(max)` return the bound a `@Min` or `@Max` sets, whichever
of its members sets it: `5` for `@Min(minInt = 5)`. They fail if it sets none or more than one.

#### `TypeUtils`

`utils.TypeUtils` looks into generic types and the annotations on them, as AnnotationConfig does.

For a `Type`, such as the one a serializer gets from `SerializationContext#getGenericType()`:

- `rawClass(type)` returns its class: `List` for `List<String>`.
- `typeArgument(type, index)` returns a type argument as declared. For `List<? extends Map<String, Point>>`,
  index `0` gives `? extends Map<String, Point>`. Passing that wildcard back at index `1` gives `Point`.
  A raw type or an index without an argument gives `null`.
- `componentType(type)` returns the component type of an array, keeping its type arguments. Both
  `List<Point>[]` and `? extends List<Point>[]` give `List<Point>`. Other types give `null`.

Both helpers look inside the first upper bound of a wildcard or type variable. For `?` and
`? super T` that bound is `Object`, so both return `null`.

For an `AnnotatedType`, such as the one an `AnnotationRule` gets in `populateSchema`, and for a field:

- `elementTypes(type)` returns the component type of an array, or the type arguments of `List<E>` and
  `Map<K, V>`; `innermostElement(type)` returns `int` for `int[][]`.
- `bound(wildcard)` returns `T` for `? extends T` and `? super T`.
- `fieldAnnotations(field)` returns the annotations of the field itself, without those of the elements
  of an array.

#### `MapUtils#deepCopy`

`MapUtils.deepCopy(map)` copies a map and every map, list and array in it, at any depth, with each key
turned into its text. An array keeps its type unless a copied element no longer fits. For example,
a `LinkedList[]` becomes an `Object[]` if a list in it is copied into an `ArrayList`.
`deepCopyWithStringKeys` copies only the maps.

#### `Settings#getOrThrow`

`Settings.getOrThrow(setting)` returns the value of a setting that has to be there, such as one with a
default in `ACDefaultSettings`. Without a value, it fails with an error that names the setting.

#### Comment placeholders for annotations

`CommentPlaceholder.forAnnotation` creates a placeholder that takes its value from an annotation of
the commented option, so that a comment doesn't repeat it and can't get out of step with it:

```java
CommentPlaceholderRegistry registry = CommentPlaceholderRegistry.INSTANCE;
registry.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MIN));
registry.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MAX));

@Comment("Between {min} and {max} players") // Between 1 and 100 players
@Min(minInt = 1)
@Max(maxInt = 100)
private int players = 20;
```

- `MIN`, `MAX`, `ONE_OF` and `MATCHES` have one, for `{min}`, `{max}`, `{one_of}` (`easy, hard`) and
  `{matches}`. None is registered by default.
- For another text or an annotation of your own, pass the text, the annotation's class and what gives
  the value: `forAnnotation("{port}", Port.class, port -> port.min() + "-" + port.max())`.
- A comment without the annotation next to it keeps the text. An annotation on an element type
  (`List<@OneOf(...) String>`) isn't next to it.
- A placeholder of your own gets the annotations by overriding
  `CommentPlaceholder#apply(String, AnnotationAccessor)`, a default method. The
  `applyPlaceholders` methods of `CommentPlaceholderRegistry` take an `AnnotationAccessor` too.

#### New methods in `AnnotationAccessor`

- `isEmpty()` returns whether there are no annotations: for `AnnotationAccessor.EMPTY`, and for a
  field or class that has none. Annotations on the element types of a field don't count.
- `element(index)` returns the annotations on an element type: `0` for the elements of a list, set
  or array, `1` for the values of a map. A serializer finds the `@Min` of
  `List<@Min(minInt = 1) Integer>` with `annotations.element(0).getAnnotation(Min.class)`. It also
  holds the annotations of the list or map, except `@Serializer`.
- `own()` returns the annotations of the value itself. For an element type, these are its own,
  without those of the list or map. For an array field, the `@Max` of `@Max(maxInt = 10) int[]` is the
  elements', though Java puts it on the field too, and the one of `int @Max(maxInt = 3) []` is the
  array's, though Java doesn't put it on the field.

#### Serializers of elements get every annotation

The serializer of the elements of a list, set or array, or of the values of a map, gets the
annotations on their type and those of the list or map, for reading as for writing. The elements of
lists, sets and arrays got the field's when written, but only its `@Polymorphic` when read.

#### `@Serializer`

`@Serializer` names the serializer that writes and reads values, instead of the one registered for
their type or the default serializer. It can be put where a type is used, or on the declaration of
a type:

```java
@Serializer(TagSerializer.class) // every Tag
class Tag { ... }

class Subject {
  @Serializer(UuidToStringSerializer.class)
  UUID id = UUID.randomUUID();
  List<@Serializer(UuidToStringSerializer.class) UUID> friends = List.of();
  Tag tag = new Tag("java");
}
```

- On a field: the field's value, for config fields, the fields of custom data types and record
  components. On a list, set or map field, the serializer gets the whole value. On an array field,
  Java puts `@Serializer(...) Foo[]` on the element type, so there it applies to the elements;
  `Foo @Serializer(...) []` is the whole array. This also works for primitive arrays, so
  `@Serializer(PortAsText.class) int[] ports` reads and writes each port as text.
- On an element type, at any depth: the elements of lists, sets and arrays
  (`List<@Serializer(...) Foo>`, `List<List<@Serializer(...) Foo>>`) and the values of maps
  (`Map<String, @Serializer(...) Foo>`), also on the bound of a wildcard
  (`List<? extends @Serializer(...) Foo>`, `List<? super @Serializer(...) Foo>`).
  In a `List<Map<String, @Serializer(...) Foo>>` or `List<? extends Map<String, @Serializer(...) Foo>>`,
  each map value is written and read by its serializer. An empty map keeps its place in the list,
  array or map that holds it.
- On the declaration of a type: every value of that type, wherever it is, the values of maps
  included.
- A value gets the serializer named where its type is used, else the one named on its type's
  declaration, else the one registered for its type.
- The serializer is created with its empty constructor, which may be private. A serializer whose
  constructors all take parameters still has to be registered in the
  `SerializerRegistry`. One instance serves every place that names the class, and every load and
  dump, also from several threads at once, so it must be thread-safe.
- On a `@ConfigObject` (or for a field of a type whose declaration has it), the serializer writes
  and reads the whole section, instead of each of its fields: what it writes is the section, and it
  gets the section as read. The comments of the field, or else of its type, are
  written above the section.
- With `@Polymorphic` (on the field or element type, or on the declaration of the type), the
  discriminator still names the implementation, and the serializer writes and reads the rest of
  the section: it gets the implementation's class in its context, and must write a section without
  the discriminator's key. On the declaration of an implementation, it writes and reads the section
  of that implementation only, as a serializer registered for it does.
- A value whose serializer can't be created fails when it is first loaded or dumped; an ignored
  field is never checked.
- The JSON Schema of such a value holds its default and what the serializer adds, see
  [Serializers describe their values in the JSON Schema](#serializers-describe-their-values-in-the-json-schema).

#### Registered serializers write map values and polymorphic implementations

A serializer registered in the `SerializerRegistry` now also writes and reads:

- the values of maps of its type, as it does for fields, elements and record components. They were
  handed to the writer as they were, whatever was registered:

  ```java
  SerializerRegistry.INSTANCE.registerSerializer(UUID.class, new UuidToStringSerializer());
  Map<String, UUID> owners = Map.of("lobby", UUID.randomUUID()); // written as text now
  ```

  It also writes and reads [the keys of maps](#maps-with-other-keys-and-of-other-types).
- the sections of implementations of a `@Polymorphic` type, below the discriminator, as
  `@Serializer` on the implementation's declaration does (which wins over a registered one). They
  were written field by field, and a record in a config section was read by its registered
  serializer with the discriminator in its section, but written field by field.

#### Serializers describe their values in the JSON Schema

`FieldTypeSerializer#populateSchema`, a default method, adds what a serializer writes and reads to
the JSON Schema of its values, which held only their default:

```java
@Override
public void populateSchema(Map<String, Object> schema) {
  schema.put("type", "string");
  schema.put("pattern", "^#[0-9a-f]{6}$");
}
```

- It applies wherever the serializer writes a value: fields, sections, the elements of lists, sets
  and arrays, the values of maps and the implementations of `@Polymorphic` types, whose
  discriminator is added to what it describes.
- The `default` is still added, and the comments of an option replace a `description`. The rules of
  annotations such as `@Min` add nothing to such a value.
- It should describe everything the serializer accepts, as editors mark the rest as errors. Loading
  doesn't use the schema.
- `UuidToStringSerializer`, `DurationSerializer`, `UriToStringSerializer`, `LocaleToStringSerializer`,
  `PathToStringSerializer`, `AdvancedEnumSerializer` and `SectionObjectListSerializer` describe their
  values. Other serializers, also those created with `functional(...)`, describe nothing unless they
  override the method.

#### Annotation rules

An `AnnotationRule` checks the values read for an annotation of your own, as `@Min`, `@Max`,
`@OneOf` and `@Matches` do. It is registered in `AnnotationRules`:

```java
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE_USE})
@interface Port {}

class PortRule implements AnnotationRule<Port> {
  @Override
  public ValidationResult check(AnnotationRuleContext<Port> context) {
    return context.value() instanceof Integer port && port >= 1 && port <= 65535
        ? ValidationResult.valid()
        : ValidationResult.invalid("not a port");
  }
}

AnnotationRules.INSTANCE.register(Port.class, new PortRule());

class Server {
  @Port int port = 25565;
  List<@Port Integer> backups = List.of();
}
```

- A rule checks the fields of configs and sections, the fields of custom data types and record
  components. With `TYPE_USE` in its `@Target`, the annotation can also be put on element types,
  at any depth, as the built-in ones can: list, set and array elements, map keys and values,
  wildcard bounds (`? extends` and `? super`). On an array field, an annotation that can only be on
  a field gets the array.
- A `@ConfigObject` or `@Polymorphic` section is checked as one value with the rules on its field,
  once it is read. A section filled field by field gets back the values it had when a rule rejects
  it or keeps the default.
- The context holds the value (never `null`), the annotation, the type it is on, the field's name
  and annotations, the value's path (`backups[2]`) and the settings of the load, read-only.
- `ValidationResult.valid()` sets the value. `invalid(message)` fails the load with an error that
  names the option and holds the message, and is reported with the others under
  `REPORT_ALL_ERRORS`. `useDefault()` keeps the field's value, also when one element of it was
  rejected, and logs a warning.
- The built-in annotations' rules run first, then the others in the order of their annotations.
- `populateSchema`, a default method, adds what the annotation allows to the JSON Schema of the
  value it is on, as the built-in rules now do (their keywords now come after `default`). It is
  not called for a value written by a serializer, which describes the value itself.
- A rule registered or unregistered applies to every load from then on, also of classes loaded
  before. The rules of `@Min`, `@Max`, `@OneOf` and `@Matches` are registered from the start and
  can't be replaced or unregistered, and AnnotationConfig's other annotations can't have rules.
- One rule serves every load, also from several threads at once, so it must be thread-safe.
- `AnnotationType#isOfRuleType()` tells whether one of AnnotationConfig's annotations checks values
  with a built-in rule: `@Min`, `@Max`, `@OneOf` and `@Matches` do.

#### `@ConfigVersion(requireMigration = true)`

`requireMigration` requires a migration strategy for every step from version 1 to the current one:

```java
@ConfigVersion(value = 3, requireMigration = true)
class ServerConfig {
```

- While one is missing, every load and dump of the config fails, whatever the version of the file, also
  if there is no file. The `IllegalStateException` names the class and the version, and no file is
  changed. So a version raised without its migration is noticed on the first run, and not when a user
  loads an older file.
- Without it, as before, a class without any strategy reads an older file as it is, with a warning, and
  a step missing between others fails only the load of a file that needs it.
- To stop supporting old versions, register one strategy for them that throws, such as from 1 to 4.

#### `DataObject#transformKey` and `DataObject#transformDottedKey`

`DataObject#transformDottedKey(key, keyResolver, transformation)` changes the value of an option in a
migration, in every format, as `renameDottedKey` moves one:

```java
(values, keyResolver) -> {
  values.transformDottedKey("network.timeout", keyResolver, old -> old.getAsLong() + "s");
  return values;
}
```

- The transformation gets the old value as a `DataObject` and returns the new one, as it is or in a
  `DataObject`. It isn't called for an option that is missing or `null`.
- If it fails, the error names the key.
- `DataObject#transformKey(key, transformation)` does the same for a key of the data object itself, as
  `renameKey` does: `values.transformKey("timeout", old -> old.getAsLong() + "s")`.

#### Dates and times in every format

`OffsetDateTime`, `LocalDateTime`, `LocalDate` and `LocalTime` are written and read by the default serializer,
as fields, elements and map keys. `.properties`, YAML, JSON and JSON5 hold them as ISO text, and TOML as its own
dates, as before:

```yaml
day: "2026-01-02"
opens: "08:30"
```

- Until now they had serializers only once `TomlConfig` was used, which registered them for every format.
  They are no longer in the `SerializerRegistry`, so registering your own for one of these types always works,
  and it is used instead.
- YAML also reads an unquoted date (`day: 2026-01-02`), but put quotes around a time: YAML reads an unquoted
  `12:30` as the number 750.
- A `ValueWriter` gets them as text. For a format with dates of its own, set the new
  `ACDefaultSettings.NATIVE_DATES`, as TOML does, to get them as they are.

#### `DurationSerializer` with a unit per field

`DurationSerializer.Seconds`, `Minutes`, `Hours` and `Days` write durations in their unit and can be
named with `@Serializer`, so that a field or an element type doesn't have to use the unit of the
registered `DurationSerializer`:

```java
@Serializer(DurationSerializer.Seconds.class)
private Duration timeout = Duration.ofMinutes(2); // 120s
```

- They don't have to be registered. What they read, and how they write a duration that isn't a whole
  number of their unit, is the same as with `new DurationSerializer(unit)`.

#### `LocaleToStringSerializer`

`LocaleToStringSerializer` (in `serialization.helpers`) writes a `java.util.Locale` as its language tag
(`en-US`) and reads it from it. It is not registered by default; register it before loading or dumping
a config with `Locale` fields, or name it with `@Serializer`:

```java
SerializerRegistry.INSTANCE.registerSerializer(Locale.class, new LocaleToStringSerializer());
```

- Reading ignores case and surrounding spaces. An empty value is no value, and text that is not a
  language tag, such as `en_US` or `english`, fails loading with a message that says what is expected.
- `Locale.ROOT` is written as `und`.
- In YAML, Norwegian has to be quoted (`"no"`), as `no` without quotes is a boolean. It is written
  quoted.

#### `PathToStringSerializer`

`PathToStringSerializer` (in `serialization.helpers`) writes a `java.nio.file.Path` as its text, always
with `/` between the names (`data/logs`), and reads it from it. So a relative path written on Windows is
the same path on other systems. It is not registered by default; register it before loading or dumping a
config with `Path` fields, or name it with `@Serializer`:

```java
SerializerRegistry.INSTANCE.registerSerializer(Path.class, new PathToStringSerializer());
```

- Reading ignores surrounding spaces. An empty value is no value, and text that is not a path on the
  system it is read on fails loading with the reason. On Windows, `\` is read as a separator too.
- Relative paths stay relative, and whether the file exists is not checked.
- The empty path (`Path.of("")`) is written as `.`, the same directory.

#### Examples of the accepted schemes in `UriToStringSerializer`'s errors

`UriToStringSerializer` has a constructor that takes examples of the schemes its predicate accepts,
which the error of a URI it rejects, or of one without a scheme, names:

```java
new UriToStringSerializer(Set.of("http", "https")::contains, "http:// or https://")
```

A rejected scheme fails with "the scheme 'ftp' is not allowed; expected http:// or https://".
Without examples it names no other scheme, as before.

#### Rejecting options read as no value

An option read as no value (an empty number such as `port=`, or a serializer returning `null`) can
now fail the load instead of being set to `null` or keeping its default value:

```java
@RejectNull
private int port = 8080;
```

- `@RejectNull` on a field rejects it for that field, whatever the `NULL_READ_HANDLER` setting is.
- The new `NullReadHandleOption.FAIL` rejects it for every field:
  `new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.FAIL)`.
- Loading fails as for any other option that can't be read, and `REPORT_ALL_ERRORS` collects it with
  the others.
- Both apply to the fields of a config, `@ConfigObject` sections, the fields of custom data types
  and record components.
- An option missing from the file isn't read, so it is not rejected: it keeps its value. An
  explicit `null` (`port: ~`, `"port": null`) is read as a missing option. An empty string read
  into a `String` field is the value `""`, which is accepted.
- A section (a `@ConfigObject` or `@Polymorphic` field of a config) whose serializer returns `null`
  is rejected too. Without either it keeps its value, also with `SET_NULL`.
- `AnnotationUtils#rejectsNull(Field)` tells whether a field has `@RejectNull`.

#### `@Min` and `@Max` bound the size of collections, maps and arrays

On a list, set, map or array, `@Min` and `@Max` now bound its number of elements or entries; they
used to fail to load as "placed on invalid field type":

```java
@Min(minInt = 1)
@Max(maxInt = 5)
private List<String> admins = List.of("Ivan");
```

- A value with fewer or more elements fails to load, naming the option, like a number out of range.
- On an array the annotation goes after the element type (`int @Max(maxInt = 3) [] slots`): before
  it (`@Max(maxInt = 10) int[] weights`) Java puts it on the elements, which it still bounds.
- On an element type it bounds that element's size: `List<@Max(maxInt = 3) List<String>>`.
- The schema describes the bounds as `minItems` / `maxItems` (lists, sets, arrays) and
  `minProperties` / `maxProperties` (maps).

#### `@Validate`

`@Validate` marks a method that checks the options of its class together, once they are read:

```java
private int minPlayers = 1;
private int maxPlayers = 10;

@Validate
private void playersInOrder() {
  if (minPlayers > maxPlayers) {
    throw new IllegalArgumentException("minPlayers is above maxPlayers");
  }
}
```

- It rejects them by throwing. The load fails with a `ConfigLoadException` that holds the
  message, after the path of a section or the name of the field, before the file is backed
  up or written back. `REPORT_ALL_ERRORS` lists each method that fails, under the path of the section (an
  empty one for the config itself), and doesn't run them when an option in it failed already.
- It is an instance method without parameters that returns nothing, and can be private. Any other
  fails the load, naming it. A class can have several; inherited ones run first.
- It can be in the class of a config, a section, a custom data type or a record, also of the
  elements of lists, sets and arrays. It doesn't run for values read by a serializer of their own.
- A section or value missing from the file is not checked. Dumping checks nothing, unless
  [`VALIDATE_BEFORE_DUMP`](#checking-values-before-a-dump) is on.

#### Checking values before a dump

With `ACDefaultSettings.VALIDATE_BEFORE_DUMP` on (off by default), a dump checks the values it
writes as a load checks those it reads: the rules of fields and element types (`@Min`, `@OneOf`,
your own, ...) and the `@Validate` methods. An invalid default is then noticed when the file is
first written, not when it is next loaded:

```java
resolver.loadOrDump(config, path, new Settings().put(ACDefaultSettings.VALIDATE_BEFORE_DUMP, true));
```

- The first value rejected fails the dump with an `IllegalArgumentException`, also with
  `REPORT_ALL_ERRORS`. Nothing is written: an existing file stays as it was.
- A rule that returns `ValidationResult.useDefault()` fails the dump too, as there is no other
  value to write.
- It also applies when a load writes the file back, for missing options or after a migration. A
  migration that fails this way makes no backup.
- Values written by a serializer of their own are checked by the rules on their field, but their
  own fields and `@Validate` methods are not. `ConfigResolver#schema` checks nothing.

#### The charset of files and streams

`ACDefaultSettings.CONFIG_CHARSET` sets the charset files and streams are read and written in. It
was always UTF-8, which is still the default:

```java
Charset cyrillic = Charset.forName("windows-1251");
resolver.load(config, path, new Settings().put(ACDefaultSettings.CONFIG_CHARSET, new ConfigCharset(cyrillic, false)));
```

- With `strict` (`new ConfigCharset(StandardCharsets.UTF_8, true)`), a load fails on bytes that
  aren't valid in the charset, before any option is set or the file is written back. Without it, the
  default, they are replaced with U+FFFD as before, and a load that writes the file back, for
  missing options or after a migration, writes the replacements.
- Dumping text the charset can't hold to a file always fails, and an existing file stays as it was.
  Dumping it to an `OutputStream` fails with `strict` and writes `?` without it.
  The error names the charset.
- The new `WritableObject#writer(Settings)` gets the settings of the dump, so that the files and
  streams of `WritableObject` use the charset too. By default it calls `writer()`.
- Readers, writers and strings hold text already: the setting doesn't apply to them.

#### Rejecting duplicate keys in YAML

With `YamlConfig.REJECT_DUPLICATE_KEYS` on (off by default), a YAML file with a key twice in the
same mapping fails to load with an `IllegalArgumentException` naming the file, the key and where it is,
before any option is set or the file is written back. Its cause is a
`DuplicateKeyException`. Otherwise the last value wins, unnoticed:

```yaml
port: 8080
port: 9090    # Duplicate key 'port' at line 2, column 1
```

- Keys are compared as the text they are read as: `1` and `'1'` are the same key.
- Overriding a key merged with `<<` is not a duplicate.
- It also works with a `YamlConfig.YAML_INSTANCE` of your own, whose options it doesn't change.

#### `@DeprecatedOption`

`@DeprecatedOption` marks an option that a better one replaced, so that files that still have it
keep working while their users are told to move on:

```java
@DeprecatedOption(since = "2.4", message = "use 'max-players'")
private int maxPlayers = 20;
```

- It is still read and checked as before, and each load that finds it in the file logs a warning
  naming its path, `since` and `message` (logger `com.mrivanplays.annotationconfig.deprecation`).
- A file without it doesn't miss it: it is not written back for it, nor, for a deprecated
  `@ConfigObject`, for the options of the section.
- A dump leaves it out. A load that writes the file back (for missing options, or after a
  migration) keeps it when the file has it, with `message` as a comment below its own comments. A
  later dump of the config doesn't know what the file had, so it leaves the option out: copy its
  value into the option that replaces it when loading, to keep it.
- The JSON Schema marks it `"deprecated": true`, with `message` as `deprecationMessage`, which VS
  Code shows.
- Only the fields of a config and of `@ConfigObject` sections can be deprecated. On a field of a
  custom data type or a record component, it fails, naming the field, the first time the type is
  read or written (also for a record `@ConfigObject`, which is read whole).
- Remove a deprecated option for good with a `@ConfigVersion` migration.

The setting `ACDefaultSettings.DEPRECATION_HANDLER` replaces the warning, such as to use the
application's own logger:

```java
DeprecationHandler handler = (path, deprecation) ->
    logger.warn("'{}' is deprecated since {}", path, deprecation.since());
Settings settings = new Settings().put(ACDefaultSettings.DEPRECATION_HANDLER, handler);
```

- The handler gets the option's dotted path (`limits.max-players`) and its `@DeprecatedOption`,
  after the option is read.
- The default, `DeprecationHandler.DEFAULT`, logs the warning; a handler can call it too.
- What a handler throws stops the load, also with `REPORT_ALL_ERRORS`, so it can reject files that
  still have deprecated options.
- One handler serves every load with its settings, also from several threads at once, so it must be
  thread-safe.

### Fixes

- A custom data type that is rejected gets back the values it had. A load fills the object the field holds,
  which kept the values read when one of them couldn't be read, or when the validator of a custom
  annotation on the field rejected it, also with `ValidationResponse.failSilently()`.
- A value that doesn't fit the type of its field, such as one of the wrong type from a serializer, is
  reported with the others with `REPORT_ALL_ERRORS`. It stopped the load.
- `LinkedList`, `Deque` and `Queue` fields are loaded; they could only be dumped. A list of another
  type fails with a message that names the supported ones.
- The JSON Schema has every option of a section when a dotted `@Key` into a section inside it
  (`@Key("a.b.y")`) is declared before it, and the section's description. They were missing.
- YAML no longer writes the comments of a top-level map above another map with the same key in a section
  (`limits` and `server.limits`).
- A comment on a config class that has a line break is written with every line as a comment, as one on a field
  is. Only its first line was, so the file couldn't be loaded, or had an option that was meant as a comment.
- When a dump fails because writing does, the error has the exception of the file, stream or writer as its
  cause. It only said that writing failed, and nothing failed when closing the writer did. A `PrintWriter`
  you pass keeps its exceptions to itself, so there the error still can't say why.
- A record with one component is read from the component's bare value, as which it is written
  (`record Id(int value)` in a `List<Id>` is `[3]`). The load failed with "does not have an empty
  constructor" in a list, set or array, and with "A field became inaccessible" in a field.
- A custom data type or record with one field that is a list, map, record or other data type is read back
  from what is written for it. A list in a list was read as a list instead of the type, and a map or
  section was ignored, so the field was `null` or kept its value.
- Empty maps keep their place in records and custom data types. A list of records whose only
  component is a map used to lose every record with an empty map.
- For a type with just one field, an empty map or a section containing the field's own key is written
  under that key. For `record Counts(Map<String, Integer> counts)`, a map with the entry `counts: 3`
  is written as `{counts: {counts: 3}}`, and so is a record or custom data type that has a field with
  that key. The schema accepts both forms. For a map, only a section with just the field's key and a
  map, empty text or null under it is read as the explicit form. Other entries alongside that key
  used to be lost.
- The arrays of scalars in a map (`Map<String, int[]>`) are read as arrays. They were read as lists, so using
  one failed with a `ClassCastException`.
- A type of the JDK without a serializer, such as `Locale` or `Path`, fails a dump or load with a
  message that says to register one. It failed with an `InaccessibleObjectException` about one of its
  private fields, or said that the type needs a section.
- A value that isn't a section, read into a map, fails with a message that says so.
- A registered serializer now writes the values it reads in nested maps, lists and arrays. The `Foo`s
  in a `Map<String, List<Foo>>` were read by their serializer, but written without it, as their
  `toString()` in YAML, so a dumped file couldn't be read back. Those in a `Map<String, Map<String, Foo>>`,
  a `List<Map<String, Foo>>` and a `List<Foo>[]` were read and written without it.
- A list, set, array or map in the bound of a wildcard (`List<? extends List<Long>>`) or of a type
  variable (`T extends List<Long>`) keeps the types of its elements. They were lost, so:
  - numbers were read as they are in the file: a `Long` as an `Integer`, which failed with a
    `ClassCastException` once it was used.
  - custom data types in lists were read as `DataObject`s.
  - enum constants in lists failed the dump with "it has no fields".
  - registered serializers were not used. In a `Map<String, ? extends List<Point>>`, the one for
    `Point` now writes and reads each point, and the load fails if it rejects one. A serializer
    registered for the exact wildcard or type variable still writes and reads the whole list.
- A serializer registered for a parameterized type (`Box<Point>`) now also applies to the elements of
  lists, sets and arrays of that type (`List<Box<Point>>`), as it does to fields. Only one registered
  for the class (`Box`) did, which still applies to those without one for their exact type.
- A migrated file is backed up only once the new one is written completely. The backup was made
  first, so when writing the new file failed, such as for a field without a default value, every
  further load added another backup.
- Migrating values passed to `load` as a `Map` failed with an `ArrayStoreException` when they held an
  array of a specific list or map type, such as a `LinkedList[]`.
- The warning that `@Ignore` is not supported on record components is logged for each component that
  has it. Only the first one of a record was named.
- The error of a value that isn't a section, read into a custom data type or record with several fields,
  now says that it needs a section. It said that the type "does not have exactly 1 field".
- A `@RawConfig` field in a section was treated as an option when a config was dumped: the dump failed
  with "No default value for field" if the field was `null`, and wrote the section's values a second
  time under the field's key after a load. The field is now never written, and a dump sets it to the
  values of its section, as it does for the config's own.
- An empty element of a primitive array (`[1, '']` for an `int[]`) failed with an error without a
  message. It now says which element has no value.
- The error of a record whose constructor rejects the values read now holds the message of what the
  constructor threw. It was only in the cause, so `REPORT_ALL_ERRORS` didn't list it.
- A record `@ConfigObject` with a registered serializer couldn't be loaded: it was written field by
  field, as a section, but read by its serializer, which got the section instead of what it writes.
  It is now one value, written and read by its serializer, as with `@Serializer` on the field.
- The dotted keys in a record section (a `@ConfigObject` or `@Polymorphic` config field that holds a
  record), and in the sections inside one, are read nested in YAML, JSON, JSON5 and TOML, as they are
  written. They were looked up as one key (`max.players:`), so the values in the file were ignored. The
  schema of a `@Polymorphic` section had them as one key for its records too. Records that aren't
  sections, such as the elements of a list, still have them as one key.
- The schema of a config with a `@Polymorphic` section whose implementation, a class, has a field of the
  same `@Polymorphic` type failed with a `StackOverflowError`.
- A serializer's context now `originatesFromField()` wherever it is created for a field: when a
  config field or a field of a custom data type (also the one field of a type written as its bare
  value) is written, and when a record `@ConfigObject` is read by its serializer, as it already did
  when fields are read. It was created from the field's name, value and types, but said it didn't
  come from a field.
- `@Polymorphic` on a `sealed` type without listing the subtypes now finds every implementation:
  a class that two sealed types permit was added twice, so the annotation was rejected as listing
  it twice; a concrete base type was not one of its own implementations; and the subclasses a
  concrete sealed subclass permits were left out. A value of such a class couldn't be written or
  read.
- `@Min` and `@Max` on a `String` count its characters (code points), as JSON Schema's `minLength`
  and `maxLength` do. They counted UTF-16 units, so a character outside the Basic Multilingual
  Plane, such as an emoji, counted as two, and text the schema allowed could fail to load.
- `@Min`, `@Max`, `@OneOf` and `@Matches` on the lower bound of a wildcard
  (`List<? super @Max(...) Integer>`) were ignored, when loading and in the JSON Schema. Only upper
  bounds were followed.
- Loading a config whose `@ConfigObject` field is `null` now names the field, as dumping it does.
- The fields of custom data types, the one field of a type written as its bare value and record
  components are read the same way. A record component or the one field that is read as no value
  (an empty number) keeps its value when it is primitive, as a field of an object did, and also
  with `USE_DEFAULT_VALUE` when it isn't: the one field failed when it was primitive, and a
  component became `0` or `null`.
- A section where a list, set or array is expected is read as a list of that one section, as any
  other single value is. It was read as the element type or as the list type itself, which failed.
  One whose elements are single values [fails the
  load](#a-section-where-single-values-are-expected-fails-the-load).
- A serializer that returns `null` for a map value now fails with the message it gives for a list
  element or a field, instead of a bare `NullPointerException`.
- A map key with a line break is written in double quotes in YAML (`"a:\nb"`). It was written over
  several lines, which couldn't be loaded again when a line ended with a colon, and a next line
  character (`U+0085`) was read back as a space. Files written before that load still do.

## Version 3.1.2

### New features

#### `@Key.ToDotted`

`@Key.ToDotted` on a field uses the field's name turned from camel case into a dotted key as its
key: `maxPlayers` becomes `max.players`, so the option is `players` in the section `max`, as with
`@Key("max.players")`. A new part starts where a lower case letter or a digit is followed by an
upper case one, and before the last letter of an upper case run that a lower case letter follows;
every letter is written in lower case (`maxHTTPConnections` becomes `max.http.connections`, `URL`
becomes `url`). A `@Key` on the same field wins.

#### `SerializationContext#ofField`

`SerializationContext.ofField(field, annotatedConfig)` (and its overload with `Settings`) creates a
context for a field, as `fromField` does, but reads the field's value only the first time
`getDefaultValue()` is called, and keeps it. It doesn't throw `IllegalAccessException`: the field
must be accessible, or `getDefaultValue()` throws an `IllegalStateException`. `fromField` still
reads the value right away; prefer `ofField` for an accessible field.

`SerializationContext#originatesFromField()` tells whether a context was created for a field, by
`fromField` or `ofField`; its default value is then the field's value.

Loading passes serializers such contexts, so the value a field holds is read only by those that
ask for it, such as the default serializer when it fills an object, a record or a `@Polymorphic`
value the field holds.

#### `StringBuilderWriter`

`utils.StringBuilderWriter` is a `Writer` into a `StringBuilder` without the locking of a
`StringWriter`, for a `ValueWriter` that builds its whole output before writing it once, as the
YAML and JSON writers do. `new StringBuilderWriter(capacity)` sizes the builder up front,
`length()` tells how much was written, and `writeTo(writer)` writes the text to another writer in
one call. It is not thread safe.

### Changes

- `SectionObjectList` (YAML) is thread safe: it can be read and updated by several threads at once.
  Before, an `update` while another thread read the list could make that thread see a wrong entry
  or fail, and two concurrent updates could lose one of them or corrupt the list. An update now
  replaces the list's entries with a changed copy, so:
  - its `iterator()`, `spliterator()` and `stream()` go over the entries the list held when they
    were created, also when the list is updated meanwhile; updating it while they were in use made
    them throw a `ConcurrentModificationException`;
  - `getAsMap()` returns the entries the list holds when it is called; it was a view that later
    updates changed;
  - an update takes time in proportion to the list's size, as it copies every entry.
- Failures that were thrown as a plain `RuntimeException` now have a more specific type, still a
  `RuntimeException`, so code that catches `RuntimeException` keeps working:
  - reading or writing a file, a reader or a writer fails with an `UncheckedIOException` (in
    `load`, `dump`, `resolveMultiple`, backing up a migrated file, and the writer
    `WritableObject` opens for a path);
  - a class that can't be created (no empty constructor, a constructor that throws or can't be
    made accessible, a record without its canonical constructor) fails with an
    `IllegalStateException`;
  - a record whose constructor rejects the values read fails with an `IllegalArgumentException`.
- Writing YAML without a configured `YamlConfig.YAML_INSTANCE` takes 39-59% less time and
  allocates 30-48% less (see `BENCHMARKS.md`): the values go straight to SnakeYAML's emitter
  instead of through its serializer.
  The output is the same. Such writes also no longer wait for each other on the shared instance.
- Reading YAML without a configured `YamlConfig.YAML_INSTANCE` takes 16-31% less time and
  allocates 11-20% less (see `BENCHMARKS.md`): the values are read straight from SnakeYAML's
  parser events instead of through its composer and constructor. They are the same, anchors,
  aliases, standard tags (`!!str`, `!!binary`, ...) and merge keys included, and so are the errors
  of an invalid file. A few rare documents, such as one with a tag on a list or map, a list or map
  as a key, or an inline map as a merge key's value (`<<: {a: 1}`), are still read through the
  composer and constructor, and parsed twice.
- Reading JSON takes 8-24% less time and reading JSON5 10-22% less, and both allocate 3-24% less;
  reading TOML takes 3-11% less time and allocates 1-15% less (see `BENCHMARKS.md`). A number
  read into a whole-number field (`int`, `long`, `BigInteger`, ...) is converted directly instead
  of through its text, which matters most for Gson, as it reads every number as a `BigDecimal`. A
  decimal is still cut at its decimal point, and a number out of the field's range fails with the
  same error as before. Text, booleans, characters and numbers read into a field without a
  registered serializer, also a field of a custom data type, are converted with less overhead and
  fewer temporary objects, which the nested and large configs show most.
- Writing a config with objects in it (custom data types, records, `@Polymorphic` values, maps)
  allocates less: 11-21% less for the nested and large configs of `BENCHMARKS.md` in JSON, JSON5
  and TOML, whose large config is also written in 11% (JSON5) and 14% (TOML) less time. The
  default serializer builds the map of each object it writes once; it was wrapped in a
  `DataObject` and copied out of it again at every level of nesting. A `DataObject` that the
  default serializer returns, e.g. to a serializer that calls it, is read and changed as before.
- Looking up the serializer of a value computes the hash of a generic type such as
  `List<String>` only if a serializer is registered for its class (`List`). Every lookup computed
  it as soon as any serializer was registered, as in most applications and always in TOML.
- Writing JSON allocates less: 12-30% less than 3.1.1 for the configs of `BENCHMARKS.md`, with the
  change above. Gson writes into one buffer sized to the previous output, in chunks, where it
  copied the text into a growing buffer one character at a time, and the final line break no
  longer copies the whole text once more. The output is the same.
- Writing JSON5 takes 11-20% less time for the nested, large and validated configs of
  `BENCHMARKS.md`, which have many indented lines: a line is indented by filling in its spaces,
  where repeating a two-space string set up a copy for every line. The output is the same.
- Reading values checked by `@Min`, `@Max`, `@OneOf` or `@Matches`, enums and records takes 37-46%
  less time in JSON, JSON5 and TOML and 28% less in YAML, and allocates 22-42% less (the validated
  config of `BENCHMARKS.md`). The annotations on a field's element types are read once per field,
  and an element is named for an error message only when its check fails; an enum's constants
  are looked up once per enum, and a record is created from its values without a map of them by
  name. The checks and their errors are the same.
- The JSpecify nullness of the maps of values that loads and dumps pass around now says that they
  can hold `null` (a YAML `~` or JSON `null` value): they are `Map<String, @Nullable Object>`.
  Java code is unaffected. Kotlin code, which enforces these annotations, may need `Any?` where it
  used `Any` for their values, also in the signatures of its implementations of these interfaces:
  - `ValueReader#read` returns such a map, `ValueWriter#write` takes one, and `KeyResolver#unbox`
    and `KeyResolver#boxTo` take one, `boxTo` also a `@Nullable` value (`DottedResolver` and the
    `KeyResolver.DEFAULT` and the TOML key resolver do the same);
  - `ConfigResolver#load(Object,Map)` and `load(Object,Map,Settings)` take such a map;
  - `DataObject#getAsMap()`, `MapUtils#deepCopyWithStringKeys`, `MapUtils#withStringKeys`,
    `MapUtils#unmodifiableDeepCopy`, the deprecated `MapUtils#getLastCommonMap` and
    `ConfigSchema#asMap()` return such a map;
  - the `DataObject` constructors that take a map, `MapUtils#populateFirst` and the
    `ConfigSchema` constructor accept maps with `null` values, and `MapUtils#copyWithStringKeys`
    a function that returns `null`.
- A custom annotation's `AnnotationValidator#writeValue` is no longer called with `null`, which
  its signature doesn't allow, when a field's serializer writes `null` as its value.
- Every package has a description in the javadoc. The `core.internal` package, which is not API,
  is left out of it.

### Fixes

- `AnnotationAccessor.EMPTY` could be `null` for the rest of the JVM's life if the library
  initialized the accessor's implementation before the interface, and two threads doing these
  first at once could deadlock.
- A `ConfigResolver` kept its builder's list of file extensions, so `withFileExtension` called on
  the builder after `build()` also added the extension to the resolvers it had already built.
  `build()` now gives each resolver its own copy.
- A file saved as UTF-8 with a byte order mark, as Windows Notepad can save it, is read without
  it. In `.properties` it became part of the first key, so that option counted as missing and,
  with `GENERATE_NEW_OPTIONS`, the file was rewritten with its default instead of the value it
  held; TOML failed to load such a file. This applies to every load: from a file, a reader, a
  stream or a string.
- An empty map field (`Map<String, Integer> limits = new HashMap<>()`) is written as an empty map
  in YAML, JSON, JSON5 and TOML. It was left out of the output, so loading the file kept the
  field's default, and an empty map in a file (`limits: {}`) failed to load into a `Map` field.
  `.properties`, which has no maps, still leaves an empty one out.
- With `FIND_STATIC_FIELDS`, a static field of a `@Polymorphic` implementation whose key is the
  discriminator (`@Key("type") static String TYPE`) was written over the discriminator, so the
  file no longer named the implementation, and loading set the field to the discriminator's value.
  Dumping, loading and generating a schema now reject it as they reject an instance field with that
  key. Without the setting, such a field is a constant and still allowed.
- A migration strategy that changed a list in place (`values.get("names").getAsList().add(...)`),
  or a map inside a list, also changed the list it was read from: in a map passed to
  `load(Object, Map)`, which a migration is meant to leave as it is, and in YAML another key
  that is an alias of the same list. Strategies now get copies of the lists, arrays and the maps in
  them, as they already did of the other maps.
- A `null` element of a list, set or array fails to write to `.properties` with an error that
  names its key, as TOML rejects it. It was written as the text `null`, which read back as the
  string `"null"` or failed to load into a list of numbers, enums and the like. A `null` value is
  still written as an empty value.
- A `char` field holding NEL (U+0085, a line break in YAML 1.1) was read back from YAML as a space:
  a character was written as a plain scalar, which SnakeYAML wrote single-quoted with a raw line
  break. YAML now writes a character double-quoted, like a string (`initial: "x"`, `"\N"` for
  NEL), also in lists and arrays (`letters: ["a", "b"]`). Files written by earlier versions still
  load.
- A `@ConfigObject` section with a dotted key (`@Key("server.limits")`) is nested as a dotted key
  of an option is (`server:` holding `limits:`), in YAML, JSON, JSON5 and TOML, and in the schema.
  It was written as one key (`server.limits:`), which loading looked for nested: in YAML, JSON and
  JSON5 the section counted as missing on every load, so its values in the file were never read
  and, with `GENERATE_NEW_OPTIONS`, were replaced by the ones the object held. Files written that
  way still load, the section with the values the object holds; TOML still reads its values.

## Version 3.1.1

### New features

#### `@OneOf`

`@OneOf` restricts a `String` option to a fixed set of values. Loading a value that is not one of
them fails with an `IllegalArgumentException` naming the option, the allowed values and the
value:

```java
@OneOf({"survival", "creative", "adventure"})
private String gamemode = "survival";
```

- Values are compared case-sensitively; `@OneOf(value = {...}, ignoreCase = true)` ignores case,
  and the field keeps the value as written in the config.
- Values are compared as the field receives them: a number or boolean in the file (`mode: 1`, or
  YAML's `mode: yes`) is compared as `"1"` or `"true"`.
- Like `@Min` and `@Max`, it can be put on element types: `List<@OneOf({...}) String>`, the keys
  and values of maps, nested types, the bound of a wildcard, record components, and arrays
  (`@OneOf({...}) String[]` restricts the elements).
- It applies to the fields of a config, its config objects, custom data types and records, in
  every format.
- On a type other than `String`, or without values, loading a value for the field fails.
- Prefer an enum when the values mean something to your code; use `@OneOf` when the option stays
  a `String`.

#### `@Matches`

`@Matches` restricts a `String` option to the values that match a regular expression. Loading a
value that doesn't match fails with an `IllegalArgumentException` naming the option, the
expression and the value:

```java
@Matches(value = "#[0-9a-f]{6}", message = "a colour such as #ff00aa")
private String color = "#ffaa00";
```

```
java.lang.String color ; deserialized value does not match, expected a colour such as #ff00aa ; got: 'red'
```

- The whole value must match (`Matcher#matches()`): `[a-z]+` rejects `abc1`. The expression is a
  `java.util.regex.Pattern`, compiled once.
- `ignoreCase = true` ignores case, and the field keeps the value as written in the config.
- `message` describes the values that match in words; the error names it instead of the
  expression.
- Values are matched as the field receives them: a number in the file (`version: 12`) is matched
  as `"12"`.
- Like `@OneOf`, it can be put on element types: `List<@Matches("[a-z_]+") String>`, the keys and
  values of maps, nested types, the bound of a wildcard, record components, and arrays
  (`@Matches(...) String[]` restricts the elements).
- It applies to the fields of a config, its config objects, custom data types and records, in
  every format.
- On a type other than `String`, or with an invalid expression, loading a value for the field
  fails.

#### Report every option that can't be read

By default, loading stops at the first option it can't read. With the new
`ACDefaultSettings.REPORT_ALL_ERRORS` setting, it reads every option and then throws one
`ConfigLoadException` that lists all of them:

```java
try {
  resolver.load(config, path, new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true));
} catch (ConfigLoadException e) {
  for (ConfigLoadException.Problem problem : e.problems()) {
    logger.warn(problem.key() + ": " + problem.cause().getMessage());
  }
}
```

```
3 options of the configuration config.yml could not be read:
- 'port': int port ; deserialized value is above the maximum allowed (65535) ; got: 70000
- 'server.mode': java.lang.String mode ; deserialized value is not one of the allowed values [survival, creative] ; got: 'hardcore'
- 'level': Unknown value 'impossible' for enum com.example.Level; expected one of [easy, hard]
```

- Every reason loading fails on a value is collected: `@Min`, `@Max`, `@OneOf` and `@Matches`,
  custom annotation validators, unknown enum constants, values that aren't numbers, unknown
  `@Polymorphic` types, ...
- A problem's key is the option's path: `server.port` for an option of the section `server`. The
  options of a section, also of a `@Polymorphic` one, are reported one by one. A list, map,
  record or custom data type is one option: its first failing element is the problem.
- A problem's `value()` is the value the file holds for the option, as the format read it (a
  `BigDecimal` from JSON, a `Map` for a record or an unknown `@Polymorphic` type, ...), to show it
  in your own messages. It is `null` when the file has no value for it.
- `ConfigLoadException` is serialized without its problems, as their values can be of any type:
  a deserialized one has no `problems()`, but its message and suppressed exceptions list them.
- The options that can be read get their values; the ones that fail keep theirs.
- `ConfigLoadException` is an `IllegalArgumentException`, as the first failure is without the
  setting, and each problem's exception is also a suppressed exception of it.
- A file with options that can't be read is not written again, also not with
  `GENERATE_NEW_OPTIONS` or after a migration, as without the setting.
- The setting is off by default: loading still stops at the first failure.

#### JSON Schema of a config

`ConfigResolver#schema(config)` generates a [JSON Schema](https://json-schema.org/) (draft-07) of
the files the resolver writes for `config`. Editors use it to complete and check a config while
it is edited: VS Code for JSON, and with extensions YAML (`# yaml-language-server: $schema=...`)
and TOML (Even Better TOML, `#:schema ...`).

```java
ConfigSchema schema = YamlConfig.getConfigResolver().schema(new MyConfig());
schema.write(Path.of("config.schema.json"));
```

- Each option gets the type of its field, its comments as its `description`, and the value the
  config holds as its `default`.
- `@SkipSchemaDefault` on a field or record component leaves its `default` out, for a value that
  shouldn't be in a shared schema, such as a password. On a section, a record or a custom data type,
  nothing in it gets a `default`. A list, set, array or map whose elements have such a field gets none
  either. `AnnotationUtils#skipsSchemaDefault(Field)` tells whether a field has it.
- `@Min` and `@Max` become `minimum` and `maximum`, on a `String` `minLength` and `maxLength`.
  `@OneOf` and enums become `enum` (enum constants lower case, as they are written; they are read
  ignoring case). With `@OneOf(ignoreCase = true)` the values are only `examples`. `@Matches`
  becomes `pattern` (anchored, as `@Matches` matches the whole value), except with `ignoreCase`,
  which JavaScript's regular expressions can't say inside the expression. Annotations on element
  types (`List<@Max(...) Integer>`, map keys and values, arrays) apply to the elements.
- Sections, records, custom data types (a type with one field as its field's value), lists,
  arrays and maps are described down to their values. A `@Polymorphic` value is `anyOf` its
  implementations, each chosen by its discriminator.
- The schema follows the resolver's settings as a dump does: dotted keys are nested in YAML, JSON
  and TOML and stay flat in `.properties`, and fields are in the order they are written.
  `schema(config, settings)` takes settings, as `dump` does.
- No option is required, as a config loads without them, and keys the schema doesn't describe
  are allowed, as loading ignores them.
- A type with a serializer in the `SerializerRegistry` can be anything: only the serializer knows
  what it writes. Custom annotation validators are not described.
- `ConfigSchema` holds the schema: `asMap()`, `toJson()`, `write(...)` to a `Path`, `File` or
  `Writer`, and `writeIfMissing(...)` to a `Path` or `File`, which leaves an existing file as it
  is, also an outdated one.

The new `ACDefaultSettings.SCHEMA_REFERENCE` setting makes a dump reference the schema, so an
editor finds it without being configured, also after the file is written again:

```java
resolver.loadOrDump(
    config, path, new Settings().put(ACDefaultSettings.SCHEMA_REFERENCE, "config.schema.json"));
```

| Format        | Written first                                       |
|---------------|-----------------------------------------------------|
| JSON, JSON5   | a `"$schema": "config.schema.json"` key             |
| YAML          | `# yaml-language-server: $schema=config.schema.json` |
| TOML          | `#:schema config.schema.json`                       |
| `.properties` | nothing: no editor checks it against a schema       |

- It isn't set by default, so dumps are unchanged.
- Loading ignores the reference. In JSON and JSON5, an option with the key `$schema` fails the
  dump as a duplicate key, and a reference with a line break is rejected.
- `ValueWriter` has two new default methods for this, `schemaComment(String)` and
  `writesSchemaKey()`, so a custom format can reference a schema too.

#### `Set` fields

Options, and the fields of custom data types and record components, can be `Set`s. A set is
written as a list, in its iteration order, and read from one:

```java
private Set<String> admins = new LinkedHashSet<>(List.of("ivan"));
private EnumSet<TimeUnit> units = EnumSet.of(TimeUnit.SECONDS);
```

- The field's type decides the set it gets: a `LinkedHashSet`, which keeps the order of the file,
  for `Set`, `HashSet` and `LinkedHashSet`, an `EnumSet` for `EnumSet`, and a `TreeSet` for
  `SortedSet`, `NavigableSet` and `TreeSet`. Loading a set of any other type fails with a message
  naming these.
- An element written twice is read once. A single value is read as a set with that one element,
  as it is for lists.
- Elements are read like the elements of lists: each with its type's serializer, scalars converted
  to the element type, enums ignoring case. `@Min`, `@Max`, `@OneOf`, `@Matches` and
  `@Polymorphic` apply to the elements as they do in lists (`Set<@Max(maxInt = 10) Integer>`), and
  so do sets as values of maps (`Map<String, Set<Long>>`).
- A `null` element fails to load into an `EnumSet` or `TreeSet`, which can't hold it, and so do
  elements of a `TreeSet` that are not comparable.
- `ConfigResolver#schema` describes a set as an array with `"uniqueItems": true`.
- `.properties` writes a set of scalars or enums as a value with commas, as it writes lists (see
  [Lists and sets in `.properties`](#lists-and-sets-in-properties)).

Sets failed before: writing one with `Can't serialize a java.util.LinkedHashSet: it has no
fields`, reading one with `Can not set java.util.Set field ... to java.util.ArrayList`.

#### Lists and sets in `.properties`

`.properties` writes lists, sets and arrays of enums and other types written as text as it writes
arrays of scalars, as one value with the elements separated by commas, and reads them back:

```java
private List<String> names = List.of("a", "b");
private Set<Integer> ports = new LinkedHashSet<>(List.of(80, 443));
private TimeUnit[] units = {TimeUnit.SECONDS, TimeUnit.MINUTES};
private List<String> empty = List.of();
```

```properties
empty=
units=seconds, minutes
ports=80, 443
names=a, b
```

- Each element is written and read by its type's serializer, so an enum with a registered
  serializer, `UUID` with `UuidToStringSerializer` and other types written as text work too.
- An empty value is read into a list, set or array field as no elements, so empty ones are read
  back. It was a list or array with one element, an empty string or `null` for numbers, and failed
  for arrays of primitives and lists and arrays of enums. Into any other field it is still an empty
  string, and the other formats are unchanged: `names: ''` in YAML is still a list with one empty
  string.
- A single value of any type is read as a list with that one element. It failed for elements that
  are not scalars, such as enums (`units=days`), which an array already read.
- As in arrays, an element with a comma is read as two, and a list of lists or maps fails to write
  with `'<key>': .properties does not support nested arrays, maps or lists`.
- A `List<Object>` or `Object[]` is written, but its elements are read back as strings: there is no
  type to convert them to.

Writing a list or set failed with `'<key>': .properties does not support lists`, as did an array of
enums. Reading a value with a comma into a `List<String>` gave one element holding the array's
text (`[Ljava.lang.Object;@...`), and into a list of numbers failed with an unrelated error.

#### Dumping to and loading from a `String`

`ConfigResolver#dumpToString(config)` returns the text a dump would write to a file, and
`ConfigResolver#loadFromString(config, text)` loads a config from such a text, each also with
`Settings`. Before, this took a `StringWriter` or `StringReader` around `dump` and `load`.

```java
String yaml = YamlConfig.getConfigResolver().dumpToString(config);
YamlConfig.getConfigResolver().loadFromString(config, "port: 8080\n");
```

- The text is exactly what a file gets, comments and the final line break included.
- Loading from a `String` works as loading from a `Reader`: a `@ConfigVersion` config is migrated
  in memory, and nothing is written back.

#### Migrating without backup files

A file that a load migrates to the current `@ConfigVersion` is copied to `<name>.v<version>.bak`
before it is rewritten. The new `ACDefaultSettings.BACKUP_MIGRATED_FILES` setting turns that copy
off, for example for a directory of many small data files whose backups would pile up:

```java
resolver.load(data, path, new Settings().put(ACDefaultSettings.BACKUP_MIGRATED_FILES, false));
```

- It defaults to `true`: files are backed up as before unless the setting is turned off.
- **Without a backup, the file as it was before the migration is lost.** A migration strategy with
  a bug, one that drops or changes a value it shouldn't, or rolling back to an older version of
  the config class can't be undone, and the old values can't be recovered. Turn it off only for
  files that can be lost or rebuilt.
- Loads from a reader, a string or a map never write a file, so the setting changes nothing for
  them.

#### What a `ConfigResolver` was built with

`ConfigResolver` returns what its builder was given:

- `valueReader()` and `valueWriter()`: the `ValueReader` and `ValueWriter` it reads and writes
  values with.
- `commentPrefix()`: the prefix of its comments, such as `"# "` for YAML, or `null` for a format
  without comments, such as JSON.
- `fileExtensions()`: the file extensions it reads, as a list that can't be modified.

#### `UuidToStringSerializer`

`UuidToStringSerializer` (in `serialization.helpers`) writes a `java.util.UUID` as its text
(`123e4567-e89b-12d3-a456-426614174000`) and reads it from it. It is not registered by default;
register it before loading or dumping a config with `UUID` fields:

```java
SerializerRegistry.INSTANCE.registerSerializer(UUID.class, new UuidToStringSerializer());
```

- It applies to fields, the elements of arrays, lists and sets, record components and the fields
  of custom data types. Like any registered serializer, it does not apply to the values of maps.
- Reading ignores case and surrounding spaces. An empty value is no value, and text that is not a
  UUID in its usual 8-4-4-4-12 form fails loading with a message that says what is expected.

#### `DurationSerializer`

`DurationSerializer` (in `serialization.helpers`) writes a `java.time.Duration` as a whole number
followed by a unit: `30s`, `5m`, `2h` or `1d`. It is not registered by default; register it before
loading or dumping a config with `Duration` fields:

```java
SerializerRegistry.INSTANCE.registerSerializer(
    Duration.class, new DurationSerializer(ChronoUnit.MINUTES));
```

- A duration is written in the unit passed to the constructor when it is a whole number of it, and
  otherwise in the largest smaller unit it is a whole number of: with `MINUTES`, 5 minutes are
  `5m` and 90 seconds `90s`. A fraction of a second is written in ISO-8601 (`PT1.5S`). Nothing is
  rounded away.
- The unit is `SECONDS`, `MINUTES`, `HOURS` or `DAYS`; the constructor rejects any other.
- It applies where `UuidToStringSerializer` does: fields, the elements of arrays, lists and sets,
  record components and the fields of custom data types, not the values of maps.
- Reading accepts every unit, ignoring case, and ISO-8601 durations (`PT1H30M`). An empty value is
  no value, and anything else fails with a message that says what is expected.

#### `UriToStringSerializer`

`UriToStringSerializer` (in `serialization.helpers`) writes a `java.net.URI` as its text
(`https://example.com/path`) and reads it from it. It is not registered by default; register it
before loading or dumping a config with `URI` fields:

```java
SerializerRegistry.INSTANCE.registerSerializer(URI.class, new UriToStringSerializer());
```

To accept only some schemes, pass a predicate of the scheme:

```java
SerializerRegistry.INSTANCE.registerSerializer(
    URI.class, new UriToStringSerializer(Set.of("http", "https")::contains));
```

- It applies where `UuidToStringSerializer` does: fields, the elements of arrays, lists and sets,
  record components and the fields of custom data types, not the values of maps.
- Reading ignores surrounding spaces. An empty value is no value, and text that is not a URI
  fails loading with the reason, such as `Invalid URI 'http://exa mple.com': Illegal character in
  authority`.
- Without a predicate, every URI is read, also relative ones (`docs/index.html`). With one, the
  predicate gets the scheme in lower case, as schemes ignore case (`HTTPS://...` is `https`), and a
  URI without a scheme or with one the predicate rejects fails loading.
- Writing doesn't check the predicate.

#### `ContextFreeFieldTypeSerializer`

`ContextFreeFieldTypeSerializer` is a `FieldTypeSerializer` that reads and writes a value from the
value alone. Implement `deserializeSimple(DataObject)` and `serializeSimple(T)`; its
`deserialize` and `serialize` call them and ignore the `SerializationContext` and the
`AnnotationAccessor`:

```java
public final class PointSerializer implements ContextFreeFieldTypeSerializer<Point> {

  @Override
  public Point deserializeSimple(DataObject data) {
    return Point.parse(data.getAsString());
  }

  @Override
  public DataObject serializeSimple(Point value) {
    return new DataObject(value.x() + ":" + value.y());
  }
}
```

- `FieldTypeSerializer#isContextFree()` tells whether a serializer is one: `true` for a
  `ContextFreeFieldTypeSerializer`, `false` by default. AnnotationConfig doesn't use it.
- `AdvancedEnumSerializer`, `UuidToStringSerializer`, `DurationSerializer`, `UriToStringSerializer`
  and the serializers that `SerializerRegistry#registerSimpleSerializer` registers are
  context-free. `AdvancedEnumSerializer`'s `deserializeSimple` and `serializeSimple` are the ones
  it had.

#### `MapUtils#unmodifiableDeepCopy`

`MapUtils.unmodifiableDeepCopy(map, values)` copies a map and every map and list in it, at any
depth, into ones that can't be modified, replacing every other value by what `values` returns for
it (which can throw to reject it). A key that is not a `String` is rejected. `ConfigSchema` uses it.

#### `SectionObjectList#stream`

`SectionObjectList` (YAML) has a `stream()` of its keys and values, in the order they were added,
and its `spliterator()` keeps that order and knows its size, so parallel streams keep it too. As
with its iterator, the entries can't change the list.

#### `LinesHelper#hasLineBreak`

`LinesHelper.hasLineBreak(text)` (in `core.utils`) tells whether `text` has a line break, as
`\R` finds one: the ones `LinesHelper#split` splits at.

### Fixes

- Arrays are read and written like lists:
  - An empty map in an array of non-scalar elements (`Object[]`, `Map<String, Object>[]`, ...)
    is written as an empty section. It was left out, so the array came back one element shorter.
  - A text, boolean, number or map element of such an array is written as it is, as in a list,
    not by a serializer registered for the array's element type.
  - A `null` element read for an array is `null`. It was passed to the serializer registered for
    the element type, which a list never did.

## Version 3.1.0

This version was developed as 3.0.4, which was never released. Because it contains breaking
changes, it is released as 3.1.0. Read [Breaking changes](#breaking-changes-1) before upgrading.

### Breaking changes

#### Custom data types need an empty constructor

The default serializer no longer uses `sun.misc.Unsafe` to create instances, so custom data types
need a declared empty constructor:

```java
class SerializedObject {

  private int foo;
  private String baz;

  public SerializedObject() {}

  public SerializedObject(int foo, String baz) {
    this.foo = foo;
    this.baz = baz;
  }

  public int getFoo() {
    return foo;
  }

  public String getBaz() {
    return baz;
  }
}

class Subject {

  public SectionObjectList<SerializedObject> list =
      SectionObjectList.newBuilderForType(SerializedObject.class)
          .defaultValue("foo", new SerializedObject(1, "lorem"))
          .defaultValue("bar", new SerializedObject(2, "ipsum"))
          .build();
}
```

`Subject` is the config class and `SerializedObject` the custom data type, which needs the empty
constructor. The constructor does not have to be public: a private or package-private one works
too.

Not every custom data type strictly needs one: when the type is not used inside a `List`, `Map` or
`SectionObjectList`, AnnotationConfig modifies the default instance of the field directly. An empty
constructor is still **recommended** as a failsafe.

Records are deserialized through their canonical constructor, so they are the only custom data
type that is fully supported without an empty constructor.

#### Static fields are no longer config options

Static fields used to be dumped and loaded like any other field, and loading one changed it for
every instance of the class. They are now skipped. To keep the old behaviour, enable the new
`FIND_STATIC_FIELDS` setting:

```java
ConfigResolver resolver = YamlConfig.getConfigResolver();
resolver.settings().put(ACDefaultSettings.FIND_STATIC_FIELDS, true);
```

The same goes for the fields of custom data types inside a config, so their constants are no longer
written. A data type with one field and a constant is written as that field's value, as one with
only the field is: `port: 25565` instead of `port: {value: 25565}`. Files with the old form still
load. A data type whose only field is static can't be written or read without the setting; it used
to set the static field.

#### New `@Min` and `@Max` defaults

Every member of `@Min` and `@Max` used to default to `-1`, and `-1` meant "not set". That made `-1`
impossible to use as a bound. The members now default to the value that can never reject
anything: the lowest value of their type for `@Min` (`Integer.MIN_VALUE`,
`Double.NEGATIVE_INFINITY`, ...) and the highest for `@Max`.

```java
@Min(minInt = -1) // now works; used to fail with "invalid @Min specified"
private int offset = 0;
```

A member that is explicitly set to `-1` now counts as set, so `@Min(minInt = 5, minDouble = -1)`
fails with "it should set only one annotation member".

#### `@Min` and `@Max` compare exact values

Bounds used to be compared after converting both sides with `intValue()`. That truncated decimals
and wrapped long values that do not fit in an `int`, so some invalid values passed:

```java
@Max(maxDouble = 1.5)
private double ratio = 1.0; // 1.9 used to pass, as both became 1

@Max(maxLong = 10)
private long limit = 5; // 3000000000 used to pass, as it wrapped to a negative int
```

Numbers are now compared by their exact value, `BigInteger` and `BigDecimal` included. A `float`
bound uses the decimal value it was written as, so `@Min(minFloat = 0.1f)` accepts `0.1`.
Configs with values that only passed because of the truncation now fail to load. `NaN` fails
both annotations; it used to pass any `@Min`.

#### Empty strings are values

An empty string in a config (`message=` in `.properties`, `message: ""` in YAML, `message = ''` in
TOML) used to be read as no value: the field became `null`, or kept its default with the
`USE_DEFAULT_VALUE` null read handler. It is now read as `""`, also inside lists, so an option can
be configured to be empty.

Empty values of other types, such as a number written as `count=`, are still read as no value.

#### Unknown enum values are reported

Loading an enum value that matches no constant now throws an `IllegalArgumentException` that names
the enum and lists its constants. It used to fail later with an unrelated error.

#### `AdvancedEnumSerializer` matches each word once

`AdvancedEnumSerializer` accepts the words of a constant in any order. A word of the input used to
match every word of the constant that equals it, so repeated words could stand in for missing ones:
`deny deny true` was read as `DENY_ALL_TRUE`. Every word of a constant is now matched once, so such
a value matches no constant and is read as `null`: the field becomes `null` with the default
`SET_NULL` null read handler, or keeps its default with `USE_DEFAULT_VALUE`.

Repeated separators are now ignored, so `accept  all  true` and `true__deny all`, which used to
match nothing, are read as `ACCEPT_ALL_TRUE` and `DENY_ALL_TRUE`.

#### `SET_NULL` applies to the fields of custom data types

The fields of a custom data type (a field whose type has its own fields, read by the default
serializer) kept their value when the file had them without a value, as if `USE_DEFAULT_VALUE` was
set. They now follow the null read handler as the options of a config do: with the default
`SET_NULL`, a field read as an empty value (`amount=`) becomes `null`. A field missing from the
file or read as `null` (`amount: null`) still keeps its value, as an option of a config does.

A primitive field (`int`, `boolean`, ...) read as `null` used to fail to load with `SET_NULL`, in a
config and in a custom data type. It now keeps its value; `Integer`, `Boolean` and other fields that
can hold `null` are set to `null`.

#### `.properties` reading

Empty trailing array elements are kept. See
[Breaking changes in `.properties`](#breaking-changes-in-properties).

#### Empty config files get the defaults

An existing config file without any options, such as a file created empty by hand, was left as
it was by `load` and `loadOrDump`: as nothing was read, no option counted as missing. Every option
now counts as missing, so with `GENERATE_NEW_OPTIONS` (on by default, off for TOML) the file is
written with the defaults. Loading an empty file, or an empty `Map` through `load(Object, Map)`,
also sets `@RawConfig` fields to an empty `DataObject`; both used to do nothing.

#### Numbers in maps keep their type

`DataObject#getAsMap()`, which also fills `Map<String, Object>` fields, returns numbers as they were
read. It used to turn every `BigDecimal` into a `double` and every `BigInteger` into an `int`.

Jackson's TOML parser reads every float as a `BigDecimal`, so a float in a TOML
`Map<String, Object>` field, or in a map read through `getAsMap()` in a custom serializer, is now a
`BigDecimal` instead of a `Double`. Code that casts such a value to `Double` fails with a
`ClassCastException`; read it as a `Number` instead (`((Number) map.get("ratio")).doubleValue()`).
In YAML, only a decimal that a `double` can't hold exactly is a `BigDecimal`, see
[SnakeYAML-backed YAML writer](#snakeyaml-backed-yaml-writer).

Integers beyond the `long` range in a YAML map, which SnakeYAML reads as `BigInteger`, used to throw
an `ArithmeticException` and are now read. Lists are written the same way: `BigDecimal`s
in lists used to be written as `double`s and are now written exactly, and `BigInteger`s beyond the
`int` range no longer throw. TOML, whose integers are 64-bit, writes larger integers as strings.

#### YAML output changed

The YAML module now writes through SnakeYAML (see
[SnakeYAML-backed YAML writer](#snakeyaml-backed-yaml-writer)). Files are still read the same way,
but newly dumped files look slightly different:

- Lists nested inside other values are indented under their key:

  ```yaml
  # 3.0.x
  items:
    - name: "a"
      tags:
      - "x"

  # 3.1.0
  items:
    - name: "a"
      tags:
        - "x"
  ```

- There is no extra blank line at the start and end of the file.
- `@Multiline` strings that use the default `'"'` marker are written as one double quoted line with
  `\n` escapes. Use `@Multiline('|')` or `@Multiline('>')` to get a block scalar.
- A `Yaml` instance passed through `YamlConfig.YAML_INSTANCE` is now used for writing as well as
  reading. It has to be created with `DumperOptions.setProcessComments(true)`, otherwise SnakeYAML
  drops all comments.

#### TOML dotted keys are tables

A dotted key (`@Key("server.ip")`) is now read and written as a nested table, as in YAML and JSON.
It used to be one quoted key:

```toml
# 3.0.x
'server.ip' = 'localhost'

# 3.1.0
[server]
ip = 'localhost'
```

Files written by 3.0.x still load: a key that is in the file as it is, quoted, is read first.
What changes is that a file holding the value as a table or an unquoted TOML dotted key
(`server.ip = 'localhost'`), which used to be ignored, so the field kept its default, now sets the
field. A dotted key and a config object with the same first part (`server`) share one table.

### New features

#### Support for records

AnnotationConfig now serializes and deserializes records:

```java
public class MyConfig {

  private MyRecord record = new MyRecord("foo", "bar", 3);

  record MyRecord(@Key("my-super-cool-key") String key, String value, int foo) {}
}
```

- A record is created with its canonical constructor. Its components are its fields that are not
  static, and they are passed in the order the record declares them; the names of the
  constructor's parameters are not used, so records also work when a tool such as an obfuscator
  strips them.
- Components are read with the serializer registered for their generic type, e.g.
  `SectionObjectList<Item>`, as other fields are.
- A component that is missing from the file is `null` with the default `SET_NULL` null read
  handler. With `USE_DEFAULT_VALUE` it keeps its value from the record the field held, also for a
  field the config's class inherits. A primitive component, which can't be `null`, does that with
  either handler, and is `0` / `false` when there is no record to take the value from.
- `@Min`, `@Max` and the validators of custom annotations apply to components as they do to
  fields: `record Bounds(@Min(minInt = 0) int min, int max) {}` fails to load a negative `min`. A
  custom validator that fails silently makes the component take its value from the record the
  field held, as a missing component does.
- `@Ignore` and `@RawConfig` are not supported on record components. AnnotationConfig logs a
  warning through `System.Logger` (logger `com.mrivanplays.annotationconfig.serialization`) the
  first time it finds them on a record.

#### `@Min`, `@Max` and custom annotations in custom data types

`@Min`, `@Max` and the validators of custom annotations apply to the fields of custom data types,
also of a type with a single field, which is written as that field's value, as they do to the
fields of a config and of its `@ConfigObject` sections:

```java
class Limits {

  @Max(maxInt = 100)
  int players = 20;

  public Limits() {}
}
```

A value out of bounds fails to load. A custom validator that fails silently keeps the value the
field had. For record components, see [Support for records](#support-for-records).

#### `@Min` and `@Max` on the elements of lists, maps and arrays

`@Min` and `@Max` can be put on the element types of a field's type, to bound every element:

```java
private List<@Max(maxInt = 65535) Integer> ports = List.of(25565);
private Map<String, @Min(minInt = 3) String> names = Map.of("admin", "Ivan");
private List<List<@Max(maxInt = 10) Integer>> grid = List.of(List.of(1));
private @Max(maxInt = 10) int[] weights = {1, 2};
```

- Lists and other collections, the values and keys of maps, nested types, the bound of a wildcard
  (`List<? extends @Max(...) Number>`) and record components are checked, in every format.
- On an array field, the annotation bounds the elements: Java puts `@Max(...) int[]` on the
  field and on the element type `int`. It failed with "annotation placed on invalid field type".
- On a `List` or `Map` field itself, the annotation still fails with that error, which now
  points to the element type.
- An error names the element: `ports[1]`, `grid[1][0]`, `names.admin`, or the key of a map.

#### Booleans accept `yes`, `no`, `on` and `off`

A `boolean` option, and `DataObject#getAsBoolean()`, now read `yes` and `on` as `true` in every
format, in any case, as YAML 1.1 already did; `no`, `off` and any other value are `false`, as
before. In `.properties`, TOML and JSON, `enabled=yes` used to turn the option off.

```properties
# 3.0.x: false, 3.1.0: true
enabled=yes
```

#### Polymorphic values with `@Polymorphic`

`@Polymorphic` lets the config choose the implementation of an interface, abstract class or sealed
type. The section names it under a discriminator key, `type` by default:

```java
class MyConfig {

  @Polymorphic({
    @Polymorphic.Subtype(name = "sqlite", type = SqliteStorage.class),
    @Polymorphic.Subtype(name = "mysql", type = MysqlStorage.class)
  })
  private Storage storage = new SqliteStorage();
}
```

```yaml
storage:
  type: "mysql"
  host: "localhost"
  port: 3306
```

- On a field, it applies to the field's value; a config field or a field of a `@ConfigObject`
  section becomes a section, without `@ConfigObject`. On a `List` or array field, it applies to
  the elements.
- On the declaration of a type, it applies to every value of that type: config fields, sections,
  lists, arrays, the fields of custom data types and record components.
- On a `sealed` type, the subtypes can be left out: the permitted subclasses are used, named by
  `@Polymorphic.Name` or by their simple class name. Use `@Polymorphic.Name` where classes can be
  renamed or obfuscated, as the simple name changes with them:

  ```java
  @Polymorphic(discriminator = "kind")
  sealed interface Shape permits Circle, Square {}

  record Circle(double radius) implements Shape {} // named "Circle"

  @Polymorphic.Name("box")
  record Square(int side) implements Shape {}

  class MyConfig {

    private List<Shape> shapes = List.of(new Circle(1.5), new Square(2));
  }
  ```

  ```yaml
  shapes:
    - kind: "Circle"
      radius: 1.5
    - kind: "box"
      side: 2
  ```
- The implementations are classes with an empty constructor, or records. A value of the
  implementation the field already holds is filled in place, as a `@ConfigObject` section is;
  otherwise a new one is created.
- A section without the discriminator keeps the implementation of the field's value and counts as
  a missing option, so `GENERATE_NEW_OPTIONS` writes it. Without such a value, for example in a
  list, it is an error, as are unknown names and classes that are not listed (also subclasses of
  listed ones). Errors name the field and the names that are allowed.
- The annotation is checked the first time it is used: implementations must be concrete subtypes
  with unique names, the discriminator must not be blank or hold a dot, and no implementation may
  have a field with the discriminator's key.
- Not supported: the values of maps, which are read and written as they are for every custom data
  type, and `.properties` files, which have no sections.

#### Config versions and migrations with `@ConfigVersion`

A config class can have a version, and strategies that migrate older files to it when they are
loaded:

```java
@ConfigVersion(2)
public class MyConfig {

  @Key("server-port")
  private int port = 8080;
}

// version 2 renamed "port" to "server-port"
MigrationStrategies.INSTANCE.registerStrategyFor(
    MyConfig.class,
    MigrationVersionRange.of(1, 2),
    (values, keyResolver) -> {
      values.renameKey("port", "server-port");
      return values;
    });
```

- The version is written as the first option of the file, under the key `config-version` (set
  another with `@ConfigVersion(value = 2, key = "version")`; it can't hold a dot).
- The version can have comments, written above it like the comments of an option:
  `@ConfigVersion(value = 2, comments = {"Don't change this", "Used to migrate the file"})`. As
  with `@Comment`, a line break starts a new comment line and registered comment placeholders are
  applied. Formats without comments (JSON) write the version without them.
- A file without the version is version 1, so files written before the class had a version are
  migrated from version 1. A file of the current version that lacks it counts as missing an option,
  and gets it written with `GENERATE_NEW_OPTIONS`. An empty file is not migrated.
- A strategy gets the values of the file, without the version, as a mutable `DataObject`, and the
  `KeyResolver` the config is read with (the `KEY_RESOLVER` setting of the load, so the format's
  unless one is passed), and returns the values of the version it migrates to. Keys are as the
  format read them: sections are nested in YAML, JSON and TOML, while `.properties` keeps dotted
  keys flat. Values are of the types the format's parser reads, so the `DataObject` getters
  (`getAsInt()`, ...) are the way to read them. Keys a strategy leaves behind are dropped when the
  file is rewritten.
- `DataObject#renameKey(from, to)` moves the value of an option to a new key and returns whether
  there was one. If the new key has a value already, that value is kept and the old key is dropped.
  Neither key may be empty: an empty one fails with an `IllegalArgumentException`.
  It works on the keys of that data object only, so a dotted key is renamed in `.properties` but has
  to be found in its section in YAML, JSON and TOML.
- `DataObject#renameDottedKey(from, to, keyResolver)` moves a value the way a format's key resolver
  reads and writes keys, so it can move an option between sections in any format:
  `values.renameDottedKey("server.port", "network.port", keyResolver)`, with the key resolver the
  strategy gets, makes one strategy work for every format (`KeyResolver.DEFAULT` keeps dotted keys
  flat in `.properties`, `DottedResolver` nests them in YAML and JSON). It keeps a value under the new key as `renameKey` does,
  removes sections the move leaves empty, and fails without changes if the new key can't be
  written, e.g. because a part of it is a value. TOML reads a dotted key as one quoted key first, as
  3.0.x wrote it, so such keys are moved too and written back as tables.
- Strategies are registered in `MigrationStrategies` for the class that carries `@ConfigVersion`
  (subclasses inherit it), one per version they migrate from. A step may skip versions
  (`MigrationVersionRange.of(1, 3)`); the chain follows the steps from the file's version.
- A file loaded from a path that is migrated is copied to `<name>.v<version>.bak` next to it
  (`<name>.v<version>.bak.2`, ... if that exists), then rewritten in the current version, also in
  TOML, which keeps `GENERATE_NEW_OPTIONS` off. The copy doesn't end with the config's extension,
  so `resolveMultiple` doesn't read it. Loading from a reader or a map migrates the values without
  writing anything.
- If no strategy is registered for the class at all, an older file is read as it is: it is not
  migrated, copied or rewritten, and a warning is logged on every load through the JDK's
  `System.Logger`, named `com.mrivanplays.annotationconfig.migration` (by default it goes to
  `java.util.logging`). Register the strategies before the first load: a dump, or a load that
  writes missing options with `GENERATE_NEW_OPTIONS`, replaces such a file in the current version
  without migrating it or making a backup, so its values that a migration would have moved are
  lost, and later loads count the file as current.
- Loading fails, without changing the file or any field, if the file is of a newer version than the
  class, its version is not a whole number, strategies are registered but a step on the way has
  none, or a strategy fails.
- Only the config's class is versioned: `@ConfigVersion` has no effect on `@ConfigObject` sections.

#### `FIND_STATIC_FIELDS` setting

`ACDefaultSettings.FIND_STATIC_FIELDS` (default `false`) controls whether static fields are config
options. See [Static fields are no longer config options](#static-fields-are-no-longer-config-options).

### JSON module

The new `json` module adds a `JsonConfig` implementation backed by Google's Gson library. Its JSON
resolver writes no comments, as JSON has none; the [JSON5 resolver](#json5-support) does.

- Config objects, records, maps and other objects are written as JSON objects, arrays and lists as
  JSON arrays.
- Dotted keys (`@Key("server.ip")`) are written and read as nested objects, as in YAML.
- Numbers are read exactly, also beyond the precision of a `double`. Values of fields typed `Object`
  (e.g. inside a `Map<String, Object>` or `DataObject`) are read as `BigDecimal`.
- Strings are written as they are, without HTML escaping (`=` is not written as `\u003d`).
- `@Multiline` strings are written as normal strings, since JSON has no multiline syntax.
- Files end with a line break, as the files of the other formats do. JSON5 files do too.
- A `Gson` instance can be passed through `JsonConfig.GSON_INSTANCE`. It is used for reading and
  writing, and should use `ToNumberPolicy.BIG_DECIMAL` to read numbers exactly.

#### JSON5 support

The `json` module also supports [JSON5](https://spec.json5.org) (spec 1.0.0), a superset of JSON
that adds comments, unquoted keys, single-quoted strings and more.
`JsonConfig.getJson5ConfigResolver()` returns a resolver for `.json5` files. It writes with the new
`Json5ValueWriter` and reads with Gson in lenient mode, like the JSON resolver, so existing `.json`
files load with it too. `JsonConfig.GSON_INSTANCE` is used for reading.

Writing uses only the JSON5 features that Gson reads back:

- The comments of options, also of options inside config objects, are written as `//` lines above
  their keys, and class comments at the top of the file. Comments of keys inside arrays are not
  written.
- Keys that are identifiers are written without quotes (`port: 25565`), other keys in double quotes
  (`"world-name": "w"`).
- Strings are written in double quotes. `@Multiline` strings are written on one line with `\n`
  escapes: JSON5's line continuations (a backslash before a line break) drop the line break, but
  Gson keeps it, so they would not read back the same.
- Infinity and NaN are written as `Infinity`, `-Infinity` and `NaN`.
- The layout is that of pretty-printed JSON, without trailing commas.

Reading hand-written JSON5 is limited to what Gson's lenient mode understands. `//` and `/* */`
comments, unquoted keys, single-quoted strings, `Infinity` and `NaN` are read. Gson does not read
these JSON5 features as the spec defines them:

- A trailing comma in an object fails to load; in an array it adds a `null` element.
- Hexadecimal numbers (`0x1F`), numbers with a leading `+` or a leading or trailing decimal point
  (`.5`, `5.`) are read as strings. Number fields parse all of them except hexadecimal ones; fields
  typed `Object` get the string. The same holds for `Infinity` and `NaN`.
- The `\x41`, `\v` and `\0` escapes fail to load.
- A line continuation in a string keeps the line break in the value.

### SnakeYAML-backed YAML writer

YAML used to be written by a home-grown writer, `YamlValueWriter`. The new `YamlHandler` reads and
writes YAML through SnakeYAML instead: values are turned into a SnakeYAML node tree with the
comments attached to their keys, so SnakeYAML takes care of indentation, quoting and escaping.
`YamlValueWriter` is deprecated.

- Strings are double quoted and long strings are not wrapped.
- `@Multiline` maps its marker to a SnakeYAML scalar style: `'|'` writes a literal block, `'>'` a
  folded block and `'"'` (the default, kept for compatibility) a double quoted string:

  ```java
  @Multiline('|')
  public String motd = """
      Look at ma!
      I am a multiline string!
      """;
  ```

  ```yaml
  motd: |
    Look at ma!
    I am a multiline string!
  ```

- Comments of keys inside list elements are not written.
- Decimals are read exactly. SnakeYAML reads every decimal as a `double`, so a `BigDecimal` such
  as `0.12345678901234567890` was written exactly but read back as `0.12345678901234568`. A decimal
  that a `double` can't hold exactly is now read as a `BigDecimal`, also in a
  `Map<String, Object>`; other decimals are still `Double`s. A `Yaml` instance passed through
  `YamlConfig.YAML_INSTANCE` reads decimals as SnakeYAML does.

### TOML writer

TOML used to be written by passing each top-level option to Jackson's TOML generator, which wrote
some values that are not valid TOML. `TomlValueWriter` now writes TOML 1.0 itself; Jackson is only
used for reading. Options are still separated by an empty line and objects inside arrays are still
written as inline tables.

- Config objects, maps and other objects are written as tables instead of dotted keys:

  ```toml
  # Server comment
  [server]
  ip = 'localhost'
  port = 25565

  [server.limits]
  players = 20
  ```

  As every key after a table header belongs to that table, the tables are written after the
  other options, so options declared after a config object now come before it. A table that only
  holds other tables and has no comment gets no header of its own (`[a.b]` defines `a`). Empty
  objects are still written as `{}`. Files written with dotted keys load as before. Dotted `@Key`s
  are tables too, see [TOML dotted keys are tables](#toml-dotted-keys-are-tables).
- Infinity and NaN are written as `inf`, `-inf` and `nan` instead of `Infinity` and `NaN`, which
  made the file unreadable.
- Comments of config objects are written above their table header, and comments of options
  inside them above the option; they used to be dropped. Comments are looked up by the exact key,
  so an option no longer gets the comments of another option whose name starts the same (`port`
  and `portal`), and every line of a comment that contains line breaks starts with `#`.
- `@Multiline` strings are written as multi-line basic strings (`"""`).
- `OffsetDateTime`, `LocalDateTime`, `LocalDate` and `LocalTime` are written as TOML date-times
  instead of strings, with seconds always present as TOML requires. Files with dates written as
  strings still load. Other formats still write these types as strings.
- Integers outside of 64 bits, which TOML does not allow, are written as strings.
- Jackson is updated to 2.23.0, whose TOML parser reads integers with 19 digits correctly; 2.22
  dropped their first 9 digits (`9223372036854775807` was read as `6854775807`).
- A `null` value fails with an error that names its key, as TOML has no null. The file is built
  before it is written, so a value that can't be written fails before anything is written.
- Files no longer end with an empty line.
- `TomlValueWriter(TomlMapper)` is deprecated in favour of `TomlValueWriter()`, as the mapper is
  not used for writing.

### `.properties`

`.properties` files are now written by a dedicated writer whose output `java.util.Properties`
reads back exactly.

#### Breaking changes in `.properties`

- Empty trailing elements of an array are kept: `a,b,` is read as three elements, the last one
  empty, where 3.0.x read two. An empty element fails to load in a primitive number array
  (`int[]`, ...) and is `null` in an `Integer[]` and the like.

#### Other changes in `.properties`

Files written by 3.0.x load as before. Newly written files differ where 3.0.x wrote something
that did not read back as it was:

- Keys and values are escaped: backslashes, line breaks, tabs, leading spaces, control characters,
  and in keys also spaces and `=`, `:`, `#` and `!`. Non-ASCII characters are written as `\uXXXX`.
  3.0.x wrote them as they were, so for example a backslash was lost when reading.
- Comments that contain line breaks get a `#` on every line.
- `@Multiline` strings are written over several lines using `\` continuation lines.
- `null` values are written as an empty value, instead of failing with a `NullPointerException`.
- Arrays are written as comma separated values, and elements keep their `[` and `]`, which 3.0.x
  removed. Nested arrays, maps and lists are rejected with an error that names the key.
- Lines end with `\n` on every OS, see [Config resolver fixes](#config-resolver-fixes).

As in 3.0.x, every value that holds a comma is read as an array, as the reader can't tell an array
from text: a string option with a comma in it (`motd=Hello, world`), and an element of a `String`
array that holds a comma, do not read back as they were written.

### Default serializer fixes

- `List<Long>`, `List<Short>` and similar lists hold the declared element type. Numbers used to be
  added as the type the format read (e.g. `Integer`), which caused a `ClassCastException` later.
- Lists of lists, wildcard lists (`List<? extends Number>`) and lists of generic types no longer
  fail with a `ClassCastException`. The elements of nested lists get their declared type too: a
  `List<List<Integer>>` read from JSON held `BigDecimal`s.
- The values of a map field with a declared value type, such as `Map<String, Long>` or
  `Map<String, List<Integer>>`, are converted to that type, as list elements are. They were kept as
  the format read them: `BigDecimal`s from JSON, and floats from TOML, where 3.0.x turned them into
  `Double`. A value that can't be converted, such as text in a `Map<String, Integer>`, is still kept
  as it was read, so that no config that loaded before fails now. Maps of other objects are read as
  before.
- `null` elements in lists are kept, when writing and reading, instead of throwing a
  `NullPointerException`. `null` elements
  of arrays of custom data types are kept too; they were left out, so the array was read back
  shorter. TOML, which has no null, rejects them with an error, as it does in lists.
- Arrays of custom data types are created with their declared component type (e.g. `Item[]`
  instead of `Object[]`), also for nested classes.
- Reading an empty list into an array field creates an empty array of the field's type.
- `BigInteger` and `BigDecimal` are read exactly. They used to be parsed through `long` and
  `double`, which lost precision and failed past 2^63.
- `BigDecimal` and `BigInteger` values in maps and lists are kept exact, see
  [Numbers in maps keep their type](#numbers-in-maps-keep-their-type).
- Whole numbers that arrive with an exponent are read as their value. A double such as
  `2000000000.0` has the text form `2.0E9`, which used to be read as `2`.
- `char` fields accept one character strings, which is how text formats store them.
- Enums are written with `Enum#name()`. Constants with a body used to fall back to `toString()`.
  Enum values are read case-insensitively. The error for an unknown value lists the constants as
  they are written, not by `toString()`.
- `@Min`, `@Max` and the validators of custom annotations are applied to the fields of custom data
  types. The default serializer applied neither; only the fields of a config and its
  `@ConfigObject` sections were validated. See
  [the new feature](#min-max-and-custom-annotations-in-custom-data-types).
- Primitive values that already have the right type are no longer converted through a `String`,
  and type checks are cached per class.
- A field that the config's class inherits (see `FIND_PARENT_FIELDS`) is found when its current
  value is looked up, so the object in it is reused instead of replaced by a new one. This only
  happened for fields of the class itself.
- Synthetic fields, such as the outer instance of an inner class, are not written or read.

### Config resolver fixes

- Fields that the compiler adds (synthetic fields) are no longer options of a config class or a
  `@ConfigObject` section either. A section that is a non-static inner class using its outer
  instance had that instance written as a `this$0` section holding a copy of the config, and with
  `FIND_STATIC_FIELDS` a class with an `assert` statement had a `$assertionsDisabled` option.
- With `FIND_PARENT_FIELDS`, a `@ConfigObject` section whose class extends a commented class
  repeated its own comment instead of writing the parent's comment.
- `FIND_PARENT_FIELDS` no longer throws a `NullPointerException` for local and anonymous classes.
- Dumping a `@ConfigObject` field that is `null` throws an `IllegalArgumentException` that names
  the field, instead of a `NullPointerException`.
- With the `SET_NULL` null read handler, a value that is read as `null` on a field with `@Min` or
  `@Max` no longer fails with "annotation placed on invalid field type".
- Dumping over an existing file no longer deletes it first: the config is written to a temporary
  file next to it, which then replaces it, so a failed dump leaves the old file as it was instead
  of a missing or half written one. A new file is written in place.
- Dumping to a file in a directory that doesn't exist creates the directory; it failed with a
  `NoSuchFileException`.
- Dumping through a `Path` keeps the file's permissions and a symbolic link stays a link to the
  file it points to. As the file was deleted and created again, its permissions became those of
  a new file and a link was replaced by a regular file. The `File` overloads, which wrote over the
  file, already did both.
- Errors about duplicate keys and invalid `@Min` / `@Max` values name the key.
- A config class with annotations but no `@Comment` no longer starts the file with a blank line.
- Configs are written with `\n` line endings on every OS. On Windows, files mixed CRLF and LF: the
  class comment was written with the OS line separator, as were `.properties` and TOML files, while
  YAML used `\n`. `.properties` and TOML files written on Windows now end their lines with
  `\n` instead of `\r\n`; both are read either way.
- `resolveMultiple` creates a missing directory and dumps the defaults into it, instead of
  throwing an `IllegalArgumentException`. It also dumps the defaults when the directory only holds
  files that are not configs, and returns the configs sorted by file name.
- Dotted keys that share more than three parts are all written. Of `@Key("a.b.c.d.x")` and
  `@Key("a.b.c.d.y")` only the last was written, without an error: `MapUtils#populateFirst`, which
  merges the values of dotted keys, only merged maps two levels deep. It now merges at any depth
  and keeps the first map's value when the two maps hold different values under a key.
- `getConfigResolver()` of `PropertyConfig`, `YamlConfig` and `TomlConfig` returns one instance
  even when it is first called from several threads at once. They created the resolver on first
  use without synchronization, so concurrent first calls could each get their own instance.
- The `File` overloads of `dump`, `load` and `loadOrDump` behave as the `Path` ones. Dumping to and
  loading from a directory throw an `IllegalArgumentException`; loading from one used to do
  nothing.
- `resolveMultiple` finds config files whatever the case of their extension (`CONFIG.YML`). A file
  extension given to `ConfigResolver.Builder` without its dot matches only after a dot, so `yml`
  no longer matches `notyml`.
- With `FIND_PARENT_FIELDS`, a field of a parent class that a field of the same name hides is not
  an option. Both were, and dumping failed with a duplicate key.
- The `InputStream` and `OutputStream` overloads of `load` and `dump` read and write UTF-8, as the
  `File` and `Path` overloads do. They used the default charset of the JVM.
- The Javadoc of the `Reader`, `Writer`, `InputStream`, `OutputStream` and `WritableObject`
  overloads of `load` and `dump` says that they close what they are given, as they always did.
- `ConfigResolver.Builder#copy()` and the copy constructor copy the settings and file extensions.
  The copy shared them, so setting a value on the copy changed the original builder too.
- When a custom annotation's `writeValue` returns a value of another type, the
  `SerializationContext` passed to its serializer describes that value instead of the field.

### Changes in `AnnotationAccessor`

`AnnotationAccessor` is now a `sealed interface` and can also access the annotations of a
`Class<?>`. `hasAnnotation(Class<? extends Annotation>)` and `hasAnnotation(AnnotationType)` were
added.

### Changes in `CommentPlaceholderRegistry`

Placeholders are now registered through the new `CommentPlaceholder` interface, and some helper
methods were added:

```java
CommentPlaceholderRegistry.INSTANCE.registerPlaceholder(
    CommentPlaceholder.simple("%foo%", "epic replacement"));
```

- Placeholders are applied in the order they were registered. They used to be applied in hash
  order, so the result of placeholders that produce other placeholders was unpredictable.
- Registering a placeholder for text that already has one replaces the registered placeholder,
  which keeps its position. Both used to be kept, and either replacement could win.
- `applyPlaceholders(List)` always returns a new mutable list. With nothing to replace it used to
  return the list it was given.

### Registry fixes

- `SerializerRegistry`, `CustomAnnotationRegistry` and `CommentPlaceholderRegistry` are safe to use
  from several threads. Registering checked for an existing entry and added the new one in two
  steps, so two threads registering the same type could both succeed.
- `registerSimpleValueSerializer` and `registerSimpleValueDeserializer` replace the entry in one
  step, so there is no moment in which the type has no serializer. Their Javadoc now says that
  they replace a registered serializer, while `registerSerializer` throws.
- The default serializer that `registerSimpleValueSerializer` and
  `registerSimpleValueDeserializer` fall back to gets the context of the value, with its settings,
  generic type and default value. It used to get a new context without them, and failed with a
  `NullPointerException` for values without an annotated config.
- `SimpleValueSerializer` accepts a `null` annotated config.
- Unregistering an annotation without a validator fails with "... is not registered" instead of
  "... already not registered".

### Changes in `AnnotationUtils`

`AnnotationUtils` now exposes the formerly internal way of handling comments.
`AnnotationUtils#getComments(Field)` is deprecated, as it did not apply placeholders.

### Misc changes

- What AnnotationConfig reads from a class (its fields, keys, annotations and comments) is read
  once per class instead of on every dump and load. Comment placeholders are still applied on
  every dump.
- `ValueWriter#writesComments()` (default `true`) tells AnnotationConfig whether a writer uses
  comments. When it returns `false`, comments are not collected and the writer gets none.
- `MapUtils` has new helpers: `copyWithStringKeys` and `deepCopyWithStringKeys` copy a map with
  its keys as text, `withStringKeys` does so only when a key is not a string, and `parentPaths`
  returns the dotted paths of the parents of a map's keys. `MapUtils#getLastCommonMap` is
  deprecated, as AnnotationConfig doesn't use it anymore.
- `LinesHelper#split` (in `core.utils`) splits text, such as a comment, into its lines at every
  line break, for a `ValueWriter` that writes a comment marker in front of every line. The YAML,
  JSON5 and TOML writers use it.
- An immutable `DataObject` created from a map reads the map when it is accessed instead of
  wrapping all of it up front, so the map should not be changed afterwards. Loading wrapped every
  value of the file this way, once for each level of nesting.
- `DataObject#getAs` now properly checks the type value before casting. Previously,
  `getAs(Integer.class)` on a `Number` would work, but `getAs(Number.class)` on an `Integer`
  would throw. `DataObject#getList` had the same check backwards and skipped every element that
  was a subclass of the requested type; it now also skips `null` elements instead of throwing.
- `DataObject#getAsChar` reads a one character string, which is how text formats store
  characters. It used to throw a `ClassCastException` for anything but a `Character`.
- `DataObject#getAsBigDecimal` and `getAsBigInteger` parse the value's text exactly. They went
  through `double` and `long`, which lost precision and overflowed.
- The number getters of `DataObject` (`getAsInt`, `getAsLong`, `getAsShort`, `getAsByte`,
  `getAsDouble`, `getAsFloat`, `getAsBigInteger`) read a value as a field of their type does. A
  whole number that a format read as a decimal, such as a `1.0` read by YAML, failed with a
  `NumberFormatException` in `getAsInt` while an `int` field read it; a decimal is now cut at its
  decimal point for the whole-number getters, as for fields. A value that is no number still
  throws a `NumberFormatException`.
- `DataObject#getAsMap` returns a new mutable map for a data object that holds a single value, as
  it does otherwise. It returned an immutable empty map.
- `new DataObject()` is an empty map: `isEmpty()` is `true` and `isSingleValue()` is `false`. It
  held no map until a value was put into it, so it was a single value (`null`) and not empty. A
  custom serializer that returns it for a value with nothing to write now leaves the option out,
  as for any empty data object, instead of writing a `null` (which TOML rejected).
- `DataObjectBuilder#copy()` and its copy constructor copy the data object. The copy shared it, so
  adding to the copy changed the original.
- `Setting` has a `hashCode` that agrees with `equals`, and two settings are equal when their keys
  and types are. A setting created without a key was not equal to an identical one.
- `SectionObjectList#iterator()` entries can't be changed with `setValue`, and every
  `SectionObjectListBuilder#build()` returns a list with its own values.
  `SectionObjectListBuilder#defaultValue` rejects `null`.
- `SectionObjectList` has `equals` and `hashCode`: two lists are equal when they hold the same
  objects type and the same entries, in any order, as maps are. They were only equal to
  themselves. `toString` shows the type and the entries.

- `AnnotationAccessor#hasAnnotation` and `getAnnotation` both look at the declared annotations
  only. For a class, `hasAnnotation` also found inherited annotations that `getAnnotation` did not
  return.
- `ReflectionUtils` is no longer used internally. It is deprecated for removal and will be removed
  in a future release.
- There are many smaller quality-of-code changes.

## Version 3.0.3

No significant changes, apart from that the library is now released on Maven Central.

## Version 3.0.1

This version features:

- Updated dependencies
- Added `CommentPlaceholderRegistry`

### `CommentPlaceholderRegistry`

With this, you can register placeholders to be replaced in comments by AnnotationConfig whenever it
creates a new config file.

Usage:

```java
CommentPlaceholderRegistry.INSTANCE.registerPlaceholder("%foo%", "epic replacement");
```

## Version 3.0.0

This version is all focused on serialization.

### Introducing `SimpleValueSerializer`

This is a utility class to help you with serializing objects you do not need a custom serializer for
in your own custom serializer of some kind. See the docs for more.

### FieldTypeSerializer now is not exactly `Field`

Instead of passing a `Field`, AnnotationConfig now passes a `SerializationContext`, because
AnnotationConfig can not always get a `Field` instance. We don't want to lie with another `Field`,
instead, we are now focused on accurate data - what is it exactly (de)serializing.
The other thing new we have - the `AnnotationAccessor` - this is a way of accessing a (perhaps)
`Field`'s annotations in a more controllable manner.

#### Better experience with FieldTypeSerializer?

Introducing the `FieldTypeSerializer#functional(TriFunction, TriFunction)` with which it shall be
easier to create `FieldTypeSerializer`s. Quick example:

```java
// Before
SerializerRegistry.INSTANCE.registerSerializer(
    Foo.class,
    new FieldTypeSerializer<Foo>() {

      @Override
      public Foo deserialize(
          DataObject data, SerializationContext<Foo> context, AnnotationAccessor annotations) {
        // deserialization logic
      }

      @Override
      public DataObject serialize(
          Foo value, SerializationContext<Foo> context, AnnotationAccessor annotations) {
        // serialization logic
      }
    });

// After
SerializerRegistry.INSTANCE.registerSerializer(
    Foo.class,
    FieldTypeSerializer.<Foo>functional(
        (data, context, annotations) -> {
          // deserialization logic
        },
        (value, context, annotations) -> {
          // serialization logic
        }));
```

### Beefed up default serializer

- The default serializer now recognizes `BigInteger` and `BigDecimal` as "primitives" and
  (de)serializes them.
- Fixed a few type mistakes on list (de)serialization, which caused everything to go to the
  default serializer rather than a proper serializer, if such is registered.
- The default serializer now recognizes `@Key` and `@Ignore` annotations whenever (de)serializing
  an object.

### `CustomOptions` and `LoadSettings` replaced

These two were confusing, so now they have been replaced with a unified `Settings` object which
works together with the `Setting` interface. They can be used just as the objects they replaced, but
with much better design.

#### Going smarter

##### Arrays

The default serializer now properly (de)serializes array types.
Examples:

```java
class MyConfig {

  private MyObj[] myObjArr = new MyObj[] {new MyObj("foo"), new MyObj("bar")};

  static class MyObj {

    String foo;

    MyObj(String foo) {
      this.foo = foo;
    }

    // serializer is not necessary
    static class Serializer implements FieldTypeSerializer<MyObj> {

      @Override
      public MyObj deserialize(
          DataObject data, SerializationContext<MyObj> context, AnnotationAccessor annotations) {
        return new MyObj(data.getAsString());
      }

      @Override
      public DataObject serialize(
          MyObj value, SerializationContext<MyObj> context, AnnotationAccessor annotations) {
        return new DataObject(value.foo);
      }
    }
  }
}

class Main {

  public static void main(String[] args) {
    MyConfig myConfig = new MyConfig();
    SerializerRegistry serializers = SerializerRegistry.INSTANCE;
    serializers.registerSerializer(MyConfig.MyObj.class, new MyConfig.MyObj.Serializer());
    YamlConfig.getConfigResolver().dump(myConfig, new File("config.yml"));
  }
}
```

The code above will output the following:

```yaml
myObjArr: [ "foo", "bar" ]
```

##### Single field class logic

The default serializer now (de)serializes classes with only 1 field better. An example of usage for
such class is a list where you may want some more redundancy.

Examples (YAML):

```yaml
# Version 2.1.x:
foo:
  - bar: "zzz"

# Version 3.0.0:
foo:
  - "zzz"
```

### Misc changes

- Removed deprecated methods
- Removed `SerializerRegistry#registerSerializer(Class, BiFunction, BiFunction)`. Replaced by
  `SerializerRegistry#registerSimpleSerializer(Class, Function, Function)`
- Quality-of-life code changes
- Added a class called `ReflectionUtils`
- Optimisations to `MapUtils`
- Better preserve dump order
- Added `SerializerRegistry#registerSimpleValueSerializer(Class, Function)` and
  `SerializerRegistry#registerSimpleValueDeserializer(Class, Function)`
- Deprecation of `DateSerializer` in the toml module.
- Since not everything can be listed in the changelog, there have been many miscellaneous changes
  improving performance and API design. The full changes can be seen in the release commit(s).

## Version 2.1.0

### Comments inside sections

Now you are able to do comments inside sections. This required breaking the `ValueWriter`, but
it's for good.

## Version 2.0.1

### Key resolver

You are able to resolve keys. There's a default resolver and implementation for dotted keys which
you can use.

### Misc changes

- Simplified missing options generation

## Version 2.0.0

### Rewritten custom annotations

The previous implementation we had about custom annotations was messy and nobody could ever
understand what is this/that for and why the hell does it need this/that.

The new implementation is pretty straightforward: custom annotations as of right now can only be
used for validation of a given annotated field's deserialized value.

#### Example usage

```java
// an annotation you have
public @interface MyAnnotation {}

// a class which implements AnnotationValidator
public class MyAnnotationValidator implements AnnotationValidator<MyAnnotation> {

  @Override
  public ValidationResponse validate(
      MyAnnotation annotation, Object value, CustomOptions options, Field field) {
    // value validation logic
  }
}

// then register the validator in the registry
CustomAnnotationRegistry.INSTANCE.register(MyAnnotation.class, new MyAnnotationValidator());
```

### Change FieldTypeResolver and `@TypeResolver` logic

The previous system was hard to understand because the FieldTypeResolver had some unnecessary stuff.
This new system is much better, trust me!

- The `@TypeResolver` annotation was removed and replaced by a `SerializerRegistry`.
- The `FieldTypeResolver` was renamed to `FieldTypeSerializer`, generalized and with methods
  changed to `serialize` and `deserialize`.

This means faster to type resolvers and much more control over what the library dumps in a config
file and what it resolves to.

Another cool thing is that the default serializer handles enums, maps and lists, and you won't need
to create specific serializers for them.

#### Example usage

```java
// an object you have
public class Location {

  private String world;
  private int x, y, z;

  public Location(String world, int x, int y, int z) {
    this.world = world;
    this.x = x;
    this.y = y;
    this.z = z;
  }

  // getters
}

// this is in your base config
// of course the annotations aren't mandatory
public class MyConfig {

  @Comment("Location of player")
  @Key("player-location")
  private Location location = new Location("world", 20, 2, 1);
}

// the serializer
public class LocationSerializer implements FieldTypeSerializer<Location> {

  @Override
  public Location deserialize(DataObject data, Field field) {
    return new Location(
        data.get("world").getAsString(),
        data.get("x").getAsInt(),
        data.get("y").getAsInt(),
        data.get("z").getAsInt());
  }

  @Override
  public DataObject serialize(Location value, Field field) {
    DataObject object = new DataObject();
    object.put("world", value.getWorld());
    object.put("x", value.getX());
    object.put("y", value.getY());
    object.put("z", value.getZ());
    return object;
  }
}

// this should be run before you load the config
SerializerRegistry.INSTANCE.registerSerializer(Location.class, new LocationSerializer());
```

Or, you can let the default config serializer handle serialization and deserialization. The default
implementation is pretty good and there's no additional need for annotations or special
constructors. All you need is a simple object with set fields and you're good to go!

### A way to implement new config types

In 1.0, if you wanted other than the already implemented config types, you'd have to dive into the
internal class `AnnotatedConfigResolver` and figure out how to implement it. Plus the thing that it
required implementation of the interface called `ValueWriter`. This was an inner interface for
`AnnotatedConfigResolver`, which made it even harder. No more!

In version 2.0.0 a proper API called `ConfigResolver` was added to interact with this internal
class. Also, the `ValueWriter` interface got moved out of `AnnotatedConfigResolver` to its own
class. Everything has been documented with lots of information, so you can more easily create them,
and so you don't do something wrong.

You can also add custom options to a `ConfigResolver` to be accessed by the config reader and
writer.

#### Example usage

```java
ConfigResolver resolver =
    ConfigResolver.newBuilder()
        .withValueReader(/* value reader */)
        .withValueWriter(/* value writer */)
        // the implemented config type's comment prefix
        .withCommentPrefix("# ")
        // some config types need the fields reversed, so that everything is in the same order
        // as in the config object we're reading from
        .shouldReverseFields(true)
        .build();
// do stuff with the resolver instance
```

### New Annotations

There are two new annotations - `@Min` and `@Max`. They can be applied on `String` values and
numbers. If applied on a number, they will validate the number; if on a `String`, they will
validate the string's length.

### Specific TOML changes

`mwanji/toml4j` has been replaced with `FasterXML/jackson-dataformats-text` (toml module), meaning
if you have used a custom `TomlWriter` from toml4j, it needs to be migrated to the `TomlMapper`
of jackson-dataformats-toml.

### Misc changes

Here are the changes that don't need too much attention, but are still important.

- `AnnotationType` is now an enum and has been moved to `annotationconfig.core.annotations.type`
- The `Retrieve` annotation was renamed to `Ignore` for more clearance
- Annotations are in a separate package, `annotationconfig.core.annotations`; the comment
  annotations are under `annotations.comment`
- The library now completely generates all kinds of config options if they are missing in an
  existing config.
- Fixed a special case bug where `@Key` annotations aren't respected for fields annotated
  with `@ConfigObject`.
- Handle fields which aren't annotated at all.
