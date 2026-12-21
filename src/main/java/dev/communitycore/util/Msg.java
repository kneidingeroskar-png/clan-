package dev.communitycore.util;

import net.minecraft.command.DefaultPermissions;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/** Hilfsfunktionen für Texte, Farben und Rechte. */
public final class Msg {
	private Msg() {
	}

	/** Wandelt "&cRot &lFett" in einen farbigen Text um. */
	public static MutableText color(String input) {
		MutableText out = Text.empty();
		if (input == null || input.isEmpty()) return out;
		List<Formatting> active = new ArrayList<>();
		StringBuilder buf = new StringBuilder();
		for (int i = 0; i < input.length(); i++) {
			char c = input.charAt(i);
			if ((c == '&' || c == '§') && i + 1 < input.length()) {
				Formatting f = Formatting.byCode(Character.toLowerCase(input.charAt(i + 1)));
				if (f != null) {
					flush(out, buf, active);
					if (f == Formatting.RESET) {
						active.clear();
					} else if (f.isColor()) {
						active.clear();
						active.add(f);
					} else {
						active.add(f);
					}
					i++;
					continue;
				}
			}
			buf.append(c);
		}
		flush(out, buf, active);
		return out;
	}

	private static void flush(MutableText out, StringBuilder buf, List<Formatting> active) {
		if (buf.isEmpty()) return;
		out.append(Text.literal(buf.toString()).formatted(active.toArray(new Formatting[0])));
		buf.setLength(0);
	}

	/** Entfernt alle &-Farbcodes. */
	public static String strip(String input) {
		return input == null ? "" : input.replaceAll("(?i)[&§][0-9a-fk-or]", "");
	}

	public static MutableText info(String text) {
		return Text.literal(text).formatted(Formatting.YELLOW);
	}

	public static MutableText ok(String text) {
		return Text.literal(text).formatted(Formatting.GREEN);
	}

	public static MutableText err(String text) {
		return Text.literal(text).formatted(Formatting.RED);
	}

	public static MutableText hl(String text) {
		return Text.literal(text).formatted(Formatting.GOLD);
	}

	/** Klickbarer Knopf, der einen Befehl ausführt. */
	public static MutableText button(String label, Formatting color, String command, String hover) {
		return Text.literal(label).formatted(color, Formatting.BOLD).styled(s -> s
				.withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Text.literal(hover))));
	}

	/** Text, der beim Klick einen Befehl in die Chatzeile schreibt. */
	public static MutableText suggest(String label, Formatting color, String command) {
		return Text.literal(label).formatted(color).styled(s -> s
				.withClickEvent(new ClickEvent.SuggestCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Text.literal(command))));
	}

	public static void send(ServerPlayerEntity player, Text text) {
		player.sendMessage(text);
	}

	/** OP-Level 2 (Gamemaster) oder Konsole. */
	public static boolean isAdmin(ServerCommandSource source) {
		return source.getPermissions().hasPermission(DefaultPermissions.GAMEMASTERS);
	}
}
