package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Stabber — умовний ассасін.
 * Активка: Execute (2 AP) — якщо ціль має <50% HP → добиває; інакше наносить 100 dmg. Меле-дія (range 1).
 */
public class StabberDroid extends Droid {

    public static final int EXECUTE_AP_COST = 2;
    public static final int EXECUTE_FLAT_DAMAGE = 100;
    public static final int EXECUTE_THRESHOLD_PCT = 50;

    public StabberDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Stabber", 15, 70, 15, 2, 1, 1); // меле
    }

    public int execute(Droid target, BattleField bf, int availableAp, boolean requireLoS) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < EXECUTE_AP_COST) return 0;

        // Меле: потрібен range 1
        if (!isInRange(target)) return 0;
        if (requireLoS && bf != null && !canSeeTarget(bf, target)) return 0;

        int thrHp = target.getMaxHp() * EXECUTE_THRESHOLD_PCT / 100;
        if (target.getHp() < Math.max(1, thrHp)) {
            // гарантований добив
            target.receiveDamage(target.getHp());
        } else {
            target.receiveDamage(EXECUTE_FLAT_DAMAGE);
        }
        onAttackDealt(target, EXECUTE_FLAT_DAMAGE);
        return EXECUTE_AP_COST;
    }
}
