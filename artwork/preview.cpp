// Generate the Android system's screen saver thumbnail with the app renderer.
// c++ -std=c++17 -O3 artwork/preview.cpp app/src/main/cpp/engine.cpp -o /tmp/preview
// /tmp/preview | node artwork/png.js > app/src/main/res/drawable-nodpi/dream_preview.png
#include "../app/src/main/cpp/engine.hpp"
#include <cstdio>
#include <vector>

int main() {
    constexpr int size = 320;
    const mb::Request star{size, size, 2, 0, 12, 4096, 4, 0, 0, 2.4e-13, 0, 0, 0};
    std::vector<std::uint32_t> pixels(size * size);
    mb::render(star, pixels.data(), 0, size);
    std::printf("%d %d\n", size, size);
    for (auto p : pixels) {
        std::putchar((p >> 16) & 255);
        std::putchar((p >> 8) & 255);
        std::putchar(p & 255);
    }
}
