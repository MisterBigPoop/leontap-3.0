cmake_minimum_required(VERSION 3.22.1)
project("leontap")

add_library(leontap SHARED
    # твои исходники libleontap.so
)

add_executable(leontap_inject
    injector.cpp
)

target_link_libraries(leontap_inject
    log
    dl
)
