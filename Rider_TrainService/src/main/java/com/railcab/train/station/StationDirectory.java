package com.railcab.train.station;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ports the station-list surface of ../Backend/src/services/irctc.ts:
 * {@code parseStationStrings}, {@code loadAllStations} and
 * {@code getStationCodeMap}/{@code getStationNameByCode}/{@code searchStations}.
 *
 * <p>Node sources the list from a bundled JSON file first (a live IRCTC fetch
 * is blocked by Akamai on EC2 IPs, so it's tried but effectively never the
 * actual path), falling back to a static in-code array only if the bundled
 * file is empty/unreadable. Since the bundled file
 * ({@code src/services/irctc-stations.json}) is what's actually used at
 * runtime, only that file is ported here — as
 * {@code classpath:irctc/stations.json} — loaded once at startup rather than
 * cached with a TTL, since it's a static resource, not a network call.
 */
@Component
public class StationDirectory {

	private static final Logger log = LoggerFactory.getLogger(StationDirectory.class);
	private static final String RESOURCE_PATH = "irctc/stations.json";

	private final ObjectMapper objectMapper;

	private List<StationItem> stations = List.of();
	private Map<String, String> codeToName = Map.of();

	public StationDirectory(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public record StationItem(String name, String code) {
	}

	@PostConstruct
	void load() {
		try (InputStream in = new ClassPathResource(RESOURCE_PATH).getInputStream()) {
			String[] raw = objectMapper.readValue(in, String[].class);
			this.stations = parseStationStrings(raw);
			Map<String, String> map = new LinkedHashMap<>();
			for (StationItem s : stations) {
				map.put(s.code(), s.name());
			}
			this.codeToName = Collections.unmodifiableMap(map);
			log.info("Loaded {} IRCTC stations from bundled resource", stations.size());
		} catch (Exception e) {
			log.warn("Failed to load IRCTC station list from {}", RESOURCE_PATH, e);
			this.stations = List.of();
			this.codeToName = Map.of();
		}
	}

	private static List<StationItem> parseStationStrings(String[] raw) {
		List<StationItem> result = new ArrayList<>(raw.length);
		for (String s : raw) {
			if (s == null) continue;
			int idx = s.lastIndexOf(" - ");
			StationItem item = idx == -1
					? new StationItem(s, s)
					: new StationItem(s.substring(0, idx).trim(), s.substring(idx + 3).trim());
			if (!item.code().isEmpty()) result.add(item);
		}
		return result;
	}

	/** Mirrors {@code getStationNameByCode}. */
	public String findNameByCode(String code) {
		if (code == null) return null;
		return codeToName.get(code.toUpperCase(Locale.ROOT));
	}

	/** Mirrors {@code getStationCodeMap} (code -> name). */
	public Map<String, String> codeToNameMap() {
		return codeToName;
	}

	/**
	 * Mirrors {@code searchStations}: exact code match first, then
	 * code/name-prefix match, then code/name-substring match, capped at
	 * {@code limit}.
	 */
	public List<StationItem> search(String query, int limit) {
		if (query == null || query.isBlank() || stations.isEmpty()) return List.of();

		String q = query.trim().toUpperCase(Locale.ROOT);
		List<StationItem> exact = new ArrayList<>();
		List<StationItem> prefix = new ArrayList<>();
		List<StationItem> substr = new ArrayList<>();

		for (StationItem s : stations) {
			if (s.code().equals(q)) {
				exact.add(s);
			} else if (s.code().startsWith(q) || s.name().startsWith(q)) {
				prefix.add(s);
			} else if (s.code().contains(q) || s.name().contains(q)) {
				substr.add(s);
			}
		}

		List<StationItem> merged = new ArrayList<>(exact.size() + prefix.size() + substr.size());
		merged.addAll(exact);
		merged.addAll(prefix);
		merged.addAll(substr);
		return merged.size() > limit ? merged.subList(0, limit) : merged;
	}
}
