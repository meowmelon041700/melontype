import com.kingzcheung.xime.rime.RimeEngine;
import java.io.File;
import java.util.Arrays;

/** Isolated Chinese T9 replay using the release's bundled dictionaries. */
public final class T9EnglishLearningProbe {
    public static void main(String[] args) throws Exception {
        String target = args.length > 2 ? args[2] : "gemini";
        RimeEngine.loadReplayLibrary(args[0]);
        RimeEngine engine = new RimeEngine();
        engine.nativeInitialize(args[1], args[1]);
        try {
            engine.nativeEnsureT9SchemaPatches("t9_pinyin");
            if (!new File(args[1], "build/t9_pinyin.schema.yaml").isFile()) {
                engine.nativeStartMaintenance(true);
                long deadline = System.currentTimeMillis() + 300_000;
                while (engine.nativeIsMaintaining()) {
                    if (System.currentTimeMillis() > deadline) throw new AssertionError("Rime deployment timeout");
                    Thread.sleep(100);
                }
            }
            if (!engine.nativeCreateSession() || !engine.nativeSwitchSchema("t9_pinyin")) {
                throw new AssertionError("Chinese T9 is unavailable");
            }
            engine.nativeSetOption("ascii_mode", false);
            dump(engine, "24");
            dump(engine, T9MixedLearnProbe.digits("nihao"));
            for (int picks = 0; picks <= 10; picks++) {
                T9MixedLearnProbe.type(engine, "436464");
                String[][] rows = T9MixedLearnProbe.rows(engine);
                int rank = T9MixedLearnProbe.rank(rows, target);
                if (rank <= 0) throw new AssertionError(target + " missing: " + T9MixedLearnProbe.head(rows, 10));
                String[] selected = rows[rank - 1];
                boolean full = picks < 10 && engine.nativeT9SelectCandidate(selected[1], selected[0], selected[0].length());
                boolean learned = full && engine.nativeT9Memorize(selected[0], "");
                System.out.printf("GEMINI picks=%d rank=%d row=%s full=%b learned=%b top=%s%n",
                    picks, rank, Arrays.toString(selected), full, learned, T9MixedLearnProbe.head(rows, 12));
            }
        } finally {
            engine.nativeDestroy();
        }
    }

    private static void dump(RimeEngine engine, String code) throws Exception {
        T9MixedLearnProbe.type(engine, code);
        System.out.println("CONTROL " + code + " " + T9MixedLearnProbe.head(T9MixedLearnProbe.rows(engine), 12));
    }
}
