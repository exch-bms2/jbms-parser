package bms.model;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * デコードログのテスト
 */
public final class DecodeLogTest {
    private static final String NOTE = "#00111:01\n";
    private static final String PLAYER1_WITH_2P_NOTES = "#PLAYER定義が1にもかかわらず2P側のノーツ定義が存在します";

    private static final List<String> published = new ArrayList<>();

    public static void main(String[] args) {
        final Logger logger = Logger.getGlobal();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.INFO.intValue()) {
                    published.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });

        // #PLAYER 1で2P側にノーツがある場合だけ警告する
        expectBms(NOTE);
        expectBms(NOTE + "#00121:01\n", PLAYER1_WITH_2P_NOTES);
        expectBms("#PLAYER 2\n" + NOTE + "#00121:01\n");

        // 値のない定義は警告に留め、譜面は読み込む
        expectBms("#RANDOM\n" + NOTE, "#RANDOMに数字が定義されていません");
        expectBms("#RANDOM 1\n#IF\n" + NOTE, "#IFに数字が定義されていません");
        expectBms("#BPM\n" + NOTE, "#BPMに数字が定義されていません : #BPM");
        expectBms("#BPM0\n" + NOTE, "#BPMxxに数字が定義されていません : #BPM0");
        expectBms("#BPM01\n" + NOTE, "#BPMxxに数字が定義されていません : #BPM01");
        expectBms("#BASE 62\n#LNOBJ Z\n" + NOTE, "#LNOBJは不十分な定義です : #LNOBJ Z");

        // 不正な値は、モード判定の有無や個数によらず1行につき1件だけ警告する
        for (String line : new String[] {"#00111:!!01", "#00111:!!!!01", "#00118:!!01", "#00118:!!00", "#00106:!!01"}) {
            expectBms(line + "\n", "Test:チャンネル定義中の不正な値:" + line);
        }
        expectBms("#PLAYER 2\n#00128:!!01\n", "Test:チャンネル定義中の不正な値:#00128:!!01");

        // 定義番号の不正と、値の不正を区別する
        expectBms("#WAV!1 a.wav\n" + NOTE, "#WAVxxの番号が不正です : #WAV!1 a.wav");
        expectBms("#BMP!1 a.bmp\n" + NOTE, "#BMPxxの番号が不正です : #BMP!1 a.bmp");
        expectBms("#BPM!1 120\n" + NOTE, "#BPMxxの番号が不正です : #BPM!1 120");
        expectBms("#STOP!1 48\n" + NOTE, "#STOPxxの番号が不正です : #STOP!1 48");
        expectBms("#SCROLL!1 1\n" + NOTE, "#SCROLLxxの番号が不正です : #SCROLL!1 1");
        expectBms("#SPEED!1 1\n" + NOTE, "#SPEEDxxの番号が不正です : #SPEED!1 1");

        expectBms("#BPM 0\n" + NOTE, "0以下のBPMはサポートされていません : #BPM 0");
        expectBms("#RANK 9\n" + NOTE, "#RANKに規定外の数字が定義されています : #RANK 9");
        expectBms("#DEFEXRANK 1\n" + NOTE);
        expectBms("#DEFEXRANK 0\n" + NOTE, "#DEFEXRANK 1未満はサポートしていません : #DEFEXRANK 0");

        // 未定義の参照は譜面上の表記で示す
        expectBms("#00108:0Z\n" + NOTE, "未定義のBPM変化を参照しています : 0Z");
        expectBms("#00109:ZZ\n" + NOTE, "未定義のSTOPを参照しています : ZZ");
        expectBms("#BASE 62\n#00108:aZ\n" + NOTE, "未定義のBPM変化を参照しています : aZ");

        // レーンは1始まり、衝突相手はノートの種類で示す
        expectBms("#LNOBJ ZZ\n#001D1:01\n#00211:ZZ\n", "LNオブジェクトの対応が取れません。レーン: 1 - Time(ms):2000");
        expectBms("#001D1:01\n#00151:0101\n", "LN開始位置に地雷ノートが存在します。レーン: 1 - Time(ms):2000");
        expectBms("#00151:01\n#001D1:0001\n#00251:01\n", "LN内に地雷ノートが存在します。レーン: 1 - Time(ms):3000");
        expectBms("#00151:01\n#00111:0001\n#00251:01\n", "LN内に通常ノートが存在します。レーン: 1 - Time(ms):3000");

        // 始点のないLNオブジェクト
        expectBms("#LNOBJ ZZ\n#00111:ZZ\n", "LNオブジェクトに対応する始点のノートがありません。レーン: 1 - Time(ms):2000");
        expectBms("#LNOBJ ZZ\n#00111:01ZZ\n");

        // 未定義の#WAVは、参照数によらず1件にまとめる。LN終端とLNオブジェクトは対象外
        expectBms("#00111:0203\n#00201:ZZ020A02\n#00331:0B\n#00451:0C0D\n",
                "未定義の#WAVを参照しています : 02, 03, 0A, 0B, 0C, ZZ");
        expectBms("#BASE 62\n#00111:zZ\n", "未定義の#WAVを参照しています : zZ");

        // 閉じていない#IF
        expectBms("#RANDOM 1\n#IF 1\n" + NOTE, "#IFに対応する#ENDIFが定義されていません");
        expectBms("#RANDOM 1\n#IF 1\n#ENDIF\n" + NOTE);

        expectBmsonError("{\"info\": {\n,,,", "BMSONの解析に失敗しました : ");
        expectBmsonError("", "BMSONの解析に失敗しました : ");
        expectError(new PathChartSource(Path.of("no-such-file.bmson")), "BMSONファイルの読み込みに失敗しました : ");

        expectBmson(", \"judge_rank\": -1", "", "judge_rankが0未満です。judge_rank = -1");
        expectBmson("", ", \"bpm_events\": [{\"y\": 0, \"bpm\": 0}]", "0以下のBPMはサポートされていません - y : 0 bpm : 0.0");
        expectBmson("", ", \"stop_events\": [{\"y\": 0, \"duration\": -5}]",
                "negative STOPはサポートされていません - y : 0 duration : -5");

        System.out.println("DecodeLogTest passed");
    }

    private static void expectBms(String lines, String... warnings) {
        String chart = "#PLAYER 1\n#TITLE Test\n#BPM 120\n#TOTAL 200\n#WAV01 hit.wav\n" + lines;
        expect(new BMSDecoder(), new ByteArrayChartSource("test.bms", chart.getBytes(StandardCharsets.US_ASCII)), warnings);
    }

    private static void expectBmson(String info, String events, String... warnings) {
        String chart = "{\"info\": {\"title\": \"Test\", \"init_bpm\": 120" + info + "}" + events + "}";
        expect(new BMSONDecoder(0), new ByteArrayChartSource("test.bmson", chart.getBytes(StandardCharsets.UTF_8)), warnings);
    }

    private static void expectBmsonError(String chart, String prefix) {
        expectError(new ByteArrayChartSource("test.bmson", chart.getBytes(StandardCharsets.UTF_8)), prefix);
    }

    private static void expectError(ChartSource source, String prefix) {
        published.clear();
        ChartDecoder decoder = new BMSONDecoder(0);
        BMSModel model = decoder.decode(source);
        DecodeLog[] logs = decoder.getDecodeLog();
        if (model != null || logs.length != 1 || logs[0].getState() != DecodeLog.State.ERROR
                || !logs[0].getMessage().startsWith(prefix) || published.size() != 1) {
            throw new AssertionError("Expected an error starting with " + prefix + ", got " + published);
        }
    }

    /**
     * 警告が過不足なく記録され、ロガーにもそれぞれ1回だけ出力されることを確認する
     */
    private static void expect(ChartDecoder decoder, ChartSource source, String... warnings) {
        published.clear();
        BMSModel model = decoder.decode(source);
        List<String> expected = new ArrayList<>();
        List<String> expectedPublished = new ArrayList<>();
        for (String warning : warnings) {
            expected.add("WARNING " + warning);
            expectedPublished.add(source.location() + " : " + warning);
        }
        List<String> actual = Arrays.stream(decoder.getDecodeLog()).map(l -> l.getState() + " " + l.getMessage()).toList();
        if (model == null || !actual.equals(expected) || !published.equals(expectedPublished)) {
            throw new AssertionError("Expected " + expected + ", got model " + (model == null ? "null" : "ok")
                    + ", logs " + actual + ", published " + published);
        }
    }
}
