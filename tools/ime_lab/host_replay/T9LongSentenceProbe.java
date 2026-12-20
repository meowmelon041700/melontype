import com.kingzcheung.xime.rime.RimeEngine;
import java.io.File;
import java.util.Arrays;

/** Replay the Chinese T9 fast menu, idle spelling correction and explicit phrase learning. */
public final class T9LongSentenceProbe {
  private static final String PHRASE = "好油啊";
  private static final String READING = "haoyoua";
  private static final String SENTENCE = "我好油啊好看";

  public static void main(String[] args) throws Exception {
    RimeEngine.loadReplayLibrary(args[0]);
    RimeEngine engine = new RimeEngine();
    engine.nativeInitialize(args[1], args[1]);
    try {
      engine.nativeEnsureT9SchemaPatches("t9_pinyin");
      if (!new File(args[1], "build/t9_pinyin.schema.yaml").isFile()) {
        engine.nativeStartMaintenance(true);
        long deadline = System.currentTimeMillis() + 300_000;
        while (engine.nativeIsMaintaining()) {
          require(System.currentTimeMillis() < deadline, "deployment timeout");
          Thread.sleep(100);
        }
      }
      require(engine.nativeCreateSession() && engine.nativeSwitchSchema("t9_pinyin"), "no Chinese T9 session");
      engine.nativeSetOption("ascii_mode", false);
      if (args.length == 3 && args[2].equals("reopen")) {
        require(isLearned(engine), "selected phrase did not persist");
        System.out.println("REOPEN " + PHRASE + " persisted");
        return;
      }
      checkPausedMenu(engine);
      require(!isLearned(engine), "phrase was already learned in the clean dictionary");

      selectSentence(engine, true, false);
      require(!isLearned(engine), "abandoned selection was learned");
      selectSentence(engine, false, true);
      require(!isLearned(engine), "automatic selection was learned separately");

      engine.nativeSetOption("_cyime_incognito", true);
      selectSentence(engine, true, true);
      engine.nativeSetOption("_cyime_incognito", false);
      require(!isLearned(engine), "incognito selection was learned");

      selectSentence(engine, true, true);
      require(isLearned(engine), "explicit picks were not learned separately");
      System.out.println("LEARN " + PHRASE + " is a user phrase after committing " + SENTENCE);
    } finally {
      engine.nativeDestroy();
    }
  }

  private static void checkPausedMenu(RimeEngine e) {
    String input = "946476642875264524", target = "形容不上来";
    e.nativeSetOption("cyime_t9_typing_correction", false);
    type(e, input);
    String[][] plain = e.nativeInspectCandidates(5);
    e.nativeSetOption("cyime_t9_typing_correction", true);
    type(e, input);
    String[][] fast = e.nativeInspectCandidates(5);
    require(plain.length > 0 && Arrays.deepEquals(plain, fast), "fast menu changed with typing correction enabled");
    require(T9MixedLearnProbe.rank(fast, target) < 0, "correction leaked into the fast menu");
    e.nativeSetCaret(input.length() - 1);
    require(!e.nativeRefineOmission(), "idle correction ran with the caret inside the input");
    e.nativeSetCaret(input.length());
    require(e.nativeRefineOmission(), "idle correction produced no menu");
    require(T9MixedLearnProbe.rank(e.nativeInspectCandidates(5), target) > 0, "idle correction missed " + target);
    require(e.nativeGetInput().equals(input), "idle correction changed the keys");
    type(e, input);
    require(Arrays.deepEquals(fast, e.nativeInspectCandidates(5)), "idle results leaked into another fast menu");
    e.nativeSetOption("cyime_t9_typing_correction", false);
    System.out.println("PAUSE exact menu first, " + target + " added after idle");
  }

  private static void selectSentence(RimeEngine e, boolean explicit, boolean commit) {
    type(e, T9MixedLearnProbe.digits("wo" + READING + "haokan"));
    pick(e, "我", false, false);
    pick(e, "好", explicit, false);
    pick(e, "油", explicit, false);
    pick(e, "啊", explicit, false);
    if (commit) {
      pick(e, "好看", false, true);
      require(e.nativeT9Memorize(SENTENCE, ""), "whole sentence capture failed");
    }
    clear(e);
  }

  private static void pick(RimeEngine e, String word, boolean explicit, boolean full) {
    String before = e.nativeGetInput();
    String[][] rows = e.nativeInspectCandidates(500);
    int rank = T9MixedLearnProbe.rank(rows, word);
    require(rank > 0, word + " missing for " + e.nativeGetInput() + ": " + T9MixedLearnProbe.head(rows, 12));
    require(e.nativeT9SelectCandidateWithLearning(rows[rank - 1][1], word, word.length(), explicit) == full,
        "incorrect consumption for " + word);
    e.nativeT9FlushRimeInput();
    if (!full) {
      // ImeKeyRouter also sends the remaining digits to Rime after a partial choice.
      String remaining = e.nativeT9GetRemainingDigits();
      require(!remaining.isEmpty() && remaining.length() < before.length(), "no digits consumed for " + word);
      e.nativeSetInput(remaining);
      e.nativeT9FlushRimeInput();
    }
  }

  private static boolean isLearned(RimeEngine e) {
    type(e, T9MixedLearnProbe.digits(READING));
    return Arrays.stream(e.nativeInspectCandidates(100))
        .anyMatch(row -> row[0].equals(PHRASE) && row[2].equals("user_phrase"));
  }

  private static void clear(RimeEngine e) {
    e.nativeT9ClearComposition(1);
    e.nativeT9FlushRimeInput();
  }

  private static void type(RimeEngine e, String input) {
    clear(e);
    for (char digit : input.toCharArray()) {
      require(e.nativeProcessKey(digit, 0), "unhandled key " + digit);
      e.nativeT9FlushRimeInput();
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
