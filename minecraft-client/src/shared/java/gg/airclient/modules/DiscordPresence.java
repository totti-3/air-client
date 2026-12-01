package gg.airclient.modules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.airclient.AirClient;
import gg.airclient.core.Module;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * Discord Rich Presence through the Discord app's local IPC pipe (Windows). Nothing goes over the
 * network from here: the Discord app on this PC shows the activity. Discord shows the name of the
 * Discord application whose id is configured, so the player uses their own application.
 */
public final class DiscordPresence extends Module {
	private static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2;
	/** The Air Client application on Discord: its name is what Discord shows. */
	public static final String APP_ID = "1522208609738428516";
	/** The large picture of the activity. */
	public static final String IMAGE = "https://i.ibb.co/BHKYTDRS/icon.png";
	private final Object lock = new Object();
	private RandomAccessFile pipe;
	private String connectedId;
	private volatile String status = "off";
	private volatile String lastError = "";
	private volatile String lastSent = "";
	private long startedAt;
	private long nextUpdate;
	private Thread worker;
	public volatile int activitiesSent;

	public String status() {
		return status;
	}

	public String lastError() {
		return lastError;
	}

	@Override
	protected void onEnable() {
		startedAt = System.currentTimeMillis() / 1000;
		nextUpdate = 0;
		lastSent = "";
	}

	@Override
	protected void onDisable() {
		Thread t = new Thread(this::disconnect, "Air Client Discord disconnect");
		t.setDaemon(true);
		t.start();
		status = "off";
	}

	@Override
	protected void onSettingsChanged() {
		nextUpdate = 0;
		lastSent = "";
	}

	/** Discord marks failed commands with evt "ERROR"; successful answers carry evt null. */
	private static boolean isError(JsonObject answer) {
		return answer.has("evt") && !answer.get("evt").isJsonNull() && "ERROR".equals(answer.get("evt").getAsString());
	}

	private static boolean windows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	// ───────── IPC ─────────

	private void write(int op, JsonObject payload) throws IOException {
		byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
		ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(op).putInt(body.length).put(body);
		pipe.write(b.array());
	}

	private JsonObject read() throws IOException {
		byte[] head = new byte[8];
		pipe.readFully(head);
		ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
		int op = h.getInt(), len = h.getInt();
		if (len < 0 || len > 65536) throw new IOException("bad frame from Discord");
		byte[] body = new byte[len];
		pipe.readFully(body);
		JsonObject o = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
		o.addProperty("_op", op);
		return o;
	}

	/** Opens the first Discord pipe that answers and shakes hands. Returns null on success, else the reason. */
	public String connect(String appId) {
		synchronized (lock) {
			disconnect();
			if (!windows()) return "Discord Presence works on Windows only";
			if (!appId.matches("\\d{16,22}")) return "enter the application ID of your Discord application";
			for (int i = 0; i < 10; i++) {
				try {
					pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
					break;
				} catch (IOException e) {
					// not this pipe number
				}
			}
			if (pipe == null) return "Discord is not running";
			try {
				JsonObject hello = new JsonObject();
				hello.addProperty("v", 1);
				hello.addProperty("client_id", appId);
				write(HANDSHAKE, hello);
				JsonObject answer = read();
				int op = answer.get("_op").getAsInt();
				if (op == CLOSE || (isError(answer))) {
					String msg = answer.has("message") ? answer.get("message").getAsString()
							: answer.has("data") && answer.getAsJsonObject("data").has("message") ? answer.getAsJsonObject("data").get("message").getAsString() : answer.toString();
					disconnect();
					return "Discord refused the application ID: " + msg;
				}
				connectedId = appId;
				return null;
			} catch (IOException | RuntimeException e) {
				disconnect();
				return "Discord did not answer: " + e.getMessage();
			}
		}
	}

	private void disconnect() {
		synchronized (lock) {
			if (pipe != null) {
				try {
					pipe.close();
				} catch (IOException ignored) {
					// already gone
				}
			}
			pipe = null;
			connectedId = null;
		}
	}

	private String send(JsonObject activity) {
		synchronized (lock) {
			try {
				JsonObject args = new JsonObject();
				args.addProperty("pid", ProcessHandle.current().pid());
				args.add("activity", activity);
				JsonObject cmd = new JsonObject();
				cmd.addProperty("cmd", "SET_ACTIVITY");
				cmd.add("args", args);
				cmd.addProperty("nonce", UUID.randomUUID().toString());
				write(FRAME, cmd);
				JsonObject answer = read();
				if (isError(answer)) {
					return "Discord: " + answer.getAsJsonObject("data").get("message").getAsString();
				}
				activitiesSent++;
				return null;
			} catch (IOException | RuntimeException e) {
				disconnect();
				return "connection lost: " + e.getMessage();
			}
		}
	}

	// ───────── what is shown ─────────

	/** The activity for the current game state; also used by the self-test. */
	public JsonObject activity() {
		JsonObject a = new JsonObject();
		String details, state;
		if (mc.level == null || mc.player == null) {
			details = "In the menus";
		} else if (mc.getSingleplayerServer() != null) {
			details = "Playing singleplayer";
		} else {
			var server = mc.getCurrentServer();
			details = bool("server") && server != null ? "Playing on " + server.ip : "Playing multiplayer";
		}
		state = "Minecraft " + SharedConstants.getCurrentVersion().name() + " · Air Client";
		if (bool("dimension") && mc.level != null) {
			String dim = mc.level.dimension() == Level.NETHER ? "the Nether" : mc.level.dimension() == Level.END ? "the End" : "the Overworld";
			state = "In " + dim + " · Air Client";
		}
		a.addProperty("details", details);
		a.addProperty("state", state);
		if (bool("elapsed")) {
			JsonObject ts = new JsonObject();
			ts.addProperty("start", startedAt);
			a.add("timestamps", ts);
		}
		JsonObject assets = new JsonObject();
		assets.addProperty("large_image", IMAGE);
		assets.addProperty("large_text", "Air Client – PLAY FREELY.");
		a.add("assets", assets);
		return a;
	}

	@Override
	public void tick() {
		update();
	}

	/** Also runs outside a world (from the client tick), so the menus show as well. */
	public void update() {
		if (!enabled()) return;
		long now = System.currentTimeMillis();
		if (now < nextUpdate || (worker != null && worker.isAlive())) return;
		JsonObject act = activity();
		String key = act.toString();
		// Discord allows a few updates per 20 seconds; only send on change, at most every 15 s
		nextUpdate = now + (key.equals(lastSent) && pipe != null ? 15_000 : 2_000);
		if (key.equals(lastSent) && pipe != null) return;
		String appId = APP_ID;
		worker = new Thread(() -> {
			String err = null;
			if (pipe == null || !appId.equals(connectedId)) err = connect(appId);
			if (err == null) err = send(act);
			if (err == null) {
				lastSent = key;
				status = "showing";
				lastError = "";
			} else {
				status = "not connected";
				if (!err.equals(lastError)) System.out.println("[AirClient] Discord Presence: " + err);
				lastError = err;
				nextUpdate = System.currentTimeMillis() + 20_000;
			}
		}, "Air Client Discord presence");
		worker.setDaemon(true);
		worker.start();
	}

	/** Client tick hook for the menus. */
	public static void clientTick() {
		if (AirClient.modules() == null) return;
		DiscordPresence m = AirClient.modules().get(DiscordPresence.class);
		if (m.enabled() && m.mc.player == null) m.update();
	}

}
