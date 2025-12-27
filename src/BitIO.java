import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * BitIO: минимальная реализация чтения/записи кодов фиксированной ширины.
 * Используем ширину 12 бит => коды 0..4095.
 * Важно: при записи в конце дописываются "паддинг-биты" нулями.
 * При чтении неполный код на хвосте считаем концом потока.
 */
public final class BitIO {

    private BitIO() {}

    public static final class BitWriter {
        private final OutputStream out;
        private int currentByte = 0;
        private int filledBits = 0;

        public BitWriter(OutputStream out) {
            this.out = out;
        }

        public void write(int value, int width) throws IOException {
            // Пишем от старших бит к младшим (MSB first)
            for (int i = width - 1; i >= 0; i--) {
                int bit = (value >>> i) & 1;
                currentByte = (currentByte << 1) | bit;
                filledBits++;
                if (filledBits == 8) {
                    out.write(currentByte);
                    currentByte = 0;
                    filledBits = 0;
                }
            }
        }

        public void flush() throws IOException {
            if (filledBits > 0) {
                // добиваем нулями до полного байта
                currentByte <<= (8 - filledBits);
                out.write(currentByte);
                currentByte = 0;
                filledBits = 0;
            }
            out.flush();
        }
    }

    public static final class BitReader {
        private final InputStream in;
        private int currentByte = 0;
        private int remainingBits = 0;

        public BitReader(InputStream in) {
            this.in = in;
        }

        /**
         * @return Integer код или null если данных больше нет
         */
        public Integer read(int width) throws IOException {
            int result = 0;

            // Читаем width бит MSB first (как и в BitWriter)
            for (int i = 0; i < width; i++) {
                int bit = readBit();
                if (bit == -1) {
                    // Не хватило бит для полного кода
                    if (i == 0) {
                        return null; // Нет больше кодов
                    } else {
                        // Неполный код - ошибка формата
                        throw new IOException("Неполный код: ожидалось " + width + " бит, получено " + i);
                    }
                }
                result = (result << 1) | bit; // Собираем MSB first
            }

            return result;
        }

        private int readBit() throws IOException {
            if (remainingBits == 0) {
                int b = in.read();
                if (b == -1) return -1;
                currentByte = b;
                remainingBits = 8;
            }

            // Берем старший бит из currentByte
            int bit = (currentByte >> (remainingBits - 1)) & 1;
            remainingBits--;

            return bit;
        }
    }
}
