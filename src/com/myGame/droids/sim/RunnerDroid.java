package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Runner — мобільний скаут.
 * Активка: Evade (1 AP) — зменшує вхідну шкоду на 30% до початку наступного власного ходу (переживає ворожий хід).
 */
public class RunnerDroid extends Droid {

    public static final int EVADE_AP_COST = 1;
    public static final int EVADE_DR_PCT = 30;

    private boolean evadeActive = false;

    public RunnerDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Runner", 30, 70, 15, 3, 1, 1);
    }

    public boolean isEvadeActive() { return evadeActive; }

    public int startEvade(int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < EVADE_AP_COST) return 0;
        if (evadeActive) return 0;
        evadeActive = true;
        return EVADE_AP_COST;
    }

    /** Скидаємо ухил на початку власного ходу (ефект триває крізь ворожий). */
    public void onEndOfTurn() {
        // Викликається BattleController на початку нашого ходу
        if (evadeActive) evadeActive = false;
    }

    @Override
    public void receiveDamage(int amount) {
        if (!isAlive() || amount <= 0) return;
        int taken = amount;
        if (evadeActive && EVADE_DR_PCT > 0) {
            taken = amount - amount * EVADE_DR_PCT / 100;
            if (taken <= 0 && amount > 0) taken = 1;
        }
        super.receiveDamage(taken);
    }

    @Override
    public String toString() {
        return super.toString() + " evade=" + (evadeActive ? "ON" : "OFF");
    }
}
