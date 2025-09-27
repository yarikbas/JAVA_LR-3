package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Клас {@code ShockerDroid} — контролер із двома активними здібностями:
 *
 * <h2>Здібності</h2>
 * <ul>
 *   <li><b>Shock</b> ({@link #shock(Droid, BattleField, int, StatusApplier, boolean)}):
 *     завдає {@value #SHOCK_DAMAGE} шкоди та накладає {@code Slow}
 *     на {@value #SHOCK_SLOW_TURNS} хід(и) із величиною сповільнення
 *     {@value #SHOCK_SLOW_PCT}%.
 *     Вартість: {@value #SHOCK_AP_COST} AP.</li>
 *   <li><b>StunBlast</b> ({@link #stunBlast(Droid, BattleField, int, StatusApplier, boolean)}):
 *     завдає {@value #STUN_BLAST_DAMAGE} шкоди та накладає {@code Stun}
 *     на {@value #STUN_TURNS} хід(и). Має кулдаун у
 *     {@value #STUN_COOLDOWN_TURNS} хід(и).
 *     Вартість: {@value #STUN_BLAST_AP_COST} AP.</li>
 * </ul>
 *
 * <h2>Статуси</h2>
 * <p>Накладання статусів делегується у зовнішній менеджер —
 * інтерфейс {@link StatusApplier}. Контролер бою передає його екземпляр при виклику
 * {@code shock}/{@code stunBlast}. Якщо {@code applier == null}, накладання статусів пропускається,
 * але шкода все одно застосовується.</p>
 *
 * <h2>Перевірки</h2>
 * <ul>
 *   <li>Живість атакуючого/цілі.</li>
 *   <li>Достатність AP (порівняно з {@link #SHOCK_AP_COST} / {@link #STUN_BLAST_AP_COST}).</li>
 *   <li>Дальність за метрикою юніта ({@link Droid#getDistanceMetric()}).</li>
 *   <li>Лінія огляду (якщо {@code requireLoS == true}) через {@link BattleField#hasLineOfSight(int, int, int, int)}.</li>
 *   <li>Кулдаун для {@code StunBlast}.</li>
 * </ul>
 *
 * <h2>Життєвий цикл кулдауну</h2>
 * <p>Контролер бою має викликати {@link #onEndOfTurn()} наприкінці ходу Shocker —
 * це зменшує лічильник кулдауну {@code StunBlast} на 1.</p>
 */
public class ShockerDroid extends Droid {

    /** Вартість Shock у AP. */
    public static final int SHOCK_AP_COST = 1;
    /** Шкода від Shock. */
    public static final int SHOCK_DAMAGE = 15;
    /** Величина сповільнення Slow від Shock, у відсотках. */
    public static final int SHOCK_SLOW_PCT = 50;
    /** Тривалість Slow від Shock, у ходах. */
    public static final int SHOCK_SLOW_TURNS = 1;

    /** Вартість StunBlast у AP. */
    public static final int STUN_BLAST_AP_COST = 2;
    /** Шкода від StunBlast. */
    public static final int STUN_BLAST_DAMAGE = 30;
    /** Тривалість Stun, у ходах. */
    public static final int STUN_TURNS = 1;
    /** Кулдаун StunBlast, у ходах. */
    public static final int STUN_COOLDOWN_TURNS = 1;

    /** Поточний кулдаун StunBlast (ходи до готовності). */
    private int stunCooldown = 0;

    /**
     * Створює Shocker з фіксованими статами:
     * name: {@code "Shocker"}, cost: 30, maxHp: 80, dmg: 15, ms: 2, range: 2, attackApCost: 1.
     */
    public ShockerDroid() { super("Shocker", 30, 80, 15, 2, 2, 1); }

    /**
     * @return скільки ходів залишилось кулдауну {@code StunBlast}
     */
    public int getStunCooldown() { return stunCooldown; }

    /**
     * Викликати наприкінці ХОДУ цього юніта (контролером бою), щоб зменшити кулдаун {@code StunBlast}.
     * Якщо кулдаун вже дорівнює нулю — нічого не відбувається.
     */
    public void onEndOfTurn() { if (stunCooldown > 0) stunCooldown--; }

    /**
     * Виконує дію <b>Shock</b>: завдає {@value #SHOCK_DAMAGE} шкоди і накладає {@code Slow}.
     *
     * <p>Перевіряє живість, AP, дальність, а також LoS якщо {@code requireLoS == true}.
     * Якщо {@code applier != null}, викликає {@link StatusApplier#applySlow(Droid, int, int)}.</p>
     *
     * @param target       ціль атаки
     * @param bf           карта (для перевірки лінії огляду)
     * @param availableAp  доступні AP
     * @param applier      менеджер статусів або {@code null} (тоді статус не накладається)
     * @param requireLoS   чи вимагати лінію огляду
     * @return витрачені AP ({@value #SHOCK_AP_COST}) або 0, якщо дія не відбулась
     */
    public int shock(Droid target, BattleField bf, int availableAp, StatusApplier applier, boolean requireLoS) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < SHOCK_AP_COST) return 0;
        if (!isInRange(target)) return 0;
        if (requireLoS && bf != null && !canSeeTarget(bf, target)) return 0;

        target.receiveDamage(SHOCK_DAMAGE);
        if (applier != null) applier.applySlow(target, SHOCK_SLOW_PCT, SHOCK_SLOW_TURNS);
        onAttackDealt(target, SHOCK_DAMAGE);
        return SHOCK_AP_COST;
    }

    /**
     * Виконує дію <b>StunBlast</b>: завдає {@value #STUN_BLAST_DAMAGE} шкоди і накладає {@code Stun}.
     *
     * <p>Перевіряє живість, AP, дальність, LoS (за потреби) та кулдаун.
     * При успіху викликає {@link StatusApplier#applyStun(Droid, int)}, а потім
     * встановлює кулдаун на {@value #STUN_COOLDOWN_TURNS} хід(и).</p>
     *
     * @param target       ціль атаки
     * @param bf           карта (для перевірки лінії огляду)
     * @param availableAp  доступні AP
     * @param applier      менеджер статусів або {@code null}
     * @param requireLoS   чи вимагати лінію огляду
     * @return витрачені AP ({@value #STUN_BLAST_AP_COST}) або 0, якщо дія не відбулась
     */
    public int stunBlast(Droid target, BattleField bf, int availableAp, StatusApplier applier, boolean requireLoS) {
        if (!isAlive() || target == null || !target.isAlive()) return 0;
        if (availableAp < STUN_BLAST_AP_COST) return 0;
        if (stunCooldown > 0) return 0;
        if (!isInRange(target)) return 0;
        if (requireLoS && bf != null && !canSeeTarget(bf, target)) return 0;

        target.receiveDamage(STUN_BLAST_DAMAGE);
        if (applier != null) applier.applyStun(target, STUN_TURNS);
        onAttackDealt(target, STUN_BLAST_DAMAGE);
        stunCooldown = STUN_COOLDOWN_TURNS;
        return STUN_BLAST_AP_COST;
    }

    /**
     * Рядкове представлення з індикатором поточного кулдауну {@code StunBlast}.
     *
     * @return текстовий стан юніта
     */
    @Override public String toString() { return super.toString() + " stunCD=" + stunCooldown; }

    /**
     * Контракт зовнішнього менеджера статусів, який накладає ефекти на дроїдів.
     *
     * <p>Імплементацію надає контролер/система статусів. Якщо такого менеджера немає,
     * в методи {@link #shock(Droid, BattleField, int, StatusApplier, boolean)} /
     * {@link #stunBlast(Droid, BattleField, int, StatusApplier, boolean)} можна передавати {@code null},
     * тоді статуси не накладатимуться (застосовується тільки шкода).</p>
     */
    public interface StatusApplier {
        /**
         * Накласти ефект {@code Slow} на ціль.
         *
         * @param target  ціль
         * @param percent відсоток сповільнення (0..100)
         * @param turns   тривалість у повних ходах цілі
         */
        void applySlow(Droid target, int percent, int turns);

        /**
         * Накласти ефект {@code Stun} на ціль.
         *
         * @param target ціль
         * @param turns  тривалість у повних ходах цілі
         */
        void applyStun(Droid target, int turns);
    }
}
