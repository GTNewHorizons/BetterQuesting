package betterquesting.commands.admin;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;

import betterquesting.commands.QuestCommandBase;
import betterquesting.handlers.SaveLoadHandler;

public class QuestCommandRetryGlobalProgress extends QuestCommandBase {

    @Override
    public String getCommand() {
        return "retryglobalprogress";
    }

    @Override
    public void runCommand(MinecraftServer server, CommandBase command, ICommandSender sender, String[] args) {
        if (!SaveLoadHandler.INSTANCE.retryGlobalProgressLoad()) {
            throw new CommandException("betterquesting.cmd.retryglobalprogress.failed");
        }
        sender.addChatMessage(new ChatComponentTranslation("betterquesting.cmd.retryglobalprogress.ready"));
    }
}
