# CLAUDE.md

AnnotationConfig: a Java library that maps annotated Java objects to config files and back.
Java 25, Maven multi-module build.

## Project state

- The version is `3.2.1-SNAPSHOT`; the last release is 3.2.0 (tag `3.2.0`). Compare changes with
  3.2.0 (`git show 3.2.0:<path>`), not with commits since then: something new in the next version is
  described as a feature, not as a change or a fix.
- No breaking changes: propose one rather than making it. One the maintainer decides on goes under
  `### Breaking changes` in the version's `CHANGELOG.md` section; its commit is marked with `!` and a
  `BREAKING CHANGE:` footer.
- Every user-visible change goes into the next version's section of `CHANGELOG.md` (add it with the first one).
- Public API: `annotations`, `resolver`, `serialization`, `settings` and `utils` in `core`, plus the
  format entry points (`YamlConfig`, `JsonConfig`, ...). `core.internal` and classes marked
  `@hidden` (e.g. `DefaultSerializer`) are not API and may change freely.
- `utils` holds helpers the library uses, exposed on purpose: keep them while the library uses
  them, deprecate one only once it doesn't. `TypeToken` is API proper.
- `ConfigResolver` is not meant to be implemented (resolvers come from its builder), so adding
  abstract methods to it is not a breaking change. `ValueWriter` and `ValueReader`, which users
  implement, only get default methods.

## Decided on purpose: don't change without asking

- Empty values: an empty string is the value `""`; an empty number, enum constant or date is no value. Read into a list,
  set, array or map it is no elements, in every format. An empty element stays one (`- ''` is
  `[""]`). An empty map or list is a value and always written, also one a serializer writes as an empty section
  (`SectionObjectList`); `.properties`, which has no maps, leaves an empty map out.
- An explicit `null` (`port: ~`, `"port": null`) counts as a missing option (`KeyResolver#unbox`
  returns `null` for both): it keeps its value with every null read handler, and a load from a path
  rewrites it with `GENERATE_NEW_OPTIONS`. Don't add handling for explicit nulls. A missing record
  component keeps its value from the record the field held, like a missing field of a data type.
- A serializer is never called for a missing option, which keeps its value.
- A load whose file can't be written back (`FileNotWrittenException`, such as for a read-only file or a full disk)
  logs a warning and succeeds, also after a migration. Text the charset can't hold, a failing serializer, and every
  failed dump, throw.
- `@RejectNull` and `NullReadHandleOption.FAIL` reject only a value read as no value (an empty
  number, a serializer returning `null`), never a missing option.
- Booleans: `true`, `yes` and `on` (any case) are `true`, anything else `false`, never an error.
  YAML is read as YAML 1.1 (`yes` / `no` / `on` / `off` are booleans).
- A decimal read into a whole-number field is cut at its decimal point (`8080.9` is `8080`). Text that is
  no decimal (`192.168.0.1`) fails, and so does a whole number with an exponent of over 10,000 digits.
- Spaces around a boolean, number, enum constant or date are ignored; text and characters keep theirs.
- `@Min` / `@Max` members default to the bound that never rejects, so `-1` is a usable bound.
- A class (config, section, record, data type) has at most one `@RawConfig` field; more are an error. It
  is never an option. A dump can't set a record's, which keeps the values it was created with.
- A class whose every field is `@Ignore` or `@RawConfig` fails every load and dump, whatever it is used
  as: there is nothing to dump or load (`ClassInfo#checkHasOption`). `UnreadValues` checks the classes
  of values missing from the file. A class without fields is valid.
- Static fields are skipped unless `ACDefaultSettings.FIND_STATIC_FIELDS` is set.
- Field order: `.properties` writes fields in reverse declaration order; YAML, JSON and TOML set
  `SHOULD_REVERSE_FIELDS` (`true` means declaration order; the name stays).
- TOML keeps `GENERATE_NEW_OPTIONS` off. Dotted `@Key`s are nested in every format but
  `.properties`; TOML first reads such a key as one quoted key (`'a.b' = 1`) so 3.0.x files load.
- `.properties` has only the `.properties` extension (`.conf` usually means HOCON). Lists are
  written in brackets (`[a, b]`) and only a bracketed value is read as a list. Telling lists from
  text by the field's type isn't possible (the reader doesn't have it; tried and dropped). Inside the
  brackets a backslash escapes `,`, `]`, `\` and edge whitespace. Nested lists and maps fail to write.
- Settings passed to `load` / `dump` must be mutable: they are filled with the resolver's settings.
- Map keys are read as their type and written as a single value; a key that can't be, or is repeated once
  read, fails. Enum keys are written with `name()`, not in lower case as enum values (3.1.2 wrote them so).
  Enum values are written in lower case everywhere, except constants whose names differ only by case.
  Maps are read as a `LinkedHashMap`, `TreeMap`, `EnumMap` or `ConcurrentHashMap`; other map types fail.
- A map value that can't be read as its type fails the load, as a list element does.
- A type with one field is written as that field's bare value, and read from it or from a section with the
  field's key. It is written with the key if the bare value is a section that has the key itself, or an empty
  map. A `@ConfigObject` or `@Polymorphic` value is always a section with the key (3.2.0 left it out of a
  `@ConfigObject` in a data type, which is still read).
- `SerializerRegistry` rejects serializers for types that can hold a scalar (`String`, primitives,
  boxed types, `BigDecimal`, `BigInteger` and their supertypes): a scalar gets a serializer only
  through `@Serializer`. Serializer precedence: use site, then type declaration, then registry,
  then the default serializer.
- A rule registered in `AnnotationRules` beats the one a `@Rule` names (unlike `@Serializer` on a type);
  `hasRule` and `ruleFor` are for the registry only. `FieldValidation#ruleOf` finds either.
- Records are created with their canonical constructor, in `Class#getRecordComponents()` order;
  never by parameter names (obfuscators strip them).
- `ACDefaultSettings.SCHEMA_REFERENCE` has no default: a dump writes a schema reference only when set.
- `CONFIG_CHARSET` isn't strict by default: a file with malformed bytes still loads, with U+FFFD.
  Writing a file always fails on text the charset can't hold, strict or not.
- Not fixed: enums in fields of another type, such as an interface or `Object` (declare the field as the enum;
  documented in the README); `-0.0` reading back as `0.0`; SnakeYAML quirks (no SnakeYAML workarounds
  in the writer).
- Kept as they are: `DefaultSerializer`'s `LOGGER` warning and error, `DataObject#putAll`,
  `@author claude, Ivan Pekov`.
- Every module `pom.xml` repeats `url`, `developers`, `licenses` and `scm`: Maven Central requires
  them in each POM. Don't remove them as duplicates.

## Code map

- Modules: `core` (annotations, resolver, serialization, settings, `.properties`), `yaml`, `json`
  (JSON and JSON5), `toml`, `examples` (compiled in the build), `unit-testing` (every test).
- `ConfigDumper` writes one config and `ConfigLoader` reads one; `ConfigStreams` opens and replaces files.
- `core.internal.ClassInfo` / `FieldInfo` cache reflection per class. The serializer, rule and
  comment placeholder registries can change at runtime, so they are consulted per use (rules
  through a version counter), never cached for good.
- `FieldValidation` applies annotation rules (`AnnotationRules`; the built-ins are the
  package-private enum `BuiltInRule`) on every path that sets a value: config fields, sections,
  data-type fields, record components, element types.
- `ValidateMethods` finds and runs `@Validate` methods, at the end of `ConfigLoader#setFields`
  and where `DefaultSerializer` reads an object or a record.
- `Serializers` picks every serializer. `@Serializer` and `@Polymorphic` are resolved on first use,
  so an invalid one on an ignored field breaks nothing.
- `@Polymorphic` is handled in `ConfigDumper` and `ConfigLoader` (config fields and sections) and
  `DefaultSerializer` (everything else).
- Wherever a `List` field is special, a `Set` field is too.
- A load fills the objects the fields hold in place; `UndoLog` sets them back when the option is rejected.
  Whatever sets a field of a held object during a load must add to it first. It is bound per load (`ThreadLocal`;
  a `ScopedValue` was slower), as `DefaultSerializer` doesn't know the loader.
- `NestedReadException` carries where in an option's value reading failed (`[1].port`); `LoadErrors` adds it to the
  option's path and reports the failure it holds. Whatever reads elements or fields must add its step.
- Every exception class the library throws is public API, in `resolver` or `serialization` (`DuplicateKeyException` in
  `yaml`, as it extends SnakeYAML's).
- An option that can't be read always fails with a `ConfigLoadException`, a syntax error with an
  `IllegalArgumentException` that names the file (TOML: `UncheckedIOException`).
- `ConfigMigrator` (`@ConfigVersion`), `LoadErrors` (`REPORT_ALL_ERRORS`), `SchemaGenerator`
  (`ConfigResolver#schema`). Keep `SchemaGenerator` in step with what the writers and
  `DefaultSerializer` write. Serializers describe their own values in
  `FieldTypeSerializer#populateSchema`; keep the library's in step with what they read.
- Scalars are the table in `utils.Scalars`; `DefaultSerializer#readScalar` must give what `deserialize`
  gives (`TestScalarFields`). Only add a type there that every writer writes itself; others (`UUID`,
  `Duration`) get a serializer in `serialization.helpers`.
- Map helpers go in `MapUtils`, not in private copies.

## Performance constraints

- `DefaultSerializer#deserialize(DataObject, SerializationContext, AnnotationAccessor)` must stay
  under 325 bytes of bytecode (HotSpot's `FreqInlineSize`) so the JIT inlines it.
  Nothing checks it: after changing it, read its size with `javap -c -p` on `core/target/classes`,
  and put new branches in methods of their own.
- Dumps write to a plain `Writer`, never a `PrintWriter`, which swallows the exception that says why writing
  failed. One a user passes is only checked with `checkError()`.
- Each writer builds its whole output in one `StringBuilder` and writes it once; SnakeYAML and Gson
  get a `utils.StringBuilderWriter` (Gson must get a `Writer`, not an `Appendable`). Buffering
  centrally in `ConfigDumper` was measured slower.
- YAML is read from SnakeYAML's parser events by `YamlHandler.EventReader`, which leaves what it
  doesn't handle to `Yaml#loadAs`. Decide that from the events, never by searching the text.
  `TestYaml` compares the event reader and the scalars with plain SnakeYAML.

## Formats

- Reading: `java.util.Properties`, SnakeYAML, Gson, Jackson's `TomlMapper`. Writing:
  `PropertiesDumper`, `YamlHandler` (SnakeYAML node tree), Gson, and by hand `TomlValueWriter`
  (Jackson's TOML writer can't write comments or `java.time`) and `Json5ValueWriter`.
- JSON and JSON5 always reject a repeated key; Gson itself does so only at the top level, hence `JsonSection`.
  YAML and `.properties` do so only with their `REJECT_DUPLICATE_KEYS`.
- JSON5 is read with Gson's lenient reader, so `Json5ValueWriter` uses only what that reader reads
  (`//` comments, unquoted keys, `NaN` / `Infinity`; `@Multiline` as `\n` escapes). The limits are
  listed in the CHANGELOG and `JsonConfig#getJson5ConfigResolver()`'s Javadoc; keep them in sync.
- Every writer ends lines with `'\n'`, never `println()` or `System.lineSeparator()`, and every file
  ends with a line break. Every scenario that compares a dump catches
  regressions, but only on Windows.
- `DefaultSerializer` reads and writes the dates (`DATES`): as text, or as they are with `NATIVE_DATES`, which
  TOML sets. SnakeYAML reads an unquoted date as a `java.util.Date`, which it converts.
- Jackson's TOML parser before 2.23 misreads 19-digit integers (`TestValues#numbersAreReadExactly`).

## Build

- Full build: `mvn -o install`. With every check (as CI): `mvn -o verify`.
- One test: `mvn -o test -pl unit-testing -am -Dtest=TestPolymorphic -Dsurefire.failIfNoSpecifiedTests=false`.
  Without `-am`, `unit-testing` uses the installed jars: run `mvn -o install -DskipTests` first.
- Checkstyle fails the build on any violation. It caches passed files, so run `clean` after
  changing `checkstyle.xml`.
- Spotless checks the format (open-java-format 21.2.0, matching the IntelliJ plugin; keep them in
  step) and the license header (`license-header.txt`); `mvn -o spotless:apply` fixes both.
- Doc comments are Markdown (`///`) and checked only by the javadoc jar:
  `mvn -o -P deployment package -DskipTests -Dgpg.skip`. Run it after changing docs: a broken link
  fails the release.
  - A type only docs use is imported, not linked fully qualified, also in `package-info.java`: the
    formatter keeps imports that Markdown links use (since 21.2.0).
  - Write references without spaces (`[#load(Object,Path)]`); wrap `///` lines at 120 columns by hand.
  - A backslash in a code span is literal: `` `\n` ``, not `` `\\n` ``.
- `.git-blame-ignore-revs` lists reformat-only commits; a future one goes there, committed alone.
- Release: `mvn deploy -P deployment` (online); `-DskipUpload=true` builds the bundle without
  uploading. `unit-testing` builds an empty jar on purpose (signing needs one).
- Building an older commit: `git archive <commit> | tar -x -C <dir>`, then
  `mvn -o package -Dmaven.test.skip=true` there.

## Benchmarks

- The harness is in `benchmarks/` (steps in its `README.md`), outside the Maven build; results are
  in `BENCHMARKS.md`. Compare only numbers from the same harness copy on the same machine.
- `results.txt` holds 3.1.2 as `old`: don't re-measure it. For a change that can affect speed,
  measure the affected benchmarks against the previous commit first; below ~10% is noise. Then
  delete their `cur` lines, run `ONLY=cur benchmarks/run.sh` twice (twice more if passes differ by
  >10%), print the tables with `benchmarks/tables.sh`, replace the numbers in `BENCHMARKS.md` and note
  which were measured later. Don't add notes on top of old numbers.
- Percentages are `new / old - 1` from the rounded numbers; from 2x on write "4.4x slower".

## Conventions

- LF line endings everywhere (`.gitattributes`). Java sources are UTF-8: write visible characters
  as they are, only in strings and comments (names stay ASCII), and invisible or confusable ones as
  `\uXXXX` escapes (`\u2028`, `\uFEFF`, `\uFFFD`, control characters). Make edits containing
  backslashes with an editor, not Perl.
- Conventional Commits (`feat(core):`, `fix(core):`, ...); documentation-only commits end with
  `[ci skip]`. Commit only when asked, as one commit; don't push.
- Keep `// <editor-fold ...>` comments. Test classes: tests first, then subject classes; each topic
  has a fold for its tests and a `"<topic>: subjects"` fold for its subjects.

## Tests

- No tests for simple changes: a small or obvious change (a wrapper, a getter, a rename, a one-line fix, a
  follow-up tweak) gets no new test and no new assertion in an existing one. Only new features and
  non-obvious bugs get tests, and few.
- No useless tests: none that repeats what another test already runs (search first), only checks which exception
  class is thrown, or checks Java itself.
- All tests are in `unit-testing`, in the package of the module they test.
- Behaviour that depends on the format is tested as a scenario in `scenarios.<topic>`: a
  `@ParameterizedClass` extending `Scenario` with a `Sources` method (`ALL`, `WITH_SECTIONS`, ...).
  A check only some formats pass goes in a class with a narrower source, or branches on
  `format.has(...)`. Formats and their features are `scenarios.Format`.
- Scenario texts are `scenarios/<topic>.<extension>`: sections starting `# --- <name>`
  (`// --- <name>` in JSON) and ending with a blank line. JSON5 falls back to the `.json` input.
  Inputs are hand-written; outputs are recorded with
  `mvn -o test -pl unit-testing -Dscenarios.record=<directory>`. Review them before copying them in.
- `TestRoundTrip` uses jqwik properties; what a format can't hold is skipped with `Assume`, with the
  reason, in its "Format limits" fold.
- Tests of one format's syntax stay in its package. What `core` decides before a format writes a config
  or after it read one (which fields are options, serializers, validation, `@Polymorphic`, migrations,
  schemas, charsets) is tested once: in a `core` test that extends `YamlTesting`, with the texts inline.
- Enable non-default behaviour per call with a `Settings` passthrough; never change the shared
  resolvers' settings.
- `SerializerRegistry`, `AnnotationRules` and `CommentPlaceholderRegistry` are global: unregister in
  `@AfterEach` / `@AfterAll`.
- Test classes run in parallel in one JVM. Change global state only under keys no other class uses,
  or mark the class `@Isolated`; a scenario that changes a static field or registry during
  a test uses `@ResourceLock`, as the formats run in parallel.
- Surefire runs only classes named `Test*`, `*Test`, `*Tests` or `*TestCase`.
- Use `@TempDir` for files. Expected writer output ends with a line break (closing `"""` on its own
  line). Writer tests compare exact output and read it back.
- `dump` fails on a `null` field ("No default value for field").
- A test for a fixed bug should fail on the old code: check it against the previous version of the
  class.
