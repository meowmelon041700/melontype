#ifndef CYIME_T9_ENGLISH_TRANSLATOR_H_
#define CYIME_T9_ENGLISH_TRANSLATOR_H_
#ifndef T9_ALGO_ONLY_BUILD
#include <rime/gear/table_translator.h>
#include <rime/gear/poet.h>
#include <rime/gear/unity_table_encoder.h>
#include <rime/schema.h>
#include <rime/ticket.h>
namespace rime {
class T9EnglishTranslator : public TableTranslator {
 public:
  explicit T9EnglishTranslator(const Ticket& ticket) : TableTranslator(ticket) {
    if (ticket.schema) {
      ticket.schema->config()->GetBool(name_space_ + "/digit_suffixes", &digit_suffixes_);
      ticket.schema->config()->GetBool(name_space_ + "/letter_picks", &letter_picks_);
      ticket.schema->config()->GetInt(name_space_ + "/completion_min_keys", &completion_min_keys_);
      ticket.schema->config()->GetInt(name_space_ + "/completion_limit", &completion_limit_);
      ticket.schema->config()->GetString(name_space_ + "/completion_keys", &completion_keys_);
      ticket.schema->config()->GetDouble(name_space_ + "/exact_quality", &exact_quality_);
      ticket.schema->config()->GetDouble(name_space_ + "/common_short_quality", &common_short_quality_);
      ticket.schema->config()->GetDouble(name_space_ + "/common_short_min_count", &common_short_min_count_);
    }
  }
  an<Translation> Query(const string& input, const Segment& segment) override;

 private:
  // 英文九键（自定义版）：左栏点过字母后输入是 "t'g"、"h'e'4"，按数字查词，只留对应位置是所点字母的词。
  an<Translation> QueryLetterPicks(const string& input, const Segment& segment);
  bool letter_picks_ = false;
  // 从第几个键起给补全（英文九键设 2）；默认 4，中文九键里短输入仍以中文为主。
  int completion_min_keys_ = 4;
  // "word" + remaining digits (steam42); off by default, they crowd out Chinese words.
  bool digit_suffixes_ = false;
  // Words that start with the typed keys (termin… for terminal), most common first; 0 = whole words only.
  int completion_limit_ = 0;
  // Keys that may start a completion: nine-key digits, or the 14-key keys (QETUOADGJZCBlm).
  string completion_keys_ = "23456789";
  // Quality of a whole word not learned yet (exact match of every key); unset keeps initial_quality.
  double exact_quality_ = -1e10;
  // Quality of a short English word common in Chinese text, typed letter for letter (ok for OJ; t9_english_translator.cc,
  // CommonShortWord), when it is higher than the word's own; unset: off.
  double common_short_quality_ = -1e10;
  // A stricter floor for those words than the common line, as a count in cyime_english_weights.txt (ok 192914,
  // app 109098, you 84120); 0 keeps the common line alone.
  double common_short_min_count_ = 0;
};
}  // namespace rime
#endif
#endif
