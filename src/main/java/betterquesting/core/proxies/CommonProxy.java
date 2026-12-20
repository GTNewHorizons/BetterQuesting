package betterquesting.core.proxies;

import java.util.concurrent.Callable;

import net.minecraft.command.ICommandManager;
import net.minecraft.command.ServerCommandManager;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;

import com.google.common.util.concurrent.ListenableFuture;

import betterquesting.api.storage.BQ_Settings;
import betterquesting.commands.BQ_CommandAdmin;
import betterquesting.commands.BQ_CommandUser;
import betterquesting.commands.BQ_CopyProgress;
import betterquesting.core.BetterQuesting;
import betterquesting.core.ExpansionLoader;
import betterquesting.handlers.EventHandler;
import betterquesting.handlers.GuiHandler;
import betterquesting.handlers.SaveLoadHandler;
import betterquesting.handlers.ServerTaskScheduler;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.NetworkRegistry;

public class CommonProxy {

    private ServerTaskScheduler taskScheduler;

    public boolean isClient() {
        return false;
    }

    public void registerHandlers() {
        ExpansionLoader.INSTANCE.initCommonAPIs();

        final EventHandler handler = new EventHandler();
        MinecraftForge.EVENT_BUS.register(handler);
        MinecraftForge.TERRAIN_GEN_BUS.register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(handler);

        NetworkRegistry.INSTANCE.registerGuiHandler(BetterQuesting.instance, new GuiHandler());
    }

    public void registerRenderers() {}

    public void serverStarting(FMLServerStartingEvent event) {
        MinecraftServer server = event.getServer();
        ICommandManager command = server.getCommandManager();
        ServerCommandManager manager = (ServerCommandManager) command;

        manager.registerCommand(new BQ_CopyProgress());
        manager.registerCommand(new BQ_CommandAdmin());
        manager.registerCommand(new BQ_CommandUser());

        SaveLoadHandler.INSTANCE.loadDatabases(server);
        if (BQ_Settings.loadDefaultsOnStartup) {
            loadDefaultQuestDatabase(server, manager, "Loading default quest database");
        } else if (SaveLoadHandler.INSTANCE.hasUpdate()) {
            loadDefaultQuestDatabase(server, manager, "Modpack has been updated, loading default quest database");
        }
        SaveLoadHandler.INSTANCE.ensureGlobalProgressLoaded();
        this.taskScheduler = new ServerTaskScheduler(Thread.currentThread());
        FMLCommonHandler.instance()
            .bus()
            .register(this.taskScheduler);
    }

    private void loadDefaultQuestDatabase(MinecraftServer server, ServerCommandManager manager, String message) {
        try {
            BetterQuesting.logger.info(message);
            final long l = System.currentTimeMillis();
            manager.executeCommand(server, "/bq_admin default load");
            BetterQuesting.logger.info("Loading quest data base took {}ms", System.currentTimeMillis() - l);
        } catch (Exception e) {
            BetterQuesting.logger.error("Could not load the default quest database", e);
        }
    }

    public void serverStopped(FMLServerStoppedEvent event) {
        SaveLoadHandler.INSTANCE.saveGlobalQuestIndex();
        SaveLoadHandler.INSTANCE.unloadDatabases();
        if (this.taskScheduler != null) {
            FMLCommonHandler.instance()
                .bus()
                .unregister(this.taskScheduler);
            this.taskScheduler = null;
        }
    }

    public <T> ListenableFuture<T> scheduleServerTask(Callable<T> callable, boolean allowImmediate) {
        if (this.taskScheduler != null) {
            return this.taskScheduler.scheduleServerTask(callable, allowImmediate);
        }
        return null;
    }
}
