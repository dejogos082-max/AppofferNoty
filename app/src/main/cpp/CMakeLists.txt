cmake_minimum_required(VERSION 3.22.1)
project("lume_metrics")

add_library(
    lume_metrics
    SHARED
    metrics_engine.cpp
    mk_intelligence_engine.cpp
)

target_compile_features(lume_metrics PRIVATE cxx_std_17)

find_library(
    log-lib
    log
)

target_link_libraries(
    lume_metrics
    ${log-lib}
)
