package com.example.knowledgeatlas.utils;

import androidx.annotation.NonNull;

/**
 * Pure Java geometry helpers for non-overlapping concentric 2D radial rings
 * and lightweight 3D spherical globe projection (zero external dependencies).
 */
public final class MapLayoutMath {

    private MapLayoutMath() {}

    /**
     * Computes minimum ring circumference radius so {@code count} items spaced by
     * {@code arcSpacing} never overlap along a ring of depth {@code depth}.
     */
    public static float computeRingRadius(int count, float baseRadius, float arcSpacing) {
        if (count <= 0) {
            return baseRadius;
        }
        float neededForArc = (count * arcSpacing) / (float) (2.0 * Math.PI);
        return Math.max(baseRadius, neededForArc);
    }

    /**
     * Distributes {@code index} of {@code count} points evenly on a unit sphere
     * using the Golden-Angle Fibonacci lattice so branches spread uniformly.
     *
     * @return float[3] = {x, y, z} on the unit sphere
     */
    @NonNull
    public static float[] fibonacciSpherePoint(int index, int count) {
        if (count <= 1) {
            return new float[]{0f, 0f, 1f};
        }
        float y = 1f - ((index + 0.5f) / (float) count) * 2f;
        y = Math.max(-0.98f, Math.min(0.98f, y));
        float r = (float) Math.sqrt(Math.max(0f, 1f - y * y));
        double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));
        double theta = goldenAngle * index;
        return new float[]{
                (float) (Math.cos(theta) * r),
                y,
                (float) (Math.sin(theta) * r)
        };
    }

    /**
     * Places a child point on the unit sphere offset tangentially around its parent unit vector.
     */
    @NonNull
    public static float[] sphericalChildPoint(
            @NonNull float[] parentDir,
            int childIndex,
            int childCount,
            float angularRadiusRad
    ) {
        float px = parentDir[0], py = parentDir[1], pz = parentDir[2];
        // Build an orthonormal tangent basis (u, v) around parentDir
        float upX = Math.abs(py) < 0.9f ? 0f : 1f;
        float upY = Math.abs(py) < 0.9f ? 1f : 0f;
        float upZ = 0f;
        // u = normalize(up x parent)
        float ux = upY * pz - upZ * py;
        float uy = upZ * px - upX * pz;
        float uz = upX * py - upY * px;
        float uLen = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (uLen < 1e-5f) {
            ux = 1f; uy = 0f; uz = 0f;
        } else {
            ux /= uLen; uy /= uLen; uz /= uLen;
        }
        // v = parent x u
        float vx = py * uz - pz * uy;
        float vy = pz * ux - px * uz;
        float vz = px * uy - py * ux;

        double angle = (childCount <= 1) ? 0.0 : (2.0 * Math.PI * childIndex / childCount);
        float ca = (float) Math.cos(angle);
        float sa = (float) Math.sin(angle);
        float sinR = (float) Math.sin(angularRadiusRad);
        float cosR = (float) Math.cos(angularRadiusRad);

        float x = px * cosR + (ux * ca + vx * sa) * sinR;
        float y = py * cosR + (uy * ca + vy * sa) * sinR;
        float z = pz * cosR + (uz * ca + vz * sa) * sinR;
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len > 1e-5f) {
            x /= len; y /= len; z /= len;
        }
        return new float[]{x, y, z};
    }

    /**
     * Rotates a 3D point by yaw (Y-axis) and pitch (X-axis) and applies perspective projection.
     *
     * @return float[4] = {projX, projY, zNorm (-1 back .. +1 front), perspectiveScale}
     */
    @NonNull
    public static float[] projectGlobePoint(
            float x,
            float y,
            float z,
            float yawRad,
            float pitchRad,
            float sphereRadius,
            float cameraDist
    ) {
        float cosY = (float) Math.cos(yawRad);
        float sinY = (float) Math.sin(yawRad);
        float x1 = x * cosY + z * sinY;
        float z1 = -x * sinY + z * cosY;

        float cosP = (float) Math.cos(pitchRad);
        float sinP = (float) Math.sin(pitchRad);
        float y2 = y * cosP - z1 * sinP;
        float z2 = y * sinP + z1 * cosP;

        float worldZ = z2 * sphereRadius;
        float denom = Math.max(sphereRadius * 0.6f, cameraDist - worldZ);
        float persp = cameraDist / denom;
        float projX = x1 * sphereRadius * persp;
        float projY = y2 * sphereRadius * persp;
        return new float[]{projX, projY, z2, persp};
    }

    /**
     * Computes the yaw/pitch angles needed to rotate unit vector (x, y, z) to face +Z (front center).
     *
     * @return float[2] = {yawRad, pitchRad}
     */
    @NonNull
    public static float[] anglesToFaceFront(float x, float y, float z) {
        float yaw = (float) -Math.atan2(x, z);
        float horiz = (float) Math.sqrt(x * x + z * z);
        float pitch = (float) Math.atan2(y, horiz);
        pitch = Math.max(-1.25f, Math.min(1.25f, pitch));
        return new float[]{yaw, pitch};
    }
}
