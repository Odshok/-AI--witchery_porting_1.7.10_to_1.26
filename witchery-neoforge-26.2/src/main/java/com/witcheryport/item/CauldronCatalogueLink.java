package com.witcheryport.item;

import java.util.Optional;

import com.witcheryport.Witchery;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.CustomClickActionEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The vanilla book's search link opens the search UI for the held guide. */
@EventBusSubscriber(modid = Witchery.MODID)
public record CauldronCatalogueLink(boolean offhand) implements CustomPacketPayload {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "cauldron_catalogue");
    public static final Type<CauldronCatalogueLink> TYPE = new Type<>(ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, CauldronCatalogueLink> CODEC =
            ByteBufCodecs.BOOL.map(CauldronCatalogueLink::new, CauldronCatalogueLink::offhand).cast();

    public InteractionHand hand() {
        return offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    @Override
    public Type<CauldronCatalogueLink> type() {
        return TYPE;
    }

    static Component component() {
        return CauldronGuideItem.tr("catalog.search").copy().withStyle(style -> style
                .withClickEvent(new ClickEvent.Custom(ID, Optional.empty())).withColor(ChatFormatting.DARK_BLUE).withUnderlined(true));
    }

    @SubscribeEvent
    static void click(CustomClickActionEvent event) {
        if (!ID.equals(event.getIdentifier())) return;
        event.setCanceled(true);
        var player = event.getPlayer();
        if (player == null) return;
        for (InteractionHand hand : InteractionHand.values()) {
            if (CauldronGuideItem.hasCatalogue(player.getItemInHand(hand))) {
                PacketDistributor.sendToPlayer(player, new CauldronCatalogueLink(hand == InteractionHand.OFF_HAND));
                return;
            }
        }
    }
}
