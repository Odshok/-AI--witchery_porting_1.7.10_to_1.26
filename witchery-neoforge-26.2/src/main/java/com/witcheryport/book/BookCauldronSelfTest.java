package com.witcheryport.book;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.BrewSkill;
import com.witcheryport.brew.Brewing;
import com.witcheryport.item.CauldronGuideItem;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Tests what a reader is actually shown and then brews the linked example using the world interactions. */
public final class BookCauldronSelfTest {
    private static final String LANG = "witchery.cauldron_guide.";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private BookCauldronSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            exercise(source.getLevel(),BlockPos.containing(source.getPosition()));
            String result = "Books cauldron selftest passed (links, old stacks, ordered example, capacity, bottling and impact)";
            Witchery.LOGGER.info(result); source.sendSuccess(()->Component.literal(result),false);return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books cauldron selftest failed",error);source.sendFailure(Component.literal("Books cauldron selftest failed: "+error.getMessage()));return 0;
        }
    }

    /** Also invoked by the wider brew regression suite. */
    public static void exercise(ServerLevel level,BlockPos pos) {
        var reader = new Reader(level);
        var name = Component.literal("My cauldron guide");
        var legacy = new WrittenBookContent(Filterable.passThrough("Old guide"),"Witchery",0,List.of(Filterable.passThrough(Component.literal("Old page"))),true);
        List<Component> actual = List.of();
        for (int i=0;i<3;i++) {
            var stack = new ItemStack(WitcheryItems.ALL.get("cauldronbook").get());
            InteractionHand hand = i==0 ? MAIN : InteractionHand.OFF_HAND;
            if(i==1) stack.remove(DataComponents.WRITTEN_BOOK_CONTENT);
            if(i==2) { stack.set(DataComponents.WRITTEN_BOOK_CONTENT,legacy);stack.set(DataComponents.CUSTOM_NAME,name); }
            var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            stack=ItemStack.CODEC.parse(ops,ItemStack.CODEC.encodeStart(ops,stack).getOrThrow()).getOrThrow();
            reader.setItemInHand(hand,stack);
            reader.opened=null;
            require(stack.use(level,reader,hand).consumesAction() && reader.opened==stack && reader.hand==hand && stack.getCount()==1,"actual book opens from "+hand+", stack variant "+i);
            var pages=stack.get(DataComponents.WRITTEN_BOOK_CONTENT).getPages(false);
            if(i==0) actual=pages;else require(pages.equals(actual),"legacy or missing contents upgraded to current guide");
            if(i==2) require(name.equals(stack.get(DataComponents.CUSTOM_NAME)),"custom name survives update");
        }
        List<List<Integer>> graph=new ArrayList<>();
        List<String> exampleKeys=new ArrayList<>();
        for(int i=0;i<actual.size();i++) {
            var links=new ArrayList<Integer>();
            var pages=actual;
            walk(pages.get(i),part->{
                if(part.getContents() instanceof TranslatableContents tr) {
                    require(Language.getInstance().has(tr.getKey()),"missing translation "+tr.getKey());
                    if(tr.getKey().equals(LANG+"example.text")) for(Object arg:tr.getArgs()) {
                        require(arg instanceof Component && ((Component)arg).getContents() instanceof TranslatableContents,"example ingredient must be named");
                        exampleKeys.add(((TranslatableContents)((Component)arg).getContents()).getKey());
                    }
                }
                if(part.getStyle().getClickEvent() instanceof ClickEvent.ChangePage change) {
                    int target=change.page();
                    require(target>=1 && target<=pages.size(),"link target outside book: "+target);
                    require(part.getString().equals(pages.get(target-1).getSiblings().getFirst().getString()),"link label must point to its own heading");
                    links.add(target-1);
                }
            });
            if(i>0) require(links.contains(0),"page can return to contents "+i);
            graph.add(links);
        }
        var visited=new HashSet<Integer>();var queue=new ArrayDeque<Integer>();queue.add(0);
        while(!queue.isEmpty()) { int next=queue.removeFirst();if(visited.add(next))queue.addAll(graph.get(next)); }
        require(visited.size()==actual.size(),"all sections reachable from contents");
        require(actual.stream().anyMatch(page -> page.getSiblings().stream().anyMatch(part ->
                part.getContents() instanceof TranslatableContents tr
                        && tr.getKey().equals(LANG+"catalog.title"))),
                "the cauldron book opens with a reachable recipe catalogue");
        var recipe=CauldronGuideItem.EXAMPLE;
        require(exampleKeys.equals(recipe.stream().map(id->Identifier.parse(id).toLanguageKey("item")).toList()),"displayed example equals tested ingredients in order");
        require(recipe.equals(List.of("witchery:ingredient_mandrakeroot","minecraft:coal","minecraft:gunpowder")),"introductory example retained");
        brew(level,pos,reader,recipe);
    }

    private static void walk(Component c, Consumer<Component> visitor) {
        visitor.accept(c);
        if(c.getContents() instanceof TranslatableContents tr) for(Object arg:tr.getArgs()) if(arg instanceof Component child) walk(child,visitor);
        c.getSiblings().forEach(child->walk(child,visitor));
    }

    private static void brew(ServerLevel level,BlockPos pos,Reader player,List<String> recipe) {
        BlockPos target=pos.offset(7,0,0);
        List<BlockPos> blocks=List.of(pos,pos.below(),pos.below(2),target,target.below());
        require(blocks.stream().allMatch(level::isLoaded),"load the test chunks first");
        List<BlockState> before=blocks.stream().map(level::getBlockState).toList();
        try {
            level.setBlockAndUpdate(pos.below(2),Blocks.NETHERRACK.defaultBlockState());
            level.setBlockAndUpdate(pos.below(),Blocks.FIRE.defaultBlockState());
            level.setBlockAndUpdate(pos,WitcheryBlocks.ALL.get("cauldron").get().defaultBlockState());
            var pot=(CauldronBlockEntity)level.getBlockEntity(pos);
            require(pot!=null,"cauldron block entity");
            for(int i=0;i<3;i++) use(level,pos,player,new ItemStack(Items.WATER_BUCKET));
            require(pot.getWater()==3000,"three water buckets fill the pot");
            require(!drop(level,pos,recipe.getFirst()),"cold pot refuses an ingredient");
            for(int i=0;i<99;i++) CauldronBlockEntity.serverTick(level,pos,level.getBlockState(pos),pot);
            require(!pot.isBoiling(),"not boiling before five seconds");
            CauldronBlockEntity.serverTick(level,pos,level.getBlockState(pos),pot);
            require(pot.isBoiling(),"boiling after five seconds above real fire");
            require(!drop(level,pos,recipe.get(1)) && !pot.hasBrew(),"wrong order: coal before capacity is refused, unchanged mixture");
            require(drop(level,pos,recipe.getFirst()),"root adds capacity");
            require(!drop(level,pos,"minecraft:sugar"),"effect exceeds one slot and remains unconsumed");
            require(drop(level,pos,recipe.get(1)),"coal accepted");
            require(!drop(level,pos,recipe.get(1)),"repeat without another effect refused");
            require(!drop(level,pos,"minecraft:wheat"),"one-slot effect exceeds used capacity");
            require(drop(level,pos,recipe.getLast()) && pot.getBrew().items().equals(recipe),"gunpowder completes the displayed sequence");
            require(pot.getPower()==0 && Brewing.levels(recipe).used()==1 && Brewing.isSplash(recipe),"zero-cost one-slot splash");
            BrewSkill.set(player,0);
            // Power readiness normally updates on a later world tick; keep the synchronous selftest independent of its tick phase.
            pot.primeForTest();
            level.setBlockAndUpdate(pos.below(),Blocks.AIR.defaultBlockState());
            CauldronBlockEntity.serverTick(level,pos,level.getBlockState(pos),pot);
            require(use(level,pos,player,new ItemStack(Items.GLASS_BOTTLE)).is(Items.GLASS_BOTTLE) && pot.getWater()==3000,"cold brew cannot be extracted");
            level.setBlockAndUpdate(pos.below(),Blocks.FIRE.defaultBlockState());
            for(int i=0;i<100;i++) CauldronBlockEntity.serverTick(level,pos,level.getBlockState(pos),pot);
            pot.primeForTest();
            ItemStack bottle=use(level,pos,player,new ItemStack(Items.GLASS_BOTTLE));
            BrewData data=bottle.get(WitcheryComponents.BREW.get());
            require(bottle.is(WitcheryItems.ALL.get("brewbottle").get()) && data!=null && data.items().equals(recipe) && !pot.isFilled(),"actual novice bottling drains pot and yields correct brew");
            level.setBlockAndUpdate(target.below(),Blocks.NETHERRACK.defaultBlockState());
            level.setBlockAndUpdate(target,Blocks.FIRE.defaultBlockState());
            require(level.getBlockState(target).is(Blocks.FIRE),"target fire exists");
            Brewing.impact(level,data,Vec3.atCenterOf(target),null,target,Direction.UP,player);
            require(level.getBlockState(target).isAir(),"example extinguishes target fire");
        } finally {
            for(int i=0;i<blocks.size();i++) level.setBlockAndUpdate(blocks.get(i),before.get(i));
        }
    }
    private static ItemStack use(ServerLevel level,BlockPos pos,FakePlayer player,ItemStack stack) {
        player.setItemInHand(MAIN,stack);
        level.getBlockState(pos).useItemOn(stack,level,player,MAIN,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
        return player.getMainHandItem();
    }
    static boolean drop(ServerLevel level,BlockPos pos,String id) {
        var entity=new ItemEntity(level,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id))));
        try { level.getBlockState(pos).entityInside(level,pos,entity,InsideBlockEffectApplier.NOOP,true);return entity.getItem().isEmpty(); }
        finally { entity.discard(); }
    }
    private static final class Reader extends FakePlayer {
        ItemStack opened;InteractionHand hand;
        Reader(ServerLevel level){super(level,new GameProfile(UUID.randomUUID(),"CauldronReader"));}
        @Override public void openItemGui(ItemStack book,InteractionHand hand) { this.opened=book;this.hand=hand; }
    }
    static void require(boolean passed,String what){if(!passed)throw new IllegalStateException(what);}
}
