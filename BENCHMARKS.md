# Benchmarks

Dump and load times of AnnotationConfig 3.2.0-SNAPSHOT (after `c3271a6`, with `@Serializer`), and
a comparison with 3.1.2. Lower is better.

## Setup

- AMD Ryzen 7 7730U (8 cores, 16 threads), 15 GB RAM, Windows 11, OpenJDK 25.0.4.1, `-Xms1g -Xmx1g`
- Libraries: SnakeYAML 2.7, Gson 2.15.0, Jackson TOML 2.23.0, the same in both versions
- Hand-written harness in [`benchmarks/`](benchmarks/), not JMH: every benchmark runs in its own
  JVM, is warmed up for 3 seconds, then measured in 10 rounds of at least 100 ms each. The tables
  show the median time per operation; allocation is measured per thread.
- **Dump** writes a config object to an in-memory `Writer`, **load** reads one from an in-memory
  `Reader` into a new object. **Parser** is the format's library alone reading the same text into
  a `Map` with one reused instance (`java.util.Properties`, SnakeYAML, Gson, Gson in lenient mode
  for JSON5, Jackson's `TomlMapper`): the part of a load that is not AnnotationConfig.
- 3.1.2 was built from its tag and measured in the same run as 3.2.0-SNAPSHOT, with the two
  versions back to back in alternating order. Both write the same output for every config.
- Every benchmark ran twice, in two passes. Benchmarks whose passes differed by more than 10% ran
  twice more (the JSON5 large dump and parser, the JSON5 nested load, the YAML large dump and
  nested parser, and the `.properties` load, which was 10% slower than 3.1.2 after two); the
  tables show the median of all runs. How far the runs were apart is the comparison's spread (see
  [Compared with 3.1.2](#compared-with-312)).
- These are warmed-up numbers. An application usually loads its config once at startup, before the
  JIT has compiled anything; that first call is dominated by class loading and is not measured.
- Differences below ~10% are within noise, for the large YAML config up to ~20%.

### Configs

- **Flat**: 12 scalar options (strings, ints, a long, doubles, booleans), two with comments.
- **Nested**: two `@ConfigObject` sections, one with a nested section, comments, a list of strings,
  a list of 5 objects and a map with 10 entries.
- **Large**: a list of 1000 objects with 4 fields each, a map with 200 entries and an `int[]` of
  1000 numbers.
- **Dotted**: 12 scalar options, 11 of them with a dotted `@Key` of two or three parts
  (`server.ip`, `limits.players.max`, ...) that are written nested, two with comments.
- **Validated**: an `int` with `@Max`, an enum, a list of 20 enums, a `List<@Min @Max Integer>` of
  100 numbers, a `Map<String, @OneOf String>` with 20 entries, a `List<@Matches String>` of 20
  names and a list of 20 records with 4 components each.
- **Serialized**: values written by serializers registered in the `SerializerRegistry`, as most
  applications have them: a `UUID` and a list of 20 (`UuidToStringSerializer`), two `Duration`s
  (`DurationSerializer`), a list of 20 points written as text, a region written as a section and
  a list of 5, plus a list of 10 `@Polymorphic` records written field by field and a map of 20
  texts. 4 fields and 45 elements go through a registered serializer.
- **Annotated** (3.2.0-SNAPSHOT only): the serialized config with `@Serializer` instead of
  registered serializers: on the fields, on element types (`List<@Serializer(...) UUID>`) and on
  the declarations of the point and of the polymorphic records. It writes the same text, but its
  map holds 20 points, written by their serializer, where the serialized config's holds their
  text, and its 10 records are written by their serializer below the discriminator: 30 more values
  go through a serializer.

`.properties` only supports flat options, so it is only measured with the flat config.

## Results

### Flat config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| Properties | 1.98 µs | 3.85 µs | 2.71 µs | 5.5 / 21.5 KB | 242 chars |
| YAML | 9.20 µs | 13.54 µs | 15.15 µs | 19.7 / 30.0 KB | 262 chars |
| JSON | 1.77 µs | 1.66 µs | 1.17 µs | 4.0 / 4.9 KB | 270 chars |
| JSON5 | 1.94 µs | 1.75 µs | 1.29 µs | 5.6 / 4.9 KB | 296 chars |
| TOML | 1.80 µs | 3.09 µs | 2.38 µs | 5.0 / 3.6 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 26.42 µs | 51.12 µs | 59.26 µs | 55.7 / 103.1 KB | 775 chars |
| JSON | 6.96 µs | 6.38 µs | 3.97 µs | 12.4 / 15.7 KB | 993 chars |
| JSON5 | 6.92 µs | 7.11 µs | 4.84 µs | 17.6 / 15.8 KB | 1,039 chars |
| TOML | 5.90 µs | 10.50 µs | 7.82 µs | 14.0 / 17.9 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 2.16 ms | 5.52 ms | 7.02 ms | 4.5 / 9.8 MB | 80,386 chars |
| JSON | 0.73 ms | 0.66 ms | 0.45 ms | 1.4 / 1.3 MB | 117,416 chars |
| JSON5 | 0.54 ms | 0.72 ms | 0.54 ms | 1.3 / 1.3 MB | 109,410 chars |
| TOML | 0.38 ms | 1.05 ms | 0.86 ms | 1.1 / 1.6 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 11.30 µs | 17.03 µs | 20.33 µs | 27.7 / 36.0 KB | 280 chars |
| JSON | 3.12 µs | 2.57 µs | 1.51 µs | 8.6 / 7.6 KB | 348 chars |
| JSON5 | 3.34 µs | 2.86 µs | 1.73 µs | 10.2 / 7.7 KB | 368 chars |
| TOML | 3.16 µs | 4.43 µs | 3.08 µs | 10.2 / 7.9 KB | 276 chars |

### Validated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 74.24 µs | 196.81 µs | 228.45 µs | 169.3 / 374.8 KB | 3,051 chars |
| JSON | 24.34 µs | 29.35 µs | 17.51 µs | 40.5 / 64.2 KB | 3,988 chars |
| JSON5 | 17.64 µs | 28.72 µs | 16.95 µs | 40.9 / 64.1 KB | 3,814 chars |
| TOML | 13.74 µs | 40.07 µs | 28.28 µs | 34.3 / 68.9 KB | 2,502 chars |

### Serialized config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 51.87 µs | 82.77 µs | 99.06 µs | 100.0 / 168.8 KB | 2,442 chars |
| JSON | 13.25 µs | 12.75 µs | 6.84 µs | 27.0 / 36.2 KB | 2,975 chars |
| JSON5 | 13.85 µs | 13.39 µs | 8.12 µs | 33.0 / 36.2 KB | 2,934 chars |
| TOML | 10.88 µs | 24.88 µs | 18.24 µs | 30.5 / 45.1 KB | 2,272 chars |

### Annotated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 54.82 µs | 82.79 µs | — | 109.4 / 176.9 KB | 2,442 chars |
| JSON | 14.73 µs | 13.74 µs | — | 36.3 / 41.6 KB | 2,975 chars |
| JSON5 | 14.88 µs | 14.65 µs | — | 42.2 / 41.6 KB | 2,934 chars |
| TOML | 12.08 µs | 25.35 µs | — | 39.9 / 50.4 KB | 2,272 chars |

## Compared with 3.1.2

**Change** is the 3.2.0-SNAPSHOT time relative to the 3.1.2 time (`3.2.0 / 3.1.2 - 1`), computed
from the rounded numbers the table shows. The annotated config isn't compared: 3.1.2 has no
`@Serializer`.

**Spread** is how far the runs of one version were apart: every benchmark ran at least twice per
version, each run in its own JVM and giving one median time, and the spread is the range of those
times relative to their median:

```
spread = (slowest run - fastest run) / median of the runs
```

For example, the `.properties` load ran four times on 3.1.2, as its first two passes made it 10%
faster than 3.2.0-SNAPSHOT. The runs took 3.56 to 3.99 µs, with a median of 3.79 µs: a spread of
(3.99 - 3.56) / 3.79 = 11%. The column shows both versions' spreads, 3.1.2 first.

Read a change against the spreads: a change larger than both is a real difference, while one about
as large as a spread or smaller can turn out otherwise when measured again. With two to four runs
per benchmark, a spread is a rough guide, not a confidence interval.

| Benchmark | 3.1.2 | 3.2.0-SNAPSHOT | Change | Spread (3.1.2 / 3.2.0-SNAPSHOT) |
|---|---|---|---|---|
| Properties dump, flat | 1.91 µs | 1.98 µs | +4% | 2% / 6% |
| Properties load, flat | 3.79 µs | 3.85 µs | +2% | 11% / 9% |
| YAML dump, flat | 9.00 µs | 9.20 µs | +2% | 2% / 1% |
| YAML dump, nested | 25.97 µs | 26.42 µs | +2% | 1% / 0% |
| YAML dump, large | 2.15 ms | 2.16 ms | ±0% | 10% / 9% |
| YAML dump, dotted | 11.48 µs | 11.30 µs | −2% | 2% / 2% |
| YAML dump, validated | 75.81 µs | 74.24 µs | −2% | 3% / 1% |
| YAML dump, serialized | 52.57 µs | 51.87 µs | −1% | 1% / 4% |
| YAML load, flat | 13.35 µs | 13.54 µs | +1% | 0% / 1% |
| YAML load, nested | 50.88 µs | 51.12 µs | ±0% | 4% / 3% |
| YAML load, large | 5.56 ms | 5.52 ms | −1% | 5% / 2% |
| YAML load, dotted | 17.07 µs | 17.03 µs | ±0% | 1% / 1% |
| YAML load, validated | 199.70 µs | 196.81 µs | −1% | 7% / 1% |
| YAML load, serialized | 80.41 µs | 82.77 µs | +3% | 2% / 4% |
| JSON dump, flat | 1.86 µs | 1.77 µs | −5% | 7% / 1% |
| JSON dump, nested | 6.86 µs | 6.96 µs | +1% | 3% / 3% |
| JSON dump, large | 0.75 ms | 0.73 ms | −3% | 4% / 1% |
| JSON dump, dotted | 3.16 µs | 3.12 µs | −1% | 3% / 0% |
| JSON dump, validated | 24.83 µs | 24.34 µs | −2% | 2% / 1% |
| JSON dump, serialized | 13.05 µs | 13.25 µs | +2% | 1% / 2% |
| JSON load, flat | 1.70 µs | 1.66 µs | −2% | 1% / 5% |
| JSON load, nested | 6.37 µs | 6.38 µs | ±0% | 5% / 1% |
| JSON load, large | 0.64 ms | 0.66 ms | +3% | 2% / 8% |
| JSON load, dotted | 2.54 µs | 2.57 µs | +1% | 5% / 5% |
| JSON load, validated | 29.52 µs | 29.35 µs | −1% | 5% / 2% |
| JSON load, serialized | 12.93 µs | 12.75 µs | −1% | 0% / 0% |
| JSON5 dump, flat | 1.89 µs | 1.94 µs | +3% | 1% / 3% |
| JSON5 dump, nested | 6.93 µs | 6.92 µs | ±0% | 7% / 8% |
| JSON5 dump, large | 0.52 ms | 0.54 ms | +4% | 10% / 5% |
| JSON5 dump, dotted | 3.25 µs | 3.34 µs | +3% | 1% / 3% |
| JSON5 dump, validated | 17.18 µs | 17.64 µs | +3% | 2% / 2% |
| JSON5 dump, serialized | 13.74 µs | 13.85 µs | +1% | 2% / 0% |
| JSON5 load, flat | 1.76 µs | 1.75 µs | −1% | 1% / 2% |
| JSON5 load, nested | 7.14 µs | 7.11 µs | ±0% | 3% / 11% |
| JSON5 load, large | 0.68 ms | 0.72 ms | +6% | 4% / 5% |
| JSON5 load, dotted | 2.78 µs | 2.86 µs | +3% | 1% / 3% |
| JSON5 load, validated | 28.38 µs | 28.72 µs | +1% | 2% / 1% |
| JSON5 load, serialized | 13.53 µs | 13.39 µs | −1% | 3% / 0% |
| TOML dump, flat | 1.82 µs | 1.80 µs | −1% | 3% / 0% |
| TOML dump, nested | 5.85 µs | 5.90 µs | +1% | 2% / 1% |
| TOML dump, large | 0.39 ms | 0.38 ms | −3% | 5% / 3% |
| TOML dump, dotted | 3.10 µs | 3.16 µs | +2% | 3% / 3% |
| TOML dump, validated | 13.95 µs | 13.74 µs | −2% | 2% / 6% |
| TOML dump, serialized | 10.77 µs | 10.88 µs | +1% | 0% / 1% |
| TOML load, flat | 3.21 µs | 3.09 µs | −4% | 6% / 0% |
| TOML load, nested | 10.27 µs | 10.50 µs | +2% | 0% / 1% |
| TOML load, large | 1.05 ms | 1.05 ms | ±0% | 3% / 2% |
| TOML load, dotted | 4.32 µs | 4.43 µs | +3% | 1% / 5% |
| TOML load, validated | 39.11 µs | 40.07 µs | +2% | 0% / 0% |
| TOML load, serialized | 24.43 µs | 24.88 µs | +2% | 3% / 2% |

## Notes

- **3.1.2 to 3.2.0-SNAPSHOT**: every benchmark is within 6% of 3.1.2, inside the noise, and
  allocates within 3% as much. Finding the serializer of a value now first asks for a `@Serializer`
  where its type is used and on its type's declaration, before the registry: the declaration is
  cached per class (a `ClassValue`) and an element type's annotations per field, so the serialized
  config, whose values all have registered serializers, takes as long as in 3.1.2 both ways (−1 to
  +3%). The values of maps and the implementations of `@Polymorphic` types are now looked up in
  the registry too; the serialized config's map of texts and 10 polymorphic records don't show it.
  Its dumps and loads in 3.2.0-SNAPSHOT were measured again after that change, two runs each, none
  more than 10% apart.
- **`@Serializer` against registered serializers**: the annotated config takes as long as the
  serialized one in YAML (up to 6% longer) and up to 11% longer elsewhere (TOML dump: 12.08 against
  10.88 µs), and allocates 9 KB more per dump and 5 to 8 KB more per load. That is its 30 more
  values written by a serializer, not the annotation: each gets a `DataObject` and a
  `SerializationContext`, and a polymorphic record also a map with the discriminator, where a text
  is written as it is and a record field by field.
- **YAML** is the slowest format both ways, and its time is mostly SnakeYAML's. Loading with the
  default `Yaml` instance reads the values straight from SnakeYAML's parser events, so it takes
  less time than the parser benchmark, `Yaml#load`: that also builds a node tree with SnakeYAML's
  composer and walks it with its constructor, tracking every node for anchors and recursion. Its
  scanner and parser are most of a load; scalars still get their type from SnakeYAML's regular
  expressions. A `Yaml` passed through `YAML_INSTANCE` still loads through the composer and
  constructor, as do the rare documents the event reader leaves to them (such as a tag on a list
  or map, or a list or map as a key); those are parsed twice. Dumping builds a SnakeYAML node
  tree and, for the default `Yaml` instance, gives its events straight to SnakeYAML's emitter,
  which handles quoting, escaping and indentation correctly; it skips SnakeYAML's serializer,
  which walks the tree a second time looking for nodes to anchor and resolves every scalar's tag
  with regular expressions. The emitter is about three quarters of a dump. A `Yaml` passed through
  `YAML_INSTANCE` still goes through the serializer, as its options and resolver may differ.
- **YAML dumping since 3.0.x** is still slower than it was. 3.0.x wrote YAML with a hand-written
  writer that didn't quote and escape every value correctly; 3.1.0 switched to SnakeYAML, which
  does. Dumps are 2.4 to 2.9 times slower than `6207cbc` (3.0.4-SNAPSHOT, right after 3.0.3; flat
  3.44 µs, nested 11.19 µs, large 0.75 ms, from the 3.1.0 tag's `BENCHMARKS.md`). That is about as
  far as it goes with correct escaping, as what remains is mostly SnakeYAML's emitter working out
  how to quote and escape each value. Those numbers were measured with an earlier harness whose
  configs differ, and `6207cbc` wrote different output, so the comparison is rough.
- **Reflection** is read once per class: the fields of a config class and of the data types in it,
  their keys, annotations and comments are cached, so a dump or load only reads and sets values;
  a load reads the value a field holds only when its serializer asks for it. Each field keeps the
  tree of its annotated element types, with the bounds, `@OneOf` values and `@Matches` expression
  of each, so checking an element doesn't ask reflection for its annotations. Loading reads the
  maps a parser returns without wrapping and copying them once per level of nesting.
- **Scalars** are converted by a static method that a `switch` picks, which the JIT inlines, and a
  scalar field without a serializer is read without the `DataObject` and `SerializationContext`
  that a serializer takes. A number read into a whole-number field is converted directly, not
  through its text (Gson reads every number as a `BigDecimal`).
- **TOML** is written by `TomlValueWriter`, by hand, and builds the whole file before writing it:
  it dumps the nested and large configs fastest of all formats.
- **JSON** loading takes 1.4 to 1.9 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up 29 to 46% of a load, the most in the serialized
  config, whose values all go through serializers.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON or faster: the validated
  config 28% faster and the large one 26% (0.54 against 0.73 ms), with 7% less output, as
  identifier keys are written without quotes; only the flat config's dump takes 10% longer. It is
  read by Gson in lenient mode, whose parser is up to 22% slower than for JSON; loads are within
  11% of JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.4 to 1.8 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 3.16 against 1.80 µs dump,
  4.43 against 3.09 µs load), and allocate 55-119% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 3.08 against 2.38 µs). In YAML both
  take 1.2 to 1.3 times as long, mostly in SnakeYAML (its parser alone: 20.33 against 15.15 µs).
- **Big numbers in maps and lists** are kept exact instead of being turned into `double` and `int`.
  Gson and Jackson's TOML parser read decimals as `BigDecimal`; for `double` / `float` fields it is
  converted with `doubleValue()` / `floatValue()` rather than through its text, and for a
  whole-number field its whole part is taken directly when it fits a `long`.
