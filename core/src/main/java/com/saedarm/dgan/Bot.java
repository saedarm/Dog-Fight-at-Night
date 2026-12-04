package com.saedarm.dgan;

import java.util.Random;

/**
 * Autopilot. Reads the city and fills the same Input a player would.
 * skill 0..1: lower skill aims sloppier, reacts to traffic less often,
 * leaves less room over rooftops and shoots less accurately.
 * naive = flies at a fixed altitude and ignores buildings (Sim's "don't do this" baseline).
 */
public class Bot {
    final City c;
    final float skill;
    final boolean naive;
    final Random r;
    float noiseT, offX, offZ;
    int wanderPad = -1;

    public Bot(City c, float skill, boolean naive, long seed) {
        this.c = c; this.skill = skill; this.naive = naive; this.r = new Random(seed);
    }

    public void fill(City.Input in) {
        in.clear();
        noiseT -= City.DT;
        if (noiseT <= 0) {
            noiseT = 0.6f + r.nextFloat();
            float err = (1 - skill) * 14;
            offX = (float) r.nextGaussian() * err; offZ = (float) r.nextGaussian() * err;
        }

        City.Enemy target = null;
        if (c.mode == City.CHASE && c.runner != null && c.runner.alive) target = c.runner;
        if (c.combat()) {
            float best = 1e9f;
            for (City.Enemy e : c.enemies) {
                if (!e.alive) continue;
                float d = City.dist(e.x, e.y, e.z, c.x, c.y, c.z);
                // in a chase, only break off for escorts that are close
                if (c.mode == City.CHASE && e != c.runner && d > 60) continue;
                if (d < best) { best = d; target = e; }
            }
            if (c.mode == City.CHASE && target == null) target = c.runner;
        }

        if (target != null) { fight(in, target); return; }

        City.Pad p = c.targetPad();
        boolean pad = p != null;
        if (p == null) {
            if (wanderPad < 0 || Math.hypot(c.pads.get(wanderPad).x - c.x, c.pads.get(wanderPad).z - c.z) < 30)
                wanderPad = r.nextInt(c.pads.size());
            p = c.pads.get(wanderPad);
        }
        nav(in, p.x, p.y, p.z, pad, 62, -1);
    }

    /** Get behind the target, keep it in the nose, shoot when lined up. */
    void fight(City.Input in, City.Enemy t) {
        float sp = (float) Math.sqrt(t.vx * t.vx + t.vz * t.vz);
        float hx = sp > 2 ? t.vx / sp : 0, hz = sp > 2 ? t.vz / sp : 0;
        float back = t.type == City.RUNNER ? 30 : 25;
        float tx = t.x - hx * back, tz = t.z - hz * back;
        float d = City.dist(t.x, t.y, t.z, c.x, c.y, c.z);
        // aim at the target itself once we're close; otherwise go for the spot behind it
        if (d < 60) { tx = t.x; tz = t.z; }
        float cap = d < 35 ? Math.max(20, sp) : 62;
        nav(in, tx, t.y, tz, false, cap, t.y);

        float yd = Math.abs(City.wrap((float) Math.atan2(t.x - c.x, t.z - c.z) - c.yaw));
        float hd = (float) Math.hypot(t.x - c.x, t.z - c.z);
        boolean lined = yd < City.AIM_CONE * (0.5f + skill * 0.5f) && Math.abs(t.y - c.y) < hd * 0.6f + 4;
        in.fire = lined && d < 240 && c.heat < 85 && r.nextFloat() < 0.6f + skill * 0.4f;
        in.rocket = c.lock != null && c.rocketsLeft > 0 && d < 300 && r.nextFloat() < 0.01f + skill * 0.02f;
        if (d > 140 && yd < 0.15f) in.boost = true;
    }

    /** Fly to a point: climb over what's in the way, slow and stop when landing, dodge traffic. */
    void nav(City.Input in, float tx, float ty, float tz, boolean pad, float maxSpeed, float holdAlt) {
        float dx = tx - c.x, dz = tz - c.z;
        float hd = (float) Math.hypot(dx, dz);
        if (hd > 60) { dx += offX; dz += offZ; }
        float fx = (float) Math.sin(c.yaw), fz = (float) Math.cos(c.yaw);
        float fwd = c.vx * fx + c.vz * fz;
        float margin = 6 + skill * 10;

        float cruise;
        if (naive) cruise = 60;
        else if (pad && hd < 40) cruise = ty + 2.5f;
        else {
            float clear = clearance(c.x, c.z, tx, tz, Math.min(hd, 260)) + margin;
            cruise = holdAlt >= 0 ? Math.max(holdAlt, Math.min(clear, holdAlt + 400)) : Math.max(clear, 45);
            if (holdAlt >= 0 && clearance(c.x, c.z, tx, tz, Math.min(hd, 80)) + margin < holdAlt + 2) cruise = holdAlt;
        }
        if (!pad && holdAlt < 0 && hd < 40) cruise = Math.max(cruise, ty + 25);

        float want = (float) Math.atan2(dx, dz);
        float diff = City.wrap(want - c.yaw);
        in.turn = City.clamp(-diff * 2.5f);

        float desired = Math.min(maxSpeed, hd * 0.55f);
        if (Math.abs(diff) > 0.8f) desired = Math.min(desired, 14);
        if (!naive) {
            float look = Math.min(45, hd);
            float near = clearance(c.x, c.z, c.x + fx * look, c.z + fz * look, look);
            if (near + 3 > c.y && near > 0) desired = Math.min(desired, 3);
        }
        if (pad && hd < 14) desired = Math.abs(diff) < 0.6f && hd > 2.5f ? hd * 0.7f : 0;
        in.throttle = City.clamp((desired - fwd) / 8);

        float climb = cruise - c.y;
        in.lift = City.clamp(climb / 6 - c.vy * 0.18f);
        if (pad && hd < 12 && climb < 0) in.lift = City.clamp(climb / 4 - c.vy * 0.3f - 0.15f);

        in.boost = !naive && skill > 0.7f && hd > 320 && Math.abs(diff) < 0.15f && Math.abs(climb) < 6;

        if (!naive && r.nextFloat() < 0.35f + skill * 0.65f) {
            for (City.Traffic t : c.traffic) {
                float ox = t.x - c.x, oy = t.y - c.y, oz = t.z - c.z;
                if (Math.abs(oy) > 6 || ox * ox + oz * oz > 30 * 30) continue;
                float ahead = ox * c.vx + oz * c.vz;
                float tvx = t.axis == 0 ? t.speed : 0, tvz = t.axis == 1 ? t.speed : 0;
                float closing = -(ox * (tvx - c.vx) + oz * (tvz - c.vz));
                if (ahead > 0 || closing > 0) { in.lift = oy > 0 ? -1 : 1; break; }
            }
        }
    }

    /** Tallest solid along the line from (x0,z0) toward (x1,z1), up to len units. */
    float clearance(float x0, float z0, float x1, float z1, float len) {
        float dx = x1 - x0, dz = z1 - z0;
        float d = (float) Math.hypot(dx, dz);
        if (d < 1e-3f) return c.roofAt(x0, z0, 6);
        dx /= d; dz /= d;
        float best = 0;
        for (float s = 0; s <= len; s += 6) best = Math.max(best, c.roofAt(x0 + dx * s, z0 + dz * s, 6));
        return best;
    }

    static float wrap(float a) { return City.wrap(a); }
}
