package com.saedarm.dgan;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.ExtendViewport;

import java.util.zip.Deflater;

/** Screens, camera, HUD, rain, explosions and the event-to-feedback layer. All rules live in City. */
public class DogFightAtNight extends ApplicationAdapter {
    enum Scr { TITLE, SETTINGS, PLAY, PAUSE, RESULTS }

    static final Color FOG = new Color(0.07f, 0.04f, 0.11f, 1);
    static final Color PINK = new Color(1f, 0.25f, 0.65f, 1), CYAN = new Color(0.3f, 0.92f, 1f, 1),
            AMBER = new Color(1f, 0.68f, 0.2f, 1), RED = new Color(1f, 0.3f, 0.3f, 1), GREEN = new Color(0.4f, 1f, 0.55f, 1);
    static final float FAR = 1100;

    static final String[] PICKUP_QUIPS = {
            "\"Skyline Chili, roof level. I've been thinking about a 4-way for six hours.\"",
            "\"Follow that spinner! ...Kidding. Just go to the address.\"",
            "\"I'm not a replicant. Why would you even ask that. Drive.\"",
            "\"Is this thing allowed above level 200? Never mind. Don't tell me.\"",
            "\"Tip's good if you don't hit the noodle billboard again.\"",
            "\"Take the scenic route. Through the rain. Like a music video.\"",
            "\"I have a meeting with the Hollow Corp guys. Corporate casual. Hurry.\"",
            "\"Last driver flew through a hologram koi. I'm still not over it.\"",
            "\"Kings Island closed in 2041 but my heart did not.\"",
            "\"Can you turn the synth down? Actually, turn it up.\"",
            "\"Drop me at the floating ballpark. They're rebuilding. Again.\"",
            "\"I can see my apartment from here. It's forty square feet.\"",
            "\"Do androids dream? No idea. I dream about Graeter's.\"",
            "\"My therapist says I should stop taking cabs to my therapist.\"",
            "\"Is the rain ever going to stop? ...That was rhetorical.\"",
            "\"I'm late for a job interview at a company that replaced me.\""};
    static final String[] LATE_QUIPS = {
            "\"So we're just sightseeing now?\"", "\"I could have walked. Down 90 floors. Faster.\"",
            "\"Your rating is a feeling, and the feeling is bad.\"", "\"Tick tock, flyboy.\""};
    static final String[] CRASH_QUIPS = {
            "\"MY SPINE.\"", "\"Was that a building?!\"", "\"I'm leaving a review.\"",
            "\"I spilled my noodles.\"", "\"Do you have a license? Like, at all?\""};
    static final String[] RUNNER_TAUNTS = {
            "RUNNER: \"You fly like a Roomba with a grudge.\"",
            "RUNNER: \"I've been chased by better cabs. Literally. Yesterday.\"",
            "RUNNER: \"Nice skybridge. Shame if you hit it.\"",
            "RUNNER: \"Your fare meter's still running, genius.\"",
            "RUNNER: \"Catch me and I'll tip twenty percent.\"",
            "RUNNER: \"Bet you can't do this in the rain. Oh wait.\""};
    static final String[] MODE_NAMES = {"TAXI SHIFT", "FREE FLY", "CHASE", "DOGFIGHT"};

    final String[] args;
    boolean solo, autoplay;
    int startMode = City.DOGFIGHT;
    String shotFile; float shotAt = -1;

    Save save; Sfx sfx; Art art; Post post; LightMesh lights;
    PerspectiveCamera cam; ModelBatch batch; Environment env; PointLight glow, flash;
    SpriteBatch sb; ShapeRenderer sr, sr3; OrthographicCamera uiCam; ExtendViewport uiVp;
    BitmapFont f18, f26, f46, f110;
    final GlyphLayout gl = new GlyphLayout();

    City city; Bot bot; final City.Input input = new City.Input();
    Scr scr = Scr.TITLE, settingsBack = Scr.TITLE;
    float time, acc, playTime, overT, shake, freeze, fov = 70, hurtFlash, flashT, alarmCd, tauntT = 12, nearT;
    float roll, pitch;
    boolean rocketQueued, hadLock;
    final Vector3 camPos = new Vector3(), look = new Vector3(), tmp = new Vector3(), tmp2 = new Vector3();
    final Vector2 mouse = new Vector2();
    boolean newBest;

    float[] rain = new float[0];
    static final int MAX_SPARKS = 900;
    final float[] sp = new float[MAX_SPARKS * 8];
    int spN;
    final Array<Art.Boom> booms = new Array<>();

    String banner = ""; float bannerT; final Color bannerCol = new Color();
    String sub = ""; float subT;
    static class Floater { String s; float x, y, z, t; Color c; }
    final Array<Floater> floaters = new Array<>();
    float crashQuipCd;
    final float[] streaks = new float[60 * 3];

    static class Btn { String text; float x, y, w, h; boolean hot; }
    final Array<Btn> btns = new Array<>();

    public DogFightAtNight(String[] args) { this.args = args == null ? new String[0] : args; }

    // ------------------------------------------------------------------ setup
    @Override
    public void create() {
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--solo")) solo = true;
            if (args[i].equals("--autoplay")) autoplay = true;
            if (args[i].equals("--mode") && i + 1 < args.length) {
                String m = args[i + 1].toLowerCase();
                startMode = m.startsWith("shift") || m.startsWith("taxi") ? City.SHIFT : m.startsWith("free") ? City.FREE : m.startsWith("chase") ? City.CHASE : City.DOGFIGHT;
            }
            if (args[i].equals("--shot") && i + 2 < args.length) { shotFile = args[i + 1]; shotAt = Float.parseFloat(args[i + 2]); }
        }
        save = new Save();
        sfx = new Sfx();
        applySettings();
        if (save.fullscreen) try { Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode()); } catch (Throwable ignored) {}

        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(Gdx.files.internal("fonts/DejaVuSans-Bold.ttf"));
        f18 = font(gen, 18); f26 = font(gen, 26); f46 = font(gen, 46); f110 = font(gen, 110);
        gen.dispose();

        cam = new PerspectiveCamera(70, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        cam.near = 0.5f; cam.far = FAR;
        batch = new ModelBatch();
        env = new Environment();
        env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.32f, 0.28f, 0.42f, 1));
        env.set(new ColorAttribute(ColorAttribute.Fog, FOG));
        env.add(new DirectionalLight().set(0.28f, 0.26f, 0.38f, -0.3f, -1f, -0.25f));
        glow = new PointLight().set(0.2f, 0.85f, 1f, 0, 0, 0, 70);
        flash = new PointLight().set(1f, 0.6f, 0.2f, 0, -1000, 0, 0);
        env.add(glow);
        env.add(flash);

        sb = new SpriteBatch();
        sr = new ShapeRenderer();
        sr3 = new ShapeRenderer(20000);
        uiCam = new OrthographicCamera();
        uiVp = new ExtendViewport(1280, 720, uiCam);
        uiVp.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);

        art = new Art();
        post = new Post();
        lights = new LightMesh(3200);
        for (int i = 0; i < streaks.length; i += 3) { streaks[i] = MathUtils.random(MathUtils.PI2); streaks[i + 1] = MathUtils.random(); streaks[i + 2] = MathUtils.random(0.5f, 1.5f); }
        if (solo) startRun(startMode); else startAttract();
    }

    private BitmapFont font(FreeTypeFontGenerator gen, int size) {
        FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
        p.size = size;
        p.shadowOffsetX = Math.max(1, size / 20); p.shadowOffsetY = Math.max(1, size / 20);
        p.shadowColor = new Color(0, 0, 0, 0.7f);
        p.minFilter = com.badlogic.gdx.graphics.Texture.TextureFilter.Linear;
        p.magFilter = com.badlogic.gdx.graphics.Texture.TextureFilter.Linear;
        return gen.generateFont(p);
    }

    void applySettings() {
        sfx.soundVol = save.sound / 100f;
        sfx.musicVol = save.music / 100f;
        int drops = save.rain == 0 ? 0 : save.rain == 1 ? 350 : 900;
        if (rain.length != drops * 3) {
            rain = new float[drops * 3];
            for (int i = 0; i < drops; i++) {
                rain[i * 3] = camPos.x + MathUtils.random(-50f, 50f);
                rain[i * 3 + 1] = camPos.y + MathUtils.random(-25f, 35f);
                rain[i * 3 + 2] = camPos.z + MathUtils.random(-50f, 50f);
            }
        }
        if (post != null) post.enabled = save.effects;
    }

    void setCity(City c) {
        city = c;
        art.setCity(c);
        bot = new Bot(c, 1f, false, MathUtils.random(1 << 20));
        float fx = MathUtils.sin(c.yaw), fz = MathUtils.cos(c.yaw);
        camPos.set(c.x - fx * 14, c.y + 5, c.z - fz * 14);
        spN = 0; floaters.clear(); booms.clear(); banner = ""; sub = ""; acc = 0; overT = 0; playTime = 0; tauntT = 12;
    }

    void startAttract() { setCity(new City(MathUtils.random(1 << 20), City.FREE)); scr = Scr.TITLE; sfx.mode = "menu"; }

    void startRun(int mode) {
        setCity(new City(MathUtils.random(1 << 20), mode));
        scr = Scr.PLAY; newBest = false;
        sfx.mode = city.combat() ? "fight" : "cruise";
        say(MODE_NAMES[mode], mode == City.CHASE ? PINK : mode == City.DOGFIGHT ? RED : CYAN, 2.5f);
        switch (mode) {
            case City.SHIFT: sub("Dispatch is finding you a fare. Watch for the cyan beam.", 5); break;
            case City.FREE: sub("No meter, no fares, no damage. Guns still work.", 5); break;
            case City.CHASE: sub("That courier stiffed three cabs tonight. Bring him down before he loses you.", 6); break;
            default: sub("Gang drones incoming. Guns on J or left mouse, rockets on K or right mouse.", 6);
        }
    }

    // ------------------------------------------------------------------ frame
    @Override
    public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        time += dt;
        btns.clear();
        uiVp.unproject(mouse.set(Gdx.input.getX(), Gdx.input.getY()));

        update(dt);
        sfx.update(dt);

        post.resize(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        post.begin();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(FOG.r, FOG.g, FOG.b, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        drawWorld(dt);
        float spd = city.speed();
        float blur = scr == Scr.PLAY ? MathUtils.clamp((spd - 45) / 110f, 0, 0.5f) + (city.boosting ? 0.12f : 0) : 0;
        post.end(save.blur ? blur : 0, FOG.r, FOG.g, FOG.b);
        drawUi();

        if (shotFile != null && time >= shotAt) {
            Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
            PixmapIO.writePNG(Gdx.files.absolute(shotFile), pm, Deflater.DEFAULT_COMPRESSION, true);
            pm.dispose();
            shotFile = null;
            Gdx.app.exit();
        }
    }

    void update(float dt) {
        boolean running = scr == Scr.TITLE || scr == Scr.PLAY;
        if (scr == Scr.PLAY && Gdx.input.isKeyJustPressed(Keys.ESCAPE)) { scr = Scr.PAUSE; sfx.play("click"); return; }
        else if (scr == Scr.PAUSE && Gdx.input.isKeyJustPressed(Keys.ESCAPE)) { scr = Scr.PLAY; sfx.play("click"); return; }
        if (scr == Scr.PLAY && Gdx.input.isKeyJustPressed(Keys.V)) { save.cockpit = !save.cockpit; save.flush(); }
        if (scr == Scr.PLAY && (Gdx.input.isKeyJustPressed(Keys.K) || Gdx.input.isKeyJustPressed(Keys.Q)
                || (Gdx.input.isButtonJustPressed(Buttons.RIGHT)))) rocketQueued = true;

        if (running) {
            if (freeze > 0) freeze -= dt;
            else {
                acc += dt;
                while (acc >= City.DT) {
                    acc -= City.DT;
                    if (scr == Scr.TITLE || autoplay) bot.fill(input); else readKeys();
                    city.tick(input);
                    handleEvents();
                }
            }
            if (scr == Scr.PLAY) playTime += dt;
        }
        if (scr == Scr.PLAY && city.over) {
            overT += dt;
            if (overT > 2.8f) finishRun();
        }

        // lock tone and missile alarm
        if (scr == Scr.PLAY) {
            boolean lockNow = city.lock != null;
            if (lockNow && !hadLock) sfx.play("lock", 0.5f, 1, 0);
            hadLock = lockNow;
            alarmCd -= dt;
            if (incoming() && alarmCd <= 0) { sfx.play("alarm", 0.6f, 1, 0); alarmCd = 0.55f; }
            if (city.mode == City.CHASE && city.runner != null && city.runner.alive) {
                tauntT -= dt;
                if (tauntT <= 0) { tauntT = 14 + MathUtils.random(8f); sub(RUNNER_TAUNTS[MathUtils.random(RUNNER_TAUNTS.length - 1)], 4); }
            }
        }

        float spd = city.speed();
        roll += (input.turn * 24 * Math.min(1, spd / 25) - roll) * Math.min(1, dt * 6);
        pitch += (MathUtils.clamp(-city.vy * 0.9f, -18, 18) - input.throttle * 4 - pitch) * Math.min(1, dt * 5);

        if (bannerT > 0) bannerT -= dt;
        if (subT > 0) subT -= dt;
        if (crashQuipCd > 0) crashQuipCd -= dt;
        if (hurtFlash > 0) hurtFlash -= dt * 2.5f;
        if (nearT > 0) nearT -= dt;
        if (shake > 0) shake = Math.max(0, shake - dt * 2.5f);
        for (int i = floaters.size - 1; i >= 0; i--) {
            Floater f = floaters.get(i);
            f.t -= dt; f.y += dt * 4;
            if (f.t <= 0) floaters.removeIndex(i);
        }
        if (scr != Scr.PAUSE) for (int i = booms.size - 1; i >= 0; i--) {
            Art.Boom b = booms.get(i);
            b.t += dt;
            if (b.t >= b.life) booms.removeIndex(i);
        }
        if (flashT > 0) { flashT -= dt; flash.intensity = Math.max(0, flashT) * 900; } else flash.intensity = 0;

        boolean live = running && !city.over;
        float ev = live ? (scr == Scr.TITLE ? 0.12f : 0.25f + Math.min(1, spd / 90) * 0.35f) : 0;
        sfx.beds(ev, 0.7f + spd / 75f + (city.boosting ? 0.2f : 0), save.rain == 0 ? 0 : save.rain == 1 ? 0.25f : 0.45f);
    }

    boolean incoming() {
        for (City.Rocket r : city.rockets) if (r.enemy && City.dist(r.x, r.y, r.z, city.x, city.y, city.z) < 160) return true;
        return false;
    }

    void readKeys() {
        input.clear();
        if (Gdx.input.isKeyPressed(Keys.W) || Gdx.input.isKeyPressed(Keys.UP)) input.throttle += 1;
        if (Gdx.input.isKeyPressed(Keys.S) || Gdx.input.isKeyPressed(Keys.DOWN)) input.throttle -= 1;
        if (Gdx.input.isKeyPressed(Keys.D) || Gdx.input.isKeyPressed(Keys.RIGHT)) input.turn += 1;
        if (Gdx.input.isKeyPressed(Keys.A) || Gdx.input.isKeyPressed(Keys.LEFT)) input.turn -= 1;
        if (Gdx.input.isKeyPressed(Keys.SPACE) || Gdx.input.isKeyPressed(Keys.R)) input.lift += 1;
        if (Gdx.input.isKeyPressed(Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Keys.C) || Gdx.input.isKeyPressed(Keys.F)) input.lift -= 1;
        input.boost = Gdx.input.isKeyPressed(Keys.E) || Gdx.input.isKeyPressed(Keys.CONTROL_LEFT);
        input.fire = Gdx.input.isKeyPressed(Keys.J) || Gdx.input.isButtonPressed(Buttons.LEFT);
        input.rocket = rocketQueued;
        rocketQueued = false;
    }

    void finishRun() {
        scr = Scr.RESULTS;
        sfx.mode = "menu";
        if (city.mode == City.FREE) return;
        save.runs++;
        int score = city.credits;
        if (city.mode == City.SHIFT) { save.lifetime += score; if (score > save.best) { save.best = score; newBest = true; } }
        if (city.mode == City.CHASE && score > save.bestChase) { save.bestChase = score; newBest = true; }
        if (city.mode == City.DOGFIGHT && score > save.bestDogfight) { save.bestDogfight = score; newBest = true; }
        save.flush();
    }

    // ------------------------------------------------------------------ events -> feedback
    void handleEvents() {
        boolean play = scr == Scr.PLAY;
        for (City.Event e : city.events) {
            float dist = tmp.set(e.x, e.y, e.z).dst(city.x, city.y, city.z);
            float side = MathUtils.clamp(tmp.set(e.x, e.y, e.z).sub(cam.position).dot(tmp2.set(cam.direction).crs(cam.up).nor()) / 30f, -1, 1);
            switch (e.type) {
                case City.E_PICKUP:
                    sfx.play("pickup");
                    say("PASSENGER ON BOARD", CYAN, 2f);
                    sub(PICKUP_QUIPS[e.a % PICKUP_QUIPS.length], 7);
                    floater("Picked up", e.x, e.y + 4, e.z, CYAN);
                    burst(e.x, e.y + 1, e.z, 30, 1, 10);
                    break;
                case City.E_DROPOFF:
                    sfx.play("dropoff");
                    say("+$" + e.a, GREEN, 2.2f);
                    sub(city.lastTip > 0 ? "Fare paid. Tip: $" + city.lastTip + (city.comfort < 1 ? "  (would've been more without the bumps)" : "") : "Late. Half fare, no tip.", 4);
                    floater("+$" + e.a, e.x, e.y + 4, e.z, GREEN);
                    burst(e.x, e.y + 1, e.z, 50, 2, 10);
                    break;
                case City.E_CRASH:
                    sfx.play("crash", Math.min(1, 0.4f + e.a / 30f), MathUtils.random(0.85f, 1.1f), 0);
                    shake = Math.min(1.4f, shake + e.a / 22f);
                    if (e.a > 18) freeze = 0.06f;
                    burst(city.x, city.y, city.z, 12 + e.a, 0, 18);
                    if (play && city.fareState == 2 && crashQuipCd <= 0) { sub(CRASH_QUIPS[MathUtils.random(CRASH_QUIPS.length - 1)], 3); crashQuipCd = 4; }
                    break;
                case City.E_SCRAPE:
                    sfx.play("scrape", 0.5f, MathUtils.random(0.9f, 1.2f), 0);
                    burst(city.x, city.y, city.z, 4, 0, 12);
                    break;
                case City.E_HONK:
                    sfx.playAt("honk", dist, side, MathUtils.random(0.85f, 1.15f));
                    break;
                case City.E_WHOOSH:
                    sfx.play("whoosh", Math.min(1, e.a / 70f), MathUtils.random(0.85f, 1.2f), side);
                    break;
                case City.E_NEAR_MISS:
                    sfx.play("near", 0.6f, MathUtils.random(0.95f, 1.1f), 0);
                    shake = Math.min(1f, shake + 0.25f);
                    nearT = 0.9f;
                    break;
                case City.E_FARE_NEW:
                    sfx.play("fare");
                    say("NEW FARE", CYAN, 1.6f);
                    if (subT <= 0.5f) sub("Head for the cyan beam and land on the pad.", 4);
                    break;
                case City.E_FARE_LOST:
                    sfx.play("lost");
                    say("FARE CANCELLED", RED, 2f);
                    sub("They waited too long and called someone else.", 4);
                    break;
                case City.E_LATE:
                    sfx.play("late");
                    say("RUNNING LATE", RED, 1.8f);
                    sub(LATE_QUIPS[MathUtils.random(LATE_QUIPS.length - 1)], 4);
                    break;
                case City.E_TOWED:
                    sfx.play("towed");
                    say(e.a == 1 ? "SHOT DOWN" : "TOWED", RED, 3f);
                    sub(e.a == 1 ? "Your cab is now a fireball. Insurance is going to ask questions." : "Hull's gone. The tow drone is not gentle.", 4);
                    boom(city.x, city.y, city.z, 3f, 1.2f);
                    break;
                case City.E_BOOST:
                    if (play) sfx.play("boost", 0.7f, 1, 0);
                    break;
                case City.E_SHIFT_END:
                    sfx.play("shiftend");
                    say("SHIFT OVER", AMBER, 3f);
                    break;
                case City.E_GUN:
                    sfx.play("gun", 0.45f, MathUtils.random(0.92f, 1.08f), e.a * 0.2f);
                    break;
                case City.E_ROCKET:
                    sfx.play("rocket", 0.8f, MathUtils.random(0.95f, 1.05f), 0);
                    break;
                case City.E_EXPLODE:
                    sfx.playAt("explode", dist * 0.6f, side, e.a == 2 ? 0.85f : 1.1f);
                    boom(e.x, e.y, e.z, e.a == 2 ? 2.6f : 1.6f, 0.6f);
                    burst(e.x, e.y, e.z, e.a == 2 ? 70 : 35, 0, 30);
                    if (dist < 40) shake = Math.min(1.4f, shake + (40 - dist) / 40f);
                    break;
                case City.E_HIT:
                    sfx.playAt("hit", dist * 0.5f, side, MathUtils.random(0.9f, 1.2f));
                    burst(e.x, e.y, e.z, 5, 0, 14);
                    break;
                case City.E_IMPACT:
                    if (e.a == 0) { sfx.playAt("impact", dist, side, MathUtils.random(0.8f, 1.3f)); burst(e.x, e.y, e.z, 3, 0, 10); }
                    break;
                case City.E_KILL:
                    sfx.playAt("kill", dist * 0.4f, side, e.a == City.GUNSHIP ? 0.75f : 1f);
                    boom(e.x, e.y, e.z, e.a == City.GUNSHIP ? 4f : e.a == City.RUNNER ? 3.5f : 2.2f, 0.9f);
                    burst(e.x, e.y, e.z, e.a == City.DRONE ? 80 : 160, 0, 35);
                    burst(e.x, e.y, e.z, 30, 3, 20);
                    if (e.a != City.RUNNER) floater("+" + City.ENEMY_SCORE[e.a], e.x, e.y + 3, e.z, AMBER);
                    if (dist < 60) shake = Math.min(1.4f, shake + 0.5f);
                    break;
                case City.E_PLAYER_HIT:
                    sfx.play("phit", 0.6f, MathUtils.random(0.9f, 1.1f), 0);
                    hurtFlash = Math.min(1, hurtFlash + 0.35f + e.a / 30f);
                    shake = Math.min(1.2f, shake + 0.12f + e.a / 40f);
                    break;
                case City.E_WAVE:
                    sfx.play("wave");
                    say("WAVE " + e.a, RED, 2.2f);
                    sub(e.a >= 4 ? "Gunships in this one. Their missiles turn slowly: break line of sight behind a tower." : "Hostiles inbound.", 4);
                    break;
                case City.E_WAVE_CLEAR:
                    sfx.play("dropoff");
                    say("WAVE CLEAR  +" + e.a, GREEN, 2.5f);
                    sub("Hull patched, rockets reloaded. Next wave in a few seconds.", 3.5f);
                    break;
                case City.E_TARGET_DOWN:
                    sfx.play("shiftend");
                    say("TARGET DOWN  +" + e.a, GREEN, 3f);
                    sub("Dispatch: \"Nice. We'll take the fare out of the wreckage.\"", 4);
                    break;
                case City.E_ESCAPED:
                    sfx.play("lost");
                    say("HE GOT AWAY", RED, 3f);
                    sub("RUNNER: \"Later, cabbie.\"", 4);
                    break;
                case City.E_ENEMY_GUN:
                    sfx.playAt("enemygun", dist * 0.7f, side, MathUtils.random(0.9f, 1.1f));
                    break;
                case City.E_ENEMY_ROCKET:
                    sfx.playAt("rocket", dist * 0.5f, side, 0.8f);
                    if (play) say("MISSILE", RED, 1.2f);
                    break;
                case City.E_MINE:
                    sfx.playAt("mine", dist * 0.5f, side, 1);
                    break;
                case City.E_OVERHEAT:
                    sfx.play("overheat");
                    break;
                case City.E_ESCORTS:
                    say("ESCORTS", RED, 1.6f);
                    break;
            }
        }
        city.events.clear();
    }

    void say(String s, Color c, float t) { banner = s; bannerCol.set(c); bannerT = t; }
    void sub(String s, float t) { sub = s; subT = t; }

    void floater(String s, float x, float y, float z, Color c) {
        Floater f = new Floater();
        f.s = s; f.x = x; f.y = y; f.z = z; f.t = 2.2f; f.c = c;
        floaters.add(f);
    }

    void boom(float x, float y, float z, float size, float life) {
        Art.Boom b = new Art.Boom();
        b.x = x; b.y = y; b.z = z; b.size = size; b.life = life;
        booms.add(b);
        flash.position.set(x, y, z);
        flashT = 0.25f;
    }

    /** kind 0 sparks (amber), 1 cyan, 2 cash green, 3 debris (grey, falls) */
    void burst(float x, float y, float z, int n, int kind, float s) {
        for (int i = 0; i < n && spN < MAX_SPARKS; i++, spN++) {
            int o = spN * 8;
            sp[o] = x; sp[o + 1] = y; sp[o + 2] = z;
            sp[o + 3] = MathUtils.random(-s, s); sp[o + 4] = MathUtils.random(-s * 0.3f, s); sp[o + 5] = MathUtils.random(-s, s);
            sp[o + 6] = MathUtils.random(0.4f, kind == 3 ? 2.5f : 1.1f); sp[o + 7] = kind;
        }
    }

    // ------------------------------------------------------------------ world
    void drawWorld(float dt) {
        float fx = MathUtils.sin(city.yaw), fz = MathUtils.cos(city.yaw);
        float spd = city.speed();
        boolean cockpit = save.cockpit && scr != Scr.TITLE;
        float k = 1 - (float) Math.exp(-6 * dt);
        if (cockpit) {
            camPos.set(city.x + fx * 0.8f, city.y + 1.05f, city.z + fz * 0.8f);
            look.set(city.x + fx * 20, city.y + 1 + city.vy * 0.15f, city.z + fz * 20);
        } else {
            float back = scr == Scr.TITLE ? 26 : 10 + spd * 0.05f, up = scr == Scr.TITLE ? 9 : 3.2f;
            tmp.set(city.x - fx * back, city.y + up, city.z - fz * back);
            camPos.lerp(tmp, k);
            if (city.solidAt(camPos.x, camPos.y, camPos.z, 1.2f)) camPos.lerp(tmp2.set(city.x, city.y + 2.5f, city.z), Math.min(1, dt * 14));
            if (camPos.y < 1.5f) camPos.y = 1.5f;
            look.set(city.x + fx * 10, city.y + 1.2f, city.z + fz * 10);
        }
        cam.position.set(camPos);
        if (shake > 0) cam.position.add(MathUtils.random(-shake, shake) * 0.5f, MathUtils.random(-shake, shake) * 0.5f, MathUtils.random(-shake, shake) * 0.5f);
        cam.direction.set(look).sub(cam.position).nor();
        cam.up.set(Vector3.Y);
        // a little camera roll into turns sells speed
        cam.rotate(cam.direction, -roll * 0.25f);
        float wantFov = 68 + Math.min(16, spd / 6) + (city.boosting ? 10 : 0);
        fov += (wantFov - fov) * Math.min(1, dt * 4);
        cam.fieldOfView = fov;
        cam.viewportWidth = Gdx.graphics.getWidth(); cam.viewportHeight = Gdx.graphics.getHeight();
        cam.update();

        glow.position.set(city.x, city.y - 1.5f, city.z);

        batch.begin(cam);
        art.render(batch, env, cam.position, time, roll, pitch, city.mode == City.SHIFT && city.fareState != 2, !cockpit, booms);
        batch.end();

        art.lights(lights, cam.position, time);
        lights.draw(cam, FOG, FAR);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthMask(false);
        sr3.setProjectionMatrix(cam.combined);
        sr3.begin(ShapeRenderer.ShapeType.Line);
        boolean animate = scr != Scr.PAUSE;
        float fall = 75, wind = 6;
        int drops = rain.length / 3;
        float rx = wind - city.vx, ry = -fall - city.vy, rz = -city.vz;
        sr3.setColor(0.6f, 0.7f, 0.95f, 0.3f);
        for (int i = 0; i < drops; i++) {
            int o = i * 3;
            if (animate) { rain[o] += wind * dt; rain[o + 1] -= fall * dt; }
            if (rain[o + 1] < cam.position.y - 25) {
                rain[o + 1] += 60;
                rain[o] = cam.position.x + MathUtils.random(-50f, 50f);
                rain[o + 2] = cam.position.z + MathUtils.random(-50f, 50f);
            }
            if (rain[o] - cam.position.x > 50) rain[o] -= 100; else if (rain[o] - cam.position.x < -50) rain[o] += 100;
            if (rain[o + 2] - cam.position.z > 50) rain[o + 2] -= 100; else if (rain[o + 2] - cam.position.z < -50) rain[o + 2] += 100;
            if (rain[o + 1] - cam.position.y > 35) rain[o + 1] -= 60;
            sr3.line(rain[o], rain[o + 1], rain[o + 2], rain[o] - rx * 0.03f, rain[o + 1] - ry * 0.03f, rain[o + 2] - rz * 0.03f);
        }
        // rocket smoke trails
        if (animate) for (City.Rocket r : city.rockets) if (spN < MAX_SPARKS) {
            int o = spN++ * 8;
            sp[o] = r.x - r.dx; sp[o + 1] = r.y - r.dy; sp[o + 2] = r.z - r.dz;
            sp[o + 3] = MathUtils.random(-1f, 1f); sp[o + 4] = MathUtils.random(0, 2f); sp[o + 5] = MathUtils.random(-1f, 1f);
            sp[o + 6] = 0.9f; sp[o + 7] = 4;
        }
        for (int i = 0; i < spN; ) {
            int o = i * 8;
            int kind = (int) sp[o + 7];
            if (animate) {
                sp[o + 6] -= dt;
                if (kind != 4) sp[o + 4] -= (kind == 3 ? 25 : 30) * dt;
                sp[o] += sp[o + 3] * dt; sp[o + 1] += sp[o + 4] * dt; sp[o + 2] += sp[o + 5] * dt;
            }
            if (sp[o + 6] <= 0) { spN--; System.arraycopy(sp, spN * 8, sp, o, 8); continue; }
            float a = Math.min(1, sp[o + 6] * 2);
            if (kind == 4) {
                sr3.setColor(0.55f, 0.5f, 0.6f, a * 0.35f);
                sr3.line(sp[o], sp[o + 1], sp[o + 2], sp[o] + 0.6f, sp[o + 1] + 0.6f, sp[o + 2]);
            } else {
                Color c = kind == 0 ? AMBER : kind == 1 ? CYAN : kind == 2 ? GREEN : Color.GRAY;
                sr3.setColor(c.r, c.g, c.b, a);
                sr3.line(sp[o], sp[o + 1], sp[o + 2], sp[o] - sp[o + 3] * 0.04f, sp[o + 1] - sp[o + 4] * 0.04f, sp[o + 2] - sp[o + 5] * 0.04f);
            }
            i++;
        }
        sr3.end();
        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
    }

    // ------------------------------------------------------------------ ui
    float W() { return uiVp.getWorldWidth(); }
    float H() { return uiVp.getWorldHeight(); }

    boolean button(String text, float cx, float cy, float w, float h) {
        Btn b = new Btn();
        b.text = text; b.x = cx - w / 2; b.y = cy - h / 2; b.w = w; b.h = h;
        b.hot = mouse.x >= b.x && mouse.x <= b.x + w && mouse.y >= b.y && mouse.y <= b.y + h;
        btns.add(b);
        if (b.hot && Gdx.input.justTouched()) { sfx.play("click"); return true; }
        return false;
    }

    void drawUi() {
        uiVp.apply();
        sr.setProjectionMatrix(uiCam.combined);
        sb.setProjectionMatrix(uiCam.combined);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        switch (scr) {
            case TITLE: title(); break;
            case SETTINGS: settings(); break;
            case PLAY: hud(); break;
            case PAUSE: hud(); pauseMenu(); break;
            case RESULTS: results(); break;
        }
        sr.begin(ShapeRenderer.ShapeType.Filled);
        for (Btn b : btns) {
            sr.setColor(b.hot ? 0.95f : 0.08f, b.hot ? 0.25f : 0.06f, b.hot ? 0.65f : 0.14f, 0.85f);
            sr.rect(b.x, b.y, b.w, b.h);
        }
        sr.end();
        sr.begin(ShapeRenderer.ShapeType.Line);
        for (Btn b : btns) { sr.setColor(PINK); sr.rect(b.x, b.y, b.w, b.h); }
        sr.end();
        sb.begin();
        for (Btn b : btns) center(f26, b.text, b.x + b.w / 2, b.y + b.h / 2 + 10, Color.WHITE);
        if (save.showFps) { f18.setColor(Color.WHITE); f18.draw(sb, Gdx.graphics.getFramesPerSecond() + " fps", 10, 24); }
        sb.end();
    }

    void center(BitmapFont f, String s, float cx, float y, Color c) {
        f.setColor(c);
        gl.setText(f, s);
        f.draw(sb, s, cx - gl.width / 2, y);
    }

    void panel(float x, float y, float w, float h, float a) {
        sr.begin(ShapeRenderer.ShapeType.Filled);
        sr.setColor(0.03f, 0.02f, 0.06f, a);
        sr.rect(x, y, w, h);
        sr.end();
    }

    void title() {
        float W = W(), H = H();
        panel(0, 0, W, H, 0.25f);
        sb.begin();
        float glowK = 0.8f + 0.2f * MathUtils.sin(time * 2.3f);
        center(f110, "DOG FIGHT", W / 2, H - 34, new Color(PINK.r * glowK, PINK.g * glowK, PINK.b, 1));
        center(f46, "A T    N I G H T", W / 2, H - 150, CYAN);
        center(f18, "New Cincinnati, 2049. It's raining. It's always raining.", W / 2, H - 212, Color.LIGHT_GRAY);
        String bests = "Best dogfight: " + save.bestDogfight + "    Best chase: " + save.bestChase + "    Best shift: $" + save.best;
        center(f18, bests, W / 2, 92, AMBER);
        center(f18, "W/S throttle  A/D turn  Space up  Shift down  E boost  J/LMB guns  K/RMB rockets  V view  Esc pause", W / 2, 56, Color.LIGHT_GRAY);
        sb.end();
        float y = H / 2 + 95, gap = 64;
        if (button("Dogfight", W / 2, y, 340, 54) || Gdx.input.isKeyJustPressed(Keys.ENTER)) { startRun(City.DOGFIGHT); return; }
        y -= gap;
        if (button("Chase", W / 2, y, 340, 54)) { startRun(City.CHASE); return; }
        y -= gap;
        if (button("Taxi Shift", W / 2, y, 340, 54)) { startRun(City.SHIFT); return; }
        y -= gap;
        if (button("Free Fly", W / 2, y, 340, 54)) { startRun(City.FREE); return; }
        y -= gap;
        if (button("Settings", W / 2, y, 340, 54)) { settingsBack = Scr.TITLE; scr = Scr.SETTINGS; return; }
        y -= gap;
        if (button("Quit", W / 2, y, 340, 54)) Gdx.app.exit();
    }

    void settings() {
        float W = W(), H = H();
        panel(0, 0, W, H, 0.65f);
        sb.begin();
        center(f46, "SETTINGS", W / 2, H - 50, PINK);
        sb.end();
        float y = H - 140, bw = 460, bh = 48, gap = 58;
        if (button("Sound: " + save.sound + "%", W / 2, y, bw, bh)) { save.sound = (save.sound + 25) % 125; applySettings(); }
        y -= gap;
        if (button("Music: " + save.music + "%", W / 2, y, bw, bh)) { save.music = (save.music + 25) % 125; applySettings(); }
        y -= gap;
        if (button("Rain: " + new String[]{"Off", "Light", "Heavy"}[save.rain], W / 2, y, bw, bh)) { save.rain = (save.rain + 1) % 3; applySettings(); }
        y -= gap;
        if (button("Glow effects: " + (save.effects ? "On" : "Off"), W / 2, y, bw, bh)) { save.effects = !save.effects; applySettings(); }
        y -= gap;
        if (button("Speed blur: " + (save.blur ? "On" : "Off"), W / 2, y, bw, bh)) save.blur = !save.blur;
        y -= gap;
        if (button("Camera: " + (save.cockpit ? "Cockpit" : "Chase"), W / 2, y, bw, bh)) save.cockpit = !save.cockpit;
        y -= gap;
        if (button("Fullscreen: " + (save.fullscreen ? "On" : "Off"), W / 2, y, bw, bh)) {
            save.fullscreen = !save.fullscreen;
            try {
                if (save.fullscreen) Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
                else Gdx.graphics.setWindowedMode(1280, 720);
            } catch (Throwable ignored) {}
        }
        y -= gap;
        if (button("Show FPS: " + (save.showFps ? "On" : "Off"), W / 2, y, bw, bh)) save.showFps = !save.showFps;
        y -= gap + 10;
        if (button("Back", W / 2, y, 240, bh) || Gdx.input.isKeyJustPressed(Keys.ESCAPE)) { save.flush(); scr = settingsBack; }
    }

    void pauseMenu() {
        float W = W(), H = H();
        panel(0, 0, W, H, 0.55f);
        sb.begin();
        center(f46, "PAUSED", W / 2, H / 2 + 150, PINK);
        sb.end();
        if (button("Resume", W / 2, H / 2 + 40, 320, 58)) scr = Scr.PLAY;
        if (button("Settings", W / 2, H / 2 - 30, 320, 58)) { settingsBack = Scr.PAUSE; scr = Scr.SETTINGS; }
        if (button("Quit to Title", W / 2, H / 2 - 100, 320, 58)) startAttract();
    }

    void results() {
        float W = W(), H = H();
        panel(0, 0, W, H, 0.6f);
        sb.begin();
        City c = city;
        if (c.mode == City.FREE) center(f46, "THANKS FOR FLYING", W / 2, H - 140, CYAN);
        else {
            String head; Color hc;
            if (c.mode == City.SHIFT) { head = c.towed ? "TOWED" : "SHIFT OVER"; hc = c.towed ? RED : AMBER; }
            else if (c.mode == City.CHASE) { head = c.won ? "TARGET DOWN" : c.escaped ? "HE GOT AWAY" : "SHOT DOWN"; hc = c.won ? GREEN : RED; }
            else { head = "SHOT DOWN ON WAVE " + c.wave; hc = RED; }
            center(f46, head, W / 2, H - 100, hc);
            center(f110, (c.mode == City.SHIFT ? "$" : "") + c.credits, W / 2, H - 160, GREEN);
            if (newBest) center(f26, "New best!", W / 2, H - 300, PINK);
            Array<String> lines = new Array<>();
            if (c.mode == City.SHIFT) {
                lines.add("Fares delivered: " + c.fares); lines.add("Late drop-offs: " + c.lateFares);
                lines.add("Fares that gave up: " + c.lost); lines.add("Crashes: " + c.crashes);
                lines.add("Best ever: $" + save.best);
            } else {
                lines.add("Kills: " + c.kills); lines.add("Near misses: " + c.nearMisses);
                lines.add("Time: " + (int) c.clock / 60 + ":" + String.format("%02d", (int) c.clock % 60));
                if (c.mode == City.DOGFIGHT) lines.add("Best dogfight: " + save.bestDogfight); else lines.add("Best chase: " + save.bestChase);
            }
            float y = H - 350;
            for (String l : lines) { center(f26, l, W / 2, y, Color.WHITE); y -= 36; }
        }
        sb.end();
        if (button("Again", W / 2 - 180, 80, 320, 58) || Gdx.input.isKeyJustPressed(Keys.ENTER)) { startRun(city.mode); return; }
        if (button("Title", W / 2 + 180, 80, 320, 58)) startAttract();
    }

    /** Project a world point into UI coords; false if it's behind the camera. */
    boolean toScreen(float x, float y, float z, Vector3 out) {
        out.set(x, y, z);
        if (tmp2.set(out).sub(cam.position).dot(cam.direction) <= 0) return false;
        cam.project(out);
        out.x = out.x / Gdx.graphics.getWidth() * W();
        out.y = out.y / Gdx.graphics.getHeight() * H();
        return true;
    }

    final Vector3 sv = new Vector3();

    void hud() {
        float W = W(), H = H();
        City c = city;
        boolean combat = c.combat() || c.mode == City.FREE;
        float spd = c.speed();

        // speed streaks from the screen edges
        float streak = MathUtils.clamp((spd - 55) / 60f, 0, 1) + (c.boosting ? 0.4f : 0);
        if (streak > 0 && save.blur) {
            sr.begin(ShapeRenderer.ShapeType.Line);
            for (int i = 0; i < streaks.length; i += 3) {
                streaks[i + 1] += Gdx.graphics.getDeltaTime() * streaks[i + 2] * (1.5f + streak * 2);
                if (streaks[i + 1] > 1) { streaks[i + 1] -= 1; streaks[i] = MathUtils.random(MathUtils.PI2); }
                float a = streaks[i], r0 = 0.35f + streaks[i + 1] * 0.75f, r1 = r0 + 0.08f + streak * 0.1f;
                float cx = W / 2, cy = H / 2, sx = W * 0.6f, sy = H * 0.6f;
                sr.setColor(0.75f, 0.85f, 1f, Math.min(0.5f, streak * 0.35f) * streaks[i + 1]);
                sr.line(cx + MathUtils.cos(a) * r0 * sx, cy + MathUtils.sin(a) * r0 * sy, cx + MathUtils.cos(a) * r1 * sx, cy + MathUtils.sin(a) * r1 * sy);
            }
            sr.end();
        }

        // hurt vignette
        if (hurtFlash > 0) {
            sr.begin(ShapeRenderer.ShapeType.Filled);
            float a = Math.min(0.5f, hurtFlash * 0.5f);
            Color clear = new Color(1, 0, 0, 0), red = new Color(1, 0.05f, 0.05f, a);
            float t = 90;
            sr.rect(0, 0, W, t, red, red, clear, clear);
            sr.rect(0, H - t, W, t, clear, clear, red, red);
            sr.rect(0, 0, t, H, red, clear, clear, red);
            sr.rect(W - t, 0, t, H, clear, red, red, clear);
            sr.end();
        }

        // panels and bars
        sr.begin(ShapeRenderer.ShapeType.Filled);
        sr.setColor(0.03f, 0.02f, 0.06f, 0.6f);
        sr.rect(14, H - 118, 250, 104);
        sr.rect(W - 284, H - (combat ? 154 : 98), 270, combat ? 140 : 84);
        sr.rect(14, 14, 230, 74);
        if (subT > 0 && sub.length() > 0) { gl.setText(f26, sub); sr.rect(W / 2 - gl.width / 2 - 18, 96 + 70, gl.width + 36, 46); }
        if (c.mode != City.FREE) sr.rect(W / 2 - 260, H - 108, 520, 94);
        bar(W - 270, H - 52, 240, 14, c.hull / 100f, c.hull > 35 ? GREEN : RED);
        bar(W - 270, H - 90, 240, 14, c.boost, CYAN);
        if (combat) {
            bar(W - 270, H - 124, 240, 10, c.heat / 100f, c.overheated ? RED : AMBER);
            for (int i = 0; i < City.ROCKETS_MAX; i++) {
                sr.setColor(i < c.rocketsLeft ? PINK : new Color(0.25f, 0.2f, 0.3f, 1));
                sr.rect(W - 270 + i * 22, H - 146, 16, 12);
            }
            if (c.rocketsLeft < City.ROCKETS_MAX) bar(W - 270 + City.ROCKETS_MAX * 22, H - 146, 60, 12, c.reloadT / City.ROCKET_RELOAD, PINK);
        }
        City.Pad p = c.targetPad();
        if (p != null) {
            float diff = City.wrap((float) Math.atan2(p.x - c.x, p.z - c.z) - c.yaw);
            arrow(W / 2, H - 90, diff, c.fareState == 1 ? CYAN : AMBER);
            float hd = (float) Math.hypot(p.x - c.x, p.z - c.z);
            if (hd < City.PAD_R * 2.5f && c.landHold > 0) bar(W / 2 - 100, H / 2 - 120, 200, 12, c.landHold / City.LAND_HOLD, GREEN);
        }
        if (c.mode == City.CHASE && c.runner != null && c.runner.alive) {
            float diff = City.wrap((float) Math.atan2(c.runner.x - c.x, c.runner.z - c.z) - c.yaw);
            arrow(W / 2, H - 90, diff, PINK);
            bar(W / 2 - 200, H - 72, 400, 10, c.runner.hp / City.ENEMY_HP[City.RUNNER], PINK);
            if (c.escapeT > 0) bar(W / 2 - 200, H - 104, 400, 8, c.escapeT / City.CHASE_ESCAPE_TIME, RED);
        }
        radarShapes(W / 2, 90, 70);
        sr.end();

        // markers in the world: crosshair, enemies, pads
        sr.begin(ShapeRenderer.ShapeType.Line);
        if (combat && !save.cockpit) {
            float fx = MathUtils.sin(c.yaw), fz = MathUtils.cos(c.yaw);
            if (toScreen(c.x + fx * 90, c.y + c.vy * 0.4f, c.z + fz * 90, sv)) {
                sr.setColor(c.overheated ? RED : Color.WHITE);
                sr.circle(sv.x, sv.y, 14, 20);
                sr.line(sv.x - 22, sv.y, sv.x - 8, sv.y); sr.line(sv.x + 8, sv.y, sv.x + 22, sv.y);
                sr.line(sv.x, sv.y - 22, sv.x, sv.y - 8); sr.line(sv.x, sv.y + 8, sv.x, sv.y + 22);
            }
        }
        for (City.Enemy e : c.enemies) {
            if (!e.alive || !toScreen(e.x, e.y, e.z, sv)) continue;
            float d = City.dist(e.x, e.y, e.z, c.x, c.y, c.z);
            float s = MathUtils.clamp(900 / Math.max(d, 1) * (City.ENEMY_R[e.type] / 2f), 12, 70);
            boolean locked = e == c.lock;
            sr.setColor(e.type == City.RUNNER ? PINK : locked ? PINK : RED);
            float l = s * 0.4f;
            sr.line(sv.x - s, sv.y - s, sv.x - s + l, sv.y - s); sr.line(sv.x - s, sv.y - s, sv.x - s, sv.y - s + l);
            sr.line(sv.x + s, sv.y - s, sv.x + s - l, sv.y - s); sr.line(sv.x + s, sv.y - s, sv.x + s, sv.y - s + l);
            sr.line(sv.x - s, sv.y + s, sv.x - s + l, sv.y + s); sr.line(sv.x - s, sv.y + s, sv.x - s, sv.y + s - l);
            sr.line(sv.x + s, sv.y + s, sv.x + s - l, sv.y + s); sr.line(sv.x + s, sv.y + s, sv.x + s, sv.y + s - l);
            if (locked) {
                float r = s + 6 + MathUtils.sin(time * 10) * 3;
                sr.line(sv.x, sv.y + r, sv.x + r, sv.y); sr.line(sv.x + r, sv.y, sv.x, sv.y - r);
                sr.line(sv.x, sv.y - r, sv.x - r, sv.y); sr.line(sv.x - r, sv.y, sv.x, sv.y + r);
            }
        }
        if (p != null && toScreen(p.x, p.y + 4, p.z, sv)) {
            sr.setColor(c.fareState == 1 ? CYAN : AMBER);
            float s = 14;
            sr.line(sv.x, sv.y + s, sv.x + s, sv.y); sr.line(sv.x + s, sv.y, sv.x, sv.y - s);
            sr.line(sv.x, sv.y - s, sv.x - s, sv.y); sr.line(sv.x - s, sv.y, sv.x, sv.y + s);
        }
        sr.setColor(0.4f, 0.9f, 1f, 0.5f);
        sr.circle(W / 2, 90, 70, 40);
        sr.end();

        sb.begin();
        if (c.mode == City.FREE) {
            f46.setColor(CYAN); f46.draw(sb, "FREE FLY", 28, H - 30);
            f18.setColor(Color.LIGHT_GRAY); f18.draw(sb, "Esc for menu", 30, H - 90);
        } else if (c.mode == City.SHIFT) {
            f46.setColor(GREEN); f46.draw(sb, "$" + c.credits, 28, H - 26);
            int left = Math.max(0, (int) Math.ceil(City.SHIFT_LEN - c.clock));
            f26.setColor(left < 30 ? RED : Color.WHITE);
            f26.draw(sb, String.format("Shift %d:%02d", left / 60, left % 60), 30, H - 76);
            f18.setColor(Color.LIGHT_GRAY); f18.draw(sb, c.fares + " fares", 180, H - 80);
        } else {
            f46.setColor(GREEN); f46.draw(sb, "" + c.credits, 28, H - 26);
            f26.setColor(Color.WHITE);
            f26.draw(sb, c.mode == City.DOGFIGHT ? "Wave " + c.wave : String.format("%d:%02d", (int) c.clock / 60, (int) c.clock % 60), 30, H - 76);
            f18.setColor(Color.LIGHT_GRAY); f18.draw(sb, c.kills + " kills", 170, H - 80);
        }
        f18.setColor(Color.WHITE);
        f18.draw(sb, "HULL", W - 270, H - 20);
        f18.draw(sb, "BOOST", W - 270, H - 58);
        if (combat) {
            f18.setColor(c.overheated ? RED : Color.WHITE);
            f18.draw(sb, c.overheated ? "GUNS OVERHEATED" : "GUNS   ROCKETS", W - 270, H - 96);
            f18.setColor(Color.WHITE);
        }
        f26.setColor(Color.WHITE); f26.draw(sb, Math.round(spd * 3.6f) + " km/h", 28, 78);
        f18.setColor(Color.LIGHT_GRAY); f18.draw(sb, "ALT " + Math.round(c.y) + " m", 30, 40);

        if (c.mode == City.SHIFT) shiftText(W, H, p);
        else if (c.mode == City.DOGFIGHT) {
            int alive = 0;
            for (City.Enemy e : c.enemies) if (e.alive) alive++;
            center(f26, c.inWave ? "WAVE " + c.wave + "  -  " + alive + " hostile" + (alive == 1 ? "" : "s") : "Next wave incoming...", W / 2, H - 26, RED);
            center(f18, "Score " + c.credits + "    Near misses " + c.nearMisses, W / 2, H - 60, Color.LIGHT_GRAY);
        } else if (c.mode == City.CHASE && c.runner != null) {
            int d = Math.round(City.dist(c.runner.x, c.runner.y, c.runner.z, c.x, c.y, c.z));
            int dy = Math.round(c.runner.y - c.y);
            center(f26, "TARGET  " + d + " m  (" + (Math.abs(dy) < 6 ? "level" : dy > 0 ? "up " + dy : "down " + (-dy)) + ")", W / 2, H - 26, PINK);
            if (c.escapeT > 0) center(f18, "LOSING HIM  " + String.format("%.1f", City.CHASE_ESCAPE_TIME - c.escapeT) + " s", W / 2, H - 80 + 6, RED);
        }
        if (p != null) {
            float hd = (float) Math.hypot(p.x - c.x, p.z - c.z);
            if (hd < City.PAD_R * 2.5f) center(f26, spd > City.LAND_SPEED ? "Slow down to land" : c.y - p.y > City.LAND_H ? "Lower..." : "Hold it...", W / 2, H / 2 - 80, GREEN);
            if (toScreen(p.x, p.y + 4, p.z, sv)) center(f18, Math.round(tmp.set(p.x, p.y, p.z).dst(c.x, c.y, c.z)) + " m", sv.x, sv.y - 22, c.fareState == 1 ? CYAN : AMBER);
        }
        if (c.lock != null && toScreen(c.lock.x, c.lock.y, c.lock.z, sv)) center(f18, c.rocketsLeft > 0 ? "LOCK" : "NO ROCKETS", sv.x, sv.y - 30, PINK);
        if (incoming() && (time % 0.5f) < 0.3f) center(f46, "MISSILE", W / 2, H / 2 + 200, RED);
        if (nearT > 0) center(f26, "NEAR MISS" + (c.combat() ? "  +10" : ""), W / 2, H / 2 + 120, new Color(0.7f, 0.95f, 1f, Math.min(1, nearT * 2)));

        if (bannerT > 0) center(f46, banner, W / 2, H / 2 + 170, new Color(bannerCol.r, bannerCol.g, bannerCol.b, Math.min(1, bannerT * 2)));
        if (subT > 0 && sub.length() > 0) center(f26, sub, W / 2, 130 + 70, new Color(1, 1, 1, Math.min(1, subT * 2)));
        for (Floater f : floaters) {
            if (!toScreen(f.x, f.y, f.z, sv)) continue;
            center(f26, f.s, sv.x, sv.y, new Color(f.c.r, f.c.g, f.c.b, Math.min(1, f.t)));
        }
        if (playTime < 9 && scr == Scr.PLAY)
            center(f18, "W/S throttle  A/D turn  Space up  Shift down  E boost  J/LMB guns  K/RMB rockets  V view", W / 2, 176 - 10 + 70 + 30, Color.LIGHT_GRAY);
        if (autoplay) center(f18, "AUTOPILOT", W - 80, 30, PINK);
        sb.end();
    }

    void shiftText(float W, float H, City.Pad p) {
        City c = city;
        String line, line2 = "";
        Color lc = Color.WHITE;
        if (p == null) { line = c.over ? "Off duty" : "Waiting for dispatch..."; lc = Color.LIGHT_GRAY; }
        else {
            int dist = Math.round((float) Math.hypot(p.x - c.x, p.z - c.z));
            int dy = Math.round(p.y - c.y);
            String vert = Math.abs(dy) < 6 ? "level" : dy > 0 ? "up " + dy + " m" : "down " + (-dy) + " m";
            if (c.fareState == 1) {
                line = "PICK UP  " + dist + " m  (" + vert + ")"; lc = CYAN;
                int w = (int) Math.ceil(c.fareWait);
                line2 = "They'll wait " + w / 60 + ":" + String.format("%02d", w % 60);
            } else {
                line = "DROP OFF  " + dist + " m  (" + vert + ")"; lc = AMBER;
                int t = (int) Math.ceil(c.fareTimer);
                String mood = c.comfort > 0.8f ? "calm" : c.comfort > 0.4f ? "shaken" : "furious";
                line2 = (c.fareTimer > 0 ? "Tip clock " + t / 60 + ":" + String.format("%02d", t % 60) : "LATE") + "   Passenger: " + mood;
            }
        }
        center(f26, line, W / 2, H - 26, lc);
        if (line2.length() > 0) center(f18, line2, W / 2, H - 60, c.fareTimer < 5 && c.fareState == 2 ? RED : Color.LIGHT_GRAY);
    }

    /** Filled shapes for the radar: enemies, runner, mines, the fare pad. Range 400 m, nose up. */
    void radarShapes(float cx, float cy, float r) {
        City c = city;
        sr.setColor(0.03f, 0.05f, 0.08f, 0.55f);
        sr.circle(cx, cy, r, 40);
        float range = 400, cs = MathUtils.cos(c.yaw), sn = MathUtils.sin(c.yaw);
        for (City.Enemy e : c.enemies) if (e.alive) dot(cx, cy, r, e.x - c.x, e.z - c.z, range, cs, sn, e.type == City.RUNNER ? PINK : RED, e.type == City.GUNSHIP ? 5 : 3.5f);
        for (City.Rocket rk : c.rockets) if (rk.enemy) dot(cx, cy, r, rk.x - c.x, rk.z - c.z, range, cs, sn, AMBER, 2.5f);
        City.Pad p = c.targetPad();
        if (p != null) dot(cx, cy, r, p.x - c.x, p.z - c.z, range, cs, sn, c.fareState == 1 ? CYAN : AMBER, 4);
        sr.setColor(Color.WHITE);
        sr.triangle(cx, cy + 6, cx - 4, cy - 4, cx + 4, cy - 4);
    }

    void dot(float cx, float cy, float r, float dx, float dz, float range, float cs, float sn, Color col, float size) {
        // forward points up the screen, the car's right points right
        float fwd = dx * sn + dz * cs, rgt = -dx * cs + dz * sn;
        float px = rgt / range * r, py = fwd / range * r;
        float l = (float) Math.sqrt(px * px + py * py);
        if (l > r - 4) { px *= (r - 4) / l; py *= (r - 4) / l; }
        sr.setColor(col);
        sr.circle(cx + px, cy + py, size, 10);
    }

    void arrow(float ax, float ay, float diff, Color col) {
        float r = 16, a = diff + MathUtils.PI / 2;
        float tipX = ax + MathUtils.cos(a) * r, tipY = ay + MathUtils.sin(a) * r;
        float l = a + 2.5f, rr = a - 2.5f;
        sr.setColor(col);
        sr.triangle(tipX, tipY, ax + MathUtils.cos(l) * r * 0.8f, ay + MathUtils.sin(l) * r * 0.8f,
                ax + MathUtils.cos(rr) * r * 0.8f, ay + MathUtils.sin(rr) * r * 0.8f);
    }

    void bar(float x, float y, float w, float h, float v, Color c) {
        sr.setColor(0.15f, 0.12f, 0.2f, 0.9f);
        sr.rect(x, y, w, h);
        sr.setColor(c);
        sr.rect(x, y, w * MathUtils.clamp(v, 0, 1), h);
    }

    @Override
    public void resize(int width, int height) { uiVp.update(width, height, true); }

    @Override
    public void dispose() {
        save.flush();
        batch.dispose(); sb.dispose(); sr.dispose(); sr3.dispose();
        f18.dispose(); f26.dispose(); f46.dispose(); f110.dispose();
        art.dispose(); sfx.dispose(); post.dispose(); lights.dispose();
    }
}
