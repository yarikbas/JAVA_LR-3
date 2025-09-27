package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Marksman — снайперський дроїд із активом Aim:
 * - Aim (1 AP): наступна атака завдасть +50% шкоди.
 * - Aim скидається після пострілу, при русі, або наприкінці ходу.
 * - Атака використовує перевірки дальності/LoS і витрату AP з базового дизайну.
 */
public class MarksmanDroid extends Droid {

    // Балансні константи
    public static final int AIM_AP_COST = 1;
    public static final int AIM_DAMAGE_BONUS_PCT = 50;

    private boolean aimBuff = false;

    public MarksmanDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Marksman", 35, 60, 50, 1, 4, 1);
        // Для стрільця логічно лишити Chebyshev або перейти на EUCLIDEAN — залишимо Chebyshev за замовчуванням.
    }

    // ---------- Публічний інтерфейс дій ----------

    /** Спроба активувати Aim; повертає витрачені AP (0 якщо не вдалось). */
    public int startAim(int availableAp) {
        if (!isAlive()) return 0;
        if (aimBuff) return 0; // уже прицілений
        if (availableAp < AIM_AP_COST) return 0;
        aimBuff = true;
        return AIM_AP_COST;
    }

    /** Чи активний Aim зараз. */
    public boolean isAiming() { return aimBuff; }

    /** Викликати наприкінці ходу цього юніта. */
    public void onEndOfTurn() { aimBuff = false; }

    // ---------- Перекриття базової поведінки ----------

    /** Рух скасовує прицілювання. */
    @Override
    public boolean step(BattleField bf, int dx, int dy) {
        boolean moved = super.step(bf, dx, dy);
        if (moved && aimBuff) aimBuff = false;
        return moved;
    }

    /**
     * Постріл із врахуванням Aim. Перевіряє alive/AP/range/LoS.
     * Повертає витрачені AP (0, якщо атака не відбулась).
     */
    @Override
    public int attack(Droid target, BattleField bf, int availableAp) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < getAttackApCost()) return 0;
        if (!isInRange(target)) return 0;
        if (bf != null && !canSeeTarget(bf, target)) return 0;

        int dmg = getDmg();
        if (aimBuff && AIM_DAMAGE_BONUS_PCT > 0) {
            dmg = dmg + dmg * AIM_DAMAGE_BONUS_PCT / 100;
        }
        aimBuff = false; // знімаємо баф після пострілу

        target.receiveDamage(dmg);
        onAttackDealt(target, dmg);
        return getAttackApCost();
    }

    @Override
    public String toString() {
        return super.toString() + " aim=" + (aimBuff ? "ON" : "OFF");
    }
}
