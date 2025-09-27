package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

import java.util.List;
import java.util.function.Predicate;

/**
 * Клас {@code KamikazeDroid} — юніт із механікою вибуху.
 *
 * <h2>Механіка</h2>
 * <ul>
 *   <li><b>Активна дія:</b> {@link #selfDestruct(List, BattleField, boolean, Predicate, int)} —
 *       коштує {@value #SELF_AP_COST} AP, одразу здійснює вибух навколо себе
 *       із шкодою {@value #EXPLOSION_DAMAGE} у <i>Chebyshev</i>-радіусі
 *       {@value #EXPLOSION_RADIUS}, після чого юніт помирає.</li>
 *   <li><b>Пасивно:</b> якщо юніт помирає від зовнішньої шкоди і ще не вибухав,
 *       контролер бою має викликати {@link #explode(List, BattleField, boolean, Predicate)}
 *       (див. його інтеграцію через «after-damage hooks» у контролері).</li>
 *   <li>Повторний вибух неможливий — прапорець {@link #exploded} блокує повторні виклики.</li>
 * </ul>
 *
 * <p>Радіус вибуху вимірюється за метрикою Chebyshev:
 * {@code max(|dx|, |dy|) <= EXPLOSION_RADIUS}.</p>
 */
public class KamikazeDroid extends Droid {

    /** Вартість активного самопідриву в AP. */
    public static final int SELF_AP_COST = 2;
    /** Шкода вибуху по цілях у радіусі. */
    public static final int EXPLOSION_DAMAGE = 80;
    /** Радіус вибуху за Chebyshev-метрикою. */
    public static final int EXPLOSION_RADIUS = 1;

    /** Прапорець, що вибух уже відбувся (запобігає повторному). */
    private boolean exploded = false;

    /**
     * Створює Kamikaze з фіксованими статами.
     * <ul>
     *   <li>name: {@code "Kamikaze"}</li>
     *   <li>cost: {@code 20}</li>
     *   <li>maxHp: {@code 60}</li>
     *   <li>dmg: {@code 0} (базова атака не використовується)</li>
     *   <li>ms: {@code 2}</li>
     *   <li>range: {@code 1}</li>
     *   <li>attackApCost: {@code 1}</li>
     * </ul>
     */
    public KamikazeDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Kamikaze", 20, 60, 0, 2, 1, 1);
    }

    /**
     * @return чи вже відбувся вибух цього юніта
     */
    public boolean hasExploded() { return exploded; }

    /**
     * Активна здатність: самопідрив.
     *
     * <p>Витрачає {@value #SELF_AP_COST} AP, запускає {@link #explode(List, BattleField, boolean, Predicate)}
     * по заданому фільтру цілей, а потім завдає собі летальної шкоди.
     * Якщо AP недостатньо або юніт мертвий — повертає 0.</p>
     *
     * @param allUnits     список усіх юнітів на полі (живих/мертвих, фільтр відсіє потрібних)
     * @param bf           карта бою (для сумісності з інтерфейсом; тут не використовується напряму)
     * @param _log         прапорець логування (зарезервовано; поведінка логів визначається зовні)
     * @param targetFilter фільтр-умова цілей (наприклад, «тільки вороги»); може бути {@code null}
     * @param availableAp  доступні AP у викликача
     * @return витрачені AP ({@value #SELF_AP_COST}) або 0, якщо активація не відбулася
     */
    public int selfDestruct(List<Droid> allUnits,
                            BattleField bf,
                            boolean _log,
                            Predicate<Droid> targetFilter,
                            int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < SELF_AP_COST) return 0;
        explode(allUnits, bf, true, targetFilter);
        // вбиваємо себе (якщо ще живий)
        this.receiveDamage(this.getHp());
        return SELF_AP_COST;
    }

    /**
     * Здійснює вибух без списання AP (може викликатися з контролера при смерті).
     *
     * <p>Вибух наносить {@value #EXPLOSION_DAMAGE} усім цілям у радіусі
     * {@value #EXPLOSION_RADIUS}, які задовольняють {@code targetFilter} і не є цим Kamikaze.
     * Друге повторне спрацювання блокується прапорцем {@link #exploded}.</p>
     *
     * @param allUnits     всі юніти на полі
     * @param bf           карта бою (залишено для сумісності; прямого використання тут немає)
     * @param _log         прапорець логування (зарезервовано)
     * @param targetFilter умова відбору цілей (наприклад, «тільки вороги»); може бути {@code null}
     */
    public void explode(List<Droid> allUnits,
                        BattleField bf,
                        boolean _log,
                        Predicate<Droid> targetFilter) {
        if (exploded) return;
        exploded = true;
        for (Droid d : allUnits) {
            if (d == this || !d.isAlive()) continue;
            if (targetFilter != null && !targetFilter.test(d)) continue;
            int dx = Math.abs(d.getX() - this.getX());
            int dy = Math.abs(d.getY() - this.getY());
            if (Math.max(dx, dy) <= EXPLOSION_RADIUS) {
                d.receiveDamage(EXPLOSION_DAMAGE);
            }
        }
    }

    /**
     * Гачок смерті. Логіка «вибух при смерті» реалізована в контролері
     * (через after-damage hook), тому тут — без дій.
     */
    @Override
    protected void onDeath() {
        // Нічого — автотригер вибуху робить контролер через applyAfterDamageHooks(...)
    }

    /**
     * Розширене текстове представлення із прапорцем стану «exploded».
     *
     * @return рядкове представлення стану юніта
     */
    @Override
    public String toString() {
        return super.toString() + " exploded=" + exploded;
    }
}
