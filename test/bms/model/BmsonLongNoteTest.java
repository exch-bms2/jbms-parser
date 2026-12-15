package bms.model;

import java.nio.charset.StandardCharsets;

/**
 * bmsonのLN範囲内判定と終端音のテスト
 */
public final class BmsonLongNoteTest {
    public static void main(String[] args) {
        // 先に定義されたLNの途中・終点のノートはBGMになり、始点より前と終点より後のノートは残る
        BMSModel model = decode(channel(note(240, 240, false), note(960, 240, false)),
                channel(note(120, 0, false), note(360, 0, false), note(480, 0, false), note(600, 0, false), note(1080, 0, false)));
        expectLongNote(model, 240, 480, -2);
        expectLongNote(model, 960, 1200, -2);
        expectNormalNote(model, 120, true);
        expectNormalNote(model, 360, false);
        expectNormalNote(model, 480, false);
        expectNormalNote(model, 600, true);
        expectNormalNote(model, 1080, false);

        // 終端音はLNの前後どちらで定義されても割り当てられる
        expectLongNote(decode(channel(note(240, 240, false)), channel(note(480, 0, true))), 240, 480, 1);
        expectLongNote(decode(channel(note(480, 0, true)), channel(note(240, 240, false))), 240, 480, 0);

        // LNより先に同じ位置の終端音が複数ある場合、常に最初の定義を使う
        for (int i = 0; i < 100; i++) {
            expectLongNote(decode(channel(note(480, 0, true)), channel(note(480, 0, true)), channel(note(480, 0, true)),
                    channel(note(240, 240, false))), 240, 480, 0);
        }
        System.out.println("BmsonLongNoteTest passed");
    }

    private static String note(int y, int length, boolean up) {
        return "{\"x\": 1, \"y\": " + y + ", \"l\": " + length + ", \"c\": false, \"up\": " + up + "}";
    }

    private static String channel(String... notes) {
        return "{\"name\": \"a.wav\", \"notes\": [" + String.join(", ", notes) + "]}";
    }

    private static BMSModel decode(String... channels) {
        String chart = "{\"info\": {\"title\": \"Test\", \"init_bpm\": 120}, \"sound_channels\": ["
                + String.join(", ", channels) + "]}";
        return new BMSONDecoder(0).decode(new ByteArrayChartSource("test.bmson", chart.getBytes(StandardCharsets.UTF_8)));
    }

    private static TimeLine timeLineAt(BMSModel model, int y) {
        for (TimeLine tl : model.getAllTimeLines()) {
            if (tl.getSection() == y / 960.0) {
                return tl;
            }
        }
        throw new AssertionError("No timeline at y " + y);
    }

    private static void expectLongNote(BMSModel model, int start, int end, int endWav) {
        Note endNote = timeLineAt(model, end).getNote(0);
        if (!(timeLineAt(model, start).getNote(0) instanceof LongNote ln) || ln.getPair() != endNote
                || endNote.getWav() != endWav) {
            throw new AssertionError("Expected long note " + start + " - " + end + " with end sound " + endWav
                    + ", got " + (endNote != null ? endNote.getWav() : null));
        }
    }

    private static void expectNormalNote(BMSModel model, int y, boolean playable) {
        TimeLine tl = timeLineAt(model, y);
        if (tl.getNote(0) instanceof NormalNote != playable || tl.getBackGroundNotes().length != (playable ? 0 : 1)) {
            throw new AssertionError("Expected " + (playable ? "playable" : "background") + " note at y " + y);
        }
    }
}
