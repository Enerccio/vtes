package com.github.enerccio.vtes.engine;

/**
 * Victory points are rational, not whole: a withdrawal gives half a point, and Life Boon redirects half points too
 * (RTR 19991206; docs/design.md, Boons and ousting).
 */
public record Vp(long num, long den) implements Comparable<Vp> {

    public static final Vp ZERO = new Vp(0, 1);
    public static final Vp ONE = new Vp(1, 1);

    public Vp {
        if (den <= 0) {
            throw new IllegalArgumentException("denominator must be positive: " + den);
        }
        long g = gcd(Math.abs(num), den);
        num /= g;
        den /= g;
    }

    public static Vp of(long whole) {
        return new Vp(whole, 1);
    }

    /** The whole points (rounded down). */
    public int whole() {
        return (int) Math.floorDiv(num, den);
    }

    public Vp plus(Vp o) {
        return new Vp(num * o.den + o.num * den, den * o.den);
    }

    private static long gcd(long a, long b) {
        return b == 0 ? Math.max(a, 1) : gcd(b, a % b);
    }

    @Override
    public int compareTo(Vp o) {
        return Long.compare(num * o.den, o.num * den);
    }

    @Override
    public String toString() {
        return den == 1 ? Long.toString(num) : num + "/" + den;
    }
}
