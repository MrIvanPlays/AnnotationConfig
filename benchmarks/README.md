# Benchmark harness

Measures the numbers in [`BENCHMARKS.md`](../BENCHMARKS.md): the current modules against a
baseline release. See that file for the method and the configs. It is not part of the Maven build.
A full run measures both; after a change, only the current version's affected benchmarks are
measured again, and the baseline's numbers in `results.txt` are kept.

```sh
mvn -o install -DskipTests     # build the current modules
benchmarks/setup.sh 3.1.0      # collect the jars and build the baseline from its tag
benchmarks/run.sh 1            # first pass (about 7 minutes)
benchmarks/run.sh 2            # second pass
benchmarks/summary.sh          # medians and spreads; UNSTABLE: passes more than 10% apart
benchmarks/run.sh 3 'json5 large parser|toml large load'   # rerun those twice more
benchmarks/run.sh 4 'json5 large parser|toml large load'
benchmarks/tables.sh 3.1.0 3.1.1                           # the tables of BENCHMARKS.md
```

Keep the machine idle while it runs. `results.txt` collects every run; delete it before a new one.
Both versions run with the same libraries: `setup.sh` stops if the baseline depends on other
versions.
