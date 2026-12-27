# Benchmarks

Dump and load times of AnnotationConfig 3.2.0-SNAPSHOT (after `60aa0ee`), and a comparison with
3.1.2. Lower is better.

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
- The dumps and loads of 3.2.0-SNAPSHOT were all measured again after `60aa0ee`, on another day than
  3.1.2 and so not back to back with it; the loads with the change to `ConfigLoader` that follows it,
  which remembers fewer fields to set back. The 3.1.2 and parser numbers are the earlier ones, as
  nothing changed the format libraries; those of the custom config were measured after `63d7a00`. The
  YAML, JSON and TOML parsers, run again as a check before and after, took from 9% less to 6% more
  than their earlier numbers, so changes of that size can be the machine's.
- Every benchmark ran twice, in two passes. Benchmarks whose passes differed by more than 10% ran
  twice more: in the first run the JSON5 large dump and parser, the JSON5 nested load, the YAML
  large dump and nested parser, and the `.properties` load; after `63d7a00` the JSON5 custom
  parser; after `60aa0ee` the YAML dotted dump and large load, the JSON custom load and the TOML
  validated load.
  The tables show the median of all runs. How far the runs were apart is
  the comparison's spread (see [Compared with 3.1.2](#compared-with-312)).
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
| Properties | 1.75 µs | 3.52 µs | 2.71 µs | 4.7 / 21.6 KB | 242 chars |
| YAML | 8.43 µs | 13.13 µs | 15.15 µs | 18.6 / 30.1 KB | 262 chars |
| JSON | 1.63 µs | 1.79 µs | 1.17 µs | 3.1 / 5.1 KB | 270 chars |
| JSON5 | 1.65 µs | 2.01 µs | 1.29 µs | 4.8 / 5.5 KB | 296 chars |
| TOML | 1.66 µs | 3.03 µs | 2.38 µs | 4.1 / 3.8 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 25.80 µs | 50.67 µs | 59.26 µs | 55.0 / 100.7 KB | 775 chars |
| JSON | 6.41 µs | 6.45 µs | 3.97 µs | 10.9 / 15.8 KB | 993 chars |
| JSON5 | 6.16 µs | 6.87 µs | 4.84 µs | 15.8 / 16.0 KB | 1,039 chars |
| TOML | 5.68 µs | 10.55 µs | 7.82 µs | 11.7 / 18.7 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 1.97 ms | 5.45 ms | 7.02 ms | 4.2 / 9.8 MB | 80,386 chars |
| JSON | 0.64 ms | 0.65 ms | 0.45 ms | 1.1 / 1.3 MB | 117,416 chars |
| JSON5 | 0.43 ms | 0.68 ms | 0.54 ms | 1.0 / 1.3 MB | 109,410 chars |
| TOML | 0.36 ms | 1.04 ms | 0.86 ms | 0.8 / 1.6 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 11.20 µs | 16.58 µs | 20.33 µs | 28.9 / 36.2 KB | 280 chars |
| JSON | 2.79 µs | 2.67 µs | 1.51 µs | 7.7 / 7.5 KB | 348 chars |
| JSON5 | 3.05 µs | 2.77 µs | 1.73 µs | 9.4 / 7.5 KB | 368 chars |
| TOML | 3.01 µs | 4.29 µs | 3.08 µs | 9.1 / 8.0 KB | 276 chars |

### Validated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 80.42 µs | 192.01 µs | 228.45 µs | 165.2 / 384.9 KB | 3,051 chars |
| JSON | 23.70 µs | 26.30 µs | 17.51 µs | 33.9 / 58.8 KB | 3,988 chars |
| JSON5 | 16.33 µs | 25.75 µs | 16.95 µs | 34.4 / 58.4 KB | 3,814 chars |
| TOML | 13.95 µs | 38.05 µs | 28.28 µs | 27.8 / 62.8 KB | 2,502 chars |

### Custom config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 30.15 µs | 65.72 µs | 76.32 µs | 68.6 / 141.7 KB | 1,350 chars |
| JSON | 8.61 µs | 9.26 µs | 6.48 µs | 11.3 / 24.2 KB | 1,540 chars |
| JSON5 | 6.39 µs | 9.59 µs | 6.80 µs | 17.0 / 24.1 KB | 1,512 chars |
| TOML | 5.02 µs | 11.24 µs | 8.73 µs | 8.5 / 16.0 KB | 1,006 chars |

### Serialized config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 54.62 µs | 84.61 µs | 99.06 µs | 101.8 / 176.6 KB | 2,442 chars |
| JSON | 13.17 µs | 12.87 µs | 6.84 µs | 26.8 / 35.7 KB | 2,975 chars |
| JSON5 | 13.37 µs | 13.67 µs | 8.12 µs | 32.8 / 35.6 KB | 2,934 chars |
| TOML | 10.90 µs | 25.14 µs | 18.24 µs | 30.2 / 45.2 KB | 2,272 chars |

### Annotated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 55.53 µs | 82.09 µs | — | 113.8 / 181.3 KB | 2,442 chars |
| JSON | 14.94 µs | 13.83 µs | — | 38.7 / 42.0 KB | 2,975 chars |
| JSON5 | 15.92 µs | 14.65 µs | — | 44.7 / 42.1 KB | 2,934 chars |
| TOML | 12.22 µs | 26.31 µs | — | 42.0 / 51.7 KB | 2,272 chars |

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
| Properties dump, flat | 1.91 µs | 1.75 µs | −8% | 2% / 5% |
| Properties load, flat | 3.79 µs | 3.52 µs | −7% | 11% / 6% |
| YAML dump, flat | 9.00 µs | 8.43 µs | −6% | 2% / 0% |
| YAML dump, nested | 25.97 µs | 25.80 µs | −1% | 1% / 1% |
| YAML dump, large | 2.15 ms | 1.97 ms | −8% | 10% / 4% |
| YAML dump, dotted | 11.48 µs | 11.20 µs | −2% | 2% / 17% |
| YAML dump, validated | 75.81 µs | 80.42 µs | +6% | 3% / 2% |
| YAML dump, custom | 31.39 µs | 30.15 µs | −4% | 0% / 0% |
| YAML dump, serialized | 52.57 µs | 54.62 µs | +4% | 1% / 1% |
| YAML load, flat | 13.35 µs | 13.13 µs | −2% | 0% / 2% |
| YAML load, nested | 50.88 µs | 50.67 µs | ±0% | 4% / 2% |
| YAML load, large | 5.56 ms | 5.45 ms | −2% | 5% / 11% |
| YAML load, dotted | 17.07 µs | 16.58 µs | −3% | 1% / 6% |
| YAML load, validated | 199.70 µs | 192.01 µs | −4% | 7% / 0% |
| YAML load, custom | 63.56 µs | 65.72 µs | +3% | 1% / 3% |
| YAML load, serialized | 80.41 µs | 84.61 µs | +5% | 2% / 3% |
| JSON dump, flat | 1.86 µs | 1.63 µs | −12% | 7% / 6% |
| JSON dump, nested | 6.86 µs | 6.41 µs | −7% | 3% / 2% |
| JSON dump, large | 0.75 ms | 0.64 ms | −15% | 4% / 3% |
| JSON dump, dotted | 3.16 µs | 2.79 µs | −12% | 3% / 4% |
| JSON dump, validated | 24.83 µs | 23.70 µs | −5% | 2% / 1% |
| JSON dump, custom | 8.70 µs | 8.61 µs | −1% | 9% / 1% |
| JSON dump, serialized | 13.05 µs | 13.17 µs | +1% | 1% / 3% |
| JSON load, flat | 1.70 µs | 1.79 µs | +5% | 1% / 8% |
| JSON load, nested | 6.37 µs | 6.45 µs | +1% | 5% / 4% |
| JSON load, large | 0.64 ms | 0.65 ms | +2% | 2% / 3% |
| JSON load, dotted | 2.54 µs | 2.67 µs | +5% | 5% / 4% |
| JSON load, validated | 29.52 µs | 26.30 µs | −11% | 5% / 3% |
| JSON load, custom | 9.75 µs | 9.26 µs | −5% | 10% / 14% |
| JSON load, serialized | 12.93 µs | 12.87 µs | ±0% | 0% / 2% |
| JSON5 dump, flat | 1.89 µs | 1.65 µs | −13% | 1% / 0% |
| JSON5 dump, nested | 6.93 µs | 6.16 µs | −11% | 7% / 1% |
| JSON5 dump, large | 0.52 ms | 0.43 ms | −17% | 10% / 1% |
| JSON5 dump, dotted | 3.25 µs | 3.05 µs | −6% | 1% / 2% |
| JSON5 dump, validated | 17.18 µs | 16.33 µs | −5% | 2% / 4% |
| JSON5 dump, custom | 6.37 µs | 6.39 µs | ±0% | 7% / 1% |
| JSON5 dump, serialized | 13.74 µs | 13.37 µs | −3% | 2% / 2% |
| JSON5 load, flat | 1.76 µs | 2.01 µs | +14% | 1% / 1% |
| JSON5 load, nested | 7.14 µs | 6.87 µs | −4% | 3% / 1% |
| JSON5 load, large | 0.68 ms | 0.68 ms | ±0% | 4% / 5% |
| JSON5 load, dotted | 2.78 µs | 2.77 µs | ±0% | 1% / 6% |
| JSON5 load, validated | 28.38 µs | 25.75 µs | −9% | 2% / 2% |
| JSON5 load, custom | 9.51 µs | 9.59 µs | +1% | 8% / 8% |
| JSON5 load, serialized | 13.53 µs | 13.67 µs | +1% | 3% / 0% |
| TOML dump, flat | 1.82 µs | 1.66 µs | −9% | 3% / 5% |
| TOML dump, nested | 5.85 µs | 5.68 µs | −3% | 2% / 5% |
| TOML dump, large | 0.39 ms | 0.36 ms | −8% | 5% / 2% |
| TOML dump, dotted | 3.10 µs | 3.01 µs | −3% | 3% / 6% |
| TOML dump, validated | 13.95 µs | 13.95 µs | ±0% | 2% / 2% |
| TOML dump, custom | 4.37 µs | 5.02 µs | +15% | 4% / 1% |
| TOML dump, serialized | 10.77 µs | 10.90 µs | +1% | 0% / 0% |
| TOML load, flat | 3.21 µs | 3.03 µs | −6% | 6% / 1% |
| TOML load, nested | 10.27 µs | 10.55 µs | +3% | 0% / 1% |
| TOML load, large | 1.05 ms | 1.04 ms | −1% | 3% / 2% |
| TOML load, dotted | 4.32 µs | 4.29 µs | −1% | 1% / 1% |
| TOML load, validated | 39.11 µs | 38.05 µs | −3% | 0% / 14% |
| TOML load, custom | 11.54 µs | 11.24 µs | −3% | 4% / 1% |
| TOML load, serialized | 24.43 µs | 25.14 µs | +3% | 3% / 1% |

## Notes

- **3.1.2 to 3.2.0-SNAPSHOT**: most benchmarks take about as long as in 3.1.2 or less, from 17%
  faster (the JSON5 large dump) to 6% slower, which is within the noise. Two are more than 10%
  slower: the JSON5 flat load (+14%, 0.25 µs) and the TOML custom dump (+15%, 0.65 µs). Dumps
  allocate less, up to 25% (the TOML large dump: 0.8 against 1.1 MB), except for YAML's and the
  serialized config's, which are within 5% of 3.1.2. Loads allocate within 5% of 3.1.2, except for the
  validated ones of JSON, JSON5 and TOML, which allocate 9 to 10% less, and the flat ones of TOML and
  JSON5, which allocate 7 and 12% more.
- **Rejected values**: a load remembers the values of the objects it fills, to set them back when the
  option is rejected. That costs a fixed part of every load, which only shows in the smallest configs,
  and about 0.1 µs per custom data type that a field holds, which no config here has.
- **Annotation rules**: the validated config loads 3 to 11% faster than in 3.1.2 (JSON: 26.30
  against 29.52 µs) and allocates up to 10% less. The built-in `@Min`, `@Max`, `@OneOf` and
  `@Matches` are rules that work out their bound, allowed values or expression once and keep it,
  and each value is checked by one walk over its field's tree of rules.
- **Custom annotations**: the custom config, whose 14 options are each checked by a custom
  annotation, loads as fast with 3.2.0-SNAPSHOT's annotation rules as with 3.1.2's validators
  (−5 to +3%), and allocates 1 to 3% more per load:
  each check gets an `AnnotationRuleContext`, where a 3.1.2 validator got the annotation, value,
  settings and field as arguments. Dumps don't check anything by default; `VALIDATE_BEFORE_DUMP` and
  YAML's `REJECT_DUPLICATE_KEYS` are off in every benchmark.
- **`@Serializer` against registered serializers**: the annotated config takes as long as the
  serialized one in YAML and 5 to 19% longer elsewhere (JSON5 dump: 15.92
  against 13.37 µs), and allocates 12 KB more per dump and 5 to 7 KB more per load. It has
  30 more values written by a serializer: each gets a `DataObject`
  and a `SerializationContext`, and a polymorphic record also a map with the
  discriminator, where a text is written as it is and a record field by field.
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
  Dumps take 2.3 to 2.6 times as long as with `6207cbc` (3.0.4-SNAPSHOT, right after 3.0.3; flat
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
  it dumps every config but the flat and dotted ones fastest of all formats.
- **JSON** loading takes 1.4 to 1.9 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up 30 to 47% of a load, the most in the serialized
  config, whose values all go through serializers.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON or faster: the validated
  config 31% faster, the custom one 26% and the large one 33% (0.43 against 0.64 ms), with 7% less output
  for the large one, as identifier keys are written without quotes; the flat, dotted and serialized
  dumps take 1 to 9% longer. It is read by Gson in lenient mode, whose parser is up to 22% slower than for
  JSON; loads take up to 12% longer than JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.4 to 1.8 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 3.01 against 1.66 µs dump,
  4.29 against 3.03 µs load), and allocate 36-149% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 3.08 against 2.38 µs). In YAML they
  take 1.3 times as long, mostly in SnakeYAML (its parser alone: 20.33 against 15.15 µs).
- **Big numbers in maps and lists** stay exact: Gson and Jackson's TOML parser read decimals as
  `BigDecimal`, which a `double` / `float` field converts with `doubleValue()` / `floatValue()`
  rather than through its text, and a whole-number field takes its whole part directly when it
  fits a `long`.
