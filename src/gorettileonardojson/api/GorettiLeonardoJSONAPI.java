package gorettileonardojson.api;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;
import javax.swing.SwingUtilities;

public class GorettiLeonardoJSONAPI {

    private static final Path CATALOG_FILE = Path.of(
            "src", "gorettileonardojson", "api", "Pokémon.json");

    public static void main(String[] args) {
        if (List.of(args).contains("--gui")) {
            SwingUtilities.invokeLater(() ->
                    new PokeShowdownWindow(new PokeApiPokemonSource()).setVisible(true));
            return;
        }
        try (Scanner input = new Scanner(System.in)) {
            run(input);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            System.err.println("Operazione interrotta durante la comunicazione con l'API.");
        } catch (IOException exception) {
            System.err.println("Errore: " + exception.getMessage());
        }
    }

    private static void run(Scanner input) throws IOException, InterruptedException {
        System.out.println("1. Cerca dal file JSON locale");
        System.out.println("2. Cerca tramite PokeAPI REST");
        System.out.println("3. Poke Showdown - Sfida il bot");
        System.out.println("4. Poke Showdown - Interfaccia grafica");
        System.out.print("Scelta: ");
        String choice = input.nextLine().strip();

        if (choice.equals("3")) {
            new PokeShowdownGame(new PokeApiPokemonSource(), input).play();
            return;
        }
        if (choice.equals("4")) {
            SwingUtilities.invokeLater(() ->
                    new PokeShowdownWindow(new PokeApiPokemonSource()).setVisible(true));
            return;
        }

        PokemonSource source = switch (choice) {
            case "1" -> new JsonFilePokemonSource(CATALOG_FILE);
            case "2" -> new PokeApiPokemonSource();
            default -> {
                System.out.println("Scelta non valida.");
                yield null;
            }
        };
        if (source == null) {
            return;
        }

        System.out.print("Nome del Pokémon: ");
        String name = input.nextLine().strip();
        List<Pokemon> matches = source.findByName(name);
        if (matches.isEmpty()) {
            System.out.println("Nessun Pokémon trovato.");
            return;
        }

        int baseIndex = 0;
        for (int i = 0; i < matches.size(); i++) {
            Pokemon pokemon = matches.get(i);
            String label = pokemon.getDisplayName();
            if (pokemon.isDefault) {
                label += " (forma normale)";
                baseIndex = i;
            }
            System.out.printf("%d. %s%n", i + 1, label);
        }
        System.out.print("Scegli una forma (invio = normale): ");
        String selection = input.nextLine().strip();
        int selectedIndex = selection.isEmpty()
                ? baseIndex : parseFormIndex(selection, matches.size(), baseIndex);
        printPokemon(matches.get(selectedIndex));
    }

    private static int parseFormIndex(String input, int formCount, int defaultIndex) {
        try {
            int index = Integer.parseInt(input) - 1;
            if (index >= 0 && index < formCount) {
                return index;
            }
        } catch (NumberFormatException ignored) {
        }
        System.out.println("Scelta non valida; verrà usata la forma normale.");
        return defaultIndex;
    }

    private static void printPokemon(Pokemon pokemon) {
        System.out.println("\n" + pokemon.getDisplayName() + " (#" + pokemon.id + ")");
        if (pokemon.types != null) {
            String types = pokemon.types.stream()
                    .filter(type -> type.type != null && type.type.name != null)
                    .map(type -> type.type.name)
                    .reduce((first, second) -> first + " / " + second)
                    .orElse("n/d");
            System.out.println("Tipo: " + types);
        }
        System.out.printf("Statistiche: PS %d, Attacco %d, Difesa %d, Att. speciale %d, Dif. speciale %d, Velocità %d%n",
                pokemon.getBaseStat("hp"), pokemon.getBaseStat("attack"),
                pokemon.getBaseStat("defense"), pokemon.getBaseStat("special-attack"),
                pokemon.getBaseStat("special-defense"), pokemon.getBaseStat("speed"));
        if (pokemon.sprites != null && pokemon.sprites.frontDefault != null) {
            System.out.println("Sprite: " + pokemon.sprites.frontDefault);
        }
    }
}
