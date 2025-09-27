package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Bulwark — танк зі щитом:
 * - Активується за 1 AP, триває ДО наступного власного ходу (переживає ворожий хід),
 * - Під щитом: DR на вхідний урон, заборона руху, зменшення вихідного урону.
 * - На початку наступного власного ходу щит вимикається і ставиться КД.
 */
public class BulwarkDroid extends Droid {

    public static final int SHIELDED_STANCE_AP_COST = 1;
    public static final int SHIELDED_DR_PCT = 50;
    public static final int SHIELDED_OUTGOING_PENALTY_PCT = 25;
    public static final int SHIELDED_COOLDOWN_TURNS = 1;

    private boolean shieldActive = false;
    private int shieldCooldown = 0;

    public BulwarkDroid() {
        super("Bulwark", 30, 200, 20, 1, 2, 1);
    }

    public boolean isShieldActive() { return shieldActive; }
    public int getShieldCooldown() { return shieldCooldown; }

    public int startShieldedStance(int availableAp) {
        if (!isAlive()) return 0;
        if (shieldActive) return 0;
        if (shieldCooldown > 0) return 0;
        if (availableAp < SHIELDED_STANCE_AP_COST) return 0;
        shieldActive = true;
        return SHIELDED_STANCE_AP_COST;
    }

    /**
     * ВАЖЛИВО: викликати НА ПОЧАТКУ ВЛАСНОГО ХОДУ цього Bulwark.
     * Щит, увімкнений раніше, вимикається тут і ставиться КД.
     */
    public void onStartOfTurn() {
        if (shieldActive) {
            shieldActive = false;
            shieldCooldown = SHIELDED_COOLDOWN_TURNS;
        } else if (shieldCooldown > 0) {
            shieldCooldown--;
        }
    }

    /** Залишено для сумісності: якщо старий контролер викликає onEndOfTurn, нічого не робимо. */
    public void onEndOfTurn() { /* no-op (нова логіка в onStartOfTurn) */ }

    @Override
    public boolean step(BattleField bf, int dx, int dy) {
        if (shieldActive) return false; // root під щитом
        return super.step(bf, dx, dy);
    }

    @Override
    public int attack(Droid target, BattleField bf, int availableAp) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < getAttackApCost()) return 0;
        if (!isInRange(target)) return 0;
        if (bf != null && !canSeeTarget(bf, target)) return 0;

        int dealt = getDmg();
        if (shieldActive && SHIELDED_OUTGOING_PENALTY_PCT > 0) {
            dealt = Math.max(0, dealt - dealt * SHIELDED_OUTGOING_PENALTY_PCT / 100);
        }
        target.receiveDamage(dealt);
        onAttackDealt(target, dealt);
        return getAttackApCost();
    }

    @Override
    public void receiveDamage(int amount) {
        if (!isAlive() || amount <= 0) return;
        int taken = amount;
        if (shieldActive && SHIELDED_DR_PCT > 0) {
            taken = amount - amount * SHIELDED_DR_PCT / 100;
            if (taken <= 0 && amount > 0) taken = 1; // chip damage
        }
        super.receiveDamage(taken);
    }

    @Override public String toString() {
        return super.toString() + " shield=" + (shieldActive ? "ON" : "OFF") + " cd=" + shieldCooldown;
    }
}
