package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Kamikaze — юніт одноразової атаки вибухом.
 * Може підірватися активною дією (за AP) або дати вибух на смерті — за рішенням контролера бою.
 *
 * Фічі:
 * - Витрати AP на самопідрив (selfDestruct) і повернення фактично витрачених AP.
 * - Захист від повторного/подвійного вибуху (hasExploded).
 * - Опціональна перевірка лінії огляду (LoS) через BattleField.
 * - Фільтр цілей (наприклад, щоб не шкодити союзникам).
 */
public class KamikazeDroid extends Droid {

    // ---------------- Балансні константи ----------------
    public static final int SELF_DESTRUCT_AP_COST = 2;
    public static final int EXPLOSION_RADIUS = 1;   // Чебишевська відстань (8-напрямів)
    public static final int EXPLOSION_DAMAGE = 80;  // Шкода по цілях у радіусі

    // Якщо хочеш фоллоф, можна зробити функцію getExplosionDamageAtDistance(d)
    // і зменшувати шкоду на дистанції.

    // ---------------- Стан ----------------
    private boolean hasExploded = false;

    public KamikazeDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Kamikaze", 20, 50, 10, 2, 1, 1);
        // Для перевірки дальності/радіуса зручно мати Chebyshev:
        setDistanceMetric(DistanceMetric.CHEBYSHEV);
    }

    /** Чи вже було виконано вибух (щоб не дублювати). */
    public boolean hasExploded() { return hasExploded; }

    /** Вартість AP на активний самопідрив. */
    public int getSelfDestructCost() { return SELF_DESTRUCT_AP_COST; }

    /**
     * Активна дія: підірватися (шкода по всіх цілях у радіусі) і померти.
     * @param all            усі юніти на полі (контролер бою дає цей список)
     * @param bf             карта для LoS (може бути null — тоді LoS не перевіряємо)
     * @param requireLoS     якщо true — кожну ціль перевіряємо на лінію огляду
     * @param targetFilter   кого вражати (напр., d -> d.isEnemyOf(this)); якщо null — б’ємо всіх, окрім себе
     * @param availableAp    доступні AP цього ходу
     * @return               витрачені AP (0, якщо не спрацювало)
     */
    public int selfDestruct(List<Droid> all,
                            BattleField bf,
                            boolean requireLoS,
                            Predicate<Droid> targetFilter,
                            int availableAp) {

        if (!isAlive() || hasExploded) return 0;
        if (availableAp < SELF_DESTRUCT_AP_COST) return 0;

        explode(all, bf, requireLoS, targetFilter);
        // Власна смерть (акуратно, без Integer.MAX_VALUE)
        hasExploded = true;
        super.receiveDamage(getHp()); // гарантовано 0 HP і onDeath()
        return SELF_DESTRUCT_AP_COST;
    }

    /**
     * Пасивний вибух при смерті — зазвичай викликається контролером бою,
     * який має доступ до списку юнітів і карти. Базовий onDeath() не знає про all/bf,
     * тому тут лише прапорець; сам виклик зроби зовні в момент фіксації смерті.
     */
    @Override
    protected void onDeath() {
        // Нічого не робимо тут. Щоб був "вибух на смерті", контролер бою має викликати:
        // if (kamikaze.isAlive()==false && !kamikaze.hasExploded()) kamikaze.explode(all, bf, requireLoS, filter);
        // А потім позначити hasExploded=true (або це зробить explode()).
    }

    /**
     * Вибух без витрати AP — застосовує шкоду по цілях на мапі згідно з правилами.
     * Можна викликати як активну частину (selfDestruct), так і пасив на смерті (контролером бою).
     */
    public void explode(List<Droid> all,
                        BattleField bf,
                        boolean requireLoS,
                        Predicate<Droid> targetFilter) {
        if (!isAlive() && hasExploded) return; // уже вибухав — повторно не треба
        Objects.requireNonNull(all, "all");

        for (Droid d : all) {
            if (d == this || !d.isAlive()) continue;
            if (targetFilter != null && !targetFilter.test(d)) continue;

            int dx = Math.abs(d.getX() - this.getX());
            int dy = Math.abs(d.getY() - this.getY());
            int chebyshev = Math.max(dx, dy);
            if (chebyshev > EXPLOSION_RADIUS) continue;

            if (requireLoS && bf != null && !bf.hasLineOfSight(this.getX(), this.getY(), d.getX(), d.getY()))
                continue;

            int dmg = getExplosionDamageAtDistance(chebyshev);
            if (dmg > 0) d.receiveDamage(dmg);
        }
        hasExploded = true;
    }

    /** Якщо захочеш фоллоф — зміни формулу тут. Поки що вся шкода рівна в межах радіуса. */
    protected int getExplosionDamageAtDistance(int chebyshevDistance) {
        return EXPLOSION_DAMAGE;
    }

    @Override
    public String toString() {
        return super.toString() + " exploded=" + hasExploded;
    }
}
