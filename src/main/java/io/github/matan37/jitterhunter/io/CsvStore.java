package io.github.matan37.jitterhunter.io;

import io.github.matan37.jitterhunter.Sample;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


public final class CsvStore implements Closeable {

    public static final String HEADER = "epoch_millis,rtt_ms";

    private final BufferedWriter writer;

    public CsvStore(Path file) throws IOException {
        this.writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
        writer.write(HEADER);
        writer.newLine();
    }

    public void append(Sample s) {
        try {
            writer.write(s.epochMillis() + "," + String.format(Locale.ROOT, "%.3f", s.rttMs()));
            writer.newLine();
            writer.flush();
        } catch (IOException e) {
            throw new RuntimeException("Could not write sample", e);
        }
    }

    public static List<Sample> read(Path file) throws IOException {
        List<Sample> samples = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("epoch")) continue;
            String[] p = line.split(",");
            samples.add(new Sample(Long.parseLong(p[0].trim()), Double.parseDouble(p[1].trim())));
        }
        return samples;
    }

    @Override
    public void close() throws IOException {
        writer.close();
    }
}
