package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.presentation.text.CompositionBar;
import com.agsl.elesora.presentation.text.DetailsHint;
import com.agsl.elesora.presentation.text.DomainBadge;
import com.agsl.elesora.presentation.text.FireworkPalette;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.presentation.text.NotationBoard;
import com.agsl.elesora.presentation.text.PartsBar;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class TooltipComponents {
    private TooltipComponents() {
    }

    @SubscribeEvent
    public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(CompositionBar.class, bar -> new ClientSegmentBar(bar));
        event.register(LiquidLayerChips.class, layers -> new ClientSegmentBar(layers));
        event.register(PartsBar.class, parts -> new ClientSegmentBar(parts));
        event.register(DomainBadge.class, ClientDomainBadge::new);
        event.register(FireworkPalette.class, ClientFireworkPalette::new);
        event.register(DetailsHint.class, ignored -> new ClientDetailsHint());
        event.register(NotationBoard.class, board -> new ClientNotationBoard(board));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        BindingTooltip.reset();
        ElementTableState.clear();
        NaturalWaterlogged.clear();
        LiquidFieldState.clear();
        GasVolumeState.clear();
        FireworkView.clear();
        GasFog.clear();
    }
}
