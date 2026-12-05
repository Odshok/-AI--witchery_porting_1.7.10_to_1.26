package com.witcheryport.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.power.NaturePower;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The altar's read-only screen. The "Status" tab shows the multiblock's power, the "Sources" tab explains what gives
 * it power: every kind of nature block in range with how many were found and what that adds, plus the artefacts that
 * scale the total.
 */
public class AltarScreen extends Screen {
    private static final int PANEL_WIDTH = 230;
    private static final int PANEL_HEIGHT = 172;
    private static final int ROW_HEIGHT = 10;
    private static final int LIST_TOP = 38;
    private static final int LIST_ROWS = 11;
    private static final int TAB_STATUS = 0;
    private static final int TAB_SOURCES = 1;

    private static final int COLOR_BORDER = 0xFF1E1E1E;
    private static final int COLOR_PANEL = 0xFFC6C6C6;
    private static final int COLOR_INSET = 0xFF555555;
    private static final int COLOR_TEXT = 0xFF202020;
    private static final int COLOR_LIGHT = 0xFFFFFFFF;
    private static final int COLOR_BAR = 0xFF55FF55;

    /** One line of the sources list. */
    private record Line(Component text, int color) {
    }

    private final BlockPos pos;
    private int tab = TAB_STATUS;
    private int scroll;
    private List<Line> lines = List.of();
    private Button statusButton;
    private Button sourcesButton;

    public AltarScreen(BlockPos pos) {
        super(Component.translatable("block.witchery.altar"));
        this.pos = pos;
    }

    private int left() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int top() {
        return (this.height - PANEL_HEIGHT) / 2;
    }

    @Override
    protected void init() {
        this.statusButton = this.addRenderableWidget(Button.builder(Component.translatable("witchery.altar.tab.status"), b -> setTab(TAB_STATUS))
                .bounds(left(), top() - 22, 80, 20).build());
        this.sourcesButton = this.addRenderableWidget(Button.builder(Component.translatable("witchery.altar.tab.sources"), b -> setTab(TAB_SOURCES))
                .bounds(left() + 84, top() - 22, 80, 20).build());
        setTab(this.tab);
    }

    private void setTab(int newTab) {
        this.tab = newTab;
        this.scroll = 0;
        this.statusButton.active = newTab != TAB_STATUS;
        this.sourcesButton.active = newTab != TAB_SOURCES;
        if (newTab == TAB_SOURCES) {
            this.lines = buildLines();
        }
    }

    private AltarBlockEntity coreEntity() {
        if (this.minecraft != null && this.minecraft.level != null && this.minecraft.level.getBlockEntity(this.pos) instanceof AltarBlockEntity altar) {
            return altar.getCoreEntity();
        }
        return null;
    }

    /** Counts the nature blocks around the altar core, the same way the altar itself does. */
    private List<Line> buildLines() {
        List<Line> result = new ArrayList<>();
        AltarBlockEntity core = coreEntity();
        Level level = this.minecraft == null ? null : this.minecraft.level;
        if (core == null || level == null) {
            result.add(new Line(Component.translatable("witchery.altar.nocore"), 0xFFAA0000));
            return result;
        }

        Map<NaturePower.Rule, Integer> counts = new HashMap<>();
        BlockPos center = core.getBlockPos();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int radius = AltarBlockEntity.SCAN_DISTANCE;
        for (int y = center.getY() - radius; y <= center.getY() + radius; y++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
                    BlockState state = level.getBlockState(cursor.set(x, y, z));
                    if (!state.isAir()) {
                        NaturePower.Rule rule = NaturePower.rule(state);
                        if (rule != null) {
                            counts.merge(rule, 1, Integer::sum);
                        }
                    }
                }
            }
        }

        record Row(NaturePower.Rule rule, int count, int power) {
        }
        List<Row> rows = new ArrayList<>();
        int total = 0;
        for (Map.Entry<NaturePower.Rule, Integer> entry : counts.entrySet()) {
            int power = NaturePower.power(entry.getKey(), entry.getValue());
            total += power;
            rows.add(new Row(entry.getKey(), entry.getValue(), power));
        }
        rows.sort(Comparator.comparingInt(Row::power).reversed());

        result.add(new Line(Component.translatable("witchery.altar.nature", radius), 0xFF7F4F00));
        if (rows.isEmpty()) {
            result.add(new Line(Component.translatable("witchery.altar.nonature"), COLOR_TEXT));
        }
        for (Row row : rows) {
            Component main = Component.translatable("witchery.altar.row", row.rule().name(), row.count(), row.power());
            Component detail = Component.translatable("witchery.altar.row.detail", row.rule().factor(), row.rule().limit()).withStyle(ChatFormatting.DARK_GRAY);
            result.add(new Line(Component.empty().append(main).append(" ").append(detail), COLOR_TEXT));
        }
        result.add(new Line(Component.translatable("witchery.altar.total", total, core.getPowerScale(), (int) core.getMaxPower()), 0xFF005500));

        result.add(new Line(Component.empty(), COLOR_TEXT));
        result.add(new Line(Component.translatable("witchery.altar.artefacts"), 0xFF7F4F00));
        for (int bit = 0; bit < AltarBlockEntity.ARTEFACT_BITS.length; bit++) {
            Component text = Component.translatable("witchery.altar.artefact." + AltarBlockEntity.ARTEFACT_BITS[bit]);
            if (core.hasArtefact(bit)) {
                result.add(new Line(Component.literal("* ").append(text).append(Component.translatable("witchery.altar.active")), 0xFF005500));
            } else {
                result.add(new Line(Component.literal("  ").append(text), 0xFF606060));
            }
        }
        return result;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int left = left();
        int top = top();
        graphics.fill(left - 1, top - 1, left + PANEL_WIDTH + 1, top + PANEL_HEIGHT + 1, COLOR_BORDER);
        graphics.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, COLOR_PANEL);
        graphics.fill(left, top, left + PANEL_WIDTH, top + 1, COLOR_LIGHT);
        graphics.fill(left, top, left + 1, top + PANEL_HEIGHT, COLOR_LIGHT);

        graphics.text(this.font, this.title, left + 8, top + 7, COLOR_TEXT, false);
        if (this.tab == TAB_STATUS) {
            extractStatus(graphics, left, top);
        } else {
            extractSources(graphics, left, top);
        }
    }

    private void extractStatus(GuiGraphicsExtractor graphics, int left, int top) {
        AltarBlockEntity core = coreEntity();
        if (core == null) {
            graphics.text(this.font, Component.translatable("witchery.altar.nocore"), left + 8, top + 28, 0xFFAA0000, false);
            return;
        }
        float max = core.getMaxPower();
        float power = core.getPower();
        graphics.text(this.font, Component.translatable("witchery.altar.power", String.format("%.0f", power), String.format("%.0f", max)),
                left + 8, top + 26, COLOR_TEXT, false);
        int barLeft = left + 8;
        int barTop = top + 40;
        int barWidth = PANEL_WIDTH - 16;
        graphics.fill(barLeft - 1, barTop - 1, barLeft + barWidth + 1, barTop + 9, COLOR_INSET);
        graphics.fill(barLeft, barTop, barLeft + barWidth, barTop + 8, 0xFF2B2B2B);
        if (max > 0) {
            graphics.fill(barLeft, barTop, barLeft + (int) (barWidth * Math.min(1.0F, power / max)), barTop + 8, COLOR_BAR);
        }
        graphics.text(this.font, Component.translatable("witchery.altar.recharge", core.getRechargeScale(), 10 * core.getRechargeScale()),
                left + 8, top + 60, COLOR_TEXT, false);
        graphics.text(this.font, Component.translatable("witchery.altar.multiplier", core.getPowerScale()), left + 8, top + 74, COLOR_TEXT, false);
        graphics.text(this.font, Component.translatable("witchery.altar.range", (int) core.getRange()), left + 8, top + 88, COLOR_TEXT, false);
        graphics.text(this.font, Component.translatable("witchery.altar.enhancement", core.getEnhancementLevel()), left + 8, top + 102, COLOR_TEXT, false);
        graphics.textWithWordWrap(this.font, Component.translatable("witchery.altar.hint"), left + 8, top + 124, PANEL_WIDTH - 16, 0xFF555555, false);
    }

    private void extractSources(GuiGraphicsExtractor graphics, int left, int top) {
        int listLeft = left + 8;
        int listTop = top + LIST_TOP;
        int listRight = left + PANEL_WIDTH - 8;
        int listBottom = listTop + LIST_ROWS * ROW_HEIGHT;
        graphics.text(this.font, Component.translatable("witchery.altar.sources.title"), left + 8, top + 22, COLOR_TEXT, false);
        graphics.fill(listLeft - 2, listTop - 2, listRight + 2, listBottom + 2, COLOR_INSET);
        graphics.fill(listLeft - 1, listTop - 1, listRight + 1, listBottom + 1, 0xFFE0E0E0);

        graphics.enableScissor(listLeft, listTop, listRight, listBottom);
        for (int i = 0; i < LIST_ROWS; i++) {
            int index = this.scroll + i;
            if (index >= this.lines.size()) {
                break;
            }
            Line line = this.lines.get(index);
            graphics.text(this.font, line.text(), listLeft + 1, listTop + i * ROW_HEIGHT + 1, line.color(), false);
        }
        graphics.disableScissor();

        int maxScroll = maxScroll();
        if (maxScroll > 0) {
            int trackHeight = LIST_ROWS * ROW_HEIGHT;
            int handleHeight = Math.max(8, trackHeight * LIST_ROWS / this.lines.size());
            int handleTop = listTop + (trackHeight - handleHeight) * this.scroll / maxScroll;
            graphics.fill(listRight - 3, listTop, listRight, listBottom, 0xFFB0B0B0);
            graphics.fill(listRight - 3, handleTop, listRight, handleTop + handleHeight, 0xFF606060);
        }
    }

    private int maxScroll() {
        return Math.max(0, this.lines.size() - LIST_ROWS);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.tab == TAB_SOURCES) {
            this.scroll = Math.max(0, Math.min(maxScroll(), this.scroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(event)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
