package com.witcheryport.ritual;

import java.util.List;

/** What a ritual does once its sacrifices have been made, expressed as steps run by the circle. */
public interface Rite {
    void addSteps(List<RitualStep> steps);
}
