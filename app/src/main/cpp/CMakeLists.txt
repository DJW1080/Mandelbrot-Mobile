cmake_minimum_required(VERSION 3.22.1)
project(mandelbrot LANGUAGES CXX)

add_library(mandelbrot SHARED bridge.cpp engine.cpp)
target_compile_features(mandelbrot PRIVATE cxx_std_17)
# Preview speed matters on debug builds too. Preserve the orbit's FP semantics.
target_compile_options(mandelbrot PRIVATE -O3 -ffp-contract=off -Wall -Wextra)
target_link_libraries(mandelbrot PRIVATE jnigraphics)
