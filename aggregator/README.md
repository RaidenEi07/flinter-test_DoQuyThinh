# Ad Data Aggregator

A CLI tool that streams a (potentially huge) `ad_data.csv` ad-performance log,
aggregates totals per `campaign_id`, and writes out two ranked CSV reports:
top 10 campaigns by CTR and top 10 campaigns by CPA.

## Setup instructions

Requirements:
- JDK 17+ (tested with Eclipse Temurin 17.0.15)
- No external dependencies / build tools required — plain `javac` + `jar`

Build the jar from the project root (`aggregator/`):

```bash
javac -d out src/com/adagg/CampaignAggregator.java
jar cfm aggregator.jar MANIFEST.MF -C out .
```

This produces `aggregator.jar`.

## How to run the program

```bash
java -jar aggregator.jar --input <path/to/ad_data.csv> --output <output_dir>
```

Example:

```bash
java -jar aggregator.jar --input ad_data.csv --output results/
```

The program creates the output directory if it doesn't exist and writes:
- `results/top10_ctr.csv` — top 10 campaigns ranked by CTR (highest first)
- `results/top10_cpa.csv` — top 10 campaigns ranked by CPA (lowest first, campaigns
  with zero conversions excluded since CPA is undefined for them)

Both files share the column layout:
`campaign_id, total_impressions, total_clicks, total_spend, total_conversions, CTR, CPA`

To cap JVM heap explicitly (useful for demonstrating the memory characteristics
described below):

```bash
java -Xmx128m -jar aggregator.jar --input ad_data.csv --output results/
```

## Libraries used

None — the tool is implemented with the JDK standard library only:
- `java.nio.file.Files` / `BufferedReader` for line-by-line streaming I/O
- `java.util.stream.Stream` / `Comparator` for sorting and ranking
- `java.util.HashMap` as the in-memory aggregation structure

No Maven/Gradle project or third-party CSV/JSON libraries are needed since the
input format is simple, unquoted, comma-separated values.

## Processing time for the 1GB file

Measured end-to-end (JVM startup + read 26.8M rows + aggregate 50 campaigns +
write both reports), input file `ad_data.csv` (~0.97 GB, 26,843,545 rows):

| Run | Wall-clock time |
|---|---|
| Default JVM heap | ~11.4 s |
| Constrained heap (`-Xmx128m`) | ~10.9 s |

Heap size has effectively no impact on runtime, confirming the streaming
approach doesn't trade speed for memory.

## Peak memory usage (measured)

Peak working set (RSS) was sampled by polling the JVM process while it ran
over the full 1GB file:

| Run | Peak RSS |
|---|---|
| Default JVM heap | ~254 MB |
| Constrained heap (`-Xmx128m`) | ~135 MB |

Both runs produced **byte-identical output**. This demonstrates that memory
usage is bounded by the number of distinct campaigns (50, held in a `HashMap`),
not by the size of the input file — the program never loads the CSV into
memory; it streams it line by line via `BufferedReader`/`Files.newBufferedReader`.

Raw measurement output (stdout/stderr, timings, peak RSS, output-equality
checks) is recorded in [benchmark.log](benchmark.log).

## Dockerfile

A multi-stage [Dockerfile](Dockerfile) is provided: it compiles the source in a
JDK image, then copies only the resulting jar into a slim JRE runtime image.

Build:

```bash
docker build -t ad-aggregator .
```

Run, mounting a local directory containing `ad_data.csv` to `/data`:

```bash
docker run --rm -v "$(pwd)/data:/data" ad-aggregator \
  --input /data/ad_data.csv --output /data/results
```

(The default `CMD` already points at `/data/ad_data.csv` → `/data/results`, so
the arguments above can be omitted if your mounted files use those paths.)

> Note: the Docker build/run was not exercised in this environment because no
> Docker daemon was available locally; the Dockerfile follows the standard
> multi-stage Java build/runtime pattern and only depends on `eclipse-temurin`
> base images.

## Benchmark logs

See [benchmark.log](benchmark.log) for the full captured output of two runs
against the real 1GB `ad_data.csv` file (default heap, and `-Xmx128m`),
including program stdout/stderr, elapsed time, peak working-set memory, exit
codes, and a check confirming both runs produced identical reports.
