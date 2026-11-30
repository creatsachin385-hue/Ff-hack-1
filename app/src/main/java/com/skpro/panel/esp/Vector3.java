package com.skpro.panel.esp;

/**
 * Minimal 3D vector. The screen engine never uses it; the memory
 * engines (Chunk 6) use it for world positions. Kept in the esp
 * package so the engine contract stays self-contained.
 */
public final class Vector3 {

    public float x;
    public float y;
    public float z;

    public Vector3() { }

    public Vector3(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public float distanceTo(Vector3 o) {
        float dx = x - o.x;
        float dy = y - o.y;
        float dz = z - o.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ", " + z + ")";
    }
}
