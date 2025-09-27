package com.myGame.app;

import com.myGame.battle.BattleController;
import com.myGame.battle.BattleController.Team;
import com.myGame.droids.map.BattleField;

import java.util.Scanner;

/**
 * Точка входу до застосунку <b>Droid Battle Simulator</b>.
 *
 * <p>Послідовність роботи:
 * <ol>
 *   <li>Створення карти бою ({@link #createBattleField()}).</li>
 *   <li>Ініціалізація контролера бою ({@link BattleController}).</li>
 *   <li>Фаза драфту для обох команд ({@link #conductDraftPhase(Scanner, BattleController)}).</li>
 *   <li>Авторозстановка юнітів на полі ({@link BattleController#autoDeploy()}).</li>
 *   <li>Запуск ігрового циклу ({@link #startBattle(Scanner, BattleController)}).</li>
 * </ol>
 *
 * <p>Клас відповідає лише за консольний UX (вивід тексту/емодзі, паузи) та
 * базовий сценарій гри. Уся логіка бою всередині {@link BattleController} та
 * класів юнітів/карти.</p>
 *
 * @author  Basarab_Yaroskav
 * @version 1.0
 * @since   1.0
 */
public class Main {

    /**
     * Ширина карти (клітинок). Використовується у {@link #createBattleField()}.
     */
    private static final int MAP_WIDTH = 10;

    /**
     * Висота карти (клітинок). Використовується у {@link #createBattleField()}.
     */
    private static final int MAP_HEIGHT = 10;

    /**
     * Кількість випадково розкиданих перешкод на старті.
     * <p>Генерація виконується методом {@link BattleField#scatterObstacles(int, long)}.</p>
     */
    private static final int OBSTACLE_COUNT = 8;

    /**
     * Насінина PRNG для відтворюваності розташування перешкод.
     */
    private static final long MAP_SEED = 42L;

    /**
     * Точка входу застосунку.
     *
     * <p>Створює {@link Scanner} для читання з консолі, викликає {@link #runGame(Scanner)}
     * і обробляє будь-які непередбачені помилки верхнього рівня, щоб надати
     * користувачу дружнє повідомлення про збій.</p>
     *
     * @param args аргументи командного рядка (не використовуються)
     */
    public static void main(String[] args) {
        System.out.println("🎮 === DROID BATTLE SIMULATOR === 🎮");
        System.out.println("        Автор: Басараб Ярослав");
        System.out.println("        Версія: 999 (було багато невдалих спроб)");
        System.out.println("=".repeat(40));

        try (Scanner scanner = new Scanner(System.in)) {
            runGame(scanner);
        } catch (Exception e) {
            System.err.println("❌ Сталася неочікувана помилка: " + e.getMessage());
            e.printStackTrace();
        }

        System.out.println("\n👋 Дякуємо за гру! До зустрічі!");
    }

    /**
     * Запускає основний сценарій гри: створення карти, ініціалізація контролера,
     * драфт, авторозстановка та запуск бою.
     *
     * @param scanner загальний сканер для читання виборів гравця з консолі
     */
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

    /**
     * Створює карту бою заданих розмірів та заповнює її випадковими перешкодами.
     *
     * <p>Для відтворюваного результату використовується фіксована насінина {@link #MAP_SEED}.</p>
     *
     * @return ініціалізована карта {@link BattleField}
     */
    private static BattleField createBattleField() {
        System.out.println("\n🗺️  Створення ігрової карти...");
        BattleField map = new BattleField(MAP_WIDTH, MAP_HEIGHT);
        map.scatterObstacles(OBSTACLE_COUNT, MAP_SEED);
        System.out.printf("✅ Карта створена: %dx%d з %d перешкодами%n",
                MAP_WIDTH, MAP_HEIGHT, OBSTACLE_COUNT);
        return map;
    }

    /**
     * Проводить фазу драфту для обох команд і додає обрані склади в контролер бою.
     *
     * <p>Метод:
     * <ul>
     *   <li>пояснює правила драфту,</li>
     *   <li>викликає {@link BattleController#runDraft(Scanner, Team)} для Team A та Team B,</li>
     *   <li>передає піки в {@link BattleController#addTeam(Team, java.util.List)},</li>
     *   <li>виводить підсумки через {@link #displayDraftSummary(BattleController.DraftResult, BattleController.DraftResult)}.</li>
     * </ul>
     * </p>
     *
     * @param scanner     сканер для читання виборів гравця
     * @param controller  контролер бою, в який додаються команди
     */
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

    /**
     * Виводить підсумки драфту у зручному для користувача вигляді та оцінює баланс.
     *
     * @param teamA підсумок вибору для команди A
     * @param teamB підсумок вибору для команди B
     */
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

        // Проста пауза для перегляду підсумків
        waitForEnterPress(new Scanner(System.in));
    }

    /**
     * Запускає основну фазу бою:
     * <ul>
     *   <li>робить первинний рендер мапи,</li>
     *   <li>запускає ігровий цикл {@link BattleController#runMatch(Scanner)},</li>
     *   <li>виводить фінальні результати.</li>
     * </ul>
     *
     * @param scanner    сканер для читання введення гравця (пробіли/вибір у меню)
     * @param controller контролер бою з налаштованими командами та мапою
     */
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

    /**
     * Друкує фінальний результат гри.
     *
     * @param winner команда-переможець, або {@code null} у випадку нічиєї
     */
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

    /**
     * Простий очікувач натискання Enter для продовження.
     *
     * <p><b>Увага:</b> цей метод створює власний {@link Scanner}. Якщо ви вже маєте
     * глобальний сканер, краще передати його як параметр, щоб уникнути конкуренції
     * за {@code System.in}.</p>
     *
     * @param scanner сканер, з якого очікується порожній рядок
     */
    private static void waitForEnterPress(Scanner scanner) {
        System.out.print("\n↵ Натисніть Enter для продовження...");
        scanner.nextLine();
    }
}