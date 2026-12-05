package com.witcheryport.block;

import net.minecraft.util.StringRepresentable;

public enum WitchWood implements StringRepresentable {
    ROWAN("rowan"),
    ALDER("alder"),
    HAWTHORN("hawthorn");

    private final String name;

    WitchWood(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
