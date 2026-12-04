package com.saedarm.dgan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.ObjectMap;

/** Sounds with distance falloff, repeat throttling, two looping beds and crossfading music. Survives no audio device. */
public class Sfx {
    private final ObjectMap<String, Sound> sounds = new ObjectMap<>();
    private final ObjectMap<String, Long> lastPlayed = new ObjectMap<>();
    private Music menu, cruise, fight;
    private float menuVol, cruiseVol, fightVol;
    public String mode = "menu";
    public float soundVol = 0.8f, musicVol = 0.6f;

    private Sound engine, rain;
    private long engineId = -1, rainId = -1;

    public Sfx() {
        for (String n : new String[]{"pickup", "dropoff", "crash", "scrape", "honk", "boost", "late", "lost", "towed", "click", "shiftend", "fare",
                "gun", "rocket", "explode", "hit", "impact", "whoosh", "near", "enemygun", "alarm", "overheat", "wave", "mine", "kill", "lock", "phit"}) {
            try { sounds.put(n, Gdx.audio.newSound(Gdx.files.internal("sfx/" + n + ".wav"))); } catch (Throwable ignored) {}
        }
        try { engine = Gdx.audio.newSound(Gdx.files.internal("sfx/engine.wav")); } catch (Throwable ignored) {}
        try { rain = Gdx.audio.newSound(Gdx.files.internal("sfx/rain.wav")); } catch (Throwable ignored) {}
        try { menu = Gdx.audio.newMusic(Gdx.files.internal("music/menu.wav")); menu.setLooping(true); menu.setVolume(0); menu.play(); } catch (Throwable ignored) { menu = null; }
        try { cruise = Gdx.audio.newMusic(Gdx.files.internal("music/cruise.wav")); cruise.setLooping(true); cruise.setVolume(0); cruise.play(); } catch (Throwable ignored) { cruise = null; }
        try { fight = Gdx.audio.newMusic(Gdx.files.internal("music/fight.wav")); fight.setLooping(true); fight.setVolume(0); fight.play(); } catch (Throwable ignored) { fight = null; }
    }

    public void play(String name) { play(name, 1, 1, 0); }

    public void play(String name, float vol, float pitch, float pan) {
        Sound s = sounds.get(name);
        if (s == null || soundVol <= 0) return;
        long now = System.currentTimeMillis();
        Long last = lastPlayed.get(name);
        if (last != null && now - last < (name.equals("gun") ? 25 : 40)) return;
        lastPlayed.put(name, now);
        try { s.play(Math.min(1, vol * soundVol), pitch, Math.max(-1, Math.min(1, pan))); } catch (Throwable ignored) {}
    }

    /** Play at a world position heard from the listener; quieter with distance, panned left/right. */
    public void playAt(String name, float dist, float side, float pitch) {
        float v = 1f / (1f + dist / 40f);
        if (v < 0.04f) return;
        play(name, v, pitch, side);
    }

    /** Continuous beds: engine pitch follows speed, rain level follows the setting. */
    public void beds(float engineVol, float enginePitch, float rainVol) {
        try {
            if (engine != null) {
                if (engineId == -1) engineId = engine.loop(0);
                engine.setVolume(engineId, engineVol * soundVol);
                engine.setPitch(engineId, Math.max(0.5f, Math.min(2f, enginePitch)));
            }
            if (rain != null) {
                if (rainId == -1) rainId = rain.loop(0);
                rain.setVolume(rainId, rainVol * soundVol);
            }
        } catch (Throwable ignored) {}
    }

    public void update(float dt) {
        float tm = "menu".equals(mode) ? 1 : 0, tc = "cruise".equals(mode) ? 1 : 0, tf = "fight".equals(mode) ? 1 : 0;
        float k = Math.min(1, dt * 0.8f);
        menuVol += (tm - menuVol) * k;
        cruiseVol += (tc - cruiseVol) * k;
        fightVol += (tf - fightVol) * k;
        try {
            if (menu != null) menu.setVolume(menuVol * musicVol);
            if (cruise != null) cruise.setVolume(cruiseVol * musicVol * 0.8f);
            if (fight != null) fight.setVolume(fightVol * musicVol * 0.8f);
        } catch (Throwable ignored) {}
    }

    public void dispose() {
        for (Sound s : sounds.values()) s.dispose();
        if (engine != null) engine.dispose();
        if (rain != null) rain.dispose();
        if (menu != null) menu.dispose();
        if (cruise != null) cruise.dispose();
        if (fight != null) fight.dispose();
    }
}
