package com.saedarm.dgan;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Headless rules for Dog Fight at Night. No gdx imports: it never draws or plays sound.
 * Things that happen are appended to {@link #events}; the screen drains them.
 *
 * Coordinates: y is up. The city spans 0..SPAN on x and z. Streets run along
 * every multiple of PITCH; blocks of towers sit between them.
 * Car forward is (sin yaw, 0, cos yaw); right is (-cos yaw, 0, sin yaw).
 *
 * Modes: SHIFT (taxi fares), FREE (no damage, no goals), CHASE (shoot down a
 * runner before it escapes), DOGFIGHT (waves of drones and gunships).
 */
public class City {
    public static final float DT = 1 / 60f;
    public static final int SHIFT = 0, FREE = 1, CHASE = 2, DOGFIGHT = 3;

    // ---- layout ----
    public static final int N = 12;              // blocks per side
    public static final float PITCH = 90;        // street to street
    public static final float STREET = 26;       // street width
    public static final float BLOCK = PITCH - STREET;
    public static final float SPAN = N * PITCH;
    public static final float EDGE = 200;        // how far past the city you can fly
    public static final float CEILING = 780;
    public static final float LANE_LOW = 30, LANE_STEP = 20;
    public static final int LANE_LEVELS = 16;    // x-lanes on even levels, z-lanes on odd, so they never cross

    // ---- car feel ----
    public static final float ACCEL = 55, BOOST_MULT = 1.9f;
    public static final float DRAG = 0.85f, SIDE_DRAG = 3.5f;
    public static final float TURN_RATE = 1.9f;
    public static final float LIFT = 45, VDRAG = 2.2f;
    public static final float CAR_R = 2.2f, TRAFFIC_R = 2.2f;
    public static final float BOOST_DRAIN = 0.33f, BOOST_REGEN = 0.12f;

    // ---- damage ----
    public static final float CRASH_MIN = 7f;
    public static final float CRASH_DMG = 0.9f;
    public static final float TRAFFIC_HIT_BONUS = 6f;
    public static final float COMFORT_PER_CRASH = 0.25f;
    public static final float NEAR_MISS_SPEED = 40, NEAR_MISS_GAP = 2.5f;

    // ---- weapons ----
    public static final float GUN_RATE = 0.075f, GUN_SPEED = 280, GUN_LIFE = 1.1f, GUN_DMG = 7;
    public static final float GUN_HEAT = 5.5f, HEAT_COOL = 38, OVERHEAT_LOCK = 1.6f;
    public static final float AIM_CONE = 0.2f, AIM_RANGE = 320;           // guns auto-aim inside this
    public static final int ROCKETS_MAX = 4;
    public static final float ROCKET_RELOAD = 2.2f, ROCKET_SPEED = 120, ROCKET_MAX_SPEED = 210;
    public static final float ROCKET_TURN = 2.6f, ROCKET_LIFE = 4, ROCKET_DMG = 70, ROCKET_SPLASH = 12;
    public static final float LOCK_CONE = 0.35f, LOCK_RANGE = 420;

    // ---- enemies ----
    public static final int DRONE = 0, GUNSHIP = 1, RUNNER = 2;
    public static final float[] ENEMY_HP = {30, 170, 420};
    public static final float RUNNER_GUN_ARMOR = 0.5f; // runner takes half damage from guns
    public static final float[] ENEMY_R = {1.8f, 4f, 2.2f};
    public static final int[] ENEMY_SCORE = {100, 300, 0};
    public static final float DRONE_SPEED = 68, GUNSHIP_SPEED = 40;
    public static final float ENEMY_GUN_SPEED = 170, ENEMY_GUN_DMG = 1.5f, ENEMY_ROCKET_DMG = 18, ENEMY_ROCKET_TURN = 1.3f;
    public static final float MINE_DMG = 22;
    public static final float CHASE_ESCAPE_DIST = 450, CHASE_ESCAPE_TIME = 8;

    // ---- fares ----
    public static final float SHIFT_LEN = 300;
    public static final float PAD_R = 9, LAND_H = 7, LAND_SPEED = 12, LAND_HOLD = 0.6f;
    public static final float PICKUP_WAIT = 75;
    public static final float FARE_SPEED = 36, FARE_SLACK = 18;
    public static final float BASE_FARE = 15, PER_METER = 0.06f, TIP_MAX = 0.9f;

    // ---- event types ----
    public static final int E_PICKUP = 1, E_DROPOFF = 2, E_CRASH = 3, E_SCRAPE = 4, E_HONK = 5,
            E_FARE_NEW = 6, E_FARE_LOST = 7, E_LATE = 8, E_TOWED = 9, E_BOOST = 10, E_SHIFT_END = 11,
            E_GUN = 12, E_ROCKET = 13, E_EXPLODE = 14, E_HIT = 15, E_KILL = 16, E_PLAYER_HIT = 17,
            E_IMPACT = 18, E_NEAR_MISS = 19, E_WHOOSH = 20, E_WAVE = 21, E_WAVE_CLEAR = 22,
            E_TARGET_DOWN = 23, E_ESCAPED = 24, E_ENEMY_GUN = 25, E_ENEMY_ROCKET = 26, E_MINE = 27,
            E_OVERHEAT = 28, E_ESCORTS = 29;

    /** Solid box. kind 0 tower (y0 = 0), 1 skybridge, 2 antenna, 3 sign, 4 platform. */
    public static class Box {
        public float x0, y0, z0, x1, y1, z1;
        public int kind, neon, sign = -1, tex, pad = -1;
    }
    public static class Pad { public float x, y, z; public int building; }
    public static class Traffic { public float x, y, z, speed, cd; public int axis; }
    public static class Event { public int type, a; public float x, y, z; }
    public static class Shot { public float x, y, z, vx, vy, vz, life, dmg; public boolean enemy; }
    public static class Rocket {
        public float x, y, z, dx, dy, dz, speed, life; public boolean enemy; public Enemy target;
    }
    public static class Enemy {
        public int type, state;
        public float x, y, z, vx, vy, vz, yaw, hp, cool, cool2, stateT, orbit, hitFlash;
        public boolean alive = true;
    }
    public static class Mine { public float x, y, z, life; }
    public static class Input {
        public float throttle, turn, lift; public boolean boost, fire, rocket;
        public void clear() { throttle = turn = lift = 0; boost = fire = rocket = false; }
    }

    public final List<Box> towers = new ArrayList<>();
    public final List<Box> greebles = new ArrayList<>();
    public final List<Pad> pads = new ArrayList<>();
    public final List<Traffic> traffic = new ArrayList<>();
    public final List<Event> events = new ArrayList<>();
    public final List<Shot> shots = new ArrayList<>();
    public final List<Rocket> rockets = new ArrayList<>();
    public final List<Enemy> enemies = new ArrayList<>();
    public final List<Mine> mines = new ArrayList<>();
    private static final int G = N + 1;
    @SuppressWarnings("unchecked")
    private final List<Box>[] grid = new List[G * G];
    public final Random rng;
    public final long seed;
    public final int mode;

    // ---- car ----
    public float x, y, z, vx, vy, vz, yaw;
    public float hull = 100, boost = 1;
    public boolean boosting;

    // ---- weapons state ----
    public float heat, gunCd, overT, reloadT;
    public boolean overheated;
    public int rocketsLeft = ROCKETS_MAX, gunSide = 1;
    public Enemy lock;

    // ---- run ----
    public float clock;
    public boolean over, towed, won, escaped;
    public int credits, fares, lateFares, lost, crashes, kills, nearMisses;
    public int lastPay, lastTip;
    private float nearCd, scrapeCd, impactCd, hitCd;

    // ---- fare ----
    public int fareState;
    public int pickPad = -1, dropPad = -1, quip;
    public float fareTimer, fareLimit, fareWait, comfort, landHold, fareGap = 2;
    public boolean lateFlag;

    // ---- dogfight ----
    public int wave;
    public float waveBreak = 2.5f;
    public boolean inWave;

    // ---- chase ----
    public Enemy runner;
    public final List<float[]> path = new ArrayList<>(); // waypoints x,y,z
    public float pathS, escapeT, mineCd, escortT = 25;
    private int pathI, pathGi, pathGj, pathDir;

    public City(long seed, int mode) {
        this.seed = seed;
        this.mode = mode;
        rng = new Random(seed);
        for (int i = 0; i < grid.length; i++) grid[i] = new ArrayList<>();
        generate();
        x = 6 * PITCH; z = 3 * PITCH; y = 70; yaw = 0;
        if (mode == CHASE) startChase();
    }

    public boolean freeFly() { return mode == FREE; }
    public boolean combat() { return mode == CHASE || mode == DOGFIGHT; }

    // ------------------------------------------------------------------ generation
    private void generate() {
        float mid = SPAN / 2;
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) {
            float bx = i * PITCH + STREET / 2, bz = j * PITCH + STREET / 2;
            float cx = bx + BLOCK / 2, cz = bz + BLOCK / 2;
            float d = (float) Math.hypot(cx - mid, cz - mid) / mid;
            float downtown = (float) Math.exp(-d * d * 3f);
            if (rng.nextFloat() < 0.4f + downtown * 0.3f) {
                addTower(bx + 3, bz + 3, bx + BLOCK - 3, bz + BLOCK - 3, downtown);
            } else {
                float half = (BLOCK - 5) / 2;
                for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                    if (rng.nextFloat() < 0.1f) continue;
                    float x0 = bx + a * (half + 5), z0 = bz + b * (half + 5);
                    addTower(x0, z0, x0 + half, z0 + half, downtown * 0.85f);
                }
            }
        }
        addGreebles();
        addTraffic();
    }

    private void addTower(float x0, float z0, float x1, float z1, float downtown) {
        Box b = new Box();
        b.x0 = x0; b.z0 = z0; b.x1 = x1; b.z1 = z1; b.y0 = 0;
        float h = 40 + rng.nextFloat() * 90 + 520 * downtown * (0.45f + rng.nextFloat() * 0.6f);
        if (rng.nextFloat() < 0.12f) h *= 0.5f;
        b.y1 = Math.max(24, Math.min(720, h));
        b.neon = rng.nextInt(5);
        b.sign = rng.nextFloat() < 0.6f ? rng.nextInt(4) : -1;
        b.tex = rng.nextInt(3);
        if (b.y1 > 45 && rng.nextFloat() < 0.4f) {
            Pad p = new Pad();
            p.x = (x0 + x1) / 2; p.z = (z0 + z1) / 2; p.y = b.y1; p.building = towers.size();
            b.pad = pads.size();
            pads.add(p);
        }
        towers.add(b);
        insert(b);
    }

    private Box box(int kind, float x0, float y0, float z0, float x1, float y1, float z1) {
        Box b = new Box();
        b.kind = kind; b.x0 = x0; b.y0 = y0; b.z0 = z0; b.x1 = x1; b.y1 = y1; b.z1 = z1;
        b.neon = rng.nextInt(5);
        greebles.add(b);
        insert(b);
        return b;
    }

    /** Skybridges across streets, antennas, signs and platforms sticking out: the stuff that whips past. */
    private void addGreebles() {
        // skybridges: across a street between two blocks, only where both sides are tall enough
        for (int s = 1; s < N; s++) for (int j = 0; j < N; j++) for (int axis = 0; axis < 2; axis++) {
            if (rng.nextFloat() > 0.45f) continue;
            float line = s * PITCH, mid = j * PITCH + PITCH / 2 + (rng.nextFloat() - 0.5f) * 30;
            float ax = axis == 0 ? line - STREET / 2 - 3 : mid, az = axis == 0 ? mid : line - STREET / 2 - 3;
            float bx = axis == 0 ? line + STREET / 2 + 3 : mid, bz = axis == 0 ? mid : line + STREET / 2 + 3;
            float top = Math.min(roofAt(ax, az, 0), roofAt(bx, bz, 0)) - 8;
            if (top < 35) continue;
            float yb = 20 + rng.nextFloat() * (top - 20);
            float w = 4 + rng.nextFloat() * 4, th = 3 + rng.nextFloat() * 2;
            if (axis == 0) box(1, line - STREET / 2 - 1, yb, mid - w / 2, line + STREET / 2 + 1, yb + th, mid + w / 2);
            else box(1, mid - w / 2, yb, line - STREET / 2 - 1, mid + w / 2, yb + th, line + STREET / 2 + 1);
        }
        for (Box t : new ArrayList<>(towers)) {
            float h = t.y1;
            // antennas on tall roofs
            if (h > 140 && rng.nextFloat() < 0.55f) {
                float ax = t.x0 + 3 + rng.nextFloat() * (t.x1 - t.x0 - 6), az = t.z0 + 3 + rng.nextFloat() * (t.z1 - t.z0 - 6);
                float ah = 20 + rng.nextFloat() * 50;
                box(2, ax - 0.7f, h, az - 0.7f, ax + 0.7f, h + ah, az + 0.7f);
            }
            // signs sticking out into the street
            int signs = h > 80 ? 1 + rng.nextInt(3) : 0;
            for (int k = 0; k < signs; k++) {
                int f = rng.nextInt(4);
                float sh = 10 + rng.nextFloat() * 14, sy = 12 + rng.nextFloat() * Math.max(1, h - sh - 20);
                float out = 6 + rng.nextFloat() * 2;
                float along = 0.15f + rng.nextFloat() * 0.7f;
                Box b;
                if (f == 0) { float sx = t.x0 + (t.x1 - t.x0) * along; b = box(3, sx - 0.4f, sy, t.z1, sx + 0.4f, sy + sh, t.z1 + out); }
                else if (f == 1) { float sx = t.x0 + (t.x1 - t.x0) * along; b = box(3, sx - 0.4f, sy, t.z0 - out, sx + 0.4f, sy + sh, t.z0); }
                else if (f == 2) { float sz = t.z0 + (t.z1 - t.z0) * along; b = box(3, t.x1, sy, sz - 0.4f, t.x1 + out, sy + sh, sz + 0.4f); }
                else { float sz = t.z0 + (t.z1 - t.z0) * along; b = box(3, t.x0 - out, sy, sz - 0.4f, t.x0, sy + sh, sz + 0.4f); }
                b.sign = rng.nextInt(4);
            }
            // landing platforms jutting out
            if (h > 100 && rng.nextFloat() < 0.35f) {
                int f = rng.nextInt(4);
                float py = 25 + rng.nextFloat() * (h - 45), out = 7, w = 12;
                float cx = (t.x0 + t.x1) / 2, cz = (t.z0 + t.z1) / 2;
                if (f == 0) box(4, cx - w / 2, py, t.z1, cx + w / 2, py + 1.2f, t.z1 + out);
                else if (f == 1) box(4, cx - w / 2, py, t.z0 - out, cx + w / 2, py + 1.2f, t.z0);
                else if (f == 2) box(4, t.x1, py, cz - w / 2, t.x1 + out, py + 1.2f, cz + w / 2);
                else box(4, t.x0 - out, py, cz - w / 2, t.x0, py + 1.2f, cz + w / 2);
            }
        }
    }

    /** Rivers of traffic: stacked lanes, x-lanes on even levels, z-lanes on odd, cars in evenly spaced streams. */
    private void addTraffic() {
        float lo = -EDGE, hi = SPAN + EDGE;
        for (int axis = 0; axis < 2; axis++) {
            for (int s = 0; s <= N; s++) {
                float line = s * PITCH;
                for (int lv = axis; lv < LANE_LEVELS; lv += 2) {
                    if (rng.nextFloat() < 0.4f) continue;
                    float alt = LANE_LOW + lv * LANE_STEP;
                    for (int dir = -1; dir <= 1; dir += 2) {
                        int cars = 5 + rng.nextInt(5);
                        float speed = dir * (26 + rng.nextFloat() * 18);
                        float gap = (hi - lo) / cars, start = rng.nextFloat() * gap;
                        for (int k = 0; k < cars; k++) {
                            Traffic t = new Traffic();
                            t.axis = axis;
                            t.speed = speed;
                            t.y = alt;
                            float along = lo + start + k * gap + (rng.nextFloat() - 0.5f) * gap * 0.3f;
                            float off = line + dir * 4;
                            if (axis == 0) { t.x = along; t.z = off; } else { t.z = along; t.x = off; }
                            traffic.add(t);
                        }
                    }
                }
            }
        }
    }

    private void insert(Box b) {
        int i0 = cell(b.x0), i1 = cell(b.x1), j0 = cell(b.z0), j1 = cell(b.z1);
        for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) grid[i * G + j].add(b);
    }

    private static int cell(float v) {
        int c = (int) Math.floor(v / PITCH);
        return c < 0 ? 0 : c >= G ? G - 1 : c;
    }

    /** Highest solid top touching (x,z) widened by margin m; 0 over open streets. */
    public float roofAt(float px, float pz, float m) {
        float best = 0;
        int ci = cell(px), cj = cell(pz);
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) {
            if (i < 0 || j < 0 || i >= G || j >= G) continue;
            for (Box b : grid[i * G + j])
                if (px > b.x0 - m && px < b.x1 + m && pz > b.z0 - m && pz < b.z1 + m && b.y1 > best) best = b.y1;
        }
        return best;
    }

    /** True when the point is inside any solid (widened by m). */
    public boolean solidAt(float px, float py, float pz, float m) {
        if (py < 0) return true;
        int ci = cell(px), cj = cell(pz);
        for (Box b : grid[ci * G + cj])
            if (px > b.x0 - m && px < b.x1 + m && pz > b.z0 - m && pz < b.z1 + m && py > b.y0 - m && py < b.y1 + m) return true;
        return false;
    }

    /** Clear line between two points (samples every 8 m). */
    public boolean los(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        int n = (int) (d / 8);
        for (int k = 1; k < n; k++) {
            float f = k / (float) n;
            if (solidAt(ax + dx * f, ay + dy * f, az + dz * f, 0)) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ tick
    public void tick(Input in) {
        if (over) return;
        clock += DT;
        if (nearCd > 0) nearCd -= DT;
        if (scrapeCd > 0) scrapeCd -= DT;
        if (impactCd > 0) impactCd -= DT;
        if (hitCd > 0) hitCd -= DT;

        fly(in);
        collideWorld();
        updateTraffic();
        weapons(in);
        updateShots();
        updateRockets();
        updateEnemies();
        updateMines();

        if (mode == SHIFT) updateFare();
        else if (mode == DOGFIGHT) updateWaves();
        else if (mode == CHASE) updateChase();

        if (mode == SHIFT && !over && clock >= SHIFT_LEN) { over = true; event(E_SHIFT_END, credits); }
    }

    private void fly(Input in) {
        boolean want = in.boost && in.throttle > 0.1f && boost > 0.03f;
        if (want && !boosting) event(E_BOOST, 0);
        boosting = want;
        if (boosting) boost = Math.max(0, boost - BOOST_DRAIN * DT);
        else boost = Math.min(1, boost + BOOST_REGEN * DT);

        float fx = (float) Math.sin(yaw), fz = (float) Math.cos(yaw);
        float thr = clamp(in.throttle) * ACCEL * (boosting ? BOOST_MULT : 1);
        vx += fx * thr * DT;
        vz += fz * thr * DT;
        float fwd = vx * fx + vz * fz;
        float side = vx * -fz + vz * fx;
        fwd *= 1 - DRAG * DT;
        side *= 1 - SIDE_DRAG * DT;
        vx = fx * fwd - fz * side;
        vz = fz * fwd + fx * side;
        yaw -= clamp(in.turn) * TURN_RATE * DT;
        vy += clamp(in.lift) * LIFT * DT;
        vy *= 1 - VDRAG * DT;
        x += vx * DT; y += vy * DT; z += vz * DT;
    }

    private void collideWorld() {
        int ci = cell(x), cj = cell(z);
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) {
            if (i < 0 || j < 0 || i >= G || j >= G) continue;
            for (Box b : grid[i * G + j]) collideBox(b);
        }
        if (y < CAR_R) hitPlane(0, 1, 0, CAR_R - y);
        if (y > CEILING) { y = CEILING; vy = Math.min(vy, 0); }
        float lo = -EDGE, hi = SPAN + EDGE;
        if (x < lo) { x = lo; vx = Math.max(vx, 0) + 4; }
        if (x > hi) { x = hi; vx = Math.min(vx, 0) - 4; }
        if (z < lo) { z = lo; vz = Math.max(vz, 0) + 4; }
        if (z > hi) { z = hi; vz = Math.min(vz, 0) - 4; }
    }

    private void collideBox(Box b) {
        float cx = clampf(x, b.x0, b.x1), cy = clampf(y, b.y0, b.y1), cz = clampf(z, b.z0, b.z1);
        float dx = x - cx, dy = y - cy, dz = z - cz;
        float d2 = dx * dx + dy * dy + dz * dz;
        float r = CAR_R + NEAR_MISS_GAP;
        if (d2 >= CAR_R * CAR_R) {
            if (d2 < r * r && nearCd <= 0 && speed() > NEAR_MISS_SPEED) nearMiss();
            return;
        }
        if (d2 < 1e-6f) {
            float[] pen = {x - b.x0, b.x1 - x, z - b.z0, b.z1 - z, b.y1 - y, y - b.y0};
            int k = 0;
            for (int i = 1; i < 6; i++) if (pen[i] < pen[k] && (i != 5 || b.y0 > 0)) k = i;
            switch (k) {
                case 0: hitPlane(-1, 0, 0, pen[0] + CAR_R); break;
                case 1: hitPlane(1, 0, 0, pen[1] + CAR_R); break;
                case 2: hitPlane(0, 0, -1, pen[2] + CAR_R); break;
                case 3: hitPlane(0, 0, 1, pen[3] + CAR_R); break;
                case 4: hitPlane(0, 1, 0, pen[4] + CAR_R); break;
                default: hitPlane(0, -1, 0, pen[5] + CAR_R);
            }
            return;
        }
        float d = (float) Math.sqrt(d2);
        hitPlane(dx / d, dy / d, dz / d, CAR_R - d);
    }

    private void nearMiss() {
        nearCd = 0.8f;
        nearMisses++;
        if (combat()) credits += 10;
        event(E_NEAR_MISS, 0);
    }

    private void hitPlane(float nx, float ny, float nz, float depth) {
        x += nx * depth; y += ny * depth; z += nz * depth;
        float impact = -(vx * nx + vy * ny + vz * nz);
        if (impact <= 0) return;
        vx += nx * impact * 1.3f; vy += ny * impact * 1.3f; vz += nz * impact * 1.3f;
        vx *= 0.92f; vz *= 0.92f;
        hurt(impact);
    }

    private void hurt(float impact) {
        if (impact > CRASH_MIN) {
            crashes++;
            if (fareState == 2) comfort = Math.max(0, comfort - COMFORT_PER_CRASH);
            event(E_CRASH, (int) impact);
            damage((impact - CRASH_MIN) * CRASH_DMG, false);
        } else if (impact > 2.5f && scrapeCd <= 0) {
            scrapeCd = 0.25f;
            event(E_SCRAPE, (int) impact);
        }
    }

    /** Hull damage; weapon = true sends a hit event the screen flashes red for. */
    private void damage(float amount, boolean weapon) {
        if (mode == FREE || over) return;
        hull -= amount;
        if (weapon) event(E_PLAYER_HIT, (int) amount);
        if (hull <= 0) {
            hull = 0; over = true; towed = true;
            event(E_TOWED, weapon ? 1 : 0);
        }
    }

    private void updateTraffic() {
        float lo = -EDGE, hi = SPAN + EDGE;
        float r = CAR_R + TRAFFIC_R;
        for (Traffic t : traffic) {
            if (t.axis == 0) { t.x += t.speed * DT; if (t.x > hi) t.x = lo; if (t.x < lo) t.x = hi; }
            else { t.z += t.speed * DT; if (t.z > hi) t.z = lo; if (t.z < lo) t.z = hi; }
            if (t.cd > 0) t.cd -= DT;
            float dx = x - t.x, dy = y - t.y, dz = z - t.z;
            if (Math.abs(dy) > 9 || Math.abs(dx) > 12 || Math.abs(dz) > 12) continue;
            float d2 = dx * dx + dy * dy + dz * dz;
            if (d2 < r * r && d2 > 1e-6f) {
                float d = (float) Math.sqrt(d2);
                float nx = dx / d, ny = dy / d, nz = dz / d;
                x += nx * (r - d); y += ny * (r - d); z += nz * (r - d);
                float tvx = t.axis == 0 ? t.speed : 0, tvz = t.axis == 1 ? t.speed : 0;
                float rel = (vx - tvx) * nx + vy * ny + (vz - tvz) * nz;
                if (rel < 0) { vx -= nx * rel * 1.3f; vy -= ny * rel * 1.3f; vz -= nz * rel * 1.3f; }
                hurt(Math.max(0, -rel) + TRAFFIC_HIT_BONUS);
                t.cd = 3;
            } else if (d2 < 100 && t.cd <= 0) {
                t.cd = 3;
                float tvx = t.axis == 0 ? t.speed : 0, tvz = t.axis == 1 ? t.speed : 0;
                float relSpeed = (float) Math.sqrt((vx - tvx) * (vx - tvx) + vy * vy + (vz - tvz) * (vz - tvz));
                if (relSpeed > 25) event(E_WHOOSH, (int) relSpeed, t.x, t.y, t.z);
                else event(E_HONK, 0, t.x, t.y, t.z);
                if (d2 < 49 && relSpeed > NEAR_MISS_SPEED && nearCd <= 0) nearMiss();
            }
        }
    }

    // ------------------------------------------------------------------ weapons
    private void weapons(Input in) {
        if (gunCd > 0) gunCd -= DT;
        if (overheated) { overT -= DT; heat = Math.max(0, heat - HEAT_COOL * 0.5f * DT); if (overT <= 0) overheated = false; }
        else heat = Math.max(0, heat - HEAT_COOL * DT * (in.fire ? 0.15f : 1f));
        if (rocketsLeft < ROCKETS_MAX) { reloadT += DT; if (reloadT >= ROCKET_RELOAD) { rocketsLeft++; reloadT = 0; } }
        lock = bestTarget(LOCK_CONE, LOCK_RANGE);

        float fx = (float) Math.sin(yaw), fz = (float) Math.cos(yaw);
        if (in.fire && gunCd <= 0 && !overheated) {
            gunCd = GUN_RATE;
            heat += GUN_HEAT;
            if (heat >= 100) { heat = 100; overheated = true; overT = OVERHEAT_LOCK; event(E_OVERHEAT, 0); }
            gunSide = -gunSide;
            float mx = x - fz * gunSide * 1.3f + fx * 2.8f, my = y - 0.2f, mz = z + fx * gunSide * 1.3f + fz * 2.8f;
            float dx = fx, dy = vy * 0.004f, dz = fz;
            Enemy t = bestTarget(AIM_CONE, AIM_RANGE);
            if (t != null) {
                float d = dist(mx, my, mz, t.x, t.y, t.z);
                float lead = d / GUN_SPEED;
                dx = t.x + t.vx * lead - mx; dy = t.y + t.vy * lead - my; dz = t.z + t.vz * lead - mz;
            }
            float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= l; dy /= l; dz /= l;
            float sp = 0.012f;
            dx += (rng.nextFloat() - 0.5f) * sp; dy += (rng.nextFloat() - 0.5f) * sp; dz += (rng.nextFloat() - 0.5f) * sp;
            Shot s = new Shot();
            s.x = mx; s.y = my; s.z = mz;
            s.vx = dx * GUN_SPEED + vx; s.vy = dy * GUN_SPEED + vy; s.vz = dz * GUN_SPEED + vz;
            s.life = GUN_LIFE; s.dmg = GUN_DMG;
            shots.add(s);
            event(E_GUN, gunSide, mx, my, mz);
        }
        if (in.rocket && rocketsLeft > 0) {
            rocketsLeft--;
            Rocket r = new Rocket();
            r.x = x + fx * 3; r.y = y - 0.8f; r.z = z + fz * 3;
            r.dx = fx; r.dy = 0; r.dz = fz;
            r.speed = ROCKET_SPEED + Math.max(0, vx * fx + vz * fz);
            r.life = ROCKET_LIFE; r.target = lock;
            rockets.add(r);
            event(E_ROCKET, lock != null ? 1 : 0, r.x, r.y, r.z);
        }
    }

    /** Living enemy closest to the nose inside a yaw cone and range. */
    public Enemy bestTarget(float cone, float range) {
        Enemy best = null;
        float bestScore = 1e9f;
        for (Enemy e : enemies) {
            if (!e.alive) continue;
            float dx = e.x - x, dy = e.y - y, dz = e.z - z;
            float hd = (float) Math.hypot(dx, dz), d = (float) Math.sqrt(hd * hd + dy * dy);
            if (d > range) continue;
            float yd = Math.abs(wrap((float) Math.atan2(dx, dz) - yaw));
            if (yd > cone || Math.abs(Math.atan2(dy, hd)) > 0.75f) continue;
            float score = yd + d / range * 0.3f;
            if (score < bestScore) { bestScore = score; best = e; }
        }
        return best;
    }

    private void updateShots() {
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot s = shots.get(i);
            float px = s.x, py = s.y, pz = s.z;
            s.x += s.vx * DT; s.y += s.vy * DT; s.z += s.vz * DT;
            s.life -= DT;
            boolean dead = s.life <= 0;
            if (!dead && (solidAt(s.x, s.y, s.z, 0) || solidAt((px + s.x) / 2, (py + s.y) / 2, (pz + s.z) / 2, 0))) {
                dead = true;
                if (impactCd <= 0) { impactCd = 0.05f; event(E_IMPACT, s.enemy ? 1 : 0, s.x, s.y, s.z); }
            }
            if (!dead && s.enemy) {
                if (segHit(px, py, pz, s.x, s.y, s.z, x, y, z, CAR_R + 0.6f)) { dead = true; damage(s.dmg, true); }
            } else if (!dead) {
                for (Enemy e : enemies) {
                    if (!e.alive || !segHit(px, py, pz, s.x, s.y, s.z, e.x, e.y, e.z, ENEMY_R[e.type] + 0.6f)) continue;
                    dead = true;
                    hitEnemy(e, e.type == RUNNER ? s.dmg * RUNNER_GUN_ARMOR : s.dmg, s.x, s.y, s.z);
                    break;
                }
                if (!dead) for (Mine m : mines) {
                    if (m.life > 0 && segHit(px, py, pz, s.x, s.y, s.z, m.x, m.y, m.z, 1.8f)) { dead = true; m.life = -1; explode(m.x, m.y, m.z, MINE_DMG, true, null); break; }
                }
            }
            if (dead) { shots.set(i, shots.get(shots.size() - 1)); shots.remove(shots.size() - 1); }
        }
    }

    private void hitEnemy(Enemy e, float dmg, float hx, float hy, float hz) {
        if (!e.alive) return;
        e.hp -= dmg;
        e.hitFlash = 0.08f;
        if (hitCd <= 0) { hitCd = 0.05f; event(E_HIT, e.type, hx, hy, hz); }
        if (e.hp <= 0) kill(e);
    }

    private void kill(Enemy e) {
        e.alive = false;
        kills++;
        credits += ENEMY_SCORE[e.type];
        event(E_KILL, e.type, e.x, e.y, e.z);
        if (e == runner) {
            over = true; won = true;
            int bonus = 1000 + Math.max(0, Math.round((150 - clock) * 12));
            credits += bonus;
            event(E_TARGET_DOWN, bonus, e.x, e.y, e.z);
        }
    }

    private void updateRockets() {
        for (int i = rockets.size() - 1; i >= 0; i--) {
            Rocket r = rockets.get(i);
            r.life -= DT;
            r.speed = Math.min(ROCKET_MAX_SPEED, r.speed + 120 * DT);
            float tx = 0, ty = 0, tz = 0; boolean homing = false;
            if (r.enemy) { tx = x; ty = y; tz = z; homing = true; }
            else if (r.target != null && r.target.alive) { tx = r.target.x; ty = r.target.y; tz = r.target.z; homing = true; }
            if (homing) {
                float dx = tx - r.x, dy = ty - r.y, dz = tz - r.z;
                float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (l > 1e-3f) {
                    float k = Math.min(1, (r.enemy ? ENEMY_ROCKET_TURN : ROCKET_TURN) * DT);
                    r.dx += (dx / l - r.dx) * k; r.dy += (dy / l - r.dy) * k; r.dz += (dz / l - r.dz) * k;
                    float n = (float) Math.sqrt(r.dx * r.dx + r.dy * r.dy + r.dz * r.dz);
                    r.dx /= n; r.dy /= n; r.dz /= n;
                }
            }
            r.x += r.dx * r.speed * DT; r.y += r.dy * r.speed * DT; r.z += r.dz * r.speed * DT;
            boolean boom = r.life <= 0 || solidAt(r.x, r.y, r.z, 0);
            if (!boom && r.enemy && dist(r.x, r.y, r.z, x, y, z) < CAR_R + 2) boom = true;
            if (!boom && !r.enemy) for (Enemy e : enemies) if (e.alive && dist(r.x, r.y, r.z, e.x, e.y, e.z) < ENEMY_R[e.type] + 2.5f) { boom = true; break; }
            if (boom) {
                explode(r.x, r.y, r.z, r.enemy ? ENEMY_ROCKET_DMG : ROCKET_DMG, !r.enemy, r.enemy ? null : r.target);
                rockets.set(i, rockets.get(rockets.size() - 1)); rockets.remove(rockets.size() - 1);
            }
        }
    }

    private void explode(float ex, float ey, float ez, float dmg, boolean playerOwned, Enemy direct) {
        event(E_EXPLODE, dmg > 40 ? 2 : 1, ex, ey, ez);
        if (playerOwned) {
            for (Enemy e : enemies) {
                if (!e.alive) continue;
                float d = dist(ex, ey, ez, e.x, e.y, e.z);
                if (e == direct && d < ENEMY_R[e.type] + 4) hitEnemy(e, dmg, ex, ey, ez);
                else if (d < ROCKET_SPLASH) hitEnemy(e, dmg * (1 - d / ROCKET_SPLASH), ex, ey, ez);
            }
            float pd = dist(ex, ey, ez, x, y, z);
            if (pd < 6) damage(dmg * 0.15f * (1 - pd / 6), true); // don't hug your own rockets
        } else {
            float d = dist(ex, ey, ez, x, y, z);
            if (d < ROCKET_SPLASH) damage(dmg * (1 - d / ROCKET_SPLASH * 0.7f), true);
        }
    }

    // ------------------------------------------------------------------ enemies
    public Enemy spawn(int type, float ex, float ey, float ez) {
        Enemy e = new Enemy();
        e.type = type; e.x = ex; e.y = ey; e.z = ez;
        e.hp = ENEMY_HP[type];
        e.cool = 1 + rng.nextFloat();
        e.cool2 = 3 + rng.nextFloat() * 2;
        e.orbit = rng.nextFloat() * 6.28f;
        e.stateT = 2 + rng.nextFloat() * 3;
        enemies.add(e);
        return e;
    }

    private void updateEnemies() {
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            if (!e.alive) { enemies.set(i, enemies.get(enemies.size() - 1)); enemies.remove(enemies.size() - 1); continue; }
            if (e.hitFlash > 0) e.hitFlash -= DT;
            e.cool -= DT; e.cool2 -= DT;
            float d = dist(e.x, e.y, e.z, x, y, z);
            if (e.type == DRONE) {
                e.stateT -= DT;
                if (e.stateT <= 0) { e.state ^= 1; e.stateT = e.state == 1 ? 2.5f + rng.nextFloat() * 2 : 3 + rng.nextFloat() * 3; e.orbit = rng.nextFloat() * 6.28f; }
                float tx, ty, tz;
                if (e.state == 1) { tx = x + vx * 0.5f; ty = y + vy * 0.5f; tz = z + vz * 0.5f; }
                else {
                    float a = e.orbit + clock * 0.6f;
                    tx = x + (float) Math.cos(a) * 55; ty = y + 12 * (float) Math.sin(clock * 0.9f + e.orbit); tz = z + (float) Math.sin(a) * 55;
                }
                steer(e, tx, ty, tz, DRONE_SPEED, 3f);
                if (d < 170 && e.cool <= 0 && facing(e, 0.95f) && los(e.x, e.y, e.z, x, y, z)) {
                    e.cool = 0.2f;
                    enemyShot(e, 0.06f);
                    if (rng.nextFloat() < 0.2f) e.cool = 1.4f; // short bursts
                }
            } else if (e.type == GUNSHIP) {
                float a = (float) Math.atan2(e.x - x, e.z - z);
                float tx = x + (float) Math.sin(a) * 120, tz = z + (float) Math.cos(a) * 120, ty = y + 25;
                steer(e, tx, ty, tz, GUNSHIP_SPEED, 1.2f);
                e.yaw = (float) Math.atan2(x - e.x, z - e.z);
                boolean see = d < 330 && los(e.x, e.y, e.z, x, y, z);
                if (see && d < 210 && e.cool <= 0) { e.cool = 0.45f; enemyShot(e, 0.05f); }
                if (see && e.cool2 <= 0) {
                    e.cool2 = 4.5f + rng.nextFloat();
                    Rocket r = new Rocket();
                    r.enemy = true;
                    r.x = e.x; r.y = e.y - 2; r.z = e.z;
                    float l = Math.max(1, d);
                    r.dx = (x - e.x) / l; r.dy = (y - e.y) / l; r.dz = (z - e.z) / l;
                    r.speed = 70; r.life = 6;
                    rockets.add(r);
                    event(E_ENEMY_ROCKET, 0, e.x, e.y, e.z);
                }
            } else if (e.type == RUNNER) {
                moveRunner(e);
            }
            if (e.type != RUNNER) {
                // ram
                float rr = ENEMY_R[e.type] + CAR_R;
                if (d < rr) {
                    float rel = (float) Math.sqrt((vx - e.vx) * (vx - e.vx) + (vy - e.vy) * (vy - e.vy) + (vz - e.vz) * (vz - e.vz));
                    float nx = (x - e.x) / Math.max(d, 0.01f), ny = (y - e.y) / Math.max(d, 0.01f), nz = (z - e.z) / Math.max(d, 0.01f);
                    x += nx * (rr - d); y += ny * (rr - d); z += nz * (rr - d);
                    vx += nx * rel * 0.6f; vy += ny * rel * 0.6f; vz += nz * rel * 0.6f;
                    hurt(rel * 0.3f + 4);
                    hitEnemy(e, 25, e.x, e.y, e.z);
                }
            }
        }
    }

    private boolean facing(Enemy e, float dot) {
        float sp = (float) Math.sqrt(e.vx * e.vx + e.vy * e.vy + e.vz * e.vz);
        if (sp < 5) return true;
        float dx = x - e.x, dy = y - e.y, dz = z - e.z;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        return (e.vx * dx + e.vy * dy + e.vz * dz) / (sp * d) > dot;
    }

    private void enemyShot(Enemy e, float spread) {
        float d = Math.max(1, dist(e.x, e.y, e.z, x, y, z));
        float lead = d / ENEMY_GUN_SPEED * 0.6f;
        float dx = x + vx * lead - e.x, dy = y + vy * lead - e.y, dz = z + vz * lead - e.z;
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx = dx / l + (rng.nextFloat() - 0.5f) * spread * 2;
        dy = dy / l + (rng.nextFloat() - 0.5f) * spread * 2;
        dz = dz / l + (rng.nextFloat() - 0.5f) * spread * 2;
        Shot s = new Shot();
        s.enemy = true;
        s.x = e.x + dx * 3; s.y = e.y + dy * 3; s.z = e.z + dz * 3;
        s.vx = dx * ENEMY_GUN_SPEED; s.vy = dy * ENEMY_GUN_SPEED; s.vz = dz * ENEMY_GUN_SPEED;
        s.life = 1.6f; s.dmg = ENEMY_GUN_DMG;
        shots.add(s);
        event(E_ENEMY_GUN, e.type, e.x, e.y, e.z);
    }

    /** Arcade steering: chase a point, climb over anything ahead, never sink into the ground. */
    private void steer(Enemy e, float tx, float ty, float tz, float max, float accel) {
        float dx = tx - e.x, dy = ty - e.y, dz = tz - e.z;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float s = Math.min(max, d * 1.5f) / Math.max(d, 0.01f);
        float wx = dx * s, wy = dy * s, wz = dz * s;
        float px = e.x + e.vx * 0.7f, pz = e.z + e.vz * 0.7f, py = e.y + e.vy * 0.7f;
        float r = ENEMY_R[e.type] + 3;
        if (roofAt(px, pz, r) > py - r || roofAt(e.x, e.z, r) > e.y - r) { wy = max * 0.9f; wx *= 0.3f; wz *= 0.3f; }
        float k = Math.min(1, accel * DT);
        e.vx += (wx - e.vx) * k; e.vy += (wy - e.vy) * k; e.vz += (wz - e.vz) * k;
        e.x += e.vx * DT; e.y += e.vy * DT; e.z += e.vz * DT;
        if (e.y < 4) { e.y = 4; e.vy = Math.max(0, e.vy); }
        if (e.y > CEILING) e.y = CEILING;
        float top = roofAt(e.x, e.z, ENEMY_R[e.type]);
        if (top > e.y - ENEMY_R[e.type] && solidAt(e.x, e.y, e.z, ENEMY_R[e.type])) { e.y += (top + ENEMY_R[e.type] - e.y) * 0.25f; e.vy = Math.max(e.vy, 10); }
        if (e.type != GUNSHIP && Math.hypot(e.vx, e.vz) > 1) e.yaw = (float) Math.atan2(e.vx, e.vz);
    }

    private void updateMines() {
        for (int i = mines.size() - 1; i >= 0; i--) {
            Mine m = mines.get(i);
            if (m.life > 0) {
                m.life -= DT;
                if (m.life < 7.5f && dist(m.x, m.y, m.z, x, y, z) < 5.5f) { m.life = -1; explode(m.x, m.y, m.z, MINE_DMG, false, null); }
            }
            if (m.life <= 0) { mines.set(i, mines.get(mines.size() - 1)); mines.remove(mines.size() - 1); }
        }
    }

    // ------------------------------------------------------------------ dogfight
    private void updateWaves() {
        boolean any = false;
        for (Enemy e : enemies) if (e.alive) { any = true; break; }
        if (inWave && !any) {
            inWave = false;
            int bonus = 250 * wave;
            credits += bonus;
            hull = Math.min(100, hull + 35);
            rocketsLeft = ROCKETS_MAX;
            waveBreak = 4;
            event(E_WAVE_CLEAR, bonus);
        }
        if (!inWave) {
            waveBreak -= DT;
            if (waveBreak <= 0) {
                wave++;
                inWave = true;
                int drones = Math.min(8, 1 + wave), ships = wave >= 4 ? Math.min(3, (wave - 2) / 2) : 0;
                for (int k = 0; k < drones + ships; k++) {
                    float a = rng.nextFloat() * 6.28f, r = 250 + rng.nextFloat() * 90;
                    float ex = x + (float) Math.cos(a) * r, ez = z + (float) Math.sin(a) * r;
                    float ey = Math.max(roofAt(ex, ez, 6) + 15, y + rng.nextFloat() * 60 - 20);
                    spawn(k < drones ? DRONE : GUNSHIP, ex, ey, ez);
                }
                event(E_WAVE, wave);
            }
        }
    }

    // ------------------------------------------------------------------ chase
    private void startChase() {
        pathGi = 6; pathGj = 3; pathDir = 1; // heading +z along x = 6*PITCH
        path.add(new float[]{pathGi * PITCH, 60, pathGj * PITCH});
        while (path.size() < 8) extendPath();
        // runner at the start of its route, player 70 m behind it on the same street
        float[] p0 = path.get(0);
        runner = spawn(RUNNER, p0[0], p0[1], p0[2]);
        pathS = 0; pathI = 0;
        x = p0[0]; y = p0[1]; z = p0[2] - 130;
    }

    /** One more street segment: straight, left or right at each intersection, a new altitude that clears bridges. */
    private void extendPath() {
        float[] last = path.get(path.size() - 1);
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        int nd = pathDir;
        float roll = rng.nextFloat();
        if (roll < 0.3f) nd = (pathDir + 1) % 4; else if (roll < 0.6f) nd = (pathDir + 3) % 4;
        int len = 1 + rng.nextInt(3);
        int gi = pathGi + dirs[nd][0] * len, gj = pathGj + dirs[nd][1] * len;
        if (gi < 1 || gi > N - 1 || gj < 1 || gj > N - 1) { nd = (pathDir + 2) % 4; gi = pathGi + dirs[nd][0]; gj = pathGj + dirs[nd][1]; }
        if (gi < 1 || gi > N - 1 || gj < 1 || gj > N - 1) { gi = N / 2; gj = N / 2; }
        float nx = gi * PITCH, nz = gj * PITCH;
        float ny = 0;
        boolean ok = false;
        for (int tries = 0; tries < 10 && !ok; tries++) {
            ny = rng.nextFloat() < 0.25f ? 20 + rng.nextFloat() * 25 : 30 + rng.nextFloat() * 140;
            ok = clearSegment(last[0], last[1], last[2], nx, ny, nz);
        }
        if (!ok) {
            float top = 0;
            for (int k = 0; k <= 20; k++) { float f = k / 20f; top = Math.max(top, roofAt(last[0] + (nx - last[0]) * f, last[2] + (nz - last[2]) * f, 4)); }
            ny = top + 14;
            path.add(new float[]{last[0], ny, last[2]}); // climb in place first
        }
        path.add(new float[]{nx, ny, nz});
        pathGi = gi; pathGj = gj; pathDir = nd;
    }

    private boolean clearSegment(float ax, float ay, float az, float bx, float by, float bz) {
        float d = dist(ax, ay, az, bx, by, bz);
        int n = Math.max(2, (int) (d / 4));
        for (int k = 0; k <= n; k++) {
            float f = k / (float) n;
            if (solidAt(ax + (bx - ax) * f, ay + (by - ay) * f, az + (bz - az) * f, 4)) return false;
        }
        return true;
    }

    private void moveRunner(Enemy e) {
        float d = dist(e.x, e.y, e.z, x, y, z);
        float speed = d < 50 ? 74 : d > 300 ? 30 : d > 180 ? 42 : 58;
        pathS += speed * DT;
        while (true) {
            float[] a = path.get(pathI), b = path.get(pathI + 1);
            float seg = dist(a[0], a[1], a[2], b[0], b[1], b[2]);
            if (pathS < seg) {
                float f = pathS / seg;
                float tx = a[0] + (b[0] - a[0]) * f, ty = a[1] + (b[1] - a[1]) * f, tz = a[2] + (b[2] - a[2]) * f;
                // jink: weave across the street and bob, harder when you're close
                float sx = b[0] - a[0], sz = b[2] - a[2], sl = Math.max(0.01f, (float) Math.hypot(sx, sz));
                float weave = (d < 120 ? 6f : 3f) * (float) Math.sin(clock * 1.7f);
                tx += -sz / sl * weave; tz += sx / sl * weave;
                ty += 3 * (float) Math.sin(clock * 2.3f);
                float ox = e.x, oy = e.y, oz = e.z;
                float k = Math.min(1, 8 * DT);
                e.x += (tx - e.x) * k; e.y += (ty - e.y) * k; e.z += (tz - e.z) * k;
                e.vx = (e.x - ox) / DT; e.vy = (e.y - oy) / DT; e.vz = (e.z - oz) / DT;
                if (Math.hypot(e.vx, e.vz) > 1) e.yaw = (float) Math.atan2(e.vx, e.vz);
                break;
            }
            pathS -= seg;
            pathI++;
            while (path.size() < pathI + 6) extendPath();
        }
        // mines when you sit on its tail
        mineCd -= DT;
        float bx = x - e.x, bz = z - e.z;
        if (d < 75 && mineCd <= 0 && bx * e.vx + bz * e.vz < 0) {
            mineCd = 2.2f + rng.nextFloat();
            Mine m = new Mine();
            m.x = e.x; m.y = e.y; m.z = e.z; m.life = 8;
            mines.add(m);
            event(E_MINE, 0, e.x, e.y, e.z);
        }
    }

    private void updateChase() {
        if (runner == null || !runner.alive) return;
        float d = dist(runner.x, runner.y, runner.z, x, y, z);
        if (d > CHASE_ESCAPE_DIST) escapeT += DT; else escapeT = Math.max(0, escapeT - DT * 2);
        if (escapeT >= CHASE_ESCAPE_TIME) { over = true; escaped = true; event(E_ESCAPED, 0, runner.x, runner.y, runner.z); return; }
        escortT -= DT;
        if (escortT <= 0) {
            escortT = 28;
            for (int k = 0; k < 2; k++) spawn(DRONE, runner.x + (k * 2 - 1) * 12, runner.y + 10, runner.z);
            event(E_ESCORTS, 2, runner.x, runner.y, runner.z);
        }
    }

    // ------------------------------------------------------------------ fares
    public boolean landedOn(Pad p) {
        float hd = (float) Math.hypot(x - p.x, z - p.z);
        return hd < PAD_R && y >= p.y - 0.5f && y - p.y < LAND_H && speed() < LAND_SPEED;
    }

    private void updateFare() {
        if (over) return;
        if (fareState == 0) {
            fareGap -= DT;
            if (fareGap <= 0) newFare();
            return;
        }
        Pad target = pads.get(fareState == 1 ? pickPad : dropPad);
        if (landedOn(target)) landHold += DT; else landHold = 0;
        if (fareState == 1) {
            fareWait -= DT;
            if (fareWait <= 0) {
                lost++;
                event(E_FARE_LOST, 0, target.x, target.y, target.z);
                fareState = 0; fareGap = 3;
                return;
            }
            if (landHold >= LAND_HOLD) {
                Pad drop = pads.get(dropPad);
                float dist = (float) Math.hypot(drop.x - target.x, drop.z - target.z);
                fareLimit = dist / FARE_SPEED + FARE_SLACK;
                fareTimer = fareLimit;
                comfort = 1; lateFlag = false; landHold = 0;
                fareState = 2;
                event(E_PICKUP, quip, target.x, target.y, target.z);
            }
        } else {
            fareTimer -= DT;
            if (fareTimer < 0 && !lateFlag) { lateFlag = true; event(E_LATE, 0); }
            if (landHold >= LAND_HOLD) {
                Pad pick = pads.get(pickPad);
                float dist = (float) Math.hypot(target.x - pick.x, target.z - pick.z);
                float base = BASE_FARE + dist * PER_METER;
                float tip = 0;
                if (fareTimer > 0) tip = base * TIP_MAX * (fareTimer / fareLimit) * comfort;
                else { base *= 0.5f; lateFares++; }
                lastPay = Math.round(base + tip);
                lastTip = Math.round(tip);
                credits += lastPay;
                fares++;
                event(E_DROPOFF, lastPay, target.x, target.y, target.z);
                fareState = 0; fareGap = 2.5f; landHold = 0;
            }
        }
    }

    private void newFare() {
        int best = -1;
        for (int tries = 0; tries < 60; tries++) {
            int k = rng.nextInt(pads.size());
            Pad p = pads.get(k);
            float d = (float) Math.hypot(p.x - x, p.z - z);
            if (d > 120 && d < 600) { best = k; break; }
            if (best < 0) best = k;
        }
        pickPad = best;
        Pad pick = pads.get(pickPad);
        dropPad = -1;
        for (int tries = 0; tries < 80; tries++) {
            int k = rng.nextInt(pads.size());
            if (k == pickPad) continue;
            Pad p = pads.get(k);
            float d = (float) Math.hypot(p.x - pick.x, p.z - pick.z);
            dropPad = k;
            if (d > 250 && d < 800) break;
        }
        quip = rng.nextInt(1 << 16);
        fareWait = PICKUP_WAIT;
        fareState = 1;
        landHold = 0;
        event(E_FARE_NEW, 0, pick.x, pick.y, pick.z);
    }

    public Pad targetPad() {
        if (fareState == 1) return pads.get(pickPad);
        if (fareState == 2) return pads.get(dropPad);
        return null;
    }

    public float speed() { return (float) Math.sqrt(vx * vx + vy * vy + vz * vz); }

    // ------------------------------------------------------------------ helpers
    private void event(int type, int a) { event(type, a, x, y, z); }

    private void event(int type, int a, float ex, float ey, float ez) {
        Event e = new Event();
        e.type = type; e.a = a; e.x = ex; e.y = ey; e.z = ez;
        events.add(e);
    }

    static boolean segHit(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float r) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float l2 = dx * dx + dy * dy + dz * dz;
        float t = l2 < 1e-6f ? 0 : ((cx - ax) * dx + (cy - ay) * dy + (cz - az) * dz) / l2;
        t = t < 0 ? 0 : t > 1 ? 1 : t;
        float px = ax + dx * t - cx, py = ay + dy * t - cy, pz = az + dz * t - cz;
        return px * px + py * py + pz * pz < r * r;
    }

    static float dist(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = ax - bx, dy = ay - by, dz = az - bz;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static float wrap(float a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    static float clamp(float v) { return v < -1 ? -1 : v > 1 ? 1 : v; }
    static float clampf(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
}
