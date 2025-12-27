import java.io.*;

public class Main {

    private static final File DATA_DIR = new File("data");
    private static final byte[] MAGIC = {'L','Z','W','1'};

    private static final String[] FILES = {
            "harrypotter.txt"
    };

    public static void main(String[] args) throws Exception {

        for (String name : FILES) {
            File input = new File(DATA_DIR, name);
            if (!input.exists()) {
                System.out.println("Файл не найден: " + input.getPath());
                continue;
            }

            File archive = new File(DATA_DIR, name + ".lzw");
            File restored = new File(DATA_DIR, "de_" + name);

            System.out.println("Файл: " + name);

            long t0 = System.nanoTime();
            compress(input, archive);
            long t1 = System.nanoTime();

            double timeSec = (t1 - t0) / 1_000_000_000.0;

            long originalSize = input.length();
            long archiveSize = archive.length();
            double ratio = (archiveSize == 0) ? 0.0 : (double) originalSize / archiveSize;

            System.out.printf(
                    "  сжатие: время=%.3f сек, исходный=%d байт, архив=%d байт, коэффициент=%.3fx%n",
                    timeSec, originalSize, archiveSize, ratio
            );

            long t2 = System.nanoTime();
            decompress(archive, restored);
            long t3 = System.nanoTime();

            double decompressTime = (t3 - t2) / 1_000_000_000.0;

            System.out.printf(
                    "  разархивирование: время=%.3f сек, файл=%s%n",
                    decompressTime, restored.getName()
            );

            boolean ok = filesEqual(input, restored);
            System.out.println("  проверка совпадения: " + (ok ? "успешно" : "ошибка!"));
        }
    }

    private static void compress(File input, File output) throws Exception {
        try (InputStream in = new BufferedInputStream(new FileInputStream(input));
             OutputStream out = new BufferedOutputStream(new FileOutputStream(output))) {

            out.write(MAGIC);
            out.write((byte) LZWcode.MAX_WIDTH);
            LZWcode.compress(in, out);
        }
    }

    private static void decompress(File input, File output) throws Exception {
        try (InputStream in = new BufferedInputStream(new FileInputStream(input));
             OutputStream out = new BufferedOutputStream(new FileOutputStream(output))) {

            in.skipNBytes(4);
            in.read();
            LZWcode.decompress(in, out);
        }
    }

    private static boolean filesEqual(File a, File b) throws IOException {
        if (a.length() != b.length()) return false;

        try (InputStream x = new BufferedInputStream(new FileInputStream(a));
             InputStream y = new BufferedInputStream(new FileInputStream(b))) {

            int c1, c2;
            while ((c1 = x.read()) != -1) {
                c2 = y.read();
                if (c1 != c2) return false;
            }
            return true;
        }
    }
}
