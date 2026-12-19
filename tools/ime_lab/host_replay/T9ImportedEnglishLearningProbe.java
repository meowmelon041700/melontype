import com.kingzcheung.xime.rime.RimeEngine;
import java.io.File;
import java.util.Arrays;

/**
 * Replays Chinese T9 selections with an isolated data directory whose t9_pinyin
 * schema includes the app's imported English table with the word Gemini.
 * Compile with T9MixedLearnProbe and android_replay/RimeEngine.
 */
public final class T9ImportedEnglishLearningProbe {
  public static void main(String[] args) throws Exception {
    RimeEngine.loadReplayLibrary(args[0]);
    String user = args[1], mode = args[2];
    RimeEngine engine = new RimeEngine();
    engine.nativeInitialize(user, user);
    try {
      engine.nativeEnsureT9SchemaPatches("t9_pinyin");
      if (!new File(user, "build/t9_pinyin.schema.yaml").isFile()) {
        engine.nativeStartMaintenance(true);
        long deadline = System.currentTimeMillis() + 300_000;
        while (engine.nativeIsMaintaining()) {
          check(System.currentTimeMillis() < deadline, "deployment timeout");
          Thread.sleep(100);
        }
      }
      check(engine.nativeCreateSession() && engine.nativeSwitchSchema("t9_pinyin"), "Chinese T9 is unavailable");
      engine.nativeSetOption("ascii_mode", false);
      for (String code : new String[] {"24", "64426"}) {
        T9MixedLearnProbe.type(engine, code);
        System.out.println("CONTROL " + code + " " + T9MixedLearnProbe.head(T9MixedLearnProbe.rows(engine), 10));
      }
      String code = "436464", target = "Gemini";
      if (mode.equals("compete")) {
        compete(engine, code, "革命", target);
        compete(engine, code, target, "革命");
        return;
      }
      int initial = 0;
      int attempts = mode.equals("reopen") ? 0 : 10;
      for (int picks = 0; picks <= attempts; picks++) {
        T9MixedLearnProbe.type(engine, code);
        String[][] rows = T9MixedLearnProbe.rows(engine);
        int rank = T9MixedLearnProbe.rank(rows, target);
        check(rank > 0, target + " is absent: " + T9MixedLearnProbe.head(rows, 10));
        String[] candidate = rows[rank - 1];
        System.out.printf("PICKS %d rank=%d candidate=%s top=%s%n",
            picks, rank, Arrays.toString(candidate), T9MixedLearnProbe.head(rows, 10));
        if (picks == 0) initial = rank;
        if (picks < attempts) {
          check(engine.nativeT9SelectCandidate(candidate[1], target, target.length()), "selection did not consume the code");
          boolean learned = engine.nativeT9Memorize(target, "");
          System.out.println("MEMORIZE " + learned);
          check(learned != mode.equals("baseline"), "unexpected memorization result");
        } else if (mode.equals("baseline")) {
          check(rank == initial && candidate[2].equals("table"), "could not reproduce the original behavior");
        } else {
          check(candidate[2].equals("user_table"), "learned word is absent from the user dictionary");
          if (mode.equals("fixed")) check(rank < initial, "learning did not move the word up");
        }
      }
    } finally {
      engine.nativeDestroy();
    }
  }

  private static void compete(RimeEngine engine, String code, String selected, String rival) throws Exception {
    for (int picks = 0; picks <= 20; picks++) {
      T9MixedLearnProbe.type(engine, code);
      String[][] rows = T9MixedLearnProbe.rows(engine);
      int rank = T9MixedLearnProbe.rank(rows, selected), rivalRank = T9MixedLearnProbe.rank(rows, rival);
      check(rank > 0 && rivalRank > 0, "both full-code candidates must be offered");
      if (rank < rivalRank) {
        check(picks > 0, selected + " was already ahead of " + rival);
        System.out.printf("COMPETE %s overtook %s after %d picks%n", selected, rival, picks);
        return;
      }
      if (picks == 20) break;
      check(engine.nativeT9SelectCandidate(rows[rank - 1][1], selected, selected.length()),
          "selection did not consume the code");
      check(engine.nativeT9Memorize(selected, ""), selected + " was not learned");
    }
    throw new AssertionError("repeated choices did not move " + selected + " ahead of " + rival);
  }

  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
}
