package dev.duzo.players;

import dev.duzo.players.commands.GuardSquadCommand;
import dev.duzo.players.commands.PossessionCommand;
import dev.duzo.players.commands.SendChatCommand;
import dev.duzo.players.commands.SkinUrlCommand;
import dev.duzo.players.commands.SpawnCommand;
import dev.duzo.players.commands.TraceCommand;
import dev.duzo.players.config.PlayersConfig;
import dev.duzo.players.core.FPEntities;
import dev.duzo.players.core.FPItems;
import dev.duzo.players.core.FPJobs;
import dev.duzo.players.core.FPMenus;
import dev.duzo.players.network.PlayersNetwork;
import dev.duzo.players.platform.Services;
import net.minecraft.resources.ResourceLocation;

public class PlayersCommon {
    public static void init() {
        PlayersConfig.load();

        FPItems.init();
        FPJobs.init();
        FPEntities.init();
        FPMenus.init();

        Services.COMMON_REGISTRY.registerCommand(SkinUrlCommand::register);
        Services.COMMON_REGISTRY.registerCommand(SendChatCommand::register);
        Services.COMMON_REGISTRY.registerCommand(SpawnCommand::register);
        Services.COMMON_REGISTRY.registerCommand(TraceCommand::register);
        Services.COMMON_REGISTRY.registerCommand(PossessionCommand::register);
        Services.COMMON_REGISTRY.registerCommand(GuardSquadCommand::register);

        PlayersNetwork.init();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}