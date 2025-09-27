package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

import java.util.List;
import java.util.function.Predicate;

/**
 * Kamikaze — самопідрив.
 * Активка: Self-Destruct (2 AP) — вибух 80 у радіусі 1 (Chebyshev). Живі вороги в зоні отримують шкоду.
 * Пасивка: On-Death Explosion — якщо загинув від атаки і ще не вибухав, вибухає автоматично.
 */
public class KamikazeDroid extends Droid {

    public static final int SELF_AP_COST = 2;
    public static final int EXPLOSION_DAMAGE = 80;
    public static final int EXPLOSION_RADIUS = 1; // Chebyshev

    private boolean exploded = false;

    public KamikazeDroid() {
        // name, cost, maxHp, dmg, ms, range, attackApCost
        super("Kamikaze", 20, 60, 0, 2, 1, 1);
    }

    public boolean hasExploded() { return exploded; }

    /** Активний самопідрив. Повертає витрачені AP (0 якщо не вдалось). */
    public int selfDestruct(List<Droid> allUnits,
                            BattleField bf,
                            boolean _log,
                            Predicate<Droid> targetFilter,
                            int availableAp) {
        if (!isAlive()) return 0;
        if (availableAp < SELF_AP_COST) return 0;
        explode(allUnits, bf, true, targetFilter);
        // вбиваємо себе (якщо ще живі)
        this.receiveDamage(this.getHp());
        return SELF_AP_COST;
    }

    /** Вибух без списання AP (може викликатись з контролера при смерті). */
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

    @Override
    protected void onDeath() {
        // Нічого — автотригер вибуху робить контролер через applyAfterDamageHooks(...)
    }

    @Override
    public String toString() {
        return super.toString() + " exploded=" + exploded;
    }
}
