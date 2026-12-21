import com.kingzcheung.xime.rime.RimeEngine;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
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
        checkLearnedPhrase(engine);
        System.out.println("REOPEN " + PHRASE + " persisted");
        require(hasLearnedText(engine, "油"), "selected character did not persist");
        checkHidden(engine);
        require(engine.nativeRestoreT9Candidate("43", "和"), "could not restore the built-in character");
        engine.nativeRefreshComposition();
        require(rank(engine, "和") > 0, "restored candidate still missing at 43");
        checkCharacterContexts(engine, "个", "和");
        checkPickedWordOrder(engine, false);
        checkPickedEnglishWord(engine, false);
        System.out.println("REOPEN code-specific deletion persisted and could be restored");
        return;
      }
      checkPausedMenu(engine);
      require(!hasLearnedText(engine, PHRASE), "phrase was already learned in the clean dictionary");

      selectSentence(engine, true, false);
      require(!hasLearnedText(engine, PHRASE) && !hasLearnedText(engine, "油"), "abandoned selection was learned");
      selectSentence(engine, false, true);
      require(!hasLearnedText(engine, PHRASE) && !hasLearnedText(engine, "油"), "automatic selection was learned separately");

      engine.nativeSetIncognito(true);
      selectSentence(engine, true, true);
      engine.nativeSetIncognito(false);
      require(!hasLearnedText(engine, PHRASE) && !hasLearnedText(engine, "油"), "incognito selection was learned");

      selectSentence(engine, true, true);
      checkLearnedPhrase(engine);
      require(hasLearnedText(engine, "油") && !hasLearnedText(engine, "我"), "manual and automatic characters were not distinguished");
      System.out.println("LEARN manual character 油 and phrase " + PHRASE + " after committing " + SENTENCE);
      checkPickedWordOrder(engine, true);
      checkPickedEnglishWord(engine, true);
      checkLearningOrder(engine);
      checkRepeatedCharacterChoice(engine);
      checkChangedCharacterHabit(engine);
      checkCodeDeletion(engine);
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

  private static int rank(RimeEngine e, String text) {
    return T9MixedLearnProbe.rank(e.nativeInspectCandidates(500), text);
  }

  private static void pickUntilAhead(RimeEngine e, String word, String rival) {
    for (int attempt = 0; attempt <= 16; attempt++) {
      type(e, "43");
      int wanted = rank(e, word), other = rank(e, rival);
      require(wanted > 0 && other > 0, "both characters should be offered for 43");
      if (wanted < other) {
        System.out.println("RANK " + word + " above " + rival + " after " + attempt + " picks");
        return;
      }
      if (attempt == 16) break;
      pick(e, word, true, true);
      require(e.nativeT9Memorize(word, ""), "could not learn " + word);
    }
    throw new AssertionError("repeated picks did not promote " + word);
  }

  private static void checkLearningOrder(RimeEngine e) {
    pickUntilAhead(e, "和", "个");
    pickUntilAhead(e, "个", "和");
    pickUntilAhead(e, "和", "个");
  }

  private static void checkChangedCharacterHabit(RimeEngine e) throws Exception {
    for (int i = 0; i < 32; ++i) {
      type(e, "43");
      pick(e, "和", true, true);
      require(e.nativeT9Memorize("和", ""), "could not save an older choice of 和");
    }
    // Age the previously selected characters using ordinary commits of another reading.
    for (int i = 0; i < 700; ++i)
      require(e.nativeT9Memorize("昨", "zuo"), "could not advance the user dictionary");
    type(e, "43");
    require(rank(e, "和") < rank(e, "个"), "fixture did not establish the old preference");
    for (int i = 0; i < 4; ++i) {
      e.nativeSetT9LeftContext("个".repeat(i));
      type(e, "43");
      pick(e, "个", true, true);
      require(e.nativeT9Memorize("个", ""), "could not save a recent choice of 个");
    }
    require(hasLearnedText(e, "个"), "个 did not reach the user dictionary");
    checkCharacterContexts(e, "个", "和");
  }

  private static void checkRepeatedCharacterChoice(RimeEngine e) throws Exception {
    for (int i = 0; i < 4; ++i) {
      e.nativeSetT9LeftContext(i == 0 ? "我和" : "个".repeat(i));
      type(e, "43");
      pick(e, "个", true, true);
      require(e.nativeT9Memorize("个", ""), "could not save a selected single character");
    }
    require(hasLearnedText(e, "个"), "selected single character was not saved");
    checkCharacterContexts(e, "个", "和");
  }

  private static void checkPickedWordOrder(RimeEngine e, boolean learn) {
    if (learn) {
      type(e, "944326");
      pick(e, "指导", true, true);
      require(e.nativeT9Memorize("指导", ""), "could not save 指导");
      type(e, "944326");
      int picked = rank(e, "指导"), bundled = rank(e, "知道");
      require(picked > 0 && picked < bundled,
          "a single confirmed choice should outrank the bundled candidate");
      pick(e, "直到", true, true);
      require(e.nativeT9Memorize("直到", ""), "could not save 直到");
      for (int i = 0; i < 700; ++i)
        require(e.nativeT9Memorize("昨", "zuo"), "could not advance the user dictionary");
    }
    type(e, "944326");
    int teaching = rank(e, "指导"), until = rank(e, "直到"), know = rank(e, "知道");
    System.out.println("PICKED 944326: 指导=" + teaching + ", 直到=" + until + ", 知道=" + know);
    require(teaching > 0 && until > 0 && know > Math.max(teaching, until),
        "both picked words must stay ahead of the bundled candidate");
  }

  private static void checkPickedEnglishWord(RimeEngine e, boolean learn) {
    e.nativeSetOption("cyime_mixed_input", true);
    if (learn) {
      type(e, "436464");
      pick(e, "gemini", true, true);
      require(e.nativeT9Memorize("gemini", ""), "could not save gemini");
    }
    type(e, "436464");
    int position = rank(e, "gemini");
    System.out.println("PICKED 436464: gemini=" + position);
    require(position == 1, "an exact selected English word should precede unpicked words in Chinese T9");
    e.nativeSetOption("cyime_mixed_input", false);
  }

  private static void checkCharacterContexts(RimeEngine e, String word, String rival) {
    for (String context : new String[] {"", "我和", "我与", "和平", "在我", "个个个", "一", "你", "共和"}) {
      e.nativeSetT9LeftContext(context);
      type(e, "43");
      int wanted = rank(e, word), other = rank(e, rival);
      System.out.println("SINGLE 43 with [" + context + "]: " + word + "=" + wanted + ", " + rival + "=" + other);
      require(wanted > 0 && other > 0 && wanted < other, "repeated single-character choices lost to the context");
    }
    e.nativeSetT9LeftContext(null);
  }

  private static void checkHidden(RimeEngine e) {
    type(e, "486");
    require(rank(e, "和") > 0, "the other reading of 和 disappeared");
    type(e, "43");
    require(rank(e, "个") > 0 && rank(e, "和") < 0, "only 和 should be hidden at 43");
  }

  private static void checkCodeDeletion(RimeEngine e) {
    type(e, "43");
    int index = rank(e, "和") - 1;
    require(index >= 0 && e.nativeHideT9Candidate(index, true, "个").isEmpty(),
        "deletion accepted a candidate identity mismatch");
    require("43".equals(e.nativeHideT9Candidate(index, true, "和")), "could not hide 和 at 43");
    require(rank(e, "和") < 0, "deletion did not refresh the active menu");
    checkHidden(e);
    System.out.println("HIDE 和 unavailable at 43 and still available at 486");
  }

  private static boolean hasLearnedText(RimeEngine e, String text) throws Exception {
    Path snapshot = Files.createTempFile("t9-user-", ".userdb.txt");
    try {
      require(e.nativeExportUserDict(snapshot.toString()), "could not export the Chinese user dictionary");
      return Files.readAllLines(snapshot).stream()
          .map(line -> line.split("\t"))
          .anyMatch(fields -> fields.length >= 3 && !fields[0].startsWith("#")
              && (fields[0].equals(text) || fields[1].equals(text)));
    } finally {
      Files.deleteIfExists(snapshot);
    }
  }

  private static void checkLearnedPhrase(RimeEngine e) throws Exception {
    boolean learned = hasLearnedText(e, PHRASE);
    type(e, T9MixedLearnProbe.digits(READING));
    String[][] rows = e.nativeInspectCandidates(100);
    int rank = T9MixedLearnProbe.rank(rows, PHRASE);
    System.out.println("LEARN saved=" + learned + ", rank=" + rank +
        (rank > 0 ? ", type=" + rows[rank - 1][2] : ", menu=" + T9MixedLearnProbe.head(rows, 16)));
    require(learned, "explicit picks were not saved separately");
    require(rank > 0, "the learned phrase was not offered on its own");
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
