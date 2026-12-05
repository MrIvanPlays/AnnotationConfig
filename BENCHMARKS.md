# Benchmarks

Dump and load times of AnnotationConfig 3.1.1 (commit `29f97ed`), and a comparison with 3.1.0.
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
  comparison's spread (see [Compared with 3.1.0](#compared-with-310)).
- 3.1.0 was built from its tag and measured in the same run as 3.1.1, with the two versions back
  to back in alternating order. Both write the same output for every config.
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
| Properties | 1.78 µs | 4.05 µs | 2.59 µs | 5.5 / 21.6 KB | 242 chars |
| YAML | 14.44 µs | 15.80 µs | 14.17 µs | 28.8 / 33.7 KB | 262 chars |
| JSON | 1.91 µs | 2.12 µs | 1.18 µs | 4.6 / 5.2 KB | 270 chars |
| JSON5 | 1.96 µs | 2.23 µs | 1.29 µs | 5.6 / 5.2 KB | 296 chars |
| TOML | 1.79 µs | 3.16 µs | 2.33 µs | 5.0 / 3.7 KB | 274 chars |

### Nested config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 52.69 µs | 62.73 µs | 56.33 µs | 95.1 / 124.9 KB | 775 chars |
| JSON | 7.29 µs | 7.52 µs | 3.81 µs | 17.1 / 18.5 KB | 993 chars |
| JSON5 | 7.39 µs | 8.23 µs | 4.49 µs | 20.0 / 18.5 KB | 1,039 chars |
| TOML | 5.86 µs | 10.52 µs | 7.31 µs | 16.2 / 20.0 KB | 719 chars |

### Large config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 5.32 ms | 7.71 ms | 7.44 ms | 8.8 / 12.1 MB | 80,386 chars |
| JSON | 0.84 ms | 0.83 ms | 0.45 ms | 2.0 / 1.7 MB | 117,416 chars |
| JSON5 | 0.64 ms | 0.83 ms | 0.48 ms | 1.6 / 1.6 MB | 109,410 chars |
| TOML | 0.43 ms | 1.11 ms | 0.80 ms | 1.4 / 1.9 MB | 74,190 chars |

### Dotted config

| Format | Dump | Load | Parser | Allocated (dump / load) | Output |
|---|---|---|---|---|---|
| YAML | 18.76 µs | 21.70 µs | 18.94 µs | 39.5 / 43.2 KB | 280 chars |
| JSON | 3.23 µs | 3.01 µs | 1.48 µs | 9.8 / 7.9 KB | 348 chars |
| JSON5 | 3.28 µs | 3.12 µs | 1.62 µs | 10.2 / 7.9 KB | 368 chars |
| TOML | 3.00 µs | 4.39 µs | 2.94 µs | 10.2 / 7.9 KB | 276 chars |

## Compared with 3.1.0

**Change** is the 3.1.1 time relative to the 3.1.0 time (`3.1.1 / 3.1.0 - 1`), computed from the
rounded numbers the table shows.

**Spread** is how far the runs of one version were apart: every benchmark ran at least twice per
version, each run in its own JVM and giving one median time, and the spread is the range of those
times relative to their median:

```
spread = (slowest run - fastest run) / median of the runs
```

For example, TOML's large load ran four times on 3.1.0, as its first two passes were more than 10%
apart. The runs took 1.12 to 1.24 ms, with a median of 1.15 ms: a spread of
(1.24 - 1.12) / 1.15 = 10%. The column shows both versions' spreads, 3.1.0 first.

Read a change against the spreads: a change larger than both is a real difference, while one about
as large as a spread or smaller can turn out otherwise when measured again. With two to four runs
per benchmark, a spread is a rough guide, not a confidence interval.

| Benchmark | 3.1.0 | 3.1.1 | Change | Spread (3.1.0 / 3.1.1) |
|---|---|---|---|---|
| Properties dump, flat | 1.74 µs | 1.78 µs | +2% | 2% / 0% |
| Properties load, flat | 4.05 µs | 4.05 µs | ±0% | 1% / 2% |
| YAML dump, flat | 14.24 µs | 14.44 µs | +1% | 1% / 5% |
| YAML dump, nested | 51.69 µs | 52.69 µs | +2% | 1% / 0% |
| YAML dump, large | 5.22 ms | 5.32 ms | +2% | 1% / 0% |
| YAML dump, dotted | 18.37 µs | 18.76 µs | +2% | 2% / 5% |
| YAML load, flat | 16.03 µs | 15.80 µs | −1% | 1% / 0% |
| YAML load, nested | 61.73 µs | 62.73 µs | +2% | 3% / 2% |
| YAML load, large | 7.62 ms | 7.71 ms | +1% | 5% / 0% |
| YAML load, dotted | 21.77 µs | 21.70 µs | ±0% | 5% / 1% |
| JSON dump, flat | 1.87 µs | 1.91 µs | +2% | 1% / 2% |
| JSON dump, nested | 7.48 µs | 7.29 µs | −3% | 1% / 1% |
| JSON dump, large | 0.84 ms | 0.84 ms | ±0% | 1% / 3% |
| JSON dump, dotted | 3.29 µs | 3.23 µs | −2% | 3% / 2% |
| JSON load, flat | 2.20 µs | 2.12 µs | −4% | 6% / 0% |
| JSON load, nested | 7.63 µs | 7.52 µs | −1% | 5% / 3% |
| JSON load, large | 0.84 ms | 0.83 ms | −1% | 2% / 9% |
| JSON load, dotted | 3.07 µs | 3.01 µs | −2% | 4% / 5% |
| JSON5 dump, flat | 1.92 µs | 1.96 µs | +2% | 4% / 1% |
| JSON5 dump, nested | 7.37 µs | 7.39 µs | ±0% | 6% / 2% |
| JSON5 dump, large | 0.61 ms | 0.64 ms | +5% | 0% / 4% |
| JSON5 dump, dotted | 3.21 µs | 3.28 µs | +2% | 0% / 8% |
| JSON5 load, flat | 2.35 µs | 2.23 µs | −5% | 0% / 3% |
| JSON5 load, nested | 8.28 µs | 8.23 µs | −1% | 1% / 4% |
| JSON5 load, large | 0.88 ms | 0.83 ms | −6% | 8% / 3% |
| JSON5 load, dotted | 3.10 µs | 3.12 µs | +1% | 10% / 5% |
| TOML dump, flat | 1.77 µs | 1.79 µs | +1% | 1% / 4% |
| TOML dump, nested | 5.82 µs | 5.86 µs | +1% | 2% / 3% |
| TOML dump, large | 0.43 ms | 0.43 ms | ±0% | 3% / 3% |
| TOML dump, dotted | 3.00 µs | 3.00 µs | ±0% | 4% / 2% |
| TOML load, flat | 3.33 µs | 3.16 µs | −5% | 3% / 6% |
| TOML load, nested | 10.87 µs | 10.52 µs | −3% | 5% / 4% |
| TOML load, large | 1.15 ms | 1.11 ms | −3% | 10% / 5% |
| TOML load, dotted | 4.55 µs | 4.39 µs | −4% | 2% / 8% |

## Notes

- **3.1.0 to 3.1.1**: every dump and load is within 6% of 3.1.0, inside the noise, although 3.1.1
  checks `@OneOf` and `@Matches`, collects errors for `REPORT_ALL_ERRORS` and reads `Set`s. Loads
  of the flat and dotted configs allocate 0.6 to 0.9 KB less than in 3.1.0.
- **YAML** is the slowest format both ways, and its time is SnakeYAML's: loading is mostly its
  parser (87 to 96% of a load), and dumping builds a SnakeYAML node tree and lets SnakeYAML emit
  it, which handles quoting, escaping and indentation correctly.
- **Reflection** is read once per class: the fields of a config class and of the data types in it,
  their keys, annotations and comments are cached, so a dump or load only reads and sets values.
  Loading reads the maps a parser returns without wrapping and copying them once per level of
  nesting.
- **TOML** is written by `TomlValueWriter`, by hand, and builds the whole file before writing it:
  it dumps the nested and large configs fastest of all formats.
- **JSON** loading takes 1.8 to 2.0 times the parser's time: Gson is fast, so the reflection and
  value conversion of AnnotationConfig make up about half of a load.
- **JSON5** is written by `Json5ValueWriter` and dumps as fast as JSON, the large config 24% faster
  (0.64 against 0.84 ms) with 7% less output, as identifier keys are written without quotes. It is
  read by Gson in lenient mode, whose parser is 7 to 18% slower than for JSON; loads are within 9%
  of JSON's.
- **Dotted keys**: the dotted config's dump and load take 1.4 to 1.7 times as long as the flat
  config's, which has as many options, in JSON, JSON5 and TOML (TOML: 3.00 against 1.79 µs dump,
  4.39 against 3.16 µs load), and allocate 52-114% more. Dumping pays for `DottedResolver#boxTo`
  and the merging of boxed keys in core, loading for `DottedResolver#unbox` and for the parser
  building nested maps instead of one flat one (TOML's parser: 2.94 against 2.33 µs). In YAML both
  take 1.3 to 1.4 times as long, mostly in SnakeYAML (its parser alone: 18.94 against 14.17 µs).
- **Big numbers in maps and lists** are kept exact instead of being turned into `double` and `int`.
  Gson and Jackson's TOML parser read decimals as `BigDecimal`; for `double` / `float` fields it is
  converted with `doubleValue()` / `floatValue()` rather than through its text.
