#pragma once

#include <string>

namespace rime {

inline constexpr size_t kT9PauseCorrectionMinDigits = 12;
inline constexpr size_t kT9PauseCorrectionWindow = 32;
inline thread_local bool t9_typing_correction_on_pause = false;

inline bool IsLongT9DigitInput(const std::string& input) {
  return input.size() >= kT9PauseCorrectionMinDigits &&
         input.find_first_not_of("23456789") == std::string::npos;
}

}  // namespace rime
