import com.kingzcheung.xime.rime.RimeEngine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Reproduce explicit lowercase choices with the dedicated English T9 scheme and real bundled dictionaries. */
public final class T9EnglishLetterCaseProbe {
  public static void main(String[] args) throws Exception {
    String user = args[1];
    boolean baseline = args.length > 2 && args[2].equals("baseline");
    boolean expandedDictionary = args.length > 2 && args[2].equals("expanded-dictionary");
    RimeEngine.loadReplayLibrary(args[0]);
    RimeEngine engine = new RimeEngine();
    engine.nativeInitialize(user, user);
    try {
      if (expandedDictionary || !Files.isRegularFile(Path.of(user, "build/cyime_english_t9.schema.yaml"))) {
        engine.nativeStartMaintenance(true);
        long deadline = System.currentTimeMillis() + 300_000;
        while (engine.nativeIsMaintaining()) {
          require(System.currentTimeMillis() < deadline, "deployment timeout");
          Thread.sleep(100);
        }
      }
      require(engine.nativeCreateSession() && engine.nativeSwitchSchema("cyime_english_t9"), "no English T9 session");
      engine.nativeSetOption("ascii_mode", false);
      // Simulate a phone that has previously selected the uppercase dictionary spelling.
      Files.writeString(Path.of(user, "cyime_t9_en_picks.txt"), "UPS\n");
      checkUps(engine, baseline ? "UPS" : "ups");
      if (expandedDictionary) checkSupplement(engine);
      if (!baseline) {
        engine.nativeSetOption("_cyime_t9_en_picks_off", true);
        checkUps(engine, "ups");
        type(engine, "43556");
        choose(engine, "hello");
        String[][] rows = engine.nativeInspectCandidates(100);
        require(rows.length > 0 && rows[0][0].equals("hello") && count(engine, "hello") == 1,
            "expected one leading hello for " + engine.nativeGetInput() + ": " + Arrays.deepToString(rows));
        checkApostrophes(engine);
      }
    } finally {
      engine.nativeDestroy();
    }
  }

  private static void checkApostrophes(RimeEngine engine) {
    type(engine, "37483717");
    require(count(engine, "driver's") == 1, "the separator must produce the possessive of driver");
    choose(engine, "drivers");
    require(count(engine, "driver's") == 1, "choosing letters must keep the apostrophe");
    for (String[] example : new String[][] {
        {"37483717", "driver's"}, {"37483771", "drivers'"}, {"416", "I'm"}}) {
      type(engine, example[0]);
      String[][] rows = engine.nativeInspectCandidates(30);
      int rank = 0;
      while (rank < rows.length && !rows[rank][0].equalsIgnoreCase(example[1])) ++rank;
      require(rank < rows.length, "missing " + example[1] + ": " + Arrays.deepToString(rows));
      require(engine.nativeSelectCandidateByGlobalIndex(rank) && example[1].equalsIgnoreCase(engine.nativeCommit()),
          "could not commit " + example[1]);
    }
  }

  private static void checkSupplement(RimeEngine e) {
    for (String[] example : new String[][] {
        {"94533473", "wildfire"}, {"2383774625", "aftershock"}, {"33493728466", "dehydration"},
        {"22257822233", "backstabbed"}, {"68377322833", "overreacted"}, {"74337837733", "sidestepped"}}) {
      type(e, example[0]);
      String[][] rows = e.nativeInspectCandidates(20);
      require(rows.length > 0 && rows[0][0].equals(example[1]), "missing first candidate " + example[1]);
      require(e.nativeSelectCandidateByGlobalIndex(0) && example[1].equals(e.nativeCommit()), "could not commit " + example[1]);
      System.out.println(example[0] + " -> " + example[1] + " (first, committed)");
    }
    // beck, an original entry with weight 1, shares its code with the supplemental beak.
    type(e, "2325");
    String[][] rows = e.nativeInspectCandidates(20);
    require(rows.length > 1 && rows[0][0].equals("beck") && count(e, "beak") == 1,
        "supplement disturbed the existing candidate order: " + Arrays.deepToString(rows));
    System.out.println("2325 preserves beck ahead of beak");
  }

  private static void checkUps(RimeEngine e, String expected) {
    type(e, "877");
    require(count(e, "UPS") == 1, "the numeric code must still offer UPS");
    choose(e, "up");
    require(count(e, "UPS") == 1, "partial choices must still offer UPS");
    require(count(e, "ups") == 0, "a digit has been mistaken for a fixed letter");
    choose(e, "s");
    String[][] rows = e.nativeInspectCandidates(20);
    require(rows.length > 0 && rows[0][0].equals(expected), "unexpected first candidate: " + Arrays.deepToString(rows));
    require(count(e, "UPS") == 1 && count(e, expected) == 1, "case alternatives missing or duplicated");
    require(e.nativeSelectCandidateByGlobalIndex(0) && expected.equals(e.nativeCommit()), "unexpected committed spelling");
    System.out.println("877 + u/p/s -> " + expected + ", UPS available");
  }

  private static long count(RimeEngine e, String spelling) {
    return Arrays.stream(e.nativeInspectCandidates(100)).filter(row -> row[0].equals(spelling)).count();
  }

  private static void choose(RimeEngine e, String letters) {
    for (char letter : letters.toCharArray()) {
      require(e.nativeT9SelectPinyinDirect(Character.toString(letter), 1), "letter pick failed: " + letter);
      e.nativeT9FlushRimeInput();
    }
  }

  private static void type(RimeEngine e, String digits) {
    e.nativeT9ClearComposition(1);
    e.nativeT9FlushRimeInput();
    for (char digit : digits.toCharArray()) {
      require(e.nativeProcessKey(digit, 0), "unhandled key " + digit);
      e.nativeT9FlushRimeInput();
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
