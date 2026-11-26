#include <jni.h>
#include <algorithm>
#include <cmath>
#include <vector>

extern "C" {

/**
 * Computes aggregate affiliate KPIs in C++17:
 * Output double[5]:
 * [0] conversionRatePercent (0..100)
 * [1] epc (Earnings Per Click in BRL)
 * [2] totalEstimatedCommission (BRL)
 * [3] averageOrderValue (BRL)
 * [4] efficiencyScore (0..100 composite index)
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeComputeMetrics(
    JNIEnv* env,
    jobject /* thiz */,
    jintArray eventTypes,
    jdoubleArray prices,
    jdoubleArray commissions) {
    jsize len = env->GetArrayLength(eventTypes);
    jdouble result[5] = {0.0, 0.0, 0.0, 0.0, 0.0};

    if (len > 0) {
        jint* typesPtr = env->GetIntArrayElements(eventTypes, nullptr);
        jdouble* pricesPtr = env->GetDoubleArrayElements(prices, nullptr);
        jdouble* commPtr = env->GetDoubleArrayElements(commissions, nullptr);

        long clicks = 0;
        long conversions = 0;
        double totalCommission = 0.0;
        double conversionVolume = 0.0;

        for (jsize i = 0; i < len; ++i) {
            if (typesPtr[i] == 1) {
                ++conversions;
                totalCommission += std::max(0.0, commPtr[i]);
                conversionVolume += std::max(0.0, pricesPtr[i]);
            } else {
                ++clicks;
            }
        }

        double totalInteractions = static_cast<double>(clicks + conversions);
        double conversionRate = clicks > 0
            ? (static_cast<double>(conversions) / static_cast<double>(clicks)) * 100.0
            : (conversions > 0 ? 100.0 : 0.0);
        double epc = clicks > 0 ? (totalCommission / static_cast<double>(clicks)) : totalCommission;
        double aov = conversions > 0 ? (conversionVolume / static_cast<double>(conversions)) : 0.0;
        double volumeFactor = std::min(1.0, std::log1p(totalInteractions) / std::log1p(100.0));
        double efficiencyScore = std::min(100.0, (std::min(conversionRate, 35.0) / 35.0) * 65.0 + volumeFactor * 35.0);

        result[0] = conversionRate;
        result[1] = epc;
        result[2] = totalCommission;
        result[3] = aov;
        result[4] = efficiencyScore;

        env->ReleaseIntArrayElements(eventTypes, typesPtr, JNI_ABORT);
        env->ReleaseDoubleArrayElements(prices, pricesPtr, JNI_ABORT);
        env->ReleaseDoubleArrayElements(commissions, commPtr, JNI_ABORT);
    }

    jdoubleArray out = env->NewDoubleArray(5);
    if (out != nullptr) {
        env->SetDoubleArrayRegion(out, 0, 5, result);
    }
    return out;
}

/**
 * Computes a fast sliding-window moving average over daily telemetry series.
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeComputeMovingAverage(
    JNIEnv* env,
    jobject /* thiz */,
    jdoubleArray values,
    jint windowSize) {
    jsize len = env->GetArrayLength(values);
    jdoubleArray out = env->NewDoubleArray(len);
    if (out == nullptr || len == 0) {
        return out;
    }

    jdouble* valsPtr = env->GetDoubleArrayElements(values, nullptr);
    std::vector<jdouble> smoothed(len, 0.0);
    int w = std::max(1, static_cast<int>(windowSize));

    double runningSum = 0.0;
    for (jsize i = 0; i < len; ++i) {
        runningSum += valsPtr[i];
        if (i >= w) {
            runningSum -= valsPtr[i - w];
        }
        int count = std::min(static_cast<int>(i + 1), w);
        smoothed[i] = runningSum / static_cast<double>(count);
    }

    env->ReleaseDoubleArrayElements(values, valsPtr, JNI_ABORT);
    env->SetDoubleArrayRegion(out, 0, len, smoothed.data());
    return out;
}

/**
 * Computes an editorial deal hotness score (0..100) from discount, stock urgency, and velocity.
 */
JNIEXPORT jdouble JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeComputeDealScore(
    JNIEnv* env,
    jobject /* thiz */,
    jint discountPercent,
    jint stockCount,
    jlong clickCount,
    jboolean isFlashDeal) {
    double discountComponent = std::min(1.0, std::max(0, static_cast<int>(discountPercent)) / 70.0) * 50.0;
    double scarcityComponent = (stockCount > 0 && stockCount <= 25)
        ? (1.0 - (static_cast<double>(stockCount) / 26.0)) * 20.0
        : (stockCount == 0 ? 0.0 : 5.0);
    double velocityComponent = std::min(20.0, std::log1p(static_cast<double>(std::max<jlong>(0, clickCount))) * 4.5);
    double flashBonus = isFlashDeal ? 10.0 : 0.0;
    return std::min(100.0, discountComponent + scarcityComponent + velocityComponent + flashBonus);
}

/**
 * Computes real price history statistics in C++17:
 * Output double[5]:
 * [0] minPrice
 * [1] maxPrice
 * [2] avgPrice
 * [3] deltaVsAvgPercent
 * [4] isAllTimeLow (1.0 if currentPrice <= minPrice + 0.01 else 0.0)
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeComputePriceStats(
    JNIEnv* env,
    jobject /* thiz */,
    jdoubleArray prices,
    jdouble currentPrice) {
    jsize len = env->GetArrayLength(prices);
    jdouble result[5] = {currentPrice, currentPrice, currentPrice, 0.0, 1.0};

    if (len > 0) {
        jdouble* ptr = env->GetDoubleArrayElements(prices, nullptr);
        double minP = ptr[0];
        double maxP = ptr[0];
        double sum = 0.0;
        for (jsize i = 0; i < len; ++i) {
            double v = std::max(0.0, ptr[i]);
            if (v < minP) minP = v;
            if (v > maxP) maxP = v;
            sum += v;
        }
        double avg = sum / static_cast<double>(len);
        double delta = avg > 0.0 ? ((currentPrice - avg) / avg) * 100.0 : 0.0;
        double isLow = (currentPrice <= minP + 0.01) ? 1.0 : 0.0;

        result[0] = minP;
        result[1] = maxP;
        result[2] = avg;
        result[3] = delta;
        result[4] = isLow;

        env->ReleaseDoubleArrayElements(prices, ptr, JNI_ABORT);
    }

    jdoubleArray out = env->NewDoubleArray(5);
    if (out != nullptr) {
        env->SetDoubleArrayRegion(out, 0, 5, result);
    }
    return out;
}

/**
 * Computes a personalized recommendation rank score (0..100) combining
 * category affinity, discount, stock urgency, click velocity, and flash bonus.
 */
JNIEXPORT jdouble JNICALL
Java_com_example_nativeengine_MetricsNativeBridge_nativeComputePersonalizedScore(
    JNIEnv* env,
    jobject /* thiz */,
    jint discountPercent,
    jint stockCount,
    jlong clickCount,
    jboolean isFlashDeal,
    jdouble categoryAffinity) {
    double clampedAffinity = std::min(1.0, std::max(0.0, static_cast<double>(categoryAffinity)));
    double clampedDiscount = std::min(90.0, std::max(0.0, static_cast<double>(discountPercent)));
    double discountPart = (clampedDiscount / 90.0) * 35.0;
    double affinityPart = clampedAffinity * 38.0;
    double flashPart = isFlashDeal ? 12.0 : 0.0;
    double stockPart = (stockCount > 0 && stockCount <= 10) ? 8.0 : (stockCount > 10 ? 3.0 : 0.0);
    double clicks = std::min(200.0, std::max(0.0, static_cast<double>(clickCount)));
    double engagementPart = (clicks / 200.0) * 7.0;
    return std::min(100.0, std::max(0.0, discountPart + affinityPart + flashPart + stockPart + engagementPart));
}

} // extern "C"
