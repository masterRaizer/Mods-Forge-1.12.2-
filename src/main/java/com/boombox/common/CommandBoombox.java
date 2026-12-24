package com.boombox.common;

import com.boombox.library.MusicLibrary;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CommandBoombox extends CommandBase {
    @Override
    public String getName() {
        return "boombox";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/boombox <reload|status>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        MusicLibrary lib = MusicLibrary.get();
        if (args.length != 1 || lib == null) throw new WrongUsageException(getUsage(sender));
        if (args[0].equals("reload")) {
            boolean started = lib.rescan();
            sender.sendMessage(new TextComponentString(started ? "Boombox: library rescan started"
                    : "Boombox: a rescan is already running (" + lib.progressDone() + "/" + lib.progressTotal() + ")"));
        } else if (args[0].equals("status")) {
            sender.sendMessage(new TextComponentString("Boombox: " + lib.tracks().size() + " tracks, folder "
                    + lib.musicDir().getAbsolutePath() + ", ffmpeg " + (lib.hasFfmpeg() ? "found" : "NOT found")
                    + (lib.scanning() ? ", scanning " + lib.progressDone() + "/" + lib.progressTotal()
                    : ", last scan: " + lib.lastResult())));
            int placed = 0, loaded = 0, playing = 0;
            for (com.boombox.state.BoomboxData d : com.boombox.state.BoomboxManager.get(server).all()) {
                if (d.playing) playing++;
                if (d.locType != com.boombox.state.BoomboxData.LOC_BLOCK) continue;
                placed++;
                net.minecraft.world.WorldServer w = server.getWorld(d.dim);
                if (w != null && w.isBlockLoaded(d.pos, false)) loaded++;
            }
            sender.sendMessage(new TextComponentString("Boombox: boxes playing " + playing + ", placed " + placed
                    + " (chunk loaded " + loaded + ")"));
        } else {
            throw new WrongUsageException(getUsage(sender));
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos pos) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, Arrays.asList("reload", "status"))
                : Collections.emptyList();
    }
}
