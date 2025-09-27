package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Shocker — контролер із двома активами:
 *  - Shock (1 AP): 15 dmg + Slow (типово 50% на 1 хід).
 *  - StunBlast (2 AP): 30 dmg + Stun (на 1 хід), має КД.
 *
 * Накладання статусів делегується у зовнішній менеджер (StatusApplier),
 * бо базовий Droid не знає про стани. Контролер бою передає аплаєр.
 *
 * ВАЖЛИВО: викликай onEndOfTurn() РІВНО ОДИН РАЗ наприкінці ходу цього юніта,
 * щоб зменшити кулдаун стан-бласту.
 */
public class ShockerDroid extends Droid {

    // ───────────── Балансні константи ─────────────
    public static final int SHOCK_AP_COST = 1;
    public static final int SHOCK_DAMAGE = 15;
    public static final int SHOCK_SLOW_PCT = 50;
    public static final int SHOCK_SLOW_TURNS = 1;

    public static final int STUN_BLAST_AP_COST = 2;
    public static final int STUN_BLAST_DAMAGE = 30;
    public static final int STUN_TURNS = 1;
    public static final int STUN_COOLDOWN_TURNS = 1; // КД між StunBlast

    // ───────────── Стан ─────────────
    private int stunCooldown = 0;

    public ShockerDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Shocker", 30, 80, 15, 2, 2, 1);
        // За замовчуванням у базовому Droid метрика CHEBYSHEV — добре для дальності 2
    }

    /** Скільки ходів ще КД на StunBlast. */
    public int getStunCooldown() { return stunCooldown; }

    /** Викликати РІВНО ОДИН РАЗ наприкінці ходу цього юніта. */
    public void onEndOfTurn() {
        if (stunCooldown > 0) stunCooldown--;
    }

    // ───────────── Активні дії ─────────────

    /**
     * Shock: 15 dmg + Slow. Вартість: 1 AP.
     * Перевіряє alive/AP/range/LoS. Повертає витрачені AP (0 — якщо не відбулося).
     *
     * @param target      ціль
     * @param bf          карта для LoS (може бути null, тоді LoS не перевіряється)
     * @param availableAp скільки AP є у викликача на цю дію
     * @param applier     менеджер статусів (не null, якщо хочеш slow)
     * @param requireLoS  чи потрібна пряма видимість
     */
    public int shock(Droid target,
                     BattleField bf,
                     int availableAp,
                     StatusApplier applier,
                     boolean requireLoS) {

        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < SHOCK_AP_COST) return 0;
        if (!isInRange(target)) return 0;
        if (requireLoS && bf != null && !canSeeTarget(bf, target)) return 0;

        target.receiveDamage(SHOCK_DAMAGE);
        if (applier != null) {
            applier.applySlow(target, SHOCK_SLOW_PCT, SHOCK_SLOW_TURNS);
        }
        onAttackDealt(target, SHOCK_DAMAGE);
        return SHOCK_AP_COST;
    }

    /**
     * StunBlast: 30 dmg + Stun. Вартість: 2 AP. Має кулдаун.
     * Перевіряє alive/AP/range/LoS/КД. Повертає витрачені AP (0 — якщо не відбулося).
     *
     * @param target      ціль
     * @param bf          карта для LoS (може бути null)
     * @param availableAp скільки AP є у викликача на цю дію
     * @param applier     менеджер статусів (не null, якщо хочеш stun)
     * @param requireLoS  чи потрібна пряма видимість
     */
    public int stunBlast(Droid target,
                         BattleField bf,
                         int availableAp,
                         StatusApplier applier,
                         boolean requireLoS) {

        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < STUN_BLAST_AP_COST) return 0;
        if (stunCooldown > 0) return 0;
        if (!isInRange(target)) return 0;
        if (requireLoS && bf != null && !canSeeTarget(bf, target)) return 0;

        target.receiveDamage(STUN_BLAST_DAMAGE);
        if (applier != null) {
            applier.applyStun(target, STUN_TURNS);
        }
        onAttackDealt(target, STUN_BLAST_DAMAGE);
        stunCooldown = STUN_COOLDOWN_TURNS;
        return STUN_BLAST_AP_COST;
    }

    @Override
    public String toString() {
        return super.toString() + " stunCD=" + stunCooldown;
    }

    // ───────────── Контракт статус-системи ─────────────
    /**
     * Мінімальний контракт для накладання статусів. Реалізується твоїм контролером/менеджером статусів.
     * Якщо менеджера ще нема — можеш передавати null у shock()/stunBlast(), тоді накладання просто пропуститься.
     */
    public interface StatusApplier {
        /** Накласти Slow на ціль. @param percent уповільнення %, 0..100; @param turns тривалість у повних ходах цілі. */
        void applySlow(Droid target, int percent, int turns);
        /** Накласти Stun на ціль. @param turns тривалість у повних ходах цілі. */
        void applyStun(Droid target, int turns);
    }
}
