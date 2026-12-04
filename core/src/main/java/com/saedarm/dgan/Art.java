package com.saedarm.dgan;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder.VertexInfo;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

import java.util.Random;

/**
 * Every model is built in code. The whole city (walls, roofs, neon, signs, greebles, streets, pads)
 * is baked into one model per City so it draws in a handful of calls. Traffic, tracers and
 * rocket flames go through {@link LightMesh} (one draw call for all of them).
 */
public class Art implements Disposable {
    public static final Color[] NEON = {
            new Color(1f, 0.2f, 0.62f, 1), new Color(0.15f, 0.9f, 1f, 1), new Color(1f, 0.62f, 0.12f, 1),
            new Color(0.62f, 0.32f, 1f, 1), new Color(0.3f, 1f, 0.5f, 1)};

    /** Explosion the screen keeps alive for a moment; Art just draws it. */
    public static class Boom { public float x, y, z, t, life, size; }

    private final ModelBuilder mb = new ModelBuilder();
    private final Array<Disposable> owned = new Array<>();
    private final Texture[] windows = new Texture[3];
    private final Texture glyphV, glyphH;

    public final Model car, beamPick, beamDrop, drone, gunship, runner, rocket, mine, fireball;
    private Model cityModel;
    private ModelInstance cityInst;
    private City city;
    public final ModelInstance carInst, pickInst, dropInst;
    private final Array<ModelInstance> dronePool = new Array<>(), shipPool = new Array<>(), rocketPool = new Array<>(),
            minePool = new Array<>(), boomPool = new Array<>();
    private ModelInstance runnerInst;

    private final float headF = new Color(1f, 0.95f, 0.85f, 1).toFloatBits(), tailF = new Color(1f, 0.08f, 0.1f, 1).toFloatBits();
    private final float[] laneF = new float[NEON.length];
    private final float tracerF = new Color(1f, 0.85f, 0.4f, 1).toFloatBits(), tracerBackF = new Color(1f, 0.4f, 0.1f, 1).toFloatBits();
    private final float enemyTracerF = new Color(1f, 0.2f, 0.25f, 1).toFloatBits(), enemyTracerBackF = new Color(0.6f, 0f, 0.1f, 1).toFloatBits();
    private final float flameF = new Color(1f, 0.9f, 0.6f, 1).toFloatBits(), flameBackF = new Color(1f, 0.3f, 0.05f, 1).toFloatBits();

    public Art() {
        Random r = new Random(7);
        for (int i = 0; i < 3; i++) windows[i] = windowTexture(r, 0.16f + i * 0.12f);
        glyphV = glyphTexture(r, 16, 96, true);
        glyphH = glyphTexture(r, 96, 16, false);
        for (int i = 0; i < NEON.length; i++) laneF[i] = NEON[i].toFloatBits();

        car = buildCar();
        carInst = new ModelInstance(car);
        beamPick = buildBeam(NEON[1]);
        beamDrop = buildBeam(NEON[2]);
        pickInst = new ModelInstance(beamPick);
        dropInst = new ModelInstance(beamDrop);
        drone = buildDrone();
        gunship = buildGunship();
        runner = buildRunner();
        rocket = buildRocket();
        mine = buildMine();
        fireball = buildFireball();
        for (int i = 0; i < 16; i++) dronePool.add(new ModelInstance(drone));
        for (int i = 0; i < 6; i++) shipPool.add(new ModelInstance(gunship));
        for (int i = 0; i < 32; i++) rocketPool.add(new ModelInstance(rocket));
        for (int i = 0; i < 16; i++) minePool.add(new ModelInstance(mine));
        for (int i = 0; i < 24; i++) boomPool.add(new ModelInstance(fireball));
        runnerInst = new ModelInstance(runner);
    }

    // ------------------------------------------------------------------ textures
    private Texture windowTexture(Random r, float lit) {
        Pixmap pm = new Pixmap(64, 64, Pixmap.Format.RGBA8888);
        pm.setColor(0.02f, 0.02f, 0.04f, 1);
        pm.fill();
        for (int cx = 0; cx < 8; cx++) for (int cy = 0; cy < 8; cy++) {
            if (r.nextFloat() < lit) {
                float t = r.nextFloat(), dim = 0.35f + r.nextFloat() * 0.45f;
                if (t < 0.6f) pm.setColor(1f * dim, 0.78f * dim, 0.45f * dim, 1);
                else if (t < 0.9f) pm.setColor(0.55f * dim, 0.78f * dim, 1f * dim, 1);
                else pm.setColor(1f * dim, 0.4f * dim, 0.75f * dim, 1);
            } else pm.setColor(0.06f, 0.07f, 0.11f, 1);
            pm.fillRectangle(cx * 8 + 1, cy * 8 + 2, 6, 4);
        }
        Texture t = new Texture(pm, true);
        t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        t.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        pm.dispose();
        owned.add(t);
        return t;
    }

    /** Blocky made-up glyphs, white on black; tinted by the material's emissive colour. */
    private Texture glyphTexture(Random r, int w, int h, boolean vertical) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setColor(0.05f, 0.05f, 0.05f, 1);
        pm.fill();
        pm.setColor(Color.WHITE);
        pm.drawRectangle(0, 0, w, h);
        int cell = Math.min(w, h) - 4;
        int count = (Math.max(w, h) - 4) / (cell + 2);
        for (int g = 0; g < count; g++) {
            int ox = vertical ? 2 : 2 + g * (cell + 2), oy = vertical ? 2 + g * (cell + 2) : 2;
            for (int s = 0; s < 4; s++) {
                int gx = r.nextInt(3), gy = r.nextInt(3), len = 1 + r.nextInt(3), u = cell / 3;
                if (r.nextBoolean()) pm.fillRectangle(ox + 1 + gx * u, oy + 1 + gy * u, Math.min(len * u, cell - gx * u - 1), 2);
                else pm.fillRectangle(ox + 1 + gx * u, oy + 1 + gy * u, 2, Math.min(len * u, cell - gy * u - 1));
            }
        }
        Texture t = new Texture(pm, true);
        t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        pm.dispose();
        owned.add(t);
        return t;
    }

    // ------------------------------------------------------------------ geometry helpers
    private final VertexInfo v0 = new VertexInfo(), v1 = new VertexInfo(), v2 = new VertexInfo(), v3 = new VertexInfo();
    private final Vector3 ta = new Vector3(), tb = new Vector3(), tn = new Vector3();

    /** Quad a,b,c,d counter-clockwise seen from the front. UVs run 0..u across, 0..v up. */
    private void quad(MeshPartBuilder b, float ax, float ay, float az, float bx, float by, float bz,
                      float cx, float cy, float cz, float dx, float dy, float dz, float u, float v) {
        ta.set(bx - ax, by - ay, bz - az);
        tb.set(dx - ax, dy - ay, dz - az);
        tn.set(ta).crs(tb).nor();
        v0.setPos(ax, ay, az).setNor(tn).setUV(0, v);
        v1.setPos(bx, by, bz).setNor(tn).setUV(u, v);
        v2.setPos(cx, cy, cz).setNor(tn).setUV(u, 0);
        v3.setPos(dx, dy, dz).setNor(tn).setUV(0, 0);
        b.rect(v0, v1, v2, v3);
    }

    /** Flat rectangle on one face of a box: face 0:+z 1:-z 2:+x 3:-x. s0..s1 along the face, y0..y1 up. */
    private void facePanel(MeshPartBuilder b, City.Box bl, int face, float s0, float s1, float y0, float y1, float out) {
        switch (face) {
            case 0: { float zz = bl.z1 + out; quad(b, bl.x0 + s0, y0, zz, bl.x0 + s1, y0, zz, bl.x0 + s1, y1, zz, bl.x0 + s0, y1, zz, 1, 1); break; }
            case 1: { float zz = bl.z0 - out; quad(b, bl.x1 - s0, y0, zz, bl.x1 - s1, y0, zz, bl.x1 - s1, y1, zz, bl.x1 - s0, y1, zz, 1, 1); break; }
            case 2: { float xx = bl.x1 + out; quad(b, xx, y0, bl.z1 - s0, xx, y0, bl.z1 - s1, xx, y1, bl.z1 - s1, xx, y1, bl.z1 - s0, 1, 1); break; }
            default: { float xx = bl.x0 - out; quad(b, xx, y0, bl.z0 + s0, xx, y0, bl.z0 + s1, xx, y1, bl.z0 + s1, xx, y1, bl.z0 + s0, 1, 1); }
        }
    }

    private static void boxAt(MeshPartBuilder b, City.Box g) {
        BoxShapeBuilder.build(b, (g.x0 + g.x1) / 2, (g.y0 + g.y1) / 2, (g.z0 + g.z1) / 2, g.x1 - g.x0, g.y1 - g.y0, g.z1 - g.z0);
    }

    private static Material emissive(String id, Color c, float k) {
        return new Material(id, ColorAttribute.createDiffuse(0, 0, 0, 1),
                ColorAttribute.createEmissive(c.r * k, c.g * k, c.b * k, 1));
    }

    private static Material metal(String id, float r, float g, float b) {
        return new Material(id, ColorAttribute.createDiffuse(r, g, b, 1),
                ColorAttribute.createSpecular(0.6f, 0.6f, 0.7f, 1), FloatAttribute.createShininess(30));
    }

    private static final long POS_NOR = Usage.Position | Usage.Normal;
    private static final long POS_NOR_UV = Usage.Position | Usage.Normal | Usage.TextureCoordinates;

    // ------------------------------------------------------------------ city
    public void setCity(City c) {
        if (cityModel != null) cityModel.dispose();
        city = c;
        mb.begin();

        for (int t = 0; t < 3; t++) {
            Material m = new Material("wall" + t, ColorAttribute.createDiffuse(0.09f, 0.09f, 0.13f, 1),
                    ColorAttribute.createSpecular(0.25f, 0.25f, 0.3f, 1), FloatAttribute.createShininess(12),
                    TextureAttribute.createEmissive(windows[t]));
            MeshPartBuilder b = mb.part("walls" + t, GL20.GL_TRIANGLES, POS_NOR_UV, m);
            for (City.Box bl : c.towers) {
                if (bl.tex != t) continue;
                float w = bl.x1 - bl.x0, d = bl.z1 - bl.z0, h = bl.y1, k = 1 / 6f;
                quad(b, bl.x0, 0, bl.z1, bl.x1, 0, bl.z1, bl.x1, h, bl.z1, bl.x0, h, bl.z1, w * k, h * k);
                quad(b, bl.x1, 0, bl.z0, bl.x0, 0, bl.z0, bl.x0, h, bl.z0, bl.x1, h, bl.z0, w * k, h * k);
                quad(b, bl.x1, 0, bl.z1, bl.x1, 0, bl.z0, bl.x1, h, bl.z0, bl.x1, h, bl.z1, d * k, h * k);
                quad(b, bl.x0, 0, bl.z0, bl.x0, 0, bl.z1, bl.x0, h, bl.z1, bl.x0, h, bl.z0, d * k, h * k);
            }
        }
        MeshPartBuilder roofs = mb.part("roofs", GL20.GL_TRIANGLES, POS_NOR, metal("roof", 0.12f, 0.12f, 0.16f));
        for (City.Box bl : c.towers)
            quad(roofs, bl.x0, bl.y1, bl.z1, bl.x1, bl.y1, bl.z1, bl.x1, bl.y1, bl.z0, bl.x0, bl.y1, bl.z0, 1, 1);

        // greebles: bridges, antennas, platforms in dark metal; signs glow
        MeshPartBuilder dark = mb.part("greebles", GL20.GL_TRIANGLES, POS_NOR, metal("greeble", 0.13f, 0.13f, 0.17f));
        MeshPartBuilder red = mb.part("beacons", GL20.GL_TRIANGLES, POS_NOR, emissive("beacon", new Color(1, 0.1f, 0.1f, 1), 1.4f));
        for (City.Box g : c.greebles) {
            if (g.kind == 3) continue;
            boxAt(dark, g);
            if (g.kind == 2) BoxShapeBuilder.build(red, (g.x0 + g.x1) / 2, g.y1 + 0.6f, (g.z0 + g.z1) / 2, 1.6f, 1.2f, 1.6f);
        }

        for (int col = 0; col < NEON.length; col++) {
            MeshPartBuilder band = mb.part("neon" + col, GL20.GL_TRIANGLES, POS_NOR, emissive("neon" + col, NEON[col], 1.1f));
            for (City.Box bl : c.towers) {
                if (bl.neon != col || bl.y1 < 25) continue;
                for (int f = 0; f < 4; f++) {
                    float len = f < 2 ? bl.x1 - bl.x0 : bl.z1 - bl.z0;
                    facePanel(band, bl, f, 0, len, bl.y1 - 1.4f, bl.y1 - 0.5f, 0.12f);
                    if (bl.y1 > 150) facePanel(band, bl, f, 0, len, bl.y1 * 0.55f, bl.y1 * 0.55f + 0.7f, 0.12f);
                    if (bl.y1 > 320) facePanel(band, bl, f, 0, len, bl.y1 * 0.3f, bl.y1 * 0.3f + 0.7f, 0.12f);
                }
            }
            // undersides of skybridges and platform edges: light strips you fly under
            for (City.Box g : c.greebles) {
                if (g.neon != col || (g.kind != 1 && g.kind != 4)) continue;
                float cx = (g.x0 + g.x1) / 2, cz = (g.z0 + g.z1) / 2;
                boolean alongX = g.x1 - g.x0 > g.z1 - g.z0;
                BoxShapeBuilder.build(band, cx, g.y0 - 0.1f, cz, alongX ? g.x1 - g.x0 : 0.6f, 0.2f, alongX ? 0.6f : g.z1 - g.z0);
            }
            Material vm = new Material("signV" + col, ColorAttribute.createDiffuse(0, 0, 0, 1),
                    ColorAttribute.createEmissive(NEON[col]), TextureAttribute.createEmissive(glyphV));
            MeshPartBuilder sv = mb.part("signV" + col, GL20.GL_TRIANGLES, POS_NOR_UV, vm);
            Material hm = new Material("signH" + col, ColorAttribute.createDiffuse(0, 0, 0, 1),
                    ColorAttribute.createEmissive(NEON[col]), TextureAttribute.createEmissive(glyphH));
            MeshPartBuilder sh = mb.part("signH" + col, GL20.GL_TRIANGLES, POS_NOR_UV, hm);
            for (int i = 0; i < c.towers.size(); i++) {
                City.Box bl = c.towers.get(i);
                if (bl.sign < 0 || bl.y1 < 30) continue;
                int sc = (bl.neon + 1 + i % 3) % NEON.length;
                if (sc != col) continue;
                float len = bl.sign < 2 ? bl.x1 - bl.x0 : bl.z1 - bl.z0;
                float sh0 = Math.min(28, bl.y1 * 0.45f), mid = Math.min(bl.y1 * (0.35f + (i % 4) * 0.1f), 160);
                facePanel(sv, bl, bl.sign, 2, 6, mid - sh0 / 2, mid + sh0 / 2, 0.4f);
                if (len > 22 && bl.y1 > 60) {
                    float y = Math.min(bl.y1 * 0.75f, bl.y1 - 12);
                    facePanel(sh, bl, (bl.sign + 1) % 4, len * 0.2f, len * 0.8f, y, y + len * 0.6f / 6f, 0.4f);
                }
            }
            // protruding signs: glyph texture on both faces
            for (City.Box g : c.greebles) if (g.kind == 3 && g.neon == col) boxAt(sv, g);
        }

        float lo = -City.EDGE - 600, hi = City.SPAN + City.EDGE + 600;
        MeshPartBuilder g = mb.part("ground", GL20.GL_TRIANGLES, POS_NOR,
                new Material(ColorAttribute.createDiffuse(0.03f, 0.03f, 0.05f, 1),
                        ColorAttribute.createSpecular(0.5f, 0.5f, 0.6f, 1), FloatAttribute.createShininess(30)));
        quad(g, lo, 0, hi, hi, 0, hi, hi, 0, lo, lo, 0, lo, 1, 1);
        MeshPartBuilder lamps = mb.part("lamps", GL20.GL_TRIANGLES, POS_NOR, emissive("lamps", new Color(1f, 0.55f, 0.2f, 1), 0.7f));
        for (int s = 0; s <= City.N; s++) {
            float line = s * City.PITCH;
            for (int side = -1; side <= 1; side += 2) {
                float o = line + side * (City.STREET / 2 - 1.5f);
                quad(lamps, o - 0.3f, 0.05f, City.SPAN, o + 0.3f, 0.05f, City.SPAN, o + 0.3f, 0.05f, 0, o - 0.3f, 0.05f, 0, 1, 1);
                quad(lamps, 0, 0.05f, o + 0.3f, City.SPAN, 0.05f, o + 0.3f, City.SPAN, 0.05f, o - 0.3f, 0, 0.05f, o - 0.3f, 1, 1);
            }
        }
        MeshPartBuilder pads = mb.part("pads", GL20.GL_TRIANGLES, POS_NOR, emissive("pads", NEON[1], 0.35f));
        for (City.Pad p : c.pads) {
            float y = p.y + 0.08f, r = 7, w = 0.6f;
            quad(pads, p.x - r, y, p.z + r, p.x + r, y, p.z + r, p.x + r, y, p.z + r - w, p.x - r, y, p.z + r - w, 1, 1);
            quad(pads, p.x - r, y, p.z - r + w, p.x + r, y, p.z - r + w, p.x + r, y, p.z - r, p.x - r, y, p.z - r, 1, 1);
            quad(pads, p.x - r, y, p.z + r, p.x - r + w, y, p.z + r, p.x - r + w, y, p.z - r, p.x - r, y, p.z - r, 1, 1);
            quad(pads, p.x + r - w, y, p.z + r, p.x + r, y, p.z + r, p.x + r, y, p.z - r, p.x + r - w, y, p.z - r, 1, 1);
        }
        cityModel = mb.end();
        cityInst = new ModelInstance(cityModel);
    }

    // ------------------------------------------------------------------ vehicles
    private Model buildCar() {
        mb.begin();
        Material body = metal("body", 0.16f, 0.2f, 0.26f);
        BoxShapeBuilder.build(mb.part("body", GL20.GL_TRIANGLES, POS_NOR, body), 0, 0, 0, 2.7f, 0.9f, 5.4f);
        BoxShapeBuilder.build(mb.part("nose", GL20.GL_TRIANGLES, POS_NOR, body), 0, -0.1f, 2.9f, 2.2f, 0.6f, 0.8f);
        BoxShapeBuilder.build(mb.part("guns", GL20.GL_TRIANGLES, POS_NOR, metal("gun", 0.08f, 0.08f, 0.1f)), -1.5f, -0.2f, 2.2f, 0.3f, 0.3f, 2.4f);
        BoxShapeBuilder.build(mb.part("guns2", GL20.GL_TRIANGLES, POS_NOR, metal("gun2", 0.08f, 0.08f, 0.1f)), 1.5f, -0.2f, 2.2f, 0.3f, 0.3f, 2.4f);
        Material glass = new Material("glass", ColorAttribute.createDiffuse(0.05f, 0.08f, 0.1f, 1),
                ColorAttribute.createSpecular(1, 1, 1, 1), FloatAttribute.createShininess(60),
                ColorAttribute.createEmissive(0.02f, 0.12f, 0.16f, 1));
        BoxShapeBuilder.build(mb.part("cabin", GL20.GL_TRIANGLES, POS_NOR, glass), 0, 0.75f, -0.2f, 2.1f, 0.7f, 2.6f);
        BoxShapeBuilder.build(mb.part("glow", GL20.GL_TRIANGLES, POS_NOR, emissive("glow", NEON[1], 1f)), 0, -0.5f, 0, 2.3f, 0.12f, 4.6f);
        BoxShapeBuilder.build(mb.part("tail", GL20.GL_TRIANGLES, POS_NOR, emissive("tail", new Color(1, 0.1f, 0.1f, 1), 1.2f)), 0, 0.1f, -2.72f, 2.5f, 0.2f, 0.1f);
        BoxShapeBuilder.build(mb.part("thrust", GL20.GL_TRIANGLES, POS_NOR, emissive("thrust", new Color(0.4f, 0.7f, 1f, 1), 1.2f)), 0, -0.05f, -2.8f, 1.6f, 0.4f, 0.12f);
        BoxShapeBuilder.build(mb.part("head", GL20.GL_TRIANGLES, POS_NOR, emissive("head", new Color(0.9f, 0.95f, 1f, 1), 1.2f)), 0, -0.05f, 3.31f, 1.9f, 0.18f, 0.1f);
        BoxShapeBuilder.build(mb.part("taxi", GL20.GL_TRIANGLES, POS_NOR, emissive("taxi", NEON[2], 1.2f)), 0, 1.22f, -0.2f, 1.0f, 0.25f, 0.5f);
        return keep(mb.end());
    }

    private Model buildDrone() {
        mb.begin();
        Material body = metal("body", 0.15f, 0.14f, 0.16f);
        BoxShapeBuilder.build(mb.part("body", GL20.GL_TRIANGLES, POS_NOR, body), 0, 0, 0, 1.8f, 0.8f, 2.2f);
        MeshPartBuilder arms = mb.part("arms", GL20.GL_TRIANGLES, POS_NOR, body);
        BoxShapeBuilder.build(arms, 0, 0.1f, 0, 4.2f, 0.2f, 0.3f);
        BoxShapeBuilder.build(arms, 0, 0.1f, 0, 0.3f, 0.2f, 4.2f);
        MeshPartBuilder rot = mb.part("rotors", GL20.GL_TRIANGLES, POS_NOR, emissive("rotor", new Color(1, 0.25f, 0.2f, 1), 0.5f));
        for (int i = 0; i < 4; i++) {
            float ax = i == 0 ? 2.1f : i == 1 ? -2.1f : 0, az = i == 2 ? 2.1f : i == 3 ? -2.1f : 0;
            BoxShapeBuilder.build(rot, ax, 0.3f, az, 1.4f, 0.06f, 1.4f);
        }
        BoxShapeBuilder.build(mb.part("eye", GL20.GL_TRIANGLES, POS_NOR, emissive("eye", new Color(1, 0.1f, 0.15f, 1), 1.8f)), 0, 0, 1.12f, 1.0f, 0.3f, 0.1f);
        return keep(mb.end());
    }

    private Model buildGunship() {
        mb.begin();
        Material body = metal("body", 0.18f, 0.16f, 0.14f);
        BoxShapeBuilder.build(mb.part("body", GL20.GL_TRIANGLES, POS_NOR, body), 0, 0, 0, 5f, 2.2f, 8.5f);
        MeshPartBuilder pods = mb.part("pods", GL20.GL_TRIANGLES, POS_NOR, body);
        BoxShapeBuilder.build(pods, 3.6f, -0.3f, 0.5f, 1.8f, 1.4f, 4f);
        BoxShapeBuilder.build(pods, -3.6f, -0.3f, 0.5f, 1.8f, 1.4f, 4f);
        BoxShapeBuilder.build(mb.part("stripe", GL20.GL_TRIANGLES, POS_NOR, emissive("stripe", NEON[2], 1.3f)), 0, 1.15f, 0, 0.5f, 0.1f, 7f);
        BoxShapeBuilder.build(mb.part("eye", GL20.GL_TRIANGLES, POS_NOR, emissive("eye", new Color(1, 0.15f, 0.1f, 1), 1.8f)), 0, 0.2f, 4.3f, 3f, 0.5f, 0.12f);
        MeshPartBuilder eng = mb.part("engines", GL20.GL_TRIANGLES, POS_NOR, emissive("engine", new Color(1, 0.5f, 0.2f, 1), 1.2f));
        BoxShapeBuilder.build(eng, 3.6f, -1.05f, 0.5f, 1.4f, 0.1f, 3f);
        BoxShapeBuilder.build(eng, -3.6f, -1.05f, 0.5f, 1.4f, 0.1f, 3f);
        return keep(mb.end());
    }

    private Model buildRunner() {
        mb.begin();
        Material body = metal("body", 0.22f, 0.12f, 0.2f);
        BoxShapeBuilder.build(mb.part("body", GL20.GL_TRIANGLES, POS_NOR, body), 0, 0, 0, 1.8f, 0.7f, 5.6f);
        MeshPartBuilder fins = mb.part("fins", GL20.GL_TRIANGLES, POS_NOR, body);
        BoxShapeBuilder.build(fins, 1.3f, 0, -1.2f, 1.2f, 0.15f, 2.4f);
        BoxShapeBuilder.build(fins, -1.3f, 0, -1.2f, 1.2f, 0.15f, 2.4f);
        BoxShapeBuilder.build(mb.part("strip", GL20.GL_TRIANGLES, POS_NOR, emissive("strip", NEON[0], 1.6f)), 0, -0.4f, 0, 1.6f, 0.1f, 5.2f);
        BoxShapeBuilder.build(mb.part("tail", GL20.GL_TRIANGLES, POS_NOR, emissive("tail", NEON[0], 2f)), 0, 0, -2.85f, 1.4f, 0.5f, 0.12f);
        BoxShapeBuilder.build(mb.part("canopy", GL20.GL_TRIANGLES, POS_NOR, emissive("canopy", new Color(0.3f, 0.1f, 0.3f, 1), 1f)), 0, 0.5f, 0.6f, 1.0f, 0.4f, 1.6f);
        return keep(mb.end());
    }

    private Model buildRocket() {
        mb.begin();
        BoxShapeBuilder.build(mb.part("body", GL20.GL_TRIANGLES, POS_NOR, metal("body", 0.5f, 0.5f, 0.55f)), 0, 0, 0, 0.35f, 0.35f, 1.6f);
        BoxShapeBuilder.build(mb.part("tip", GL20.GL_TRIANGLES, POS_NOR, emissive("tip", new Color(1, 0.3f, 0.2f, 1), 1.5f)), 0, 0, 0.85f, 0.25f, 0.25f, 0.2f);
        return keep(mb.end());
    }

    private Model buildMine() {
        mb.begin();
        SphereShapeBuilder.build(mb.part("ball", GL20.GL_TRIANGLES, POS_NOR, metal("ball", 0.12f, 0.12f, 0.12f)), 1.6f, 1.6f, 1.6f, 10, 8);
        BoxShapeBuilder.build(mb.part("light", GL20.GL_TRIANGLES, POS_NOR, emissive("light", new Color(1, 0.1f, 0.1f, 1), 2f)), 0, 0, 0, 2.2f, 0.25f, 0.25f);
        return keep(mb.end());
    }

    private Model buildFireball() {
        mb.begin();
        Material m = new Material("fire", ColorAttribute.createDiffuse(0, 0, 0, 1), ColorAttribute.createEmissive(1f, 0.55f, 0.15f, 1),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE, 0.9f), IntAttribute.createCullFace(GL20.GL_NONE));
        SphereShapeBuilder.build(mb.part("ball", GL20.GL_TRIANGLES, POS_NOR, m), 2f, 2f, 2f, 12, 10);
        return keep(mb.end());
    }

    private Model buildBeam(Color c) {
        mb.begin();
        Material beam = new Material(ColorAttribute.createDiffuse(0, 0, 0, 1), ColorAttribute.createEmissive(c),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE, 0.28f), IntAttribute.createCullFace(GL20.GL_NONE));
        BoxShapeBuilder.build(mb.part("beam", GL20.GL_TRIANGLES, POS_NOR, beam), 0, 400, 0, 2.2f, 800, 2.2f);
        MeshPartBuilder b = mb.part("ring", GL20.GL_TRIANGLES, POS_NOR, emissive("ring", c, 1.4f));
        float r = 7.2f, w = 0.9f, y = 0.15f;
        quad(b, -r, y, r, r, y, r, r, y, r - w, -r, y, r - w, 1, 1);
        quad(b, -r, y, -r + w, r, y, -r + w, r, y, -r, -r, y, -r, 1, 1);
        quad(b, -r, y, r, -r + w, y, r, -r + w, y, -r, -r, y, -r, 1, 1);
        quad(b, r - w, y, r, r, y, r, r, y, -r, r - w, y, -r, 1, 1);
        return keep(mb.end());
    }

    private Model keep(Model m) { owned.add(m); return m; }

    // ------------------------------------------------------------------ draw
    private final Vector3 tmp = new Vector3();

    public void render(ModelBatch batch, Environment env, Vector3 camPos, float time,
                       float carRollDeg, float carPitchDeg, boolean taxiLit, boolean drawCar, Array<Boom> booms) {
        batch.render(cityInst, env);

        float f = (Math.sin(time * 23) > 0.93 || Math.sin(time * 3.1) > 0.98) ? 0.25f : 1f;
        Material sm = cityInst.getMaterial("signV0");
        if (sm != null) { ColorAttribute se = (ColorAttribute) sm.get(ColorAttribute.Emissive); if (se != null) se.color.set(NEON[0].r * f, NEON[0].g * f, NEON[0].b * f, 1); }
        float blink = (time % 1.2f) < 0.6f ? 1.6f : 0.2f;
        Material bm = cityInst.getMaterial("beacon");
        if (bm != null) ((ColorAttribute) bm.get(ColorAttribute.Emissive)).color.set(blink, 0.08f * blink, 0.08f * blink, 1);

        if (drawCar) {
            carInst.transform.setToTranslation(city.x, city.y, city.z)
                    .rotate(Vector3.Y, (float) Math.toDegrees(city.yaw))
                    .rotate(Vector3.X, carPitchDeg)
                    .rotate(Vector3.Z, carRollDeg);
            ColorAttribute te = (ColorAttribute) carInst.getMaterial("taxi").get(ColorAttribute.Emissive);
            float k = taxiLit ? 1.2f : 0.15f;
            te.color.set(NEON[2].r * k, NEON[2].g * k, NEON[2].b * k, 1);
            ColorAttribute th = (ColorAttribute) carInst.getMaterial("thrust").get(ColorAttribute.Emissive);
            float b = city.boosting ? 2.2f : 0.6f + Math.min(1, city.speed() / 60f) * 0.6f;
            th.color.set(0.4f * b, 0.7f * b, 1f * b, 1);
            batch.render(carInst, env);
        }

        int di = 0, si = 0;
        for (City.Enemy e : city.enemies) {
            if (!e.alive) continue;
            ModelInstance mi;
            if (e.type == City.DRONE) { if (di >= dronePool.size) continue; mi = dronePool.get(di++); }
            else if (e.type == City.GUNSHIP) { if (si >= shipPool.size) continue; mi = shipPool.get(si++); }
            else mi = runnerInst;
            float roll = e.type == City.RUNNER ? (float) Math.sin(time * 2.1f) * 12 : 0;
            mi.transform.setToTranslation(e.x, e.y, e.z).rotate(Vector3.Y, (float) Math.toDegrees(e.yaw))
                    .rotate(Vector3.X, Math.max(-25, Math.min(25, -e.vy * 0.8f))).rotate(Vector3.Z, roll);
            Material body = mi.getMaterial("body");
            if (body != null) {
                ColorAttribute em = (ColorAttribute) body.get(ColorAttribute.Emissive);
                float hf = e.hitFlash > 0 ? 1.2f : 0;
                if (em == null) body.set(ColorAttribute.createEmissive(hf, hf, hf, 1)); else em.color.set(hf, hf, hf, 1);
            }
            batch.render(mi, env);
        }
        int ri = 0;
        for (City.Rocket r : city.rockets) {
            if (ri >= rocketPool.size) break;
            ModelInstance mi = rocketPool.get(ri++);
            float yawDeg = (float) Math.toDegrees(Math.atan2(r.dx, r.dz));
            float pitchDeg = (float) Math.toDegrees(-Math.asin(Math.max(-1, Math.min(1, r.dy))));
            mi.transform.setToTranslation(r.x, r.y, r.z).rotate(Vector3.Y, yawDeg).rotate(Vector3.X, pitchDeg);
            batch.render(mi, env);
        }
        int mi2 = 0;
        for (City.Mine m : city.mines) {
            if (mi2 >= minePool.size) break;
            ModelInstance mi = minePool.get(mi2++);
            mi.transform.setToTranslation(m.x, m.y, m.z).rotate(Vector3.Y, time * 120);
            ColorAttribute le = (ColorAttribute) mi.getMaterial("light").get(ColorAttribute.Emissive);
            float bl = (time * 4 % 1) < 0.5f ? 2f : 0.3f;
            le.color.set(bl, 0.1f * bl, 0.1f * bl, 1);
            batch.render(mi, env);
        }

        City.Pad p = city.targetPad();
        if (p != null) {
            ModelInstance bi = city.fareState == 1 ? pickInst : dropInst;
            float pulse = 1f + 0.12f * (float) Math.sin(time * 4);
            bi.transform.setToTranslation(p.x, p.y, p.z).scale(pulse, 1, pulse);
            batch.render(bi, env);
        }

        int bi2 = 0;
        for (Boom b : booms) {
            if (bi2 >= boomPool.size) break;
            ModelInstance mi = boomPool.get(bi2++);
            float k = b.t / b.life;
            float s = b.size * (0.4f + 1.6f * (float) Math.sqrt(k));
            mi.transform.setToTranslation(b.x, b.y, b.z).scale(s, s, s);
            Material m = mi.getMaterial("fire");
            ((BlendingAttribute) m.get(BlendingAttribute.Type)).opacity = 1 - k * k;
            ((ColorAttribute) m.get(ColorAttribute.Emissive)).color.set(1f, 0.95f - 0.55f * k, 0.7f - 0.6f * k, 1);
            batch.render(mi, env);
        }
    }

    /** Traffic rivers, tracers and rocket flames into the light mesh. */
    public void lights(LightMesh lm, Vector3 cam, float time) {
        lm.begin();
        float far2 = 900 * 900;
        for (City.Traffic t : city.traffic) {
            float dx = t.x - cam.x, dz = t.z - cam.z, dy = t.y - cam.y;
            if (dx * dx + dz * dz + dy * dy > far2) continue;
            float s = Math.signum(t.speed);
            if (t.axis == 0) lm.box(t.x, t.y, t.z, s, 0, 0, 4.6f, 1.6f, 0.9f, headF, tailF);
            else lm.box(t.x, t.y, t.z, 0, 0, s, 4.6f, 1.6f, 0.9f, headF, tailF);
        }
        for (City.Shot sh : city.shots) {
            float l = (float) Math.sqrt(sh.vx * sh.vx + sh.vy * sh.vy + sh.vz * sh.vz);
            float len = Math.min(9, l * 0.03f);
            lm.box(sh.x - sh.vx / l * len / 2, sh.y - sh.vy / l * len / 2, sh.z - sh.vz / l * len / 2, sh.vx, sh.vy, sh.vz, len,
                    0.22f, 0.22f, sh.enemy ? enemyTracerF : tracerF, sh.enemy ? enemyTracerBackF : tracerBackF);
        }
        for (City.Rocket r : city.rockets) {
            float len = 2.5f + (float) Math.sin(time * 60 + r.x) * 0.8f;
            lm.box(r.x - r.dx * (0.8f + len / 2), r.y - r.dy * (0.8f + len / 2), r.z - r.dz * (0.8f + len / 2), r.dx, r.dy, r.dz, len, 0.5f, 0.5f, flameF, flameBackF);
        }
    }

    @Override
    public void dispose() {
        if (cityModel != null) cityModel.dispose();
        for (Disposable d : owned) d.dispose();
    }
}
