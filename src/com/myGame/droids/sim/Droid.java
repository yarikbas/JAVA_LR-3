package com.myGame.droids.sim;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Базовий клас Droid — від нього наслідуються всі конкретні дроїди.
 */
public abstract class Droids {
    private static int counter = 1;

    protected final String id = "D" + counter++;
    protected final String name;

    // стати
    protected final int cost;
    protected final int maxHp;
    protected int hp;
    protected final int dmg;
    protected final int ms;      // movement speed
    protected final int range;   // attack range

    // ціна базової атаки
    protected final int attackApCost;

    // позиція / стан
    protected int x, y;
    protected boolean alive = true;

    public Droids(String name, int cost, int maxHp, int dmg, int ms, int range, int attackApCost) {
        this.name = name;
        this.cost = cost;
        this.maxHp = maxHp;
        this.hp = maxHp;
        this.dmg = dmg;
        this.ms = ms;
        this.range = range;
        this.attackApCost = attackApCost;
    }

    // ─── getters ───
    public String getId() { return id; }
    public String getName() { return name; }
    public int getCost() { return cost; }
    public int getMaxHp() { return maxHp; }
    public int getHp() { return hp; }
    public int getDmg() { return dmg; }
    public int getMs() { return ms; }
    public int getRange() { return range; }
    public int getAttackApCost() { return attackApCost; }
    public int getX() { return x; }
    public int getY() { return y; }
    public boolean isAlive() { return alive; }

    public void placeAt(int x, int y) { this.x = x; this.y = y; }

    public void receiveDamage(int amount) {
        hp -= amount;
        if (hp <= 0) {
            alive = false;
            onDeath();
        }
    }

    protected void onDeath() {}

    /** базова атака (без списання AP тут) */
    public void attack(Droids target) {
        if (!alive || target == null || !target.isAlive()) return;
        target.receiveDamage(dmg);
    }

    @Override
    public String toString() {
        return name + " [" + id + "] HP=" + hp + "/" + maxHp + " (atkCost=" + attackApCost + ")";
    }
}

