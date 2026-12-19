// Palette stops, deep locations and colouring adapted from the MIT-licensed
// Mandelbrot for Windows. See LICENSE.
#include "engine.hpp"
#include "perturbation.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <complex>

namespace mb {
namespace {

using Point = Plan::Point;
using perturb::mandelbrot;
using perturb::julia;
using perturb::burningShip;
using perturb::tricorn;

struct Centre {
    Point c;
    int landing;
};

// At these six Misiurewicz points, the critical orbit lands exactly on
// a repelling fixed point after 'landing' steps. Keeping a pixel's offset
// separate from c preserves detail even when span is much smaller than an ulp.
constexpr Centre centres[] = {
    {{ 0.4245127190500397,    0.20753022816674532},  7},
    {{ 0.3842204298836765,    0.09842538008758565}, 10},
    {{ 0.36636298342276435,   0.5915337732614453 },  5},
    {{-0.3915179598266063,    0.6778883727235296 }, 10},
    {{ 0.0016429555471498961, 0.8224665300190914 },  7},
    {{ 0.45494632120659206,   0.3275915048610586 },  9},
};

constexpr int deep = 4, arbitrary = 5;
constexpr std::uint8_t stops[][18] = {
    { 8, 18, 42,   24, 72,112,   43,198,179,  216,244,213,  137,104,196,   33, 28, 82},  // Aurora
    {25,  9, 30,  103, 24, 68,  223, 72, 55,  255,181, 80,  255,240,192,  101, 37, 66},  // Ember
    { 3, 16, 40,   10, 59,112,   21,132,182,  116,221,229,  225,249,251,   66,111,171},  // Ocean
    { 5, 22, 19,   13, 69, 46,   48,136, 69,  166,208,101,  238,241,189,   54,100, 73},  // Forest
    {17,  8, 40,   58, 24,105,  126, 56,180,  204,139,236,  246,227,255,   87, 58,151},  // Violet
    {25, 13, 62,   94, 31,117,  209, 57,105,  255,131, 85,  255,223,157,  142, 64,117},  // Sunset
    { 8, 20, 34,   34, 73, 99,   99,155,177,  183,225,233,  244,253,255,   89,117,154},  // Ice
    {35,  8, 26,  108, 31, 65,  199, 83,120,  245,163,179,  255,235,226,  137, 76,104},  // Rose
    {25, 15, 12,   83, 43, 27,  165, 90, 45,  221,158,100,  255,232,182,  101, 65, 46},  // Copper
    {12,  5, 37,   76, 16,150,  241, 37,181,   75,230,246,  206,255,122,   24,102,129},  // Neon
    {31, 24, 35,   94, 63, 65,  173,121, 88,  223,184,130,  250,239,207,  119,104,113},  // Sandstone
    { 9,  9,  9,   45, 45, 45,  109,109,109,  192,192,192,  249,249,249,   93, 93, 93},  // Monochrome
    { 0,  0, 71,   28,116,197,  180,239,255,  255,240,183,  186,100, 37,   43,  0, 15},  // Cobalt & gold
};

constexpr int colourCount = 4096;
constexpr int white = 16383;
struct Colour {
    int red, green, blue;
};

// Always accumulate subpixel samples in linear light. Build each cyclic
// gradient once, so even the four-sample path needs no per-pixel powers.
struct Colours {
    Colour gradients[std::size(stops)][colourCount];
    std::uint16_t srgb[white + 1];

    Colours() {
        for (int i = 0; i <= white; ++i) {
            const double x = double(i) / white;
            const double y = x <= 0.0031308 ? 12.92 * x : 1.055 * std::pow(x, 1 / 2.4) - 0.055;
            srgb[i] = std::lround(y * 255 * 256);
        }
        for (unsigned p = 0; p < std::size(stops); ++p) {
            for (int index = 0; index < colourCount; ++index) {
                const double position = 6.0 * index / colourCount;
                const int i = int(position);
                const double t = position - i;
                const auto channel = [&](int k) {
                    const double a = stops[p][3 * ((i + 5) % 6) + k];
                    const double b = stops[p][3 * i + k];
                    const double c = stops[p][3 * ((i + 1) % 6) + k];
                    const double d = stops[p][3 * ((i + 2) % 6) + k];
                    // Cyclic Catmull-Rom spline in the palette's native sRGB.
                    const double value = b + 0.5 * t * (c - a + t * (2*a - 5*b + 4*c - d
                                              + t * (3*(b-c) + d - a)));
                    const double x = std::clamp(value / 255, 0.0, 1.0);
                    const double y = x <= 0.04045 ? x / 12.92 : std::pow((x + 0.055) / 1.055, 2.4);
                    return int(std::lround(y * white));
                };
                gradients[p][index] = {channel(0), channel(1), channel(2)};
            }
        }
    }

    std::uint32_t argb(Colour sum, int samples, int x, int y) const {
        // Stationary interleaved gradient noise, in fixed point. Small
        // changes to the camera never move the dither lattice.
        const std::uint32_t hash = 288472379u * x + 25076013u * y;
        const int noise = ((hash >> 8) * 13563u) >> 24;
        const auto encode = [&](int v) {
            return (srgb[(v + samples / 2) / samples] + noise) >> 8;
        };
        return 0xff000000u | (encode(sum.red) << 16) | (encode(sum.green) << 8) | encode(sum.blue);
    }
};

struct Reference {
    Point c;
    Point fixed;
    int start;
    double radius;
    std::array<Point, 5> terms;

    // After the reference has landed, each pixel advances by
    // dz' = (2 fixed + dz) dz + dc. Work in units of the maximum
    // displacement in this frame, so |u| = |dc / radius| <= 1.
    Point orbit(Point dc, int& step, int limit) const {
        const Point u{dc.x / radius, dc.y / radius};
        Point dz = terms.back();
        for (int k = int(terms.size()) - 2; k >= 0; --k) dz = dz * u + terms[k];
        dz = dz * u;
        const Point twice = fixed + fixed;
        step = start;
        while (step < limit && dz.norm() < 0.01) {
            dz = (twice + dz) * dz + dc;
            ++step;
        }
        return fixed + dz;
    }
};

// Expand dz = a1*u + a2*u² + ... for the shared, tiny part of the orbit.
// Keeping five terms lets us skip hundreds of steps on every pixel. Stop
// early enough to keep the omitted terms below the precision of a double.
Reference makeReference(Centre centre, double radius, int limit) {
    const Point c = centre.c;
    const auto root = std::sqrt(std::complex<double>(0.25 - c.x, -c.y));
    Reference ref{c, {0.5 - root.real(), -root.imag()}, 0, radius, {}};
    Point z{};
    while (ref.start < limit &&
           (ref.start < centre.landing || ref.terms[0].norm() < 1e-8)) {
        // Descending order keeps all lower-degree inputs intact.
        for (int k = int(ref.terms.size()) - 1; k >= 0; --k) {
            Point next = (z + z) * ref.terms[k];
            for (int j = 0; j < k; ++j) next = next + ref.terms[j] * ref.terms[k - j - 1];
            if (k == 0) next.x += radius;
            ref.terms[k] = next;
        }
        ++ref.start;
        z = ref.start < centre.landing ? z * z + c : ref.fixed;
    }
    return ref;
}

bool interior(Point c) {
    const double x = c.x - 0.25;
    const double yy = c.y * c.y;
    const double radius = x * x + yy;
    return radius * (radius + x) <= 0.25 * yy || (c.x + 1) * (c.x + 1) + yy <= 0.0625;
}

struct Frame {
    const Request& r;
    const Colours& colours;
    const Colour* gradient;
    double rate;
    Point origin;
    Reference reference;
    const Plan* plan;

    Colour shade(int step, double magnitude) const {
        if (!std::isfinite(magnitude)) magnitude = std::numeric_limits<double>::max();
        const double smooth = double(step) + 2 - std::log2(std::log(magnitude));
        const auto index = std::int64_t((smooth * rate + r.phase) * colourCount + 0.5);
        return gradient[index & (colourCount - 1)];
    }

    template<int formula>
    Colour sample(Point pixel) const {
        if constexpr (formula == arbitrary) {
            auto result = perturb::evaluate(r, *plan, pixel);
            return result.step ? shade(result.step, result.magnitude) : Colour{};
        }
        Point z{};
        Point c = pixel;
        int step = 0;
        if constexpr (formula == mandelbrot) {
            if (interior(c)) return {};
        } else if constexpr (formula == deep) {
            z = reference.orbit(pixel, step, r.iterations);
            c = reference.c + pixel;
        } else if constexpr (formula == julia) {
            z = pixel;
            c = {r.juliaX, r.juliaY};
        } else if constexpr (formula == burningShip) {
            c.y = -c.y;  // Show the ship upright.
        }

        Point checkpoint = z;
        int untilCheckpoint = 32;
        while (step < r.iterations) {
            ++step;
            double y = 2 * z.x * z.y;
            if constexpr (formula == tricorn) y = -y;
            if constexpr (formula == burningShip) y = std::abs(y);
            z = {z.x * z.x - z.y * z.y + c.x, y + c.y};
            const double magnitude = z.norm();
            if (magnitude > 65536) return shade(step, magnitude);
            // Exact repeats are safe to classify as interior. Double the
            // comparison interval to catch long attracting cycles cheaply.
            if (z.x == checkpoint.x && z.y == checkpoint.y) return {};
            if (--untilCheckpoint == 0) {
                checkpoint = z;
                untilCheckpoint = step;
            }
        }
        return {};
    }

    template<int formula>
    void rows(std::uint32_t* pixels, int begin, int end) const {
        constexpr Point offsets[] = {
            {0, 0}, {-0.25, -0.25}, {0.25, 0.25},
            {-0.375, -0.125}, {0.125, -0.375}, {0.375, 0.125}, {-0.125, 0.375}
        };
        const double scale = r.span / r.width;
        for (int y = begin; y < end; ++y) {
            for (int x = 0; x < r.width; ++x) {
                Colour sum{};
                for (int i = 0; i < r.samples; ++i) {
                    const Point offset = offsets[r.samples - 1 + i];
                    const Point pixel{origin.x + scale * (x + 0.5 - 0.5 * r.width + offset.x),
                                      origin.y + scale * (0.5 * r.height - y - 0.5 + offset.y)};
                    const auto colour = sample<formula>(pixel);
                    sum.red += colour.red;
                    sum.green += colour.green;
                    sum.blue += colour.blue;
                }
                pixels[y * r.width + x] = colours.argb(sum, r.samples, x, y);
            }
        }
    }
};

} // namespace

std::uint32_t paletteStop(int palette, int stop) {
    const auto* rgb = stops[palette] + 3 * stop;
    return 0xff000000u | (rgb[0] << 16) | (rgb[1] << 8) | rgb[2];
}

Plan prepare(const Request& r) {
    Plan plan;
    if (!r.orbit || r.orbitSize < 2) return plan;
    plan.radius = r.span * (1 + double(r.height) / r.width) / 2;
    if (r.formula != julia && perturb::reference(r, 1).norm() > 16) return plan;
    if (perturb::bounded(r, plan.radius)) {
        for (auto& prefix : plan.prefix) prefix.step = r.iterations;
        return plan;
    }
    if (r.formula == mandelbrot || r.formula == julia) {
        plan.prefix[0] = perturb::analytic(r, plan.radius);
    } else {
        for (int i = 0; i < (r.formula == burningShip ? 4 : 1); ++i)
            plan.prefix[i] = perturb::linear(r, plan.radius, i);
    }
    return plan;
}

void render(const Request& r, std::uint32_t* pixels, int startRow, int endRow, const Plan* plan) {
    static const Colours colours;
    Frame frame{r, colours, colours.gradients[r.palette],
                r.palette == 12 ? 1 / 41.2 : 0.028, {r.x, r.y}, {}, plan};
    if (r.orbit && r.orbitSize > 0) {
        Plan local;
        if (!plan) {
            local = prepare(r);
            frame.plan = &local;
        }
        frame.origin = {};
        return frame.rows<arbitrary>(pixels, startRow, endRow);
    }
    switch (r.formula) {
        case julia: return frame.rows<julia>(pixels, startRow, endRow);
        case burningShip: return frame.rows<burningShip>(pixels, startRow, endRow);
        case tricorn: return frame.rows<tricorn>(pixels, startRow, endRow);
    }
    if (r.place >= 2 && r.place <= 7) {
        const Centre centre = centres[r.place - 2];
        const double radius = std::abs(r.x) + std::abs(r.y) + r.span * (1.0 + double(r.height) / r.width) / 2;
        // At wide scales use the ordinary orbit. This also bounds the
        // displacement throughout the initial 5–10 steps before landing.
        if (radius <= 1e-7) {
            frame.reference = makeReference(centre, radius, r.iterations);
            return frame.rows<deep>(pixels, startRow, endRow);
        }
        frame.origin = centre.c + frame.origin;
    }
    frame.rows<mandelbrot>(pixels, startRow, endRow);
}

} // namespace mb
