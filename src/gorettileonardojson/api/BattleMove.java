package gorettileonardojson.api;

import com.google.gson.annotations.SerializedName;

public class BattleMove {

    public String name;
    public int power;
    public int accuracy;
    public PokemonResource type;
    @SerializedName("damage_class")
    public PokemonResource damageClass;
    public BattleMoveMeta meta;
}
