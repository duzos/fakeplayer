package dev.duzo.players.entities.ai;

import com.google.gson.Gson;
import dev.duzo.players.Constants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** One server-owned assignment per guard; squad changes apply even to guards in unloaded chunks. */
public final class GuardSquads {
	public static final int MAX_MEMBERS = 32;
	public static final int MAX_POINTS = 256;
	private static final Gson GSON = new Gson();
	private static final Map<MinecraftServer, GuardSquads> BY_SERVER = new WeakHashMap<>();

	public enum Mode { PATROL, OWNER, ESCORT }

	public record Squad(UUID owner, String name, List<UUID> members, Mode mode, String dimension,
						List<Long> patrol, @Nullable UUID escort) {
		public Squad {
			members = List.copyOf(members);
			patrol = List.copyOf(patrol);
			if (owner == null || !validName(name) || mode == null || dimension == null
					|| members.isEmpty() || members.size() > MAX_MEMBERS || patrol.size() > MAX_POINTS
					|| (mode == Mode.ESCORT && escort == null)) throw new IllegalArgumentException("invalid squad");
		}

		public Squad withMembers(List<UUID> next) {
			return new Squad(owner, name, next, mode, dimension, patrol, escort);
		}

		public Squad withMode(Mode next, @Nullable UUID target) {
			return new Squad(owner, name, members, next, dimension, patrol, target);
		}

		public Squad withPatrol(String world, List<Long> points) {
			return new Squad(owner, name, members, Mode.PATROL, world, points, null);
		}
	}

	private record Key(UUID owner, String name) {}
	private final Path file;
	private Map<Key, Squad> squads = new HashMap<>();
	private Map<UUID, Squad> members = new HashMap<>();
	private boolean available = true;

	private GuardSquads(Path file) {
		this.file = file;
		if (!Files.exists(file)) return;
		try (var reader = Files.newBufferedReader(file)) {
			Squad[] loaded = GSON.fromJson(reader, Squad[].class);
			if (loaded == null) throw new IOException("missing squad data");
			for (Squad squad : loaded) {
				if (squads.put(key(squad.owner(), squad.name()), squad) != null) throw new IOException("duplicate squad");
			}
			members = index(squads);
		} catch (IOException | RuntimeException e) {
			available = false;
			squads.clear();
			Constants.LOG.error("Could not load guard squads; assignments are disabled until the file is restored.", e);
		}
	}

	public static GuardSquads of(MinecraftServer server) {
		return BY_SERVER.computeIfAbsent(server, s -> new GuardSquads(s.getWorldPath(LevelResource.ROOT)
				.resolve("data").resolve("players_guard_squads.json")));
	}

	public static boolean validName(String name) {
		return name != null && name.matches("[a-zA-Z0-9_-]{1,24}");
	}

	private static Key key(UUID owner, String name) {
		return new Key(owner, name.toLowerCase(Locale.ROOT));
	}

	public List<Squad> ownedBy(UUID owner) {
		return squads.values().stream().filter(squad -> squad.owner().equals(owner))
				.sorted(Comparator.comparing(Squad::name, String.CASE_INSENSITIVE_ORDER)).toList();
	}

	@Nullable public Squad find(UUID owner, String name) { return squads.get(key(owner, name)); }

	@Nullable public Squad assignment(UUID guard, @Nullable UUID owner) {
		Squad squad = members.get(guard);
		return squad != null && squad.owner().equals(owner) ? squad : null;
	}

	public boolean set(Squad squad) {
		Map<Key, Squad> next = new HashMap<>(squads);
		next.put(key(squad.owner(), squad.name()), squad);
		return save(next);
	}

	public boolean remove(Squad squad) {
		Map<Key, Squad> next = new HashMap<>(squads);
		next.remove(key(squad.owner(), squad.name()));
		return save(next);
	}

	private static Map<UUID, Squad> index(Map<Key, Squad> source) {
		Map<UUID, Squad> index = new HashMap<>();
		for (Squad squad : source.values()) {
			for (UUID member : squad.members()) {
				if (index.put(member, squad) != null) throw new IllegalArgumentException("guard already belongs to a squad");
			}
		}
		return index;
	}

	private boolean save(Map<Key, Squad> next) {
		if (!available) return false;
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		try {
			Map<UUID, Squad> nextIndex = index(next);
			Files.createDirectories(file.getParent());
			try (var writer = Files.newBufferedWriter(temp)) {
				GSON.toJson(next.values().toArray(Squad[]::new), writer);
			}
			Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			squads = next;
			members = nextIndex;
			return true;
		} catch (IOException | RuntimeException e) {
			Constants.LOG.warn("Could not save guard squads.", e);
			return false;
		}
	}
}
