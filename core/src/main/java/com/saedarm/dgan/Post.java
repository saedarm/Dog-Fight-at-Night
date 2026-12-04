package com.saedarm.dgan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

/**
 * Screen effects: bloom (neon and tracers bleed light) and a speed blur that keeps
 * a fading copy of the last frames. Draw the 3D world between begin() and end().
 */
public class Post implements Disposable {
    private static final String VERT =
            "attribute vec4 a_position;\nattribute vec4 a_color;\nattribute vec2 a_texCoord0;\n" +
            "uniform mat4 u_projTrans;\nvarying vec4 v_color;\nvarying vec2 v_uv;\n" +
            "void main(){ v_color = a_color; v_uv = a_texCoord0; gl_Position = u_projTrans * a_position; }\n";
    private static final String BRIGHT =
            "#ifdef GL_ES\nprecision mediump float;\n#endif\n" +
            "varying vec4 v_color;\nvarying vec2 v_uv;\nuniform sampler2D u_texture;\nuniform float u_threshold;\n" +
            "void main(){ vec3 c = texture2D(u_texture, v_uv).rgb; float l = max(c.r, max(c.g, c.b));\n" +
            "  gl_FragColor = vec4(c * smoothstep(u_threshold, u_threshold + 0.35, l), 1.0); }\n";
    private static final String BLUR =
            "#ifdef GL_ES\nprecision mediump float;\n#endif\n" +
            "varying vec4 v_color;\nvarying vec2 v_uv;\nuniform sampler2D u_texture;\nuniform vec2 u_dir;\n" +
            "void main(){ vec3 s = texture2D(u_texture, v_uv).rgb * 0.227;\n" +
            "  s += texture2D(u_texture, v_uv + u_dir * 1.385).rgb * 0.316; s += texture2D(u_texture, v_uv - u_dir * 1.385).rgb * 0.316;\n" +
            "  s += texture2D(u_texture, v_uv + u_dir * 3.231).rgb * 0.070; s += texture2D(u_texture, v_uv - u_dir * 3.231).rgb * 0.070;\n" +
            "  gl_FragColor = vec4(s, 1.0); }\n";

    private final SpriteBatch batch = new SpriteBatch();
    private final ShaderProgram bright, blur;
    private final Matrix4 proj = new Matrix4();
    private FrameBuffer scene, a, b, acc;
    private int w, h;
    private boolean accFresh;
    public float bloom = 1.25f, threshold = 0.78f;
    public boolean enabled = true;

    public Post() {
        ShaderProgram.pedantic = false;
        bright = new ShaderProgram(VERT, BRIGHT);
        blur = new ShaderProgram(VERT, BLUR);
        if (!bright.isCompiled()) Gdx.app.error("Post", bright.getLog());
        if (!blur.isCompiled()) Gdx.app.error("Post", blur.getLog());
        resize(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
    }

    public void resize(int width, int height) {
        if (width <= 0 || height <= 0 || (width == w && height == h)) return;
        dispose(false);
        w = width; h = height;
        scene = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, true);
        acc = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        a = new FrameBuffer(Pixmap.Format.RGBA8888, Math.max(1, w / 4), Math.max(1, h / 4), false);
        b = new FrameBuffer(Pixmap.Format.RGBA8888, Math.max(1, w / 4), Math.max(1, h / 4), false);
        for (FrameBuffer f : new FrameBuffer[]{scene, acc, a, b})
            f.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        accFresh = true;
    }

    public void begin() {
        if (!enabled) return;
        scene.begin();
    }

    /** blurAmount 0 = none, ~0.6 = heavy trails. */
    public void end(float blurAmount, float r, float g, float bl) {
        if (!enabled) return;
        scene.end();
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Texture sceneTex = scene.getColorBufferTexture();
        int qw = a.getWidth(), qh = a.getHeight();

        // bright pass into quarter size, then blur twice each way
        pass(a, bright, sceneTex, qw, qh, () -> bright.setUniformf("u_threshold", threshold));
        for (int i = 0; i < 2; i++) {
            pass(b, blur, a.getColorBufferTexture(), qw, qh, () -> blur.setUniformf("u_dir", 1f / qw, 0));
            pass(a, blur, b.getColorBufferTexture(), qw, qh, () -> blur.setUniformf("u_dir", 0, 1f / qh));
        }

        // accumulate: new frame mixed over the faded old one
        float keep = accFresh ? 0 : Math.max(0, Math.min(0.75f, blurAmount));
        accFresh = false;
        acc.begin();
        Gdx.gl.glViewport(0, 0, w, h);
        proj.setToOrtho2D(0, 0, w, h);
        batch.setProjectionMatrix(proj);
        batch.setShader(null);
        batch.begin();
        batch.enableBlending();
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1, 1, 1, 1 - keep);
        batch.draw(sceneTex, 0, 0, w, h, 0, 0, sceneTex.getWidth(), sceneTex.getHeight(), false, true);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1, 1, 1, Math.min(1, bloom * (1 - keep)));
        Texture bt = a.getColorBufferTexture();
        batch.draw(bt, 0, 0, w, h, 0, 0, bt.getWidth(), bt.getHeight(), false, true);
        if (bloom > 1) { batch.setColor(1, 1, 1, (bloom - 1) * (1 - keep)); batch.draw(bt, 0, 0, w, h, 0, 0, bt.getWidth(), bt.getHeight(), false, true); }
        batch.end();
        acc.end();

        // to the screen
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(r, g, bl, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        proj.setToOrtho2D(0, 0, w, h);
        batch.setProjectionMatrix(proj);
        batch.begin();
        batch.disableBlending();
        batch.setColor(1, 1, 1, 1);
        Texture at = acc.getColorBufferTexture();
        batch.draw(at, 0, 0, w, h, 0, 0, at.getWidth(), at.getHeight(), false, true);
        batch.end();
        batch.enableBlending();
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void pass(FrameBuffer target, ShaderProgram sh, Texture src, int tw, int th, Runnable uniforms) {
        target.begin();
        Gdx.gl.glViewport(0, 0, tw, th);
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        proj.setToOrtho2D(0, 0, tw, th);
        batch.setProjectionMatrix(proj);
        batch.setShader(sh);
        batch.begin();
        batch.disableBlending();
        batch.setColor(1, 1, 1, 1);
        uniforms.run();
        batch.draw(src, 0, 0, tw, th, 0, 0, src.getWidth(), src.getHeight(), false, true);
        batch.end();
        batch.enableBlending();
        batch.setShader(null);
        target.end();
    }

    private void dispose(boolean all) {
        for (FrameBuffer f : new FrameBuffer[]{scene, acc, a, b}) if (f != null) f.dispose();
        scene = acc = a = b = null;
        if (all) { batch.dispose(); bright.dispose(); blur.dispose(); }
    }

    @Override
    public void dispose() { dispose(true); }
}
