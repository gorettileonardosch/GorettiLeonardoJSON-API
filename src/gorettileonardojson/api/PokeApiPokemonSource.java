package gorettileonardojson.api;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class PokeApiPokemonSource implements PokemonSource {

    private static final String API_ROOT = "https://pokeapi.co/api/v2/";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final Gson gson = new Gson();
    private final Map<String, BattleMove> moveCache = new LinkedHashMap<>();
    private final Map<String, JsonObject> typeCache = new LinkedHashMap<>();

    public List<Pokemon> createRandomTeam(Random random) throws IOException, InterruptedException {
        Set<Integer> selectedIds = new HashSet<>();
        List<Pokemon> team = new ArrayList<>();
        while (team.size() < 6) {
            int id = random.nextInt(1025) + 1;
            if (!selectedIds.add(id)) {
                continue;
            }
            Pokemon pokemon = fetchPokemon(Integer.toString(id), true);
            if (pokemon != null && pokemon.moves != null && !pokemon.moves.isEmpty()) {
                team.add(pokemon);
            }
        }
        return List.copyOf(team);
    }

    public BattleMove getMove(String name) throws IOException, InterruptedException {
        String normalized = normalize(name);
        BattleMove cached = moveCache.get(normalized);
        if (cached != null) {
            return cached;
        }
        JsonObject response = requestJson("move/" + encodePath(normalized) + "/", true);
        if (response == null) {
            throw new IOException("La mossa '" + normalized + "' non esiste in PokeAPI.");
        }
        BattleMove move = gson.fromJson(response, BattleMove.class);
        if (move == null || move.name == null) {
            throw new IOException("PokeAPI ha restituito dati non validi per la mossa '" + normalized + "'.");
        }
        moveCache.put(normalized, move);
        return move;
    }

    public Pokemon findBattleForm(Pokemon pokemon, boolean gigantamax)
            throws IOException, InterruptedException {
        String[] suffixes = gigantamax
                ? new String[]{"-gmax"}
                : new String[]{"-mega", "-mega-x", "-mega-y"};
        String baseName = pokemon.name;
        for (String suffix : suffixes) {
            Pokemon form = fetchPokemon(baseName + suffix, true);
            if (form != null) {
                return form;
            }
        }
        return null;
    }

    public double getTypeEffectiveness(String attackType, Pokemon defender)
            throws IOException, InterruptedException {
        String normalized = normalize(attackType);
        JsonObject relations = typeCache.get(normalized);
        if (relations == null) {
            JsonObject type = requestJson("type/" + encodePath(normalized) + "/", false);
            relations = type.getAsJsonObject("damage_relations");
            if (relations == null) {
                throw new IOException("PokeAPI non ha restituito le relazioni del tipo '" + normalized + "'.");
            }
            typeCache.put(normalized, relations);
        }

        double multiplier = 1.0;
        if (defender.types == null) {
            return multiplier;
        }
        for (PokemonType pokemonType : defender.types) {
            if (pokemonType.type == null || pokemonType.type.name == null) {
                continue;
            }
            String defendingType = pokemonType.type.name;
            if (containsType(relations, "no_damage_to", defendingType)) {
                return 0.0;
            }
            if (containsType(relations, "double_damage_to", defendingType)) {
                multiplier *= 2.0;
            }
            if (containsType(relations, "half_damage_to", defendingType)) {
                multiplier *= 0.5;
            }
        }
        return multiplier;
    }

    private static boolean containsType(JsonObject relations, String relation, String typeName) {
        JsonArray types = relations.getAsJsonArray(relation);
        if (types == null) {
            return false;
        }
        for (JsonElement element : types) {
            JsonObject type = element.getAsJsonObject();
            if (type.has("name") && typeName.equals(type.get("name").getAsString())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<Pokemon> findByName(String name) throws IOException, InterruptedException {
        String pokemonName = normalize(name);
        Pokemon selectedPokemon = fetchPokemon(pokemonName, true);
        if (selectedPokemon == null) {
            return List.of();
        }
        if (selectedPokemon.species == null || selectedPokemon.species.name == null) {
            return List.of(selectedPokemon);
        }

        JsonObject species = requestJson(
                "pokemon-species/" + encodePath(selectedPokemon.species.name) + "/", false);
        JsonArray varieties = species.getAsJsonArray("varieties");
        if (varieties == null || varieties.isEmpty()) {
            return List.of(selectedPokemon);
        }

        Map<String, Pokemon> pokemonByName = new LinkedHashMap<>();
        pokemonByName.put(selectedPokemon.name, selectedPokemon);
        for (JsonElement varietyElement : varieties) {
            JsonObject variety = varietyElement.getAsJsonObject();
            JsonObject pokemonReference = variety.getAsJsonObject("pokemon");
            if (pokemonReference == null || !pokemonReference.has("name")) {
                throw new IOException("La risposta PokeAPI contiene una varietà senza nome Pokémon.");
            }

            String varietyName = pokemonReference.get("name").getAsString();
            if (!pokemonByName.containsKey(varietyName)) {
                Pokemon varietyPokemon = fetchPokemon(varietyName, false);
                pokemonByName.put(varietyName, varietyPokemon);
            }
        }

        List<Pokemon> varietiesList = new ArrayList<>(pokemonByName.values());
        varietiesList.sort(Comparator.comparing(pokemon -> !pokemon.isDefault));
        return List.copyOf(varietiesList);
    }

    private Pokemon fetchPokemon(String name, boolean missingAllowed)
            throws IOException, InterruptedException {
        JsonObject response = requestJson("pokemon/" + encodePath(name) + "/", missingAllowed);
        return response == null ? null : gson.fromJson(response, Pokemon.class);
    }

    private JsonObject requestJson(String path, boolean missingAllowed)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(API_ROOT + path))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() == 404 && missingAllowed) {
            return null;
        }
        if (response.statusCode() != 200) {
            throw new IOException("Errore HTTP " + response.statusCode()
                    + " da PokeAPI: " + response.body());
        }

        try {
            JsonElement body = JsonParser.parseString(response.body());
            if (!body.isJsonObject()) {
                throw new IOException("PokeAPI ha restituito una risposta JSON non valida.");
            }
            return body.getAsJsonObject();
        } catch (JsonParseException exception) {
            throw new IOException("PokeAPI ha restituito una risposta JSON non valida.", exception);
        }
    }

    private static String normalize(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome del Pokémon non può essere vuoto.");
        }
        return name.strip().toLowerCase(Locale.ROOT).replace(' ', '-');
    }

    private static String encodePath(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
