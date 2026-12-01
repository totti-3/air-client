package gg.airclient.modules;

import gg.airclient.AirClient;
import gg.airclient.compat.Compat;
import gg.airclient.core.HudModule;
import gg.airclient.core.Module;
import gg.airclient.core.TextHud;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.track.Combat;
import gg.airclient.track.Frames;
import net.minecraft.world.entity.Entity;

import java.time.LocalTime;
import java.util.Locale;

/** Text-based HUD elements. */
public final class InfoHuds {
	private InfoHuds() {
	}

	public static final class Fps extends TextHud {
		@Override
		protected void lines() {
			int fps = mc.getFps();
			String s = str("format").replace("{n}", String.valueOf(fps));
			if (bool("colorByFps")) line(s, fps >= 120 ? Colors.OK : fps >= 60 ? 0xFFFFD166 : Colors.DANGER);
			else line(s);
		}
	}

	public static final class Ping extends TextHud {
		@Override
		protected void lines() {
			int ping = Game.ping();
			String n = ping < 0 ? "-" : String.valueOf(ping);
			String s = str("format").replace("{n}", n);
			if (bool("colorByPing") && ping >= 0) line(s, ping < 60 ? Colors.OK : ping < 150 ? 0xFFFFD166 : Colors.DANGER);
			else line(s);
		}
	}

	public static final class Coordinates extends TextHud {
		@Override
		protected void lines() {
			int dec = i("decimals");
			String f = "%." + dec + "f";
			double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
			String sx = String.format(Locale.ROOT, f, x), sy = String.format(Locale.ROOT, f, y), sz = String.format(Locale.ROOT, f, z);
			String dir = bool("direction") ? " " + Game.direction(true) : "";
			if (str("layout").equals("horizontal")) {
				line("XYZ: " + sx + ", " + sy + ", " + sz + dir);
			} else {
				line("X: " + sx + dir);
				line("Y: " + sy);
				line("Z: " + sz);
			}
			if (bool("nether") && mc.level != null) {
				boolean nether = mc.level.dimension().identifier().getPath().equals("the_nether");
				double k = nether ? 8.0 : 0.125;
				line((nether ? "Overworld: " : "Nether: ") + String.format(Locale.ROOT, "%.0f, %.0f", x * k, z * k), color("accentColor"));
			}
			if (bool("biome")) line(Game.biome(), color("accentColor"));
		}
	}

	public static final class Direction extends TextHud {
		@Override
		protected void lines() {
			switch (str("format")) {
				case "short" -> line(Game.direction(true));
				case "degrees" -> line(Math.round(Game.yaw360()) + "°");
				default -> line(Game.direction(false));
			}
		}
	}

	public static final class Clock extends TextHud {
		@Override
		protected void lines() {
			int h, m, s;
			if (str("source").equals("game")) {
				long t = (Compat.dayTime() + 6000) % 24000;
				h = (int) (t / 1000);
				m = (int) ((t % 1000) * 60 / 1000);
				s = 0;
			} else {
				LocalTime now = LocalTime.now();
				h = now.getHour();
				m = now.getMinute();
				s = now.getSecond();
			}
			String suffix = "";
			if (!bool("h24")) {
				suffix = h >= 12 ? " PM" : " AM";
				h = h % 12 == 0 ? 12 : h % 12;
			}
			String out = String.format(Locale.ROOT, "%02d:%02d", h, m);
			if (bool("seconds") && !str("source").equals("game")) out += String.format(Locale.ROOT, ":%02d", s);
			line(out + suffix);
		}
	}

	public static final class Stopwatch extends TextHud {
		private long accumulated;
		private long startedAt;

		@Override
		public boolean onKey() {
			if (mc.player != null && mc.player.isShiftKeyDown()) {
				accumulated = 0;
				startedAt = 0;
			} else if (startedAt != 0) {
				accumulated += System.currentTimeMillis() - startedAt;
				startedAt = 0;
			} else {
				startedAt = System.currentTimeMillis();
			}
			return true;
		}

		@Override
		protected void lines() {
			long total = accumulated + (startedAt != 0 ? System.currentTimeMillis() - startedAt : 0);
			line(Game.time(total, bool("millis")), startedAt != 0 ? color("accentColor") : 0);
		}
	}

	public static final class Playtime extends TextHud {
		@Override
		protected void lines() {
			line(str("format").replace("{t}", Game.time(System.currentTimeMillis() - Combat.sessionStart, false)));
		}
	}

	public static final class Memory extends HudModule {
		private String text = "";
		private float used;

		@Override
		protected void measure(Draw d, int[] size) {
			Runtime rt = Runtime.getRuntime();
			long max = rt.maxMemory(), usedB = rt.totalMemory() - rt.freeMemory();
			used = (float) usedB / max;
			long um = usedB / 1048576, mm = max / 1048576;
			text = switch (str("format")) {
				case "used/max" -> "Mem: " + um + "/" + mm + " MB";
				case "both" -> "Mem: " + Math.round(used * 100) + "% " + um + "/" + mm + " MB";
				default -> "Mem: " + Math.round(used * 100) + "%";
			};
			size[0] = labelWidth(d, text);
			size[1] = bool("bar") ? 13 : 8;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			label(d, text, 0, 0);
			if (bool("bar")) {
				int fg = used > 0.85f ? Colors.DANGER : color("accentColor");
				Ui.hbar(d, 0, 10, w, 3, used, Colors.alpha(0x60FFFFFF, opacity), Colors.alpha(fg, opacity));
			}
		}
	}

	public static final class Biome extends TextHud {
		@Override
		protected void lines() {
			line((bool("label") ? "Biome: " : "") + Game.biome());
		}
	}

	public static final class WorldInfo extends TextHud {
		@Override
		protected void lines() {
			if (mc.level == null) return;
			long time = Compat.dayTime();
			if (bool("dimension")) line(Game.dimension());
			if (bool("day")) line("Day " + (time / 24000 + 1));
			if (bool("time")) {
				long t = (time + 6000) % 24000;
				line(String.format(Locale.ROOT, "%02d:%02d", t / 1000, (t % 1000) * 60 / 1000));
			}
			if (bool("weather")) line(mc.level.isThundering() ? "Thunderstorm" : mc.level.isRaining() ? "Rain" : "Clear");
		}
	}

	public static final class ServerInfo extends TextHud {
		@Override
		protected void lines() {
			if (bool("address")) line(Game.serverAddress());
			if (bool("players") && mc.getConnection() != null) line(mc.getConnection().getOnlinePlayers().size() + " online", color("accentColor"));
			if (bool("ping")) {
				int ping = Game.ping();
				line(ping < 0 ? "Ping: -" : "Ping: " + ping + " ms");
			}
		}
	}

	public static final class CustomText extends TextHud {
		@Override
		protected void lines() {
			String t = str("text");
			if (t.isBlank()) return;
			int ping = Game.ping();
			t = t.replace("{name}", mc.player.getName().getString()).replace("{fps}", String.valueOf(mc.getFps())).replace("{ping}", ping < 0 ? "-" : String.valueOf(ping))
					.replace("{x}", String.valueOf((int) Math.floor(mc.player.getX()))).replace("{y}", String.valueOf((int) Math.floor(mc.player.getY())))
					.replace("{z}", String.valueOf((int) Math.floor(mc.player.getZ()))).replace("{time}", LocalTime.now().withNano(0).toString())
					.replace("{server}", Game.serverAddress()).replace("&", "§");
			for (String part : t.split("\\\\n")) line(part);
		}
	}

	public static final class Watermark extends HudModule {
		private String text = "";
		/** set by AirClient while it draws on top of an open menu */
		public static boolean screenPass;

		public boolean onlyInGuis() {
			return bool("onlyInGuis");
		}

		@Override
		protected boolean hasContent() {
			return !bool("onlyInGuis") || screenPass;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			text = switch (str("style")) {
				case "slogan" -> "AIR CLIENT · PLAY FREELY.";
				default -> "AIR CLIENT";
			};
			if (bool("version")) text += " " + AirClient.VERSION;
			size[0] = labelWidth(d, text) + (str("style").equals("logo") ? 13 : 0);
			size[1] = 9;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			int x = 0;
			if (str("style").equals("logo")) {
				// three airflow strokes
				int a = Colors.alpha(color("accentColor"), opacity);
				int b = Colors.alpha(Colors.ACCENT2, opacity);
				Ui.round(d, 0, 1, 9, 2, 1, a);
				Ui.round(d, 2, 4, 8, 2, 1, Colors.lerp(a, b, 0.5f));
				Ui.round(d, 0, 7, 6, 2, 1, b);
				x = 13;
			}
			label(d, text, x, 1);
		}
	}

	public static final class KeybindDisplay extends TextHud {
		@Override
		protected void lines() {
			int max = i("max");
			line("Menu: " + Game.keyName(AirClient.config().menuKey()), color("accentColor"));
			for (Module m : AirClient.modules().all()) {
				if (lines.size() >= max) break;
				if (m.key <= 0 || (bool("onlyEnabled") && !m.enabled())) continue;
				line(m.def.name + ": " + Game.keyName(m.key));
			}
		}
	}

	public static final class KillCounter extends TextHud {
		@Override
		protected void lines() {
			line(str("format").replace("{n}", String.valueOf(bool("playersOnly") ? Combat.playerKills : Combat.kills)));
		}
	}

	public static final class ComboCounter extends HudModule {
		private String text = "";
		private int shown;
		private long changedAt;

		@Override
		public void tick() {
			if (Combat.combo > 0 && System.currentTimeMillis() - Combat.comboAt > (long) (num("resetSeconds") * 1000)) Combat.combo = 0;
		}

		@Override
		protected boolean hasContent() {
			return Combat.combo > 0 || !bool("hideAtZero");
		}

		@Override
		protected void measure(Draw d, int[] size) {
			if (Combat.combo != shown) {
				shown = Combat.combo;
				changedAt = System.currentTimeMillis();
			}
			text = str("format").replace("{n}", String.valueOf(Combat.combo));
			size[0] = labelWidth(d, text);
			size[1] = 8;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			float t = (System.currentTimeMillis() - changedAt) / 180f;
			if (bool("animate") && t < 1f && shown > 0) {
				float s = 1f + 0.35f * (1f - t) * (1f - t);
				d.push();
				d.translate(w / 2f, h / 2f);
				d.scale(s, s);
				label(d, text, -w / 2, -h / 2, Colors.lerp(color("accentColor"), textColor(), t));
				d.pop();
			} else {
				label(d, text, 0, 0);
			}
		}
	}

	public static final class ReachDisplay extends TextHud {
		@Override
		protected void lines() {
			if (Combat.lastReachAt == 0 || System.currentTimeMillis() - Combat.lastReachAt > (long) (num("holdSeconds") * 1000)) return;
			line(str("format").replace("{d}", String.format(Locale.ROOT, "%." + i("decimals") + "f", Combat.lastReach)));
		}

		@Override
		protected String placeholder() {
			return str("format").replace("{d}", "0.00");
		}
	}

	public static final class SessionStats extends TextHud {
		@Override
		protected void lines() {
			line("Session", color("accentColor"));
			if (bool("kills")) line("Kills: " + Combat.kills);
			if (bool("hits")) line("Hits: " + Combat.hits);
			if (bool("bestCombo")) line("Best combo: " + Combat.bestCombo);
			if (bool("avgReach")) line("Avg reach: " + (Combat.hits == 0 ? "-" : String.format(Locale.ROOT, "%.2f", Combat.reachSum / Combat.hits)));
			if (bool("time")) line("Time: " + Game.time(System.currentTimeMillis() - Combat.sessionStart, false));
		}
	}

	public static final class PerformanceDiagnostics extends TextHud {
		@Override
		protected void lines() {
			float avg = Frames.avgFps(2f);
			line(String.format(Locale.ROOT, "%.0f FPS  %.1f ms", avg, avg <= 0 ? 0 : 1000f / avg), color("accentColor"));
			line(String.format(Locale.ROOT, "1%% low: %.0f", Frames.low1(5f)));
			if (bool("entities") && mc.level != null) {
				int n = 0;
				for (Entity ignored : mc.level.entitiesForRendering()) n++;
				line("Entities: " + n);
			}
			if (bool("particles")) line("Air particles: " + Fx.count());
			if (bool("chunks")) line("Render distance: " + mc.options.renderDistance().get());
			if (bool("memory")) {
				Runtime rt = Runtime.getRuntime();
				line("Memory: " + (rt.totalMemory() - rt.freeMemory()) / 1048576 + "/" + rt.maxMemory() / 1048576 + " MB");
			}
		}
	}
}
