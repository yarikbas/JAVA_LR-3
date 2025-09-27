package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Stabber — фінішер ближнього бою:
 * Execute (2 AP): якщо HP цілі < 50% від maxHP → добиває; інакше наносить фіксовані 100 шкоди.
 * Перевіряє alive/AP/range/LoS і повертає витрачені AP.
 */
public class StabberDroid extends Droid {

    public static final int EXECUTE_AP_COST = 2;
    public static final int EXECUTE_THRESHOLD_PCT = 50; // поріг добивання
    public static final int EXECUTE_DAMAGE = 100;       // шкода, якщо не добили

    public StabberDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        // range=1 — ближній бій у сусідню клітинку (Chebyshev)
        super("Stabber", 15, 20, 80, 3, 1, 1);
        setDistanceMetric(DistanceMetric.CHEBYSHEV);
    }

    public int getExecuteCost() { return EXECUTE_AP_COST; }

    /**
     * Execute: якщо HP цілі < 50% → знімаємо решту HP; інакше — 100 dmg.
     * @return витрачені AP (0, якщо не відбулося)
     */
    public int execute(Droid target, BattleField bf, int availableAp, boolean requireLoS) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < EXECUTE_AP_COST) return 0;
        if (!isInRange(target)) return 0;
        if (requireLoS && bf != null && !canSeeTarget(bf, target)) return 0;

        int threshold = Math.max(1, target.getMaxHp() * EXECUTE_THRESHOLD_PCT / 100);

        if (target.getHp() < threshold) {
            // добивання: знімаємо рівно стільки, скільки залишилось
            target.receiveDamage(target.getHp());
            onAttackDealt(target, target.getHp());
        } else {
            target.receiveDamage(EXECUTE_DAMAGE);
            onAttackDealt(target, EXECUTE_DAMAGE);
        }
        return EXECUTE_AP_COST;
    }

    @Override
    public String toString() {
        return super.toString()
                + " execCost=" + EXECUTE_AP_COST
                + " execThresh=" + EXECUTE_THRESHOLD_PCT + "%";
    }
}
