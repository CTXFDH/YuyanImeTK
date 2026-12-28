// SenseVoice CTC whole-utterance refiner (second pass). Reuses the shared ONNX
// env and kaldi-native-fbank fbank; a single model.int8.onnx is run over the
// whole utterance, then greedy CTC decoding removes blank tokens and merges
// repeated repeats.
//
// Reference: sherpa-onnx / FunAudioLLM SenseVoiceSmall, Apache-2.0 / MIT.
#pragma once

#include <cstdint>
#include <memory>
#include <string>
#include <vector>

#include <onnxruntime_cxx_api.h>

namespace yuyan_asr {

class SenseVoiceRecognizer {
 public:
  SenseVoiceRecognizer(const std::string &model_path,
                       const std::string &tokens_path);
  ~SenseVoiceRecognizer();

  bool LoadOk() const { return loaded_; }

  // Decode a whole utterance of normalized float samples ([-1,1]) at 16 kHz.
  std::string DecodeWhole(const float *samples, int32_t n);

 private:
  bool LoadSession(const std::string &path, std::vector<std::string> *in_names,
                   std::vector<std::string> *out_names);
  bool ReadMetadata();

  Ort::UnownedSession session_;
  std::vector<std::string> in_names_;
  std::vector<std::string> out_names_;

  std::vector<float> neg_mean_;
  std::vector<float> inv_std_;
  int32_t language_id_ = 3;   // metadata "lang_zh"
  int32_t with_itn_ = 14;      // metadata "with_itn"

  bool loaded_ = false;
  std::vector<std::string> id2sym_;
  Ort::AllocatorWithDefaultOptions allocator_;
};

}  // namespace yuyan_asr
