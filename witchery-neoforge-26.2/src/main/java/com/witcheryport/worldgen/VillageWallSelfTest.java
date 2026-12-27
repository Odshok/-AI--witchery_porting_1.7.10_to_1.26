package com.witcheryport.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

import static com.witcheryport.worldgen.VillageWallPlan.Kind.*;
import static com.witcheryport.worldgen.VillageWallPlan.Direction.*;

/** Fixed geometry fixtures; no generation or block placement. */
public final class VillageWallSelfTest {
    private VillageWallSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            verify();
            source.sendSuccess(() -> Component.literal("Village wall plan PASSED"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village wall plan FAILED: " + error.getMessage()));
            return 0;
        }
    }

    public static void verify() {
        var horizontal = plan(road(0, 0, 10, 2));
        check(horizontal.columns().size() == 132, "horizontal perimeter size");
        check(gates(horizontal).equals(List.of("-7,-1", "-7,0", "-7,1", "17,-1", "17,0", "17,1")), "horizontal gates");
        at(horizontal, -7, -20, WALL); at(horizontal, 17, 22, WALL);
        at(horizontal, -6, -19, INTERIOR); at(horizontal, -8, 0, EMPTY);
        var west = column(horizontal, -7, 0);
        check(west.passage().equals(java.util.Set.of(WEST)) && west.outside().equals(java.util.Set.of(WEST))
                && west.neighbors().equals(java.util.Set.of(NORTH, SOUTH)), "west gate directions");
        var corner = column(horizontal, -7, -20);
        check(corner.outside().equals(java.util.Set.of(WEST, NORTH)) && corner.neighbors().equals(java.util.Set.of(EAST, SOUTH)), "corner directions");
        check(horizontal.gateCandidates().equals(List.of(new VillageWallPlan.GateCandidate(-7, 0, WEST, true),
                new VillageWallPlan.GateCandidate(17, 0, EAST, true))), "gate candidate midpoints");
        var even = plan(road(0, 0, 10, 3));
        check(gates(even).equals(List.of("-7,0", "-7,1", "-7,2", "17,0", "17,1", "17,2")), "even road midpoint");
        var vertical = plan(road(0, 0, 2, 10));
        check(vertical.columns().size() == 132, "vertical perimeter size");
        check(gates(vertical).equals(List.of("-1,-7", "-1,17", "0,-7", "0,17", "1,-7", "1,17")), "vertical gates");
        check(column(vertical, 0, 17).passage().equals(java.util.Set.of(SOUTH)), "south gate direction");
        var t = plan(road(0, 0, 60, 2), road(29, -60, 31, 0));
        check(gates(t).equals(List.of("-7,-1", "-7,0", "-7,1", "28,-67", "29,-67", "30,-67", "67,-1", "67,0", "67,1")), "T junction mouths");
        at(t, 29, 7, INTERIOR); at(t, 9, -20, WALL); at(t, 8, -21, EMPTY);
        var turn = plan(road(0, 0, 40, 2), road(38, 0, 40, 60));
        check(gates(turn).equals(List.of("-7,-1", "-7,0", "-7,1", "37,67", "38,67", "39,67")), "turn gates");
        at(turn, 47, 0, INTERIOR); at(turn, 18, 22, WALL); at(turn, 17, 23, EMPTY);
        var gap6 = plan(road(0, 0, 10, 2), road(0, 48, 10, 50));
        at(gap6, 0, 25, INTERIOR); at(gap6, -7, 25, WALL);
        var gap7 = plan(road(0, 0, 10, 2), road(0, 49, 10, 51));
        at(plan(road(0, 0, 2, 10), road(48, 0, 50, 10)), 25, 0, INTERIOR);
        at(plan(road(0, 0, 2, 10), road(49, 0, 51, 10)), 25, 0, EMPTY);
        at(gap7, 0, 25, EMPTY); at(gap7, 0, 22, WALL); at(gap7, 0, 29, WALL);
        var blocked = plan(road(0, 0, 10, 2), road(25, 24, 35, 26));
        check(blocked.gateCandidates().contains(new VillageWallPlan.GateCandidate(17, 0, EAST, false)), "unsupported gate candidate");
        at(blocked, 17, 0, WALL); at(blocked, -7, 0, GATE);
        var reversed = plan(road(25, 24, 35, 26), road(0, 0, 10, 2));
        check(blocked.columns().equals(reversed.columns()), "order-dependent overlap");
        check(plan(road(0, 0, 10, 2), road(0, 0, 10, 2)).columns().equals(horizontal.columns()), "duplicate road");
        var moved = plan(road(-1000, -2000, -990, -1998));
        check(moved.columns().size() == horizontal.columns().size(), "translated size");
        for (int i = 0; i < horizontal.columns().size(); i++) {
            var a = horizontal.columns().get(i); var b = moved.columns().get(i);
            check(a.x() - 1000 == b.x() && a.z() - 2000 == b.z() && a.kind() == b.kind()
                    && a.outside().equals(b.outside()) && a.neighbors().equals(b.neighbors()) && a.passage().equals(b.passage()), "translated column order");
        }
        var empty = plan(); check(empty.columns().isEmpty() && empty.kindAt(0, 0) == EMPTY, "empty plan");
        rejects(() -> road(1, 0, 0, 2));
        rejects(() -> plan(road(Integer.MIN_VALUE, 0, 0, 2)));
        rejects(() -> plan(road(0, 0, 2, 2), road(2000, 2000, 2002, 2002)));
        rejects(() -> plan(road(Integer.MAX_VALUE - 10, 0, Integer.MAX_VALUE, 2)));
    }

    private static VillageWallPlan.Road road(int x, int z, int endX, int endZ) { return new VillageWallPlan.Road(x, z, endX, endZ); }
    private static VillageWallPlan plan(VillageWallPlan.Road... roads) { return VillageWallPlan.calculate(List.of(roads)); }
    private static List<String> gates(VillageWallPlan plan) {
        var result = new ArrayList<String>();
        for (var c : plan.columns()) if (c.kind() == GATE) result.add(c.x() + "," + c.z());
        return result;
    }
    private static VillageWallPlan.Column column(VillageWallPlan plan, int x, int z) {
        return plan.columns().stream().filter(c -> c.x() == x && c.z() == z).findFirst().orElseThrow();
    }
    private static void at(VillageWallPlan plan, int x, int z, VillageWallPlan.Kind expected) {
        check(plan.kindAt(x, z) == expected, "at " + x + "," + z + " expected " + expected + " got " + plan.kindAt(x, z));
    }
    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new IllegalStateException("invalid footprint accepted");
    }
    private static void check(boolean yes, String message) { if (!yes) throw new IllegalStateException(message); }
}
