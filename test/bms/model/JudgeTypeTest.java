package bms.model;

import java.nio.charset.StandardCharsets;

import static bms.model.BMSModel.JudgeRankType.*;

public final class JudgeTypeTest {
    public static void main(String[] args) {
        expect(decodeBms("#RANK 0\n#DEFEXRANK 140\n"), new BMSModel.JudgeType(0, 140, null), 140, BMS_DEFEXRANK);
        expect(decodeBms("#DEFEXRANK 140\n#RANK 0\n"), new BMSModel.JudgeType(0, 140, null), 0, BMS_RANK);
        expect(decodeBms("#RANK 3\n#RANK 9\n#DEFEXRANK 140\n#DEFEXRANK 0\n"),
                new BMSModel.JudgeType(3, 140, null), 140, BMS_DEFEXRANK);
        expect(decodeBms("#DEFEXRANK 120\n"), new BMSModel.JudgeType(null, 120, null), 120, BMS_DEFEXRANK);
        expect(decodeBms(""), new BMSModel.JudgeType(null, null, null), 2, BMS_RANK);
        expect(decodeBmson(""), new BMSModel.JudgeType(null, null, null), 100, BMSON_JUDGERANK);
        expect(decodeBmson(", \"judge_rank\": 100"), new BMSModel.JudgeType(null, null, 100), 100, BMSON_JUDGERANK);
        expect(decodeBmson(", \"judge_rank\": 3"), new BMSModel.JudgeType(null, null, 3), 3, BMS_RANK);
        expect(decodeBmson(", \"judge_rank\": -1"), new BMSModel.JudgeType(null, null, -1), 2, BMS_RANK);
        expect(decodeBmson(", \"judge_rank\": null"), new BMSModel.JudgeType(null, null, null), 0, BMS_RANK);

        var model = decodeBms("#RANK 0\n#DEFEXRANK 140\n");
        model.setJudgerank(105);
        model.setJudgerankType(BMSON_JUDGERANK);
        expect(model, new BMSModel.JudgeType(0, 140, null), 105, BMSON_JUDGERANK);
        System.out.println("JudgeTypeTest passed");
    }

    private static BMSModel decodeBms(String rankHeaders) {
        String chart = "#PLAYER 1\n#TITLE Test\n#BPM 120\n#WAV01 hit.wav\n" + rankHeaders + "#00111:01\n";
        return new BMSDecoder().decode(chart.getBytes(StandardCharsets.US_ASCII), "test.bms", false, null);
    }

    private static BMSModel decodeBmson(String rankField) {
        String chart = """
                {
                  "version": "1.0.0",
                  "info": {"title": "Test", "init_bpm": 120%s},
                  "lines": [{"y": 0}, {"y": 960}],
                  "sound_channels": [{"name": "hit.wav", "notes": [{"x": 1, "y": 240, "l": 0, "c": false}]}]
                }
                """.formatted(rankField);
        var source = new ByteArrayChartSource("test.bmson", chart.getBytes(StandardCharsets.UTF_8));
        return new BMSONDecoder(0).decode(new ChartInformation(source, 0, null));
    }

    private static void expect(BMSModel model, BMSModel.JudgeType source, int legacyValue, BMSModel.JudgeRankType legacyType) {
        if (model == null || !source.equals(model.getJudgeType())
                || model.getJudgerank() != legacyValue || model.getJudgerankType() != legacyType) {
            throw new AssertionError("Expected source " + source + " and legacy " + legacyValue + "/" + legacyType
                    + ", got " + (model == null ? null
                    : model.getJudgeType() + " and " + model.getJudgerank() + "/" + model.getJudgerankType()));
        }
    }
}
