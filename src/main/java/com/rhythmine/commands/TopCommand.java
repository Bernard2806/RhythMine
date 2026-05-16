package com.rhythmine.commands;

import com.rhythmine.score.ScoreService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

public final class TopCommand implements CommandExecutor {
    private final ScoreService scores;

    public TopCommand(ScoreService scores) {
        this.scores = scores;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage("Usage: /top <songId>");
            return true;
        }
        String songId = args[0];
        List<ScoreService.Entry> top = scores.top(songId);
        if (top.isEmpty()) {
            sender.sendMessage("No scores for song: " + songId);
            return true;
        }
        sender.sendMessage("Top for '" + songId + "':");
        for (int i = 0; i < top.size(); i++) {
            var e = top.get(i);
            sender.sendMessage("#" + (i + 1) + " " + e.playerName() + " - " + e.score());
        }
        return true;
    }
}
