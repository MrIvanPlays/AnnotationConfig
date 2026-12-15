# Benchmarks

Dump and load times of AnnotationConfig 3.2.0-SNAPSHOT (after `63d7a00`, with annotation rules and
the reworked internals), and a comparison with 3.1.2. Lower is better.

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
- 3.1.2 was built from its tag and measured in the same run as 3.2.0-SNAPSHOT (`c3271a6`), with
  the two versions back to back in alternating order. Both write the same output for every config.
- The dumps and loads of 3.2.0-SNAPSHOT were measured again after `63d7a00`, against the 3.1.2
  numbers of that run; the parser numbers are from that run too, as nothing changed the format
  libraries. The custom config was added then and measured for both versions, back to back.
- Every benchmark ran twice, in two passes. Benchmarks whose passes differed by more than 10% ran
  twice more: in the first run the JSON5 large dump and parser, the JSON5 nested load, the YAML
  large dump and nested parser, and the `.properties` load; after `63d7a00` the JSON annotated
  dump, the JSON5 annotated load, the JSON5 custom dump and parser, the YAML custom and validated
  loads, and the JSON custom load of both versions. The tables show the median of all runs. How far
  the runs were apart is the comparison's spread (see [Compared with 3.1.2](#compared-with-312)).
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
- **Custom**: 14 options that each have a custom annotation: four `int`s and a `long` that must be
  positive, three ports, five strings that must be lowercase or not blank, and a list of 100
  numbers and one of 20 names, each checked as a whole. 3.1.2 checks them with validators in its
  `CustomAnnotationRegistry`, 3.2.0-SNAPSHOT with rules in `AnnotationRules`
  ([`benchmarks/custom/`](benchmarks/custom/)); both write the same text.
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
| Properties | 1.83 µs | 3.61 µs | 2.71 µs | 5.6 / 21.5 KB | 242 chars |
| YAML | 8.32 µs | 12.57 µs | 15.15 µs | 19.7 / 30.0 KB | 262 chars |
| JSON | 1.71 µs | 1.54 µs | 1.17 µs | 4.0 / 4.9 KB | 270 chars |
| JSON5 | 1.73 µs | 1.65 µs | 1.29 µs | 5.6 / 4.9 KB | 296 chars |
| TOML | 1.70 µs | 2.86 µs | 2.38 µs | 5.0 / 3.6 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 25.48 µs | 47.52 µs | 59.26 µs | 55.7 / 103.6 KB | 775 chars |
| JSON | 6.55 µs | 6.08 µs | 3.97 µs | 12.4 / 15.6 KB | 993 chars |
| JSON5 | 6.36 µs | 6.65 µs | 4.84 µs | 17.6 / 15.7 KB | 1,039 chars |
| TOML | 5.56 µs | 10.04 µs | 7.82 µs | 13.9 / 18.2 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 2.04 ms | 5.11 ms | 7.02 ms | 4.5 / 9.8 MB | 80,386 chars |
| JSON | 0.72 ms | 0.62 ms | 0.45 ms | 1.4 / 1.3 MB | 117,416 chars |
| JSON5 | 0.50 ms | 0.66 ms | 0.54 ms | 1.3 / 1.3 MB | 109,410 chars |
| TOML | 0.37 ms | 1.03 ms | 0.86 ms | 1.1 / 1.6 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 10.76 µs | 15.93 µs | 20.33 µs | 27.7 / 36.0 KB | 280 chars |
| JSON | 2.99 µs | 2.29 µs | 1.51 µs | 8.6 / 7.6 KB | 348 chars |
| JSON5 | 3.00 µs | 2.56 µs | 1.73 µs | 10.2 / 7.7 KB | 368 chars |
| TOML | 2.95 µs | 4.18 µs | 3.08 µs | 10.2 / 7.9 KB | 276 chars |

### Validated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 71.36 µs | 186.65 µs | 228.45 µs | 170.4 / 373.9 KB | 3,051 chars |
| JSON | 23.41 µs | 25.63 µs | 17.51 µs | 40.3 / 58.5 KB | 3,988 chars |
| JSON5 | 16.67 µs | 25.95 µs | 16.95 µs | 40.9 / 57.6 KB | 3,814 chars |
| TOML | 13.68 µs | 35.90 µs | 28.28 µs | 34.3 / 62.3 KB | 2,502 chars |

### Custom config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 33.52 µs | 65.14 µs | 76.32 µs | 70.7 / 141.5 KB | 1,350 chars |
| JSON | 8.40 µs | 9.28 µs | 6.48 µs | 12.2 / 24.6 KB | 1,540 chars |
| JSON5 | 6.45 µs | 9.14 µs | 6.80 µs | 17.9 / 24.6 KB | 1,512 chars |
| TOML | 4.39 µs | 11.11 µs | 8.73 µs | 9.5 / 16.1 KB | 1,006 chars |

### Serialized config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 50.38 µs | 75.78 µs | 99.06 µs | 100.0 / 171.9 KB | 2,442 chars |
| JSON | 12.41 µs | 12.03 µs | 6.84 µs | 27.0 / 35.5 KB | 2,975 chars |
| JSON5 | 12.96 µs | 12.79 µs | 8.12 µs | 33.0 / 35.5 KB | 2,934 chars |
| TOML | 9.91 µs | 23.15 µs | 18.24 µs | 30.5 / 44.4 KB | 2,272 chars |

### Annotated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 52.38 µs | 78.31 µs | — | 111.1 / 181.1 KB | 2,442 chars |
| JSON | 14.80 µs | 12.56 µs | — | 38.0 / 41.6 KB | 2,975 chars |
| JSON5 | 14.82 µs | 14.01 µs | — | 44.0 / 41.7 KB | 2,934 chars |
| TOML | 11.31 µs | 24.43 µs | — | 41.4 / 50.5 KB | 2,272 chars |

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

For example, the `.properties` load ran four times on 3.1.2, in the run of `c3271a6`. The runs
took 3.56 to 3.99 µs, with a median of 3.79 µs: a spread of
(3.99 - 3.56) / 3.79 = 11%. The column shows both versions' spreads, 3.1.2 first.

Read a change against the spreads: a change larger than both is a real difference, while one about
as large as a spread or smaller can turn out otherwise when measured again. With two to four runs
per benchmark, a spread is a rough guide, not a confidence interval.

| Benchmark | 3.1.2 | 3.2.0-SNAPSHOT | Change | Spread (3.1.2 / 3.2.0-SNAPSHOT) |
|---|---|---|---|---|
| Properties dump, flat | 1.91 µs | 1.83 µs | −4% | 2% / 3% |
| Properties load, flat | 3.79 µs | 3.61 µs | −5% | 11% / 6% |
| YAML dump, flat | 9.00 µs | 8.32 µs | −8% | 2% / 2% |
| YAML dump, nested | 25.97 µs | 25.48 µs | −2% | 1% / 0% |
| YAML dump, large | 2.15 ms | 2.04 ms | −5% | 10% / 4% |
| YAML dump, dotted | 11.48 µs | 10.76 µs | −6% | 2% / 3% |
| YAML dump, validated | 75.81 µs | 71.36 µs | −6% | 3% / 3% |
| YAML dump, custom | 31.39 µs | 33.52 µs | +7% | 0% / 8% |
| YAML dump, serialized | 52.57 µs | 50.38 µs | −4% | 1% / 3% |
| YAML load, flat | 13.35 µs | 12.57 µs | −6% | 0% / 1% |
| YAML load, nested | 50.88 µs | 47.52 µs | −7% | 4% / 5% |
| YAML load, large | 5.56 ms | 5.11 ms | −8% | 5% / 2% |
| YAML load, dotted | 17.07 µs | 15.93 µs | −7% | 1% / 3% |
| YAML load, validated | 199.70 µs | 186.65 µs | −7% | 7% / 14% |
| YAML load, custom | 63.56 µs | 65.14 µs | +2% | 1% / 12% |
| YAML load, serialized | 80.41 µs | 75.78 µs | −6% | 2% / 4% |
| JSON dump, flat | 1.86 µs | 1.71 µs | −8% | 7% / 2% |
| JSON dump, nested | 6.86 µs | 6.55 µs | −5% | 3% / 1% |
| JSON dump, large | 0.75 ms | 0.72 ms | −4% | 4% / 1% |
| JSON dump, dotted | 3.16 µs | 2.99 µs | −5% | 3% / 4% |
| JSON dump, validated | 24.83 µs | 23.41 µs | −6% | 2% / 2% |
| JSON dump, custom | 8.70 µs | 8.40 µs | −3% | 9% / 5% |
| JSON dump, serialized | 13.05 µs | 12.41 µs | −5% | 1% / 2% |
| JSON load, flat | 1.70 µs | 1.54 µs | −9% | 1% / 0% |
| JSON load, nested | 6.37 µs | 6.08 µs | −5% | 5% / 1% |
| JSON load, large | 0.64 ms | 0.62 ms | −3% | 2% / 6% |
| JSON load, dotted | 2.54 µs | 2.29 µs | −10% | 5% / 4% |
| JSON load, validated | 29.52 µs | 25.63 µs | −13% | 5% / 4% |
| JSON load, custom | 9.75 µs | 9.28 µs | −5% | 10% / 9% |
| JSON load, serialized | 12.93 µs | 12.03 µs | −7% | 0% / 7% |
| JSON5 dump, flat | 1.89 µs | 1.73 µs | −8% | 1% / 2% |
| JSON5 dump, nested | 6.93 µs | 6.36 µs | −8% | 7% / 4% |
| JSON5 dump, large | 0.52 ms | 0.50 ms | −4% | 10% / 3% |
| JSON5 dump, dotted | 3.25 µs | 3.00 µs | −8% | 1% / 3% |
| JSON5 dump, validated | 17.18 µs | 16.67 µs | −3% | 2% / 3% |
| JSON5 dump, custom | 6.37 µs | 6.45 µs | +1% | 7% / 10% |
| JSON5 dump, serialized | 13.74 µs | 12.96 µs | −6% | 2% / 0% |
| JSON5 load, flat | 1.76 µs | 1.65 µs | −6% | 1% / 3% |
| JSON5 load, nested | 7.14 µs | 6.65 µs | −7% | 3% / 2% |
| JSON5 load, large | 0.68 ms | 0.66 ms | −3% | 4% / 1% |
| JSON5 load, dotted | 2.78 µs | 2.56 µs | −8% | 1% / 5% |
| JSON5 load, validated | 28.38 µs | 25.95 µs | −9% | 2% / 1% |
| JSON5 load, custom | 9.51 µs | 9.14 µs | −4% | 8% / 7% |
| JSON5 load, serialized | 13.53 µs | 12.79 µs | −5% | 3% / 1% |
| TOML dump, flat | 1.82 µs | 1.70 µs | −7% | 3% / 4% |
| TOML dump, nested | 5.85 µs | 5.56 µs | −5% | 2% / 1% |
| TOML dump, large | 0.39 ms | 0.37 ms | −5% | 5% / 6% |
| TOML dump, dotted | 3.10 µs | 2.95 µs | −5% | 3% / 7% |
| TOML dump, validated | 13.95 µs | 13.68 µs | −2% | 2% / 2% |
| TOML dump, custom | 4.37 µs | 4.39 µs | ±0% | 4% / 8% |
| TOML dump, serialized | 10.77 µs | 9.91 µs | −8% | 0% / 2% |
| TOML load, flat | 3.21 µs | 2.86 µs | −11% | 6% / 1% |
| TOML load, nested | 10.27 µs | 10.04 µs | −2% | 0% / 2% |
| TOML load, large | 1.05 ms | 1.03 ms | −2% | 3% / 1% |
| TOML load, dotted | 4.32 µs | 4.18 µs | −3% | 1% / 4% |
| TOML load, validated | 39.11 µs | 35.90 µs | −8% | 0% / 3% |
| TOML load, custom | 11.54 µs | 11.11 µs | −4% | 4% / 3% |
| TOML load, serialized | 24.43 µs | 23.15 µs | −5% | 3% / 4% |

## Notes

- **3.1.2 to 3.2.0-SNAPSHOT**: every benchmark takes as long as in 3.1.2 or less, from 13% faster
  to 7% slower; only three are slower at all, all custom (up to +7%, the YAML dump, within its 8%
  spread). Most dumps and loads are 4 to 9% faster, which is about the noise, so read them as "no
  slower". Allocation is within 4% of 3.1.2, except the validated loads, which allocate 3 to 10%
  less. The serialized config, whose values all have registered serializers, is 4 to 8% faster
  both ways, although a value's serializer is now looked for where its type is used and on its
  type's declaration before the registry: both are cached, per field and per class.
- **Annotation rules**: the validated config loads 7 to 13% faster than in 3.1.2 (JSON: 25.63
  against 29.52 µs) and allocates 3 to 10% less. The built-in `@Min`, `@Max`, `@OneOf` and
  `@Matches` are rules that work out their bound, allowed values or expression once and keep it,
  and each value is checked by one walk over its field's tree of rules.
- **Custom annotations**: the custom config, whose 14 options are each checked by a custom
  annotation, loads as fast with 3.2.0-SNAPSHOT's annotation rules as with 3.1.2's validators (−5
  to +2%), and allocates 0.6 KB (3%) more per load: each check gets an `AnnotationRuleContext`,
  where a 3.1.2 validator got the annotation, value, settings and field as arguments. Dumps don't
  check anything and take as long (−3 to +7%).
- **`@Serializer` against registered serializers**: the annotated config takes up to 4% longer than
  the serialized one in YAML and up to 19% longer elsewhere (JSON dump: 14.80 against 12.41 µs),
  and allocates 11 KB more per dump and 6 to 9 KB more per load. That is its 30 more values written
  by a serializer, not the annotation: each gets a `DataObject` and a `SerializationContext`, and a
  polymorphic record also a map with the discriminator, where a text is written as it is and a
  record field by field.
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
- **YAML dumping since 3.0.x** is slower than it was: 3.0.x wrote YAML with a hand-written writer
  that didn't quote and escape every value correctly, and 3.1.0 switched to SnakeYAML, which does.
  Dumps take 2.3 to 2.7 times as long as with `6207cbc` (3.0.4-SNAPSHOT, right after 3.0.3; flat
  3.44 µs, nested 11.19 µs, large 0.75 ms, from the 3.1.0 tag's `BENCHMARKS.md`), and what remains
  is mostly SnakeYAML's emitter working out how to quote and escape each value. Those numbers were
  measured with an earlier harness whose configs differ, and `6207cbc` wrote different output, so
  the comparison is rough.
- **Reflection** is read once per class: the fields of a config class and of the data types in it,
  their keys, annotations and comments, and the order a dump writes them in, are cached, so a dump
  or load only reads and sets values; a load reads the value a field holds only when it needs it.
  Each field keeps the tree of its annotated element types with the rules of each, so checking an
  element doesn't ask reflection for its annotations. Loading reads the maps a parser returns
  without wrapping and copying them once per level of nesting.
- **Scalars** are converted by a static method that a `switch` picks, which the JIT inlines, and a
  scalar field without a serializer is read without the `DataObject` and `SerializationContext`
  that a serializer takes. A number read into a whole-number field is converted directly, not
  through its text (Gson reads every number as a `BigDecimal`).
- **TOML** is written by `TomlValueWriter`, by hand, and builds the whole file before writing it:
  it dumps the nested, large and custom configs fastest of all formats.
- **JSON** loading takes 1.3 to 1.8 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up 24 to 43% of a load, the most in the serialized
  config, whose values all go through serializers.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON or faster: the validated
  config 29% faster and the large one 31% (0.50 against 0.72 ms), with 7% less output, as
  identifier keys are written without quotes; only the serialized config's dump takes 4% longer. It
  is read by Gson in lenient mode, whose parser is up to 22% slower than for JSON; loads are within
  12% of JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.5 to 1.8 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 2.95 against 1.70 µs dump,
  4.18 against 2.86 µs load), and allocate 55-119% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 3.08 against 2.38 µs). In YAML both
  take 1.3 times as long, mostly in SnakeYAML (its parser alone: 20.33 against 15.15 µs).
- **Big numbers in maps and lists** stay exact: Gson and Jackson's TOML parser read decimals as
  `BigDecimal`, which a `double` / `float` field converts with `doubleValue()` / `floatValue()`
  rather than through its text, and a whole-number field takes its whole part directly when it
  fits a `long`.
