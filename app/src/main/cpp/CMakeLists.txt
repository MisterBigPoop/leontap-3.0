cmake_minimum_required(VERSION 3.22.1)
project("leontap")

add_library(leontap SHARED
    leontap.cpp
)

add_executable(leontap_inject
    injector.cpp
)

find_library(log-lib log)

target_link_libraries(leontap
    ${log-lib}
)

target_link_libraries(leontap_inject
    ${log-lib}
    dl
)
