package com.example.knowledgeatlas;

import com.example.knowledgeatlas.utils.MapLayoutMath;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MapLayoutMathTest {

    @Test
    public void computeRingRadius_growsToAvoidOverlapOnLargeRings() {
        float small = MapLayoutMath.computeRingRadius(4, 400f, 220f);
        assertEquals(400f, small, 0.01f);

        float large = MapLayoutMath.computeRingRadius(30, 400f, 220f);
        assertTrue(large > 1000f);
    }

    @Test
    public void fibonacciSpherePoint_returnsNormalizedUnitVectors() {
        for (int i = 0; i < 12; i++) {
            float[] p = MapLayoutMath.fibonacciSpherePoint(i, 12);
            float len = (float) Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
            assertEquals(1f, len, 0.01f);
        }
    }

    @Test
    public void sphericalChildPoint_staysNearParentOnUnitSphere() {
        float[] parent = MapLayoutMath.fibonacciSpherePoint(3, 10);
        float[] child = MapLayoutMath.sphericalChildPoint(parent, 0, 5, 0.35f);
        float len = (float) Math.sqrt(child[0] * child[0] + child[1] * child[1] + child[2] * child[2]);
        assertEquals(1f, len, 0.01f);
        float dot = parent[0] * child[0] + parent[1] * child[1] + parent[2] * child[2];
        assertEquals((float) Math.cos(0.35f), dot, 0.02f);
    }

    @Test
    public void anglesToFaceFront_rotatesTargetToPositiveZ() {
        float[] target = MapLayoutMath.fibonacciSpherePoint(5, 16);
        float[] angles = MapLayoutMath.anglesToFaceFront(target[0], target[1], target[2]);
        float[] proj = MapLayoutMath.projectGlobePoint(
                target[0], target[1], target[2],
                angles[0], angles[1],
                500f, 1600f
        );
        assertEquals(0f, proj[0], 1.5f);
        assertEquals(0f, proj[1], 1.5f);
        assertTrue(proj[2] > 0.99f);
    }
}
