package texteditor.bench;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleFunction;
import javax.imageio.ImageIO;
import texteditor.core.buffer.BufferKind;

/**
 * Draws three charts of the results as PNG files, from the CSV files
 * that {@code bench run} wrote. Each buffer has the same color in every chart.
 */
final class Charts {

    // Drawn at 960 × 540 and saved at twice that size, to stay sharp on high-resolution screens.
    private static final int WIDTH = 960;
    private static final int HEIGHT = 540;
    private static final int SCALE = 2;

    // The plot area.
    private static final int LEFT = 90;
    private static final int RIGHT = 860;
    private static final int TOP = 140;
    private static final int BOTTOM = 470;

    private static final Color SURFACE = Color.WHITE;
    private static final Color INK = new Color(0x191919);
    private static final Color SECONDARY_INK = new Color(0x666666);
    private static final Color GRID = new Color(0xE7E7E7);
    private static final Color BASELINE = new Color(0xC2C2C2);

    private static final int BAR_WIDTH = 24;
    private static final int LABEL_SPACING = 18;

    private record Series(String name, Color color, double[] x, double[] y) {
    }

    /** One axis: maps a value to a pixel, on a linear or a log scale. */
    private record Axis(double min, double max, boolean log, int from, int to) {

        double at(double value) {
            double part = log
                    ? Math.log(value / min) / Math.log(max / min)
                    : (value - min) / (max - min);
            return from + part * (to - from);
        }

        /** Powers of ten on a log scale, otherwise about five round numbers from min to max. */
        List<Double> ticks() {
            List<Double> ticks = new ArrayList<>();
            if (log) {
                for (long e = Math.round(Math.log10(min)); e <= Math.round(Math.log10(max)); e++) {
                    ticks.add(Math.pow(10, e));
                }
            } else {
                double step = roundStep(max - min);
                for (int i = 0; min + i * step <= max * 1.0001; i++) {
                    ticks.add(min + i * step);
                }
            }
            return ticks;
        }

        /** A linear axis from 0 to the first tick at or above {@code largest}. */
        static Axis linear(double largest, int from, int to) {
            double step = roundStep(largest);
            return new Axis(0, Math.max(1, Math.ceil(largest / step)) * step, false, from, to);
        }

        /** A log axis between the powers of ten around the values. */
        static Axis logarithmic(double smallest, double largest, int from, int to) {
            double low = Math.floor(Math.log10(smallest));
            double high = Math.max(low + 1, Math.ceil(Math.log10(largest)));
            return new Axis(Math.pow(10, low), Math.pow(10, high), true, from, to);
        }

        /** 1, 2 or 5 times a power of ten, so that a range has at most five steps. */
        private static double roundStep(double range) {
            double power = Math.pow(10, Math.floor(Math.log10(range / 5)));
            for (int factor : new int[] {1, 2, 5}) {
                if (range / (factor * power) <= 5) {
                    return factor * power;
                }
            }
            return 10 * power;
        }
    }

    private final Path dir;

    private Charts(Path dir) {
        this.dir = dir;
    }

    /** Reads the CSV files in {@code dir} and writes the charts next to them. Returns the files written. */
    static List<Path> drawAll(Path dir) throws IOException {
        System.setProperty("java.awt.headless", "true"); // no Dock icon, and it works without a display
        Charts charts = new Charts(dir);
        return List.of(charts.insertTime(), charts.longSession(), charts.worstCaseSearch());
    }

    // ---- the three charts

    private Path insertTime() throws IOException {
        List<Map<String, String>> rows = Csv.read(dir.resolve("edit-latency.csv")).stream()
                .filter(r -> r.get("position").equals("random") && r.get("operation").equals("insert"))
                .toList();
        List<Series> series = new ArrayList<>();
        for (BufferKind kind : BufferKind.values()) {
            // A coarse clock can report 0 ns, which a log scale cannot show.
            series.add(series(rows, kind, "size", r -> Math.max(1, number(r, "median_ns")) / 1e3));
        }
        return lineChart("insert-time.png", "Insert time as the document grows",
                "Median time to insert 8 characters at a random position, in µs (both scales logarithmic)",
                "Characters in the document", series, true, v -> String.format(Locale.ROOT, "%.2f µs", v));
    }

    private Path longSession() throws IOException {
        List<Map<String, String>> rows = Csv.read(dir.resolve("long-session.csv"));
        List<Series> series = new ArrayList<>();
        for (BufferKind kind : new BufferKind[] {BufferKind.PIECE_TABLE, BufferKind.PIECE_TREE}) {
            series.add(series(rows, kind, "edits_done", r -> number(r, "median_nodes_visited")));
        }
        return lineChart("long-session.png", "Work to find a piece during a long session",
                "Pieces or tree nodes visited per edit, median over each block of scattered edits",
                "Edits done", series, false, Charts::plain);
    }

    private Path worstCaseSearch() throws IOException {
        List<Map<String, String>> rows = Csv.read(dir.resolve("matchers.csv")).stream()
                .filter(r -> r.get("text").equals("a…ab"))
                .toList();
        List<Series> series = new ArrayList<>();
        String[] matchers = {"Naive", "KMP"};
        Color[] colors = {new Color(0x6A4CE2), new Color(0xEC4647)};
        for (int i = 0; i < matchers.length; i++) {
            String name = matchers[i];
            List<Map<String, String>> own = rows.stream().filter(r -> r.get("matcher").equals(name)).toList();
            series.add(series(own, name, colors[i], "query_length", r -> number(r, "comparisons_per_char")));
        }
        return columnChart("worst-case-search.png", "Search comparisons in the worst case",
                "Comparisons per character of text, searching a…ab in a text of a's with a few b's",
                "Characters in the query", series);
    }

    // ---- data

    private interface Value {
        double of(Map<String, String> row);
    }

    private static Series series(List<Map<String, String>> rows, BufferKind kind, String x, Value y) {
        List<Map<String, String>> own = rows.stream().filter(r -> r.get("buffer").equals(kind.label())).toList();
        return series(own, kind.label(), color(kind), x, y);
    }

    private static Series series(List<Map<String, String>> rows, String name, Color color, String x, Value y) {
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("no rows for " + name + "; run \"bench run\" again");
        }
        return new Series(name, color, rows.stream().mapToDouble(r -> number(r, x)).toArray(),
                rows.stream().mapToDouble(y::of).toArray());
    }

    private static double number(Map<String, String> row, String column) {
        return Double.parseDouble(row.get(column));
    }

    private static Color color(BufferKind kind) {
        return switch (kind) {
            case ARRAY -> new Color(0x257DE0);
            case GAP -> new Color(0xF47230);
            case PIECE_TABLE -> new Color(0x00B894);
            case PIECE_TREE -> new Color(0xF2A600);
        };
    }

    // ---- drawing

    private Path lineChart(String file, String title, String subtitle, String xTitle, List<Series> series,
                           boolean log, DoubleFunction<String> endLabel) throws IOException {
        BufferedImage image = newImage();
        Graphics2D g = graphics(image);
        double minX = Double.MAX_VALUE;
        double maxX = 0;
        double minY = Double.MAX_VALUE;
        double maxY = 0;
        for (Series s : series) {
            for (int i = 0; i < s.x.length; i++) {
                minX = Math.min(minX, s.x[i]);
                maxX = Math.max(maxX, s.x[i]);
                minY = Math.min(minY, s.y[i]);
                maxY = Math.max(maxY, s.y[i]);
            }
        }
        Axis x = log ? Axis.logarithmic(minX, maxX, LEFT, RIGHT) : Axis.linear(maxX, LEFT, RIGHT);
        Axis y = log ? Axis.logarithmic(minY, maxY, BOTTOM, TOP) : Axis.linear(maxY, BOTTOM, TOP);
        frame(g, title, subtitle, xTitle, series, y);
        for (double tick : x.ticks()) {
            centered(g, plain(tick), x.at(tick), BOTTOM + 20);
        }
        for (Series s : series) {
            Path2D line = new Path2D.Double();
            for (int i = 0; i < s.x.length; i++) {
                if (i == 0) {
                    line.moveTo(x.at(s.x[i]), y.at(s.y[i]));
                } else {
                    line.lineTo(x.at(s.x[i]), y.at(s.y[i]));
                }
            }
            g.setColor(s.color);
            g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(line);
        }
        for (Series s : series) {
            for (int i = 0; i < s.x.length; i++) {
                dot(g, x.at(s.x[i]), y.at(s.y[i]), s.color);
            }
        }
        endLabels(g, series, x, y, endLabel);
        return save(g, image, file);
    }

    /** The last value of each line, to its right; labels that would touch are moved apart. */
    private static void endLabels(Graphics2D g, List<Series> series, Axis x, Axis y, DoubleFunction<String> text) {
        List<Series> topDown = new ArrayList<>(series);
        topDown.sort(Comparator.comparingDouble(s -> y.at(s.y[s.y.length - 1])));
        g.setFont(font(Font.BOLD, 13));
        g.setColor(INK);
        double previous = Double.NEGATIVE_INFINITY;
        for (Series s : topDown) {
            int last = s.y.length - 1;
            double at = Math.max(y.at(s.y[last]), previous + LABEL_SPACING);
            g.drawString(text.apply(s.y[last]), (float) x.at(s.x[last]) + 12, (float) at + 5);
            previous = at;
        }
    }

    /** Groups of columns, one per x value; the series share the same x values. */
    private Path columnChart(String file, String title, String subtitle, String xTitle, List<Series> series)
            throws IOException {
        BufferedImage image = newImage();
        Graphics2D g = graphics(image);
        double maxY = 0;
        for (Series s : series) {
            for (double value : s.y) {
                maxY = Math.max(maxY, value);
            }
        }
        Axis y = Axis.linear(maxY, BOTTOM, TOP);
        frame(g, title, subtitle, xTitle, series, y);
        double[] groups = series.get(0).x;
        double groupWidth = (RIGHT - LEFT) / (double) groups.length;
        int gap = 16; // room for the value above each column
        double columnsWidth = series.size() * BAR_WIDTH + (series.size() - 1) * gap;
        for (int i = 0; i < groups.length; i++) {
            double center = LEFT + (i + 0.5) * groupWidth;
            g.setFont(font(Font.PLAIN, 13));
            g.setColor(SECONDARY_INK);
            centered(g, plain(groups[i]), center, BOTTOM + 20);
            for (int s = 0; s < series.size(); s++) {
                double left = center - columnsWidth / 2 + s * (BAR_WIDTH + gap);
                double top = y.at(series.get(s).y[i]);
                g.setColor(series.get(s).color);
                g.fill(column(left, top));
                g.setColor(INK);
                g.setFont(font(Font.BOLD, 13));
                centered(g, String.format(Locale.ROOT, "%.1f", series.get(s).y[i]), left + BAR_WIDTH / 2.0, top - 7);
            }
        }
        return save(g, image, file);
    }

    /** A column with rounded top corners, standing on the baseline. */
    private static Path2D column(double left, double top) {
        double r = Math.min(4, BOTTOM - top);
        double right = left + BAR_WIDTH;
        Path2D shape = new Path2D.Double();
        shape.moveTo(left, BOTTOM);
        shape.lineTo(left, top + r);
        shape.quadTo(left, top, left + r, top);
        shape.lineTo(right - r, top);
        shape.quadTo(right, top, right, top + r);
        shape.lineTo(right, BOTTOM);
        shape.closePath();
        return shape;
    }

    /** Title, subtitle, legend, horizontal grid with its labels, and the x axis title. */
    private static void frame(Graphics2D g, String title, String subtitle, String xTitle, List<Series> series, Axis y) {
        g.setColor(INK);
        g.setFont(font(Font.BOLD, 22));
        g.drawString(title, 40, 44);
        g.setColor(SECONDARY_INK);
        g.setFont(font(Font.PLAIN, 14));
        g.drawString(subtitle, 40, 68);
        int left = 40;
        for (Series s : series) {
            dot(g, left + 5, 95, s.color);
            g.setColor(INK);
            g.drawString(s.name, left + 16, 100);
            left += 16 + g.getFontMetrics().stringWidth(s.name) + 24;
        }
        g.setFont(font(Font.PLAIN, 13));
        g.setStroke(new BasicStroke(1));
        for (double tick : y.ticks()) {
            double at = y.at(tick);
            g.setColor(tick == y.min ? BASELINE : GRID);
            g.draw(new Line2D.Double(LEFT, at, RIGHT, at));
            g.setColor(SECONDARY_INK);
            String label = plain(tick);
            g.drawString(label, LEFT - 10 - g.getFontMetrics().stringWidth(label), (float) at + 5);
        }
        centered(g, xTitle, (LEFT + RIGHT) / 2.0, BOTTOM + 46);
    }

    private static void dot(Graphics2D g, double x, double y, Color color) {
        g.setColor(SURFACE);
        g.fill(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
        g.setColor(color);
        g.fill(new Ellipse2D.Double(x - 4, y - 4, 8, 8));
    }

    private static void centered(Graphics2D g, String text, double x, double y) {
        g.drawString(text, (float) (x - g.getFontMetrics().stringWidth(text) / 2.0), (float) y);
    }

    /** 1,000 for whole numbers, 0.1 for the rest. */
    private static String plain(double value) {
        return value == Math.rint(value)
                ? String.format(Locale.ROOT, "%,.0f", value)
                : String.format(Locale.ROOT, "%.3f", value).replaceAll("0+$", "");
    }

    private static Font font(int style, int size) {
        return new Font(Font.SANS_SERIF, style, size);
    }

    private static BufferedImage newImage() {
        return new BufferedImage(WIDTH * SCALE, HEIGHT * SCALE, BufferedImage.TYPE_INT_RGB);
    }

    private static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(SCALE, SCALE);
        g.setColor(SURFACE);
        g.fillRect(0, 0, WIDTH, HEIGHT);
        return g;
    }

    private Path save(Graphics2D g, BufferedImage image, String name) throws IOException {
        g.dispose();
        Path file = dir.resolve(name);
        ImageIO.write(image, "png", file.toFile());
        return file;
    }
}
