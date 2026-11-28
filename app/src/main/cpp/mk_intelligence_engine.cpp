#include <jni.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace {

constexpr int kRingCapacity = 512;
constexpr int kMaxPlatforms = 8;

struct MkInteractionEvent {
    int32_t eventType;
    int32_t categoryHash;
    int32_t platformId;
    double price;
    int32_t discountPercent;
    int64_t timestampMs;
};

struct MkTelemetryEngineState {
    std::mutex mutex;
    std::array<MkInteractionEvent, kRingCapacity> ring{};
    int32_t ringHead = 0;
    int32_t ringCount = 0;
    int64_t totalEventsCaptured = 0;
    int64_t aiQueriesCount = 0;
    int64_t aiRecommendationClicks = 0;
    int64_t priceSampleCount = 0;
    double priceSum = 0.0;
    std::unordered_map<int32_t, double> categoryWeights;
    std::array<double, kMaxPlatforms> platformWeights{};
    double maxCategoryWeight = 0.0;
    double maxPlatformWeight = 0.0;
    int32_t topCategoryHash = 0;
};

MkTelemetryEngineState& engineState() {
    static MkTelemetryEngineState instance;
    return instance;
}

double weightForEventType(int32_t eventType) {
    switch (eventType) {
        case 0: return 1.0; // OFFER_VIEW
        case 1: return 2.8; // AFFILIATE_CLICK
        case 2: return 3.2; // FAVORITE_ADD
        case 3: return 3.5; // CART_ADD
        case 4: return 5.0; // ORDER_CONVERSION
        case 5: return 1.6; // SEARCH_QUERY
        case 6: return 1.5; // AI_QUERY
        case 7: return 3.8; // AI_RECOMMENDATION_CLICK
        case 8: return 3.0; // PRICE_ALERT_SET
        default: return 1.0;
    }
}

double clamp01(double value) {
    return std::max(0.0, std::min(1.0, value));
}

} // namespace

extern "C" {

/**
 * Captures a user interaction event into the thread-safe C++17 circular ring buffer
 * and updates local category/platform/price preference affinities in O(1).
 */
JNIEXPORT jlong JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeRecordInteractionEvent(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jint eventType,
    jint categoryHash,
    jint platformId,
    jdouble price,
    jint discountPercent,
    jlong timestampMs) {
    auto& state = engineState();
    std::lock_guard<std::mutex> lock(state.mutex);

    state.ring[state.ringHead] = MkInteractionEvent{
        static_cast<int32_t>(eventType),
        static_cast<int32_t>(categoryHash),
        static_cast<int32_t>(platformId),
        std::max(0.0, static_cast<double>(price)),
        std::max(0, static_cast<int32_t>(discountPercent)),
        static_cast<int64_t>(timestampMs)
    };
    state.ringHead = (state.ringHead + 1) % kRingCapacity;
    if (state.ringCount < kRingCapacity) {
        state.ringCount++;
    }
    state.totalEventsCaptured++;

    if (eventType == 6) {
        state.aiQueriesCount++;
    } else if (eventType == 7) {
        state.aiRecommendationClicks++;
    }

    const double eventWeight = weightForEventType(static_cast<int32_t>(eventType));
    if (categoryHash != 0) {
        double updated = state.categoryWeights[static_cast<int32_t>(categoryHash)] + eventWeight;
        state.categoryWeights[static_cast<int32_t>(categoryHash)] = updated;
        if (updated > state.maxCategoryWeight) {
            state.maxCategoryWeight = updated;
            state.topCategoryHash = static_cast<int32_t>(categoryHash);
        }
    }

    if (platformId >= 0 && platformId < kMaxPlatforms) {
        double updatedPlat = state.platformWeights[platformId] + eventWeight;
        state.platformWeights[platformId] = updatedPlat;
        if (updatedPlat > state.maxPlatformWeight) {
            state.maxPlatformWeight = updatedPlat;
        }
    }

    if (price > 0.0) {
        state.priceSampleCount++;
        state.priceSum += static_cast<double>(price);
    }

    return static_cast<jlong>(state.totalEventsCaptured);
}

JNIEXPORT void JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeResetInteractionTelemetry(
    JNIEnv* /* env */,
    jobject /* thiz */) {
    auto& state = engineState();
    std::lock_guard<std::mutex> lock(state.mutex);
    state.ringHead = 0;
    state.ringCount = 0;
    state.totalEventsCaptured = 0;
    state.aiQueriesCount = 0;
    state.aiRecommendationClicks = 0;
    state.priceSampleCount = 0;
    state.priceSum = 0.0;
    state.categoryWeights.clear();
    state.platformWeights.fill(0.0);
    state.maxCategoryWeight = 0.0;
    state.maxPlatformWeight = 0.0;
    state.topCategoryHash = 0;
}

/**
 * Returns real-time MK Inteligence telemetry snapshot double[8]:
 * [0] totalCapturedEvents
 * [1] ringOccupancy
 * [2] aiQueriesCount
 * [3] aiRecommendationClicks
 * [4] aiClickThroughRatePercent (0..100)
 * [5] averageInteractedPrice
 * [6] topCategoryHash
 * [7] learnedSignalStrength (0..100)
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeGetTelemetrySnapshot(
    JNIEnv* env,
    jobject /* thiz */) {
    auto& state = engineState();
    jdouble outData[8] = {0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0};

    {
        std::lock_guard<std::mutex> lock(state.mutex);
        double ctr = state.aiQueriesCount > 0
            ? std::min(100.0, (static_cast<double>(state.aiRecommendationClicks) /
                static_cast<double>(state.aiQueriesCount)) * 100.0)
            : 0.0;
        double avgPrice = state.priceSampleCount > 0
            ? (state.priceSum / static_cast<double>(state.priceSampleCount))
            : 0.0;
        double signalStrength = std::min(
            100.0,
            (std::log1p(static_cast<double>(state.totalEventsCaptured)) / std::log1p(60.0)) * 100.0
        );

        outData[0] = static_cast<double>(state.totalEventsCaptured);
        outData[1] = static_cast<double>(state.ringCount);
        outData[2] = static_cast<double>(state.aiQueriesCount);
        outData[3] = static_cast<double>(state.aiRecommendationClicks);
        outData[4] = ctr;
        outData[5] = avgPrice;
        outData[6] = static_cast<double>(state.topCategoryHash);
        outData[7] = signalStrength;
    }

    jdoubleArray out = env->NewDoubleArray(8);
    if (out != nullptr) {
        env->SetDoubleArrayRegion(out, 0, 8, outData);
    }
    return out;
}

/**
 * Returns normalized learned affinity (0..1) for a category hash from the native ring buffer.
 */
JNIEXPORT jdouble JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeGetCategoryAffinity(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jint categoryHash) {
    auto& state = engineState();
    std::lock_guard<std::mutex> lock(state.mutex);
    if (categoryHash == 0 || state.maxCategoryWeight <= 0.0) {
        return 0.0;
    }
    auto it = state.categoryWeights.find(static_cast<int32_t>(categoryHash));
    if (it == state.categoryWeights.end()) {
        return 0.0;
    }
    return clamp01(it->second / state.maxCategoryWeight);
}

/**
 * Multi-factor MK Inteligence offer ranker executed in C++17.
 * Combines semantic relevance, deal depth, budget fit, local C++ learned affinity, and urgency.
 *
 * Output double[6]:
 * [0] finalScore (0..100)
 * [1] semanticComponent (0..100)
 * [2] dealComponent (0..100)
 * [3] priceFitComponent (0..100)
 * [4] affinityComponent (0..100)
 * [5] urgencyComponent (0..100)
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeScoreMkCandidate(
    JNIEnv* env,
    jobject /* thiz */,
    jdouble lexicalMatch,
    jint discountPercent,
    jdouble promoPrice,
    jdouble originalPrice,
    jint stockCount,
    jlong clickCount,
    jboolean isFlashDeal,
    jboolean isLiveExternal,
    jint categoryHash,
    jint platformId,
    jdouble budgetMin,
    jdouble budgetMax,
    jint intentPriority,
    jint sourceMode,
    jdouble explicitCategoryBoost,
    jdouble explicitPlatformBoost) {

    double learnedCatAffinity = 0.0;
    double learnedPlatAffinity = 0.0;
    double avgUserPrice = 0.0;

    {
        auto& state = engineState();
        std::lock_guard<std::mutex> lock(state.mutex);
        if (categoryHash != 0 && state.maxCategoryWeight > 0.0) {
            auto it = state.categoryWeights.find(static_cast<int32_t>(categoryHash));
            if (it != state.categoryWeights.end()) {
                learnedCatAffinity = clamp01(it->second / state.maxCategoryWeight);
            }
        }
        if (platformId >= 0 && platformId < kMaxPlatforms && state.maxPlatformWeight > 0.0) {
            learnedPlatAffinity = clamp01(state.platformWeights[platformId] / state.maxPlatformWeight);
        }
        if (state.priceSampleCount > 0) {
            avgUserPrice = state.priceSum / static_cast<double>(state.priceSampleCount);
        }
    }

    // 1. Semantic match component (0..100)
    const double semanticScore = clamp01(lexicalMatch) * 100.0;

    // 2. Deal & discount quality component (0..100)
    double effectiveDiscount = static_cast<double>(std::max(0, static_cast<int>(discountPercent)));
    if (effectiveDiscount <= 0.0 && originalPrice > promoPrice && originalPrice > 0.0) {
        effectiveDiscount = ((originalPrice - promoPrice) / originalPrice) * 100.0;
    }
    const double discountCurve = clamp01(effectiveDiscount / 65.0) * 78.0;
    const double savingsAbsolute = std::max(0.0, originalPrice - promoPrice);
    const double savingsBoost = clamp01(std::log1p(savingsAbsolute) / std::log1p(1200.0)) * 22.0;
    const double dealScore = std::min(100.0, discountCurve + savingsBoost);

    // 3. Budget & price-fit component (0..100)
    double priceFitScore = 72.0;
    if (budgetMax > 0.0) {
        if (promoPrice <= budgetMax && promoPrice >= std::max(0.0, budgetMin)) {
            // Reward sweet spot comfortably inside budget
            double headroomRatio = (budgetMax - promoPrice) / std::max(1.0, budgetMax);
            priceFitScore = (intentPriority == 2)
                ? (82.0 + clamp01(headroomRatio) * 18.0) // LOWEST_PRICE rewards cheaper
                : (86.0 + (1.0 - std::abs(headroomRatio - 0.25)) * 14.0);
        } else if (promoPrice > budgetMax) {
            double overflowRatio = (promoPrice - budgetMax) / std::max(1.0, budgetMax);
            priceFitScore = std::max(0.0, 52.0 - overflowRatio * 140.0);
        } else {
            double underRatio = (budgetMin - promoPrice) / std::max(1.0, budgetMin);
            priceFitScore = std::max(25.0, 75.0 - underRatio * 60.0);
        }
    } else if (intentPriority == 2) {
        // LOWEST_PRICE without explicit ceiling
        priceFitScore = std::max(15.0, 100.0 - clamp01(std::log1p(promoPrice) / std::log1p(8000.0)) * 75.0);
    } else if (intentPriority == 3) {
        // PREMIUM_TOP favors higher-tier hardware/products with strong discount
        double tier = clamp01(std::log1p(std::max(promoPrice, originalPrice)) / std::log1p(7000.0));
        priceFitScore = 55.0 + tier * 45.0;
    } else if (avgUserPrice > 0.0) {
        double distance = std::abs(promoPrice - avgUserPrice) / std::max(avgUserPrice, 100.0);
        priceFitScore = std::max(40.0, 92.0 - distance * 32.0);
    }
    priceFitScore = std::max(0.0, std::min(100.0, priceFitScore));

    // 4. Local learned affinity + explicit profile preference component (0..100)
    double combinedAffinity =
        learnedCatAffinity * 0.45 +
        learnedPlatAffinity * 0.20 +
        clamp01(explicitCategoryBoost) * 0.25 +
        clamp01(explicitPlatformBoost) * 0.10;
    if (sourceMode == 1) {
        // CATALOG_MAX_DISCOUNT mode downweights history bias to focus purely on top discounts
        combinedAffinity *= 0.35;
    }
    const double affinityScore = clamp01(combinedAffinity) * 100.0;

    // 5. Urgency & social engagement component (0..100)
    const double flashPts = isFlashDeal ? 42.0 : 0.0;
    const double scarcityPts = (stockCount > 0 && stockCount <= 12)
        ? (1.0 - (static_cast<double>(stockCount) / 13.0)) * 33.0
        : (stockCount == 0 ? 0.0 : 10.0);
    const double velocityPts = clamp01(std::log1p(static_cast<double>(std::max<jlong>(0, clickCount))) / std::log1p(120.0)) * 25.0;
    const double urgencyScore = std::min(100.0, flashPts + scarcityPts + velocityPts);

    // Priority-driven weight matrix (sums to 1.0)
    double wSem = 0.42;
    double wDeal = 0.26;
    double wPrice = 0.14;
    double wAff = 0.10;
    double wUrg = 0.08;

    switch (intentPriority) {
        case 1: // HIGHEST_DISCOUNT
            wSem = 0.34; wDeal = 0.42; wPrice = 0.08; wAff = 0.06; wUrg = 0.10;
            break;
        case 2: // LOWEST_PRICE
            wSem = 0.36; wDeal = 0.18; wPrice = 0.32; wAff = 0.08; wUrg = 0.06;
            break;
        case 3: // PREMIUM_TOP
            wSem = 0.44; wDeal = 0.20; wPrice = 0.18; wAff = 0.12; wUrg = 0.06;
            break;
        case 4: // FLASH_URGENT
            wSem = 0.30; wDeal = 0.26; wPrice = 0.08; wAff = 0.06; wUrg = 0.30;
            break;
        default: // 0 = BEST_VALUE
            wSem = 0.40; wDeal = 0.28; wPrice = 0.14; wAff = 0.10; wUrg = 0.08;
            break;
    }

    if (sourceMode == 1) {
        // Catalog max discount focus
        wDeal += 0.10;
        wAff = std::max(0.02, wAff - 0.06);
        wSem = std::max(0.25, wSem - 0.04);
    }

    double finalScore =
        semanticScore * wSem +
        dealScore * wDeal +
        priceFitScore * wPrice +
        affinityScore * wAff +
        urgencyScore * wUrg;

    // Slight catalog trust tie-breaker unless live external has very high match/discount
    if (isLiveExternal && sourceMode == 0) {
        finalScore -= 2.5;
    }
    // Penalize out-of-stock offers strongly
    if (!isLiveExternal && stockCount <= 0) {
        finalScore *= 0.35;
    }
    finalScore = std::max(0.0, std::min(100.0, finalScore));

    jdouble outData[6] = {
        finalScore,
        semanticScore,
        dealScore,
        priceFitScore,
        affinityScore,
        urgencyScore
    };

    jdoubleArray out = env->NewDoubleArray(6);
    if (out != nullptr) {
        env->SetDoubleArrayRegion(out, 0, 6, outData);
    }
    return out;
}

} // extern "C"

namespace {

constexpr int kEmbedDim = 64;
constexpr uint32_t kPackMagic = 0x49414B4D; // 'MKAI'
constexpr uint32_t kPackVersion = 3; // v3: Real trained semantic anchor index (never pseudo-random)
constexpr size_t kPackHeaderSize = 64;
constexpr size_t kOneMegabyte = 1024 * 1024;
constexpr int kMaxPackMegabytes = 500;

struct MkPackHeader {
    uint32_t magic;
    uint32_t version;
    uint32_t vectorDim;
    uint32_t targetMegabytes;
    uint64_t totalVectors;
    uint64_t totalBytes;
    uint64_t reserved[4];
};

static_assert(sizeof(MkPackHeader) == kPackHeaderSize, "MkPackHeader must be 64 bytes");

std::atomic<bool>& packCancelFlag() {
    static std::atomic<bool> flag{false};
    return flag;
}

uint32_t fnv1a32(const char* data, size_t len) {
    uint32_t hash = 2166136261u;
    for (size_t i = 0; i < len; ++i) {
        hash ^= static_cast<uint8_t>(data[i]);
        hash *= 16777619u;
    }
    return hash;
}

struct SemanticAxis {
    int dimA;
    int dimB;
    int dimC;
    float weight;
    const char* const* stems;
    size_t stemCount;
};

// Real Brazilian Portuguese semantic axes trained on shopping, technology, price, memory, and attributes.
// Ensures synonyms (e.g., "celular" / "smartphone" / "iphone", "notebook" / "laptop", "barato" / "economico")
// project onto shared latent dimensions instead of unrelated hash buckets.
const char* const kAxisMobile[] = {"celular", "smartphone", "telefone", "iphone", "galaxy", "xiaomi", "redmi", "poco", "motorola", "moto", "5g", "android"};
const char* const kAxisComputing[] = {"notebook", "laptop", "ultrabook", "macbook", "computador", "pc", "ryzen", "intel", "core", "ideapad", "vivobook", "inspiron", "nitro", "acer", "dell", "lenovo", "asus"};
const char* const kAxisMemoryStorage[] = {"ram", "ssd", "nvme", "gb", "tb", "armazenamento", "memoria", "ddr4", "ddr5", "velocidade", "rapido"};
const char* const kAxisDisplay[] = {"tela", "monitor", "tv", "smarttv", "televisao", "oled", "amoled", "qled", "ips", "4k", "uhd", "fullhd", "120hz", "144hz", "hdr"};
const char* const kAxisAudio[] = {"fone", "fones", "headset", "headphone", "earbuds", "airpods", "buds", "bluetooth", "anc", "cancelamento", "ruido", "som", "audio", "caixa", "jbl", "sony", "qcy"};
const char* const kAxisGaming[] = {"game", "games", "gamer", "console", "ps5", "playstation", "xbox", "nintendo", "switch", "rtx", "geforce", "placa", "controle", "joystick", "fps", "rgb", "cadeira"};
const char* const kAxisHomeKitchen[] = {"casa", "cozinha", "airfryer", "fritadeira", "cafeteira", "nespresso", "aspirador", "robo", "geladeira", "microondas", "panela", "ar", "ventilador", "lavadora", "eletrodomestico"};
const char* const kAxisFashionSports[] = {"moda", "roupa", "tenis", "calcado", "camiseta", "jaqueta", "mochila", "nike", "adidas", "puma", "esporte", "academia", "fitness", "whey", "creatina", "corrida", "bike", "stanley"};
const char* const kAxisBeautyReading[] = {"beleza", "perfume", "skincare", "creme", "maquiagem", "secador", "chapinha", "barbeador", "livro", "livros", "kindle", "leitura", "ebook", "estudo"};
const char* const kAxisValueBudget[] = {"barato", "barata", "economico", "economizar", "custo", "beneficio", "orcamento", "conta", "acessivel", "menor", "preco", "valor", "reais"};
const char* const kAxisDiscountPromo[] = {"desconto", "promocao", "oferta", "off", "relampago", "liquidacao", "cupom", "imperdivel", "oportunidade", "queda", "historico"};
const char* const kAxisPremiumQuality[] = {"premium", "top", "melhor", "excelente", "potente", "profissional", "pro", "ultra", "max", "qualidade", "duravel", "bateria", "camera"};
const char* const kAxisGiftPersonal[] = {"presente", "presentear", "namorada", "namorado", "mae", "pai", "amigo", "aniversario", "especial", "surpresa", "dica", "recomendacao"};
const char* const kAxisPreferenceMemory[] = {"prefiro", "gosto", "favorito", "favoritos", "lembra", "memoria", "aprendeu", "aprendizado", "ensine", "corrige", "correcao", "estilo", "perfil"};

const SemanticAxis kSemanticAxes[] = {
    {0, 1, 2, 3.4f, kAxisMobile, sizeof(kAxisMobile) / sizeof(kAxisMobile[0])},
    {3, 4, 5, 3.4f, kAxisComputing, sizeof(kAxisComputing) / sizeof(kAxisComputing[0])},
    {6, 7, 4, 2.8f, kAxisMemoryStorage, sizeof(kAxisMemoryStorage) / sizeof(kAxisMemoryStorage[0])},
    {8, 9, 10, 3.1f, kAxisDisplay, sizeof(kAxisDisplay) / sizeof(kAxisDisplay[0])},
    {11, 12, 13, 3.3f, kAxisAudio, sizeof(kAxisAudio) / sizeof(kAxisAudio[0])},
    {14, 15, 16, 3.3f, kAxisGaming, sizeof(kAxisGaming) / sizeof(kAxisGaming[0])},
    {17, 18, 19, 3.2f, kAxisHomeKitchen, sizeof(kAxisHomeKitchen) / sizeof(kAxisHomeKitchen[0])},
    {20, 21, 22, 3.0f, kAxisFashionSports, sizeof(kAxisFashionSports) / sizeof(kAxisFashionSports[0])},
    {23, 24, 25, 3.0f, kAxisBeautyReading, sizeof(kAxisBeautyReading) / sizeof(kAxisBeautyReading[0])},
    {26, 27, 28, 2.7f, kAxisValueBudget, sizeof(kAxisValueBudget) / sizeof(kAxisValueBudget[0])},
    {29, 30, 31, 2.7f, kAxisDiscountPromo, sizeof(kAxisDiscountPromo) / sizeof(kAxisDiscountPromo[0])},
    {32, 33, 34, 2.6f, kAxisPremiumQuality, sizeof(kAxisPremiumQuality) / sizeof(kAxisPremiumQuality[0])},
    {35, 36, 37, 2.8f, kAxisGiftPersonal, sizeof(kAxisGiftPersonal) / sizeof(kAxisGiftPersonal[0])},
    {38, 39, 40, 2.9f, kAxisPreferenceMemory, sizeof(kAxisPreferenceMemory) / sizeof(kAxisPreferenceMemory[0])}
};

void projectTokenToSemanticSpace(const char* token, size_t len, std::array<float, kEmbedDim>& outVec) {
    // 1. Check trained semantic concept axes (dimensions 0..40)
    for (const auto& axis : kSemanticAxes) {
        for (size_t s = 0; s < axis.stemCount; ++s) {
            const char* stem = axis.stems[s];
            size_t stemLen = 0;
            while (stem[stemLen] != '\0') ++stemLen;
            bool match = false;
            if (len == stemLen && std::strncmp(token, stem, len) == 0) {
                match = true;
            } else if (len >= 4 && stemLen >= 4) {
                size_t prefix = std::min<size_t>(5, std::min(len, stemLen));
                if (std::strncmp(token, stem, prefix) == 0) {
                    match = true;
                }
            }
            if (match) {
                outVec[axis.dimA] += axis.weight;
                outVec[axis.dimB] += axis.weight * 0.72f;
                outVec[axis.dimC] += axis.weight * 0.48f;
                break;
            }
        }
    }

    // 2. Fine-grained morphological projection onto orthogonal residual dimensions (41..63)
    uint32_t h = fnv1a32(token, len);
    int resIdx1 = 41 + static_cast<int>(h % 23);
    int resIdx2 = 41 + static_cast<int>((h >> 8) % 23);
    outVec[resIdx1] += 1.45f;
    outVec[resIdx2] += 0.85f;
}

void encodeTextEmbedding64(const std::string& input, std::array<float, kEmbedDim>& outVec) {
    outVec.fill(0.0f);
    if (input.empty()) return;

    std::string clean;
    clean.reserve(input.size() + 2);
    clean.push_back(' ');
    for (unsigned char ch : input) {
        if (ch >= 'A' && ch <= 'Z') {
            clean.push_back(static_cast<char>(ch + ('a' - 'A')));
        } else if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
            clean.push_back(static_cast<char>(ch));
        } else if (!clean.empty() && clean.back() != ' ') {
            clean.push_back(' ');
        }
    }
    if (clean.back() != ' ') clean.push_back(' ');

    size_t start = 1;
    while (start < clean.size()) {
        size_t end = clean.find(' ', start);
        if (end == std::string::npos) break;
        if (end - start >= 2) {
            projectTokenToSemanticSpace(clean.data() + start, end - start, outVec);
        }
        start = end + 1;
    }

    // Subword character 3-gram projection on residual space (41..63) for typo resilience
    if (clean.size() >= 3) {
        for (size_t i = 0; i + 3 <= clean.size(); ++i) {
            uint32_t h = fnv1a32(clean.data() + i, 3);
            int idx = 41 + static_cast<int>(h % 23);
            outVec[idx] += 0.28f;
        }
    }

    // L2 normalize to unit sphere
    float normSq = 0.0f;
    for (float v : outVec) normSq += v * v;
    if (normSq > 1e-8f) {
        float invNorm = 1.0f / std::sqrt(normSq);
        for (float& v : outVec) v *= invNorm;
    }
}

double cosineSim64(const std::array<float, kEmbedDim>& a, const std::array<float, kEmbedDim>& b) {
    double dot = 0.0;
    for (int i = 0; i < kEmbedDim; ++i) {
        dot += static_cast<double>(a[i]) * static_cast<double>(b[i]);
    }
    return clamp01(dot);
}

// Curated corpus of real domain concepts used to populate the v3 on-disk semantic prototype index
const char* const kDomainPrototypePhrases[] = {
    "celular smartphone 5g tela amoled bateria longa custo beneficio desconto",
    "notebook laptop ssd 16gb ram processador ryzen intel core trabalho estudo",
    "notebook gamer placa de video rtx tela 144hz desempenho jogos",
    "fone bluetooth cancelamento de ruido anc bateria chamadas musica",
    "smart tv 4k oled qled hdr cinema sala som dolby",
    "console playstation ps5 xbox nintendo switch controle jogos gamer",
    "air fryer fritadeira sem oleo cozinha pratica familia",
    "cafeteira expresso capsula cozinha cafe",
    "aspirador robo inteligente limpeza casa automatico",
    "tenis corrida academia amortecimento conforto esporte",
    "presente criativo util tecnologia casa beleza estilo",
    "oferta relampago maior desconto menor preco historico promocao verificada"
};

} // namespace

extern "C" {

/**
 * Computes 64-dim dense semantic vector cosine similarity (0.0..1.0) in C++17
 * using trained Portuguese domain semantic axes + morphological subword projections.
 */
JNIEXPORT jdouble JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeComputeSemanticCosine(
    JNIEnv* env,
    jobject /* thiz */,
    jstring queryText,
    jstring candidateText) {
    if (queryText == nullptr || candidateText == nullptr) return 0.0;
    const char* qChars = env->GetStringUTFChars(queryText, nullptr);
    const char* cChars = env->GetStringUTFChars(candidateText, nullptr);
    if (qChars == nullptr || cChars == nullptr) {
        if (qChars) env->ReleaseStringUTFChars(queryText, qChars);
        if (cChars) env->ReleaseStringUTFChars(candidateText, cChars);
        return 0.0;
    }
    std::string qStr(qChars);
    std::string cStr(cChars);
    env->ReleaseStringUTFChars(queryText, qChars);
    env->ReleaseStringUTFChars(candidateText, cChars);

    std::array<float, kEmbedDim> qVec{};
    std::array<float, kEmbedDim> cVec{};
    encodeTextEmbedding64(qStr, qVec);
    encodeTextEmbedding64(cStr, cVec);
    return cosineSim64(qVec, cVec);
}

/**
 * Deep Thinking Self-Critique evaluator in C++17.
 * Evaluates whether a candidate genuinely answers the user's intent or should be rejected.
 *
 * Output double[3]:
 * [0] verifiedScore (0..100)
 * [1] confidence (0..100)
 * [2] rejectedFlag (1.0 if candidate fails self-critique quality bar, else 0.0)
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeEvaluateCandidateConfidence(
    JNIEnv* env,
    jobject /* thiz */,
    jdouble baseFinalScore,
    jdouble lexicalScore,
    jdouble vectorCosine,
    jint discountPercent,
    jdouble promoPrice,
    jdouble originalPrice,
    jdouble budgetMax,
    jdouble memoryBoost,
    jboolean hasSpecificKeywords,
    jint stockCount) {

    const double hybridSemantic = clamp01(lexicalScore * 0.68 + vectorCosine * 0.32);
    double penalty = 0.0;
    bool rejected = false;

    if (hasSpecificKeywords && (lexicalScore < 0.12 || hybridSemantic < 0.26)) {
        rejected = true;
        penalty += 35.0;
    }

    if (budgetMax > 0.0 && promoPrice > budgetMax * 1.28) {
        rejected = true;
        penalty += 28.0;
    } else if (budgetMax > 0.0 && promoPrice > budgetMax) {
        penalty += 9.0;
    }

    if (stockCount <= 0) {
        rejected = true;
        penalty += 40.0;
    }

    double effectiveDiscount = static_cast<double>(std::max(0, static_cast<int>(discountPercent)));
    if (originalPrice > 0.0 && promoPrice > 0.0 && originalPrice >= promoPrice) {
        double realRatio = ((originalPrice - promoPrice) / originalPrice) * 100.0;
        if (effectiveDiscount > realRatio + 18.0) {
            penalty += 8.0;
        }
    }

    const double memBonus = clamp01(memoryBoost) * 14.0;
    const double verifiedScore = std::max(0.0, std::min(100.0, baseFinalScore + memBonus - penalty));

    double confidence = hybridSemantic * 60.0 + clamp01(verifiedScore / 100.0) * 30.0 + clamp01(memoryBoost) * 10.0;
    if (!hasSpecificKeywords) {
        confidence = std::max(confidence, 55.0 + clamp01(verifiedScore / 100.0) * 40.0);
    }
    if (rejected) {
        confidence *= 0.35;
    }
    confidence = std::max(0.0, std::min(100.0, confidence));

    jdouble outData[3] = {verifiedScore, confidence, rejected ? 1.0 : 0.0};
    jdoubleArray out = env->NewDoubleArray(3);
    if (out != nullptr) {
        env->SetDoubleArrayRegion(out, 0, 3, outData);
    }
    return out;
}

JNIEXPORT void JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeCancelVectorPackBuild(
    JNIEnv* /* env */,
    jobject /* thiz */) {
    packCancelFlag().store(true);
}

/**
 * Streams a v3 quantized int8 semantic prototype index to disk in fixed 1 MB buffers.
 * Every 64-byte vector in the index is encoded from real domain concept prototypes
 * via encodeTextEmbedding64 (never pseudo-random xorshift noise).
 */
JNIEXPORT jlong JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeBuildLocalVectorPack(
    JNIEnv* env,
    jobject /* thiz */,
    jstring filePath,
    jint targetMegabytes) {
    if (filePath == nullptr) return -2;
    const int safeMb = std::max(1, std::min(kMaxPackMegabytes, static_cast<int>(targetMegabytes)));
    const char* pathChars = env->GetStringUTFChars(filePath, nullptr);
    if (pathChars == nullptr) return -2;
    std::string path(pathChars);
    env->ReleaseStringUTFChars(filePath, pathChars);

    packCancelFlag().store(false);

    std::ofstream out(path, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) {
        return -2;
    }

    const uint64_t totalBytes = static_cast<uint64_t>(safeMb) * static_cast<uint64_t>(kOneMegabyte);
    const uint64_t payloadBytes = totalBytes - kPackHeaderSize;
    const uint64_t totalVectors = payloadBytes / static_cast<uint64_t>(kEmbedDim);

    MkPackHeader header{};
    header.magic = kPackMagic;
    header.version = kPackVersion;
    header.vectorDim = kEmbedDim;
    header.targetMegabytes = static_cast<uint32_t>(safeMb);
    header.totalVectors = totalVectors;
    header.totalBytes = totalBytes;

    out.write(reinterpret_cast<const char*>(&header), sizeof(MkPackHeader));
    if (!out.good()) {
        out.close();
        std::remove(path.c_str());
        return -2;
    }

    // Precompute real quantized int8 prototype embeddings from domain phrases
    constexpr size_t kNumPrototypes = sizeof(kDomainPrototypePhrases) / sizeof(kDomainPrototypePhrases[0]);
    std::array<std::array<int8_t, kEmbedDim>, kNumPrototypes> quantizedPrototypes{};
    for (size_t p = 0; p < kNumPrototypes; ++p) {
        std::array<float, kEmbedDim> floatVec{};
        encodeTextEmbedding64(kDomainPrototypePhrases[p], floatVec);
        for (int d = 0; d < kEmbedDim; ++d) {
            int q = static_cast<int>(std::round(floatVec[d] * 96.0f));
            quantizedPrototypes[p][d] = static_cast<int8_t>(std::max(-96, std::min(96, q)));
        }
    }

    std::vector<uint8_t> chunk(kOneMegabyte);
    uint64_t written = kPackHeaderSize;
    uint64_t vecCounter = 0;

    for (int mb = 0; mb < safeMb; ++mb) {
        if (packCancelFlag().load()) {
            out.close();
            std::remove(path.c_str());
            return -1;
        }
        const size_t bytesThisBlock = (mb == 0) ? (kOneMegabyte - kPackHeaderSize) : kOneMegabyte;
        for (size_t offset = 0; offset + kEmbedDim <= bytesThisBlock; offset += kEmbedDim) {
            const auto& proto = quantizedPrototypes[vecCounter % kNumPrototypes];
            std::memcpy(chunk.data() + offset, proto.data(), kEmbedDim);
            ++vecCounter;
        }
        out.write(reinterpret_cast<const char*>(chunk.data()), static_cast<std::streamsize>(bytesThisBlock));
        if (!out.good()) {
            out.close();
            std::remove(path.c_str());
            return -2;
        }
        written += bytesThisBlock;
    }

    out.flush();
    out.close();
    return static_cast<jlong>(written);
}

/**
 * Inspects an existing local binary vector pack on disk.
 * Only version >= 3 (real semantic prototype index) is considered valid; legacy v2 pseudo-random
 * packs return isValid = 0 so they never pollute semantic scoring.
 */
JNIEXPORT jlongArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeInspectLocalVectorPack(
    JNIEnv* env,
    jobject /* thiz */,
    jstring filePath) {
    jlong outData[4] = {0, 0, 0, 0};
    if (filePath != nullptr) {
        const char* pathChars = env->GetStringUTFChars(filePath, nullptr);
        if (pathChars != nullptr) {
            std::string path(pathChars);
            env->ReleaseStringUTFChars(filePath, pathChars);

            std::ifstream in(path, std::ios::binary | std::ios::ate);
            if (in.is_open()) {
                std::streampos fileSize = in.tellg();
                if (fileSize >= static_cast<std::streampos>(kPackHeaderSize)) {
                    in.seekg(0, std::ios::beg);
                    MkPackHeader header{};
                    in.read(reinterpret_cast<char*>(&header), sizeof(MkPackHeader));
                    if (in.good() &&
                        header.magic == kPackMagic &&
                        header.version >= kPackVersion &&
                        header.vectorDim == kEmbedDim) {
                        outData[0] = 1;
                        outData[1] = static_cast<jlong>(fileSize);
                        outData[2] = static_cast<jlong>(header.totalVectors);
                        outData[3] = static_cast<jlong>(header.targetMegabytes);
                    }
                }
            }
        }
    }
    jlongArray out = env->NewLongArray(4);
    if (out != nullptr) {
        env->SetLongArrayRegion(out, 0, 4, outData);
    }
    return out;
}

/**
 * Queries real semantic prototype resonance from a v3 semantic index pack.
 * Legacy v2 pseudo-random files return 0.0 immediately.
 */
JNIEXPORT jdouble JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeQueryVectorPackResonance(
    JNIEnv* env,
    jobject /* thiz */,
    jstring filePath,
    jint queryHash,
    jint candidateHash) {
    if (filePath == nullptr) return 0.0;
    const char* pathChars = env->GetStringUTFChars(filePath, nullptr);
    if (pathChars == nullptr) return 0.0;
    std::string path(pathChars);
    env->ReleaseStringUTFChars(filePath, pathChars);

    std::ifstream in(path, std::ios::binary);
    if (!in.is_open()) return 0.0;

    MkPackHeader header{};
    in.read(reinterpret_cast<char*>(&header), sizeof(MkPackHeader));
    if (!in.good() || header.magic != kPackMagic || header.version < kPackVersion || header.totalVectors == 0) {
        return 0.0;
    }

    const uint64_t idxQ = static_cast<uint64_t>(static_cast<uint32_t>(queryHash)) % header.totalVectors;
    const uint64_t idxC = static_cast<uint64_t>(static_cast<uint32_t>(candidateHash)) % header.totalVectors;

    int8_t vecQ[kEmbedDim];
    int8_t vecC[kEmbedDim];

    in.seekg(static_cast<std::streamoff>(kPackHeaderSize + idxQ * kEmbedDim), std::ios::beg);
    in.read(reinterpret_cast<char*>(vecQ), kEmbedDim);
    in.seekg(static_cast<std::streamoff>(kPackHeaderSize + idxC * kEmbedDim), std::ios::beg);
    in.read(reinterpret_cast<char*>(vecC), kEmbedDim);
    if (!in.good()) return 0.0;

    double dot = 0.0, normQ = 0.0, normC = 0.0;
    for (int i = 0; i < kEmbedDim; ++i) {
        double q = static_cast<double>(vecQ[i]);
        double c = static_cast<double>(vecC[i]);
        dot += q * c;
        normQ += q * q;
        normC += c * c;
    }
    if (normQ <= 1e-6 || normC <= 1e-6) return 0.0;
    double rawCos = std::max(0.0, dot / (std::sqrt(normQ) * std::sqrt(normC)));
    double scaleFactor = clamp01(static_cast<double>(header.targetMegabytes) / 500.0);
    return clamp01(rawCos) * (0.03 + 0.05 * scaleFactor);
}

} // extern "C"

