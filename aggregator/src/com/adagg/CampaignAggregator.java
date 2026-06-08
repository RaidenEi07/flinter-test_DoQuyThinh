package com.adagg;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CLI tool that aggregates ad performance metrics per campaign from a (potentially huge) CSV file.
 *
 * Usage:
 *   java -jar aggregator.jar --input ad_data.csv --output results/
 *
 * The input is streamed line by line (BufferedReader) so memory usage stays proportional to the
 * number of distinct campaigns, not the size of the file.
 */
public final class CampaignAggregator {

    private static final String[] OUTPUT_HEADER = {
            "campaign_id", "total_impressions", "total_clicks", "total_spend",
            "total_conversions", "CTR", "CPA"
    };

    public static void main(String[] args) {
        Map<String, String> options = parseArgs(args);
        String inputPath = options.get("input");
        String outputDir = options.get("output");

        if (inputPath == null || outputDir == null) {
            System.err.println("Usage: java -jar aggregator.jar --input <ad_data.csv> --output <output_dir>");
            System.exit(1);
            return;
        }

        Path inputFile = Paths.get(inputPath);
        if (!Files.isReadable(inputFile)) {
            System.err.println("Error: input file not found or not readable: " + inputFile);
            System.exit(1);
            return;
        }

        try {
            run(inputFile, Paths.get(outputDir));
        } catch (IOException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void run(Path inputFile, Path outDir) throws IOException {
        Map<String, CampaignTotals> totals = aggregate(inputFile);

        List<CampaignReport> reports = new ArrayList<>(totals.size());
        for (Map.Entry<String, CampaignTotals> entry : totals.entrySet()) {
            reports.add(CampaignReport.from(entry.getKey(), entry.getValue()));
        }

        Files.createDirectories(outDir);

        writeTopN(reports, outDir.resolve("top10_ctr.csv"),
                Comparator.comparingDouble(CampaignReport::ctr).reversed());

        writeTopN(reports.stream().filter(r -> r.totalConversions > 0).toList(),
                outDir.resolve("top10_cpa.csv"),
                Comparator.comparingDouble(CampaignReport::cpa));

        System.out.println("Processed " + totals.size() + " campaigns from " + inputFile);
        System.out.println("Wrote: " + outDir.resolve("top10_ctr.csv"));
        System.out.println("Wrote: " + outDir.resolve("top10_cpa.csv"));
    }

    /** Streams the CSV line by line and accumulates totals per campaign in a HashMap. */
    private static Map<String, CampaignTotals> aggregate(Path inputPath) throws IOException {
        Map<String, CampaignTotals> totals = new HashMap<>();

        try (BufferedReader reader = Files.newBufferedReader(inputPath)) {
            String header = reader.readLine();
            if (header == null) {
                return totals;
            }

            String line;
            long lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                try {
                    parseAndAccumulate(line, totals);
                } catch (RuntimeException e) {
                    System.err.println("Skipping malformed line " + lineNumber + ": " + e.getMessage());
                }
            }
        }

        return totals;
    }

    private static void parseAndAccumulate(String line, Map<String, CampaignTotals> totals) {
        String[] fields = line.split(",", -1);
        if (fields.length != 6) {
            throw new IllegalArgumentException("expected 6 fields, got " + fields.length);
        }

        String campaignId = fields[0];
        long impressions = Long.parseLong(fields[2].trim());
        long clicks = Long.parseLong(fields[3].trim());
        double spend = Double.parseDouble(fields[4].trim());
        long conversions = Long.parseLong(fields[5].trim());

        totals.computeIfAbsent(campaignId, id -> new CampaignTotals())
                .add(impressions, clicks, spend, conversions);
    }

    private static void writeTopN(List<CampaignReport> reports, Path outputFile,
                                  Comparator<CampaignReport> ranking) throws IOException {
        List<CampaignReport> top = reports.stream()
                .sorted(ranking)
                .limit(10)
                .toList();

        try (BufferedWriter writer = Files.newBufferedWriter(outputFile)) {
            writer.write(String.join(",", OUTPUT_HEADER));
            writer.newLine();
            for (CampaignReport report : top) {
                writer.write(report.toCsvRow());
                writer.newLine();
            }
        }
    }

    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> options = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.startsWith("--") && i + 1 < args.length) {
                options.put(arg.substring(2), args[++i]);
            }
        }
        return options;
    }

    /** Mutable running totals accumulated while streaming the input file. */
    private static final class CampaignTotals {
        long impressions;
        long clicks;
        double spend;
        long conversions;

        void add(long impressions, long clicks, double spend, long conversions) {
            this.impressions += impressions;
            this.clicks += clicks;
            this.spend += spend;
            this.conversions += conversions;
        }
    }

    /** Final, immutable per-campaign report row, including derived CTR/CPA metrics. */
    private static final class CampaignReport {
        final String campaignId;
        final long totalImpressions;
        final long totalClicks;
        final double totalSpend;
        final long totalConversions;
        final double ctr;
        final Double cpa; // null when there are no conversions

        private CampaignReport(String campaignId, long totalImpressions, long totalClicks,
                               double totalSpend, long totalConversions, double ctr, Double cpa) {
            this.campaignId = campaignId;
            this.totalImpressions = totalImpressions;
            this.totalClicks = totalClicks;
            this.totalSpend = totalSpend;
            this.totalConversions = totalConversions;
            this.ctr = ctr;
            this.cpa = cpa;
        }

        static CampaignReport from(String campaignId, CampaignTotals t) {
            double ctr = t.impressions == 0 ? 0.0 : (double) t.clicks / t.impressions;
            Double cpa = t.conversions == 0 ? null : t.spend / t.conversions;
            return new CampaignReport(campaignId, t.impressions, t.clicks, t.spend, t.conversions, ctr, cpa);
        }

        double ctr() {
            return ctr;
        }

        double cpa() {
            // Only called for reports that were pre-filtered to have conversions > 0.
            return cpa;
        }

        String toCsvRow() {
            String cpaText = cpa == null ? "" : String.format("%.4f", cpa);
            return String.join(",",
                    campaignId,
                    Long.toString(totalImpressions),
                    Long.toString(totalClicks),
                    String.format("%.2f", totalSpend),
                    Long.toString(totalConversions),
                    String.format("%.4f", ctr),
                    cpaText);
        }
    }
}
