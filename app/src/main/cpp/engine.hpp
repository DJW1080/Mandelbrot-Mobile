#pragma once

#include <array>
#include <cstdint>

namespace mb {

struct Request {
    int width, height;
    int place;
    int formula;  // 0 Mandelbrot, 1 Julia, 2 Burning Ship, 3 Tricorn
    int palette;  // 0..12 in desktop order
    int iterations;
    int samples;  // 1, 2 or 4
    // Centre, horizontal width and colour cycle. Positive y is up.
    // In Mandelbrot places 2..7 ONLY, x,y are offsets from a deep reference.
    double x, y, span, phase;
    double juliaX, juliaY;
    // Optional high-precision orbit of the absolute centre, rounded to pairs
    // of doubles (z0 ... zN). Then place is ignored and width = span * 2^exponent.
    const double* orbit = nullptr;
    int orbitSize = 0;
    int exponent = 0;
    // Optional scaled Julia starting point when even z0 itself underflows.
    // The actual initial value is (x + i*y) * 2^juliaExponent.
    int juliaExponent = 0;
};

std::uint32_t paletteStop(int palette, int stop);

// Shared per-frame data for arbitrary zoom. A strip worker only reads this.
// No copies of the reference orbit or dynamic allocations are needed.
struct Plan {
    struct Point {
        double x, y;

        Point operator+(Point b) const { return {x + b.x, y + b.y}; }
        Point operator*(Point b) const { return {x * b.x - y * b.y, y * b.x + x * b.y}; }
        double norm() const { return x * x + y * y; }
    };
    struct Prefix {
        int step = 0;
        std::int64_t exponent = 0;
        std::array<Point, 5> terms{};
    };
    double radius = 1;
    std::array<Prefix, 4> prefix{};
};

Plan prepare(const Request& r);

// Caller supplies a validated request and the base of a width * height ARGB
// buffer. Concurrent calls may render disjoint ranges [startRow, endRow).
void render(const Request& r, std::uint32_t* pixels, int startRow, int endRow,
            const Plan* plan = nullptr);

} // namespace mb
