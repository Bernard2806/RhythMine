package com.rhythmine.commands;

import com.rhythmine.rythm.gui.RythmArenaMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class RythmCommand implements CommandExecutor {
    private final RythmArenaMenu menu;

    public RythmCommand(RythmArenaMenu menu) {
        this.menu = menu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(menu.messages().raw("errors.players_only"));
            return true;
        }

        menu.open(p);
        return true;
    }
}
