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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PokeApiPokemonSource implements PokemonSource {

    private static final String API_ROOT = "https://pokeapi.co/api/v2/";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final Gson gson = new Gson();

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
