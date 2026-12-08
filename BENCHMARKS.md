# Benchmarks

Dump and load times of AnnotationConfig 3.1.2-SNAPSHOT (the working tree after commit `c3c4903`;
load times after `b2eb3f5`), and a comparison with 3.1.1. Lower is better.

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
- 3.1.1 was built from its tag and measured in the same run as 3.1.2-SNAPSHOT, with the two
  versions back to back in alternating order. Both write the same output for every config. The
  load times of 3.1.2-SNAPSHOT were measured again later, with the same harness on the same
  machine, four runs each (`.properties` two), and are compared with 3.1.1's numbers from that
  run. Their allocation is from the earlier measurement of each load (YAML's after `aba46f3`).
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

`.properties` only supports flat options, so it is only measured with the flat config.

## Results

### Flat config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| Properties | 1.79 µs | 3.68 µs | 2.59 µs | 5.5 / 21.6 KB | 242 chars |
| YAML | 8.38 µs | 13.25 µs | 14.16 µs | 19.6 / 30.0 KB | 262 chars |
| JSON | 1.81 µs | 1.96 µs | 1.11 µs | 4.6 / 5.2 KB | 270 chars |
| JSON5 | 1.86 µs | 2.10 µs | 1.24 µs | 5.6 / 5.2 KB | 296 chars |
| TOML | 1.72 µs | 3.16 µs | 2.33 µs | 5.0 / 3.7 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 24.40 µs | 51.18 µs | 55.73 µs | 58.1 / 105.2 KB | 775 chars |
| JSON | 7.18 µs | 6.96 µs | 3.78 µs | 17.1 / 18.5 KB | 993 chars |
| JSON5 | 7.10 µs | 7.60 µs | 4.37 µs | 20.0 / 18.5 KB | 1,039 chars |
| TOML | 5.80 µs | 10.52 µs | 7.35 µs | 16.2 / 20.0 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 2.06 ms | 5.52 ms | 7.34 ms | 4.8 / 10.1 MB | 80,386 chars |
| JSON | 0.83 ms | 0.79 ms | 0.45 ms | 2.0 / 1.7 MB | 117,416 chars |
| JSON5 | 0.62 ms | 0.82 ms | 0.49 ms | 1.6 / 1.6 MB | 109,410 chars |
| TOML | 0.44 ms | 1.12 ms | 0.82 ms | 1.4 / 1.9 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 10.68 µs | 16.71 µs | 19.44 µs | 27.7 / 36.1 KB | 280 chars |
| JSON | 3.11 µs | 2.76 µs | 1.46 µs | 9.8 / 7.9 KB | 348 chars |
| JSON5 | 3.23 µs | 3.07 µs | 1.55 µs | 10.2 / 7.9 KB | 368 chars |
| TOML | 2.97 µs | 4.29 µs | 2.93 µs | 10.2 / 7.9 KB | 276 chars |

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
| Properties dump, flat | 1.74 µs | 1.79 µs | +3% | 1% / 1% |
| Properties load, flat | 3.88 µs | 3.68 µs | −5% | 7% / 3% |
| YAML dump, flat | 14.05 µs | 8.38 µs | −40% | 3% / 1% |
| YAML dump, nested | 49.62 µs | 24.40 µs | −51% | 3% / 5% |
| YAML dump, large | 4.95 ms | 2.06 ms | −58% | 4% / 2% |
| YAML dump, dotted | 18.21 µs | 10.68 µs | −41% | 3% / 7% |
| YAML load, flat | 15.22 µs | 13.25 µs | −13% | 2% / 31% |
| YAML load, nested | 61.43 µs | 51.18 µs | −17% | 1% / 11% |
| YAML load, large | 7.51 ms | 5.52 ms | −26% | 9% / 3% |
| YAML load, dotted | 20.98 µs | 16.71 µs | −20% | 2% / 3% |
| JSON dump, flat | 1.91 µs | 1.81 µs | −5% | 9% / 7% |
| JSON dump, nested | 7.07 µs | 7.18 µs | +2% | 3% / 2% |
| JSON dump, large | 0.80 ms | 0.83 ms | +4% | 7% / 4% |
| JSON dump, dotted | 3.02 µs | 3.11 µs | +3% | 0% / 0% |
| JSON load, flat | 2.04 µs | 1.96 µs | −4% | 0% / 9% |
| JSON load, nested | 7.22 µs | 6.96 µs | −4% | 1% / 6% |
| JSON load, large | 0.79 ms | 0.79 ms | ±0% | 12% / 11% |
| JSON load, dotted | 2.73 µs | 2.76 µs | +1% | 3% / 10% |
| JSON5 dump, flat | 1.89 µs | 1.86 µs | −2% | 2% / 2% |
| JSON5 dump, nested | 7.09 µs | 7.10 µs | ±0% | 1% / 2% |
| JSON5 dump, large | 0.64 ms | 0.62 ms | −3% | 9% / 1% |
| JSON5 dump, dotted | 3.23 µs | 3.23 µs | ±0% | 3% / 4% |
| JSON5 load, flat | 2.12 µs | 2.10 µs | −1% | 1% / 4% |
| JSON5 load, nested | 7.89 µs | 7.60 µs | −4% | 3% / 5% |
| JSON5 load, large | 0.81 ms | 0.82 ms | +1% | 1% / 5% |
| JSON5 load, dotted | 3.05 µs | 3.07 µs | +1% | 1% / 3% |
| TOML dump, flat | 1.78 µs | 1.72 µs | −3% | 0% / 0% |
| TOML dump, nested | 5.65 µs | 5.80 µs | +3% | 1% / 1% |
| TOML dump, large | 0.43 ms | 0.44 ms | +2% | 1% / 0% |
| TOML dump, dotted | 3.00 µs | 2.97 µs | −1% | 0% / 2% |
| TOML load, flat | 3.06 µs | 3.16 µs | +3% | 6% / 4% |
| TOML load, nested | 10.53 µs | 10.52 µs | ±0% | 1% / 4% |
| TOML load, large | 1.14 ms | 1.12 ms | −2% | 6% / 4% |
| TOML load, dotted | 4.33 µs | 4.29 µs | −1% | 5% / 3% |

## Notes

- **3.1.1 to 3.1.2-SNAPSHOT**: YAML dumps take 40 to 58% less time and allocate 30 to 45% less
  (the large config: 4.8 against 8.8 MB). YAML loads take 13 to 26% less time and allocate 11 to
  17% less (the large config: 10.1 against 12.1 MB). Every other dump and load is within 5% of
  3.1.1, inside the noise.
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
- **JSON** loading takes 1.8 to 1.9 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up about half of a load.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON, the large config 25% faster
  (0.62 against 0.83 ms) with 7% less output, as identifier keys are written without quotes. It is
  read by Gson in lenient mode, whose parser is 6 to 16% slower than for JSON; loads are within 11%
  of JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.4 to 1.7 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 2.97 against 1.72 µs dump,
  4.29 against 3.16 µs load), and allocate 52-114% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 2.93 against 2.33 µs). In YAML both
  take 1.3 times as long, mostly in SnakeYAML (its parser alone: 19.44 against 14.16 µs).
- **Big numbers in maps and lists** are kept exact instead of being turned into `double` and `int`.
  Gson and Jackson's TOML parser read decimals as `BigDecimal`; for `double` / `float` fields it is
  converted with `doubleValue()` / `floatValue()` rather than through its text.
