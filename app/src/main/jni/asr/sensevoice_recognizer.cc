// SenseVoice CTC whole-utterance refiner implementation.
#include "sensevoice_recognizer.h"

#include <android/log.h>

#include <algorithm>
#include <fstream>
#include <sstream>
#include <vector>

#include "onnx_env.h"
#include "kaldi-native-fbank/csrc/online-feature.h"

#define LOG_TAG "SenseVoiceRecognizer"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace yuyan_asr {

namespace {

std::vector<std::string> LoadSymbolTable(const std::string &path) {
  std::vector<std::string> id2sym;
  std::ifstream in(path);
  if (!in) {
    LOGE("Failed to open tokens file: %s", path.c_str());
    return id2sym;
  }
  std::string line;
  while (std::getline(in, line)) {
    if (line.empty()) continue;
    std::istringstream ss(line);
    std::string sym;
    int64_t id = -1;
    if (ss >> sym >> id && id >= 0) {
      if (static_cast<size_t>(id) >= id2sym.size()) id2sym.resize(id + 1);
      id2sym[id] = sym;
    }
  }
  return id2sym;
}

std::vector<float> ParseFloatList(const std::string &s) {
  std::vector<float> out;
  std::istringstream ss(s);
  std::string tok;
  while (std::getline(ss, tok, ',')) {
    if (!tok.empty()) out.push_back(std::stof(tok));
  }
  return out;
}

}  // namespace

SenseVoiceRecognizer::SenseVoiceRecognizer(const std::string &model_path,
                                           const std::string &tokens_path)
    : allocator_{} {
  try {
    OnnxGetApi();

    LoadSession(model_path, &in_names_, &out_names_);
    if (!ReadMetadata()) {
      LOGE("SenseVoiceRecognizer: model metadata missing CMVN");
      loaded_ = false;
      return;
    }

    id2sym_ = LoadSymbolTable(tokens_path);
    if (id2sym_.empty()) {
      LOGE("Empty symbol table");
      loaded_ = false;
      return;
    }
    loaded_ = true;
  } catch (const std::exception &e) {
    LOGE("SenseVoiceRecognizer init failed: %s", e.what());
    loaded_ = false;
  }
}

SenseVoiceRecognizer::~SenseVoiceRecognizer() {
  const OrtApi *api = OnnxGetApi();
  if (!api) return;
  if (session_) api->ReleaseSession(session_);
}

bool SenseVoiceRecognizer::LoadSession(const std::string &path,
                                       std::vector<std::string> *in_names,
                                       std::vector<std::string> *out_names) {
  const OrtApi *api = OnnxGetApi();
  OrtEnv *env = OnnxGetSharedEnv();
  if (!api || !env) throw std::runtime_error("ONNX Runtime env unavailable");

  Ort::SessionOptions opts;
  OnnxTryEnableCpuFallback(opts);
  opts.SetGraphOptimizationLevel(GraphOptimizationLevel::ORT_ENABLE_BASIC);

  OrtSession *raw = nullptr;
  OrtStatus *status = api->CreateSession(env, path.c_str(), opts, &raw);
  if (status) {
    LOGE("Failed to create session %s: %s", path.c_str(),
         api->GetErrorMessage(status));
    api->ReleaseStatus(status);
    throw std::runtime_error("Create SenseVoice session failed");
  }
  session_ = Ort::UnownedSession{raw};

  const size_t n_in = session_.GetInputCount();
  in_names->reserve(n_in);
  for (size_t i = 0; i < n_in; ++i) {
    auto name = session_.GetInputNameAllocated(i, allocator_);
    in_names->emplace_back(name.get());
  }
  const size_t n_out = session_.GetOutputCount();
  out_names->reserve(n_out);
  for (size_t i = 0; i < n_out; ++i) {
    auto name = session_.GetOutputNameAllocated(i, allocator_);
    out_names->emplace_back(name.get());
  }
  return true;
}

bool SenseVoiceRecognizer::ReadMetadata() {
  if (!session_) return false;
  auto meta = session_.GetModelMetadata();
  auto lookup = [&](const char *key) -> std::string {
    auto v = meta.LookupCustomMetadataMapAllocated(key, allocator_);
    return v ? std::string(v.get()) : std::string();
  };
  neg_mean_ = ParseFloatList(lookup("neg_mean"));
  inv_std_ = ParseFloatList(lookup("inv_stddev"));
  std::string lang = lookup("lang_zh");
  std::string itn = lookup("with_itn");
  if (!lang.empty()) language_id_ = std::stoi(lang);
  if (!itn.empty()) with_itn_ = std::stoi(itn);
  return !neg_mean_.empty() && !inv_std_.empty();
}

std::string SenseVoiceRecognizer::DecodeWhole(const float *samples, int32_t n) {
  if (!loaded_ || n <= 0) return std::string();

  // kaldi fbank, 80 bins, 25 ms / 10 ms, povey, aligned with the spike.
  knf::FbankOptions fbank_opts;
  fbank_opts.frame_opts.samp_freq = 16000;
  fbank_opts.frame_opts.frame_length_ms = 25;
  fbank_opts.frame_opts.frame_shift_ms = 10;
  fbank_opts.frame_opts.dither = 0;
  fbank_opts.frame_opts.snip_edges = false;
  fbank_opts.frame_opts.window_type = "povey";
  fbank_opts.mel_opts.num_bins = 80;
  fbank_opts.mel_opts.low_freq = 20;
  fbank_opts.mel_opts.high_freq = 0;
  knf::OnlineFbank fbank(fbank_opts);
  fbank.AcceptWaveform(16000, samples, n);
  fbank.InputFinished();

  const int32_t T = fbank.NumFramesReady();
  if (T <= 0) return std::string();
  const int32_t dim = 80;

  // LFR 7/6: concatenate 7 frames (pad 3 at the front) into a 560-dim frame.
  const int32_t ws = 7, shift = 6;
  const int32_t out_frames = (T + shift - 1) / shift;
  const int32_t lfr_dim = ws * dim;
  std::vector<float> x(static_cast<size_t>(out_frames) * lfr_dim, 0.f);
  for (int32_t i = 0; i < out_frames; ++i) {
    for (int32_t j = 0; j < ws; ++j) {
      int32_t fidx = i * shift + j - 3;
      fidx = std::max(0, std::min(fidx, T - 1));
      const float *frame = fbank.GetFrame(fidx);
      for (int32_t d = 0; d < dim; ++d) {
        x[static_cast<size_t>(i) * lfr_dim + j * dim + d] = frame[d];
      }
    }
  }

  // CMVN from model metadata.
  if (static_cast<int32_t>(neg_mean_.size()) == lfr_dim &&
      static_cast<int32_t>(inv_std_.size()) == lfr_dim) {
    for (size_t i = 0; i < x.size(); ++i) {
      const int32_t d = static_cast<int32_t>(i % lfr_dim);
      x[i] = (x[i] + neg_mean_[d]) * inv_std_[d];
    }
  }

  Ort::MemoryInfo mem =
      Ort::MemoryInfo::CreateCpu(OrtDeviceAllocator, OrtMemTypeDefault);
  std::array<int64_t, 3> x_shape{1, out_frames, lfr_dim};
  Ort::Value x_ort = Ort::Value::CreateTensor<float>(
      mem, x.data(), x.size(), x_shape.data(), x_shape.size());

  int32_t x_len = out_frames;
  std::array<int64_t, 1> len_shape{1};
  Ort::Value len_ort = Ort::Value::CreateTensor<int32_t>(
      mem, &x_len, 1, len_shape.data(), len_shape.size());

  int32_t lang = language_id_;
  Ort::Value lang_ort = Ort::Value::CreateTensor<int32_t>(
      mem, &lang, 1, len_shape.data(), len_shape.size());

  int32_t itn = with_itn_;
  Ort::Value norm_ort = Ort::Value::CreateTensor<int32_t>(
      mem, &itn, 1, len_shape.data(), len_shape.size());

  std::vector<Ort::Value> ins;
  ins.reserve(4);
  ins.push_back(std::move(x_ort));
  ins.push_back(std::move(len_ort));
  ins.push_back(std::move(lang_ort));
  ins.push_back(std::move(norm_ort));

  std::vector<const char *> in_names;
  for (auto &s : in_names_) in_names.push_back(s.c_str());
  std::vector<const char *> out_names;
  for (auto &s : out_names_) out_names.push_back(s.c_str());

  auto out = session_.Run(Ort::RunOptions{nullptr}, in_names.data(), ins.data(),
                          ins.size(), out_names.data(), out_names.size());
  Ort::Value logits = std::move(out[0]);

  auto out_shape = logits.GetTensorTypeAndShapeInfo().GetShape();
  const int32_t frames = static_cast<int32_t>(out_shape[1]);
  const int32_t vocab = static_cast<int32_t>(out_shape[2]);
  const float *data = logits.GetTensorData<float>();

  // Greedy CTC: drop blank (id 0), merge consecutive repeats. The first four
  // frames carry language / emotion / event / ITN tags and are skipped.
  std::string text;
  int32_t prev = -1;
  for (int32_t t = 0; t < frames; ++t) {
    if (t < 4) continue;
    const float *row = data + static_cast<size_t>(t) * vocab;
    int32_t y = 0;
    float best = row[0];
    for (int32_t i = 1; i < vocab; ++i) {
      if (row[i] > best) {
        best = row[i];
        y = i;
      }
    }
    if (y == 0) { prev = -1; continue; }
    if (y == prev) continue;
    prev = y;

    const std::string &tok =
        static_cast<size_t>(y) < id2sym_.size() ? id2sym_[y] : std::string();
    if (tok.empty() || tok == "<s>" || tok == "</s>" || tok == "<unk>") continue;
    std::string out_tok = tok;
    for (size_t p = out_tok.find("\xE2\x96\x81"); p != std::string::npos;
         p = out_tok.find("\xE2\x96\x81")) {
      out_tok.replace(p, 3, " ");
    }
    text += out_tok;
  }

  // Trim leading/trailing spaces.
  size_t l = text.find_first_not_of(' ');
  size_t r = text.find_last_not_of(' ');
  if (l == std::string::npos) return std::string();
  return text.substr(l, r - l + 1);
}

}  // namespace yuyan_asr
