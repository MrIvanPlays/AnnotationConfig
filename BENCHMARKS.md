# Benchmarks

Dump and load times of AnnotationConfig 3.2.0-SNAPSHOT (after `6d01705`), and a comparison with
3.1.2. Lower is better.

> **3.2.1** is about as fast as 3.2.0. It was only measured on a computer that was in use, so the numbers are too
> noisy for the tables: comparing the fastest run of each version, the 66 dumps and loads differ by 0.1% on
> average, and none by more than 8%, which is within the noise. A TOML flat load allocates about 12% (0.5 KB) more.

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
- 3.1.2 was built from its tag and measured in the same run as 3.2.0-SNAPSHOT (`6d01705`), with
  the two versions back to back in alternating order. Both write the same output for every config.
  The YAML dumps of 3.2.0-SNAPSHOT were measured later the same day, after `NodeEmitter#node` was put
  back into one method, and the loads after `UndoLog` was bound with a `ThreadLocal`, and so neither
  back to back with 3.1.2. The parsers, run again after the loads, were up to 8% faster than in the
  tables (JSON's), so changes of that size can be the machine's. Back to back, the JSON5 flat load
  takes 4% longer than with 3.1.2.
- Every benchmark ran twice, in two passes. Benchmarks whose passes differed by more than 10% ran
  twice more: the YAML custom dump of 3.1.2, the JSON5 dotted dump, the JSON large parser and the JSON5 custom
  parser. The tables show the median of all runs. How far the runs were apart is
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
  ([`benchmarks/Custom.java`](benchmarks/Custom.java)); both write the same text.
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
| Properties | 1.68 µs | 3.75 µs | 2.63 µs | 4.7 / 21.6 KB | 242 chars |
| YAML | 8.50 µs | 12.65 µs | 14.84 µs | 18.6 / 30.1 KB | 262 chars |
| JSON | 1.63 µs | 1.62 µs | 1.19 µs | 3.1 / 5.1 KB | 270 chars |
| JSON5 | 1.69 µs | 1.74 µs | 1.36 µs | 4.7 / 5.1 KB | 296 chars |
| TOML | 1.70 µs | 2.85 µs | 2.33 µs | 4.1 / 3.8 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 24.76 µs | 49.06 µs | 57.63 µs | 54.7 / 103.8 KB | 775 chars |
| JSON | 6.75 µs | 6.24 µs | 4.12 µs | 10.9 / 15.8 KB | 993 chars |
| JSON5 | 6.33 µs | 6.59 µs | 4.47 µs | 15.8 / 15.8 KB | 1,039 chars |
| TOML | 5.89 µs | 9.93 µs | 7.81 µs | 11.7 / 18.3 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 2.05 ms | 5.41 ms | 7.17 ms | 4.2 / 9.8 MB | 80,386 chars |
| JSON | 0.69 ms | 0.61 ms | 0.44 ms | 1.1 / 1.3 MB | 117,416 chars |
| JSON5 | 0.47 ms | 0.64 ms | 0.53 ms | 1.0 / 1.3 MB | 109,410 chars |
| TOML | 0.37 ms | 1.01 ms | 0.85 ms | 0.8 / 1.6 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 10.93 µs | 16.20 µs | 20.62 µs | 27.2 / 36.2 KB | 280 chars |
| JSON | 2.94 µs | 2.52 µs | 1.49 µs | 7.7 / 7.5 KB | 348 chars |
| JSON5 | 3.17 µs | 2.64 µs | 1.70 µs | 9.4 / 7.5 KB | 368 chars |
| TOML | 3.31 µs | 4.07 µs | 3.02 µs | 9.2 / 8.0 KB | 276 chars |

### Validated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 75.71 µs | 189.00 µs | 221.44 µs | 166.2 / 379.0 KB | 3,051 chars |
| JSON | 24.01 µs | 25.28 µs | 18.56 µs | 33.8 / 57.9 KB | 3,988 chars |
| JSON5 | 16.17 µs | 24.86 µs | 17.21 µs | 34.4 / 58.3 KB | 3,814 chars |
| TOML | 14.40 µs | 35.33 µs | 27.39 µs | 27.8 / 62.7 KB | 2,502 chars |

### Custom config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 33.42 µs | 62.71 µs | 77.63 µs | 69.4 / 139.2 KB | 1,350 chars |
| JSON | 8.96 µs | 8.63 µs | 6.55 µs | 11.3 / 24.6 KB | 1,540 chars |
| JSON5 | 6.42 µs | 8.53 µs | 7.10 µs | 17.0 / 24.2 KB | 1,512 chars |
| TOML | 5.12 µs | 10.84 µs | 9.22 µs | 8.5 / 16.0 KB | 1,006 chars |

### Serialized config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 52.98 µs | 76.80 µs | 99.54 µs | 101.1 / 173.0 KB | 2,442 chars |
| JSON | 13.70 µs | 12.37 µs | 6.97 µs | 26.9 / 35.7 KB | 2,975 chars |
| JSON5 | 14.02 µs | 13.33 µs | 7.93 µs | 32.8 / 35.6 KB | 2,934 chars |
| TOML | 10.93 µs | 23.80 µs | 18.39 µs | 30.2 / 45.2 KB | 2,272 chars |

### Annotated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 55.96 µs | 78.72 µs | — | 113.0 / 181.3 KB | 2,442 chars |
| JSON | 15.25 µs | 13.35 µs | — | 38.7 / 42.1 KB | 2,975 chars |
| JSON5 | 15.52 µs | 14.38 µs | — | 44.7 / 42.0 KB | 2,934 chars |
| TOML | 12.54 µs | 24.86 µs | — | 42.1 / 51.8 KB | 2,272 chars |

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

For example, the `.properties` load ran twice on 3.1.2. The runs took 3.54 and 3.81 µs, with a
median of 3.68 µs: a spread of (3.81 - 3.54) / 3.68 = 7%. The column shows both versions' spreads,
3.1.2 first.

Read a change against the spreads: a change larger than both is a real difference, while one about
as large as a spread or smaller can turn out otherwise when measured again. With two to four runs
per benchmark, a spread is a rough guide, not a confidence interval.

| Benchmark | 3.1.2 | 3.2.0-SNAPSHOT | Change | Spread (3.1.2 / 3.2.0-SNAPSHOT) |
|---|---|---|---|---|
| Properties dump, flat | 1.84 µs | 1.68 µs | −9% | 6% / 5% |
| Properties load, flat | 3.68 µs | 3.75 µs | +2% | 7% / 1% |
| YAML dump, flat | 8.95 µs | 8.50 µs | −5% | 3% / 3% |
| YAML dump, nested | 26.14 µs | 24.76 µs | −5% | 1% / 2% |
| YAML dump, large | 2.30 ms | 2.05 ms | −11% | 2% / 0% |
| YAML dump, dotted | 11.35 µs | 10.93 µs | −4% | 1% / 6% |
| YAML dump, validated | 78.98 µs | 75.71 µs | −4% | 0% / 1% |
| YAML dump, custom | 30.38 µs | 33.42 µs | +10% | 1% / 3% |
| YAML dump, serialized | 52.22 µs | 52.98 µs | +1% | 3% / 4% |
| YAML load, flat | 12.90 µs | 12.65 µs | −2% | 4% / 0% |
| YAML load, nested | 49.69 µs | 49.06 µs | −1% | 4% / 4% |
| YAML load, large | 5.30 ms | 5.41 ms | +2% | 0% / 4% |
| YAML load, dotted | 16.88 µs | 16.20 µs | −4% | 1% / 1% |
| YAML load, validated | 193.28 µs | 189.00 µs | −2% | 4% / 1% |
| YAML load, custom | 66.63 µs | 62.71 µs | −6% | 2% / 2% |
| YAML load, serialized | 80.32 µs | 76.80 µs | −4% | 4% / 1% |
| JSON dump, flat | 1.76 µs | 1.63 µs | −7% | 2% / 1% |
| JSON dump, nested | 6.69 µs | 6.75 µs | +1% | 2% / 1% |
| JSON dump, large | 0.74 ms | 0.69 ms | −7% | 3% / 9% |
| JSON dump, dotted | 3.09 µs | 2.94 µs | −5% | 4% / 2% |
| JSON dump, validated | 24.33 µs | 24.01 µs | −1% | 1% / 3% |
| JSON dump, custom | 8.87 µs | 8.96 µs | +1% | 2% / 0% |
| JSON dump, serialized | 13.16 µs | 13.70 µs | +4% | 5% / 1% |
| JSON load, flat | 1.60 µs | 1.62 µs | +1% | 4% / 3% |
| JSON load, nested | 6.30 µs | 6.24 µs | −1% | 5% / 5% |
| JSON load, large | 0.64 ms | 0.61 ms | −5% | 0% / 3% |
| JSON load, dotted | 2.55 µs | 2.52 µs | −1% | 2% / 3% |
| JSON load, validated | 30.07 µs | 25.28 µs | −16% | 7% / 2% |
| JSON load, custom | 9.66 µs | 8.63 µs | −11% | 1% / 5% |
| JSON load, serialized | 12.58 µs | 12.37 µs | −2% | 2% / 3% |
| JSON5 dump, flat | 1.90 µs | 1.69 µs | −11% | 5% / 1% |
| JSON5 dump, nested | 6.80 µs | 6.33 µs | −7% | 2% / 5% |
| JSON5 dump, large | 0.51 ms | 0.47 ms | −8% | 0% / 3% |
| JSON5 dump, dotted | 3.22 µs | 3.17 µs | −2% | 15% / 5% |
| JSON5 dump, validated | 16.91 µs | 16.17 µs | −4% | 2% / 1% |
| JSON5 dump, custom | 6.70 µs | 6.42 µs | −4% | 1% / 6% |
| JSON5 dump, serialized | 13.96 µs | 14.02 µs | ±0% | 0% / 1% |
| JSON5 load, flat | 1.78 µs | 1.74 µs | −2% | 2% / 1% |
| JSON5 load, nested | 6.77 µs | 6.59 µs | −3% | 2% / 4% |
| JSON5 load, large | 0.69 ms | 0.64 ms | −7% | 2% / 1% |
| JSON5 load, dotted | 2.78 µs | 2.64 µs | −5% | 1% / 1% |
| JSON5 load, validated | 28.32 µs | 24.86 µs | −12% | 2% / 3% |
| JSON5 load, custom | 9.81 µs | 8.53 µs | −13% | 2% / 1% |
| JSON5 load, serialized | 13.68 µs | 13.33 µs | −3% | 4% / 7% |
| TOML dump, flat | 1.84 µs | 1.70 µs | −8% | 1% / 3% |
| TOML dump, nested | 5.97 µs | 5.89 µs | −1% | 0% / 2% |
| TOML dump, large | 0.45 ms | 0.37 ms | −18% | 0% / 2% |
| TOML dump, dotted | 3.19 µs | 3.31 µs | +4% | 0% / 3% |
| TOML dump, validated | 15.41 µs | 14.40 µs | −7% | 1% / 1% |
| TOML dump, custom | 5.35 µs | 5.12 µs | −4% | 3% / 7% |
| TOML dump, serialized | 11.34 µs | 10.93 µs | −4% | 2% / 2% |
| TOML load, flat | 3.00 µs | 2.85 µs | −5% | 2% / 2% |
| TOML load, nested | 10.36 µs | 9.93 µs | −4% | 3% / 1% |
| TOML load, large | 1.07 ms | 1.01 ms | −6% | 1% / 1% |
| TOML load, dotted | 4.43 µs | 4.07 µs | −8% | 3% / 2% |
| TOML load, validated | 40.79 µs | 35.33 µs | −13% | 9% / 4% |
| TOML load, custom | 12.05 µs | 10.84 µs | −10% | 1% / 5% |
| TOML load, serialized | 24.55 µs | 23.80 µs | −3% | 1% / 2% |

## Notes

- **3.1.2 to 3.2.0-SNAPSHOT**: most benchmarks take about as long as in 3.1.2 or less, from 18%
  faster (the TOML large dump) to 10% slower (the YAML custom dump, 4% when both versions run back
  to back), which is about the noise. Dumps allocate less, up to 25% (the TOML large dump: 0.8
  against 1.1 MB), except for YAML's and the serialized config's, which are within 5% of 3.1.2.
  Loads allocate within 5% of 3.1.2, except for the validated ones of JSON, JSON5 and TOML, which
  allocate 9 to 10% less.
- **Rejected values**: a load remembers the values of the objects it fills, to set them back when the
  option is rejected. That costs a fixed part of every load, which only shows in the smallest configs,
  and about 0.1 µs per custom data type that a field holds, which no config here has.
- **Annotation rules**: the validated config loads 12 to 16% faster than in 3.1.2 (JSON: 25.28
  against 30.07 µs) and allocates 9 to 10% less, except in YAML, where it takes about as
  long. The built-in `@Min`, `@Max`, `@OneOf` and `@Matches` are rules that work out their bound,
  allowed values or expression once and keep it, and each value is checked by one walk over its
  field's tree of rules.
- **Custom annotations**: the custom config, whose 14 options are each checked by a custom
  annotation, loads 6 to 13% faster with 3.2.0-SNAPSHOT's annotation rules than with 3.1.2's
  validators, and allocates up to 3% more per load: each check gets an `AnnotationRuleContext`,
  where a 3.1.2 validator got the annotation, value, settings and field as arguments. Dumps don't
  check anything by default; `VALIDATE_BEFORE_DUMP` and YAML's `REJECT_DUPLICATE_KEYS` are off in
  every benchmark.
- **`@Serializer` against registered serializers**: the annotated config takes 3 to 15% longer than
  the serialized one (TOML dump: 12.54 against 10.93 µs), and allocates 12 KB more per dump and 6
  to 8 KB more per load. It has 30 more values written by a serializer: each gets a `DataObject`
  and a `SerializationContext`, and a polymorphic record also a map with the discriminator, where
  a text is written as it is and a record field by field.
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
  Dumps take 2.2 to 2.7 times as long as with `6207cbc` (3.0.4-SNAPSHOT, right after 3.0.3; flat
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
- **JSON** loading takes 1.3 to 1.8 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up 24 to 44% of a load, the most in the serialized
  config, whose values all go through serializers.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON or faster: the validated
  config 33% faster, the custom one 28% and the large one 32% (0.47 against 0.69 ms), with 7% less output
  for the large one, as identifier keys are written without quotes; the flat, dotted and serialized
  dumps take 2 to 8% longer. It is read by Gson in lenient mode, whose parser is up to 20% slower than for
  JSON; loads take up to 8% longer than JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.4 to 1.9 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 3.31 against 1.70 µs dump,
  4.07 against 2.85 µs load), and allocate 47-149% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 3.02 against 2.33 µs). In YAML they
  take 1.3 times as long, mostly in SnakeYAML (its parser alone: 20.62 against 14.84 µs).
- **Big numbers in maps and lists** stay exact: Gson and Jackson's TOML parser read decimals as
  `BigDecimal`, which a `double` / `float` field converts with `doubleValue()` / `floatValue()`
  rather than through its text, and a whole-number field takes its whole part directly when it
  fits a `long`.
