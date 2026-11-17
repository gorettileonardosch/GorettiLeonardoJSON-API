package gorettileonardojson.api;

import java.io.IOException;
import java.util.List;

public interface PokemonSource {

    List<Pokemon> findByName(String name) throws IOException, InterruptedException;
}
