package com.rhythmine.commands;

import com.rhythmine.i18n.Messages;
import com.rhythmine.songs.gui.SoundsAdminMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class SoundsCommand implements CommandExecutor {
    private final SoundsAdminMenu menu;
    private final Messages messages;

    public SoundsCommand(SoundsAdminMenu menu, Messages messages) {
        this.menu = menu;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(messages.raw("errors.players_only"));
            return true;
        }
        menu.open(p);
        return true;
    }
}
