package phoupraw.mcmod.cancelblockupdate.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;
import phoupraw.mcmod.cancelblockupdate.common.config.CBUState;
import phoupraw.mcmod.cancelblockupdate.neoforge.adapter.NeoForgeAdapter;

@Mod(CancelBlockUpdate.MOD_ID)
public final class CancelBlockUpdateNeoForge {
    public CancelBlockUpdateNeoForge(IEventBus modEventBus) {
        CBUState.initializeGameRules();
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void registerCommands(RegisterCommandsEvent event) {
        NeoForgeAdapter.registerCommands(event.getDispatcher(), event.getBuildContext());
    }

    @SubscribeEvent
    public void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        NeoForgeAdapter.selectFirstPosition(event);
    }

    @SubscribeEvent
    public void rightClick(PlayerInteractEvent.RightClickBlock event) {
        NeoForgeAdapter.selectSecondPosition(event);
    }

    @SubscribeEvent
    public void serverTick(ServerTickEvent.Post event) {
        NeoForgeAdapter.tick(event.getServer());
    }
}
