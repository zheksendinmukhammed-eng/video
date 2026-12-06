package com.zhek.mobilearena;

public class C {
    public static final int WORLD = 4000;
    public static final int TEAM_BLUE = 0, TEAM_RED = 1, TEAM_NEUTRAL = -1;

    public static final int HERO_WARRIOR = 0, HERO_MAGE = 1, HERO_MARKSMAN = 2, HERO_ASSASSIN = 3;
    public static final String[] HERO_NAMES = {"Лунный Клинок", "Звёздная Ведьма", "Огненный Сокол", "Теневой Танец"};
    public static final int[] HERO_COLORS = {0xFF6FA8FF, 0xFFB26FFF, 0xFFFF8A3D, 0xFF4DE1C1};
    public static final String[][] SKILL_NAMES = {
        {"Прорыв", "Вихрь клинков", "Клич войны"},
        {"Звёздная стрела", "Метеор", "Прыжок сквозь пространство"},
        {"Ярость сокола", "Веер огня", "Кувырок"},
        {"Шаг в тень", "Ядовитая волна", "Невидимость"}
    };

    public static final int SHOP_COUNT = 6;
    public static final String[] SHOP_NAMES = {"Клинок", "Доспех", "Сапоги", "Лук ярости", "Корона", "Клинок бури"};
    public static final int[] SHOP_COST = {900, 900, 500, 1000, 1200, 1800};
    public static final String[] SHOP_DESC = {"+30 к атаке", "+400 к здоровью", "+40 к скорости", "+20% к скорости атаки", "+150 HP, +15 к атаке", "+50 к атаке, +200 HP"};

    public static final int MAX_LEVEL = 15;

    public static float xpNeed(int level) { return 100 + (level - 1) * 80f; }

    public static int teamColor(int team) {
        if (team == TEAM_BLUE) return 0xFF3B7BFF;
        if (team == TEAM_RED) return 0xFFFF4444;
        return 0xFFBBBB44;
    }
}
