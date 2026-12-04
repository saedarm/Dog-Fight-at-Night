package com.saedarm.dgan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;

/**
 * Thousands of small glowing boxes in one draw call: traffic, tracers, rocket flames.
 * Every frame you call begin(), add boxes, then draw(). Colours are unlit (self-lit),
 * and fade into the fog colour with distance.
 */
public class LightMesh implements Disposable {
    private static final String VERT =
            "attribute vec3 a_position;\n" +
            "attribute vec4 a_color;\n" +
            "uniform mat4 u_proj;\n" +
            "uniform vec3 u_cam;\n" +
            "uniform vec3 u_fog;\n" +
            "uniform float u_far;\n" +
            "varying vec4 v_color;\n" +
            "void main() {\n" +
            "  gl_Position = u_proj * vec4(a_position, 1.0);\n" +
            "  float d = distance(a_position, u_cam) / u_far;\n" +
            "  float f = clamp(d * d * 1.4, 0.0, 1.0);\n" +
            "  v_color = vec4(mix(a_color.rgb, u_fog, f), a_color.a);\n" +
            "}\n";
    private static final String FRAG =
            "#ifdef GL_ES\nprecision mediump float;\n#endif\n" +
            "varying vec4 v_color;\n" +
            "void main() { gl_FragColor = v_color; }\n";

    private final int maxBoxes;
    private final Mesh mesh;
    private final float[] verts;
    private final ShaderProgram shader;
    private int count;

    public LightMesh(int maxBoxes) {
        this.maxBoxes = maxBoxes;
        mesh = new Mesh(false, maxBoxes * 8, maxBoxes * 36,
                new VertexAttribute(Usage.Position, 3, ShaderProgram.POSITION_ATTRIBUTE),
                new VertexAttribute(Usage.ColorPacked, 4, ShaderProgram.COLOR_ATTRIBUTE));
        verts = new float[maxBoxes * 8 * 4];
        short[] idx = new short[maxBoxes * 36];
        int[] faces = {0, 1, 2, 2, 3, 0, 4, 6, 5, 6, 4, 7, 0, 4, 5, 5, 1, 0, 3, 2, 6, 6, 7, 3, 0, 3, 7, 7, 4, 0, 1, 5, 6, 6, 2, 1};
        for (int b = 0; b < maxBoxes; b++) for (int k = 0; k < 36; k++) idx[b * 36 + k] = (short) (b * 8 + faces[k]);
        mesh.setIndices(idx);
        ShaderProgram.pedantic = false;
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) Gdx.app.error("LightMesh", shader.getLog());
    }

    public void begin() { count = 0; }

    /**
     * Box centred at (x,y,z), long axis along direction (dx,dz) (unit, horizontal) or vertical if both 0.
     * Front half gets colour `front`, back half gets `back`, so a car reads as headlights fading to tail lights.
     */
    public void box(float x, float y, float z, float dx, float dy, float dz, float len, float w, float h, float front, float back) {
        if (count >= maxBoxes) return;
        // axis vectors: forward f, side s, up u
        float fl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (fl < 1e-5f) { dx = 0; dy = 0; dz = 1; fl = 1; }
        dx /= fl; dy /= fl; dz /= fl;
        float sx, sy, sz;
        if (Math.abs(dy) > 0.95f) { sx = 1; sy = 0; sz = 0; }
        else { sx = -dz; sy = 0; sz = dx; float sl = (float) Math.sqrt(sx * sx + sz * sz); sx /= sl; sz /= sl; }
        float ux = sy * dz - sz * dy, uy = sz * dx - sx * dz, uz = sx * dy - sy * dx;
        float hl = len / 2, hw = w / 2, hh = h / 2;
        int o = count * 32;
        // 0..3 back face, 4..7 front face
        for (int k = 0; k < 8; k++) {
            float fs = k < 4 ? -hl : hl;
            int c = k % 4;
            float ss = (c == 0 || c == 3) ? -hw : hw;
            float us = (c < 2) ? -hh : hh;
            verts[o++] = x + dx * fs + sx * ss + ux * us;
            verts[o++] = y + dy * fs + sy * ss + uy * us;
            verts[o++] = z + dz * fs + sz * ss + uz * us;
            verts[o++] = k < 4 ? back : front;
        }
        count++;
    }

    public void draw(Camera cam, Color fog, float far) {
        if (count == 0) return;
        mesh.setVertices(verts, 0, count * 32);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL);
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        shader.bind();
        shader.setUniformMatrix("u_proj", cam.combined);
        shader.setUniformf("u_cam", cam.position);
        shader.setUniformf("u_fog", fog.r, fog.g, fog.b);
        shader.setUniformf("u_far", far);
        mesh.render(shader, GL20.GL_TRIANGLES, 0, count * 36);
    }

    public int count() { return count; }

    @Override
    public void dispose() { mesh.dispose(); shader.dispose(); }
}
