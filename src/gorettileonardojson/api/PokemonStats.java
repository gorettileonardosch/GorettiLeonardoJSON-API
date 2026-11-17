package gorettileonardojson.api;

import com.google.gson.annotations.SerializedName;

public class PokemonStats {

    @SerializedName("base_stat")
    public int baseStat;
    public int effort;
    public PokemonResource stat;
}
