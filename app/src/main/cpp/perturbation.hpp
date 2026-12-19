#pragma once

#include "engine.hpp"

#include <algorithm>
#include <cmath>
#include <limits>

namespace mb::perturb {

using Point = Plan::Point;
using Power = std::int64_t;
constexpr int mandelbrot = 0, julia = 1, burningShip = 2, tricorn = 3;

inline Point reference(const Request& r, int i) {
    return {r.orbit[2 * i], r.orbit[2 * i + 1]};
}

// A shared binary exponent keeps a complex displacement alive far below
// the range of IEEE doubles. Normalised components are smaller than two in
// magnitude. Aligning a smaller addend never scales *up* the larger one.
inline Point shift(Point p, Power bits) {
    if (bits < -1075) return {};
    if (!bits) return p;
    return {std::ldexp(p.x, int(bits)), std::ldexp(p.y, int(bits))};
}

// A disk around each reference point bounds the whole image. This avoids a
// full iteration budget per pixel near attractors, even across Ship folds
// (absolute value cannot increase a distance). Start with a conservative
// representable upper bound and fall through as soon as it grows too large.
inline bool bounded(const Request& r, double radius) {
    if (r.orbitSize <= r.iterations) return false;
    const double width = std::ldexp(radius, std::max(-400, r.exponent));
    const double dc = r.formula == julia ? 0 : width;
    double d = r.formula == julia ? width : 0;
    for (int j = 0; j < r.iterations; ++j) {
        const double z = std::sqrt(reference(r, j).norm());
        if (!(d < 1 && z < 3)) return false;
        d = ((2*z + d) * d + dc) * (1 + 1e-14) + 0x1p-500;
    }
    return d < 1 && reference(r, r.iterations).norm() < 9;
}

struct Scaled {
    Point m{};
    Power e = 0;

    static Scaled from(Point v, Power scale = 0) {
        double size = std::max(std::abs(v.x), std::abs(v.y));
        if (!size) return {};
        int power = std::ilogb(size);
        return {shift(v, -power), scale + power};
    }

    bool zero() const { return !m.x && !m.y; }
    Point at(Power scale) const { return zero() ? Point{} : shift(m, e - scale); }

    Scaled operator+(Scaled b) const {
        if (zero()) return b;
        if (b.zero()) return *this;
        Power scale = std::max(e, b.e);
        return from(at(scale) + b.at(scale), scale);
    }

    Scaled operator*(Scaled b) const {
        if (zero() || b.zero()) return {};
        // A superattracting Julia orbit can square a tiny displacement
        // indefinitely. Saturate only at the integer representation's edge.
        return from(m * b.m, std::max(e + b.e, std::numeric_limits<Power>::min() / 4));
    }
};

// If Z is the supplied reference, z = Z+d advances by
// d' = 2 Z d + d² + dc. The common part of the orbit is a polynomial in
// u = pixel / radius (|u| <= 1). Keep independent exponents for each term
// so a critical visit to Z=0 can promote even an extremely small d².
inline Plan::Prefix analytic(const Request& r, double radius) {
    const bool isJulia = r.formula == julia;
    const Scaled width = Scaled::from({radius, 0}, r.exponent);
    std::array<Scaled, 5> a{};
    a[0] = width;
    Plan::Prefix p;
    p.step = isJulia ? 0 : 1;
    Power largest = width.e;
    // No escape may be skipped. Even the biggest allowed displacement
    // leaves the shared prefix well inside the escape circle.
    const int end = std::min(r.iterations, r.orbitSize - 1);
    while (p.step < end && largest < -8 && reference(r, p.step + 1).norm() < 16) {
        Point z = reference(r, p.step);
        // A Julia view near zero can have both its centre and its width
        // below 2^-1074. The first step still needs the cross term 2*z0*d.
        const auto twice = p.step == 0 && r.juliaExponent != 0
            ? Scaled::from({2*r.x, 2*r.y}, r.juliaExponent)
            : Scaled::from(z + z);
        std::array<Scaled, 5> next{};
        for (int i = 0; i < 5; ++i) next[i] = twice * a[i];
        if (!isJulia) next[0] = next[0] + width;

        Power omitted = std::numeric_limits<Power>::min();
        for (int i = 0; i < 5; ++i) {
            if (a[i].zero()) continue;
            for (int j = 0; j <= i; ++j) {
                if (a[j].zero()) continue;
                int k = i + j + 1;
                if (k >= 5) {
                    omitted = std::max(omitted, a[i].e + a[j].e);
                    continue;
                }
                Scaled term = a[i] * a[j];
                if (i != j) ++term.e;
                next[k] = next[k] + term;
            }
        }
        Power size = std::numeric_limits<Power>::min();
        for (auto term : next) if (!term.zero()) size = std::max(size, term.e);
        // Bound the dropped convolution terms, including their multiplicity.
        if (size == std::numeric_limits<Power>::min() || omitted > size - 66) break;
        a = next;
        largest = size;
        ++p.step;
    }
    p.exponent = largest < -400 ? largest : 0;
    for (int i = 0; i < 5; ++i) p.terms[i] = a[i].at(p.exponent);
    return p;
}

// A Burning Ship fold can change the derivative at either axis. Keep one
// linear map per quadrant. If even within it the sign cannot be guaranteed,
// stop the common prefix and evaluate the fold exactly per pixel.
inline int sign(double z, double dx, double dy, Power e, int quadrant) {
    if (z != 0)
        return std::ilogb(std::abs(z)) > e + 2 ? (z > 0 ? 1 : -1) : 0;
    if (quadrant & 1) dx = -dx;
    if (quadrant & 2) dy = -dy;
    if (dx >= 0 && dy >= 0) return 1;
    if (dx <= 0 && dy <= 0) return -1;
    return 0;
}

inline Plan::Prefix linear(const Request& r, double radius, int quadrant) {
    const bool ship = r.formula == burningShip;
    const Scaled cx = Scaled::from({radius, 0}, r.exponent);
    const Scaled cy = Scaled::from({0, ship ? -radius : radius}, r.exponent);
    Scaled a = cx, b = cy;
    Power size = cx.e;
    Plan::Prefix p;
    p.step = 1;
    const int end = std::min(r.iterations, r.orbitSize - 1);
    while (p.step < end && size < -55 && reference(r, p.step + 1).norm() < 16) {
        Point z = reference(r, p.step);
        int orientation = -1;
        if (ship && (z.x || z.y)) {
            Point x = a.at(size), y = b.at(size);
            orientation = sign(z.x, x.x, y.x, size, quadrant) * sign(z.y, x.y, y.y, size, quadrant);
            if (!orientation) break;
        }
        auto twice = Scaled::from(z + z);
        Scaled u = twice * a, v = twice * b;
        u.m.y *= orientation;
        v.m.y *= orientation;
        u = u + cx;
        v = v + cy;
        Power next = u.zero() ? v.e : v.zero() ? u.e : std::max(u.e, v.e);
        if ((u.zero() && v.zero()) || 2 * size > next - 62) break;
        a = u;
        b = v;
        size = next;
        ++p.step;
    }
    p.exponent = size < -400 ? size : 0;
    p.terms[0] = a.at(p.exponent);
    p.terms[1] = b.at(p.exponent);
    return p;
}

// |a+b| - |a| without subtracting two nearly identical values.
inline double fold(double a, double b) {
    if (a >= 0) return a + b >= 0 ? b : -2*a - b;
    return a + b <= 0 ? -b : 2*a + b;
}

inline Scaled advanceTiny(int formula, Point z, Scaled d, Scaled dc) {
    auto delta = (Scaled::from(z + z) + d) * d;
    if (formula == tricorn) delta.m.y = -delta.m.y;
    if (formula == burningShip) {
        // Work in units of the change to the product. If the original
        // product dominates, the fold is locally just a sign change.
        auto product = Scaled::from({z.x, 0}) * Scaled::from({0, z.y + z.y});
        if (!product.zero() && product.e > delta.e + 2) {
            if (product.m.y < 0) delta.m.y = -delta.m.y;
        } else {
            delta.m.y = fold(product.at(delta.e).y, delta.m.y);
        }
    }
    return delta + dc;
}

struct Escape {
    int step;
    double magnitude;
};

inline Escape evaluate(const Request& r, const Plan& plan, Point pixel) {
    const bool isJulia = r.formula == julia;
    const int quadrant = r.formula == burningShip ? (pixel.x < 0) + 2 * (pixel.y < 0) : 0;
    const auto& p = plan.prefix[quadrant];
    if (p.step >= r.iterations) return {};
    if (r.orbitSize == 1) {
        // A Julia starting point may itself lie beyond the escape radius.
        Point z = reference(r, 0);
        return {1, (z * z + Point{r.juliaX, r.juliaY}).norm()};
    }
    if (!pixel.x && !pixel.y) {
        int end = std::min(r.iterations, r.orbitSize - 1);
        double mag = reference(r, end).norm();
        return mag > 65536 ? Escape{end, mag} : Escape{};
    }
    const Point u{pixel.x / plan.radius, pixel.y / plan.radius};
    Point d;
    if (r.formula == tricorn || r.formula == burningShip) {
        const auto a = p.terms[0], b = p.terms[1];
        d = {a.x * u.x + b.x * u.y, a.y * u.x + b.y * u.y};
    } else {
        d = p.terms.back();
        for (int i = 3; i >= 0; --i) d = d * u + p.terms[i];
        d = d * u;
    }
    if (r.formula == burningShip) pixel.y = -pixel.y;
    const Point dc = isJulia ? Point{} : shift(pixel, r.exponent);
    bool tiny = p.exponent != 0;
    Scaled wide = tiny ? Scaled::from(d, p.exponent) : Scaled{};
    if (tiny) d = wide.at(0);
    int j = p.step;
    Point z = reference(r, j);
    bool juliaCritical = false;

    for (int n = p.step; n < r.iterations; ++n) {
        if (tiny) {
            wide = advanceTiny(r.formula, z, wide,
                               isJulia ? Scaled{} : Scaled::from(pixel, r.exponent));
            d = wide.at(0);
            tiny = !wide.zero() && wide.e < -400;
        } else {
            d = (z + z + d) * d;
            if (r.formula == burningShip) d.y = fold(2 * z.x * z.y, d.y);
            if (r.formula == tricorn) d.y = -d.y;
            d = d + dc;
        }
        if (juliaCritical) z = z * z + Point{r.juliaX, r.juliaY};
        else z = reference(r, ++j);
        const Point actual = z + d;
        const double mag = actual.norm();
        if (mag > 65536) return {n + 1, mag};

        // Rebase at zero before cancellation dominates, and whenever a
        // reference escaped earlier than this pixel. Keep the *same* dc,
        // including its exponent. A Julia pixel has dc=0, so after a rebase
        // follow the critical orbit of its fixed, exactly representable c.
        bool rebase = mag < d.norm();
        if (tiny && mag == 0 && !wide.zero()) {
            Scaled sum = wide + Scaled::from(z);
            rebase = sum.zero() || (sum.e <= wide.e + 1 && sum.at(wide.e).norm() < wide.m.norm());
        }
        if ((!juliaCritical && j == r.orbitSize - 1) || rebase) {
            if (tiny) wide = wide + Scaled::from(z);
            d = actual;
            j = 0;
            z = {};
            juliaCritical = isJulia;
        }
        if (!tiny && std::abs(d.x) < 0x1p-400 && std::abs(d.y) < 0x1p-400 &&
                (isJulia || r.exponent < -400)) {
            wide = Scaled::from(d);
            tiny = true;
        }
    }
    return {};
}

} // namespace mb::perturb
