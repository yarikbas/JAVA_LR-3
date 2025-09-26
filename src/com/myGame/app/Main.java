package com.myGame.app;

import com.myGame.droids.sim.*;
import java.util.*;
import java.util.function.Supplier;


public class Main {

    static final int MAX_TEAM = 4;
    static final int BUDGET = 100;

    private static final Map<Integer, DroidFactory> CATALOG = new LinkedHashMap<>();

    static {
        CATALOG.put(1, new DroidFactory("Worker",   25, WorkerDroid::new));
        CATALOG.put(2, new DroidFactory("Bulwark",  30, BulwarkDroid::new));
        CATALOG.put(3, new DroidFactory("Runner",   30, RunnerDroid::new));
        CATALOG.put(4, new DroidFactory("Marksman", 35, MarksmanDroid::new));
        CATALOG.put(5, new DroidFactory("Stabber",  15, StabberDroid::new));
        CATALOG.put(6, new DroidFactory("Kamikaze", 20, KamikazeDroid::new));
        CATALOG.put(7, new DroidFactory("Shocker",  30, ShockerDroid::new));
    }

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);

        System.out.println("=== Droids Tactics — Console Demo ===");
        printCatalog();

        List<Droid> team1 = pickTeam(sc, "Гравець 1");
        List<Droid> team2 = pickTeam(sc, "Гравець 2");

        System.out.println("\nКоманда 1:");
        printTeam(team1);
        System.out.println("\nКоманда 2:");
        printTeam(team2);

        System.out.println("\n=== БІЙ ПОЧАВСЯ ===");
        Random rng = new Random();
        int round = 1;
        while (true) {
            System.out.println("\n--- Раунд " + round + " ---");

            doAttacks(team1, team2, rng);
            if (isTeamWiped(team2)) { System.out.println("\nПеремога: Команда 1!"); break; }

            doAttacks(team2, team1, rng);
            if (isTeamWiped(team1)) { System.out.println("\nПеремога: Команда 2!"); break; }

            round++;
        }
    }

    private static void doAttacks(List<Droid> attackers, List<Droid> defenders, Random rng) {
        for (Droid a : attackers) {
            if (!a.isAlive()) continue;
            Droid target = randomAlive(defenders, rng);
            if (target == null) return;

            System.out.printf("%s б'є %s: %d dmg%n",
                    a.getName(), target.getName(), a.getDmg());

            a.attack(target);

            if (!target.isAlive()) {
                System.out.printf(" -> %s упав (HP=0)%n", target.getName());
            } else {
                System.out.printf(" -> у %s залишилось HP=%d/%d%n",
                        target.getName(), target.getHp(), target.getMaxHp());
            }
        }
    }

    private static Droid randomAlive(List<Droid> list, Random rng) {
        List<Droid> alive = new ArrayList<>();
        for (Droid d : list) if (d.isAlive()) alive.add(d);
        if (alive.isEmpty()) return null;
        return alive.get(rng.nextInt(alive.size()));
    }

    private static boolean isTeamWiped(List<Droid> team) {
        for (Droid d : team) if (d.isAlive()) return false;
        return true;
    }

    private static void printCatalog() {
        System.out.println("\nДоступні дроїди (id — назва — HP/DMG/MS/Range — атака(AP) — вартість):");
        for (Map.Entry<Integer, DroidFactory> e : CATALOG.entrySet()) {
            Droid sample = e.getValue().creator.get();
            System.out.printf("%d) %-9s  HP=%-3d  DMG=%-3d  MS=%d  R=%d  atkAP=%d  cost=%d%n",
                    e.getKey(), sample.getName(), sample.getMaxHp(), sample.getDmg(),
                    sample.getMs(), sample.getRange(), sample.getAttackApCost(), sample.getCost());
        }
    }

    private static List<Droid> pickTeam(Scanner sc, String playerName) {
        List<Droid> team = new ArrayList<>();
        int spent = 0;

        System.out.println("\n" + playerName + ", збери команду (до 4 дроїдів, бюджет 100).");
        while (team.size() < MAX_TEAM) {
            System.out.print("Введи id дроїда або 0 щоб закінчити вибір: ");
            int id = readInt(sc);
            if (id == 0) break;

            DroidFactory f = CATALOG.get(id);
            if (f == null) { System.out.println("Невірний id."); continue; }

            if (spent + f.cost > BUDGET) {
                System.out.println("Бюджет перевищено. Обери щось дешевше або заверши вибір.");
                continue;
            }
            team.add(f.creator.get());
            spent += f.cost;
            System.out.printf("Додано: %s (cost=%d). Залишок бюджету: %d. Розмір команди: %d/%d%n",
                    f.name, f.cost, (BUDGET - spent), team.size(), MAX_TEAM);
        }

        if (team.isEmpty()) {
            System.out.println("Команда порожня — додано за замовчуванням Worker.");
            team.add(new WorkerDroid());
        }
        return team;
    }

    private static int readInt(Scanner sc) {
        while (!sc.hasNextInt()) { sc.next(); System.out.print("Введи число: "); }
        return sc.nextInt();
    }

    private static void printTeam(List<Droid> team) {
        for (Droid d : team) {
            System.out.printf("- %-9s  HP=%-3d  DMG=%-3d  MS=%d  R=%d  atkAP=%d  cost=%d%n",
                    d.getName(), d.getMaxHp(), d.getDmg(), d.getMs(), d.getRange(),
                    d.getAttackApCost(), d.getCost());
        }
    }

    private static class DroidFactory {
        final String name;
        final int cost;
        final Supplier<Droid> creator;
        DroidFactory(String name, int cost, Supplier<Droid> creator) {
            this.name = name; this.cost = cost; this.creator = creator;
        }
    }
}
