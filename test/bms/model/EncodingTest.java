package bms.model;

import java.nio.charset.Charset;
import java.util.Arrays;

/**
 * 文字コード推測のテスト
 */
public final class EncodingTest {
    private static final String JAPANESE = "#TITLE 日本語テスト譜面\r\n#ARTIST 作曲者ソ表\r\n";
    private static final String KOREAN = "#TITLE 한국어 제목\r\n#ARTIST 작곡가\r\n";

    public static void main(String[] args) {
        expect(JAPANESE, "MS932", "windows-31j");
        expect(KOREAN, "EUC-KR", "EUC-KR");
        expect("#TITLE 펲\r\n" + KOREAN, "MS949", "x-windows-949");
        expect(JAPANESE, "UTF-8", "UTF-8");
        expect(JAPANESE, "UTF-16LE", "UTF-16LE");
        expect(JAPANESE, "UTF-16BE", "UTF-16BE");

        // 日本語が末尾や途中の1行だけにある場合
        final String ascii = "#PLAYER 1\r\n#BPM 120\r\n".repeat(100);
        expect(ascii + JAPANESE + ascii, "MS932", "windows-31j");
        expect(ascii + "#WAV01 音.wav", "MS932", "windows-31j");
        expect(ascii, "US-ASCII", "EUC-KR");

        // 末尾付近のASCII行を挟んでも、それより前の不正な文字は許容しない
        expect(new byte[] {'p', '\n', (byte) 0xf8, '\n', 'o', '\n', (byte) 0x88}, "invalid bytes",
                new BMSDecoder().detectEncoding(new byte[] {'p', '\n', (byte) 0xf8, '\n', 'o', '\n', (byte) 0x88}), "MS932");

        // 長さの上限で末尾の文字が途切れても推測できる
        final byte[] data = JAPANESE.getBytes(Charset.forName("MS932"));
        final int cut = data.length - 3; // 「表」の1バイト目まで
        expect(Arrays.copyOf(data, cut), "MS932 cut", new BMSDecoder().detectEncoding(data, cut), "windows-31j");
        System.out.println("EncodingTest passed");
    }

    private static void expect(String text, String charset, String expected) {
        final byte[] data = text.getBytes(Charset.forName(charset));
        expect(data, charset, new BMSDecoder().detectEncoding(data), expected);
    }

    private static void expect(byte[] data, String name, String actual, String expected) {
        if (!actual.equals(expected)) {
            throw new AssertionError("Expected " + expected + " for " + name + " (" + data.length + " bytes), got " + actual);
        }
    }
}
