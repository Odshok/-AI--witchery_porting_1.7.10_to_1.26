package com.witcheryport.book;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

import com.witcheryport.Witchery;
import com.witcheryport.infusion.BranchSymbols;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.infusion.SpellKnowledge;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import com.witcheryport.entity.SpellProjectile;

/** Exercises the serialized book, per-reader checks, and actual branch gestures read from the book. */
public final class BookSymbolsSelfTest {
    private static final Pattern STROKES = Pattern.compile("(?:[0-9]+[↑↓←→] ?)+");
    private BookSymbolsSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        var at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-35);
        var area = new AABB(at).inflate(5);
        boolean ownArea = false;
        try {
            require(level.hasChunksAt(at.offset(-5,0,-5), at.offset(5,0,5)) && level.getEntitiesOfClass(SpellProjectile.class, area).isEmpty(), "load empty sky for book symbol test");
            ownArea = true;
            var reader = reader(level);
            reader.snapTo(at.getX()+0.5, at.getY(), at.getZ()+0.5, 0, 0);
            var uninfused = reader.open(InteractionHand.MAIN_HAND);
            require(page(uninfused,22).text().getString().contains("Infusion required"), "uninfused reader may read but not cast");
            Infusions.infuse(reader, Infusions.LIGHT, 200);
            var first = reader.open(InteractionHand.MAIN_HAND);
            var expected = List.of(1,2,3,5,6,8,9,10,12,13,15,17,19,20,21,22,23,26,31,36,39,40,41,42,43,44,45,46,47);
            require(first.pages().size() == expected.size()+1, "public catalogue count");
            var ids = first.pages().subList(1,first.pages().size()).stream().map(p -> Integer.parseInt(p.key().getPath().substring(8))).toList();
            require(ids.equals(expected), "public catalogue order and hidden spells");
            var seen = new HashSet<String>();
            for (var entry : first.pages().subList(1,first.pages().size())) {
                int id = Integer.parseInt(entry.key().getPath().substring(8));
                require(BookOpenSelfTest.translated(entry.title()) && BookOpenSelfTest.translated(entry.text()), "localized page " + id);
                for (String pattern : patterns(entry)) {
                    var found = BranchSymbols.find(pattern);
                    require(seen.add(pattern) && found != null && found.id() == id, "catalogue gesture matches actual registry: " + pattern);
                    for (int i=1;i<pattern.length();i++) require(BranchSymbols.find(pattern.substring(0,i)) == null, "gesture cannot stop prematurely: " + pattern);
                }
            }
            require(seen.size() == BranchSymbols.gestures().stream().filter(g -> g.glyph().visibleInBook()).count(), "all public gestures shown");
            require(BranchSymbols.find("DDRRUULLLLDDR") != null && BranchSymbols.find("RURLUR") != null, "hidden gestures still usable");
            require(!SpellKnowledge.knows(reader,"ignianima") && Infusions.charges(reader)==200, "reading does not learn or spend");
            var ordinary = page(first,22);
            var known = page(first,39);
            require(known.text().getString().contains("Not learned"), "unknown knowledge indicated");
            require(page(first,9).text().getString().contains("Infernal infusion required"), "restriction distinct from visibility");
            var second = reader(level);
            Infusions.infuse(second, Infusions.LIGHT, 200);
            var brew = item("ingredient_brewsoulanguish");
            brew.getItem().finishUsingItem(brew, level, reader);
            var learned = reader.open(InteractionHand.MAIN_HAND);
            require(page(learned,39).text().getString().contains("Learned") && page(second.open(InteractionHand.MAIN_HAND),39).text().getString().contains("Not learned"), "reader-specific learned status");
            require(learned.pages().size()==first.pages().size(), "learning changes access, not public visibility");
            require(page(learned,43).text().getString().contains("No valid brew"), "empty urn slot warning");
            Infusions.infuse(second, Infusions.INFERNAL, 0);
            require(page(second.open(InteractionHand.MAIN_HAND),9).text().getString().contains("Not enough charges"), "infernal reader without charges");
            Infusions.infuse(second, Infusions.LIGHT, 200);
            SpellKnowledge.learn(second,"tormentum");
            SpellKnowledge.cooldown(level.getServer(),new SpellKnowledge.TormentCast(second.getUUID(),level.getServer().overworld().getGameTime()));
            require(page(second.open(InteractionHand.MAIN_HAND),42).text().getString().contains("On cooldown"), "successful impact cooldown displayed");
            second.setGameMode(GameType.CREATIVE);
            require(BranchSymbols.quote(second,BranchSymbols.find("DLDDR")).cost()==0 && BranchSymbols.quote(second,BranchSymbols.find("DLDDR")).access()==BranchSymbols.Access.READY, "creative bypass");
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            require(reader.close(learned, page(learned,39).key()), "save learned bookmark");
            reader.saveWithoutId(out);
            var restored = reader(level);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
            var reopened = restored.open(InteractionHand.MAIN_HAND);
            require(reopened.bookmark().equals(page(learned,39).key()) && page(reopened,39).text().getString().contains("Learned"), "knowledge and bookmark after player reload");
            var water = page(first,2);
            String strong = patterns(water).stream().filter(p -> BranchSymbols.find(p).strength()==3).findFirst().orElseThrow();
            require(BranchSymbols.quote(reader,BranchSymbols.find(strong)).strength()==1 && BranchSymbols.quote(reader,BranchSymbols.find(strong)).cost()==1, "unworshipped variant casts at strength one");
            reader.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("worship"),1000,1));
            require(BranchSymbols.quote(reader,BranchSymbols.find(strong)).strength()==3 && BranchSymbols.quote(reader,BranchSymbols.find(strong)).cost()==4, "worship II raises cost and strength");
            var enhanced = reader.open(InteractionHand.MAIN_HAND);
            require(!page(enhanced,2).text().getString().equals(water.text().getString()) && Infusions.charges(reader)==200, "reader status refreshed without cost");
            var basic = patterns(ordinary).getFirst();
            var branch = item("mysticbranch");
            reader.setItemInHand(InteractionHand.MAIN_HAND, branch);
            require(!draw(reader,branch,new StringBuilder(basic).reverse().toString()) && Infusions.charges(reader)==200, "reversed gesture refused without charge");
            require(draw(reader,branch,basic) && Infusions.charges(reader)==199 && level.getEntitiesOfClass(SpellProjectile.class,area).size()==1, "displayed gesture fires projectile and pays cost");
            Witchery.LOGGER.info("Books symbols selftest passed ({} public gestures, reader status, saved knowledge, real branch use)", seen.size());
            source.sendSuccess(() -> Component.literal("Books symbols selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books symbols selftest failed",error);
            source.sendFailure(Component.literal("Books symbols selftest failed: "+error.getMessage()));
            return 0;
        } finally {
            if (ownArea) level.getEntitiesOfClass(SpellProjectile.class,area).forEach(SpellProjectile::discard);
        }
    }
    private static BookOpenSelfTest.Reader reader(ServerLevel level) {
        var reader = new BookOpenSelfTest.Reader(level);
        reader.connection.markClientLoaded();
        reader.setGameMode(GameType.SURVIVAL);
        reader.setItemInHand(InteractionHand.MAIN_HAND,item("ingredient_bookwands"));
        return reader;
    }
    private static GuideBook.Page page(com.witcheryport.network.GuideBookPayload.Open open,int id) {
        return open.pages().stream().filter(p->p.key().getPath().equals("symbols/"+id)).findFirst().orElseThrow();
    }
    private static List<String> patterns(GuideBook.Page page) {
        var result = new ArrayList<String>();
        var matcher = STROKES.matcher(page.text().getString());
        while(matcher.find()) result.add(matcher.group().replaceAll("[0-9 ]", "").replace('↑','U').replace('↓','D').replace('←','L').replace('→','R'));
        return result;
    }
    private static boolean draw(BookOpenSelfTest.Reader caster,ItemStack branch,String pattern) {
        caster.setXRot(0); caster.setYRot(0);
        var level=caster.level(); branch.getItem().use(level,caster,InteractionHand.MAIN_HAND);
        require(com.witcheryport.item.MysticBranchItem.drawnStrokes(caster).isEmpty(), "new gesture starts with an empty HUD");
        for(int i=0;i<pattern.length();i++) {
            switch(pattern.charAt(i)) {
                case 'U' -> caster.setXRot(caster.getXRot()-8);
                case 'D' -> caster.setXRot(caster.getXRot()+8);
                case 'L' -> caster.setYRot(caster.getYRot()-8);
                case 'R' -> caster.setYRot(caster.getYRot()+8);
                default -> throw new IllegalArgumentException(pattern);
            }
            branch.getItem().onUseTick(level,caster,branch,36000-i);
        }
        require(pattern.startsWith(com.witcheryport.item.MysticBranchItem.drawnStrokes(caster)), "HUD preserves the accepted stroke order");
        boolean result=branch.getItem().releaseUsing(branch,level,caster,36000-pattern.length());
        require(com.witcheryport.item.MysticBranchItem.drawnStrokes(caster).isEmpty(), "release clears the displayed gesture");
        caster.stopUsingItem(); return result;
    }
    private static ItemStack item(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
    private static void require(boolean passed,String message) { if(!passed) throw new IllegalStateException(message); }
}
