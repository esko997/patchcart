#include "patchcart/engine.hpp"
#include "patchcart/live.hpp"

#include <algorithm>
#include <cfloat>
#include <chrono>
#include <cstring>
#include <queue>
#include <set>

#if defined(__aarch64__)
#include <cstdint>
#include <arm_neon.h>
#elif defined(__x86_64__) || defined(_M_X64)
#include <xmmintrin.h>
#include <pmmintrin.h>
#endif

namespace patchcart {

namespace {

// Scan each output once, combining the finite/rail guard with peak capture.
// The scalar path defines the same behavior on targets without SIMD.
template<bool clean>
inline float blockPeak(float* b, float prior = 0.f) noexcept {
    float lo = 0.f, hi = 0.f;
#if defined(__SSE2__) || defined(_M_X64)
    auto mn = _mm_setzero_ps(), mx = _mm_setzero_ps();
    const auto absMask = _mm_castsi128_ps(_mm_set1_epi32(0x7fffffff));
    for (int i = 0; i < BLOCK_SIZE; i += 4) {
        auto v = _mm_loadu_ps(b + i);
        if constexpr (clean) {
            const auto finite = _mm_cmple_ps(_mm_and_ps(v, absMask), _mm_set1_ps(FLT_MAX));
            v = _mm_and_ps(v, finite);
            v = _mm_max_ps(_mm_set1_ps(-RAIL_CLAMP_V), _mm_min_ps(_mm_set1_ps(RAIL_CLAMP_V), v));
            _mm_storeu_ps(b + i, v);
        }
        mx = _mm_max_ps(mx, v);
        mn = _mm_min_ps(mn, v);
    }
    mx = _mm_max_ps(mx, _mm_movehl_ps(mx, mx));
    mn = _mm_min_ps(mn, _mm_movehl_ps(mn, mn));
    hi = _mm_cvtss_f32(_mm_max_ss(mx, _mm_shuffle_ps(mx, mx, 1)));
    lo = _mm_cvtss_f32(_mm_min_ss(mn, _mm_shuffle_ps(mn, mn, 1)));
#elif defined(__aarch64__)
    auto mn = vdupq_n_f32(0.f), mx = mn;
    for (int i = 0; i < BLOCK_SIZE; i += 4) {
        auto v = vld1q_f32(b + i);
        if constexpr (clean) {
            const auto finite = vcleq_f32(vabsq_f32(v), vdupq_n_f32(FLT_MAX));
            v = vbslq_f32(finite, v, vdupq_n_f32(0.f));
            v = vmaxq_f32(vdupq_n_f32(-RAIL_CLAMP_V), vminq_f32(vdupq_n_f32(RAIL_CLAMP_V), v));
            vst1q_f32(b + i, v);
        }
        mx = vmaxq_f32(mx, v);
        mn = vminq_f32(mn, v);
    }
    hi = vmaxvq_f32(mx);
    lo = vminvq_f32(mn);
#else
    for (int i = 0; i < BLOCK_SIZE; ++i) {
        if constexpr (clean) b[i] = sanitizeVolt(b[i]);
        hi = std::max(hi, b[i]);
        lo = std::min(lo, b[i]);
    }
#endif
    const float peak = (hi >= -lo) ? hi : lo;
    return std::fabs(peak) > std::fabs(prior) ? peak : prior;
}

inline void enableFlushToZero() noexcept {
#if defined(__x86_64__) || defined(_M_X64)
    _MM_SET_FLUSH_ZERO_MODE(_MM_FLUSH_ZERO_ON);
    _MM_SET_DENORMALS_ZERO_MODE(_MM_DENORMALS_ZERO_ON);
#elif defined(__aarch64__)
    uint64_t fpcr = 0;
    asm volatile("mrs %0, fpcr" : "=r"(fpcr));
    fpcr |= (1ULL << 24); // FZ bit
    asm volatile("msr fpcr, %0" :: "r"(fpcr));
#endif
}

} // namespace

Engine::Engine(float sampleRate) {
    sampleRate_.store(sampleRate, std::memory_order_relaxed);
    recorder_.setSampleRate(static_cast<int>(sampleRate));
    resetDeskDefaults();
    commit();
}

void Engine::resetDeskDefaults() noexcept {
    for (int ch = 0; ch < DESK_CHANNELS; ++ch) {
        deskChParams_[ch][0].store(0.75f, std::memory_order_relaxed); // GAIN (~0 dB)
        deskChParams_[ch][1].store(0.50f, std::memory_order_relaxed); // PAN (center)
        deskChParams_[ch][2].store(0.00f, std::memory_order_relaxed); // MUTE
        deskChParams_[ch][3].store(0.00f, std::memory_order_relaxed); // SOLO
        deskChParams_[ch][4].store(0.50f, std::memory_order_relaxed); // EQ LOW (0 dB)
        deskChParams_[ch][5].store(0.50f, std::memory_order_relaxed); // EQ MID (0 dB)
        deskChParams_[ch][6].store(0.50f, std::memory_order_relaxed); // EQ HIGH (0 dB)
        deskChParams_[ch][7].store(0.00f, std::memory_order_relaxed); // COMP (off)
        deskChParams_[ch][8].store(0.00f, std::memory_order_relaxed); // SEND A
        deskChParams_[ch][9].store(0.00f, std::memory_order_relaxed); // SEND B
        deskChParams_[ch][10].store(0.00f, std::memory_order_relaxed);// STEREO LINK
        deskStrip_[ch] = DeskStripDsp{};
    }
    deskMasterParams_[0].store(0.78f, std::memory_order_relaxed); // MASTER GAIN
    deskMasterParams_[1].store(0.18f, std::memory_order_relaxed); // MASTER GLUE COMP
    deskMasterParams_[2].store(0.75f, std::memory_order_relaxed); // AUX RET A
    deskMasterParams_[3].store(0.75f, std::memory_order_relaxed); // AUX RET B
    deskMasterParams_[4].store(0.00f, std::memory_order_relaxed); // REC ARM
    deskMasterParams_[5].store(0.00f, std::memory_order_relaxed); // REC SAVE
    deskMasterCompEnv_ = 0.0f;
    deskMasterPeakL_ = deskMasterPeakR_ = 0.0f;
    deskRecPrevArm_ = false;
    deskRecLastSave_ = 0.0f;
    std::memset(deskAuxSendA_, 0, sizeof(deskAuxSendA_));
    std::memset(deskAuxSendB_, 0, sizeof(deskAuxSendB_));
}

void Engine::setDeskChannelParam(int ch, int paramIndex, float value) noexcept {
    if (ch < 0 || ch >= DESK_CHANNELS || paramIndex < 0 || paramIndex >= DESK_CH_PARAMS) return;
    deskChParams_[ch][paramIndex].store(value, std::memory_order_relaxed);
}

void Engine::setDeskMasterParam(int paramIndex, float value) noexcept {
    if (paramIndex < 0 || paramIndex >= DESK_MASTER_PARAMS) return;
    deskMasterParams_[paramIndex].store(value, std::memory_order_relaxed);
}

Engine::~Engine() {
    activePlan_.store(nullptr, std::memory_order_release);
}

void Engine::setSampleRate(float sampleRate) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    // Hosts stop callbacks before reconfiguring a stream.
    midi.endGraph();
    nextBlockTimeNs_ = 0;
    if (sampleRate != sampleRate_.load()) {
        recorder_.stop();
        deskRecPrevArm_ = false;
    }
    sampleRate_.store(sampleRate, std::memory_order_relaxed);
    recorder_.setSampleRate(static_cast<int>(sampleRate));
    for (auto& [id, mod] : modules_) {
        mod->reset(sampleRate);
    }
}

int32_t Engine::addModule(ModuleType type, int32_t requestedId) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    if (modules_.size() >= MAX_MODULES) return -1;
    int32_t id = (requestedId > 0) ? requestedId : nextModuleId_++;
    if (id >= nextModuleId_) nextModuleId_ = id + 1;
    auto mod = createModule(id, type);
    if (!mod) return -1;
    mod->reset(sampleRate_.load(std::memory_order_relaxed));
    if (seed_) mod->seedRandom(seed_ ^ (uint32_t(id) * 2654435761u));
    modules_[id] = std::shared_ptr<Module>(std::move(mod));
    return id;
}

bool Engine::removeModule(int32_t moduleId) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    auto it = modules_.find(moduleId);
    if (it == modules_.end()) return false;
    cables_.erase(std::remove_if(cables_.begin(), cables_.end(), [moduleId](const CableSpec& c) {
        return c.fromModule == moduleId || c.toModule == moduleId;
    }), cables_.end());
    if (it->second->type()==ModuleType::MIDI_SEND || it->second->type()==ModuleType::MIDI_SYNC)
        ++midiGeneration_;
    modules_.erase(it);
    return true;
}

void Engine::setParam(int32_t moduleId, int paramIndex, float value) {
    bool needRecommit = false;
    {
        std::lock_guard<std::mutex> lock(ctrlMutex_);
        auto it = modules_.find(moduleId);
        if (it != modules_.end()) {
            it->second->setParam(paramIndex, value);
            if (it->second->type() == ModuleType::BUS_6 && paramIndex == 0) {
                // setParam is also used during syncFullPatch. Do not
                // publish an incomplete graph for each BUS in a new patch.
                needRecommit = currentOwnedPlan_ && currentOwnedPlan_->generation == patchGeneration_;
            }
        }
    }
    if (needRecommit) commit();
}

void Engine::setCvAtten(int32_t moduleId, int paramIndex, float norm01) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    auto it = modules_.find(moduleId);
    if (it != modules_.end()) {
        it->second->setCvAtten(paramIndex, norm01);
    }
}

float Engine::getParam(int32_t moduleId, int paramIndex) const {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    auto it = modules_.find(moduleId);
    if (it != modules_.end()) {
        return it->second->getBaseParam(paramIndex);
    }
    return 0.0f;
}

int32_t Engine::addCable(int32_t fromMod, int32_t fromPort, int32_t toMod, int32_t toPort, int32_t requestedId) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    if (cables_.size() >= MAX_CABLES) return -1;
    auto itFrom = modules_.find(fromMod);
    auto itTo   = modules_.find(toMod);
    if (itFrom == modules_.end() || itTo == modules_.end()) return -1;
    if (fromPort < 0 || fromPort >= itFrom->second->numOutputs()) return -1;
    const bool isBaseIn = (toPort >= 0 && toPort < itTo->second->numInputs());
    const bool isCvExp  = (toPort >= CV_EXPANDER_PORT_BASE && toPort < CV_EXPANDER_PORT_BASE + itTo->second->numParams());
    if (!isBaseIn && !isCvExp) return -1;

    // Prevent duplicate exact cable
    for (const auto& c : cables_) {
        if (c.fromModule == fromMod && c.fromPort == fromPort && c.toModule == toMod && c.toPort == toPort) {
            return c.id;
        }
    }
    int32_t id = (requestedId > 0) ? requestedId : nextCableId_++;
    if (id >= nextCableId_) nextCableId_ = id + 1;
    cables_.push_back(CableSpec{ id, fromMod, fromPort, toMod, toPort });
    return id;
}

bool Engine::removeCable(int32_t cableId) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    auto it = std::find_if(cables_.begin(), cables_.end(), [cableId](const CableSpec& c) { return c.id == cableId; });
    if (it == cables_.end()) return false;
    cables_.erase(it);
    return true;
}

bool Engine::removeCablesForPort(int32_t modId, int32_t portIdx, bool isOutput) {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    const size_t before = cables_.size();
    cables_.erase(std::remove_if(cables_.begin(), cables_.end(), [=](const CableSpec& c) {
        return isOutput ? (c.fromModule == modId && c.fromPort == portIdx)
                        : (c.toModule == modId && c.toPort == portIdx);
    }), cables_.end());
    return cables_.size() != before;
}

void Engine::clearPatch() {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    modules_.clear();
    cables_.clear();
    nextModuleId_ = 1;
    nextCableId_ = 1;
    ++patchGeneration_;
    ++midiGeneration_;
}

std::shared_ptr<CompiledPlan> Engine::buildPlanLocked() {
    auto plan = std::make_shared<CompiledPlan>();
    plan->bank = bank_;
    plan->impulse = impulse_;
    plan->generation = patchGeneration_;
    plan->midiGeneration = midiGeneration_;

    // Separate non-BUS DSP modules from BUS_6 modules.
    // BUS_6 banks (0..3) x 6 ports = 24 zero-latency virtual summing rails between any modules patched into them!
    std::vector<int32_t> dspIds;
    std::unordered_map<int32_t, int> busBankById;
    for (const auto& [id, mod] : modules_) {
        plan->keepAlive.push_back(mod);
        if (mod->type() == ModuleType::BUS_6) {
            const int bank = std::clamp(static_cast<int>(std::lround(mod->getParam(0))), 0, BUS_BANKS - 1);
            busBankById[id] = bank;
            plan->busModules.push_back({ id, bank });
        } else {
            dspIds.push_back(id);
        }
    }
    std::sort(dspIds.begin(), dspIds.end());
    std::sort(plan->busModules.begin(), plan->busModules.end(),
              [](const CompiledPlan::BusModuleEntry& a, const CompiledPlan::BusModuleEntry& b) {
                  return a.moduleId < b.moduleId;
              });

    // Collect effective direct edges:
    // 1) Normal module -> module cables
    // 2) Virtual bus edges: any (src -> BUS_6[bank].in[port]) paired with any (BUS_6[bank].out[port] -> dst)
    struct ResolvedEdge {
        int32_t fromMod;
        int32_t fromPort;
        int32_t toMod;
        int32_t toPort;
        int busChannel; // -1 if direct, 0..TOTAL_BUS_CHANNELS-1 if via bus
    };
    std::vector<ResolvedEdge> resolvedEdges;
    std::vector<std::pair<int32_t, int32_t>> busSenders[TOTAL_BUS_CHANNELS];   // (fromMod, fromPort)
    std::vector<std::pair<int32_t, int32_t>> busReceivers[TOTAL_BUS_CHANNELS]; // (toMod, toPort)

    for (const auto& c : cables_) {
        const auto itFromBus = busBankById.find(c.fromModule);
        const auto itToBus   = busBankById.find(c.toModule);
        const bool fromBus = (itFromBus != busBankById.end());
        const bool toBus   = (itToBus   != busBankById.end());
        if (!fromBus && !toBus) {
            resolvedEdges.push_back({ c.fromModule, c.fromPort, c.toModule, c.toPort, -1 });
        } else if (!fromBus && toBus) {
            if (c.toPort >= 0 && c.toPort < BUS_CHANNELS) {
                const int globalCh = itToBus->second * BUS_CHANNELS + c.toPort;
                busSenders[globalCh].push_back({ c.fromModule, c.fromPort });
            }
        } else if (fromBus && !toBus) {
            if (c.fromPort >= 0 && c.fromPort < BUS_CHANNELS) {
                const int globalCh = itFromBus->second * BUS_CHANNELS + c.fromPort;
                busReceivers[globalCh].push_back({ c.toModule, c.toPort });
            }
        }
    }

    for (int ch = 0; ch < TOTAL_BUS_CHANNELS; ++ch) {
        for (const auto& s : busSenders[ch]) {
            for (const auto& r : busReceivers[ch]) {
                resolvedEdges.push_back({ s.first, s.second, r.first, r.second, ch });
            }
        }
    }

    // Topological sort (Kahn's algorithm) with deterministic cycle breaking
    std::unordered_map<int32_t, int> inDegree;
    std::unordered_map<int32_t, std::vector<int32_t>> adj;
    for (int32_t id : dspIds) inDegree[id] = 0;

    std::set<std::pair<int32_t, int32_t>> uniqueDeps;
    for (const auto& e : resolvedEdges) {
        if (e.fromMod == e.toMod) continue; // self-loop -> always 1-block feedback
        if (uniqueDeps.insert({ e.fromMod, e.toMod }).second) {
            adj[e.fromMod].push_back(e.toMod);
            inDegree[e.toMod]++;
        }
    }

    std::unordered_map<int32_t, std::vector<int32_t>> predecessors;
    std::vector<int32_t> sortedIds;
    sortedIds.reserve(dspIds.size());
    std::unordered_map<int32_t, bool> placed;

    while (sortedIds.size() < dspIds.size()) {
        // Pick lowest ID with inDegree == 0 (preferring sources over MasterOut)
        int32_t next = -1;
        for (int32_t id : dspIds) {
            if (!placed[id] && inDegree[id] == 0) {
                next = id;
                break;
            }
        }
        if (next < 0) {
            // Tarjan on the remaining graph in reverse. The first complete
            // component has no unprocessed upstream dependency. Break only
            // inside that component, keeping cables between cycles forward.
            if (predecessors.empty()) {
                for (const auto& edge : uniqueDeps)
                    predecessors[edge.second].push_back(edge.first);
            }
            std::vector<int32_t> stack;
            std::unordered_map<int32_t, int> index;
            auto visit = [&](auto&& self, int32_t v) -> int {
                const int start = static_cast<int>(stack.size());
                int low = index[v] = start;
                stack.push_back(v);
                for (int32_t src : predecessors[v]) {
                    if (placed[src]) continue;
                    // No nodes have left the stack: traversal stops at the
                    // first SCC root, before any other component is popped.
                    auto it = index.find(src);
                    int upstream = it != index.end() ? it->second : self(self, src);
                    if (next >= 0) return low;
                    low = std::min(low, upstream);
                }
                if (low == start) next = *std::min_element(stack.begin() + start, stack.end());
                return low;
            };
            for (int32_t id : dspIds) {
                if (!placed[id]) {
                    visit(visit, id);
                    break;
                }
            }
        }
        placed[next] = true;
        sortedIds.push_back(next);
        for (int32_t dst : adj[next]) {
            inDegree[dst] = std::max(0, inDegree[dst] - 1);
        }
    }

    // Assign buffer slots for every module's inputs & outputs
    std::unordered_map<int32_t, int> orderIndex;
    int nextBuf = 0;
    plan->order.reserve(sortedIds.size());

    for (size_t i = 0; i < sortedIds.size(); ++i) {
        int32_t id = sortedIds[i];
        orderIndex[id] = static_cast<int>(i);
        Module* mod = modules_.at(id).get();

        CompiledPlan::Node node;
        if (mod->type() == ModuleType::PLAY_DSK4) plan->hasDesk = true;
        node.mod = mod;
        node.moduleId = id;
        node.silenceInTail = offline_ && std::find(sources_.begin(), sources_.end(), id) != sources_.end();
        node.numInputs = mod->numInputs();
        node.numOutputs = mod->numOutputs();
        for (int p = 0; p < node.numInputs; ++p) {
            node.inBufIdx[p] = nextBuf++;
            node.inConnected[p] = false;
        }
        for (int p = 0; p < node.numOutputs; ++p) {
            node.outBufIdx[p] = nextBuf++;
        }
        plan->order.push_back(node);
    }

    // Reserve TOTAL_BUS_CHANNELS (24) telemetry/summing buffers at the end
    plan->busBufBase = nextBuf;
    nextBuf += TOTAL_BUS_CHANNELS;
    plan->totalBuffers = nextBuf;
    plan->buffers.assign(static_cast<size_t>(nextBuf) * BLOCK_SIZE, 0.0f);
    plan->signedPeaks.assign(nextBuf, 0.0f);
    plan->heldPeaks.assign(nextBuf, 0.0f);
    std::vector<int> feedCount(nextBuf);

    // Group copy operations & CV Expander modulation ops to execute right before each target module
    std::vector<std::vector<CompiledPlan::CopyOp>> perNodeCopies(plan->order.size());
    std::vector<std::vector<CompiledPlan::CvModOp>> perNodeCvMods(plan->order.size());
    for (const auto& e : resolvedEdges) {
        const int srcOrd = orderIndex.at(e.fromMod);
        const int dstOrd = orderIndex.at(e.toMod);
        const int srcBuf = plan->order[srcOrd].outBufIdx[e.fromPort];
        const bool isFeedback = (srcOrd >= dstOrd);

        if (e.toPort >= CV_EXPANDER_PORT_BASE) {
            const int pIdx = e.toPort - CV_EXPANDER_PORT_BASE;
            if (pIdx >= 0 && pIdx < plan->order[dstOrd].mod->numParams()) {
                perNodeCvMods[dstOrd].push_back({ srcBuf, pIdx, isFeedback });
            }
        } else {
            const int dstBuf = plan->order[dstOrd].inBufIdx[e.toPort];
            plan->order[dstOrd].inConnected[e.toPort] = true;
            ++feedCount[dstBuf];
            perNodeCopies[dstOrd].push_back({ srcBuf, dstBuf, isFeedback });
        }
    }

    // A single forward cable can read its source directly. Unpatched
    // inputs stay zero. Feedback (especially self-feedback) and fan-in
    // require a separate summing buffer before the destination runs.
    for (size_t i = 0; i < plan->order.size(); ++i) {
        auto& node = plan->order[i];
        auto& ops = perNodeCopies[i];
        ops.erase(std::remove_if(ops.begin(), ops.end(), [&](const CompiledPlan::CopyOp& op) {
            if (op.isFeedback || feedCount[op.dstBuf] != 1) return false;
            for (int p = 0; p < node.numInputs; ++p)
                if (node.inBufIdx[p] == op.dstBuf) node.inBufIdx[p] = op.srcBuf;
            return true;
        }), ops.end());
        for (const auto& op : ops) {
            if (feedCount[op.dstBuf] > 0) plan->sumBuffers.push_back(op.dstBuf);
            feedCount[op.dstBuf] = 0;
        }
    }
    plan->copyOffset.reserve(plan->order.size() + 2);
    plan->cvModOffset.reserve(plan->order.size() + 1);
    for (size_t i = 0; i < plan->order.size(); ++i) {
        plan->copyOffset.push_back(static_cast<int>(plan->preModuleCopies.size()));
        for (const auto& op : perNodeCopies[i]) {
            plan->preModuleCopies.push_back(op);
        }
        plan->cvModOffset.push_back(static_cast<int>(plan->preModuleCvMods.size()));
        for (const auto& cop : perNodeCvMods[i]) {
            plan->preModuleCvMods.push_back(cop);
        }
    }
    plan->cvModOffset.push_back(static_cast<int>(plan->preModuleCvMods.size()));
    // Final group [order.size()] = bus channel accumulation for telemetry / bus LEDs
    plan->copyOffset.push_back(static_cast<int>(plan->preModuleCopies.size()));
    for (int ch = 0; ch < TOTAL_BUS_CHANNELS; ++ch) {
        for (const auto& s : busSenders[ch]) {
            const int srcOrd = orderIndex.at(s.first);
            const int srcBuf = plan->order[srcOrd].outBufIdx[s.second];
            plan->preModuleCopies.push_back({ srcBuf, plan->busBufBase + ch, false });
        }
    }
    plan->copyOffset.push_back(static_cast<int>(plan->preModuleCopies.size()));

    return plan;
}

bool Engine::loadSample(const std::string& path, bool impulse) {
    auto bank = std::make_shared<SampleBank>();
    if (!bank->load(path.c_str(), impulse ? 512u : SampleBank::maxFrames)) return false;
    {
        std::lock_guard<std::mutex> lock(ctrlMutex_);
        (impulse ? impulse_ : bank_) = std::move(bank);
    }
    commit();
    return true;
}

void Engine::commit() {
    std::lock_guard<std::mutex> lock(ctrlMutex_);
    auto newPlan = buildPlanLocked();
    activePlan_.store(newPlan.get());
    const auto pin = pinned_.load();
    if (!retiredPlans_.empty() && retiredPlans_.front().get() != pin) retiredPlans_.clear();
    if (pin && currentOwnedPlan_.get() == pin) retiredPlans_.push_back(currentOwnedPlan_);
    currentOwnedPlan_ = std::move(newPlan);
}

CompiledPlan* Engine::acquirePlan() noexcept {
    CompiledPlan* plan;
    do {
        plan = activePlan_.load();
        pinned_.store(plan);
    } while (plan != activePlan_.load());
    return plan;
}

void Engine::pushMicSamples(const float* monoSamples, int count) noexcept {
    if (!monoSamples || count <= 0) return;
    uint32_t w = micWrite_.load(std::memory_order_relaxed);
    const uint32_t r = micRead_.load(std::memory_order_acquire);
    const uint32_t mask = MIC_RING_SIZE - 1u;
    for (int i = 0; i < count; ++i) {
        if (((w + 1u) & mask) == (r & mask)) break; // ring full, drop gracefully
        micRing_[w & mask] = std::clamp(monoSamples[i], -1.0f, 1.0f);
        ++w;
    }
    micWrite_.store(w, std::memory_order_release);
}

void Engine::processBlockWithPlan(CompiledPlan& plan, float outL[BLOCK_SIZE], float outR[BLOCK_SIZE], int64_t blockTimeNs) noexcept {
    const float sr = sampleRate_.load(std::memory_order_relaxed);
    const float invSr = 1.0f / sr;

    if (recordingGraph_ != plan.generation) {
        recordingGraph_ = plan.generation;
        if (!recorder_.owns(0)) recorder_.stop();
    }
    if (midiGraph_ != plan.midiGeneration) {
        midiGraph_ = plan.midiGeneration;
        midi.endGraph();
    }
    recorder_.beginBlock();
    midi.beginBlock(blockTimeNs, 1.0e9 / sr);
    // Pop up to BLOCK_SIZE samples from lock-free mic ring into micBlock_
    {
        uint32_t r = micRead_.load(std::memory_order_relaxed);
        const uint32_t w = micWrite_.load(std::memory_order_acquire);
        const uint32_t mask = MIC_RING_SIZE - 1u;
        for (int s = 0; s < BLOCK_SIZE; ++s) {
            if (r != w) {
                micBlock_[s] = micRing_[r & mask];
                ++r;
            } else {
                micBlock_[s] = 0.0f;
            }
        }
        micRead_.store(r, std::memory_order_release);
    }

    // Clear master block and bus accumulation buffers
    std::memset(outL, 0, sizeof(float) * BLOCK_SIZE);
    std::memset(outR, 0, sizeof(float) * BLOCK_SIZE);
    if (!plan.busModules.empty()) {
        std::memset(plan.buffers.data() + static_cast<size_t>(plan.busBufBase) * BLOCK_SIZE,
                    0, sizeof(float) * TOTAL_BUS_CHANNELS * BLOCK_SIZE);
    }

    const int nodeCount = static_cast<int>(plan.order.size());
    float* const curBase  = plan.buffers.data();
    auto& peaks = plan.signedPeaks;
    for (int buf : plan.sumBuffers) std::memset(curBase + buf * BLOCK_SIZE, 0, BLOCK_SIZE * sizeof(float));

    if (stems_) std::memset(stems_, 0, DESK_CHANNELS * BLOCK_SIZE * sizeof(float));
    // Clear per-block Mixing Desk channel inputs & Aux returns before rack modules run
    if (plan.hasDesk) {
        std::memset(deskInBuf_, 0, sizeof(deskInBuf_));
        std::memset(deskAuxRetA_, 0, sizeof(deskAuxRetA_));
        std::memset(deskAuxRetB_, 0, sizeof(deskAuxRetB_));
    }

    ProcessContext ctx;
    ctx.sampleRate = sr;
    ctx.invSampleRate = invSr;
    ctx.blockSize = BLOCK_SIZE;
    ctx.masterL = outL;
    ctx.masterR = outR;
    ctx.scopeOut = scopeRing_;
    ctx.scopeWriteIdx = &scopeWriteIdx_;
    ctx.recorder = offline_ ? nullptr : &recorder_;
    ctx.midi = &midi;
    ctx.bank = plan.bank.get();
    ctx.impulse = plan.impulse.get();
    ctx.crtA = crtRingA_;
    ctx.crtB = crtRingB_;
    ctx.crtWriteIdx = &crtWriteIdx_;
    ctx.micBlock = micBlock_;
    for (int dc = 0; dc < DESK_CHANNELS; ++dc) ctx.deskIn[dc] = deskInBuf_[dc];
    ctx.deskAuxSendA[0] = deskAuxSendA_[0]; ctx.deskAuxSendA[1] = deskAuxSendA_[1];
    ctx.deskAuxSendB[0] = deskAuxSendB_[0]; ctx.deskAuxSendB[1] = deskAuxSendB_[1];
    ctx.deskAuxRetA[0]  = deskAuxRetA_[0];  ctx.deskAuxRetA[1]  = deskAuxRetA_[1];
    ctx.deskAuxRetB[0]  = deskAuxRetB_[0];  ctx.deskAuxRetB[1]  = deskAuxRetB_[1];

    for (int ni = 0; ni < nodeCount; ++ni) {
        const auto& node = plan.order[ni];

        // Back edges read outputs from nodes that have not yet run this
        // block. Their slots still contain the previous block, including
        // for self-loops. A separate copy of every port is unnecessary.
        // Actively sum all incoming cables (direct + bus)
        const int cStart = plan.copyOffset[ni];
        const int cEnd   = plan.copyOffset[ni + 1];
        for (int ci = cStart; ci < cEnd; ++ci) {
            const auto& op = plan.preModuleCopies[ci];
            const float* src = curBase + static_cast<size_t>(op.srcBuf) * BLOCK_SIZE;
            float* dst       = curBase + static_cast<size_t>(op.dstBuf) * BLOCK_SIZE;
            if (op.isFeedback) {
                for (int s = 0; s < BLOCK_SIZE; ++s) {
                    dst[s] = sanitizeVolt(dst[s] + sanitizeVolt(src[s]));
                }
            } else {
                for (int s = 0; s < BLOCK_SIZE; ++s) {
                    dst[s] += src[s];
                }
            }
        }

        for (int p = 0; p < node.numInputs; ++p) {
            ctx.inputs[p] = curBase + static_cast<size_t>(node.inBufIdx[p]) * BLOCK_SIZE;
            ctx.inputConnected[p] = node.inConnected[p];
        }
        for (int p = 0; p < node.numOutputs; ++p) {
            ctx.outputs[p] = curBase + static_cast<size_t>(node.outBufIdx[p]) * BLOCK_SIZE;
        }

        // Apply any CV Expander Wing modulation cables (active summing + per-jack bipolar attenuverter!)
        node.mod->clearCvMod();
        const int cvStart = plan.cvModOffset[ni];
        const int cvEnd   = plan.cvModOffset[ni + 1];
        if (cvStart < cvEnd) {
            float cvSum[MAX_PARAMS]{};
            bool cvHit[MAX_PARAMS]{};
            for (int ci = cvStart; ci < cvEnd; ++ci) {
                const auto& cop = plan.preModuleCvMods[ci];
                const float* src = curBase + static_cast<size_t>(cop.srcBuf) * BLOCK_SIZE;
                // Average 4 evenly spaced taps across the 32-sample block (1.5 kHz silky smooth CV!)
                const float v = sanitizeVolt(0.25f * (src[0] + src[8] + src[16] + src[24]));
                cvSum[cop.paramIdx] = sanitizeVolt(cvSum[cop.paramIdx] + v);
                cvHit[cop.paramIdx] = true;
            }
            for (int p = 0; p < MAX_PARAMS; ++p) {
                if (cvHit[p]) node.mod->setCvModVoltage(p, cvSum[p]);
            }
        }

        node.mod->process(ctx);

        // Silence generators exactly at the requested frame while letting
        // delay lines, filters and reverbs continue processing the tail.
        if (node.silenceInTail && dryFrames_ < BLOCK_SIZE) {
            for (int p=0; p<node.numOutputs; ++p)
                std::fill(ctx.outputs[p]+dryFrames_, ctx.outputs[p]+BLOCK_SIZE, 0.f);
        }
        // Sanitize outputs (NaN/Inf/rail guard)
        for (int p = 0; p < node.numOutputs; ++p) {
            const int idx = node.outBufIdx[p];
            peaks[idx] = blockPeak<true>(curBase + idx * BLOCK_SIZE, peaks[idx]);
        }
    }

    // Accumulate bus channel buffers for BUS_6 telemetry LEDs
    const int bStart = plan.copyOffset[nodeCount];
    const int bEnd   = plan.copyOffset[nodeCount + 1];
    for (int ci = bStart; ci < bEnd; ++ci) {
        const auto& op = plan.preModuleCopies[ci];
        const float* src = curBase + static_cast<size_t>(op.srcBuf) * BLOCK_SIZE;
        float* dst       = curBase + static_cast<size_t>(op.dstBuf) * BLOCK_SIZE;
        for (int s = 0; s < BLOCK_SIZE; ++s) {
            dst[s] = sanitizeVolt(dst[s] + src[s]);
        }
    }

    if (plan.hasDesk) {
        processDesk(outL, outR, sr);
        deskWasActive_ = true;
    } else if (deskWasActive_) {
        // A newly attached Desk bridge must never hear an old aux return.
        for (auto& strip : deskStrip_) strip = {};
        deskMasterCompEnv_ = deskMasterPeakL_ = deskMasterPeakR_ = 0.f;
        std::memset(deskAuxSendA_, 0, sizeof(deskAuxSendA_));
        std::memset(deskAuxSendB_, 0, sizeof(deskAuxSendB_));
        deskWasActive_ = false;
    }

    // Built-in Desk Master 24-bit WAV Recorder (records final stereo output when Desk REC is armed!)
    const bool deskArm = !offline_ && deskMasterParams_[4].load(std::memory_order_relaxed) >= 0.5f;
    const float deskSave = deskMasterParams_[5].load(std::memory_order_relaxed);
    if (deskArm && !deskRecPrevArm_) {
        recorder_.setSampleRate(static_cast<int>(sr));
        recorder_.select(0, true);
    } else if (!deskArm && deskRecPrevArm_) {
        recorder_.select(0, false);
    }
    deskRecPrevArm_ = deskArm;
    if (deskSave != deskRecLastSave_) {
        deskRecLastSave_ = deskSave;
        recorder_.select(0, false);
    }
    if (deskArm) {
        recorder_.pushBlock(0, outL, outR, BLOCK_SIZE);
    }

    recorder_.endBlock();

    if (offline_) {
        dryFrames_ = std::max<int64_t>(0, dryFrames_ - BLOCK_SIZE);
        return;
    }
    // Accumulate peaks for the full interval, including sub-block triggers.
    plan.peakL = std::fabs(blockPeak<false>(outL, plan.peakL));
    plan.peakR = std::fabs(blockPeak<false>(outR, plan.peakR));
    for (int idx : plan.sumBuffers)
        peaks[idx] = blockPeak<false>(curBase + idx * BLOCK_SIZE, peaks[idx]);
    if (!plan.busModules.empty()) {
        for (int idx = plan.busBufBase; idx < plan.totalBuffers; ++idx)
            peaks[idx] = blockPeak<false>(curBase + idx * BLOCK_SIZE, peaks[idx]);
    }

    // Publish lock-free UI telemetry every 8 blocks.
    ++blockCounter_;
    if ((blockCounter_ & 7u) == 0u) {
        const int published = telemetryReadIdx_.load();
        const int pinned = reading_.load();
        int writeIdx = 0;
        while (writeIdx == published || writeIdx == pinned) ++writeIdx;
        auto& tel = telemetryBuf_[writeIdx];
        tel.cpuLoadPct = cpu_;
        tel.frameCounter = blockCounter_;

        // A display may read between publications. Keep new peaks separate
        // until the previous frame is acknowledged. Cap the hold at 64 blocks
        // if no UI is consuming telemetry.
        auto& held = plan.heldPeaks;
        const bool consumed = displayedFrame_.load(std::memory_order_relaxed) == blockCounter_ - 8 ||
                              ((blockCounter_ - 8) & 63u) == 0u;
        if (consumed) {
            held.swap(peaks);
            plan.heldL = plan.peakL;
            plan.heldR = plan.peakR;
        } else {
            for (size_t i=0; i<peaks.size(); ++i) {
                if (std::fabs(peaks[i]) > std::fabs(held[i])) held[i] = peaks[i];
            }
            plan.heldL = std::max(plan.peakL, plan.heldL);
            plan.heldR = std::max(plan.peakR, plan.heldR);
        }
        std::fill(peaks.begin(), peaks.end(), 0.f);
        plan.peakL = plan.peakR = 0.f;
        tel.masterPeakL = plan.heldL;
        tel.masterPeakR = plan.heldR;

        // Ordered scope slices ending at write indices
        for (int i = 0; i < SCOPE_SAMPLES; ++i) {
            tel.scope[i] = scopeRing_[(scopeWriteIdx_ + i) & (SCOPE_SAMPLES - 1)];
            tel.crtA[i]  = crtRingA_[(crtWriteIdx_ + i) & (SCOPE_SAMPLES - 1)];
            tel.crtB[i]  = crtRingB_[(crtWriteIdx_ + i) & (SCOPE_SAMPLES - 1)];
        }

        // Bus channel signed peaks across all 24 rails (4 banks x 6)
        const auto* railPeak = held.data() + plan.busBufBase;
        for (int p = 0; p < BUS_CHANNELS; ++p) {
            float best = 0.0f;
            for (int bk = 0; bk < BUS_BANKS; ++bk) {
                const float v = railPeak[bk * BUS_CHANNELS + p];
                if (std::fabs(v) > std::fabs(best)) best = v;
            }
            tel.busPeak[p] = best;
        }
        for (int ch = 0; ch < DESK_CHANNELS; ++ch) {
            tel.deskPeak[ch] = deskStrip_[ch].peak;
        }
        tel.deskMasterPeakL = deskMasterPeakL_;
        tel.deskMasterPeakR = deskMasterPeakR_;

        int mCount = 0;
        for (int ni = 0; ni < nodeCount && mCount < MAX_MODULES; ++ni) {
            const auto& node = plan.order[ni];
            auto& mt = tel.modules[mCount++];
            mt.moduleId = node.moduleId;
            for (int p = 0; p < node.numInputs; ++p) mt.inPeak[p] = held[node.inBufIdx[p]];
            for (int p = 0; p < node.numOutputs; ++p) mt.outPeak[p] = held[node.outBufIdx[p]];
            node.mod->fillAuxTelemetry(mt.aux);
        }
        // Mirror each BUS_6 module's own bank peaks onto its 6 jack LEDs
        for (const auto& entry : plan.busModules) {
            if (mCount >= MAX_MODULES) break;
            auto& mt = tel.modules[mCount++];
            mt.moduleId = entry.moduleId;
            const int base = entry.bank * BUS_CHANNELS;
            for (int ch = 0; ch < BUS_CHANNELS; ++ch) {
                mt.inPeak[ch]  = railPeak[base + ch];
                mt.outPeak[ch] = railPeak[base + ch];
            }
        }
        tel.moduleCount = mCount;
        telemetryReadIdx_.store(writeIdx);
    }
}

void Engine::processDesk(float* outL, float* outR, float sr) noexcept {
    const float invSr = 1.f / sr;
    // --- Process Dedicated 16-Channel Mixing Desk (additive to OUT·M!) ---
    bool anySolo = false;
    for (int ch = 0; ch < DESK_CHANNELS; ++ch) {
        if (deskChParams_[ch][3].load(std::memory_order_relaxed) >= 0.5f) {
            anySolo = true;
            break;
        }
    }
    float deskSumL[BLOCK_SIZE]{};
    float deskSumR[BLOCK_SIZE]{};
    float nextAuxA_L[BLOCK_SIZE]{};
    float nextAuxA_R[BLOCK_SIZE]{};
    float nextAuxB_L[BLOCK_SIZE]{};
    float nextAuxB_R[BLOCK_SIZE]{};
    bool deskHasAudio = false;

    const float eqLoAlpha = 1.0f - std::exp(-TWO_PI_F * 120.0f * invSr);
    const float eqHiAlpha = 1.0f - std::exp(-TWO_PI_F * 4800.0f * invSr);
    const float midG = std::tan(PI_F * 1100.0f * invSr);
    const float midK = 0.85f;
    const float midA1 = 1.0f / (1.0f + midG * (midG + midK));
    const float midA2 = midG * midA1;
    const float midA3 = midG * midA2;
    const float compAtk = 1.0f - std::exp(-1.0f / (0.005f * sr));
    const float compRel = 1.0f - std::exp(-1.0f / (0.090f * sr));

    for (int ch = 0; ch < DESK_CHANNELS; ++ch) {
        float inPeak = 0.0f;
        for (int s = 0; s < BLOCK_SIZE; ++s) {
            const float a = std::fabs(deskInBuf_[ch][s]);
            if (a > inPeak) inPeak = a;
        }
        auto& st = deskStrip_[ch];
        if (inPeak < 1e-6f && !st.active) {
            st.peak *= 0.85f;
            continue;
        }
        st.active = (inPeak >= 1e-6f || st.peak >= 1e-4f);
        deskHasAudio = true;

        const float gainP = std::clamp(deskChParams_[ch][0].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float panP  = std::clamp(deskChParams_[ch][1].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const bool muted  = deskChParams_[ch][2].load(std::memory_order_relaxed) >= 0.5f;
        const bool soloed = deskChParams_[ch][3].load(std::memory_order_relaxed) >= 0.5f;
        const float eqLo  = (std::clamp(deskChParams_[ch][4].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 2.0f; // -1..+1
        const float eqMid = (std::clamp(deskChParams_[ch][5].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 2.0f;
        const float eqHi  = (std::clamp(deskChParams_[ch][6].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 2.0f;
        const float compP = std::clamp(deskChParams_[ch][7].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float sndA  = std::clamp(deskChParams_[ch][8].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float sndB  = std::clamp(deskChParams_[ch][9].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const bool linked = deskChParams_[ch & ~1][10].load(std::memory_order_relaxed) >= 0.5f;

        const bool audible = !muted && (!anySolo || soloed);
        // Fader taper: 0.75 = 0 dB unity, 1.0 = +4 dB boost
        const float fader = audible ? (gainP * gainP * 1.78f) : 0.0f;
        // Stereo-linked pairs automatically pan hard L (even) and hard R (odd)!
        const float effPan = linked ? ((ch & 1) == 0 ? 0.0f : 1.0f) : panP;
        const float panL = std::cos(effPan * 1.5707963f);
        const float panR = std::sin(effPan * 1.5707963f);

        const float loGain  = std::pow(2.0f, eqLo * 1.5f) - 1.0f;
        const float midGain = std::pow(2.0f, eqMid * 1.5f) - 1.0f;
        const float hiGain  = std::pow(2.0f, eqHi * 1.5f) - 1.0f;

        float chPk = 0.0f;
        for (int s = 0; s < BLOCK_SIZE; ++s) {
            float x = deskInBuf_[ch][s];
            // 3-band musical console EQ
            st.lpLow += eqLoAlpha * (x - st.lpLow);
            st.lpHigh += eqHiAlpha * (x - st.lpHigh);
            const float v3 = x - st.midIc2;
            const float v1 = midA1 * st.midIc1 + midA2 * v3;
            const float v2 = st.midIc2 + midA2 * st.midIc1 + midA3 * v3;
            st.midIc1 = 2.0f * v1 - st.midIc1;
            st.midIc2 = 2.0f * v2 - st.midIc2;
            const float hiBand = x - st.lpHigh;
            x = x + st.lpLow * loGain + v1 * midGain + hiBand * hiGain;

            // Per-channel punch compressor
            if (compP > 0.01f) {
                const float ax = std::fabs(x) * 0.2f; // normalize ±5V -> ±1
                st.compEnv += ((ax > st.compEnv) ? compAtk : compRel) * (ax - st.compEnv);
                const float thr = 0.55f - compP * 0.42f;
                if (st.compEnv > thr) {
                    const float over = st.compEnv - thr;
                    const float gr = 1.0f / (1.0f + over * (2.5f + compP * 6.0f));
                    x *= gr;
                }
                x *= (1.0f + compP * 0.55f); // automatic makeup gain
            }

            const float post = x * fader;
            if (stems_) stems_[ch][s] = post * 0.2f;
            const float ap = std::fabs(post) * 0.2f;
            if (ap > chPk) chPk = ap;

            const float pL = post * panL;
            const float pR = post * panR;
            deskSumL[s] += pL;
            deskSumR[s] += pR;
            if (sndA > 0.005f) { nextAuxA_L[s] += pL * sndA; nextAuxA_R[s] += pR * sndA; }
            if (sndB > 0.005f) { nextAuxB_L[s] += pL * sndB; nextAuxB_R[s] += pR * sndB; }
        }
        st.peak = std::max(chPk, st.peak * 0.88f);
    }

    // Store Aux Send A/B for next block's DSK·4 AUX outputs
    for (int s = 0; s < BLOCK_SIZE; ++s) {
        deskAuxSendA_[0][s] = sanitizeVolt(nextAuxA_L[s]);
        deskAuxSendA_[1][s] = sanitizeVolt(nextAuxA_R[s]);
        deskAuxSendB_[0][s] = sanitizeVolt(nextAuxB_L[s]);
        deskAuxSendB_[1][s] = sanitizeVolt(nextAuxB_R[s]);
    }

    // Sum Aux Returns into Desk Master Bus
    const float retA = std::clamp(deskMasterParams_[2].load(std::memory_order_relaxed), 0.0f, 1.0f) * 1.4f;
    const float retB = std::clamp(deskMasterParams_[3].load(std::memory_order_relaxed), 0.0f, 1.0f) * 1.4f;
    for (int s = 0; s < BLOCK_SIZE; ++s) {
        const float rL = deskAuxRetA_[0][s] * retA + deskAuxRetB_[0][s] * retB;
        const float rR = deskAuxRetA_[1][s] * retA + deskAuxRetB_[1][s] * retB;
        if (std::fabs(rL) + std::fabs(rR) > 1e-6f) deskHasAudio = true;
        deskSumL[s] += rL;
        deskSumR[s] += rR;
    }

    // Desk Master Bus Glue Compressor + Soft Limiter + Additive Sum into Engine outL/outR!
    const float mGainP = std::clamp(deskMasterParams_[0].load(std::memory_order_relaxed), 0.0f, 1.0f);
    const float mCompP = std::clamp(deskMasterParams_[1].load(std::memory_order_relaxed), 0.0f, 1.0f);
    const float mGain  = mGainP * mGainP * 1.65f;
    float dmPkL = 0.0f, dmPkR = 0.0f;
    if (deskHasAudio) {
        for (int s = 0; s < BLOCK_SIZE; ++s) {
            float l = deskSumL[s] * 0.2f; // normalize ±5V -> ±1.0
            float r = deskSumR[s] * 0.2f;
            if (mCompP > 0.01f) {
                const float det = std::max(std::fabs(l), std::fabs(r));
                deskMasterCompEnv_ += ((det > deskMasterCompEnv_) ? compAtk : compRel) * (det - deskMasterCompEnv_);
                const float thr = 0.65f - mCompP * 0.42f;
                if (deskMasterCompEnv_ > thr) {
                    const float gr = 1.0f / (1.0f + (deskMasterCompEnv_ - thr) * (2.0f + mCompP * 5.0f));
                    l *= gr; r *= gr;
                }
                const float mk = 1.0f + mCompP * 0.45f;
                l *= mk; r *= mk;
            }
            l = fastTanh(l * mGain * 0.90f) * 1.11f;
            r = fastTanh(r * mGain * 0.90f) * 1.11f;
            dmPkL = std::max(dmPkL, std::fabs(l));
            dmPkR = std::max(dmPkR, std::fabs(r));
            // Sum cleanly into main stereo output alongside any OUT·M in the rack!
            outL[s] = fastTanh((outL[s] + l) * 0.92f) * 1.08f;
            outR[s] = fastTanh((outR[s] + r) * 0.92f) * 1.08f;
            scopeRing_[scopeWriteIdx_] = 0.5f * (outL[s] + outR[s]);
            scopeWriteIdx_ = (scopeWriteIdx_ + 1) & (SCOPE_SAMPLES - 1);
        }
    }
    deskMasterPeakL_ = std::max(dmPkL, deskMasterPeakL_ * 0.88f);
    deskMasterPeakR_ = std::max(dmPkR, deskMasterPeakR_ * 0.88f);
}

void Engine::processBlock(float outL[BLOCK_SIZE], float outR[BLOCK_SIZE], int64_t blockTimeNs) noexcept {
    enableFlushToZero();
    CompiledPlan* plan = acquirePlan();
    if (!plan) {
        std::memset(outL, 0, sizeof(float) * BLOCK_SIZE);
        std::memset(outR, 0, sizeof(float) * BLOCK_SIZE);
        return;
    }
    processBlockWithPlan(*plan, outL, outR, blockTimeNs);
    pinned_.store(nullptr);
}

void Engine::render(float* interleavedOut, int numFrames) noexcept {
    enableFlushToZero();
    const auto t0 = std::chrono::steady_clock::now();

    CompiledPlan* plan = acquirePlan();
    const uint32_t gen = plan ? plan->generation : 0;
    if (gen != lastSeenGeneration_) {
        lastSeenGeneration_ = gen;
        leftoverRead_ = BLOCK_SIZE;
        swapGain_ = 0.0f; // Clickless ~5 ms fade-in on patch/preset swap!
    }
    const float sr = std::max(8000.0f, sampleRate_.load(std::memory_order_relaxed));
    const auto callbackNs = std::chrono::duration_cast<std::chrono::nanoseconds>(t0.time_since_epoch()).count();
    nextBlockTimeNs_ = std::max<int64_t>(callbackNs, nextBlockTimeNs_);
    const float rampStep = 1.0f / std::max(16.0f, sr * 0.003f);     // ~3 ms mute ramp
    const float swapRampStep = 1.0f / std::max(32.0f, sr * 0.005f); // ~5 ms preset-swap fade-in

    const int clickReq = pendingJackClick_.exchange(0, std::memory_order_acquire);
    if (clickReq != 0) {
        const bool plugIn = (clickReq == 1);
        clickEnv_ = 1.0f;
        clickPhase1_ = 0.0f;
        clickPhase2_ = 0.0f;
        clickInc1_ = TWO_PI_F * (plugIn ? 1950.0f : 1120.0f) / sr;
        clickInc2_ = TWO_PI_F * (plugIn ? 3850.0f : 2100.0f) / sr;
        clickDecay_ = std::exp(-1.0f / std::max(8.0f, sr * (plugIn ? 0.0014f : 0.0011f)));
        clickAmp_ = plugIn ? 0.062f : 0.044f; // Subtle tactile snap (~ -24 dBFS), excluded from WAV takes!
    }

    int written = 0;
    while (written < numFrames) {
        if (leftoverRead_ >= BLOCK_SIZE) {
            if (plan) {
                processBlockWithPlan(*plan, leftoverL_, leftoverR_, nextBlockTimeNs_);
                nextBlockTimeNs_ += int64_t(BLOCK_SIZE * 1.e9 / sr + 0.5);
            } else {
                std::memset(leftoverL_, 0, sizeof(float) * BLOCK_SIZE);
                std::memset(leftoverR_, 0, sizeof(float) * BLOCK_SIZE);
            }
            leftoverRead_ = 0;
        }
        const int avail = BLOCK_SIZE - leftoverRead_;
        const int take  = std::min(avail, numFrames - written);
        const float targetGain = masterMuted_.load(std::memory_order_relaxed) ? 0.0f : 1.0f;
        for (int i = 0; i < take; ++i) {
            if (muteGain_ < targetGain) muteGain_ = std::min(targetGain, muteGain_ + rampStep);
            else if (muteGain_ > targetGain) muteGain_ = std::max(targetGain, muteGain_ - rampStep);
            if (swapGain_ < 1.0f) swapGain_ = std::min(1.0f, swapGain_ + swapRampStep);
            float clickSig = 0.0f;
            if (clickEnv_ > 1e-4f) {
                clickSig = (0.65f * std::sin(clickPhase1_) + 0.35f * std::sin(clickPhase2_)) * clickEnv_ * clickAmp_;
                clickPhase1_ += clickInc1_;
                clickPhase2_ += clickInc2_;
                clickEnv_ *= clickDecay_;
            } else {
                clickEnv_ = 0.0f;
            }
            const float g = muteGain_ * swapGain_;
            const int dst = (written + i) * 2;
            const float outL = std::clamp(leftoverL_[leftoverRead_ + i] * g + clickSig * muteGain_, -1.0f, 1.0f);
            const float outR = std::clamp(leftoverR_[leftoverRead_ + i] * g + clickSig * muteGain_, -1.0f, 1.0f);
            interleavedOut[dst]     = outL;
            interleavedOut[dst + 1] = outR;
        }
        leftoverRead_ += take;
        written += take;
    }

    pinned_.store(nullptr);
    player_.mix(interleavedOut, numFrames, muteGain_);
    const auto t1 = std::chrono::steady_clock::now();
    const float elapsedUs = std::chrono::duration<float, std::micro>(t1 - t0).count();
    const float budgetUs  = (static_cast<float>(numFrames) / sampleRate_.load(std::memory_order_relaxed)) * 1e6f;
    if (budgetUs > 0.0f) {
        const float pct = std::clamp((elapsedUs / budgetUs) * 100.0f, 0.0f, 99.9f);
        cpu_ = cpu_ * 0.85f + pct * 0.15f;
    }
}

int Engine::packTelemetry(float* out_buf, int max_floats) const noexcept {
    if (!out_buf || max_floats < 222) return 0;
    const auto t = readTelemetry();
    out_buf[0] = t.masterPeakL;
    out_buf[1] = t.masterPeakR;
    out_buf[2] = t.cpuLoadPct;
    const int maxMods = std::min(static_cast<int>(t.moduleCount), (max_floats - 222) / 37);
    out_buf[3] = static_cast<float>(maxMods);
    for (int i = 0; i < 64; ++i) out_buf[4 + i] = t.scope[i];
    for (int i = 0; i < 64; ++i) out_buf[68 + i] = t.crtA[i];
    for (int i = 0; i < 64; ++i) out_buf[132 + i] = t.crtB[i];
    for (int i = 0; i < 6; ++i) out_buf[196 + i] = t.busPeak[i];
    for (int i = 0; i < 16; ++i) out_buf[202 + i] = t.deskPeak[i];
    out_buf[218] = t.deskMasterPeakL;
    out_buf[219] = t.deskMasterPeakR;

    int off = 220;
    for (int m = 0; m < maxMods; ++m) {
        const auto& mt = t.modules[m];
        out_buf[off] = static_cast<float>(mt.moduleId);
        for (int p = 0; p < 16; ++p) out_buf[off + 1 + p] = mt.inPeak[p];
        for (int p = 0; p < 16; ++p) out_buf[off + 17 + p] = mt.outPeak[p];
        for (int a = 0; a < 4; ++a) out_buf[off + 33 + a] = mt.aux[a];
        off += 37;
    }
    out_buf[off++] = static_cast<float>(recorderStatus());
    out_buf[off++] = static_cast<float>(midi.inputBars.load() & 0xffffff);
    return off;
}

EngineTelemetry Engine::readTelemetry() const noexcept {
    std::lock_guard<std::mutex> lock(telemetryReaders_);
    int idx;
    do {
        idx = telemetryReadIdx_.load();
        reading_.store(idx);
    } while (idx != telemetryReadIdx_.load());
    const auto result = telemetryBuf_[idx];
    displayedFrame_.store(result.frameCounter, std::memory_order_relaxed);
    reading_.store(-1);
    return result;
}

void Engine::loadDefaultFenixPatch() {
    clearPatch();
    // Skiff A modules (Voice + Filter + Env + Bus A + Master Out)
    const int32_t vco  = addModule(ModuleType::VCO_COMPLEX, 1);
    const int32_t vcf  = addModule(ModuleType::VCF_SVF,     2);
    const int32_t env  = addModule(ModuleType::ENV_FUNC,    3);
    const int32_t busA = addModule(ModuleType::BUS_6,       4);
    const int32_t outM = addModule(ModuleType::OUT_MASTER,  5);

    // Skiff B modules (Sequencer + LFO + Bus B)
    const int32_t seq  = addModule(ModuleType::SEQ_8,       6);
    const int32_t lfo  = addModule(ModuleType::LFO_NOISE,   7);
    const int32_t busB = addModule(ModuleType::BUS_6,       8);

    // Patch Skiff B -> Bus B (B1=Pitch, B2=Gate, B3=LFO)
    addCable(seq, 0, busB, 0);
    addCable(seq, 1, busB, 1);
    addCable(lfo, 0, busB, 2);

    // Patch Bus A -> Skiff A Voice -> Master Out
    addCable(busA, 0, vco, 0);  // B1 Pitch -> VCO V/OCT
    addCable(busA, 1, env, 0);  // B2 Gate  -> ENV TRIG
    addCable(busA, 2, vcf, 2);  // B3 LFO   -> VCF FM
    addCable(vco,  0, vcf, 0);  // VCO MAIN -> VCF IN
    addCable(env,  0, vcf, 1);  // ENV OUT  -> VCF CV
    addCable(vcf,  0, outM, 0); // VCF OUT  -> OUT L (R normalled)

    commit();
}

} // namespace patchcart
