package com.myGame.app;

import com.myGame.battle.BattleController;
import com.myGame.battle.BattleController.Team;
import com.myGame.droids.map.BattleField;

import java.util.Scanner;

public class Main {
    // Константи гри
    private static final int MAP_WIDTH = 10;
    private static final int MAP_HEIGHT = 10;
    private static final int OBSTACLE_COUNT = 8;
    private static final long MAP_SEED = 42L;

    public static void main(String[] args) {
        System.out.println("🎮 === DROID BATTLE SIMULATOR === 🎮");
        System.out.println("        Автор: Ваше Ім'я");
        System.out.println("        Версія: 1.0");
        System.out.println("=" .repeat(40));

        try (Scanner scanner = new Scanner(System.in)) {
            runGame(scanner);
        } catch (Exception e) {
            System.err.println("❌ Сталася неочікувана помилка: " + e.getMessage());
            e.printStackTrace();
        }

        System.out.println("\n👋 Дякуємо за гру! До зустрічі!");
    }

    private static void runGame(Scanner scanner) {
        // Ініціалізація карти
        BattleField battleMap = createBattleField();

        // Створення контролера гри
        BattleController gameController = new BattleController(battleMap);

        // Фаза драфту
        conductDraftPhase(scanner, gameController);

        // Розстановка юнітів
        gameController.autoDeploy();

        // Початок гри
        startBattle(scanner, gameController);
    }

    private static BattleField createBattleField() {
        System.out.println("\n🗺️  Створення ігрової карти...");
        BattleField map = new BattleField(MAP_WIDTH, MAP_HEIGHT);
        map.scatterObstacles(OBSTACLE_COUNT, MAP_SEED);
        System.out.printf("✅ Карта створена: %dx%d з %d перешкодами%n",
                MAP_WIDTH, MAP_HEIGHT, OBSTACLE_COUNT);
        return map;
    }

    private static void conductDraftPhase(Scanner scanner, BattleController controller) {
        System.out.println("\n" + "═".repeat(60));
        System.out.println("              ФАЗА ДРАФТУ");
        System.out.println("═".repeat(60));
        System.out.println("Правила:");
        System.out.println("• Максимум 4 юніти на команду");
        System.out.println("• Максимальна цінність команди: 100");
        System.out.println("• Оберіть юнітів зі списку");
        System.out.println("═".repeat(60));

        // Драфт для команди A
        System.out.println("\n🔵 КОМАНДА A - починає вибір:");
        var teamASelection = controller.runDraft(scanner, Team.A);

        // Драфт для команди B
        System.out.println("\n🔴 КОМАНДА B - ваш вибір:");
        var teamBSelection = controller.runDraft(scanner, Team.B);

        // Додавання команд до контролера
        controller.addTeam(Team.A, teamASelection.picked);
        controller.addTeam(Team.B, teamBSelection.picked);

        displayDraftSummary(teamASelection, teamBSelection);
    }

    private static void displayDraftSummary(
            BattleController.DraftResult teamA,
            BattleController.DraftResult teamB
    ) {
        System.out.println("\n" + "⭐".repeat(60));
        System.out.println("               ПІДСУМКИ ДРАФТУ");
        System.out.println("⭐".repeat(60));

        System.out.printf("🔵 Команда A: %d юнітів, цінність %d/100%n",
                teamA.picked.size(), teamA.totalCost);
        System.out.printf("🔴 Команда B: %d юнітів, цінність %d/100%n",
                teamB.picked.size(), teamB.totalCost);

        System.out.println("\n📊 Баланс команд:");
        int balanceScore = Math.abs(teamA.totalCost - teamB.totalCost);
        if (balanceScore <= 10) {
            System.out.println("✅ Команди добре збалансовані!");
        } else if (balanceScore <= 25) {
            System.out.println("⚠️  Помірний дисбаланс команд");
        } else {
            System.out.println("❗ Значний дисбаланс команд");
        }

        waitForEnterPress(new Scanner(System.in));
    }

    private static void startBattle(Scanner scanner, BattleController controller) {
        System.out.println("\n" + "⚔️".repeat(60));
        System.out.println("               ПОЧИНАЄТЬСЯ БИТВА!");
        System.out.println("⚔️".repeat(60));

        // Початкове відображення карти
        controller.render();

        System.out.println("\n🎯 Гра починається! Команда A ходить першою.");
        System.out.println("Натисніть Enter для початку гри...");
        scanner.nextLine();

        // Запуск основного ігрового циклу
        Team winner = controller.runMatch(scanner);

        displayFinalResults(winner);
    }

    private static void displayFinalResults(Team winner) {
        System.out.println("\n" + "🏆".repeat(60));
        System.out.println("               РЕЗУЛЬТАТИ ГРИ");
        System.out.println("🏆".repeat(60));

        if (winner == null) {
            System.out.println("🤝 НІЧИЯ! Обидві команди билися однаково добре!");
        } else {
            System.out.printf("🎉 ПЕРЕМОГА КОМАНДИ %s! Вітаємо переможців!%n", winner);
        }

        System.out.println("🏁 Гра завершена!");
    }

    private static void waitForEnterPress(Scanner scanner) {
        System.out.print("\n↵ Натисніть Enter для продовження...");
        scanner.nextLine();
    }
}