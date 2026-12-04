package com.saedarm.dgan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

/** Settings and progression in libGDX Preferences. */
public class Save {
    private final Preferences p = Gdx.app.getPreferences("dgan");

    public int sound = p.getInteger("sound", 80);      // 0..100
    public int music = p.getInteger("music", 60);
    public int rain = p.getInteger("rain", 2);         // 0 off, 1 light, 2 heavy
    public boolean fullscreen = p.getBoolean("fullscreen", false);
    public boolean showFps = p.getBoolean("showFps", false);
    public boolean cockpit = p.getBoolean("cockpit", false);
    public int best = p.getInteger("best", 0);
    public int runs = p.getInteger("runs", 0);
    public int bestChase = p.getInteger("bestChase", 0);
    public int bestDogfight = p.getInteger("bestDogfight", 0);
    public boolean effects = p.getBoolean("effects", true);
    public boolean blur = p.getBoolean("blur", true);
    public int lifetime = p.getInteger("lifetime", 0);

    public void flush() {
        p.putInteger("sound", sound); p.putInteger("music", music); p.putInteger("rain", rain);
        p.putBoolean("fullscreen", fullscreen); p.putBoolean("showFps", showFps); p.putBoolean("cockpit", cockpit);
        p.putInteger("best", best); p.putInteger("runs", runs);
        p.putInteger("bestChase", bestChase); p.putInteger("bestDogfight", bestDogfight);
        p.putBoolean("effects", effects); p.putBoolean("blur", blur); p.putInteger("lifetime", lifetime);
        p.flush();
    }
}
