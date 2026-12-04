package com.saedarm.dgan;

/** Headless balance runs with bots, no window. gradlew core:sim -Pruns=100 */
public class Sim {
    public static void main(String[] args) {
        int runs = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        System.out.println("== Taxi shift (5 min) ==");
        shift("Good bot  (skill 1.0)", runs, 1.0f, false);
        shift("Okay bot  (skill 0.5)", runs, 0.5f, false);
        shift("Naive bot (flies at 60, ignores towers)", runs, 1.0f, true);
        System.out.println("== Dogfight (until shot down, capped at 8 min) ==");
        dogfight("Good bot  (skill 1.0)", runs, 1.0f);
        dogfight("Okay bot  (skill 0.5)", runs, 0.5f);
        System.out.println("== Chase (capped at 4 min) ==");
        chase("Good bot  (skill 1.0)", runs, 1.0f);
        chase("Okay bot  (skill 0.5)", runs, 0.5f);
    }

    static City play(int mode, long seed, float skill, boolean naive, float capSeconds) {
        City c = new City(seed, mode);
        Bot b = new Bot(c, skill, naive, seed * 31);
        City.Input in = new City.Input();
        int cap = (int) (capSeconds * 60);
        for (int t = 0; t < cap && !c.over; t++) { b.fill(in); c.tick(in); c.events.clear(); }
        return c;
    }

    static void shift(String label, int runs, float skill, boolean naive) {
        long credits = 0, fares = 0, crashes = 0, towed = 0; float hull = 0;
        for (int i = 0; i < runs; i++) {
            City c = play(City.SHIFT, 1000 + i, skill, naive, 400);
            credits += c.credits; fares += c.fares; crashes += c.crashes; hull += c.hull; if (c.towed) towed++;
        }
        System.out.printf("  %-40s avg $%5.0f  fares %4.1f  crashes %5.1f  hull left %5.1f  towed %3.0f%%%n",
                label, credits / (float) runs, fares / (float) runs, crashes / (float) runs, hull / runs, 100f * towed / runs);
    }

    static void dogfight(String label, int runs, float skill) {
        long score = 0, waves = 0, kills = 0, down = 0; float time = 0;
        for (int i = 0; i < runs; i++) {
            City c = play(City.DOGFIGHT, 2000 + i, skill, false, 480);
            score += c.credits; waves += Math.max(0, c.inWave ? c.wave - 1 : c.wave); kills += c.kills; time += c.clock;
            if (c.towed) down++;
        }
        System.out.printf("  %-40s avg score %5.0f  waves cleared %4.1f  kills %5.1f  survived %4.0f s  shot down %3.0f%%%n",
                label, score / (float) runs, waves / (float) runs, kills / (float) runs, time / runs, 100f * down / runs);
    }

    static void chase(String label, int runs, float skill) {
        int won = 0, esc = 0, down = 0; float winTime = 0; long score = 0;
        for (int i = 0; i < runs; i++) {
            City c = play(City.CHASE, 3000 + i, skill, false, 240);
            if (c.won) { won++; winTime += c.clock; }
            if (c.escaped) esc++;
            if (c.towed) down++;
            score += c.credits;
        }
        System.out.printf("  %-40s caught %3.0f%%  escaped %3.0f%%  shot down %3.0f%%  avg catch time %5.1f s  avg score %5.0f%n",
                label, 100f * won / runs, 100f * esc / runs, 100f * down / runs, won > 0 ? winTime / won : 0, score / (float) runs);
    }
}
