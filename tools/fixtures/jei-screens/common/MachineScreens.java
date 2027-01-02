package com.witcheryport.client.jei;

import net.minecraft.core.BlockPos;

enum MachineScreens {
    OVEN("witchesovenidle", "witches_oven", 8, 79, 20, 25, 16, 5),
    DISTILLERY("distilleryidle", "distillery", 11, 68, 14, 38, 35, 7),
    WHEEL("spinningwheel", "spinning", 14, 79, 20, 25, 16, 5);

    static final BlockPos ALTAR = new BlockPos(11, 200, 12);
    final String block;
    final String category;
    final int column;
    final int x;
    final int y;
    final int width;
    final int height;
    final int machineSlots;

    MachineScreens(String block, String category, int column, int x, int y, int width, int height, int machineSlots) {
        this.block = block;
        this.category = category;
        this.column = column;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.machineSlots = machineSlots;
    }

    BlockPos position(boolean working) {
        return new BlockPos(column, 200, working ? 10 : 6);
    }

    static boolean testPlayer(String name) {
        return name.equals("JeiScreens") || name.equals("PlainScreens");
    }
}
