// c++ -std=c++17 -O2 artwork/render.cpp -o /tmp/aurora
// /tmp/aurora | node artwork/png.js > app/src/main/res/drawable-nodpi/northern_lights.png
#include "aurora.hpp"
#include <cstdio>

int main() {
    const mb::Aurora sky;
    std::printf("%d %d\n", sky.width, sky.height);
    for (auto pixel : sky.pixels) {
        std::putchar((pixel >> 16) & 255);
        std::putchar((pixel >> 8) & 255);
        std::putchar(pixel & 255);
    }
}
