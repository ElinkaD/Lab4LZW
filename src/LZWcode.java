import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.*;

/**
 * - алфавит: байты 0..255
 * - спецкод: EOI (End Of Information) = 256
 * - новые записи словаря начинаются с 257
 * - переменная ширина кода: 9 до 12
 * - при переполнении (4096 записей) делаем RESET словаря автоматически
 */
public final class LZWcode {

    public static final int MIN_WIDTH = 9; //к-во бит для записи кода словарной записи
    public static final int MAX_WIDTH = 12;

    public static final int CLEAR = 256; // сброс словаря
    public static final int EOI = 257;
    public static final int FIRST_FREE = 258; // первая свободная запись под новые строки

    private static int limitForWidth(int width) {
        return 1 << width; // граница: 512/1024/2048/4096
    }

    private LZWcode() {}

    public static void compress(InputStream in, OutputStream out) throws IOException {
        BitIO.BitWriter bw = new BitIO.BitWriter(out);

        // Словарь: строка байтов (в виде String по ISO-8859-1) -> код
        Map<String, Integer> dict = new HashMap<>(8192);
        resetCompressDict(dict);

        int width = MIN_WIDTH;
        int nextCode = FIRST_FREE;

        bw.write(CLEAR, width);

        String w = "";
        int b;
        while ((b = in.read()) != -1) {
            char c = (char) (b & 0xFF);
            String wc = w + c;

            if (dict.containsKey(wc)) {
                w = wc;
                continue;
            }

            // Выводим код для w (или одиночный байт)
            int codeToWrite = w.isEmpty() ? (int) c : dict.get(w);
            bw.write(codeToWrite, width);

            // Добавляем новую строку, если есть место
            if (nextCode < (1 << MAX_WIDTH)) {         // nextCode < 4096
                dict.put(wc, nextCode++);
                // Если дошли до границы текущей ширины — увеличиваем ширину
                if (width < MAX_WIDTH && nextCode == limitForWidth(width)) {
                    width++;
                }
                // Если словарь полностью заполнен — сброс через CLEAR
                if (nextCode == (1 << MAX_WIDTH)) {    // 4096
                    bw.write(CLEAR, width);
                    resetCompressDict(dict);
                    width = MIN_WIDTH;
                    nextCode = FIRST_FREE;
                }
            }

            w = String.valueOf(c);
        }

        if (!w.isEmpty()) {
            bw.write(dict.get(w), width);
        }

        // Явный конец потока
        bw.write(EOI, width);

        bw.flush();
    }

    public static void decompress(InputStream in, OutputStream out) throws IOException {
        BitIO.BitReader br = new BitIO.BitReader(in);

        byte[][] dict = new byte[(1 << MAX_WIDTH)][];
        resetDecompressDict(dict);

        int width = MIN_WIDTH;
        int nextCode = FIRST_FREE;


        // Ожидаем CLEAR в начале
        Integer first = br.read(width);
        if (first == null) return;
        if (first != CLEAR) {
            throw new IOException("Повреждённые данные: ожидался CLEAR в начале, но пришёл код " + first);
        }

        Integer k0 = br.read(width);
        if (k0 == null || k0 == EOI) return;

        byte[] w = dict[k0];
        if (w == null) {
            throw new IOException("Повреждённые данные: первый код не найден в словаре: " + k0);
        }
        out.write(w);

        while (true) {
            Integer kObj = br.read(width);
            if (kObj == null) break;
            int k = kObj;

            if (k == EOI) break;

            if (k == CLEAR) {
                // Сброс словаря и ширины кода
                resetDecompressDict(dict);
                width = MIN_WIDTH;
                nextCode = FIRST_FREE;

                // После CLEAR читаем новый стартовый код
                Integer ks = br.read(width);
                if (ks == null || ks == EOI) break;

                w = dict[ks];
                if (w == null) throw new IOException("Повреждённые данные: код после CLEAR не найден: " + ks);
                out.write(w);
                continue;
            }

            byte[] entry;
            if (k < nextCode && dict[k] != null) {
                entry = dict[k];
            } else if (k == nextCode) { // строка = w + firstByte(w)
                entry = concat(w, w[0]);
            } else {
                throw new IOException("Повреждённые данные: некорректный код " + k);
            }

            out.write(entry);

            // Добавляем новую запись
            if (nextCode < (1 << MAX_WIDTH)) {
                dict[nextCode++] = concat(w, entry[0]);

                // Увеличиваем width на тех же границах
                if (width < MAX_WIDTH && nextCode == limitForWidth(width) - 1) {
                    width++;
                }
            }

            w = entry;
        }

        out.flush();
    }

    private static void resetCompressDict(Map<String, Integer> dict) {
        dict.clear();
        for (int i = 0; i < 256; i++) {
            dict.put(String.valueOf((char) i), i);
        }
    }

    private static void resetDecompressDict(byte[][] dict) {
        Arrays.fill(dict, null);
        for (int i = 0; i < 256; i++) {
            dict[i] = new byte[]{(byte) i};
        }
    }

    private static byte[] concat(byte[] prefix, byte nextByte) {
        byte[] res = Arrays.copyOf(prefix, prefix.length + 1);
        res[prefix.length] = nextByte;
        return res;
    }
}
