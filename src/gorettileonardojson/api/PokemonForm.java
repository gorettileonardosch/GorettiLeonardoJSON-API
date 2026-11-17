package gorettileonardojson.api;

public class PokemonForm {

    public String name;
    public String url;

    public boolean isMega() {
        return name != null && name.contains("mega");
    }

    public boolean isGmax() {
        return name != null && name.endsWith("-gmax");
    }
}
