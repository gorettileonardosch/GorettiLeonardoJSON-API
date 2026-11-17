package gorettileonardojson.api;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public class JsonFilePokemonSource implements PokemonSource {

    private static final Type CATALOG_TYPE = new TypeToken<List<Pokemon>>() {
    }.getType();

    private final Path file;
    private final Gson gson = new Gson();

    public JsonFilePokemonSource(Path file) {
        this.file = file;
    }

    @Override
    public List<Pokemon> findByName(String name) throws IOException {
        String normalized = normalize(name);
        List<Pokemon> catalog = findAll();
        Pokemon match = catalog.stream()
                .filter(pokemon -> pokemon.name != null
                        && normalize(pokemon.name).equals(normalized))
                .findFirst()
                .orElseGet(() -> catalog.stream()
                        .filter(pokemon -> pokemon.species != null
                                && pokemon.species.name != null
                                && normalize(pokemon.species.name).equals(normalized))
                        .findFirst()
                        .orElse(null));
        if (match == null) {
            return List.of();
        }

        if (match.species == null || match.species.name == null) {
            return List.of(match);
        }
        String speciesName = match.species.name;
        return catalog.stream()
                .filter(pokemon -> pokemon.species != null
                        && speciesName.equalsIgnoreCase(pokemon.species.name))
                .toList();
    }

    public List<Pokemon> findAll() throws IOException {
        if (!Files.exists(file) || Files.size(file) == 0) {
            return List.of();
        }

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            List<Pokemon> pokemon = gson.fromJson(reader, CATALOG_TYPE);
            return pokemon == null ? List.of() : List.copyOf(pokemon);
        } catch (JsonParseException exception) {
            throw new IOException("Il file JSON non contiene un catalogo Pokémon valido: " + file, exception);
        }
    }

    private static String normalize(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome del Pokémon non può essere vuoto.");
        }
        return name.strip().toLowerCase(Locale.ROOT).replace(' ', '-');
    }
}
