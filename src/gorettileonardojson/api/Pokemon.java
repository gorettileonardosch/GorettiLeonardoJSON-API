package gorettileonardojson.api;

import java.util.ArrayList;
import java.util.List;
import com.google.gson.annotations.SerializedName;

public class Pokemon {

    public int id;
    public String name;
    @SerializedName("is_default")
    public boolean isDefault;
    public PokemonResource species;
    public List<PokemonType> types = new ArrayList<>();
    public List<PokemonStats> stats = new ArrayList<>();
    public PokemonSprites sprites;
    public List<PokemonForm> forms = new ArrayList<>();
    public List<PokemonMove> moves = new ArrayList<>();

    public Pokemon() {
    }

    public int getBaseStat(String statName) {
        if (stats == null) {
            return 0;
        }
        return stats.stream()
                .filter(stat -> stat.stat != null
                        && statName.equals(stat.stat.name))
                .mapToInt(stat -> stat.baseStat)
                .findFirst()
                .orElse(0);
    }

    public String getDisplayName() {
        if (name == null || name.isBlank()) {
            return "Sconosciuto";
        }
        String[] parts = name.replace('-', ' ').split(" ");
        StringBuilder displayName = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (!displayName.isEmpty()) {
                    displayName.append(' ');
                }
                displayName.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1));
            }
        }
        return displayName.toString();
    }
}
