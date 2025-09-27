package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Marksman — точковий дамагер.
 * Активка: Aim (1 AP) — посилює наступний постріл цього юніта на +50% dmg.
 * Баф не переноситься між ходами (скидається на початку власного ходу).
 */
public class MarksmanDroid extends Droid {

    public static final int AIM_AP_COST = 1;
    public static final int AIM_BONUS_PCT = 50;

    private boolean aimActive = false;

    public MarksmanDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Marksman", 35, 80, 25, 1, 4, 1);
    }

    /** Чи активний баф Aim просто зараз. */
    public boolean isAimActive() { return aimActive; }

    /** Увімкнути прицілювання на один наступний постріл. */
    public int startAim(int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < AIM_AP_COST) return 0;
        if (aimActive) return 0; // не стакуємо
        aimActive = true;
        return AIM_AP_COST;
    }

    /** Скидаємо незатребуваний приціл на початку власного ходу. */
    public void onEndOfTurn() {
        // BattleController викликає це на початку нашого ходу
        aimActive = false;
    }

    @Override
    public int attack(Droid target, BattleField bf, int availableAp) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < getAttackApCost()) return 0;
        if (!isInRange(target)) return 0;
        if (bf != null && !canSeeTarget(bf, target)) return 0;

        int dealt = getDmg();
        if (aimActive) {
            dealt = dealt + dealt * AIM_BONUS_PCT / 100;
            aimActive = false; // витратили баф
        }
        target.receiveDamage(dealt);
        onAttackDealt(target, dealt);
        return getAttackApCost();
    }

    @Override
    public String toString() {
        return super.toString() + " aim=" + (aimActive ? "ON" : "OFF");
    }
}
