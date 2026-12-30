cmake_minimum_required(VERSION 3.22)
project(neutts_demo CXX)

# The AAR ships libneutts.so as a prefab package; linking it records the dependency
# so loading this library also loads the engine. log is for __android_log_print.
find_package(neutts REQUIRED CONFIG)

add_library(neuttsjni SHARED neuttsjni.cpp)
target_link_libraries(neuttsjni PRIVATE neutts::neutts log)