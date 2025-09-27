package com.myGame.droids.sim;

import com.myGame.droids.map.BattleField;

/**
 * Shocker:
 *  - Shock (1 AP): 15 dmg + Slow (50% на 1 хід)
 *  - StunBlast (2 AP): 30 dmg + Stun (1 хід), з кулдауном
 * Стани накладає зовнішній StatusManager (передається як applier).
 */
public class ShockerDroid extends Droid {

    public static final int SHOCK_AP_COST = 1;
    public static final int SHOCK_DAMAGE = 15;
    public static final int SHOCK_SLOW_PCT = 50;
    public static final int SHOCK_SLOW_TURNS = 1;

    public static final int STUN_BLAST_AP_COST = 2;
    public static final int STUN_BLAST_DAMAGE = 30;
    public static final int STUN_TURNS = 1;
    public static final int STUN_COOLDOWN_TURNS = 1;

    private int stunCooldown = 0;

    public ShockerDroid() { super("Shocker", 30, 80, 15, 2, 2, 1); }

    public int getStunCooldown() { return stunCooldown; }

    /** Викликати наприкінці ХОДУ цього юніта — зменшує CD. */
    public void onEndOfTurn() { if (stunCooldown > 0) stunCooldown--; }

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

    @Override public String toString() { return super.toString() + " stunCD=" + stunCooldown; }

    /** Контракт менеджера статусів. */
    public interface StatusApplier {
        void applySlow(Droid target, int percent, int turns);
        void applyStun(Droid target, int turns);
    }
}
