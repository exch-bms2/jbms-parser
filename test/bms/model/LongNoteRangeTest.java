package bms.model;

import java.nio.charset.StandardCharsets;

/**
 * LN範囲内判定のテスト
 */
public final class LongNoteRangeTest {
    private static final int LANE = 0;

    public static void main(String[] args) {
        // LNが小節を跨ぎ、間に多数の小節があっても範囲内の地雷は無視される
        BMSModel model = decode("#00151:0100\n#00951:0001\n#009D1:0100\n");
        expectLongNote(model, 1.0, 9.5);
        expectNote(model, 9.0, null);

        // LNの始点・終点上の地雷は無視され、範囲外の地雷は残る
        model = decode("#00151:00010100\n#001D1:01010101\n");
        expectNote(model, 1.0, MineNote.class);
        expectLongNote(model, 1.25, 1.5);
        expectNote(model, 1.75, MineNote.class);

        // 同一小節内で後方のLNが先に定義されても、前方のLNの範囲内と判定される
        model = decode("#00151:0000000000000101\n#00151:0100010000000000\n#001D1:0001000100000000\n");
        expectLongNote(model, 1.0, 1.25);
        expectLongNote(model, 1.75, 1.875);
        expectNote(model, 1.125, null);
        expectNote(model, 1.375, MineNote.class);

        // 前の小節から続くLNの後に別のLNが追加されても、前者の範囲内と判定される
        model = decode("#00151:0001\n#00251:00010000\n#00251:00000101\n#002D1:01000000\n");
        expectLongNote(model, 1.5, 2.25);
        expectLongNote(model, 2.5, 2.75);
        expectNote(model, 2.0, null);

        // 過去の小節で終わったLNは、以降の小節の判定に影響しない
        model = decode("#00151:0101\n#00251:0101\n#003D1:0100\n");
        expectLongNote(model, 1.0, 1.5);
        expectLongNote(model, 2.0, 2.5);
        expectNote(model, 3.0, MineNote.class);

        System.out.println("LongNoteRangeTest passed");
    }

    private static BMSModel decode(String lines) {
        String chart = "#PLAYER 1\n#TITLE Test\n#BPM 120\n#TOTAL 200\n#WAV01 hit.wav\n" + lines;
        return new BMSDecoder().decode(chart.getBytes(StandardCharsets.US_ASCII), "test.bms", false, null);
    }

    private static Note noteAt(BMSModel model, double section) {
        for (TimeLine tl : model.getAllTimeLines()) {
            if (tl.getSection() == section) {
                return tl.getNote(LANE);
            }
        }
        throw new AssertionError("No timeline at section " + section);
    }

    private static void expectLongNote(BMSModel model, double start, double end) {
        if (!(noteAt(model, start) instanceof LongNote ln) || ln.getPair() != noteAt(model, end)) {
            throw new AssertionError("Expected long note " + start + " - " + end);
        }
    }

    private static void expectNote(BMSModel model, double section, Class<? extends Note> type) {
        Note note = noteAt(model, section);
        if (type == null ? note != null : !type.isInstance(note)) {
            throw new AssertionError("Expected " + type + " at section " + section + ", got " + note);
        }
    }
}
