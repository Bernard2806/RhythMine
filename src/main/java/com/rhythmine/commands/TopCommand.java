package com.rhythmine.commands;

import com.rhythmine.score.ScoreService;
import com.rhythmine.i18n.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

public final class TopCommand implements CommandExecutor {
    private final ScoreService scores;
    private final Messages messages;

    public TopCommand(ScoreService scores, Messages messages) {
        this.scores = scores;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(messages.raw("top.usage"));
            return true;
        }
        String songId = args[0];
        List<ScoreService.Entry> top = scores.top(songId);
        if (top.isEmpty()) {
            sender.sendMessage(messages.format("top.none", java.util.Map.of("song", songId)));
            return true;
        }
        sender.sendMessage(messages.format("top.header", java.util.Map.of("song", songId)));
        for (int i = 0; i < top.size(); i++) {
            var e = top.get(i);
            sender.sendMessage(messages.format("top.line", java.util.Map.of(
                    "pos", Integer.toString(i + 1),
                    "name", e.playerName(),
                    "score", Integer.toString(e.score())
            )));
        }
        return true;
    }
}
