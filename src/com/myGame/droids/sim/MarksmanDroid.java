package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Клас {@code MarksmanDroid} — точковий дамагер із підготовчим бафом пострілу.
 *
 * <h2>Механіка Aim</h2>
 * <ul>
 *   <li><b>Активна дія:</b> {@link #startAim(int)} — коштує {@value #AIM_AP_COST} AP і
 *       вмикає баф «Aim» на <b>один наступний постріл</b>.</li>
 *   <li>Коли «Aim» активний, базова атака отримує +{@value #AIM_BONUS_PCT}% до шкоди
 *       (див. {@link #attack(Droid, BattleField, int)}), після чого баф <b>зникає</b>.</li>
 *   <li>Нереалізований баф «Aim» <b>скидається</b> на початку власного ходу
 *       (контролер бою викликає {@link #onEndOfTurn()} саме на старті ходу Marksman — див. інтеграцію).</li>
 *   <li>«Aim» не стакається: повторна активація під час дії бафа неможлива.</li>
 * </ul>
 *
 * <p><b>Інтеграція з контролером:</b>
 * Контролер має викликати {@link #onEndOfTurn()} на ПОЧАТКУ ходу Marksman, щоб гарантовано
 * знімати «прострочений» баф, який перейшов би між ходами.</p>
 */
public class MarksmanDroid extends Droid {

    /** Вартість активації «Aim» у AP. */
    public static final int AIM_AP_COST = 1;
    /** Відсотковий бонус шкоди до наступного пострілу під «Aim». */
    public static final int AIM_BONUS_PCT = 50;

    /** Прапорець активного бафа «Aim». */
    private boolean aimActive = false;

    /**
     * Створює Marksman з фіксованими статами.
     * <ul>
     *   <li>name: {@code "Marksman"}</li>
     *   <li>cost: {@code 35}</li>
     *   <li>maxHp: {@code 80}</li>
     *   <li>dmg: {@code 25}</li>
     *   <li>ms: {@code 1}</li>
     *   <li>range: {@code 4}</li>
     *   <li>attackApCost: {@code 1}</li>
     * </ul>
     */
    public MarksmanDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Marksman", 35, 80, 25, 1, 4, 1);
    }

    /**
     * @return {@code true}, якщо баф «Aim» активний просто зараз
     */
    public boolean isAimActive() { return aimActive; }

    /**
     * Активувати «Aim» на <b>один</b> наступний постріл.
     *
     * <p>Успішна активація можлива, якщо юніт живий, баф зараз неактивний
     * та доступно щонайменше {@value #AIM_AP_COST} AP.</p>
     *
     * @param availableAp доступні AP на цей момент
     * @return витрачені AP ({@value #AIM_AP_COST}) або 0, якщо активація не відбулася
     */
    public int startAim(int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < AIM_AP_COST) return 0;
        if (aimActive) return 0; // не стакаємо
        aimActive = true;
        return AIM_AP_COST;
    }

    /**
     * Скидання невикористаного «Aim».
     *
     * <p><b>Примітка:</b> у нашій інтеграції контролер бою викликає цей метод
     * саме на ПОЧАТКУ власного ходу Marksman — щоб баф не переносився через ходи.</p>
     */
    public void onEndOfTurn() {
        // BattleController викликає це на початку нашого ходу
        aimActive = false;
    }

    /**
     * Базова атака з урахуванням «Aim».
     *
     * <p>Перевіряє: живість, достатність AP, дальність (за {@link #getDistanceMetric()}),
     * лінію огляду через карту. Якщо «Aim» активний — додає
     * +{@value #AIM_BONUS_PCT}% до базової шкоди і відразу вимикає баф.</p>
     *
     * @param target       ціль
     * @param bf           карта для перевірки LoS (може бути {@code null}, тоді LoS не перевіряється)
     * @param availableAp  доступні AP
     * @return витрачені AP ({@link #getAttackApCost()}) або 0, якщо атака не відбулася
     */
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

    /**
     * Рядкове представлення з індикатором стану «Aim».
     *
     * @return стан дроїда у вигляді тексту
     */
    @Override
    public String toString() {
        return super.toString() + " aim=" + (aimActive ? "ON" : "OFF");
    }
}
