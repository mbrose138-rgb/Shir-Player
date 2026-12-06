cmake_minimum_required(VERSION 3.22.1)
project(lumastretch CXX)

# Music-quality time-stretch / pitch-shift (Signalsmith Stretch + Signalsmith Linear, both MIT licence)
add_library(lumastretch SHARED lumastretch.cpp)
target_include_directories(lumastretch PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})
set_target_properties(lumastretch PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
# Always optimised, also in debug builds: unoptimised DSP would stutter on a phone
target_compile_options(lumastretch PRIVATE -O2 -DNDEBUG -fvisibility=hidden)
target_link_options(lumastretch PRIVATE -Wl,--gc-sections)
