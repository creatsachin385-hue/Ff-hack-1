package com.skpro.panel.esp;

/**
 * Minimal immutable 3D vector used by the memory engines for world
 * positions read from game memory. Pure math — no game-specific
 * meaning is attached here.
 */
public final class Vector3 {

    public final float x;
    public final float y;
    public final float z;

    public static final Vector3 ZERO = new Vector3(0f, 0f, 0f);

    public Vector3(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vector3 add(Vector3 o) {
        return new Vector3(x + o.x, y + o.y, z + o.z);
    }

    public Vector3 sub(Vector3 o) {
        return new Vector3(x - o.x, y - o.y, z - o.z);
    }

    public Vector3 scale(float s) {
        return new Vector3(x * s, y * s, z * s);
    }

    public float dot(Vector3 o) {
        return x * o.x + y * o.y + z * o.z;
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public float distanceTo(Vector3 o) {
        return sub(o).length();
    }

    @Override
    public String toString() {
        return "(" + String.format("%.2f", x) + ", "
                + String.format("%.2f", y) + ", "
                + String.format("%.2f", z) + ")";
    }
}
