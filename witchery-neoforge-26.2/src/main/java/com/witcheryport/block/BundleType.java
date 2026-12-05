package com.witcheryport.block;

import net.minecraft.util.StringRepresentable;

public enum BundleType implements StringRepresentable {
    PLAIN("plain"),
    BLOODIED("bloodied");

    private final String name;

    BundleType(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
