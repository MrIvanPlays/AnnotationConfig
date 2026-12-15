# Benchmark harness

Measures the numbers in [`BENCHMARKS.md`](../BENCHMARKS.md): the current modules against a
baseline release. See that file for the method and the configs. It is not part of the Maven build.
A full run measures both; after a change, only the current version's affected benchmarks are
measured again, and the baseline's numbers in `results.txt` are kept.

```sh
mvn -o install -DskipTests     # build the current modules
benchmarks/setup.sh 3.1.2      # collect the jars and build the baseline from its tag
benchmarks/run.sh 1            # first pass (about 10 minutes)
benchmarks/run.sh 2            # second pass
benchmarks/summary.sh          # medians and spreads; UNSTABLE: passes more than 10% apart
benchmarks/run.sh 3 'json5 large parser|toml large load'   # rerun those twice more
benchmarks/run.sh 4 'json5 large parser|toml large load'
benchmarks/tables.sh 3.1.2 3.2.0-SNAPSHOT                  # the tables of BENCHMARKS.md
```

After a change, measure only the current version's affected benchmarks: delete their `cur` lines
from `results.txt` and run them with `ONLY=cur` (`ONLY=cur benchmarks/run.sh 1 'yaml large load'`).

Keep the machine idle while it runs. `results.txt` collects every run; delete it before a new one.
Both versions run with the same libraries: `setup.sh` stops if the baseline depends on other
versions.

`Bench.java` is compiled against both versions, so it uses only API the baseline has. The
`annotated` config uses `@Serializer` (3.2.0) and is in `Annotated.java`, which `setup.sh` compiles
only for the current version; `run.sh` measures it only there. The `custom` config checks its
options with custom annotations, through the API of each version: `custom/old/Custom.java` (3.1.2's
`CustomAnnotationRegistry`) and `custom/cur/Custom.java` (`AnnotationRules`), each compiled only for
its version. `java Bench <format> <config> print` prints the text a benchmark reads, to check that
both versions write the same.
