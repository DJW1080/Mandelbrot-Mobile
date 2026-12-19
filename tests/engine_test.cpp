// Portable tests. No Android SDK, Java VM or graphics driver required.
#include "engine.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <set>
#include <vector>

namespace {
using Pixel = std::uint32_t;
constexpr Pixel black = 0xff000000u;
constexpr mb::Request base{1,1,0,0,12,4096,1, 0,0,3.6,0, -.8,.156};

void check(bool pass, const char* what) {
    if (!pass) {
        std::fprintf(stderr, "FAILED: %s\n", what);
        std::exit(1);
    }
}

Pixel single(const mb::Request& r) {
    Pixel colour = 0;
    mb::render(r, &colour, 0, 1);
    return colour;
}

int channel(Pixel p, int shift) { return int((p >> shift) & 255); }

void close(Pixel a, Pixel b) {
    for (int shift : {0, 8, 16, 24}) {
        if (std::abs(channel(a, shift) - channel(b, shift)) > 2) {
            std::fprintf(stderr, "FAILED: got %08x, expected %08x\n", a, b);
            std::exit(1);
        }
    }
}

void escapesAt(mb::Request r, int step) {
    r.iterations = step - 1;
    check(single(r) == black, "escaped too early");
    r.iterations = step;
    check(single(r) != black, "escaped too late");
}

void formulas() {
    auto r = base;
    for (double x : {0., -1., -2.}) {
        r.x = x;
        check(single(r) == black, "known Mandelbrot interior or boundary");
    }

    // Escape steps at (.4 + .5i), radius 256. The upright Burning Ship
    // reflects y. Julia uses the constant (-.8 + .156i).
    r.x = .4;
    r.y = .5;
    const int steps[] = {10, 7, 15, 23};
    for (int f = 0; f < 4; ++f) {
        r.formula = f;
        escapesAt(r, steps[f]);
        if (f != 0) {
            r.place = 7;
            escapesAt(r, steps[f]);  // deep offsets are Mandelbrot only
            r.place = 0;
        }
    }
    r.formula = 1;
    r.juliaX = r.juliaY = 0;
    check(single(r) == black, "Julia c=0 is the closed unit disc");
}

void deepZooms() {
    // Independent 180-digit decimal reference. Refine the six centres by
    // Newton's method on z[landing] + z[landing - 1] = 0. Then iterate the
    // ordinary Mandelbrot recurrence at c + (.20 - .31i) * span, with no
    // perturbation. The RGB tolerances allow for gradient lookup and dither.
    struct Example { int place; double span; int escape; Pixel rgb; };
    constexpr Example references[] = {
        {2, 4e-13, 291, 0x000650}, {2, 4e-15, 346, 0xc4f7fc},
        {3, 1.2e-27, 797, 0xa1e3fe}, {3, 1.2e-29, 892, 0xe19f59},
        {4, 4e-14, 187, 0xfdf7c3}, {4, 4e-16, 198, 0x64210c},
        {5, 4e-30, 791, 0x1161b5}, {5, 4e-32, 827, 0x000954},
        {6, 2e-20, 247, 0x05002d}, {6, 2e-22, 278, 0x994615},
        {7, 6e-100, 1543, 0xdbfef2}, {7, 6e-102, 1574, 0x1366b9},
    };
    for (const Example& point : references) {
        auto r = base;
        r.place = point.place;
        r.span = point.span;
        check(single(r) == black, "exact fixed orbit should never escape");
        r.x = .20 * r.span;
        r.y = -.31 * r.span;
        escapesAt(r, point.escape);
        close(single(r), black | point.rgb);
    }

    // Walk two pixels right and three down from the centre of a 10^100× view.
    auto r = base;
    r.place = 7;
    r.span = 6e-100;
    r.width = r.height = 11;
    std::array<Pixel, 121> pixels;
    mb::render(r, pixels.data(), 0, 11);
    r.width = r.height = 1;
    r.x = 2 * r.span / 11;
    r.y = -3 * r.span / 11;
    close(single(r), pixels[8 * 11 + 7]);
    check(single(r) != black, "deep pan is distinguishable from centre");
}

// A high/low double pair suffices to supply an independent absolute orbit
// for Seahorse Valley. The deeper cases have exact small integer orbits.
struct Pair {
    double hi, lo = 0;
    Pair operator+(Pair b) const {
        const double sum = hi + b.hi;
        const double term = sum - hi;
        const double error = (hi - (sum - term)) + (b.hi - term) + lo + b.lo;
        return {sum + error, error - ((sum + error) - sum)};
    }
    Pair operator*(Pair b) const {
        double product = hi * b.hi;
        double error = std::fma(hi, b.hi, -product) + hi * b.lo + lo * b.hi;
        return {product + error, error - ((product + error) - product)};
    }
    Pair operator-() const { return {-hi, -lo}; }
};

std::vector<double> absoluteOrbit(const mb::Request& r) {
    const bool julia = r.formula == 1;
    const Pair cx{julia ? r.juliaX : r.x};
    const Pair cy{julia ? r.juliaY : r.formula == 2 ? -r.y : r.y};
    Pair x{julia ? r.x : 0}, y{julia ? r.y : 0};
    std::vector<double> orbit;
    for (int step = 0; step <= r.iterations; ++step) {
        orbit.push_back(x.hi);
        orbit.push_back(y.hi);
        if (x.hi * x.hi + y.hi * y.hi > 65536) break;
        Pair xy = x * y;
        if ((r.formula == 2 && xy.hi < 0) || r.formula == 3) xy = -xy;
        x = x*x + -(y*y) + cx;
        y = xy + xy + cy;
    }
    return orbit;
}

struct Expected {
    int x, y, step;
    Pixel rgb;
};

void checkOffset(mb::Request r, Expected expected) {
    const int i = (2 - expected.y) * 5 + 2 + expected.x;
    std::array<Pixel, 25> image{};
    r.iterations = expected.step - 1;
    mb::render(r, image.data(), 0, 5);
    check(image[i] == black, "arbitrary orbit escaped too early");
    r.iterations++;
    const auto plan = mb::prepare(r);
    mb::render(r, image.data(), 2, 5, &plan);
    mb::render(r, image.data(), 0, 2, &plan);
    check(image[i] != black, "arbitrary orbit escaped too late");
    close(image[i], black | expected.rgb);
}

void arbitraryZoom() {
    // Direct Decimal iterations at 512–1,150 decimal digits. Pixel (x,y)
    // denotes centre + (x + i*y) * 2^exponent / 5. All displacements here
    // would become zero even as subnormals. Julia uses c = -2, including
    // the critical z0 = 0, where the first displacement is quadratic.
    struct View {
        int formula;
        double x, y;
        int exponent;
        Expected first, second;
    };
    constexpr View cases[] = {
        {0, -2, 0, -1400, {-2,1,705,0x002273}, {1,2,706,0x023285}},
        {0,  0, 1, -1400, {-2,1,1126,0x83cff8}, {1,2,1125,0x78c7f5}},
        {1,  2, 0, -1400, {-2,1,706,0x013083}, {1,2,704,0x00105e}},
        {1,  0, 0, -1400, {-2,1,1406,0x023488}, {0,-2,1405,0x002273}},
        {2, -2, 0, -1400, {-2,1,705,0x002273}, {0,-2,705,0x002274}},
        {3, -2, 0, -1400, {-2,1,705,0x002071}, {1,2,705,0x002779}},
        {0, -2, 0, -3500, {-2,1,1755,0xf8d290}, {1,2,1756,0xf1bf7b}},
    };
    for (auto view : cases) {
        // Even if place is a deep tour ID, the supplied absolute orbit wins.
        mb::Request r{5,5,7,view.formula,12,2048,1, view.x,view.y,1,0, -2,0};
        auto orbit = absoluteOrbit(r);
        r.orbit = orbit.data();
        r.orbitSize = int(orbit.size() / 2);
        r.exponent = view.exponent;
        check(mb::prepare(r).prefix[0].step > 600, "shared early orbit was skipped");
        checkOffset(r, view.first);
        checkOffset(r, view.second);
    }
}

void seahorseBoundary() {
    mb::Request r{5,5,9,0,12,4096,1, -.743643887037151,.13182590420533,1,0, 0,0};
    auto orbit = absoluteOrbit(r);
    r.orbit = orbit.data();
    r.orbitSize = int(orbit.size() / 2);
    r.exponent = -48;
    check(r.orbitSize == 3089, "independent Seahorse reference escaped on step 3088");
    // Direct 100-digit Decimal computation using the exact binary camera
    // coordinates. Several pixels survive longer than the centre, requiring
    // a rebase after the original reference ends.
    constexpr Expected samples[] = {
        {0,0,3088,0x0f001d}, {-2,1,3348,0x48a1e2}, {1,-1,3494,0x6b250d},
        {0,-2,3040,0x7c300f}, {2,-1,3043,0x36060d}, {2,0,3094,0x001f70}
    };
    for (auto sample : samples) checkOffset(r, sample);
}

void tinyJuliaCentre() {
    // Julia c = -2, z0 = i * 2^-1400. For n >= 2 the real orbit is
    // 2 cosh(2^n asinh(2^-1401)). The difference between asinh(t) and t
    // here is far below one ulp even at the last step. Use this closed
    // form for the reference and 1,070-digit Decimal for the pixel oracle.
    std::vector<double> orbit{0,0, -2,0};
    for (int n = 2; n <= 1404; ++n) {
        orbit.push_back(2 * std::cosh(std::ldexp(1., n - 1401)));
        orbit.push_back(0);
    }
    mb::Request r{5,5,0,1,12,1500,1, 0,1,1,0, -2,0, orbit.data(),1405,-1400,-1400};
    checkOffset(r, {1,2,1403,0x000752});
    checkOffset(r, {-2,1,1404,0x000a55});
    checkOffset(r, {0,-2,1405,0x001867});
}

void boundedAndShortOrbits() {
    mb::Request r{1,1,0,0,12,10000,1, 0,0,1,0, 0,0};
    for (int formula = 0; formula < 4; ++formula) {
        r.formula = formula;
        auto orbit = absoluteOrbit(r);
        r.orbit = orbit.data();
        r.orbitSize = int(orbit.size() / 2);
        r.exponent = -35;
        check(mb::prepare(r).prefix[0].step == r.iterations, "bounded image accelerated");
        check(single(r) == black, "bounded reference interior");
    }
    // Escaping on the first step leaves no z2 to read.
    r.formula = 0;
    r.x = 300;
    auto orbit = absoluteOrbit(r);
    r.orbit = orbit.data();
    r.orbitSize = int(orbit.size() / 2);
    check(single(r) != black, "short exterior orbit");
}

void palettes() {
    auto r = base;
    r.x = .4;
    r.y = .5;
    std::set<Pixel> colours;
    for (int p = 0; p < 13; ++p) {
        r.palette = p;
        r.phase = 0;
        const Pixel start = single(r);
        check(start > black, "nonblack opaque palette colour");
        colours.insert(start);
        r.phase = .5;
        check(start != single(r), "palette phase moves");
        r.phase = 1;
        check(start == single(r), "palette wraps at phase one");
    }
    check(colours.size() == 13, "all palettes are distinct");
}

void antialiasing() {
    auto r = base;
    r.x = -.75;
    r.y = .15;  // At both sample counts the pixel straddles the black interior.
    r.span = .1;
    constexpr double offsets[][2] = {
        {-.25,-.25}, {.25,.25}, {-.375,-.125}, {.125,-.375}, {.375,.125}, {-.125,.375}
    };
    for (int n : {2,4}) {
        double average[3]{};
        for (int i = 0; i < n; ++i) {
            auto s = r;
            const auto& offset = offsets[n - 2 + i];
            s.x += offset[0] * s.span;
            s.y += offset[1] * s.span;
            Pixel sample = single(s);
            for (int k = 0; k < 3; ++k) {
                double x = channel(sample, 8*k) / 255.;
                average[k] += (x <= .04045 ? x / 12.92 : std::pow((x + .055) / 1.055, 2.4)) / n;
            }
        }
        Pixel expected = black;
        for (int k = 0; k < 3; ++k) {
            double x = average[k];
            double encoded = x <= .0031308 ? x * 12.92 : 1.055 * std::pow(x, 1 / 2.4) - .055;
            expected |= Pixel(std::lround(255 * encoded)) << (8*k);
        }
        auto sampled = r;
        sampled.samples = n;
        close(single(sampled), expected);
    }
}

void rowRanges() {
    auto r = base;
    r.width = 43;
    r.height = 21;
    r.place = 2;
    r.span = 4e-13;
    r.samples = 4;
    std::vector<Pixel> full(r.width * r.height), partial(full.size());
    mb::render(r, full.data(), 0, r.height);
    mb::render(r, partial.data(), 5, 15);
    for (int y = 0; y < r.height; ++y) {
        for (int x = 0; x < r.width; ++x) {
            const int i = y * r.width + x;
            check(partial[i] == (y >= 5 && y < 15 ? full[i] : 0), "partial row coverage");
        }
    }
    mb::render(r, partial.data(), 15, r.height);
    mb::render(r, partial.data(), 0, 5);
    check(partial == full, "out-of-order row assembly");
}
} // namespace

int main() {
    formulas();
    deepZooms();
    arbitraryZoom();
    tinyJuliaCentre();
    seahorseBoundary();
    boundedAndShortOrbits();
    palettes();
    antialiasing();
    rowRanges();
    std::puts("Passed formulas, preset and arbitrary zooms, rebasing, palettes, antialiasing and row ranges.");
}
