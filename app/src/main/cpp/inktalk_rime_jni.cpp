// InkTalk native Rime bridge. This file is released under the project MIT
// license.

#include <jni.h>

#include <android/log.h>
#include <rime_api.h>

#include <algorithm>
#include <cstdint>
#include <exception>
#include <limits>
#include <mutex>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

extern void rime_require_module_core();
extern void rime_require_module_dict();
extern void rime_require_module_gears();
extern void rime_require_module_levers();

namespace {

constexpr char kLogTag[] = "InkTalkRime";
constexpr int kMaximumCandidateLimit = 2048;

std::mutex g_mutex;
RimeApi *g_api = nullptr;
RimeSessionId g_session = 0;
bool g_rime_initialized = false;
std::int64_t g_generation = 0;
std::int64_t g_next_generation = 1;
std::int64_t g_latest_request_id = 0;
std::string g_shared_directory;
std::string g_user_directory;
std::string g_schema_id;

void LogError(const char *message) {
  __android_log_write(ANDROID_LOG_ERROR, kLogTag, message);
}

void AppendUtf8(uint32_t code_point, std::string *output) {
  if (code_point <= 0x7f) {
    output->push_back(static_cast<char>(code_point));
  } else if (code_point <= 0x7ff) {
    output->push_back(static_cast<char>(0xc0 | (code_point >> 6)));
    output->push_back(static_cast<char>(0x80 | (code_point & 0x3f)));
  } else if (code_point <= 0xffff) {
    output->push_back(static_cast<char>(0xe0 | (code_point >> 12)));
    output->push_back(static_cast<char>(0x80 | ((code_point >> 6) & 0x3f)));
    output->push_back(static_cast<char>(0x80 | (code_point & 0x3f)));
  } else {
    output->push_back(static_cast<char>(0xf0 | (code_point >> 18)));
    output->push_back(static_cast<char>(0x80 | ((code_point >> 12) & 0x3f)));
    output->push_back(static_cast<char>(0x80 | ((code_point >> 6) & 0x3f)));
    output->push_back(static_cast<char>(0x80 | (code_point & 0x3f)));
  }
}

std::optional<std::string> JavaStringToUtf8(JNIEnv *env, jstring value) {
  if (!value)
    return std::nullopt;
  const jsize length = env->GetStringLength(value);
  const jchar *chars = env->GetStringChars(value, nullptr);
  if (!chars)
    return std::nullopt;
  struct StringCharsScope {
    JNIEnv *env;
    jstring value;
    const jchar *chars;
    ~StringCharsScope() { env->ReleaseStringChars(value, chars); }
  } chars_scope{env, value, chars};

  std::string result;
  result.reserve(static_cast<size_t>(length) * 3);
  for (jsize index = 0; index < length; ++index) {
    uint32_t code_point = chars[index];
    if (code_point >= 0xd800 && code_point <= 0xdbff) {
      if (index + 1 < length) {
        const uint32_t low = chars[index + 1];
        if (low >= 0xdc00 && low <= 0xdfff) {
          code_point =
              0x10000 + ((code_point - 0xd800) << 10) + (low - 0xdc00);
          ++index;
        } else {
          code_point = 0xfffd;
        }
      } else {
        code_point = 0xfffd;
      }
    } else if (code_point >= 0xdc00 && code_point <= 0xdfff) {
      code_point = 0xfffd;
    }
    AppendUtf8(code_point, &result);
  }
  if (result.find('\0') != std::string::npos)
    return std::nullopt;
  return result;
}

uint32_t DecodeUtf8CodePoint(std::string_view input, size_t *offset) {
  const auto replacement = [&]() {
    ++(*offset);
    return uint32_t{0xfffd};
  };
  const uint8_t first = static_cast<uint8_t>(input[*offset]);
  if (first <= 0x7f) {
    ++(*offset);
    return first;
  }

  int continuation_count = 0;
  uint32_t code_point = 0;
  uint32_t minimum = 0;
  if ((first & 0xe0) == 0xc0) {
    continuation_count = 1;
    code_point = first & 0x1f;
    minimum = 0x80;
  } else if ((first & 0xf0) == 0xe0) {
    continuation_count = 2;
    code_point = first & 0x0f;
    minimum = 0x800;
  } else if ((first & 0xf8) == 0xf0) {
    continuation_count = 3;
    code_point = first & 0x07;
    minimum = 0x10000;
  } else {
    return replacement();
  }

  if (*offset + static_cast<size_t>(continuation_count) >= input.size()) {
    return replacement();
  }
  for (int index = 1; index <= continuation_count; ++index) {
    const uint8_t next = static_cast<uint8_t>(input[*offset + index]);
    if ((next & 0xc0) != 0x80)
      return replacement();
    code_point = (code_point << 6) | (next & 0x3f);
  }
  if (code_point < minimum || code_point > 0x10ffff ||
      (code_point >= 0xd800 && code_point <= 0xdfff)) {
    return replacement();
  }
  *offset += static_cast<size_t>(continuation_count) + 1;
  return code_point;
}

jstring Utf8ToJavaString(JNIEnv *env, std::string_view input) {
  std::vector<jchar> utf16;
  utf16.reserve(input.size());
  size_t offset = 0;
  while (offset < input.size()) {
    const uint32_t code_point = DecodeUtf8CodePoint(input, &offset);
    if (code_point <= 0xffff) {
      utf16.push_back(static_cast<jchar>(code_point));
    } else {
      const uint32_t value = code_point - 0x10000;
      utf16.push_back(static_cast<jchar>(0xd800 + (value >> 10)));
      utf16.push_back(static_cast<jchar>(0xdc00 + (value & 0x3ff)));
    }
  }
  if (utf16.size() > static_cast<size_t>(std::numeric_limits<jsize>::max())) {
    return nullptr;
  }
  return env->NewString(utf16.data(), static_cast<jsize>(utf16.size()));
}

jobjectArray MakeJavaStringArray(JNIEnv *env,
                                 const std::vector<std::string> &values) {
  jclass string_class = env->FindClass("java/lang/String");
  if (!string_class)
    return nullptr;
  jobjectArray array = env->NewObjectArray(static_cast<jsize>(values.size()),
                                           string_class, nullptr);
  env->DeleteLocalRef(string_class);
  if (!array)
    return nullptr;

  for (size_t index = 0; index < values.size(); ++index) {
    jstring value = Utf8ToJavaString(env, values[index]);
    if (!value)
      return nullptr;
    env->SetObjectArrayElement(array, static_cast<jsize>(index), value);
    env->DeleteLocalRef(value);
    if (env->ExceptionCheck())
      return nullptr;
  }
  return array;
}

void RequireStaticModules() {
  rime_require_module_core();
  rime_require_module_dict();
  rime_require_module_gears();
  rime_require_module_levers();
}

bool HasRequiredApi(RimeApi *api) {
  return api && RIME_API_AVAILABLE(api, setup) &&
         RIME_API_AVAILABLE(api, initialize) &&
         RIME_API_AVAILABLE(api, finalize) &&
         RIME_API_AVAILABLE(api, start_maintenance) &&
         RIME_API_AVAILABLE(api, join_maintenance_thread) &&
         RIME_API_AVAILABLE(api, create_session) &&
         RIME_API_AVAILABLE(api, destroy_session) &&
         RIME_API_AVAILABLE(api, clear_composition) &&
         RIME_API_AVAILABLE(api, set_input) &&
         RIME_API_AVAILABLE(api, candidate_list_begin) &&
         RIME_API_AVAILABLE(api, candidate_list_next) &&
         RIME_API_AVAILABLE(api, candidate_list_end) &&
         RIME_API_AVAILABLE(api, select_candidate) &&
         RIME_API_AVAILABLE(api, get_commit) &&
         RIME_API_AVAILABLE(api, free_commit) &&
         RIME_API_AVAILABLE(api, select_schema);
}

void DrainCommitLocked() {
  if (!g_api || !g_session)
    return;
  RIME_STRUCT(RimeCommit, commit);
  if (g_api->get_commit(g_session, &commit)) {
    g_api->free_commit(&commit);
  }
}

void ShutdownLocked() {
  if (g_api && g_session) {
    g_api->destroy_session(g_session);
  }
  g_session = 0;
  if (g_api && g_rime_initialized) {
    g_api->finalize();
  }
  g_rime_initialized = false;
  g_generation = 0;
  g_api = nullptr;
  g_shared_directory.clear();
  g_user_directory.clear();
  g_schema_id.clear();
}

bool SetInputLocked(std::string_view input) {
  if (!g_api || !g_session)
    return false;
  g_api->clear_composition(g_session);
  DrainCommitLocked();
  const std::string null_terminated(input);
  return g_api->set_input(g_session, null_terminated.c_str()) == True;
}

std::vector<std::string> QueryLocked(std::string_view input, int limit) {
  std::vector<std::string> candidates;
  if (input.empty() || limit <= 0 || !SetInputLocked(input))
    return candidates;

  const size_t safe_limit =
      static_cast<size_t>(std::min(limit, kMaximumCandidateLimit));
  candidates.reserve(std::min<size_t>(safe_limit, 64));

  RimeCandidateListIterator iterator{};
  if (!g_api->candidate_list_begin(g_session, &iterator))
    return candidates;
  struct CandidateListScope {
    RimeApi *api;
    RimeCandidateListIterator *iterator;
    ~CandidateListScope() { api->candidate_list_end(iterator); }
  } iterator_scope{g_api, &iterator};
  while (candidates.size() < safe_limit &&
         g_api->candidate_list_next(&iterator)) {
    if (iterator.candidate.text) {
      candidates.emplace_back(iterator.candidate.text);
    }
  }
  return candidates;
}

bool IsSafeSchemaId(std::string_view schema_id) {
  if (schema_id.empty() || schema_id.size() > 128)
    return false;
  return std::all_of(
      schema_id.begin(), schema_id.end(), [](unsigned char value) {
        return (value >= 'a' && value <= 'z') ||
               (value >= 'A' && value <= 'Z') ||
               (value >= '0' && value <= '9') || value == '_' || value == '-';
      });
}

bool InitializeLocked(std::string shared_directory, std::string user_directory,
                      std::string schema_id) {
  ShutdownLocked();
  if (shared_directory.empty() || user_directory.empty() ||
      !IsSafeSchemaId(schema_id)) {
    return false;
  }

  g_shared_directory = std::move(shared_directory);
  g_user_directory = std::move(user_directory);
  g_schema_id = std::move(schema_id);

  RequireStaticModules();
  g_api = rime_get_api();
  if (!HasRequiredApi(g_api)) {
    ShutdownLocked();
    return false;
  }

  RIME_STRUCT(RimeTraits, traits);
  traits.shared_data_dir = g_shared_directory.c_str();
  traits.user_data_dir = g_user_directory.c_str();
  traits.distribution_name = "InkTalk";
  traits.distribution_code_name = "inktalk";
  traits.distribution_version = "1.17.0";
  traits.app_name = "rime.inktalk";

  g_api->setup(&traits);
  g_rime_initialized = true;
  g_api->initialize(&traits);
  if (g_api->start_maintenance(True)) {
    g_api->join_maintenance_thread();
  }

  g_session = g_api->create_session();
  if (!g_session || !g_api->select_schema(g_session, g_schema_id.c_str())) {
    ShutdownLocked();
    return false;
  }
  return true;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_inktalk_ime_keyboard_LibrimeNativeBridge_initialize(
    JNIEnv *env, jclass, jlong request_id, jstring shared_directory,
    jstring user_directory, jstring schema_id) {
  try {
    auto shared = JavaStringToUtf8(env, shared_directory);
    auto user = JavaStringToUtf8(env, user_directory);
    auto schema = JavaStringToUtf8(env, schema_id);
    if (!shared || !user || !schema)
      return 0;
    std::lock_guard<std::mutex> lock(g_mutex);
    try {
      if (request_id <= 0 ||
          request_id <= static_cast<jlong>(g_latest_request_id)) {
        return 0;
      }
      g_latest_request_id = static_cast<std::int64_t>(request_id);
      if (!InitializeLocked(std::move(*shared), std::move(*user),
                            std::move(*schema))) {
        return 0;
      }
      if (g_next_generation <= 0 ||
          g_next_generation == std::numeric_limits<std::int64_t>::max()) {
        g_next_generation = 1;
      }
      g_generation = g_next_generation++;
      return static_cast<jlong>(g_generation);
    } catch (...) {
      ShutdownLocked();
      throw;
    }
  } catch (const std::exception &error) {
    LogError(error.what());
  } catch (...) {
    LogError("Unknown exception while initializing librime");
  }
  return 0;
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_inktalk_ime_keyboard_LibrimeNativeBridge_query(JNIEnv *env, jclass,
                                                        jlong generation,
                                                        jstring raw_pinyin,
                                                        jint limit) {
  try {
    auto input = JavaStringToUtf8(env, raw_pinyin);
    if (!input)
      return nullptr;
    std::vector<std::string> candidates;
    {
      std::lock_guard<std::mutex> lock(g_mutex);
      if (!g_rime_initialized || !g_session ||
          generation != static_cast<jlong>(g_generation))
        return nullptr;
      candidates = QueryLocked(*input, static_cast<int>(limit));
    }
    return MakeJavaStringArray(env, candidates);
  } catch (const std::exception &error) {
    LogError(error.what());
  } catch (...) {
    LogError("Unknown exception while querying librime");
  }
  return nullptr;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_inktalk_ime_keyboard_LibrimeNativeBridge_selectCandidate(
    JNIEnv *env, jclass, jlong generation, jstring raw_pinyin, jint index) {
  if (index < 0)
    return JNI_FALSE;
  try {
    auto input = JavaStringToUtf8(env, raw_pinyin);
    if (!input)
      return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_rime_initialized || !g_session ||
        generation != static_cast<jlong>(g_generation) ||
        !SetInputLocked(*input)) {
      return JNI_FALSE;
    }
    if (!g_api->select_candidate(g_session, static_cast<size_t>(index))) {
      g_api->clear_composition(g_session);
      return JNI_FALSE;
    }

    // A full-length selection commits (and learns) inside librime. A partial
    // selection must not auto-commit the unchosen remainder merely to force a
    // learning event; clear it below instead.
    DrainCommitLocked();
    g_api->clear_composition(g_session);
    return JNI_TRUE;
  } catch (const std::exception &error) {
    LogError(error.what());
  } catch (...) {
    LogError("Unknown exception while selecting a librime candidate");
  }
  return JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_inktalk_ime_keyboard_LibrimeNativeBridge_shutdown(JNIEnv *, jclass,
                                                           jlong generation) {
  try {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (generation == static_cast<jlong>(g_generation)) {
      ShutdownLocked();
    }
  } catch (const std::exception &error) {
    LogError(error.what());
  } catch (...) {
    LogError("Unknown exception while shutting down librime");
  }
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *, void *) {
  return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *, void *) {
  try {
    std::lock_guard<std::mutex> lock(g_mutex);
    ShutdownLocked();
  } catch (...) {
    LogError("Unknown exception while unloading librime");
  }
}
