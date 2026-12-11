# Benchmarks

Dump and load times of AnnotationConfig 3.1.2-SNAPSHOT (dumps at commit `595208e`, loads
at the commit after it, the parser times after `c3c4903`, the validated config after `feb82f9`,
the JSON dumps after `e8ecda8`, the JSON5 dumps after `1dc95ea`), and a comparison with 3.1.1.
Lower is better.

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
- Every benchmark ran twice, in two passes. Benchmarks whose passes differed by more than 10% ran
  twice more; the tables show the median of all runs. How far the runs were apart is the
  comparison's spread (see [Compared with 3.1.1](#compared-with-311)).
- 3.1.1 was built from its tag and measured in the same run as 3.1.2-SNAPSHOT (after `c3c4903`),
  with the two versions back to back in alternating order. Both write the same output for every
  config. 3.1.1's loads were measured again in a later run (four runs each, `.properties` two),
  whose numbers the comparison uses.
- The dumps of 3.1.2-SNAPSHOT were measured again later, at `595208e`, and its loads later still,
  at the commit after it, with the same harness on the same machine, two runs each; no two were
  more than 10% apart but the JSON5 dotted load's, which ran four times. The parser benchmarks,
  which run only the format libraries, are from the first run.
- The validated config was added later, after `feb82f9`, and measured in a run of its own: both
  versions back to back in alternating order, two runs each, none more than 10% apart.
- The JSON dumps of 3.1.2-SNAPSHOT were measured again later still, after `e8ecda8`, and the
  JSON5 dumps after `1dc95ea`, two runs each, none more than 10% apart.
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

`.properties` only supports flat options, so it is only measured with the flat config.

## Results

### Flat config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| Properties | 1.80 µs | 3.49 µs | 2.59 µs | 5.5 / 21.5 KB | 242 chars |
| YAML | 8.47 µs | 12.79 µs | 14.16 µs | 19.6 / 30.0 KB | 262 chars |
| JSON | 1.82 µs | 1.56 µs | 1.11 µs | 4.0 / 4.9 KB | 270 chars |
| JSON5 | 1.81 µs | 1.66 µs | 1.24 µs | 5.6 / 4.9 KB | 296 chars |
| TOML | 1.81 µs | 2.88 µs | 2.33 µs | 5.0 / 3.6 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 24.87 µs | 47.42 µs | 55.73 µs | 55.9 / 100.1 KB | 775 chars |
| JSON | 7.03 µs | 6.32 µs | 3.78 µs | 12.3 / 15.7 KB | 993 chars |
| JSON5 | 6.28 µs | 6.51 µs | 4.37 µs | 17.6 / 15.7 KB | 1,039 chars |
| TOML | 5.59 µs | 9.98 µs | 7.35 µs | 14.1 / 17.9 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 2.05 ms | 5.18 ms | 7.34 ms | 4.5 / 9.8 MB | 80,386 chars |
| JSON | 0.74 ms | 0.63 ms | 0.45 ms | 1.4 / 1.3 MB | 117,416 chars |
| JSON5 | 0.51 ms | 0.65 ms | 0.49 ms | 1.3 / 1.3 MB | 109,410 chars |
| TOML | 0.37 ms | 1.02 ms | 0.82 ms | 1.1 / 1.6 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 11.04 µs | 16.48 µs | 19.44 µs | 27.7 / 36.0 KB | 280 chars |
| JSON | 3.15 µs | 2.50 µs | 1.46 µs | 8.6 / 7.6 KB | 348 chars |
| JSON5 | 3.13 µs | 2.73 µs | 1.55 µs | 10.2 / 7.7 KB | 368 chars |
| TOML | 2.99 µs | 4.19 µs | 2.93 µs | 10.2 / 7.9 KB | 276 chars |

### Validated config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 75.68 µs | 195.35 µs | 225.43 µs | 169.3 / 386.3 KB | 3,051 chars |
| JSON | 25.03 µs | 29.38 µs | 18.17 µs | 40.3 / 65.1 KB | 3,988 chars |
| JSON5 | 16.73 µs | 29.82 µs | 16.87 µs | 40.9 / 65.0 KB | 3,814 chars |
| TOML | 14.58 µs | 39.74 µs | 27.47 µs | 34.3 / 68.9 KB | 2,502 chars |

## Compared with 3.1.1

**Change** is the 3.1.2-SNAPSHOT time relative to the 3.1.1 time (`3.1.2 / 3.1.1 - 1`), computed
from the rounded numbers the table shows.

**Spread** is how far the runs of one version were apart: every benchmark ran at least twice per
version, each run in its own JVM and giving one median time, and the spread is the range of those
times relative to their median:

```
spread = (slowest run - fastest run) / median of the runs
```

For example, JSON's large load ran four times on 3.1.1, as its first two passes were more than 10%
apart. The runs took 0.755 to 0.846 ms, with a median of 0.785 ms: a spread of
(0.846 - 0.755) / 0.785 = 12%. The column shows both versions' spreads, 3.1.1 first.

Read a change against the spreads: a change larger than both is a real difference, while one about
as large as a spread or smaller can turn out otherwise when measured again. With two to four runs
per benchmark, a spread is a rough guide, not a confidence interval.

| Benchmark | 3.1.1 | 3.1.2-SNAPSHOT | Change | Spread (3.1.1 / 3.1.2-SNAPSHOT) |
|---|---|---|---|---|
| Properties dump, flat | 1.74 µs | 1.80 µs | +3% | 1% / 1% |
| Properties load, flat | 3.88 µs | 3.49 µs | −10% | 7% / 1% |
| YAML dump, flat | 14.05 µs | 8.47 µs | −40% | 3% / 0% |
| YAML dump, nested | 49.62 µs | 24.87 µs | −50% | 3% / 2% |
| YAML dump, large | 4.95 ms | 2.05 ms | −59% | 4% / 3% |
| YAML dump, dotted | 18.21 µs | 11.04 µs | −39% | 3% / 6% |
| YAML dump, validated | 169.33 µs | 75.68 µs | −55% | 4% / 4% |
| YAML load, flat | 15.22 µs | 12.79 µs | −16% | 2% / 2% |
| YAML load, nested | 61.43 µs | 47.42 µs | −23% | 1% / 1% |
| YAML load, large | 7.51 ms | 5.18 ms | −31% | 9% / 2% |
| YAML load, dotted | 20.98 µs | 16.48 µs | −21% | 2% / 1% |
| YAML load, validated | 269.59 µs | 195.35 µs | −28% | 3% / 0% |
| JSON dump, flat | 1.91 µs | 1.82 µs | −5% | 9% / 1% |
| JSON dump, nested | 7.07 µs | 7.03 µs | −1% | 3% / 7% |
| JSON dump, large | 0.80 ms | 0.74 ms | −8% | 7% / 0% |
| JSON dump, dotted | 3.02 µs | 3.15 µs | +4% | 0% / 5% |
| JSON dump, validated | 27.26 µs | 25.03 µs | −8% | 2% / 2% |
| JSON load, flat | 2.04 µs | 1.56 µs | −24% | 0% / 2% |
| JSON load, nested | 7.22 µs | 6.32 µs | −12% | 1% / 2% |
| JSON load, large | 0.79 ms | 0.63 ms | −20% | 12% / 4% |
| JSON load, dotted | 2.73 µs | 2.50 µs | −8% | 3% / 4% |
| JSON load, validated | 54.55 µs | 29.38 µs | −46% | 1% / 7% |
| JSON5 dump, flat | 1.89 µs | 1.81 µs | −4% | 2% / 2% |
| JSON5 dump, nested | 7.09 µs | 6.28 µs | −11% | 1% / 4% |
| JSON5 dump, large | 0.64 ms | 0.51 ms | −20% | 9% / 5% |
| JSON5 dump, dotted | 3.23 µs | 3.13 µs | −3% | 3% / 2% |
| JSON5 dump, validated | 20.76 µs | 16.73 µs | −19% | 2% / 0% |
| JSON5 load, flat | 2.12 µs | 1.66 µs | −22% | 1% / 0% |
| JSON5 load, nested | 7.89 µs | 6.51 µs | −17% | 3% / 1% |
| JSON5 load, large | 0.81 ms | 0.65 ms | −20% | 1% / 7% |
| JSON5 load, dotted | 3.05 µs | 2.73 µs | −10% | 1% / 15% |
| JSON5 load, validated | 53.61 µs | 29.82 µs | −44% | 2% / 2% |
| TOML dump, flat | 1.78 µs | 1.81 µs | +2% | 0% / 0% |
| TOML dump, nested | 5.65 µs | 5.59 µs | −1% | 1% / 5% |
| TOML dump, large | 0.43 ms | 0.37 ms | −14% | 1% / 1% |
| TOML dump, dotted | 3.00 µs | 2.99 µs | ±0% | 0% / 1% |
| TOML dump, validated | 14.98 µs | 14.58 µs | −3% | 1% / 2% |
| TOML load, flat | 3.06 µs | 2.88 µs | −6% | 6% / 1% |
| TOML load, nested | 10.53 µs | 9.98 µs | −5% | 1% / 2% |
| TOML load, large | 1.14 ms | 1.02 ms | −11% | 6% / 5% |
| TOML load, dotted | 4.33 µs | 4.19 µs | −3% | 5% / 5% |
| TOML load, validated | 63.07 µs | 39.74 µs | −37% | 1% / 3% |

## Notes

- **3.1.1 to 3.1.2-SNAPSHOT**: YAML dumps take 39 to 59% less time and allocate 30 to 48% less
  (the large config: 4.5 against 8.8 MB). YAML loads take 16 to 31% less time and allocate 11 to
  20% less (the large config: 9.8 against 12.1 MB). JSON loads take 8 to 24% less time and JSON5
  loads 10 to 22% less, and both allocate 3 to 24% less (the large config: 1.3 against 1.7 MB).
  TOML loads take 3 to 11% less time and allocate 1 to 15% less, and the `.properties` load 10%
  less time. JSON dumps allocate 12 to 30% less (the large config: 1.4 against 2.0 MB), and the
  nested and large configs' dumps 12 to 21% less in JSON5 and TOML. JSON5's nested and large
  configs' dumps take 11 and 20% less time, and TOML's large config's 14% less. Every other dump
  is within 8% of 3.1.1, inside the noise.
- **Where the JSON, JSON5 and TOML gains come from**: a number read into a whole-number field is
  converted directly, not through its text (Gson reads every number as a `BigDecimal`); a scalar
  is converted by a static method that a `switch` picks, not by a lambda behind one
  `Function#apply`, which the JIT couldn't inline; a scalar field without a registered serializer
  is read without the `DataObject` and `SerializationContext` that the default serializer takes,
  which the JIT didn't leave out for the fields of objects in a config (the nested and large
  configs' loads allocate 9 to 18% less for it); the
  default serializer builds the maps of the objects it writes once, where they were wrapped in a
  `DataObject` and copied out of it again at every level; and a serializer lookup hashes a generic
  type such as `List<String>` only if a serializer is registered for its class (`List`). Gson
  writes JSON through a `StringBuilderWriter` sized to the previous output, which it copies in
  chunks, where its `toJson(Object)` copied the text into a growing `StringBuilder` one character
  at a time, and the final line break no longer copies the whole text once more. JSON5 indents a
  line by filling in its spaces (`StringBuilder#repeat(int,int)`), where repeating a two-space
  string set up a doubling copy for every line. The
  benchmarks of the other formats register no serializer; TOML registers its `java.time` ones on
  first use, so its numbers show lookups with serializers registered, as most applications have
  them.
- **Validated values, enums and records**: the validated config's loads take 37 to 46% less time
  than in 3.1.1 in JSON, JSON5 and TOML and 28% less in YAML, and allocate 37 to 42% less (YAML
  22%). Each field keeps the tree of its annotated element types, with the bounds, `@OneOf` values
  and `@Matches` expression of each, so checking an element no longer asks reflection for its
  annotations or builds the text naming it (`scores[3]`) unless the check fails. The constants of
  an enum are looked up once per enum, not copied for every value, and a record is created from
  its values in constructor order without a map of them by name. Its dumps allocate 16 to 30% less
  in JSON, JSON5 and TOML (YAML's 45% less is the emitter's, see below) and take as long as in
  3.1.1, but JSON5's, which takes 19% less time for its indentation (see above).
- **YAML** is the slowest format both ways, and its time is mostly SnakeYAML's. Loading with the
  default `Yaml` instance reads the values straight from SnakeYAML's parser events, so it takes
  less time than the parser benchmark, `Yaml#load`: that also builds a node tree with SnakeYAML's
  composer and walks it with its constructor, tracking every node for anchors and recursion. Its
  scanner and parser are most of a load; scalars still get their type from SnakeYAML's regular
  expressions. A `Yaml` passed through `YAML_INSTANCE` still loads through the composer and
  constructor, as do the rare documents the event reader leaves to them (such as a tag on a list
  or map, or a list or map as a key); those are parsed twice. Dumping builds a SnakeYAML node
  tree and, for the default `Yaml` instance, gives its events straight to SnakeYAML's emitter,
  which handles quoting, escaping and indentation correctly. SnakeYAML's serializer, which 3.1.1
  went through, walked the tree a second time looking for nodes to anchor and resolved every
  scalar's tag with regular expressions; the emitter is now about three quarters of a dump. A
  `Yaml` passed through `YAML_INSTANCE` still goes through the serializer, as its options and
  resolver may differ.
- **YAML dumping since 3.0.x** is still slower than it was. 3.0.x wrote YAML with a hand-written
  writer that didn't quote and escape every value correctly; 3.1.0 switched to SnakeYAML, which
  does, and made dumps 4.0 to 7.1 times slower than `6207cbc` (3.0.4-SNAPSHOT, right after 3.0.3;
  flat 3.44 µs, nested 11.19 µs, large 0.75 ms, from the 3.1.0 tag's `BENCHMARKS.md`). Going
  straight to the emitter halved that: dumps are now 2.2 to 2.7 times slower than `6207cbc`. That
  is about as far as it goes with correct escaping, as what remains is mostly SnakeYAML's emitter
  working out how to quote and escape each value. Those numbers were measured with an earlier
  harness whose configs differ, and `6207cbc` wrote different output, so the comparison is rough.
  Loading was as fast in 3.1.1 as in 3.0.x, and is now faster.
- **Reflection** is read once per class: the fields of a config class and of the data types in it,
  their keys, annotations and comments are cached, so a dump or load only reads and sets values;
  a load reads the value a field holds only when its serializer asks for it.
  Loading reads the maps a parser returns without wrapping and copying them once per level of
  nesting.
- **TOML** is written by `TomlValueWriter`, by hand, and builds the whole file before writing it:
  it dumps the nested and large configs fastest of all formats.
- **JSON** loading takes 1.4 to 1.7 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up 29 to 42% of a load.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON or faster: the nested
  config 11% faster, the validated one 33% and the large one 31% (0.51 against 0.74 ms), with 7%
  less output, as identifier keys are written without quotes. It is
  read by Gson in lenient mode, whose parser is 6 to 16% slower than for JSON; loads are within 9%
  of JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.4 to 1.7 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 2.99 against 1.81 µs dump,
  4.19 against 2.88 µs load), and allocate 55-119% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 2.93 against 2.33 µs). In YAML both
  take 1.3 times as long, mostly in SnakeYAML (its parser alone: 19.44 against 14.16 µs).
- **Big numbers in maps and lists** are kept exact instead of being turned into `double` and `int`.
  Gson and Jackson's TOML parser read decimals as `BigDecimal`; for `double` / `float` fields it is
  converted with `doubleValue()` / `floatValue()` rather than through its text, and for a
  whole-number field its whole part is taken directly when it fits a `long`.
