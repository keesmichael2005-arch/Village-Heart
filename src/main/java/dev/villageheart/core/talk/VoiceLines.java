package dev.villageheart.core.talk;

import dev.villageheart.core.sim.Json;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** The table of recorded lines (#162), read from {@code assets/villageheart/voice_lines.json}. The lines are data: never changed in code. */
public final class VoiceLines {
	public static final VoiceLines EMPTY = new VoiceLines(List.of());

	private final List<VoiceLine> all;
	private final Map<String, VoiceLine> byId = new LinkedHashMap<>();
	private final Map<String, List<VoiceLine>> pools = new LinkedHashMap<>();
	private final List<Conversation> conversations;

	private VoiceLines(List<VoiceLine> lines) {
		all = List.copyOf(lines);
		Map<Integer, List<VoiceLine>> chats = new TreeMap<>();
		for (VoiceLine l : all) {
			if (byId.put(l.id(), l) != null) throw new IllegalArgumentException("two voice lines called " + l.id());
			if (l.chat() > 0) chats.computeIfAbsent(l.chat(), k -> new ArrayList<>()).add(l);
			else pools.computeIfAbsent(key(l.situation(), l.voice()), k -> new ArrayList<>()).add(l);
		}
		List<Conversation> out = new ArrayList<>();
		chats.forEach((n, parts) -> {
			parts.sort(Comparator.comparingInt(VoiceLine::part));
			out.add(new Conversation(n, List.copyOf(parts)));
		});
		conversations = List.copyOf(out);
	}

	/** Reads the table: a list of lines, or an object with the list under {@code lines}. */
	public static VoiceLines parse(String json) {
		Object root = Json.parse(json);
		if (root instanceof Map<?, ?> m) root = m.get("lines");
		if (!(root instanceof List<?> list)) throw new IllegalArgumentException("voice lines: a list expected");
		List<VoiceLine> out = new ArrayList<>();
		for (Object o : list) {
			if (!(o instanceof Map<?, ?> l)) throw new IllegalArgumentException("voice lines: not a line: " + o);
			String id = (String) l.get("id");
			int chat = number(l.get("chat")).intValue(), part = number(l.get("part")).intValue();
			Situation situation = chat > 0 ? null : Situation.byId(String.valueOf(l.get("situation")))
					.orElseThrow(() -> new IllegalArgumentException("voice line " + id + ": no situation " + l.get("situation")));
			out.add(new VoiceLine(id, Voice.valueOf(String.valueOf(l.get("gender")).toUpperCase(Locale.ROOT)), situation, chat, part,
					(String) l.get("text"), number(l.get("seconds")).doubleValue(), (String) l.get("loud")));
		}
		return new VoiceLines(out);
	}

	private static Number number(Object o) { return o instanceof Number n ? n : 0; }

	private static String key(Situation s, Voice v) { return s + "/" + v; }

	public List<VoiceLine> all() { return all; }

	public Optional<VoiceLine> byId(String id) { return Optional.ofNullable(byId.get(id)); }

	/** The lines of one situation in one voice, in the table's order. */
	public List<VoiceLine> pool(Situation situation, Voice voice) { return pools.getOrDefault(key(situation, voice), List.of()); }

	public List<Conversation> conversations() { return conversations; }
}
